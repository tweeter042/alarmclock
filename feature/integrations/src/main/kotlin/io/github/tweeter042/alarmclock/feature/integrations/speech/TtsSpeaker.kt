package io.github.tweeter042.alarmclock.feature.integrations.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.tweeter042.alarmclock.core.model.service.Speaker
import io.github.tweeter042.alarmclock.feature.integrations.common.IntegLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * [Speaker] on the platform TextToSpeech.
 *
 * - The engine is created lazily on first use (binding can take a second) and shut down after
 *   [IDLE_SHUTDOWN_MILLIS] without speech.
 * - `useAlarmStream` speaks with USAGE_ALARM (heard in silent mode and Do Not Disturb, like the
 *   alarm itself); otherwise USAGE_ASSISTANT (previews).
 * - Thai or English voice; if the requested language has no voice installed, nothing is spoken
 *   and [speak] returns false (an English voice reading Thai text is gibberish).
 * - [speak] suspends until the text has been spoken, [stop] was called or a length-based timeout
 *   passed; long text is split into chunks the engine accepts.
 */
class TtsSpeaker(
    context: Context,
    private val scope: CoroutineScope,
) : Speaker {
    private val appContext = context.applicationContext ?: context
    private val log = IntegLog.speech
    private val engineLock = Mutex()
    private val speakLock = Mutex()
    private val batches = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    @Volatile
    private var tts: TextToSpeech? = null
    private var idleJob: Job? = null

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            val id = utteranceId ?: return
            if (SpeechText.isLast(id)) batches[SpeechText.batchOf(id)]?.complete(true)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            utteranceId?.let { batches[SpeechText.batchOf(it)]?.complete(false) }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            utteranceId?.let { batches[SpeechText.batchOf(it)]?.complete(false) }
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            utteranceId?.let { batches[SpeechText.batchOf(it)]?.complete(true) }
        }
    }

    override suspend fun speak(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return true
        return speakLock.withLock {
            idleJob?.cancel()
            try {
                speakNow(clean, languageTag, ratePercent, useAlarmStream)
            } finally {
                scheduleIdleShutdown()
            }
        }
    }

    private suspend fun speakNow(text: String, languageTag: String, ratePercent: Int, useAlarmStream: Boolean): Boolean {
        val engine = engine() ?: return false
        val locale = localeFor(languageTag)
        if (!available(engine, locale)) {
            log.w("No ${locale.language} voice installed")
            return false
        }
        val batch = UUID.randomUUID().toString()
        val done = CompletableDeferred<Boolean>()
        batches[batch] = done
        try {
            val chunks = SpeechText.chunks(text, maxChunk())
            val queued = withContext(Dispatchers.Main) {
                engine.setLanguage(locale)
                engine.setSpeechRate(SpeechText.rate(ratePercent))
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (useAlarmStream) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                chunks.withIndex().all { (index, chunk) ->
                    val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f) }
                    val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    engine.speak(chunk, mode, params, SpeechText.utteranceId(batch, index, chunks.lastIndex)) == TextToSpeech.SUCCESS
                }
            }
            if (!queued) {
                log.w("The speech engine refused the text")
                return false
            }
            val finished = try {
                withTimeoutOrNull(SpeechText.timeoutMillis(text, ratePercent)) { done.await() }
            } catch (e: CancellationException) {
                // The caller gave up (its own time limit, the ring ended): silence the engine too.
                runCatching { engine.stop() }
                throw e
            }
            if (finished == null) {
                log.w("Speech timed out")
                runCatching { engine.stop() }
            }
            return true
        } finally {
            batches.remove(batch)
        }
    }

    override fun stop() {
        runCatching { tts?.stop() }
        batches.values.forEach { it.complete(true) }
    }

    override suspend fun isLanguageAvailable(languageTag: String): Boolean {
        val engine = engine() ?: return false
        return available(engine, localeFor(languageTag)).also { scheduleIdleShutdown() }
    }

    private fun available(engine: TextToSpeech, locale: Locale): Boolean =
        runCatching { engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)

    private fun maxChunk(): Int = runCatching { TextToSpeech.getMaxSpeechInputLength() }.getOrDefault(4000).coerceIn(200, 4000) - 50

    /** The ready engine, created on first use; null if no TTS engine is installed or it failed. */
    private suspend fun engine(): TextToSpeech? = engineLock.withLock {
        tts?.let { return@withLock it }
        val ready = CompletableDeferred<Boolean>()
        val created = try {
            withContext(Dispatchers.Main) {
                TextToSpeech(appContext) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
            }
        } catch (e: RuntimeException) {
            log.w("Speech engine could not start", e)
            return@withLock null
        }
        val ok = withTimeoutOrNull(INIT_TIMEOUT_MILLIS) { ready.await() } == true
        if (!ok) {
            log.w("Speech engine did not initialise")
            runCatching { created.shutdown() }
            return@withLock null
        }
        created.setOnUtteranceProgressListener(listener)
        tts = created
        created
    }

    private fun scheduleIdleShutdown() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_SHUTDOWN_MILLIS)
            engineLock.withLock {
                if (batches.isEmpty()) {
                    runCatching { tts?.shutdown() }
                    tts = null
                }
            }
        }
    }

    private fun localeFor(languageTag: String): Locale =
        if (languageTag.startsWith("th", ignoreCase = true)) Locale.forLanguageTag("th-TH") else Locale.US

    private companion object {
        const val INIT_TIMEOUT_MILLIS = 5_000L
        const val IDLE_SHUTDOWN_MILLIS = 120_000L
    }
}

/** Pure helpers of [TtsSpeaker] (unit tested). */
object SpeechText {
    private const val SEPARATOR = "#"

    fun utteranceId(batch: String, index: Int, lastIndex: Int): String =
        if (index == lastIndex) "$batch${SEPARATOR}last" else "$batch$SEPARATOR$index"

    fun batchOf(utteranceId: String): String = utteranceId.substringBeforeLast(SEPARATOR)

    fun isLast(utteranceId: String): Boolean = utteranceId.endsWith("${SEPARATOR}last")

    /** 50..200 % → the engine's rate multiplier. */
    fun rate(percent: Int): Float = percent.coerceIn(50, 200) / 100f

    /** Generous upper bound for speaking [text]: 15 s plus ~120 ms per character at normal speed. */
    fun timeoutMillis(text: String, ratePercent: Int): Long {
        val base = 15_000L + text.length * 120L
        return (base * 100 / ratePercent.coerceIn(50, 200)).coerceAtMost(240_000L)
    }

    /**
     * Splits [text] into chunks of at most [max] characters, preferring sentence ends, then spaces
     * (Thai separates sentences and phrases with spaces), and only then a hard cut.
     */
    fun chunks(text: String, max: Int): List<String> {
        require(max > 10) { "max too small" }
        val result = mutableListOf<String>()
        var rest = text.trim()
        while (rest.length > max) {
            val window = rest.substring(0, max)
            val cut = sentenceEnd(window) ?: window.lastIndexOf(' ').takeIf { it > max / 3 } ?: max
            result += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) result += rest
        return result.filter { it.isNotEmpty() }
    }

    private fun sentenceEnd(window: String): Int? {
        val candidates = listOf(". ", "! ", "? ", "\n").map { window.lastIndexOf(it) }.filter { it > window.length / 3 }
        return candidates.maxOrNull()?.plus(1)
    }
}

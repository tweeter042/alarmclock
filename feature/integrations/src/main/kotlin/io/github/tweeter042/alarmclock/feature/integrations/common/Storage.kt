package io.github.tweeter042.alarmclock.feature.integrations.common

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import io.github.tweeter042.alarmclock.core.model.util.ModelJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.util.Locale

/**
 * Where the integrations keep their caches: device-protected storage (readable in Direct Boot,
 * so the ring screen and the briefing have weather and events before the first unlock), in the
 * no-backup directory (caches are not worth backing up).
 */
internal object IntegrationStorage {
    private const val DIR = "integrations"

    fun dir(context: Context): File {
        val base = context.createDeviceProtectedStorageContext().noBackupFilesDir
        return File(base, DIR).apply { mkdirs() }
    }

    fun file(context: Context, name: String): File = File(dir(context), name)
}

/**
 * One JSON document in a file, written atomically (temp file + rename) and read leniently
 * (a corrupt or unreadable file reads as null). Main-safe.
 */
internal class JsonFileStore<T : Any>(
    private val file: File,
    private val serializer: KSerializer<T>,
) {
    private val mutex = Mutex()

    suspend fun read(): T? = withContext(Dispatchers.IO) {
        mutex.withLock { readNow() }
    }

    suspend fun write(value: T?) = withContext(Dispatchers.IO) {
        mutex.withLock { writeNow(value) }
    }

    /** Reads, transforms and writes under one lock. */
    suspend fun update(transform: (T?) -> T?): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = transform(readNow())
            writeNow(next)
            next
        }
    }

    private fun readNow(): T? {
        if (!file.exists()) return null
        return try {
            ModelJson.decodeFromString(serializer, file.readText())
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException.
            null
        }
    }

    private fun writeNow(value: T?) {
        if (value == null) {
            file.delete()
            return
        }
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(ModelJson.encodeToString(serializer, value))
        if (!temp.renameTo(file)) {
            file.delete()
            if (!temp.renameTo(file)) throw IOException("Could not replace ${file.name}")
        }
    }
}

/**
 * Resources in [languageTag] ("en", "th"), independent of the current UI locale. Both languages
 * are always in the APK (sideloaded, no app bundle language splits).
 */
@SuppressLint("AppBundleLocaleChanges")
internal fun Context.localizedContext(languageTag: String): Context {
    val locale = Locale.forLanguageTag(if (languageTag.startsWith("th", ignoreCase = true)) "th" else "en")
    val configuration = Configuration(resources.configuration).apply { setLocale(locale) }
    return createConfigurationContext(configuration)
}

/** "th…" → true. */
internal fun isThai(languageTag: String): Boolean = languageTag.startsWith("th", ignoreCase = true)

/** The integrations' notion of now (tests use a fixed clock). */
interface IntegrationClock {
    fun now(): Long
    fun zone(): ZoneId

    object System : IntegrationClock {
        override fun now(): Long = java.lang.System.currentTimeMillis()
        override fun zone(): ZoneId = ZoneId.systemDefault()
    }
}

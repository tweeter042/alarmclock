package io.github.tweeter042.alarmclock.feature.sleep.sounds

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SoundGenerators
import io.github.tweeter042.alarmclock.feature.sleep.testing.Spectrum
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundGeneratorsTest {
    private val rate = 48_000

    /** [seconds] of stereo audio rendered in realistic 2048-frame blocks. */
    private fun render(sound: SleepSound, seconds: Int, seed: Long = 42L): FloatArray {
        val generator = SoundGenerators.create(sound, rate, seed)
        val frames = rate * seconds
        val out = FloatArray(frames * 2)
        val block = FloatArray(2_048 * 2)
        var done = 0
        while (done < frames) {
            val n = minOf(2_048, frames - done)
            generator.render(block, n)
            System.arraycopy(block, 0, out, done * 2, n * 2)
            done += n
        }
        return out
    }

    private fun left(stereo: FloatArray) = FloatArray(stereo.size / 2) { stereo[it * 2] }

    @Test
    fun `every sound is bounded, finite and audible`() {
        for (sound in SleepSound.entries) {
            val audio = render(sound, seconds = 20)
            assertFalse("$sound has NaN/Inf", audio.any { !it.isFinite() })
            assertTrue("$sound exceeds full scale", audio.all { it in -1f..1f })
            val rms = Spectrum.rms(audio)
            assertTrue("$sound is too quiet: $rms", rms > 0.03)
            assertTrue("$sound is too loud: $rms", rms < 0.45)
            // Soft clipping should be rare: the generators keep headroom.
            val clipped = audio.count { kotlin.math.abs(it) > 0.98f }
            assertTrue("$sound clips too often: $clipped", clipped < audio.size / 1_000)
        }
    }

    @Test
    fun `the same seed renders the same audio, another seed differs`() {
        for (sound in SleepSound.entries) {
            assertArrayEquals(render(sound, 1, seed = 7), render(sound, 1, seed = 7), 0f)
            assertFalse(render(sound, 1, seed = 7).contentEquals(render(sound, 1, seed = 8)))
        }
    }

    @Test
    fun `stereo channels are not identical`() {
        for (sound in SleepSound.entries) {
            val audio = render(sound, 2)
            val differing = (0 until audio.size / 2).count { audio[it * 2] != audio[it * 2 + 1] }
            assertTrue("$sound is mono", differing > audio.size / 4)
        }
    }

    @Test
    fun `noise colours have the right spectral slope`() {
        val centres = listOf(500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0)
        val white = Spectrum.slopeDbPerOctave(Spectrum.psd(left(render(SleepSound.WHITE_NOISE, 12))), rate, centres)
        val pink = Spectrum.slopeDbPerOctave(Spectrum.psd(left(render(SleepSound.PINK_NOISE, 12))), rate, centres)
        val brown = Spectrum.slopeDbPerOctave(Spectrum.psd(left(render(SleepSound.BROWN_NOISE, 12))), rate, centres)
        assertEquals("white", 0.0, white, 1.0)
        assertEquals("pink", -3.0, pink, 1.0)
        assertEquals("brown", -6.0, brown, 1.2)
    }

    @Test
    fun `brown noise has no DC drift`() {
        val audio = left(render(SleepSound.BROWN_NOISE, 30))
        assertEquals(0.0, audio.average(), 0.05)
    }

    @Test
    fun `ocean swells slowly`() {
        val audio = left(render(SleepSound.OCEAN, 60))
        // Loudness in half-second windows rises and falls with the waves (8–13 s each).
        val window = rate / 2
        val levels = (0 until audio.size / window).map { Spectrum.rms(audio, it * window, (it + 1) * window) }
        val ratio = levels.max() / levels.min().coerceAtLeast(1e-6)
        assertTrue("ocean is too steady ($ratio)", ratio > 2.5)
        // Count the swells: crossings of the median loudness, upwards.
        val median = levels.sorted()[levels.size / 2]
        val rises = levels.zipWithNext().count { (a, b) -> a < median && b >= median }
        assertTrue("unexpected number of waves: $rises", rises in 3..9)
    }

    @Test
    fun `rain and fireplace have transients, steady noise does not`() {
        fun crest(sound: SleepSound): Double {
            val audio = left(render(sound, 10))
            val peak = audio.maxOf { kotlin.math.abs(it) }.toDouble()
            return peak / Spectrum.rms(audio)
        }
        assertTrue(crest(SleepSound.FIREPLACE) > crest(SleepSound.BROWN_NOISE))
        assertTrue(crest(SleepSound.RAIN) > 3.0)
    }

    @Test
    fun `fan hums at 100 Hz`() {
        val psd = Spectrum.psd(left(render(SleepSound.FAN, 12)), size = 16_384)
        val hum = Spectrum.bandDb(psd, rate, 97.0, 103.0)
        val around = (Spectrum.bandDb(psd, rate, 80.0, 92.0) + Spectrum.bandDb(psd, rate, 108.0, 120.0)) / 2
        assertTrue("no hum peak ($hum vs $around)", hum > around + 3)
    }

    @Test
    fun `crickets chirp around 4 to 5 kHz in a forest night`() {
        val psd = Spectrum.psd(left(render(SleepSound.FOREST_NIGHT, 12)))
        val chirps = Spectrum.bandDb(psd, rate, 4_100.0, 5_500.0)
        val above = Spectrum.bandDb(psd, rate, 7_000.0, 9_000.0)
        assertTrue("no cricket band ($chirps vs $above)", chirps > above + 6)
    }
}

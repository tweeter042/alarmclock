package io.github.tweeter042.alarmclock.feature.sleep.sounds

import io.github.tweeter042.alarmclock.core.model.settings.SleepSound
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.GainRamp
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SleepSoundLevels
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SleepSoundMixer
import io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SoundGenerator
import io.github.tweeter042.alarmclock.feature.sleep.testing.Spectrum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepSoundMixerTest {
    private val rate = 1_000

    /** A constant "sound" so gains are easy to read: left = right = [level]. */
    private class Constant(private val level: Float) : SoundGenerator {
        override fun render(out: FloatArray, frames: Int) = out.fill(level, 0, frames * 2)
    }

    private val levels = mapOf(SleepSound.RAIN to 0.5f, SleepSound.OCEAN to 0.2f)
    private val created = mutableListOf<SleepSound>()
    private val mixer = SleepSoundMixer(rate) { sound ->
        created += sound
        Constant(levels[sound] ?: 0.1f)
    }

    private fun render(frames: Int): FloatArray = FloatArray(frames * 2).also { mixer.render(it, frames) }

    @Test
    fun `silent until a sound is set, then fades in`() {
        assertTrue(render(10).all { it == 0f })
        mixer.setSound(SleepSound.RAIN, 0)
        mixer.setVolume(1f, 0)
        mixer.fadeTo(1f, 100)
        val out = render(200)
        assertEquals(0.005f, out[0], 1e-4f)
        assertEquals(0.25f, out[2 * 49], 0.01f)
        assertEquals(0.5f, out[2 * 150], 1e-4f)
        assertEquals(1f, mixer.fadeLevel)
        assertFalse(mixer.fading)
    }

    @Test
    fun `fade out reaches exact silence`() {
        mixer.setSound(SleepSound.RAIN, 0)
        mixer.setVolume(1f, 0)
        mixer.fadeTo(1f, 0)
        render(10)
        mixer.fadeTo(0f, 50)
        val out = render(100)
        assertTrue(out[2 * 10] > 0f)
        assertTrue(out.copyOfRange(2 * 50, 2 * 100).all { it == 0f })
        assertEquals(0f, mixer.fadeLevel)
    }

    @Test
    fun `crossfade keeps the power and ends on the new sound`() {
        mixer.setSound(SleepSound.RAIN, 0)
        mixer.setVolume(1f, 0)
        mixer.fadeTo(1f, 0)
        render(10)
        mixer.setSound(SleepSound.OCEAN, crossfadeMillis = 100)
        val out = render(200)
        // Equal-power crossfade of two constants: in the middle sin/cos are both √½.
        assertEquals((0.5f + 0.2f) * 0.7071f, out[2 * 50], 0.01f)
        assertEquals(0.2f, out[2 * 150], 1e-4f)
        assertEquals(listOf(SleepSound.RAIN, SleepSound.OCEAN), created)
    }

    @Test
    fun `selecting the same sound again does not restart it`() {
        mixer.setSound(SleepSound.RAIN, 0)
        mixer.setSound(SleepSound.RAIN, 100)
        render(10)
        assertEquals(listOf(SleepSound.RAIN), created)
    }

    @Test
    fun `ducking lowers and restores the level`() {
        mixer.setSound(SleepSound.RAIN, 0)
        mixer.setVolume(1f, 0)
        mixer.fadeTo(1f, 0)
        mixer.setDucked(true)
        val ducked = render(1_000)
        assertEquals(0.5f * SleepSoundMixer.DUCK_GAIN, ducked[2 * 999], 1e-4f)
        mixer.setDucked(false)
        val restored = render(1_000)
        assertEquals(0.5f, restored[2 * 999], 1e-4f)
    }

    @Test
    fun `output is clamped and NaN-free even with a broken generator`() {
        val broken = SleepSoundMixer(rate) {
            object : SoundGenerator {
                override fun render(out: FloatArray, frames: Int) {
                    for (i in 0 until frames * 2) out[i] = if (i % 2 == 0) Float.NaN else 7f
                }
            }
        }
        broken.setSound(SleepSound.FAN, 0)
        broken.setVolume(1f, 0)
        broken.fadeTo(1f, 0)
        val out = FloatArray(20).also { broken.render(it, 10) }
        assertTrue(out.all { it.isFinite() && it in -1f..1f })
    }

    @Test
    fun `gain ramp is linear and lands exactly`() {
        val ramp = GainRamp(0f)
        ramp.rampTo(1f, 4)
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1f, 1f), List(5) { ramp.next() })
        ramp.rampTo(0.3f, 0)
        assertEquals(0.3f, ramp.next())
    }

    @Test
    fun `volume curve is squared and clamped`() {
        assertEquals(0f, SleepSoundLevels.gainFor(0))
        assertEquals(0.25f, SleepSoundLevels.gainFor(50), 1e-6f)
        assertEquals(1f, SleepSoundLevels.gainFor(100))
        assertEquals(1f, SleepSoundLevels.gainFor(150))
        assertEquals(0f, SleepSoundLevels.gainFor(-3))
    }

    @Test
    fun `mixing real generators stays within full scale`() {
        val real = SleepSoundMixer(48_000) { io.github.tweeter042.alarmclock.feature.sleep.sounds.dsp.SoundGenerators.create(it, 48_000, 3L) }
        real.setSound(SleepSound.RAIN, 0)
        real.setVolume(1f, 0)
        real.fadeTo(1f, 500)
        val block = FloatArray(4_096)
        repeat(30) { real.render(block, 2_048) }
        real.setSound(SleepSound.FIREPLACE, 1_500)
        repeat(60) {
            real.render(block, 2_048)
            assertTrue(block.all { it.isFinite() && it in -1f..1f })
        }
        assertTrue(Spectrum.rms(block) > 0.01)
    }
}

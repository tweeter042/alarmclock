package io.github.tweeter042.alarmclock.core.alarm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.tweeter042.alarmclock.core.alarm.ring.ToneResources
import io.github.tweeter042.alarmclock.core.model.alarm.BuiltInTones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ToneUrisTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val everyTone = BuiltInTones.ALL.map { it.id } + BuiltInTones.SYSTEM_TONES

    @Test fun everyBundledToneHasAStableNamedUri() {
        assertEquals(everyTone.toSet(), ToneUris.ids)
        for (id in everyTone) {
            assertTrue(ToneUris.isBuiltIn(id))
            val uri = ToneUris.builtIn(context, id)
            assertEquals("android.resource://${context.packageName}/raw/tone_$id", uri.toString())
            // The name in the URI is the resource the engine plays.
            val named = context.resources.getIdentifier("tone_$id", "raw", context.packageName)
            assertNotEquals("tone_$id is bundled", 0, named)
            assertEquals(ToneResources.resId(id), named)
        }
    }

    @Test fun unknownTonesFallBackToTheFallbackTone() {
        assertFalse(ToneUris.isBuiltIn("no_such_tone"))
        assertFalse(ToneUris.isBuiltIn("../tone_siren"))
        val fallback = "android.resource://${context.packageName}/raw/tone_${BuiltInTones.FALLBACK_ID}"
        assertEquals(fallback, ToneUris.builtIn(context, "no_such_tone").toString())
        assertEquals(fallback, ToneUris.builtIn(context, "").toString())
        assertEquals(fallback, ToneUris.fallback(context).toString())
    }

    @Test fun theTonesAreKeptFromResourceShrinking() {
        val keep = context.resources.getIdentifier("engine_keep", "raw", context.packageName)
        assertNotEquals("res/raw/engine_keep.xml is packaged", 0, keep)
        val rules = context.resources.openRawResource(keep).use { it.readBytes().decodeToString() }
        assertTrue(rules, rules.contains("tools:keep=\"@raw/tone_*\""))
    }
}

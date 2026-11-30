package io.github.tweeter042.alarmclock.feature.ringing

import android.content.Context
import android.content.Intent
import io.github.tweeter042.alarmclock.core.model.alarm.ActiveRing
import io.github.tweeter042.alarmclock.feature.ringing.logic.isSounding

/*
 * PUBLIC API of :feature:ringing. Signatures are FROZEN.
 * The app's RingUiLauncher delegates here; core:alarm uses those intents for full-screen
 * notifications. Activities are declared in this module's manifest.
 */
object RingScreens {
    const val EXTRA_RING_ID = "io.github.tweeter042.alarmclock.extra.RING_ID"
    const val EXTRA_ALARM_ID = "io.github.tweeter042.alarmclock.extra.ALARM_ID"
    const val EXTRA_OCCURRENCE_AT = "io.github.tweeter042.alarmclock.extra.OCCURRENCE_AT"

    /**
     * Full-screen ring UI (also used for timers and the awake check): an explicit intent to
     * [RingActivity]. The identifier keeps the intents of different rings apart, so their
     * PendingIntents never replace each other's extras.
     */
    fun ringIntent(context: Context, ringId: String): Intent =
        Intent(context, RingActivity::class.java)
            .setIdentifier("ring:$ringId")
            .putExtra(EXTRA_RING_ID, ringId)

    /**
     * True while [ring] needs its ring screen ([ringIntent]): it rings, a mission runs, or "Are you
     * awake?" is asked. A snoozed ring, or an awake check that is not due yet, has nothing to show
     * there (the screen would close at once). Added after the first release; the app shell's
     * "Ringing" banner uses it.
     */
    fun wantsScreen(ring: ActiveRing): Boolean = ring.isSounding

    /** Full-screen sunrise (gradual brightness) UI shown before an alarm: an explicit intent to [SunriseActivity]. */
    fun sunriseIntent(context: Context, alarmId: Long, occurrenceAt: Long): Intent =
        Intent(context, SunriseActivity::class.java)
            .setIdentifier("sunrise:$alarmId:$occurrenceAt")
            .putExtra(EXTRA_ALARM_ID, alarmId)
            .putExtra(EXTRA_OCCURRENCE_AT, occurrenceAt)
}

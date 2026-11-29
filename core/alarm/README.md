# core:alarm — the alarm engine

Everything between "an alarm is saved" and "the phone is ringing": AlarmManager scheduling, the
ring state machine, the foreground ring service (audio, vibration, gestures), notifications, the
reliability checker, the guard service and the watchdog. Reliability first: an alarm that does not
ring is a total failure, so every integration call is bounded by a timeout and a catch-all.

## Wiring (:app)

```kotlin
class AlarmClockApplication : Application(), AlarmEngineHost, AppGraphProvider {
    val data by lazy { DataGraph(this, BuildConfig.VERSION_NAME) }
    override val alarmEngine by lazy {
        DefaultAlarmEngine(this, data, EngineDependencies(hooks, ringUi, buildInfo, speaker, briefing, weather, holidays, calendar, wear, music))
    }
    override fun onCreate() {
        super.onCreate()
        alarmEngine.start()              // also runs in Direct Boot; returns immediately
    }
}
// AppGraph: engine = alarmEngine, reliability = DefaultReliabilityChecker(this, data, alarmEngine, wear, smartHome)
```

- One engine per process; every component runs in the default process (no `android:process`).
- `ringUi.ringScreenIntent` should be an explicit intent to the ring activity (`showWhenLocked`,
  `turnScreenOn`); the engine adds `FLAG_ACTIVITY_NEW_TASK`.
- WorkManager: this module's manifest removes WorkManager's startup initializer (it crashes in
  Direct Boot). The watchdog initializes WorkManager on demand after unlock with a default
  configuration; implement `androidx.work.Configuration.Provider` in the Application if other
  modules use WorkManager too.
- Optional dependencies may be null; the engine then skips that feature.

## For the ring screen (feature:ringing)

- Show `engine.activeRing`. A full-screen intent can arrive a few milliseconds before the ring
  with that id is published: wait (≈5 s) for it; if another ring is current, show that one; if
  nothing appears, finish. After a dismiss, a queued ring may become current: keep showing it.
- Every ring, not only the current one: `observeRings()` (current first, then rings waiting for
  the speaker, then snoozed / awake-check rings by due time; a StateFlow underneath, persisted),
  `observeRing(ringId)` (null once it has finished) and `ring(ringId)` (cheap lookup). Opening
  the "Snoozed" notification of the later of two snoozed alarms shows that ring this way.
- States: RINGING, MISSION (call `onMissionInteraction` on every touch / sensor progress — it keeps
  the volume ducked), SNOOZED (`snoozedUntil`), AWAKE_CHECK with `awakePromptShowing` ("Are you
  awake?" → `confirmAwake`). The prompt's answer time (`responseSeconds`) counts from `startedAt`,
  stamped when the prompt starts sounding (also when it had to wait behind another ring).
- Missions: `startMission` → `completeMission` per mission; the last one dismisses. With
  `SnoozeMode.MISSION_TO_SNOOZE`, `snooze()` returns false and remembers the request: run the
  missions and the last `completeMission` snoozes instead. `startMission` also works on a SNOOZED
  ring (dismissing a snoozed alarm that has missions). `abandonMission` when the screen is left.
- `dismiss()` always dismisses; enforce missions in the UI. Volume keys: call `snooze`/`dismiss`.
- Anti-cheat: `reannounceRing(ringId)` re-posts the engine's own ring notification as a new
  notification (new full-screen intent), only while that ring is sounding. Non-blocking, so it can
  be called from `onStop`. Without a running ring service the engine posts it itself.
- Swiping the ring notification away (Android 14+ allows it while the phone is unlocked, also for
  an alarm) re-announces it the same way (its delete intent): a sounding alarm always keeps its
  way back to Snooze / Dismiss and the ring screen.
- "Stop sunrise" on the sunrise screen: `stopSunrise(alarmId, occurrenceAt)`. The engine removes
  the sunrise notification of that occurrence, remembers the stop (device-protected) so a late or
  repeated SUNRISE_START shows nothing, and calls `AlarmEngineHooks.onSunriseStopped` (the app
  stops the SmartThings ramp). The alarm still rings at its time.

## Timers (feature:clock)

Keep the timer RUNNING with `endAt` in the repository and call `scheduleTimer(id, endAt)`; call
`cancelTimer(id)` on pause/reset/delete. While it rings the engine sets RINGING; "+1 minute"
(snooze) restarts it, dismiss resets it to IDLE.

## Other callers

- `triggerNow(LOCATION, locationAlarmId, template)` for geofences (one-shot location alarms are
  disabled when they ring); `triggerNow(ALARM, alarmId, alarm)` for smart wake — an occurrence up
  to 2 h ahead is taken over, so the regular trigger does not ring again.
- Watch actions: `snooze(ringId)`, `dismiss(ringId, DISMISSED_ON_WATCH)`.
- `AlarmClock.ACTION_SNOOZE_ALARM` with `EXTRA_ALARM_SNOOZE_DURATION`: `snooze(ringId, minutes)`
  (clamped to 1–60). Same rules as `snooze` — false when snoozing is off, the limit is reached or
  the missions must be done first (that refusal is not remembered: completing the missions later
  dismisses). The snooze counts toward the limit. A TIMER ring runs again for `minutes`.
- `Alarm.deleteAfterDismiss` (ACTION_SET_ALARM with EXTRA_SKIP_UI): a one-time alarm that the
  engine deletes through AlarmRepository once its occurrence is over — dismissed (also on the
  watch or in advance), stopped automatically, or missed — and then reschedules. Never while it is
  snoozed, never when the user switched it off while it was snoozed (CANCELLED), never if it
  repeats. The stored alarm decides (an edit that turns the flag off or makes it repeat wins);
  the event history is kept.
- A one-time alarm is switched off (or deleted) when it is dismissed, also when the dismissal
  starts its awake check. That ring carries `ActiveRing.sourceFinished`: switching a source off
  cancels its rings, but not this one — the unanswered check rings the alarm again, which can
  be snoozed and rings once more.
- "Dismiss now" (`dismissUpcoming`) skips that occurrence (repeating alarm) or switches the alarm
  off (one-time) and logs DISMISSED_IN_ADVANCE as history only: `clearSkip` (Unskip) or switching
  the alarm on again brings that very occurrence back.
- `AlarmEngineHooks.onPreAlarm` receives every pre-alarm kind (upcoming notice, sunrise, smart
  wake, weather check, prefetch); `onRingUpdated` every state change; `onRingFinished` exactly
  once; `onSunriseStopped` after `stopSunrise`.

## Galaxy Watch (WATCH_ONLY alarms)

The phone stays silent only while the watch rings; whenever that is not known, it rings
(`ring/WatchOnlyGate`, pure policy `WatchOnlyPolicy`):

- No bridge, watch sync switched off (Settings › Galaxy Watch: the bridge then tells no watch
  about the ring), no nearby watch, or no answer from `refreshNodes()` within 3 s: ring at once.
- `WearBridge.confirmsRinging == true`: silent until the watch reports this ring through
  `watchRinging()` (ring ids). No report within **15 s** of the ring (re)start → the phone rings;
  with one, it stays silent until **60 s** after the start. Reports are collected for the whole
  process lifetime from engine start, so one that arrives before the ring session starts counts
  (up to 10 s before the start: the watch's own schedule may fire a moment early); a report of an
  earlier session of the same ring (before a snooze) does not.
- Other bridges: silent for 60 s whenever a nearby watch is found (the former behaviour).
- Snooze / dismiss on the watch ends the ring, and the silence, earlier.

The bridge must emit the phone's ring id for every ring the watch actually sounds: for a
RING_STARTED it received and for a ring from its own schedule or snooze (matched by alarm id and
occurrence when the watch message has no ring id).

## Sound

- The configured sound is looked up within 2 s whatever the documents' providers do (a cloud file
  offline can block for minutes): the lookup runs as its own job and is abandoned at the bound,
  and the fallback tone plays. Vibration starts before the lookup. A playlist opens its items one
  by one, at most four.
- Experimental Spotify (`SoundSource.Spotify`): the fallback tone plays until
  `MusicLauncher.startSpotifyPlayback` confirms playback on this phone, then the engine watches
  `MusicLauncher.spotifyPlaying()` for the whole ring: once Spotify has not played for 5 s
  (connection lost, Spotify killed, the queue ended, playback moved to another device), Spotify is
  stopped and the alarm's own sound plays again.

## Bundled tones

`ToneUris.builtIn(context, toneId)` → `android.resource://<package>/raw/tone_<id>` (stable across
updates; unknown ids give the fallback tone), `ToneUris.fallback(context)`, `ToneUris.ids`,
`ToneUris.isBuiltIn(id)`. This module keeps every `tone_*` from resource shrinking
(`res/raw/engine_keep.xml`), so pickers need no keep rules of their own.

## Health check (feature:settings)

`DefaultReliabilityChecker.check()` reports every `HealthItemId` in enum order; `fixIntents` lists
Android / Samsung settings screens, most specific first (none for WATCH_APP and SMARTTHINGS: the
app's own Galaxy Watch and SmartThings screens fix those). The optional `wear` and `smartHome`
should be stand-ins that create the real member on first use (the graph is built at every
process start). SMARTTHINGS (never required) is NOT_APPLICABLE while `settings.smartThings` is
switched off or `smartHome.isConfigured` is false; otherwise one `testConnection()`, bounded by
15 s and run alongside the other items: OK; ERROR when the failure is a `LocalizedError` with
`needsUserAction` (SmartThings no longer accepts the token or sign-in); WARNING when there is no
answer or any other failure. The detail names the failure and the sign-in mode (OAuth: the
access token's expiry).

## Design notes

- `schedule/TriggerPlanner` (pure): repositories + rings → every AlarmManager registration.
  `schedule/RequestCodes` documents the request-code scheme; `ScheduleLedger` records them all.
- `ring/RingReducer` (pure): the state machine, with queueing, mission-to-snooze, awake check,
  timer snooze, custom snooze lengths and auto actions; `engine/RingCoordinator` persists it
  (RingStateStore + journal), runs the effects, arms the ring timers and owns the ring
  notification generations (re-announce). `engine/OneTimeAlarms`: switch off / delete after use.
- Missed alarms, force stops and lost triggers are handled at start (`schedule/MissedAlarmPolicy`,
  boot count) and repaired by the integrity check (watchdog, foreground, boot, time changes).
  A passed ring trigger whose alarm is now off, deleted or skips that occurrence is not missed.
- Restored data: Android's backup brings `alarmclock.db` back, but not the engine's prefs and
  ring journal (excluded). The first start of an install without the engine's install marker
  (`internal/EnginePrefs.installState`) therefore drops the ring state, the schedule ledger and
  running timers before anything reads them — another phone's, or an earlier moment's: no
  snoozed rings ringing at once, no "Missed alarm" for alarms that rang on the old phone. An
  update keeps its state (an older engine left other keys in the prefs); unreadable prefs never
  clear anything.

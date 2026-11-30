# :wear — Alarm Clock for Galaxy Watch (Wear OS)

The watch app: alarms synced from the phone that also ring on the watch by themselves, nap, timers,
stopwatch, smart wake, a tile and a complication. Wear Compose Material 3; theme, palette and
language follow the phone app. Protocol: `shared:wearprotocol` (phone side: `feature:connected`
`wear/`). Same applicationId and signing key as the phone app.

## How it fits together

```
phone ── DataClient ALARMS / APPEARANCE / PHONE_TIMERS / PHONE_STOPWATCH ──► WatchDataListenerService ─► WatchSync ─┐
      ── RING_STARTED / SNOOZED / STOPPED / SMART_WAKE_START / TEST_VIBRATION / TIMER_COMMAND ──────────────────────┤
                                                                                   ▼
AlarmManager ─► WatchAlarmReceiver ─────────────────────────────────────────► WatchEngine
BootReceiver (boot, Direct Boot, update, time/zone change) ───────────────────► (one lock)
Ring screen / notification buttons / tile / screens ──────────────────────────►    │
                                                                                   │ pure decisions
   PayloadReducer · RingDecisions · SchedulePlanner · TimerLogic · SleepPhaseDetector
                                                                                   │
   WatchStore (DataStore JSON, device-protected) ◄── state + AlarmManager plan ─────┤
   AlarmRegistrar (setAlarmClock / exact idle) ◄────────────────────────────────────┤
   EngineHosts: ring + smart-wake services, test vibration, tile, complication ◄────┤
   PhoneLink: MSG_WATCH_RINGING / SNOOZE / DISMISS, SMART_WAKE_TRIGGER, ◄─────────────┘
              WATCH_TIMERS / WATCH_STOPWATCH items, TIMER_COMMAND
```

`WatchEngine` is the single entry point for every change. Each change is decided by pure,
unit-tested code, stored atomically together with the new AlarmManager plan, and then carried out
(non-cancellable): alarms registered, due rings started, messages sent, tile and complication
refreshed.

## Alarm ownership and rings

- The phone computes occurrences. Every alarm with `watchMode != PHONE_ONLY`, enabled, is
  registered on the watch with `setAlarmClock` (`SchedulePlanner`) for each of its upcoming
  occurrences (`upcomingOccurrences`, about a week; only `nextOccurrenceAt` from older phones, or
  when the next one is more than two weeks away), each its own PendingIntent, so a repeating alarm
  keeps ringing on the watch for days with the phone away or flat. Past occurrences are dropped,
  every ALARMS item replaces the set (at most 150 at a time, the soonest first); re-planned on
  every ALARMS item, ring change and at boot; an owned occurrence missed by up to 10 minutes
  (watch off) rings at once. Registrations of the former one-per-alarm format are cancelled once.
- `RingDecisions` correlates the watch's own ring and the phone's RING_STARTED by ring id, else by
  (kind, alarm id, occurrence): one occurrence rings once, and one the phone already rang or
  stopped (RING_STARTED / RING_STOPPED, kept 24 h) is never registered or rung again by the watch.
  RING_SNOOZED / RING_STOPPED end a ring. A RING_STARTED right after the watch's own snooze/dismiss
  (within 90 s) is the phone catching up: the watch repeats its answer with the phone's ring id.
  Later RING_STARTEDs ring again (awake check, the phone's re-ring). Phone rings take over the
  watch's own ring of the occurrence (label, missions, snooze rules).
- Whenever a ring starts sounding on the watch — its own schedule, snooze or smart wake (ring id
  null until the phone's is known) or a phone RING_STARTED it rings (with the phone's ring id) —
  the watch sends MSG_WATCH_RINGING, and only then (not when it repeats a snooze or dismiss): the
  phone keeps a WATCH_ONLY alarm silent on that confirmation alone.
- Unanswered rings do what the phone would (`RingPolicy`: the alarm's `autoAction` and snooze
  settings with SnoozePolicy) a minute after the ring duration (the phone's own action normally
  arrives first): snooze (shorter each time with DECREASING) while `snoozeMaxCount` allows —
  counted over every snooze of the ring, by hand or automatic — else go quiet. Snooze by hand
  follows the same limit and lengths. Rings without synced settings (phone naps, calendar and
  location alarms) snooze like the phone's defaults (at most 3 times); timers go quiet; rings
  stored by older versions keep the former rule.
- Missions: math and shake run on the watch (`WATCH_SUPPORTED_MISSIONS`) with the difficulty and
  count set on the phone (`missionConfigs`; MissionDefaults only when absent), harder after each
  snooze with SnoozeMode.HARDER_EACH_TIME (a phone ring's are already raised for its snoozes).
  Math by difficulty: sums to 20, two-digit sums / small products, "23 × 7 + 45",
  "27 × 18 + 92" (multiple choice); shake: the shake strength rises with the difficulty. Others show
  "Finish the mission on your phone" and the watch keeps going until the phone reports the stop.
  If the phone cannot be reached, the watch asks for its own missions instead (math when none
  apply), so a ring is never impossible to stop. Missions are never skipped from a notification:
  the ring and "Snoozed until …" notifications offer Dismiss only for rings without missions, and
  `WatchEngine.dismiss` (notification buttons) refuses a ring that has them — only the ring screen
  ends it, after its missions (`dismissAfterMissions`).
- Test vibration (MSG_TEST_VIBRATION from the phone's watch screen): the alarm vibration for a few
  seconds and a brief "Test" screen (notification with a full-screen intent,
  `TestVibrationActivity`); no ring, nothing stored, skipped while an alarm rings. A phone TEST
  ring (the phone's "test alarm") is an ordinary phone ring on the watch.
- Ring path components are `directBootAware`; state is in device-protected storage.
- `WatchRingService` (foreground `systemExempted`, falls back to `mediaPlayback`): USAGE_ALARM
  vibration in the alarm's pattern (`VibrationWaveforms`), optional tone (default alarm sound,
  ToneGenerator fallback), wake lock, full-screen ring screen, ongoing activity. A phone message
  that must start it while Android refuses a background foreground start schedules a 0.5 s exact
  alarm ("kick") that starts it instead.
- A way back to a ring: Wear OS 5 and 6 let the user swipe the ring notification away while the
  watch keeps vibrating (and the ring screen is not in Recents). Its delete intent
  (`RingActionReceiver.ACTION_RING_REMOVED` → `WatchEngine.ringNotificationRemoved`) posts it
  again, with its full-screen intent and the ring screen where Android allows it, but only while
  that ring still sounds (`RingRules.repostsRemovedNotification`): never after it ended, snoozed or
  gave way to another ring, so the service's own removal never brings it back. While something
  rings, Home starts with "Ringing – open", which opens the ring screen.

## Timers and stopwatch synced with the phone

Protocol: `shared:wearprotocol` ClockSync.kt; phone side: feature:connected `PhoneClockSync`.
The phone's watch-sync setting turns all of it off (the phone removes its items and ignores the
watch's).

- **The watch's own timers** stay the watch's: they run, ring and are stopped here, also with the
  phone away. After every change the engine publishes them (`WATCH_TIMERS`: id, length, state,
  wall-clock end, remaining while paused, `updatedAt`; no names) — `WatchEngine.publishClocks`,
  the latest stored state, only when it changed, retried with the next change if the write
  failed. The phone shows them under "On watch" and sends `MSG_TIMER_COMMAND`s, which
  `WatchEngine.timerCommand` carries out with the watch's own engine calls: pause / resume /
  delete like the timer list, +1 min and Stop on a ringing timer like its ring screen
  (`RingDecisions.userSnooze` / `userDismiss`: the ring ends; Stop removes the timer), Reset = back
  to its full length, paused. A ringing watch timer never tells the phone it rings.
- **The phone's timers** (`PHONE_TIMERS`, `WatchState.phoneTimers`; deleted item = sync off) are
  listed under "On phone" (`PhoneTimers.shown`: running, paused or up, ringing first; idle ones —
  stopped, reset or not started — stay on the phone), counting down from the phone's end time.
  Tapping one opens `PhoneTimerScreen` (`Routes.PHONE_TIMER`): Stop and +1 min while it is up,
  otherwise Pause / Resume, +1 min and Delete (`phoneTimerActions`; no Reset: a reset timer is
  idle on the phone and would vanish from the watch like a Delete) — each a request to the phone
  (`PhoneCommands.phoneTimer`; "Phone not reachable" when no phone got it); the screen closes when
  the timer stops or leaves the phone's active list. While the phone is out of reach
  (`WatchState.phoneConnected`) or a running timer is a minute past its end without news
  (`WearTimer.isStaleAt`), it shows
  `--:--` and "Not connected" and the buttons are off.
- **A phone timer that is up** rings on the phone only: the phone's RING_STARTED for it is not
  rung here (`WearRingPayload.ringsOnWatch()`), unless it is WATCH_ONLY (the phone stays silent
  for it) or the phone is older. A WATCH_ONLY one rings with +1 min (the phone allows it:
  `snoozeAllowed`) and Stop like the watch's own timers: +1 min snoozes it here for a minute and
  tells the phone (MSG_WATCH_SNOOZE), which runs the timer a minute more; when it is up again,
  that new ring replaces whatever is left of the earlier one (one timer, one ring). For the
  others `OngoingNotifier` posts one notification per ringing
  phone timer (`PhoneTimers.alerts`, tag `wear_phone_timer`) on the channel `wear_phone_timers`
  (high importance, no sound, one 600 ms vibration, only-alert-once) with Stop and +1 min
  (`RingActionReceiver` → the phone) and opening the timers. It goes when the phone stops it, or
  the phone gets out of reach; never for a timer the watch rings itself, nor once the watch's ring
  of it is over (stopped or +1 min, here or on the phone: a handled ring with the timer's id and
  end) while the phone's item still says it is up. No ring ping-pong: each device rings only its
  own timers.
- **The stopwatch** is shared: every change (start, pause, lap, reset) is stamped with the wall
  clock (`StopwatchState.updatedAt`) and published (`WATCH_STOPWATCH`, the run's wall-clock start);
  the phone's copy (`PHONE_STOPWATCH`) is taken over when it is newer, ties going to the phone
  (`StopwatchSync.shouldAdopt`; `StopwatchLogic.fromWear` turns its wall-clock start into this
  boot's elapsed-realtime start). The screen and the ongoing activity follow as for a change here.

## Smart wake

`SmartWakeService` (foreground `health`) runs from the window start (exact alarm, or the phone's
SMART_WAKE_START) to the alarm time: accelerometer at 10 Hz, batched by the sensor hub (a wake-up
accelerometer wakes the watch per batch; otherwise a bounded wake lock), heart rate when allowed,
grouped into 30-s epochs (`EpochAccumulator`). `SleepPhaseDetector` wakes on a movement burst after
a quiet period or heart rate 10 % above the window baseline; the watch rings (unless the alarm is
phone-only) and sends MSG_SMART_WAKE_TRIGGER. Permissions asked in-app: ACTIVITY_RECOGNITION plus
BODY_SENSORS (Wear OS 4–5) or `health.READ_HEART_RATE` (Wear OS 6+), then the background variant.

## Phone requests

`PhoneCommands`: switches are shown flipped at once and snap back if no phone got the message (or
it never confirmed within 30 s); a nap goes to the phone, or becomes a watch nap when it is away —
or when the phone does not sync with the watch (no ALARMS item: watch sync off, or never synced;
the phone would set the nap but send none of its ring messages, so nothing is sent then).
A nap the phone set rings on the watch, too: the request says so (`WearNapRequest.ringOnWatch`:
the phone's nap is never phone-only, so its RING_STARTED comes here), and the watch keeps a backup
(`LocalNap.phoneNap`, `WatchEngine.backUpPhoneNap`) that rings by itself 90 s after the nap's end
(`LocalNap.ringsAt`) unless the phone's ring of it reached the watch first — out of Bluetooth
range, phone flat. A phone RING_STARTED of a nap, or a RING_SNOOZED / STOPPED
whose source id is its time (how the phone names a nap), within 2 minutes of the backup's end
releases it; a backup already ringing gives way to the phone's ring, so the nap rings once. Like
an owned alarm occurrence, the backup rings at most 10 minutes late: a watch that was off or
restarting for longer drops it at its next change unless it rang (the phone rang that nap;
`SchedulePlanner.withoutStaleNapBackup`). The watch's own nap rings however late. The
backup has no notification or Cancel of its own (the phone's nap is the phone's).
"Sync now" sends MSG_REQUEST_SYNC; "Open on phone" uses RemoteActivityHelper with
`io.github.tweeter042.alarmclock://open` (needs that deep link on the phone app).

## Screens, tile, complication

Home (while something rings "Ringing – open" first, then the next alarm, switches, shortcuts,
Nap edge button), Nap (5/10/20/30), Timers (swipe to delete,
tap to pause; the phone's under "On phone"), a phone timer, new timer (hours/minutes/seconds
picker), Stopwatch (laps), Watch & sync, the ring screen with the math and shake missions, the test
vibration screen. The next alarm (home, tile,
complication) is an alarm's first upcoming occurrence that has not rung yet. `WearTheme` maps the synced `PaletteColors` to the Wear
colour scheme (`PaletteMapper`: black screen, containers lifted to read on black, every text pair
≥ 4.5:1). Squarer shapes and monospace digits for Brutal/Pixel/Terminal/Retro LCD.

Tile "Next alarm": time, label, a switch-off / switch-on button and "Nap 20 min" (LoadActions,
handled once). Complication: SHORT_TEXT "06:30" (12 h: "6:30" + "AM"), LONG_TEXT "06:30 Work",
pushed when the next alarm changes, and when the day or the time zone does (its title says
"Today" / "Tomorrow": `Surfaces` keys on the local date and zone, and `DayChangeReceiver`, an
inexact alarm within 10 minutes after local midnight, refreshes it when nothing else changes).

## Tests

`./gradlew :wear:testDebugUnitTest` — pure logic (ring decisions incl. confirmations, automatic
action and mission settings, the plan of a week of occurrences, payloads, detector on synthetic
data, timers, stopwatch and their conversion for the phone, missions by difficulty, test waveform,
palette contrast for every theme, tile and complication texts), the engine end to end with fakes
(incl. `ClockSyncEngineTest`: publishing, the phone's requests, phone timer rings, last writer
wins), Robolectric for AlarmManager, DataStore, the tile layout and the phone-timer notification,
and Roborazzi screenshots on a round screen (`build/screenshots-out/wear_*.png`, incl. "On phone"
in Minimal, Neon not connected and Thai, and the phone timer screen).

# :wear — Alarm Clock for Galaxy Watch (Wear OS)

The watch app: alarms synced from the phone that also ring on the watch by themselves, nap, timers,
stopwatch, smart wake, a tile and a complication. Wear Compose Material 3; theme, palette and
language follow the phone app. Protocol: `shared:wearprotocol` (phone side: `feature:connected`
`wear/`). Same applicationId and signing key as the phone app.

## How it fits together

```
phone ── DataClient ALARMS / APPEARANCE ──► WatchDataListenerService ─► WatchSync ─┐
      ── RING_STARTED / SNOOZED / STOPPED / SMART_WAKE_START messages ─────────────┤
                                                                                   ▼
AlarmManager ─► WatchAlarmReceiver ─────────────────────────────────────────► WatchEngine
BootReceiver (boot, Direct Boot, update, time/zone change) ───────────────────► (one lock)
Ring screen / notification buttons / tile / screens ──────────────────────────►    │
                                                                                   │ pure decisions
   PayloadReducer · RingDecisions · SchedulePlanner · TimerLogic · SleepPhaseDetector
                                                                                   │
   WatchStore (DataStore JSON, device-protected) ◄── state + AlarmManager plan ─────┤
   AlarmRegistrar (setAlarmClock / exact idle) ◄────────────────────────────────────┤
   EngineHosts: WatchRingService, SmartWakeService, tile, complication, ongoing ◄───┤
   PhoneLink: MSG_WATCH_RINGING / SNOOZE / DISMISS, SMART_WAKE_TRIGGER ◄─────────────┘
```

`WatchEngine` is the single entry point for every change. Each change is decided by pure,
unit-tested code, stored atomically together with the new AlarmManager plan, and then carried out
(non-cancellable): alarms registered, due rings started, messages sent, tile and complication
refreshed.

## Alarm ownership and rings

- The phone computes occurrences. Every alarm with `watchMode != PHONE_ONLY`, enabled, with a
  `nextOccurrenceAt`, is registered on the watch with `setAlarmClock` (`SchedulePlanner`), so it
  rings with the phone away or flat. Re-planned on every ALARMS item, ring change and at boot; an
  owned occurrence missed by up to 10 minutes (watch off) rings at once.
- `RingDecisions` correlates the watch's own ring and the phone's RING_STARTED by ring id, else by
  (kind, alarm id, occurrence): one occurrence rings once. RING_SNOOZED / RING_STOPPED end it. A
  RING_STARTED right after the watch's own snooze/dismiss (within 90 s) is the phone catching up:
  the watch repeats its answer with the phone's ring id. Later RING_STARTEDs ring again (awake
  check, the phone's re-ring).
- Snooze on the watch re-rings from the watch's own alarm; unanswered rings snooze themselves (up to
  3 times, when snoozing is allowed) a minute after the alarm's ring duration, then go quiet.
- Missions: math and shake run on the watch (`WATCH_SUPPORTED_MISSIONS`); others show "Finish the
  mission on your phone" and the watch keeps going until the phone reports the stop. If the phone
  cannot be reached, the watch asks for its own missions instead (math when none apply), so a
  ring is never impossible to stop.
- Ring path components are `directBootAware`; state is in device-protected storage.
- `WatchRingService` (foreground `systemExempted`, falls back to `mediaPlayback`): USAGE_ALARM
  vibration in the alarm's pattern (`VibrationWaveforms`), optional tone (default alarm sound,
  ToneGenerator fallback), wake lock, full-screen ring screen, ongoing activity. A phone message
  that must start it while Android refuses a background foreground start schedules a 0.5 s exact
  alarm ("kick") that starts it instead.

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
it never confirmed within 30 s); a nap goes to the phone, or becomes a watch nap when it is away;
"Sync now" sends MSG_REQUEST_SYNC; "Open on phone" uses RemoteActivityHelper with
`io.github.tweeter042.alarmclock://open` (needs that deep link on the phone app).

## Screens, tile, complication

Home (next alarm, switches, shortcuts, Nap edge button), Nap (5/10/20/30), Timers (swipe to delete,
tap to pause), new timer (hours/minutes/seconds picker), Stopwatch (laps), Watch & sync, the ring
screen with the math and shake missions. `WearTheme` maps the synced `PaletteColors` to the Wear
colour scheme (`PaletteMapper`: black screen, containers lifted to read on black, every text pair
≥ 4.5:1). Squarer shapes and monospace digits for Brutal/Pixel/Terminal/Retro LCD.

Tile "Next alarm": time, label, a switch-off / switch-on button and "Nap 20 min" (LoadActions,
handled once). Complication: SHORT_TEXT "06:30" (12 h: "6:30" + "AM"), LONG_TEXT "06:30 Work",
pushed when the next alarm changes.

## Tests

`./gradlew :wear:testDebugUnitTest` — pure logic (ring decisions, plan, payloads, detector on
synthetic data, timers, stopwatch, missions, palette contrast for every theme, tile and
complication texts), the engine end to end with fakes, Robolectric for AlarmManager, DataStore and
the tile layout, and Roborazzi screenshots on a round screen (`build/screenshots-out/wear_*.png`).

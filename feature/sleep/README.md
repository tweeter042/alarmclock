# feature:sleep

Bedtime reminder (with Do Not Disturb, dimmed SmartThings lights, a battery check and a sleep
log), the 90-minute wake-up calculator, procedurally generated sleep sounds and sleep stats.
Nothing here is on the ring path: every step is guarded, and alarms ring whatever happens here.

## Screens (`sleepGraph(navController)`)

| Route | Screen |
|---|---|
| `SleepRoute` (tab) | Tonight (bedtime → next alarm against the sleep goal, ring chart), last night from Health Connect with its stages, Smart wake status with the Galaxy Watch, the sound playing, and the tools |
| `WakeCalculatorRoute` | "Sleep now" → wake-up times after 4/5/6 cycles (tap = `AlarmEditRoute(presetHour, presetMinute)`); "Wake up at…" → bedtimes (tap = make it the bedtime, with Undo); time to fall asleep (default 15 min, `settings.bedtime.fallAsleepMinutes`, backed up with the settings) |
| `BedtimeSettingsRoute` | enable, time, days, goal, reminder lead, Do Not Disturb (+ access prompt) and "off when the alarm is dismissed", battery check, dim lights (`SmartThingsDevicePicker`, capability `switchLevel`) |
| `SleepSoundsRoute` | 8 sounds, volume, timer 15/30/45/60/90/∞ min, fade-out; choices are kept in `settings.sleepSounds` |
| `SleepStatsRoute` | 7/30 days: sleep per night (Health Connect, else estimated), wake-up time regularity, snoozes, mission time |

Screens are stateless (`XxxScreen(state, actions)`); the `XxxDestination` composables wire the
ViewModels (constructor-injected from `appViewModel { graph -> … }`) and navigation.

## Wiring (:app)

```kotlin
// AppGraphFactory.create(), before the engine (the engine takes the hooks):
val sleep = SleepServices(app, SleepDependencies(data.settings, data.events, { connected.smartHome }) { engineRef.get() }, appScope)
// EngineDependencies(hooks = CompositeEngineHooks(listOf(…, sleep.hooks)), …)
// AlarmClockApplication.onCreate() (works before the first unlock too):
sleep.start()
```

- `start()` creates the channels and keeps the reminder and bedtime registered whenever
  `settings.bedtime` changes. `SleepBootReceiver` re-registers them after reboots, updates and
  clock/time-zone changes; each trigger registers the next one.
- Older builds kept the calculator's time to fall asleep in their own SharedPreferences
  (`sleep_calculator`, credential-encrypted). `calculator/FallAsleepMigration` moves it into
  `settings.bedtime.fallAsleepMinutes` once and deletes the old file: at `start()` (after the
  first unlock; otherwise `SleepBootReceiver` on BOOT_COMPLETED) and before the calculator shows
  the value. Settings that already hold a time of their own keep it.
- `hooks.onRingFinished` turns our Do Not Disturb off when a morning alarm (ALARM / CALENDAR) is
  dismissed. A safety-net trigger does it a few hours after the alarm if that never happens (or at
  the end of the sleep goal when there is no alarm).
- The receivers and the sound service reach everything through `context.appGraph()`.

## Bedtime

`bedtime/BedtimeSchedule` (pure) computes the triggers: a bedtime belongs to the date it falls
on; the reminder is `reminderMinutesBefore` real minutes earlier (0 = bedtime itself notifies);
DST gaps move forward, overlaps use the earlier offset. `BedtimeController` runs them:

- Reminder (channel `sleep_bedtime`): "Bedtime in 30 min", with the alarm time and the sleep it
  leaves; actions **Sleep sounds** (starts the last sound) and **Bedside clock**.
- Bedtime: Do Not Disturb (`DndDecisions`: only if requested, allowed and currently off; priority
  mode when the user's policy lets alarms through, "alarms only" otherwise, so alarms always
  ring), SmartThings lights dimmed slowly to 10 % over 5 minutes
  (`SmartHomeController.dimSlowly`, started within 8 s: feature:connected reads the lights, dims
  only those that are on, a step every 30 s, leaves alone a light switched off or set by hand
  meanwhile and reports a failure with its SmartThings notice), battery check (`BatteryDecisions`: below
  `settings.reliability.lowBatteryPercent` and not charging → "Charge your phone", channel
  `sleep_battery`) and a `SleepLog(bedtimeAt, wakeAt = expected wake)`. Runs once per bedtime.
- Exact while-idle alarms (`setExactAndAllowWhileIdle`, inexact fallback without the permission).

## Sleep sounds

`SleepSoundService` (foreground, `mediaPlayback`) streams procedural audio to an `AudioTrack`
(USAGE_MEDIA, float, stereo, power-saving buffers) from an audio-priority thread:

- `sounds/dsp` (pure, JVM tested): xorshift noise, Paul Kellet's pink filter, leaky-integrator
  brown noise, one-pole/biquad filters; rain (band-limited hiss + randomized droplets), ocean
  (slow wave envelope opening a low-pass), fan (whoosh + 100 Hz motor hum), fireplace (roar +
  clustered crackles + pops), forest night (pink bed + three crickets). `SleepSoundMixer` does
  sample-accurate fades, equal-power crossfades and ducking; output is always finite and ±1.
- Audio focus: an alarm or a call takes focus and stops the sound; short sounds duck it;
  unplugging headphones pauses. Timer: the fade-out ends exactly at the timer end.
- MediaSession (lock screen / One UI media controls, headset keys) and a notification with
  pause, "+15 min" and stop; tapping either opens the sounds screen
  (`MainIntents.ROUTE_SLEEP_SOUNDS`). The UI binds (`BoundSleepSoundPlayer`) for the live state.

## Stats

`stats/SleepStatsCalculator` (pure): Health Connect sessions grouped by the day they end (asleep
stages only); without them, `SleepLog.bedtimeAt` → first dismissed morning alarm (1–16 h);
wake-up time = end of the longest session, else the first dismissed alarm; circular mean and
spread of wake-up times; snoozes and mission time from the event log (timers/tests excluded).

## Tests

JVM: schedule (days, midnight, DST), decisions, controller with fakes, cycles, planning, stats,
noise generators (bounded, NaN-free, spectral slopes, swells, hum, crickets), mixer, timer math,
ViewModels. Robolectric: AlarmManager registrations, notifications, channels, receivers.
Roborazzi: every screen in Minimal (light), Neon (dark), Thai, 200 % font and more themes →
`build/screenshots-out/sleep_*.png`; sheets are drawn with `AppSheetSurface`, exactly as
`AppBottomSheet` draws them.

`SleepTestTags` (public) tags each screen's scrolling list: `HOME` (Sleep tab), `CALCULATOR`,
`BEDTIME`, `SOUNDS`, `STATS`. Other modules' UI tests use them (the :app shell checks the Sleep
tab with `SleepTestTags.HOME`), so the values never change.

Icons come from `AppIcons` (sounds: `SoundCatalog.icon(sound)`, stats: `AppIcons.BarChart`), in
the theme's icon style.

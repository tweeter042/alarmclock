# feature:clock

World clock, timers, stopwatch and the bedside (night) clock. Three bottom-bar tabs and one
full-screen destination, all registered by `NavGraphBuilder.clockGraph(navController)`:

| Route | Screen |
|---|---|
| `WorldClockRoute` | Local time large in the theme's clock face, the saved cities, add / remove / reorder. The top bar opens the bedside clock. |
| `TimerRoute` | New-timer keypad and presets while no timer exists, otherwise the timers (one big ring, or compact cards) and the Galaxy Watch's own timers under "On watch". |
| `StopwatchRoute` | Elapsed time, laps (fastest / slowest), share, Lap/Reset + Start/Pause at the bottom. |
| `BedsideClockRoute` | Immersive night clock: dim, pure black, burn-in shift, red night light, tap for controls. |

Screens are found in tests by `ClockTestTags` (`TIMER`, `STOPWATCH`, `WORLD_CLOCK`, `BEDSIDE`, …).

## Timers and the alarm engine

Every timer action goes through `TimerController` (screen and notification buttons alike). It
applies the pure `TimerTransitions`, saves the timer and keeps the engine in sync exactly as
`core/alarm/README.md` asks:

- start / resume / +1 min → timer `RUNNING` with `endAt` in the repository, then
  `engine.scheduleTimer(id, endAt)`;
- pause / reset / delete → `engine.cancelTimer(id)` (this also stops a ringing timer);
- while a timer rings the engine owns it (`RINGING`, "+1 min" from the ring screen, dismiss →
  `IDLE`). The timer card shows "Time's up" with the time over, Stop and +1 min.

If an engine call fails, the controller asks for `engine.rescheduleAll(…)`: the engine registers
every `RUNNING` timer from the repository on each repair.

## Galaxy Watch (timers and stopwatch synced)

Each device owns the timers it started; the stopwatch is shared (protocol: `shared:wearprotocol`
ClockSync.kt, transport: feature:connected `wear/`).

- **"On watch"** (`TimerScreen`, `TimerUiState.watch`): the watch's own timers from
  `graph.wear.watchTimers()` (`WatchTimers`: the watch's ids, wall-clock `endAt`, `connected`),
  shown with `TimerCard(source = TimerSource.Watch(connected))` after the phone's timers, ringing
  ones first, counting down from `endAt`. No rename and no undo; every button is a request to the
  watch (`graph.wear.sendWatchTimerAction(id, RemoteTimerAction)`: Pause/Resume/Start, +1 min,
  Reset, Delete, and Stop + +1 min while it rings). When no watch got the request, the snackbar
  says the watch is not connected. While the watch is out of reach, or a running timer is a
  minute past its end without news (`WatchTimers.isStale`), the card shows `--:--` and "Not
  connected" and its buttons are off; the header says "Not connected" too. A failing or slow
  bridge never holds the screen back (the section is empty until it answers).
- **The watch's requests for phone timers**: `ClockRemoteControl` (`PhoneClockControl`, built by
  :app and handed to feature:connected) runs them through the same `TimerController` as the
  screen and the notification buttons — PAUSE `pause`, RESUME `start`, ADD_MINUTE `addMinute`,
  RESET `reset`, STOP `stop` (only a ringing timer), DELETE `delete` — so the engine schedules,
  rings and stops the timer and the notification follows. Requests before the engine exists, for
  unknown timers or that do not apply change nothing.
- **Stopwatch**: every change stamps `StopwatchState.updatedAt` (`StopwatchMath.start/pause/lap/
  reset(now)`; calls that change nothing keep the stamp). `StopwatchController.adopt(state)` takes
  over the watch's copy when it is newer (decided atomically with the stored state) and shows the
  notification like a local change; `ClockNotificationSync` keeps it right afterwards too.

## Notifications

- Channels `clock_timers` and `clock_stopwatch` (low importance, silent). Small icon
  `ds_ic_notification`. Tags `clock_timer` (id = `ClockChannels.timerNotificationId(timerId)`)
  and `clock_stopwatch` (id 1), so they never collide with other modules' ids.
- A running timer counts down with the system chronometer (`setWhen(endAt)`,
  `setChronometerCountDown(true)`) and removes itself at `endAt` (`setTimeoutAfter`): the engine's
  ring notification takes over. Buttons: Pause, +1 min, Stop (`TimerActionReceiver`). Paused
  timers show Resume and Stop.
- The stopwatch counts up while running (Pause, Lap) and shows its time when paused (Resume,
  Reset) — `StopwatchActionReceiver`.
- Running ones are ongoing and request Android 16 Live Update promotion
  (`POST_PROMOTED_NOTIFICATIONS`), which One UI shows in the Now Bar.
- The screens and buttons update their notifications themselves. For changes made elsewhere
  (the engine giving a ringing timer another minute, the watch, widgets, a reboot), start
  **`ClockNotificationSync(context, appGraph).start()`** once per process from the Application
  after the user unlocked the phone. It observes `graph.timers` and `graph.stopwatch`.

Both receivers are `directBootAware`, not exported, and run their work in `appGraph.appScope`
(`goAsync`, 9 s budget).

## Stopwatch

`StopwatchState` in `graph.stopwatch` is the only state (epoch-millis start of the running
segment, accumulated time, lap totals), so the stopwatch survives process death and reboots.
`StopwatchMath` holds the pure rules (laps, fastest/slowest, "mm:ss.cc" / "h:mm:ss.cc" readings,
share text). The hero redraws every frame only while running; the flip-clock face shows the
hundredths on their own small card and changes without the flap animation while running. Above
150 % text each lap's time and total stack in one end-aligned column, and the table header stacks
"Lap time" over "Total" by the same rule (`lapsStacked()`), so it always names the columns shown.

## World clock

- `CityCatalog`: 200+ cities with English and Thai names, countries (both languages) and zone
  ids; the first city of a zone is its "primary" city. `CitySearch` finds cities by name (either
  language, accents ignored, Thai as substring), old names ("Saigon", "Bombay"), country, zone id
  ("america/new_york") or offset ("UTC+7", "gmt-3:30"), plus every other region zone of the device
  (old aliases such as "Asia/Calcutta" are left out: their rules equal a covered zone's).
- A city added from the table is saved as `WorldClock(zoneId, label = English name)`; a bare zone
  with a blank label. `ResolvedCity.of(clock)` turns a saved clock back into the localized name
  (custom labels are shown as they are; blank labels use the zone's primary city, else the
  zone id's last segment).
- `WorldTime`: offsets, relative day (city date vs. local date) and day/night, all at the current
  instant, so daylight-saving changes are followed.

## Bedside clock

The destination hides the system bars (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`), keeps the
screen on and sets the window brightness; all of it is restored when the screen is left. The
content is the app theme in its dark palette over a pure-black page (`BackgroundStyle.PureBlack`),
moved to another spot of a 3 × 3 grid every minute (`BurnInShift`, instant with reduce motion).
The red night light draws the content through a colour matrix that keeps only its brightness in
the red channel. Brightness and red light are remembered in a small device-protected preferences
file (`clock_bedside`) — a device setting, not part of backups.

## Tests

`./gradlew :feature:clock:testDebugUnitTest` runs the JVM tests (search, catalog, world-time
math, timer transitions and controller, keypad parsing, stopwatch math and its change stamps,
the watch's requests (`ClockRemoteControlTest`) and stopwatch take-over, bedside rules, view
models incl. the "On watch" section), the Robolectric tests (notification builders in English and
Thai, receivers, the sync) and the Roborazzi screenshots in `build/screenshots-out/` (Minimal
light, Neon dark, Thai, flip stopwatch, analog world clock, Retro LCD timers, 200 % text, timers
"On watch" connected and not connected, timer names that wrap onto two lines in English and, on the
watch's cards at 200 %, in Thai); sheets are drawn with `AppSheetSurface`, exactly as
`AppBottomSheet` draws them. `StopwatchLapHeaderTest` checks the lap header's columns at 100 % and
200 % text.

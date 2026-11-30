# feature:ringing

The full-screen ring experience: `RingActivity` (alarms, naps, tests, calendar and location
alarms, timers, the "Are you awake?" check and the morning screen after dismissing) and
`SunriseActivity` (the sunrise light before an alarm).

## Public API (`RingScreens.kt`, signatures frozen)

```kotlin
RingScreens.ringIntent(context, ringId)                    // explicit intent to RingActivity
RingScreens.sunriseIntent(context, alarmId, occurrenceAt)  // explicit intent to SunriseActivity
RingScreens.wantsScreen(ring)                              // ringing, mission or awake prompt: the screen has it
```

The app's `RingUiLauncher` returns these; core:alarm wraps them in full-screen notifications
(it adds `FLAG_ACTIVITY_NEW_TASK`). Each intent has its own identifier (`ring:<id>`,
`sunrise:<alarm>:<time>`), so PendingIntents of different rings never share extras.
`wantsScreen` (added after the first release) is the screen's own rule (`logic/RingSession`
`isSounding`): the app shell shows its "Ringing · … — Open" banner while it holds, because
RingActivity is not in Recents and the user may have left it with Home.

## RingActivity

- Over the lock screen, turns the screen on, Direct Boot aware, its own task (`singleTask`,
  `taskAffinity`), excluded from Recents. Wrapped in `AlarmClockRingRoot(graph, alarm.appearance)`:
  the alarm's theme, else Settings › ring-screen theme, else the app theme.
- Follows every ring the engine holds (`engine.observeRings()`, `ui/RingViewModel`); the pure
  `logic/RingSelection` picks the ring: the one that sounds is always shown, whichever ring the
  intent named (a queued ring that becomes current after a dismissal is shown next); otherwise
  the ring the intent named, wherever it is — e.g. the later of two snoozed alarms, opened from
  its "Snoozed" notification, shows its snoozed state with "Dismiss now". Commands look the ring
  up with `engine.ring(ringId)`. A full-screen intent may arrive before its ring is published:
  the screen waits up to 5 s (blank, in the window's dark colour), then closes.
- The UI state comes from the pure `logic/RingPresenter` (the engine's rings + the screen's own
  `RingScreenSession` + settings + cached data):

| State | Shows | Actions |
|---|---|---|
| `Ringing` | hero clock, date, label, cached weather, missions | Snooze (or why not: off / none left / missions first), Dismiss, Start mission(s), slide to dismiss |
| `Mission` | "Mission 1 of 2", steps, "Finish to snooze" banner, `MissionRunner` | back = return to the ring view (`abandonMission`) |
| `AwakeCheck` | countdown ring of `responseSeconds` | "I'm awake" (`confirmAwake`) |
| `Timer` | "Time's up", label, time since it ended | "+1 min" (`snooze`), Stop (`dismiss`) |
| `Snoozed` | when it rings again | right after a snooze: a short confirmation, then the screen closes; opened from the snoozed notification: Dismiss now / Start mission, Keep snoozing |
| `AfterDismiss` | greeting, pending awake check, briefing card, routine checklist | Open *app* (auto-opens after 10 s unless the screen is touched), All done, Close |
| `Waiting` / `Finished` | nothing | the activity finishes (opening the alarm's app first if it has nothing else to show) |

- The morning screen appears only when the user dismissed an **alarm or calendar alarm** on
  this screen and it has something to show (`AfterDismissConfig`): the briefing card (cached
  weather and the quote of the day at once, then `graph.briefing.compose(...)` within 8 s, never
  blocking) and/or the checklist (`graph.routine`, ticks are kept for the morning only).
  Calendar event titles stay hidden while the phone is locked ("3 events today. Unlock to see
  them."). A calendar that could not be read (`Briefing.eventsAvailable = false`: no permission,
  nothing cached before the first unlock) shows "Calendar not available" instead of "Nothing on
  your calendar today". Opening the alarm's app asks the system to unlock first.
- While the alarm sounds: the screen stays on, back does nothing, and the volume keys follow
  `alarm.dismiss.volumeButtons` (`logic/VolumeKeyPolicy`: snooze, dismiss — or start the
  missions — or nothing) and never change the volume. During missions and the awake check they
  are swallowed.
- Leaving the screen while the display is on (Home, Recents, another app) leaves a running
  mission (full volume again; anti-cheat restarts the missions). With **anti-cheat** the screen
  is brought back by the engine: `engine.reannounceRing(ringId)` posts its ring notification
  anew (a new full-screen intent) — the system opens the ring screen at once while the phone is
  locked and shows the ring as a heads-up (Snooze / Dismiss, missions open this screen) while it
  is in use; it is asked again each time the display turns on, while the alarm still rings.
  Android does not allow a background activity start, so this is the reliable way back; the
  alarm keeps ringing regardless. The module posts no notifications of its own; the screen
  deletes the `ring_return` channel earlier versions created (`platform/ObsoleteChannels`).
- Accessibility: each state has a pane title ("Wake up. Alarm ringing."), headings, spoken forms
  of times and temperatures, a slide track that TalkBack confirms with a double tap, large
  buttons, reduce motion (no breathing bell, no animated background), 200 % text (information
  scrolls, actions stay; big clocks keep their dp size, and core:designsystem sizes their AM/PM
  label from pixels, so no font-scale wrapper is needed).

## SunriseActivity

The light before an alarm with `sunrise.useScreen`: a sky from night blue through deep red,
orange and warm yellow to daylight (`logic/SunriseMath`, mixed in linear light; ends in cool or
warm daylight per `sunrise.warmToCool`) with a rising sun, the clock (in the alarm's theme, with
colours derived from the sky so it reads in every phase: the sky is its page, the analog dial
included, and it counts as dark or light with the sky) and "Stop sunrise". The window
brightness rises from 1 % to `maxBrightnessPercent` on a quadratic curve over
`durationMinutes`, ending at `EXTRA_OCCURRENCE_AT`. The screen stays on and closes when a ring
of that alarm starts, at the alarm time, or on "Stop sunrise" (the alarm still rings). "Stop
sunrise" first calls `engine.stopSunrise(alarmId, occurrenceAt)` in the application scope — the
engine removes the sunrise notification, never starts that sunrise again and the app stops the
SmartThings light ramp — and closes the screen once that is done (at most 2 s, also if it fails).

## Tests

`./gradlew :feature:ringing:testDebugUnitTest` runs:

- JVM tests of the ring selection and the presenter (every state, kind and configuration), the
  volume keys, the greeting, the sunrise maths and temperatures; ViewModel flows with a fake
  engine that holds several rings (waiting, snoozing, missions to snooze, dismissing into the
  morning screen, queued rings, a snoozed ring that is not the current one, awake check, timers,
  keys, anti-cheat, slow or failing integrations).
- Robolectric tests of both activities (keys, back, keep-screen-on, closing, anti-cheat through
  the engine also when the display turns on, the obsolete channel, sunrise brightness, "Stop
  sunrise" in the engine).
- Roborazzi screenshots in `build/screenshots-out/`: the ring screen in all 12 themes, every
  state in Minimal (light) and Neon (dark), Thai, 200 % text (also the 12-hour hero clock of the
  ring and sunrise screens in Brutal, Flip Clock, Analog and Retro LCD), and the sunrise at
  0/50/100 % (plus the analog, LCD, dot-matrix and neon faces at night and in daylight).

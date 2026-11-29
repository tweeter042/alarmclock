# feature:alarms

The alarm list (the app's home screen), the alarm editor, alarm groups, the sound picker and
naps. Every destination is registered by `NavGraphBuilder.alarmsGraph(navController)`:

| Route | Screen |
|---|---|
| `AlarmsRoute` (tab, start destination) | One UI large title "Alarms" with "Next alarm in 7 h 24 min · Mon 06:30" under it, alarms by group (collapsible, a switch per group) then the others; long press = multi-select with a bulk bar; swipe = delete with Undo; "⋮" = actions sheet (edit, skip next / undo skip, duplicate, test ring, delete); top bar: nap, groups, menu (all on/off, select), settings. |
| `AlarmEditRoute(alarmId, presetHour, presetMinute)` | The editor: time, repeat (days, presets, one date, several dates, shift rotation), label and group, sound (tones, phone sounds, files, playlists, Spotify) and vibration with previews, snooze, dismiss, wake-up missions (`MissionsEditor` from feature:missions), helpers (awake check, smart wake, sunrise, briefing, weather, SmartThings scenes), after dismiss, watch, ring-screen look. `alarmId = 0` creates an alarm. |
| `AlarmGroupsRoute` | Groups: add, rename, colour, reorder, switch on/off, delete (the alarms stay). |

Screens are stateless (`AlarmListScreen(state, actions, …)`, `AlarmEditorScreen(…)`,
`AlarmGroupsScreen(…)`); the `…Route` composables wire the ViewModels (constructor-injected from
`LocalAppGraph`) and navigation. Tests find them by `AlarmsTestTags` (`LIST`, `EDITOR`,
`EDITOR_LIST`, `GROUPS`, `alarm(id)`, `HOVER_CARD`).

Pure logic lives in `model/` and is unit tested: `AlarmListLogic` (sections, order, features,
skips, next ring, bedtime pairing), `AlarmRules` (ranges, `normalize`, `forSaving`),
`EditorReducer` / `EditorValidation`, repeat presets and rotations, nap options, Spotify links.
Occurrences always come from core:model's `AlarmScheduleCalculator`.

## S Pen hover card

Hovering the S Pen over an alarm in the list (or a mouse in Samsung DeX) for about 350 ms shows a
floating card with the alarm's details, without touching it; so does hovering the "Next alarm …"
subtitle. Compose receives S Pen hover as ordinary hover events (`ACTION_HOVER_*` with
`TOOL_TYPE_STYLUS`), so no Samsung SDK is involved and stylus and mouse share one code path.

- The card is core:designsystem's `HoverCardBox` + `AppHoverCard`: above the row when it fits,
  otherwise below, always fully on screen and never over the hovered row. Moving off the row, any
  touch, a scroll, or the row moving or leaving the screen hides it at once. Its window is not
  touchable and the row only watches the pointer, so clicks, long presses, swipes and the switch
  work exactly as without it.
- Text: `details/AlarmDetailsFormatter` (pure; `UiFormatters` for the language, 12/24 h, Thai
  numerals and era): when it rings next (date and countdown) or why it won't (off, its group is
  off), "Snoozed until 06:40" when that ring is the end of a snooze, a skipped ring, the repeat
  rule in words (holiday rule, one date, calendar rule), sound
  with volume and fade-in, vibration, snooze (length, count, style), missions with difficulty
  and count (at most 3 lines), then only the extras that are on (at most 4 lines: deletes itself,
  smart wake, sunrise, watch mode, weather, the bedtime reminder of the night that ends with this
  ring, awake check, briefing, SmartThings scenes, after dismiss, anti-cheat). Longer lists end
  with "+N more"; when the screen has less room than the card needs, `AppHoverCard` folds the
  last lines into "+N more" too (the next ring comes first, so it always shows).
- A row's next ring is the engine's: `AlarmListViewModel` observes `engine.observeRings()` and
  keeps each alarm's snoozed ring (`AlarmListUiState.snoozes`; only snoozes, like the engine's
  next alarm: an awake check rings only if left unanswered). `AlarmListLogic.nextRing` takes the
  earlier of the snooze's end and the alarm's next occurrence (not the occurrence the snoozed
  ring belongs to), so a snoozed daily or one-time alarm shows the same ring as the header.
- The header's card covers any kind of next ring: a list alarm (at the engine's ring time, also a
  snooze), an alarm a calendar rule set (`AlarmListViewModel` observes
  `graph.calendarRules.observe()`; the rule's lead time and days, then its template's settings),
  or a nap.
- The card is an extra for pointer users. TalkBack hears the essentials from the row itself:
  label, time, repeat, indicators and badges as content, and as its state "On, next ring Tuesday
  at 06:30", "On, snoozed until 06:40", "Off", "On, but its group is off". In multi-select the state starts with the
  selection ("Selected, On, next ring …", "Not selected, Off": a custom state description
  replaces TalkBack's own "selected"), and a double tap is announced as "Select" or "Deselect".

## Notes

- New alarms start from `settings.alarmDefaults` at the next round half hour (or the preset
  time from `MainIntents.newAlarm`). Saving always switches the alarm on (`AlarmRules.forSaving`).
- Smart wake always uses the Galaxy Watch (its sensors tell light sleep; nothing on the phone
  does): the editor offers no sensor choice, and `AlarmRules.normalize` turns the retired
  `SmartWakeSource.PHONE` of an older alarm into `WATCH` (feature:connected and feature:sleep
  treat any enabled smart wake as the watch's, so such an alarm works before it is saved again).
- The editor reports back to the list through the list's `SavedStateHandle`
  (`AlarmsResults.SAVED_NEXT_AT`, `DELETED_ALARM`) for the "Alarm set for …" and Undo snackbars.
- Tone and vibration previews play on the alarm stream at the alarm's own volume
  (`sound/TonePreviewPlayer`, `vibration/VibrationPreviewer`); bundled tones come from
  core:alarm's `ToneUris.builtIn`.
- Screenshots (`screenshot/`): list, editor and groups in several themes, Thai, 200 % text,
  sheets, and the hover card (`AlarmsHoverScreenshotTest`: Minimal, Brutal, Neon, Thai at 200 %).
  Popups are separate windows: capture them with `captureScreenRoboImage`.

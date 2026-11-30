# feature:widgets

Everything that reaches the app from outside its own screens: home-screen widgets (Glance), Quick
Settings tiles, app shortcuts, Android's `AlarmClock` intents and the automation entry points
(Samsung Modes & Routines, Tasker, MacroDroid, adb). User documentation of the automation actions:
[`docs/AUTOMATION.md`](../../docs/AUTOMATION.md).

## Public API

`WidgetsApi.refreshAll(context)` (frozen) — call after anything the widgets show may have changed
(the app's engine hook calls it after every reschedule and every finished ring). It redraws the
widgets, asks both tiles to update, republishes the alarm-group shortcuts when they changed,
re-arms the widgets' redraw tick and (Android 15+) the widget picker's generated previews when the
theme or language changed. Bounded (≈8 s worst case), never throws, does nothing before the first
unlock after a reboot.

## Widgets (`glance/`)

| Widget | Sizes | Content |
|---|---|---|
| `NextAlarmWidget` | 2×1 → 4×2 | Next ring in the theme's clock font, day, label, "in 7 h 23 min", Skip (Turn off for one-time alarms), Undo for a skip set on an earlier ring |
| `ClockWidget` | 2×1 → 4×2 | Live `TextClock` (drawn by the app every minute with Thai numerals), date, next alarm |
| `AlarmToggleWidget` | 2×2 → 4×4 | Up to six alarms with switches, as many as fit, then "N more" |
| `NapWidget` | 2×1 → 4×2 | 10 / 20 / 30 minute naps, the pending nap |
| `TimerPresetsWidget` | 2×2 → 4×4 | Preset buttons, running timers counting down (`Chronometer`) |

- Data comes from the `AppGraph` flows inside the composition (live while Glance's session runs);
  pure mappers in `model/` (`NextAlarmMapper`, `AlarmToggleMapper`, `TimerWidgetMapper`) decide
  what is shown.
- Themes: `theme/WidgetThemeSpec` takes the user's theme, palette (light and dark, so "follow
  system" needs no update), dark mode and high contrast; `WidgetStyle` holds each design
  language's corner radius, outline, hard shadow, label case and fonts. Corners, outline (at
  least 1.5 dp in high contrast), hard shadow and the frosted fill are read from
  core:designsystem's `SurfaceTokens`, never repeated here. Material You with the
  wallpaper palette uses `WidgetColor.Dynamic` roles of the wallpaper tonal palette: following
  the system's dark mode they come from Glance's default (dynamic) theme and the module's
  `widget_dyn_*` colours, which the launcher looks up, so a new wallpaper shows at once; pinned
  light/dark and switch colours (Glance's `Switch` rejects resource colours) are looked up when
  the widget updates. Big times are layouts with the theme's bundled clock font
  (`res/layout/widget_time_*`, `widget_textclock_*`), sized by `TimeFit` (measured with the same
  font file).
- Accent text and icons on the widget (nap time, header icons, "N more") use
  `WidgetColors.readableAccent`: the palette accent where it reaches WCAG AA (4.5:1; 7:1 in high
  contrast where the palette allows) on that variant's background — the frosted panel for Glass —
  otherwise the same hue moved towards black or white (`ColorContrast.ensure`, as the app's own
  accent text). The raw `accent` is only a fill behind `onAccent` (accent buttons, a ringing
  timer's row). `WidgetThemeTest` checks every palette, light and dark.
- Large text (up to 200 %): `glance/WidgetMeasure` measures text, buttons and times at the
  user's font size, and each layout drops what matters least (header, second line, countdown or
  date, a button's label) until the big time is readable; tight buttons lose padding, then text
  size (never below 100 %). Boards at 200 %: `WidgetLargeTextScreenshotTest`.
- Times that change by themselves ("in 7 h 23 min", dates, timers ending) are redrawn by
  `refresh/WidgetTicker`: one non-waking `RTC` alarm at the next moment a text changes.
- Buttons run `ActionCallback`s (`WidgetActions`, unit tested with fakes).
- Previews: generated previews (`providePreview`, published by `refresh/WidgetPreviews`) and a
  static `previewLayout` for older pickers.

## Tiles (`tile/`)

`NextAlarmTileService` (next ring; tap → `SkipNextConfirmActivity`, a themed bottom sheet, or the
alarm list for naps/calendar alarms/snoozes) and `NapTileService` (20-minute nap, on while a nap
is set, toggleable). Both are active tiles updated through `requestListeningState`; long-press
opens the alarm list (`TilePreferencesActivity`). Every "open the alarms" entry point (widgets,
tiles, the skip sheet, `SHOW_ALARMS`) uses `alarmListIntent` (`MainIntents.ROUTE_ALARMS`).

## Shortcuts (`shortcut/`, `res/xml/widget_shortcuts.xml`)

Static: New alarm, Nap 20 min, Timer, Stopwatch, Bedside clock (MainActivity through
`MainIntents` extras; the nap runs the `START_NAP` automation action). Dynamic: one shortcut per
alarm group that switches it on or off (`AppShortcuts`). **Integration:** every launcher
`<activity-alias>` in the app manifest needs
`<meta-data android:name="android.app.shortcuts" android:resource="@xml/widget_shortcuts" />`.

## AlarmClock intents (`intent/`)

`AlarmClockIntentActivity` (translucent): `SET_ALARM`, `SET_TIMER`, `DISMISS_ALARM`,
`SNOOZE_ALARM`, `DISMISS_TIMER` (`AlarmClockApi.PROTECTED_ACTIONS`; the caller needs `SET_ALARM`).
`SHOW_ALARMS` / `SHOW_TIMERS` need no permission and go to their own small activity,
`ShowAlarmClockScreens`, which only opens the alarm list or the timers and ignores any other
action. Never point an `<activity-alias>` without a permission at `AlarmClockIntentActivity`: an
alias does not inherit its target's permission. The activity also refuses requests addressed to
any other component name, and `EntryPointsTest` checks the manifest. `AlarmClockIntentParser` is
pure; `AlarmClockCommandHandler` works on the repositories and the engine; replies are toasts, or
the voice assistant's answer in voice interaction mode.

## Automation (`automation/`)

`AutomationReceiver` (broadcasts) and `AutomationActivity` (confirms with a toast; also the
target of the shortcuts) run `AutomationExecutor` after `AutomationActionParser` validated the
request. Both require `SET_ALARM` from the caller; the launcher starts the app's own shortcuts as
the app, which holds it. `SET_ALARM` is a normal permission, so it keeps out apps that do not
declare it, not apps that do (docs/AUTOMATION.md says so to users). `ENABLE_ALL_ALARMS` restores
exactly what `DISABLE_ALL_ALARMS` switched off (`AutomationMemory`).

## Tests

`./gradlew :feature:widgets:testDebugUnitTest` — parsers, handlers, mappers, ticks and theme on
the JVM; shortcuts, tiles, texts (EN/TH) and the entry points with Robolectric; Roborazzi boards
of the real Glance output (`GlanceAppWidget.compose` → `RemoteViews.apply`) in Minimal, Neon,
Thai, Thai numerals and all 12 themes (also in high contrast), plus the skip sheet, in
`build/screenshots-out/`.

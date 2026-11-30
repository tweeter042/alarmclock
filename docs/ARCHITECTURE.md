# Alarm Clock — Architecture & Engineering Guide

This is the contract every contributor (human or agent) follows. Read it fully before changing code.
Product requirements: [`docs/SPEC.md`](SPEC.md).

## 1. Product context

- Personal app, **sideloaded** (no Play Store). Target device: **Samsung Galaxy S24 Ultra, Android 17 (API 37), One UI 9**.
  Companion **Wear OS app for Galaxy Watch5**.
- Languages: **English (default)** and **Thai**. Every user-visible string exists in both.
- Twelve themes (design languages), each with ≥4 palettes, light/dark; user-selectable fonts (Thai-capable).
- Reliability is the #1 requirement: an alarm that does not ring is a total failure.
  Must survive Samsung battery optimization / Device care, reboots (incl. Direct Boot), time-zone changes.

## 2. Toolchain (verified working in this repo)

| Item | Version / value |
|---|---|
| Gradle | 9.9.3 (wrapper) |
| AGP | 9.5.3 — **built-in Kotlin**: never apply `org.jetbrains.kotlin.android` |
| Kotlin | 2.4.21 (Compose compiler + serialization plugins same version) |
| KSP | 2.3.14 (Room only) |
| compileSdk | 37 minor 2 (`compileSdk { version = release(37) { minorApiLevel = 2 } }`) — set in root build |
| targetSdk | 36 (deliberate: Android 16 behaviour is well understood; runs on Android 17) |
| minSdk | 34 phone modules; 33 for `:core:model`, `:shared:wearprotocol`, `:wear` |
| Java | 17 bytecode, JDK 21 runtime |
| Compose BOM | 2026.11.01 (Compose 1.13, Material3 1.5, icons-extended 1.7.8) |

Shared Android config lives in the **root `build.gradle.kts`** (`subprojects { pluginManager.withPlugin(...) }`).
Module build files only add plugins, `namespace` and dependencies. Applying `alias(libs.plugins.kotlin.compose)`
enables Compose and adds the BOM + core Compose deps automatically.

Dependencies come from `gradle/libs.versions.toml`. If a module needs a new library, add it **inside that
module's marked block** in the `[libraries]` section (e.g. under `# [feature-missions]`) so parallel edits
merge cleanly. Prefer libraries already in the catalog.

### Build commands

```bash
export ANDROID_HOME=/opt/android-sdk
./gradlew :feature:alarms:compileDebugKotlin --console=plain -q   # fast compile check of one module
./gradlew :feature:alarms:testDebugUnitTest --console=plain -q    # unit/Robolectric tests of one module
./gradlew :app:assembleDebug :wear:assembleDebug --console=plain -q
./gradlew lintDebug                                                 # MissingTranslation is an error
```

- The machine has 4 CPUs and ~15 GB RAM shared by up to two builds: always pass `--max-workers=2`.
- Maven Central sometimes answers **HTTP 429** through the proxy: wait ~30 s and re-run; it is not a code error.
- The build cache is on (`org.gradle.caching=true`), so clones share compiled outputs via `~/.gradle`.

## 3. Modules

```
:app                      Application, MainActivity, NavHost, AppGraph wiring, hooks, changelog asset
:wear                     Wear OS app (Galaxy Watch5), same applicationId as :app
:core:model               Pure domain: models, settings, theme/font catalogs, service + repository
                          interfaces, AppGraph, schedule calculator. No Android UI, no I/O.
:core:data                Room (device-protected storage), DataStore settings, SecretStore, backup, changelog
:core:alarm               The alarm engine: AlarmManager scheduling, receivers, ring foreground service,
                          audio/vibration, notifications, reliability checker, guard service, watchdog
:core:designsystem        Theme system (12 themes), palettes, fonts (bundled TTF), components, clock faces
:core:ui                  Navigation routes, LocalAppGraph, shared composables (formatters, pickers,
                          permission helpers, scaffolds built on designsystem)
:shared:wearprotocol      Phone⇄watch Data Layer paths + JSON payloads
:feature:missions         Wake-up missions (math, shake, QR/barcode, photo, steps, typing, memory, S Pen
                          handwriting), asset registration, MissionsEditor/MissionRunner
:feature:alarms           Alarm list, editor, groups, sound picker, nap
:feature:ringing          RingActivity (ring UI, missions host, awake check, after-dismiss routine),
                          SunriseActivity
:feature:clock            World clock, timers, stopwatch, bedside/night clock
:feature:sleep            Bedtime reminder, wake-time calculator, sleep sounds, sleep stats, DND
:feature:integrations     Weather (Open-Meteo), holidays, calendar alarms, location alarms, TTS +
                          briefing, quotes, news
:feature:connected        SmartThings, Galaxy Watch bridge (phone side), Health Connect, music apps
:feature:widgets          Glance widgets, Quick Settings tiles, app shortcuts, AlarmClock intents,
                          automation (Routines) entry points
:feature:settings         All settings screens, onboarding, health check + Samsung setup wizard,
                          backup UI, about/changelog/what's new/licences
```

Dependency rules (acyclic, enforced by build files):

- `core:model` ← everything. `core:data` → model. `core:alarm` → model, data. `core:designsystem` → model.
- `core:ui` → model (api), designsystem (api). Every feature → `core:ui`.
- `shared:wearprotocol` → model (api). Feature→core edges besides `core:ui`: `alarms → core:alarm`
  (bundled tone URIs), `connected → shared:wearprotocol` (phone side of the watch bridge).
- Allowed feature→feature edges: `alarms → missions, connected, integrations`; `ringing → missions`;
  `sleep → connected`.
  No other feature-to-feature dependencies. Cross-feature navigation uses routes from `core:ui`.
- `:app` depends on everything. `:wear` → model, wearprotocol.

Package root: `io.github.tweeter042.alarmclock`. Module namespace = root + module path
(e.g. `io.github.tweeter042.alarmclock.feature.alarms`).

## 4. Contracts (do not break)

### 4.1 `core:model`

- `alarm/` — `Alarm` and all nested configs, `RepeatRule`, `MissionConfig`, `ActiveRing`, `NextAlarm`,
  `PreAlarmEvent`, **`AlarmScheduleCalculator`** (the only place occurrence times are computed),
  `SnoozePolicy`, `BuiltInTones`.
- `entity/` — groups, holidays, calendar rules, location alarms, timers, stopwatch, world clocks, event log,
  routine items, mission assets, `ScheduledTrigger`.
- `settings/AppSettings` — one serializable document; add fields **with defaults** only.
- `theme/` — `ThemeId`, `PaletteColors` (ARGB longs, shared with Wear), `ThemeCatalog`,
  `AppIconVariant` + `AppIconController` (launcher icon aliases). `font/FontCatalog`.
- `time/` — `AlarmTime`, `IsoDays`. `format/LocalizedFormat`. `util/LocalizedError`.
- `service/` — interfaces for weather, holidays, calendar, SmartThings, wear bridge, Health Connect, music,
  speech, briefing, quotes, news, backup, changelog, `BuildInfo`.
- `engine/` — `AlarmEngine`, `AlarmEngineHooks`, `RingUiLauncher`, `ReliabilityChecker` (+ health items).
- `repository/` — repository interfaces + engine-internal `RingStateStore`, `ScheduleLedger`.
- `AppGraph` — the manual DI graph. `util/ModelJson` — the one JSON config (ignoreUnknownKeys, discriminator "type").

Changing `core:model`: only additive, source-compatible changes (new optional fields/defaults, new interface
members **with default implementations**). Anything else must be raised in your final report instead.

### 4.2 Frozen cross-feature APIs (signatures fixed; implementations are yours)

- `feature/missions/MissionsApi.kt`: `MissionsEditor(...)`, `MissionRunner(...)`, `requiredPermissions(...)`.
- `feature/connected/ConnectedApi.kt`: `SmartThingsScenePicker`, `SmartThingsDevicePicker`, `MusicAppPicker`.
- `feature/ringing/RingScreens.kt`: `RingScreens.ringIntent/sunriseIntent` + extras.
- `feature/widgets/WidgetsApi.kt`: `WidgetsApi.refreshAll(context)`.
- `fun NavGraphBuilder.<feature>Graph(navController: NavHostController)` of every feature with
  screens in the main activity: `alarmsGraph`, `clockGraph`, `sleepGraph`, `integrationsGraph`,
  `connectedGraph`, `missionsGraph`, `settingsGraph` (ringing and widgets have none).

Contract additions after the first release (all additive: interface members have defaults, new
fields have defaults that reproduce the old behaviour; details in the KDoc and module READMEs):

- `AlarmEngine` (core:model, implemented by `DefaultAlarmEngine`):
  - `observeRings(): Flow<List<ActiveRing>>` — every ring the engine holds (persisted), current
    first, then waiting, then parked (snoozed / awake check) by due time; `observeRing(ringId)`
    and `ring(ringId)` for one ring. The defaults only know `activeRing`.
  - `snooze(ringId, minutes): Boolean` — custom length (1–60, clamped) with the rules of
    `snooze(ringId)`; a mission-to-snooze refusal is not remembered; TIMER: runs again for
    `minutes`. Used for `AlarmClock.ACTION_SNOOZE_ALARM` + `EXTRA_ALARM_SNOOZE_DURATION`.
  - `reannounceRing(ringId)` — re-posts the engine's ring notification (new full-screen intent)
    while that ring sounds; non-blocking (anti-cheat on the ring screen).
  - `stopSunrise(alarmId, occurrenceAt)` — removes that occurrence's sunrise screen notification,
    never starts that sunrise again, calls `AlarmEngineHooks.onSunriseStopped(alarmId,
    occurrenceAt)` (the app stops the SmartThings ramp); the alarm still rings.
- `WearBridge.confirmsRinging` / `watchRinging(): Flow<String>` (ring ids the watch reports
  ringing) — see §6 WATCH_ONLY.
- `ActiveRing.sourceFinished = false` — the engine switched off (or deleted) the ring's one-time
  alarm at the dismissal that started its awake check; such a ring is not cancelled because its
  alarm is off or gone.
- `MusicLauncher.spotifyPlaying(): Flow<Boolean>` — whether the Spotify playback the engine
  started still plays on this phone (feature:connected watches the media session); the engine
  plays its own tone again when it stops. Default: empty (not watched).
- `Alarm.deleteAfterDismiss = false` — one-time alarm deleted by the engine after a terminal
  outcome (dismissed, also on the watch or in advance; auto-stopped; missed), never while
  snoozed, never if it repeats.
- `Briefing.eventsAvailable = true` (false: the calendar could not be read).
- `SmartHomeController.dimSlowly(deviceIds, percent, minutes)` — bedtime lights: the lights that
  are on dim slowly to `percent` (a step every 30 s; never switched on or brightened; a light
  changed by hand is left alone); returns once started, the implementation reports failures.
  Default: `setLevel` at once. feature:connected implements it with a foreground service;
  feature:sleep calls it at bedtime.
- `BedtimeSettings.fallAsleepMinutes = 15` (0–60, `validFallAsleepMinutes`), backed up with the
  settings.
- Smart wake uses the Galaxy Watch only: an enabled `SmartWakeConfig` always means the watch.
  `SmartWakeSource.PHONE` is no longer offered and stays only so that alarms and backups saved
  with it still decode (treated like `WATCH`; the editor saves `WATCH`).
- User palettes: `AppearanceSettings.customPalettes = emptyList()` of `CustomPalette` (theme, name,
  `PaletteKeyColors` for light and dark; core:model `theme/CustomPalettes.kt`). A user palette's id
  (`custom:…`) carries the palette, so `ThemeCatalog.palette(themeId, paletteId)` resolves it in
  every module and on the watch without the settings; the theme's builder derives its roles.
  core:designsystem `PaletteRules` holds the contrast rules (built-in palettes and the editor).
  An edited palette therefore gets a new id: the palette editor (feature:settings
  `PaletteEditorViewModel`, `PaletteUsers`) moves every stored use of the old id to it — the
  appearance settings, the alarm defaults, each alarm's own ring look and the calendar / location
  alarm templates — or, when the palette is deleted, to the theme's default palette. A new place
  that stores a palette id must be added there.
- Health check: `HealthItemId.SMARTTHINGS` (the SmartThings connection, optional; code with an
  exhaustive `when` over `HealthItemId`, like feature:settings `HealthCopy`, names it) and
  `LocalizedError.needsUserAction = false` (true: trying again cannot work until the user acts;
  `SmartThingsException` sets it for rejected or expired credentials, which the check reports as
  an error, other failures as a warning). core:alarm `DefaultReliabilityChecker` takes an optional
  `smartHome` (:app passes a stand-in that creates SmartThings on first use).
- core:alarm `ToneUris.builtIn(context, toneId)` — stable `android.resource://<pkg>/raw/tone_<id>`
  URIs of the bundled tones; core:alarm keeps `@raw/tone_*` from resource shrinking.
- `SmartHomeController.connection: Flow<SmartHomeConnection>` (core:model `NOT_SET_UP`, `PAUSED`,
  `CONNECTED`, `SIGN_IN_AGAIN`): the connection as its setup screen shows it, read from what is
  stored (never a call to the service). Default: from `isConfigured` (CONNECTED / NOT_SET_UP).
  feature:connected answers it from its SmartThings status; feature:settings' Integrations row
  shows it.
- `MissionsEditor(…, onManageHandwriting: (() -> Unit)? = null)` (feature:missions): the S Pen
  mission's model row offers Manage (opens `HandwritingModelsRoute`) once the model is there;
  null keeps the old editor. The alarm editor passes it.
- `RingScreens.wantsScreen(ring)` (feature:ringing): whether a ring has something on the ring
  screen (ringing, a mission, the "Are you awake?" prompt); the app shell's "Ringing" banner
  uses it.
- Calendar choices that survive a restore (calendar ids are numbered by each phone's calendar
  provider; feature/integrations/README.md *Calendar choices after a restore*):
  - core:model `entity/CalendarChoice.kt`: `CalendarIdentity` (id, account type and name, owner
    account, display name), `CalendarChoiceState` (`OK`, `RESTORED`, `CHOOSE_AGAIN`) and
    `CalendarAlarmRule.restoredFrom(samePhone)`; `CalendarAlarmRule.calendars = emptyList()` /
    `calendarState = OK`, `HolidaySettings.calendars` / `calendarState` (+ `restoredFrom`). A rule
    in `RESTORED` from another phone or in `CHOOSE_AGAIN` has no calendar ids (every calendar), so
    the engine needs nothing new; holidays are imported only in `OK`.
  - `AppSettings.deviceId = ""` — the phone the settings are used on (core:data `BackupDeviceId`,
    now public; :app writes it at every start), device state like the rest: an Android restore
    compares it with this phone, a JSON restore keeps this phone's.
  - `CalendarInfo.accountType` / `ownerAccount` (default blank).
  - feature:integrations: `IntegrationServices(…, calendarRules = null, calendarIdsAreThisPhones =
    { true })`, its `calendarChoices` (`CalendarChoiceKeeper`) and `findRestoredCalendars()` (:app
    calls it whenever the app comes to the foreground); `DefaultHolidayProvider(…, beforeImport =
    {})`.
- shared:wearprotocol: `WearAlarm.upcomingOccurrences` (≤ 7 within 14 days), `missionConfigs`
  (`WearMission`: type, difficulty, count) on `WearAlarm` and `WearRingPayload`,
  `WearAlarm.autoAction` + snooze settings (`snoozeConfig()`, `autoSnoozeMinutes(count)`),
  `WearRingPayload.snoozeCount`, `MSG_TEST_VIBRATION` + `WearTestVibration`,
  `WearNapRequest.ringOnWatch = false` (a nap the watch asked for and backs up: never phone-only).
- Timers and stopwatch synced with the watch (§4.5):
  - `StopwatchState.updatedAt = 0` (core:model) — when the stopwatch last changed; stamped by
    every change (feature:clock `StopwatchMath`), compared with the watch's copy (newer wins).
  - `WearBridge.watchTimers(): Flow<WatchTimers>` (the watch's own timers as `TimerModel`s with the
    watch's ids, `connected`; `WatchTimers.isStale`) and `WearBridge.sendWatchTimerAction(timerId,
    RemoteTimerAction): Boolean` — defaults: no timers, nothing sent. feature:clock's timer screen
    shows them under "On watch".
  - `PhoneClockControl` (core:model service; `applyTimerAction(timerId, RemoteTimerAction)`,
    `adoptStopwatch(StopwatchState)`, both returning false by default; `PhoneClockControl.None`):
    how feature:connected applies the watch's requests without depending on feature:clock. It is
    implemented by feature:clock `ClockRemoteControl` (the same `TimerController` /
    `StopwatchController` as the screens) and wired by :app as `ConnectedDependencies.clock`,
    together with the new optional `ConnectedDependencies.timers` / `stopwatch`.
  - shared:wearprotocol: `WearRingPayload.watchMode` + `ringsOnWatch()`, and ClockSync.kt
    (`WearTimer`, `WearTimersPayload`, `WearTimerCommand`, `WearStopwatchPayload`,
    `StopwatchSync.shouldAdopt`) with their paths.

### 4.3 Module guides (read the one you build on)

- `core/designsystem/README.md` — themes, tokens, components, clock faces, fonts, icons.
- `core/ui/README.md` — `AlarmClockAppRoot` / `AlarmClockRingRoot` (every activity's root),
  `UiFormatters` (time, durations, day names, repeat summaries in EN/TH with Thai numerals and
  Buddhist year), pickers (time/date/duration), permission helpers, `TopLevelActions`,
  `NextAlarmBanner`, `ErrorState` (shows `LocalizedError`), `appViewModel { graph -> … }`.
- `core/alarm/README.md` — how the ring screen, timers, watch bridge and app use the engine.
- Feature modules (`feature/<name>/README.md`: alarms, missions, ringing, clock, sleep,
  integrations, connected, widgets, settings), `shared/wearprotocol/README.md` (paths, payloads,
  compatibility) and `wear/README.md` describe their wiring, manifest entries, notification
  channels and entry points.

Opening the main activity from anywhere: `core.ui.navigation.MainIntents` —
`main(ctx)`, `openAlarm(ctx, id)`, `openRoute(ctx, MainIntents.ROUTE_*)` (`alarms`, `new_alarm`,
`timer`, `stopwatch`, `bedside`, `sleep`, `sleep_sounds`, `world_clock`, `smartthings`,
`settings`, `reliability`), `newAlarm(ctx, h, m)`. Bottom-bar routes switch tabs (never stacked
twice); the values are persisted in PendingIntents and shortcuts, so never rename one. A link that
would close a screen with unsaved work (the alarm editor, `core.ui.navigation.UnsavedWork`) brings
that screen back and lets it ask "Discard changes?" first.
Onboarding ends by setting `settings.onboardingCompleted = true` (the shell switches to the alarm
list). Top-level screens put `TopLevelActions(navController)` in `AppScaffold(actions = …)`; the
bottom bar belongs to the shell, and so does the "Ringing · <label or time> — Open" banner above
it (on every screen, at the bottom edge where there is no bar) while `engine.activeRing` wants its
ring screen (`RingScreens.wantsScreen`): RingActivity is not in Recents, so after Home the banner
and the ring notification lead back to it. Launcher entries are `<activity-alias>`es (one per
`AppIconVariant`); app shortcuts meta-data goes on every alias. Notification small icon for every
module: `@drawable/ds_ic_notification` (core:designsystem). core:alarm, which may not depend on the
design system, uses `@drawable/engine_ic_notification`, which `:app` resolves to
`ds_ic_notification` (`app/src/main/res/values/notification_icons.xml`); the watch uses
`@drawable/wear_ic_notification` (the same artwork).

### 4.4 Dependency access

- In Compose: `val graph = LocalAppGraph.current`. Outside Compose: `context.appGraph()` (both from core:ui).
- ViewModels: `viewModel { MyViewModel(graph.alarms, graph.engine) }` (androidx `viewModel(initializer)`),
  constructor-inject only the members you need (keeps them testable with fakes).
- No DI framework, no global mutable singletons besides what `AppGraph` exposes.

### 4.5 Galaxy Watch Data Layer (`shared:wearprotocol`)

Phone and watch apps share applicationId and signing key. State is DataClient items (synced again
after a reconnect), events are MessageClient messages (best effort); every payload is JSON
(`WearCodec`, `ModelJson`). Protocol changes are additive only: new optional fields (old payloads
still decode) and new paths (older builds ignore them). Every path a device receives must be
covered by its listener service's manifest filter: the watch's `WatchDataListenerService` takes
every `/alarmclock` item and message; the phone's `PhoneWearListenerService` every `/alarmclock`
message and the watch items listed by exact path.

| Path | Kind | Direction | Payload |
|---|---|---|---|
| `/alarmclock/alarms` | item | phone → watch | `WearAlarmsPayload` (removed while watch sync is off) |
| `/alarmclock/appearance` | item | phone → watch | `WearAppearancePayload` |
| `/alarmclock/phone-timers` | item | phone → watch | `WearTimersPayload`: the phone's own timers |
| `/alarmclock/phone-stopwatch` | item | phone → watch | `WearStopwatchPayload`: the phone's copy of the stopwatch |
| `/alarmclock/watch-timers` | item | watch → phone | `WearTimersPayload`: the watch's own timers |
| `/alarmclock/watch-stopwatch` | item | watch → phone | `WearStopwatchPayload`: the watch's copy of the stopwatch |
| `/alarmclock/msg/ring-started`, `ring-snoozed`, `ring-stopped` | message | phone → watch | `WearRingPayload`, `WearRingSnoozed`, `WearRingStopped` |
| `/alarmclock/msg/smart-wake-start`, `test-vibration` | message | phone → watch | `WearSmartWakeRequest`, `WearTestVibration` |
| `/alarmclock/msg/watch-snooze`, `watch-dismiss`, `watch-ringing` | message | watch → phone | `WearRingAction` |
| `/alarmclock/msg/smart-wake-trigger`, `request-sync`, `toggle-alarm`, `nap` | message | watch → phone | `WearSmartWakeTrigger`, empty, `WearToggleAlarm`, `WearNapRequest` |
| `/alarmclock/msg/timer-command` | message | to the timer's owner | `WearTimerCommand` |

Capabilities: `alarmclock_phone` (phone app), `alarmclock_watch` (watch app).

Naps: a nap set on the watch is asked of the phone (`WearNapRequest`, `ringOnWatch`), which sets
it and tells the watch when it rings or stops; the watch keeps a backup that rings 90 s after the
nap's end if that news never came, at most 10 minutes late (a watch that was off meanwhile drops
it). Without the phone's `/alarmclock/alarms` item (watch sync off, or never synced) the phone
would send no ring messages, so the watch sends no request: the nap is the watch's alone.

Timers and the stopwatch: each device owns the timers it started (they run and ring there, also
with the other device away), publishes them after every change and shows the other's in its timer
screen ("On phone" / "On watch"), counting down from their wall-clock end — "Not connected" while
the owner is out of reach or a running one is a minute past its end without news. Requests
(pause, resume, +1 min, reset, delete, stop) go to the owner, which applies them like its own
buttons (engine scheduling, notifications, rings) and publishes the result. The watch sends no
reset: it lists only the phone's running, paused and ringing timers, so a reset one would vanish.
A timer that is up rings on its owner only; the other device shows it ringing with Stop and "+1
min" (the watch with one notification and one vibration). Exception: with WATCH_ONLY as the alarm
defaults' watch mode, the watch rings a phone timer and the phone starts silent, as for a
WATCH_ONLY alarm (§6; `WearRingPayload.ringsOnWatch()`). The stopwatch is one for both: last
writer wins by `updatedAt`, ties go to the phone. Watch sync off (Settings › Integrations ›
Galaxy Watch › *Sync with the watch*) turns all of it off.

## 5. Engineering conventions

### 5.1 UI

- Use **only `core:designsystem` components and tokens** (`AppTheme.colors`, `AppTheme.shapes`, `AppScaffold`,
  `AppCard`, `AppButton`, `ClockText`, …) so all 12 themes apply everywhere. No hard-coded colours, shapes,
  elevations or font families in feature code.
- Icons come from `AppIcons` (core:designsystem), which draws each theme's icon style (pixel art in
  Pixel); add a missing symbol there. No phone module imports `androidx.compose.material.icons`
  anywhere else (`:app` `ThemedIconsTest` fails otherwise); the watch app has its own UI.
- One UI ergonomics on a 6.8" screen: large collapsing title header, primary actions in the lower half,
  bottom sheets for pickers, FAB bottom-right. Edge-to-edge with correct insets.
- Compose state: `collectAsStateWithLifecycle()`, `rememberSaveable` for form state, no blocking I/O on main.
- Accessibility: every icon-only control has `contentDescription`; touch targets ≥ 48 dp; supports font
  scale up to 200 %; TalkBack order sensible; respect `AccessibilitySettings` (large buttons, reduce motion).
- Details on S Pen / mouse hover: `HoverCardBox` + `AppHoverCard` (core:designsystem). They only watch
  the pointer (the element keeps its gestures) and are an extra for pointer users: the element's own
  semantics must still give TalkBack the essentials.
- Time/date text goes through `core:ui` formatters, which honour 12/24 h, Thai numerals and Buddhist year.

### 5.2 Strings & languages

- No user-visible literal strings in Kotlin. Every string goes in the module's `res/values/strings.xml`
  (English) **and** `res/values-th/strings.xml` (natural, idiomatic Thai — not word-by-word translation).
- Resource names are prefixed per module to avoid collisions in the merged app:
  `model_`, `data_`, `engine_`, `ds_`, `ui_`, `mission_`, `alarms_`, `ring_`, `clock_`, `sleep_`,
  `integ_`, `conn_`, `widget_`, `settings_`, `app_`, `wear_`.
- Use `<plurals>` for counts (Thai uses `other` only). Use positional args (`%1$s`).
- `MissingTranslation` is a lint error.

### 5.3 Reliability rules (ring path)

- Exact alarms via `AlarmManager.setAlarmClock()` for rings, snoozes, naps and timers; pre-alarm triggers via
  `setExactAndAllowWhileIdle`. Permission `USE_EXACT_ALARM` (sideloaded; auto-granted).
- Ring audio uses `AudioAttributes.USAGE_ALARM` (bypasses silent/DND). Always have a fallback tone; if all
  audio fails, vibrate + max-volume `ToneGenerator`.
- Everything the ring path reads lives in **device-protected storage** and every ring-path component is
  `android:directBootAware="true"` (alarms work after a reboot before unlock). WorkManager, SecretStore and
  network are **not** available before unlock — never required for ringing.
- Every scheduled trigger is recorded in `ScheduleLedger`; the engine self-verifies and repairs (watchdog,
  app start, boot, time change, package replaced).
- Never let an exception in an integration (weather, SmartThings, TTS, watch) stop or delay a ring:
  wrap hooks with timeouts and catch-all logging.
- Every component that touches `DataGraph` data (activities, receivers, services, workers, tiles,
  widgets) runs in the app's default process — never set `android:process`: Room/DataStore change
  notifications are per process.
- Errors shown to users implement `core.model.util.LocalizedError` (string resource id), e.g. backup
  failures, so any UI module can display them in English or Thai.
- Persisted URI grants: Android keeps 512 per app and silently drops the oldest beyond that. The
  alarm sounds' read grants belong to feature:alarms' `AlarmSoundAccess` (playlists of at most 100
  songs, at most 500 grants in all, unused ones given back, the rest — the backup folder too —
  taken again so they stay the newest; :app runs it after the first unlock). It gives back only
  grants it recorded taking; another module's grants are its own to release.

### 5.4 Kotlin & architecture

- Coroutines + Flow everywhere; `Dispatchers.IO` for disk/network; structured concurrency (no `GlobalScope`).
- Pure logic goes into plain classes/functions with JVM unit tests. Android framework code is thin.
- Errors: return `Result`/sealed types from services; never crash the UI for a failed integration.
- Logging: `android.util.Log` with tag `AlarmClock/<Area>`; no personal data in logs.
- Security: exported components only where needed (with explicit intent filters); secrets only in
  `SecretStore`; backups exclude secrets.

### 5.5 Testing

- **JVM unit tests** for every piece of logic (schedule, snooze, missions generation/validation, parsers,
  mappers, formatters, view-model state transitions with fakes).
- **Robolectric** (`@RunWith(AndroidJUnit4::class)`, `@Config(sdk = [35])`) for framework-dependent code
  (Room DAOs, AlarmManager scheduling via `ShadowAlarmManager`, notifications, receivers).
- **Roborazzi** screenshots for key composables: `@GraphicsMode(GraphicsMode.Mode.NATIVE)` +
  `captureRoboImage("build/screenshots-out/<name>.png")`, run with
  `-Droborazzi.test.record=true` (or set in the test). Look at the PNGs you produce (they are images you
  can open) to check layout in several themes, light/dark, and with Thai text.
- A module is "done" only when `:module:testDebugUnitTest` passes and `:app:assembleDebug` compiles.

### 5.6 Git

- Small, focused commits with a clear message. Never commit `local.properties`, keystores or secrets.
- Do not put AI model names/identifiers in code, comments, resources, docs or commit messages (the
  About screen reads the model name from untracked `local.properties`, key `aiModelName`).
- End every commit message with the trailer lines given in the agent instructions file in the
  repository root, exactly as written there.

### 5.7 Release build (R8 + resource shrinking)

- `:app` and `:wear` release builds minify with R8 (full mode) and shrink resources. Keep rules live
  in `app/proguard-rules.pro` and `wear/proguard-rules.pro`.
- Anything a library creates by class name needs a rule that keeps the constructor, e.g.
  `-keep class * implements X { <init>(); }`: in full mode a bare `-keep class X` keeps no
  constructor (Glance `ActionCallback`s and ML Kit `ComponentRegistrar`s are covered this way).
  Manifest components, WorkManager workers, Room and `androidx.startup` are kept by their own rules.
- Resources used only by name (no `R.` reference) need a keep file in `res/raw/<prefix>_keep.xml`
  with `tools:keep` (e.g. `@raw/tone_*` in core:alarm, `@array/android_wear_capabilities` in
  feature:connected and :wear). `tools:keep` on a `values/` file is lost in the merge.
- Signing: both apps use the same `keystore.properties` (storeFile, storePassword, keyAlias,
  keyPassword) in the project root; without it the release APKs are unsigned. Phone and watch
  must share applicationId and signing key or the Data Layer does not connect them.
- ABI: the phone release APK packages only `arm64-v8a` native code (`ndk.abiFilters` in the
  release build type), which drops about 70 MB of ML Kit libraries. Debug builds stay universal.

## 6. Engine design (summary; details in core:alarm KDoc)

```
AlarmManager ──► AlarmTriggerReceiver ──► AlarmRingService (FGS, directBootAware)
   ▲                                          │  audio (USAGE_ALARM, fade-in, fallback), vibration,
   │ setAlarmClock / setExactAndAllowWhileIdle │  wake lock, full-screen notification → RingActivity,
   │                                          │  flip/power/volume/media-button actions, auto-stop,
Scheduler ◄── repositories (Flow) ◄── edits   │  TTS (DURING_RING), hooks (watch, SmartThings, widgets)
   │                                          ▼
ScheduleLedger ◄──── IntegrityWatchdog ◄─ ActiveRing state machine (RingStateStore, persisted)
BootReceiver (LOCKED_BOOT_COMPLETED, BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED)
```

- State machine: `RINGING ⇄ MISSION → (dismiss) → AWAKE_CHECK? → FINISHED`, `RINGING → SNOOZED → RINGING`.
- Multiple rings at once are queued (`RingStateStore.enqueue`), never dropped.
- WATCH_ONLY alarms: the phone ring starts silent while a nearby watch rings; unless the watch reports
  snooze/dismiss, the phone rings normally (the user is never left without an alarm). With a bridge that
  confirms ringing (`WearBridge.confirmsRinging`), the watch must report the ring (`watchRinging()`) within
  15 s of the ring start, or the phone rings; confirmed, the phone stays silent for at most 60 s. Bridges
  that do not confirm: silent for 60 s whenever a watch is nearby. No watch, watch sync off, no answer,
  any error: ring at once.
- Missed alarms (device off, process killed) are detected from the ledger + event log; within
  `rebootGraceMinutes` they ring immediately after boot, otherwise a "missed alarm" notification is shown.
  A database restored by Android's backup (new phone, reinstall) brings another install's ring state,
  ledger and running timers: the first start of an install drops them (the engine's install marker
  is in its prefs, which are never backed up), so nothing rings or is reported missed from them.
  The restored settings bring that install's device state too (Samsung settings confirmed there,
  test alarm, backup folder, SmartThings token expiry, onboarding done): the app's backup agent
  (`:app` `backup/RestoreMarkerAgent`, `android:fullBackupOnly` keeps Auto Backup) marks a restore
  and the next start resets that state before the engine runs (`backup/RestoredData`); onboarding
  runs again. The calendar choices (calendar alarm rules, holiday calendars) carry that phone's
  calendar ids: unless the restored settings name this phone (`AppSettings.deviceId`) they are not
  used, and feature:integrations finds the calendars again by their identities once the calendar
  can be read (a rule matches every calendar meanwhile, so it still rings; one that cannot be found
  asks to have its calendars chosen again). A JSON restore does the same (`BackupDocument.deviceId`).

## 7. Samsung (One UI) specifics

- Health check items (`HealthItemId`) cover Android permissions, the optional Galaxy Watch and
  SmartThings connections, plus Samsung settings that cannot be read programmatically (Never
  sleeping apps, Put unused apps to sleep, Recents lock). Those are confirmed by the
  user after we deep-link to the right screen (`ReliabilityChecker.fixIntents` returns ordered candidates,
  Samsung components first, Android fallbacks last).
- Install requires temporarily disabling **Auto Blocker** (Settings › Security and privacy › Auto Blocker).
- S Pen: Air actions media-key presses are handled via a `MediaSession` while ringing
  (`DismissConfig.mediaButton`); the handwriting mission uses ML Kit Digital Ink with stylus detection.
  Hovering the S Pen over an alarm (or the "Next alarm" subtitle) shows its details
  (`feature/alarms/README.md`): Compose gets S Pen hover as ordinary hover events
  (`TOOL_TYPE_STYLUS`), so no Samsung SDK is needed, and a mouse in DeX works the same way.

# feature:connected

SmartThings, the Galaxy Watch bridge (phone side), Health Connect and music apps. Nothing here is
on the ring path: every integration call is bounded by a timeout, never throws, and an alarm rings
whether or not SmartThings, the watch, Health Connect or Spotify answer.

## Wiring (:app)

```kotlin
val connected = ConnectedServices(
    app,
    ConnectedDependencies(
        settings = data.settings, secrets = data.secrets, alarms = data.alarms,
        events = data.events, holidays = data.holidays,
        holidayProvider = holidayProvider,          // optional (feature:integrations)
        engine = { engineOrNull },                  // the engine is built after these services
        timers = data.timers, stopwatch = data.stopwatch,   // shared with the watch (optional)
        clock = ClockRemoteControl(app, data.timers, data.stopwatch, data.settings) { engineOrNull }, // feature:clock
    ),
    appScope,
)
// AppGraph:   smartHome = connected.smartHome, wear = connected.wear, health = connected.health, music = connected.music
// Engine:     CompositeEngineHooks(listOf(…, connected.hooks)); EngineDependencies(wear = connected.wear, music = connected.music)
// Reliability: DefaultReliabilityChecker(app, data, engine, wear = connected.wear, smartHome = connected.smartHome)
// Application: implement ConnectedServicesHost; call connected.start() once the user is unlocked.
```

Construction does no I/O (Direct Boot safe). `start()` creates the notification channels, keeps
the watch in sync (alarms after every reschedule and after a change of the app language, 12/24 h
or numerals — the watch takes those from the alarms item —, appearance on theme changes, timers and
the stopwatch after every change, everything when a watch with the app appears) and schedules the
SmartThings token keep-alive (WorkManager, every 3 days with network). This module's services and activities find the instance through
`ConnectedServicesHost` (or, as a fallback, through the SmartThings controller in the app graph).

## Public API

| API | Notes |
|---|---|
| `SmartThingsScenePicker`, `SmartThingsDevicePicker`, `MusicAppPicker` (frozen, `ConnectedApi.kt`) | Compact outlined fields that open bottom sheets; they read `LocalAppGraph` (smartHome / music). Not configured → "Set up" link (`onOpenSetup`). |
| `connectedGraph(navController)` | `SmartThingsRoute`, `WatchRoute`, `HealthConnectRoute`, `MusicAppsRoute`. |
| `ConnectedServices`, `ConnectedDependencies`, `ConnectedServicesHost`, `ConnectedHooks` | See wiring. |
| `SmartThingsAccount`, `WatchAccount`, `HealthConnectSetup`, `MusicSetup` | Setup APIs of the real implementations (the screens cast `AppGraph` members to them). |
| `SmartThingsException` | Every SmartThings failure; implements `LocalizedError` (EN/TH message; `needsUserAction` for credential problems: rejected or expired token, expired sign-in, missing scopes). |

## SmartThings

- REST (`smartthings/api`): `GET /devices` (paged, `_links.next` on the same host only),
  `GET /locations`, `GET /locations/{id}/rooms` (room names, optional), `GET /scenes`,
  `GET /devices/{id}/status` (a light's `switch` and `switchLevel` level, read from the components
  that offer them: `SmartThingsJson.lightReading`), `POST /scenes/{id}/execute`,
  `POST /devices/{id}/commands` with
  `{"commands":[{"component":"main","capability":"switch","command":"on"}]}`,
  `switchLevel/setLevel [percent]`, `colorTemperature/setColorTemperature [kelvin]` (sent to the
  component that has the capability).
- Personal access token (default): pasted, checked with `GET /locations`; a token SmartThings
  rejects is not kept. Newly created tokens may expire after 24 hours: the screen shows when the
  token was saved, when it may stop working, the last success and the last problem; a 401 is
  reported as "token rejected".
- OAuth (advanced): your own "API Access" app from the SmartThings CLI (`smartthings apps:create`,
  OAuth-In App, scopes `r:devices:* x:devices:* r:scenes:* x:scenes:* r:locations:*`). Sign-in
  opens `https://api.smartthings.com/oauth/authorize` with a random `state`; the redirect comes
  back to `SmartThingsOAuthActivity` (`io.github.tweeter042.alarmclock://smartthings-oauth`, state
  must match) or the user pastes the final URL / code (e.g. redirect `https://httpbin.org/get`).
  Tokens come from `https://auth-global.api.smartthings.com/oauth/token` (HTTP basic auth,
  `authorization_code` / `refresh_token`), are refreshed 5 minutes before expiry and after a 401,
  one refresh at a time (refresh tokens rotate).
- Secrets (tokens, client secret) live in `SecretStore`; the rest in `AppSettings.smartThings`
  and the module's `conn_smartthings` preferences (health, pending state, cached names).
- The health check (Settings › Reliability, core:alarm) calls `testConnection()` while SmartThings
  is connected and switched on: a failure with `needsUserAction` is an error ("connect again"),
  any other a warning; its button opens `SmartThingsRoute`.
- `SmartHomeController.connection` (core:model) comes from the same status the screen shows
  (`SmartThingsStatus.connection`, read from what is stored, never a call to SmartThings):
  `SIGN_IN_AGAIN` once SmartThings refused the token or sign-in (401, 403, expired sign-in) since
  its last success, else `CONNECTED`; `PAUSED` with credentials kept but switched off; otherwise
  `NOT_SET_UP`. Settings › Integrations shows it on its SmartThings row.

## Sunrise lights

`SUNRISE_START` → `SunriseLights.begin` starts `SunriseLightsService` (foreground, type
`specialUse`, subtype `sunrise_lights`), which ramps the alarm's `sunrise.lightDeviceIds` from 1 %
to `maxBrightnessPercent`, every 30 s, ending at the alarm time (`SunriseRamp`, pure), and from
2200 K to 5000 K with `warmToCool` (only for lights that support colour temperature). The first
step that reaches a light switches it on; on/off-only lights switch on at the alarm time. The ramp
jumps to the maximum when the alarm starts ringing early, stops when the ring ends or the
occurrence is no longer pending, and stops on credential problems or three failed steps in a row
(then a `conn_smart_home` notice says so; the alarm rings as usual).

"Stop sunrise" (`AlarmEngine.stopSunrise` → `AlarmEngineHooks.onSunriseStopped(alarmId,
occurrenceAt)` → `SunriseLights.stopOccurrence`) stops the ramp of that occurrence only — also one
that is still starting (reading the lights) — and never starts it again; the lights stay at their
current level (nothing is switched off). The foreground service (or the in-process fallback) ends
with its last ramp. SmartThings is reached through `SunriseLightsBackend` (the controller in the
app, a fake in tests).

## Bedtime lights

`SmartHomeController.dimSlowly(deviceIds, percent, minutes)` (feature:sleep calls it at bedtime:
10 % over 5 minutes) → `LightDimmer.begin` starts `DimLightsService` (foreground, type
`specialUse`, subtype `bedtime_lights`; the app process runs it if the service cannot start) and
returns. The dim reads every light first (`GET /devices/{id}/status`): only lights that are on
and brighter than the target take part, on/off-only lights never. `DimRamp` (pure) steps down
from the brightest of them to the target every 30 s; a step's level is a ceiling, so a dimmer
light waits until the ramp reaches it and none is ever made brighter or switched on (only
`setLevel`, never `on`). Before each step the lights are read again (`DimDecisions`): a light
someone switched off or set by hand (more than 3 % from what the dim set, allowing for a status
that still shows the level before) is left alone from then on, and the dim ends when no light
is left. It is played by `SunriseRunner`, so credential problems stop it at once and three failed
steps in a row too; then a `conn_smart_home` notice ("Lights didn't dim for bedtime … your alarms
are not affected") opens the SmartThings screen. Stop in its notification leaves the lights where
they are.

## Galaxy Watch (phone side)

- DataClient items: `ALARMS` (`WearAlarmsPayload`: every alarm with its occurrences computed like
  the engine — groups, holidays, skip next, handled occurrences and every ring the engine holds —
  as `nextOccurrenceAt` plus `upcomingOccurrences` (the next ones the engine would ring one after
  the other, at most 7 within 14 days; a one-time alarm has one), its missions with their settings
  (`missionConfigs`: type, difficulty, count, in order, phone-only codes left out), what happens
  when nobody answers (`autoAction`, `snoozeEnabled`, `snoozeMaxCount`, snooze mode and steps), and
  repeat summaries in English and Thai) and `APPEARANCE` (theme, palette, dark colours; removed
  when the watch should not follow the phone). Unchanged payloads are not pushed again; sync off
  removes the alarms. Thirty alarms with a week of occurrences each stay well below 40 KB.
- Messages to reachable watches with `alarmclock_watch`: ring started (with the ring's missions,
  difficulty already raised for its snoozes, and its snooze count) / snoozed / stopped (not for
  `PHONE_ONLY` alarms), smart-wake start (for every alarm with smart wake on: it always uses the
  watch, also with the retired `SmartWakeSource.PHONE`), and the test vibration
  (`MSG_TEST_VIBRATION`: a short buzz and a "Test" screen on the watch, no ring). Snoozed /
  stopped name the alarm and occurrence from the ring the bridge saw start or, after the phone
  app restarted, from the rings the engine holds (`observeRings`), so the watch can also stop a
  ring it started itself.
- Ring confirmations (WATCH_ONLY): `confirmsRinging` is true (every watch `refreshNodes` reports
  runs this app; without one the engine rings at once). `MSG_WATCH_RINGING` from the watch comes
  out of `watchRinging()` as the phone's ring id — taken from the message, or (the watch rang from
  its own schedule) the ring of that alarm and occurrence, waited for in the background for up to
  20 s when it has not started yet. No replay: only reports that arrive while the engine listens
  count.
- Timers and the stopwatch (`PhoneClockSync`, protocol `shared:wearprotocol` ClockSync.kt; all of
  it off while watch sync is off — both items are then removed and the watch's items and requests
  ignored):
  - The phone's own timers (`PHONE_TIMERS`: id, label, length, state, wall-clock `endAt` while
    running or ringing, remaining while paused, `updatedAt` per timer) and its stopwatch
    (`PHONE_STOPWATCH`: running since, accumulated, laps, `updatedAt`) are published from the
    repositories after every change — screens, notifications, the engine ringing a timer, widgets
    (300 ms debounce, unchanged items are not pushed; again when a watch comes into reach).
  - The watch's own timers (`WATCH_TIMERS`, read from `onDataChanged` and at start, when sync is
    switched on and when a watch comes into reach) come out of `WearBridge.watchTimers()` for the
    phone's timer screen ("On watch"): connected while the watch that wrote them is in reach (nodes
    re-checked every minute while shown). `sendWatchTimerAction` sends `MSG_TIMER_COMMAND` to that
    watch (false when it cannot be reached). With several watches, the latest publisher is shown.
  - The watch's requests for phone timers (`MSG_TIMER_COMMAND`, `WatchDecision.TimerAction`) and
    its newer stopwatch (`WATCH_STOPWATCH`, `StopwatchSync.shouldAdopt`: last writer wins, ties go
    to the phone, so an echo never bounces back) go to `ConnectedDependencies.clock`
    (`PhoneClockControl`, feature:clock's `ClockRemoteControl`): the same code as the timer and
    stopwatch screens, so the engine schedules / rings / stops timers and the notifications follow.
  - Ring payloads carry the ring's `watchMode`: a phone timer then rings on the watch only when it
    is WATCH_ONLY — with `snoozeAllowed`, so the watch offers +1 min (its MSG_WATCH_SNOOZE is the
    engine's snooze of a timer: a minute more); otherwise the watch shows it ringing under
    "On phone" with one vibration.
- `PhoneWearListenerService` (path prefix `/alarmclock`): snooze, dismiss
  (`DISMISSED_ON_WATCH`; matched among every ring the engine holds, by ring id, else by alarm +
  occurrence, waiting up to 20 s for the phone's ring), ringing, smart-wake trigger (only for a
  pending occurrence inside its window), request sync, alarm on/off, nap (one the watch rings too
  — `WearNapRequest.ringOnWatch` — is never phone-only: the alarm defaults on phone and watch,
  `WatchMessages.napTemplate`), timer requests; and the
  watch's items `WATCH_TIMERS` / `WATCH_STOPWATCH` (`DATA_CHANGED`, exact paths in the manifest:
  register every new watch item there). Decisions are pure (`WatchMessages`). The watch can
  dismiss only alarms whose missions it can run (math, shake). No callback ever throws.
- `res/values/wear.xml` declares the phone capability `alarmclock_phone`.

## Health Connect

`HealthConnectSleepSource`: availability (`getSdkStatus`), permission
`android.permission.health.READ_SLEEP`, sleep sessions with stages (paged). The privacy rationale
is `HealthPermissionsRationaleActivity` (`ACTION_SHOW_PERMISSIONS_RATIONALE`) and, on Android
14+, the `VIEW_PERMISSION_USAGE` / `HEALTH_PERMISSIONS` activity-alias.

## Music apps

`AppMusicLauncher`: known apps (`MusicApps.KNOWN`) plus every music player (`CATEGORY_APP_MUSIC`),
opened with the playlist link (`ACTION_VIEW` restricted to the app) or its launch intent.
`MusicLinks` normalizes Spotify (`spotify:…`, open.spotify.com, spotify.link) and YouTube Music
links. Experimental `startSpotifyPlayback`: connects to Spotify's `MediaBrowserService`, calls
`playFromUri` (then `playFromMediaId`), and returns true only when the media session reports
PLAYING within 10 s, Do Not Disturb is off and media is not muted (the media volume is raised to
at least half and restored on stop). YouTube Music has no playback API: it is only opened after
dismissing.

## Notifications

Small icon `@drawable/ds_ic_notification`; channels `conn_sunrise` ("SmartThings lights": silent,
the sunrise and bedtime-dim foreground services) and `conn_smart_home` (lights or scene did not
work; tapping it opens the SmartThings screen, `MainIntents.ROUTE_SMARTTHINGS`).

## Tests

`./gradlew :feature:connected:testDebugUnitTest` — SmartThings JSON fixtures, command JSON, token
refresh against a fake OkHttp interceptor, controller and light readings, sunrise ramp, runner and
"stop sunrise" (virtual time), the bedtime dim (`DimRampTest`: plan, per-light decisions,
commander; `LightDimmerTest`: lights off or changed by hand, failures and the notice, Stop), wear
payloads and the occurrence lists (repeating, one-time, rotation, holidays,
skip next, handled), the bridge (Robolectric for the EN/TH summaries), watch message decisions and
handler (confirmations, timer requests), the timer and stopwatch sync (`PhoneClockSyncTest`:
publishing, sync off, the watch's timers and connection, requests both ways, last writer wins,
catch-up), notices, Health Connect mapping, music links and launcher, engine hooks,
view models, and Roborazzi screenshots
(`build/screenshots-out/conn_*.png`: Minimal, Neon, Brutal, Thai).

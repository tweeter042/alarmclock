# feature:settings — settings, health check, onboarding

The settings hub and every screen under it, the alarm health check with its test alarm, the
Samsung setup wizard, backups (manual and automatic), About / What's new / changelog / licences,
and the first-run onboarding. Everything is built on `core:designsystem` and works in all themes,
in English and Thai, and at 200 % text size.

## Wiring (:app)

```kotlin
NavHost(...) { settingsGraph(navController) }      // registers every destination below

class AlarmClockApplication : Application(), Configuration.Provider {
    override fun onCreate() {
        ...
        if (isUserUnlocked()) {
            // Keeps the automatic-backup job in step with the settings (also after a restore).
            AutoBackupScheduler.start(this, appGraph.settings, appGraph.appScope)
        }
    }
}
```

- WorkManager: `AutoBackupScheduler` and `AutoBackupWorker` use the default WorkManager, which
  initializes on demand through the Application's `Configuration.Provider` (its startup initializer
  is removed for Direct Boot). Nothing is scheduled before the first unlock. Once queued, the
  periodic job survives reboots; the Backup screen also syncs the job itself whenever it changes.
- Manifest (merged): `VIBRATE` and `MODIFY_AUDIO_SETTINGS` (tone and vibration previews),
  `POST_NOTIFICATIONS` (asked for by onboarding; used for repeated automatic-backup failures).
- Notification channel: `settings_backup` (small icon `@drawable/ds_ic_notification`).
- Onboarding ends by setting `settings.onboardingCompleted = true`; the shell then switches to the
  alarm list. Back moves to the previous onboarding page; on the first page it is left to the shell.

## Destinations

| Route (`core.ui.navigation`) | Screen | `AppGraph` members it reads |
|---|---|---|
| `SettingsRoute` | Hub: grouped entries, the health score and a banner for critical issues | settings, reliability, routine, buildInfo |
| `AppearanceRoute` | Theme gallery, palette (built-in and the user's own), dark mode, fonts (incl. imported), text size, ring screen, app icon | settings, appIcons |
| `PaletteEditorRoute(paletteId)` | Create (blank id: from the current palette) or edit a user palette: name, the theme's key colours for light and dark with a colour picker, live previews, contrast check (`PaletteRules`); saving selects it and moves whatever used the old version (the app and ring-screen palettes, the alarm defaults, and through `PaletteUsers` every alarm and calendar or location template whose own ring look uses it), deleting returns all of them to the theme's default palette; save and delete run once and close only the editor | settings, alarms, calendarRules, locationAlarms |
| `LanguageRegionRoute` | Language, time format, first day, year style, numerals, temperature | settings |
| `AlarmDefaultsRoute` | Template for new alarms, with tone / vibration previews and a test ring | settings, engine |
| `ReliabilityRoute` | Health check, fixes, test alarm, integrity report, guard, notices | reliability, engine, settings |
| `SamsungSetupRoute` | Step-by-step One UI setup with illustrations | reliability, engine, settings |
| `BackupRoute` | Export / import (merge or replace), automatic backups to a chosen folder | settings, backup |
| `AccessibilityRoute` | Larger buttons, high contrast, reduced motion, haptics, text size | settings |
| `MorningRoutineSettingsRoute` | Routine items (add, rename, reorder), quotes, news feed test | routine, settings, news |
| `IntegrationsRoute` | Status of weather, holidays, calendar, location, smart home, watch, health, music; SmartThings reads Connected, Paused, Not connected or New sign-in needed (`SmartHomeController.connection`) | settings and those services |
| `AboutRoute` | Version, AI disclaimer, What's new, links | buildInfo, changelog, appIcons, settings |
| `ChangelogRoute` | Every version, newest first | changelog, buildInfo |
| `LicensesRoute` | Open-source licences (texts from `assets/licenses/settings/`) | — |
| `OnboardingRoute` | Language, theme, permissions, Samsung, watch, done | settings, reliability |

Every screen's `onBack` (its back arrow) acts only while that screen is the resumed one
(`dropUnlessResumed`), so a double tap or a tap during the closing animation leaves one screen,
not two; the palette editor closes itself after Save / Delete only while it is still on top.

Links out of the module: Reliability and the Samsung wizard open `WatchRoute`; Reliability's
SmartThings item opens `SmartThingsRoute`; the hub's Sleep entry opens `BedtimeSettingsRoute`; its
Handwriting recognition entry (Alarms group) opens feature:missions' `HandwritingModelsRoute`, where
the S Pen mission's English and Thai models are downloaded or deleted.

## Health check

`ReliabilityChecker.check()` items are scored by `HealthScore`: required items weigh 3, optional
ones 1; OK / confirmed earn full points, warnings half, errors and unconfirmed manual steps none.
Any required error makes the level CRITICAL (a banner on the hub). Fix intents are tried in order
until one resolves; intents without `FLAG_ACTIVITY_NEW_TASK` are launched for a result. The
Galaxy Watch and SmartThings items have no fix intents: their buttons (`HealthAction.OPEN_WATCH`,
`OPEN_SMARTTHINGS`) navigate to the app's own screens. The check runs again when the screen
resumes. The test alarm rings through `engine` (`RingKind.TEST`) in 10 s and then asks "Did it
ring?"; the answer is stored in `settings.reliability.lastTestOk`.

## Backups

Manual exports are named `alarm-clock-backup-YYYY-MM-DD.json` (outside the automatic backups'
pruning pattern of `core:data`). Automatic backups write to a folder picked with the Storage
Access Framework; the permission is persisted and released when another folder is chosen. The
unique periodic work `settings_auto_backup` runs every 1, 2, 3, 7, 14 or 30 days when the battery is not low,
retries with exponential back-off and reports a failure after three attempts.

## Tests

Use `SettingsTestTags` (e.g. `SettingsTestTags.ONBOARDING`, `RELIABILITY`, `CHANGELOG`) to find
this module's screens in app tests. Module tests:

```
./gradlew :feature:settings:testDebugUnitTest --console=plain -q --max-workers=2
```

They include Roborazzi screenshots (Minimal light, Neon dark, Thai, 200 % text) written to
`feature/settings/build/screenshots-out/`.

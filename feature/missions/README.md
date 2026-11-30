# feature:missions

Wake-up missions: math, shake, QR code / barcode, photo, steps, typing, memory and S Pen
handwriting, the editor for an alarm's missions, and the screens to register QR codes / photo
objects, practise a mission and manage the handwriting models.

## Public API (`MissionsApi.kt`, signatures frozen)

```kotlin
// Alarm editor (feature:alarms): a plain Column, so it can sit inside the editor's scroll.
MissionsEditor(
    missions = alarm.missions,
    onChange = { alarm = alarm.copy(missions = it) },
    onManageAssets = { navController.navigate(MissionAssetsRoute) },
    onTryMission = { navController.navigate(missionPreviewRoute(it)) },
    onManageHandwriting = { navController.navigate(HandwritingModelsRoute) },   // optional
)

// Ring screen (feature:ringing): one mission at a time, keyed by its position.
key(index) {
    MissionRunner(
        mission = alarm.missions[index],
        difficulty = effectiveDifficulty,          // may be raised by snoozes
        onInteraction = { engine.onMissionInteraction(ringId) },
        onSolved = { scope.launch { engine.completeMission(ringId) } },
    )
}

requiredPermissions(mission)   // CAMERA for BARCODE/PHOTO, ACTIVITY_RECOGNITION for STEPS
missionPreviewRoute(mission)   // MissionPreviewRoute with the ModelJson-encoded mission
```

- `MissionRunner` fills the space it gets and keeps its controls in the lower half. It does not
  add status/navigation-bar insets (the host does); it pads for the keyboard itself. Give it as
  much height as you can: the math keys are extra large from about 720 dp, and in a short
  window or with 200 % text the keys, the memory board and the progress ring shrink; as a last
  resort the content scrolls, starting at the controls (OK, "Switch to a math mission").
- `onSolved` is called exactly once per completion. `onInteraction` is called for presses and
  for sensor progress (shakes, steps, carrying the phone with the camera open), at most a few
  times per second.
- Progress survives configuration changes. If the host keeps showing the runner after a
  completion (same settings, no `key`), the mission starts over after 2.5 s.
- Routes registered by `missionsGraph`: `MissionAssetsRoute`, `MissionPreviewRoute`,
  `HandwritingModelsRoute` (opened from Settings › Handwriting recognition, feature:settings,
  and from the S Pen mission's settings in the editor).
- The S Pen mission's settings show the model for the app language: Download while it is missing,
  Manage once it is there (when `onManageHandwriting` is given, an optional parameter added after
  the first release: without it no Manage is offered). Manage closes the sheet and opens the
  handwriting models screen (both languages, delete, download); the editor looks at the model
  again whenever it comes back.

## Never locked out

- **Safety escape:** after five minutes on a mission, or at once when it cannot run (no camera,
  camera permission denied, sensor missing, no registered photo object, phone not unlocked since
  a restart), the runner offers "Switch to a math mission" (three EXPERT problems).
- **Handwriting** falls back to typing when the model for the app language ("en-US" or "th") is
  not downloaded, recognition fails, or the phone is locked since a restart.
- **Steps** count with the hardware step detector *and* an accelerometer step detector; the
  larger count wins, so a silent sensor or a denied permission never blocks the mission.
- **QR code:** with no codes chosen (or all of them deleted since) any code works.
  **Photo:** with no objects chosen (or deleted) any registered object works.

## Direct Boot

The ring screen can run before the first unlock after a restart. ML Kit is not used then (its
start-up provider only runs after unlock, and it must not be initialised twice), so camera
missions offer math and handwriting becomes typing until the user unlocks. Reference photos are
stored in device-protected storage so the photo mission can show them at any time.

## Inside

- `logic/` pure Kotlin, unit tested: math generator, typing sentences and text normalisation
  (whitespace, case, NFC, zero-width characters, Thai SARA AM and mark order), memory
  sequences, label similarity, shake / step / movement detectors, the editor reducer, rules.
- `platform/` the device behind small interfaces (`MissionPlatform`: sensors, CameraX, ML Kit
  labeling and digital ink, photo files). Tests provide fakes through `LocalMissionPlatform`.
- `ui/` the runner (`runner/`), editor (`editor/`), screens (`assets/`, `preview/`,
  `handwriting/`) built only from core:designsystem components and tokens.

## Tests

`./gradlew :feature:missions:testDebugUnitTest` runs the JVM and Robolectric tests and writes
Roborazzi screenshots (Minimal light, Brutal light, Neon dark, Thai, 200 % font) to
`build/screenshots-out/`; the editor's sheets are drawn with `AppSheetSurface`, exactly as
`AppBottomSheet` draws them.

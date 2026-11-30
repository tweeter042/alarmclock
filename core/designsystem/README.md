# core:designsystem

Everything that decides how the app looks: 12 design languages (themes), their palettes, the
bundled fonts, the themed components and the clock faces. Feature modules build their UI **only**
from what is in here, so every screen automatically works in all 12 themes, light/dark, Thai and
English, large fonts, high contrast and reduce motion.

## Applying the theme

```kotlin
val settings by graph.settings.settings.collectAsStateWithLifecycle(AppSettings())
AlarmClockTheme(appearance = settings.appearance, accessibility = settings.accessibility) {
    ThemedSystemBars()   // once per activity: bar icons readable on light/dark themes
    // app content
}
```

| Parameter | Use |
|---|---|
| `appearance` | theme, palette per theme, dark mode (SYSTEM/LIGHT/DARK), body/clock fonts, font scale |
| `accessibility` | high contrast, large buttons, reduce motion, haptics |
| `forceDark` | force dark/light (previews, night clock) |
| `themeOverride` / `paletteOverride` | ring-screen theme (`appearance.ringThemeId`), gallery previews |

Dark-only themes (Terminal, Neon, AMOLED) are always dark. The Material You palette
`DYNAMIC_PALETTE_ID` ("dynamic") uses wallpaper colours. `AlarmClockTheme` also provides a matching
`MaterialTheme`, so stock Material 3 widgets fit, but prefer the `App*` components below.

## Reading tokens

```kotlin
AppTheme.colors.primary          // AppColors: palette roles + card, bar, flipCard, … + .material
AppTheme.typography.titleLarge   // M3 scale + largeTitle, barTitle, sectionLabel, button, clock
AppTheme.shapes.card             // card, button, chip, field, sheet, dialog, track, thumb, …
AppTheme.spacing.screen          // page margin; also card, gutter, listItem, xs…xxxl
AppTheme.motion.spec<Float>()    // durations/easing; Pixel is stepped; reduce motion -> snap
AppTheme.border / AppTheme.shadow / AppTheme.traits / AppTheme.clockFace / AppTheme.iconStyle
```

Never hard-code colours, shapes, elevations or font families. For a custom container use
`Modifier.themedContainer(shape, fill, border, shadow)`; for animations use `AppTheme.motion`.
Loops (pulsing, blinking) must check `AppTheme.motion.ambientEnabled`.

Thai is never letter-spaced or slanted, yet labels are tracked (Paper 0.12 em, Analog 0.1 em).
Text you draw yourself with a theme style goes through `TextStyle.forText(text)` (package
`component`), which drops the tracking and slant when the text has Thai:
`Text(label, style = AppTheme.typography.labelLarge.forText(label))`. Every component here and in
core:ui does so for the text it draws or measures, Thai numerals on clocks and pickers included.

### Category colours

`AppTheme.colors.categorical(count)` returns `count` clearly distinct, opaque colours for
categories (alarm groups, tags, chart series); `categorical(index, count)` picks one (the index
wraps). They come from the theme: its roles first (accent, success, warning, primary, glow, …),
each only if it looks clearly different (CIEDE2000 ≥ 20) from those before it and from the
surface and page; one- or two-hue palettes (Terminal, Game Boy, LCD) continue with the shades,
tints or blends that differ most. The list is prefix-stable, so a category keeps its colour when
`count` grows. Keep `count` fixed per feature (alarm groups use 5) so colours stay put.

### Tokens outside Compose (widgets)

`SurfaceTokens.of(themeId, isDark, highContrast)` gives a design language as plain dp for Glance
widgets, RemoteViews and notifications: `card` / `control` corners (`CornerKind` Square,
Rounded, Pill, Cut, Stepped + `sizeDp`; `uniformRadiusDp` for surfaces that can only round
evenly: pills → `CornerSpec.PILL_RADIUS_DP`, cut corners → a small angular radius, stepped → 0),
`borderWidthDp`, `borderDashed`, `outlineFilledControls`, `shadow` (`SurfaceShadow.None`, `Soft`,
`Hard(xDp, yDp)` — see `hasHardShadow` — or `Glow`) and `frosted`. They are read off the same
definitions as `AppTheme.shapes` / `border` / `shadow`, so never repeat these numbers in widgets.

## Components

| Component | Notes |
|---|---|
| `AppScaffold(title, subtitle, navigationIcon, actions, largeTitle, bottomBar, floatingActionButton, snackbarHostState, animatedBackground, subtitleHoverCard) { padding -> }` | One UI large collapsing title (≈30 % of the screen) over `ThemedBackground`. Content must scroll; apply `padding`. `subtitleHoverCard` floats next to the subtitle while an S Pen or mouse hovers over it; any touch on the screen hides the hover cards in it. |
| `AppTopBar`, `AppBackButton` | Compact bar for sub-screens / full-screen pickers. |
| `AppNavigationBar { AppNavigationItem(selected, onClick, icon, label, selectedIcon, badgeCount) }` | Handles the navigation-bar inset. Labels are always whole and apart: one line at 100 % text (shrinking a little when too long); with larger text they grow only up to 130 % and wrap onto two tight lines between words, the bar growing to fit. TalkBack reads the full label. |
| `AppCard(modifier, variant) { }`, `AppCard(onClick, …) { }` | Variants: `Default`, `Emphasis`, `Outlined`. Sets `LocalContentColor` and `LocalContainerColor`. |
| `AppButton(text, onClick, variant, size, enabled, leadingIcon, trailingIcon)` | `Primary`, `Secondary`, `Tonal`, `Danger`, `Text`; sizes `Small`…`ExtraLarge` (ring screen). Large-buttons setting bumps one size. Buttons (and `AppIconButton`s) adapt to the card they sit on (`LocalContainerColor`): on a primary-filled card (Terminal's Emphasis) the primary button becomes the inverse block, the tonal one an outline and unfilled labels take the card's ink, so nothing melts into the card. |
| `AppIconButton(icon, contentDescription, onClick, variant)`, `AppFab(icon, contentDescription, onClick, text, expanded)` | |
| `AppSwitch`, `AppCheckbox`, `AppRadioButton` | Pass `null` callbacks when the whole row toggles. Terminal's text switch is as wide as the wider of its labels (at least 64 dp), so large text never cuts "[OFF]" and toggling never changes its width. |
| `AppSlider(value, onValueChange, valueRange, steps, label, valueLabel)` | Haptic tick per step. |
| `AppChip`, `AppFilterChip` | |
| `DayOfWeekSelector(selectedDays, onSelectedDaysChange, firstDayOfWeek)` | ISO days (1 = Monday); `firstDayOfWeek = 0` uses the locale. The letters grow with the text only up to 130 %, so two-letter Thai days stay inside their circles. |
| `AppSegmentedButtons(options, selectedIndex, onSelect, enabled, icons)` | Adapts by itself when a label does not fit its equal segment (200 % text, Thai): labels wrap onto two lines between words, otherwise the options stack one per row. Never build your own fallback. |
| `AppListItem`, `SettingsSwitchRow`, `SettingsValueRow`, `SettingsNavRow` | One UI rows: value in the accent colour under the title. Destructive rows: `AppListItem(…, leadingIcon = AppIcons.Delete, leadingIconTone = LeadingIconTone.Danger)`. |
| `LeadingIcon(icon, enabled, tint, tone)` | Icon tile of list rows. `tone = LeadingIconTone.Danger` for destructive rows (delete, reset): a readable error tile/icon pair in every theme. Prefer it to an error `tint`, which can vanish on a theme's tile. |
| `SectionHeader(text, modifier, action)` | The title has priority: it wraps (two lines beside a compact action such as an icon button, else up to three with the action moved below, at the end). |
| `AppTextField(value, onValueChange, label, placeholder, supportingText, errorText, …)` | Label above the field. |
| `AppDialog`, `AppConfirmDialog`, `AppAlertDialog`, `AppBottomSheet` | Pickers belong in bottom sheets. |
| `AppSheetSurface(title, modifier) { }` | The body of `AppBottomSheet` exactly as the sheet draws it (shape, fill, border, drag handle, title, padding, bottom inset); `AppBottomSheet` renders it inside the modal window. Use it to show or screenshot a sheet body without the window (see Screenshots). |
| `AppDivider`, `AppBadge`, `AppLinearProgress(progress or null)`, `ProgressRing(progress) { }` | |
| `EmptyState(icon, title, body, actionLabel, onAction)` | |
| `ThemedBackground(animated) { }` | Glass blobs, scanlines, paper grain, pixel grid, neon grid, … `animated = true` on the ring screen / bedside clock. |
| `AppSnackbarHost(hostState)` | Themed snackbars (AppScaffold uses it). |
| `HoverCardBox(card, enabled, delayMillis) { content }` | S Pen / mouse hover details for `content` (see Hover cards). Never takes a touch; `content` keeps every gesture. |
| `AppHoverCard(title, lines, subtitle, numerals)` with `HoverCardLine(text, icon, emphasized)` | The floating details card: title, subtitle, icon lines (emphasized = accent). Lines that don't fit the height it gets fold into "+N more". |

Icons: `AppIcons.Alarm`, `AppIcons.Add`, … return the Filled/Rounded/Outlined/Sharp variant
matching the theme (sleep sounds and stats: `BarChart`, `Grain`, `BlurOn`, `GraphicEq`, `Waves`,
`Air`, `Fireplace`, `Forest`; keypads: `Backspace`). Pixel (`traits.pixelIcons`) draws them as pixel
art: the sharp symbol rasterised once onto a 16 × 16 grid and redrawn as square cells
(`icon/PixelArtIcons`, cached per symbol). A stock symbol missing here goes through
`AppIcons.themed(icon)`. Add missing symbols here rather than picking styles in features: no phone
module imports `androidx.compose.material.icons` outside `AppIcons` (`:app` `ThemedIconsTest`
checks). Haptics: `val haptics = rememberAppHaptics()` (`click()`, `toggle(on)`,
`tick()`, `confirm()`, `reject()`) respects the user's haptics setting.

## Hover cards (S Pen, mouse)

```kotlin
HoverCardBox(card = { AppHoverCard(title = "06:30", subtitle = "Wake up", lines = lines) }) {
    AlarmRow(…)                       // keeps its clicks, long press, swipe and switch
}
```

- Compose receives S Pen hover as ordinary hover events (`ACTION_HOVER_ENTER/MOVE/EXIT` with
  `TOOL_TYPE_STYLUS`), so no Samsung SDK is needed. `PointerType.Stylus` (and `Eraser`) and
  `PointerType.Mouse` (DeX) take the same path; fingers never show a card (so TalkBack's touch
  exploration doesn't either).
- After `HoverCardDefaults.DelayMillis` (350 ms) of hovering the card floats `Gap` away from the
  content: above it when it fits (the hand holding the pen is below the tip), otherwise below,
  inside the system bars and `ScreenMargin`, never covering the content. It gets at most the
  larger of the two heights, and `AppHoverCard` folds what doesn't fit into "+N more".
- Hidden at once by: the pointer leaving (`Exit`), a press, a scroll (wheel), the content moving
  (list scroll, swipe, the row leaving the screen), any touch on the same `AppScaffold`, and the
  app going to the background.
- The pointer events are only observed (initial pass, never consumed) and the popup window is
  `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`, so nothing underneath changes behaviour. The theme's
  shadow or glow gets transparent room inside the window (`ShadowSpec.extent()`).
- It is an extra for pointer users: the content's own semantics must give TalkBack the essentials.

## Clocks

```kotlin
ClockDisplay(time = now, use24h = is24h, showSeconds = false, numerals = settings.region.numerals,
             size = ClockSize.Hero, faceOverride = null)
ClockText("05:00", size = ClockSize.Large)   // timers, stopwatch, countdowns
```

Faces: `PLAIN`, `SEVEN_SEGMENT` (ghost segments, blinking colon), `FLIP` (split-flap animation),
`ANALOG` (dial style per Analog palette), `PIXEL` (5×7 dot matrix), `TERMINAL` (blinking block
cursor), `NEON_GLOW` (layered glow + warm-up flicker), `SERIF` (editorial rules).
Font-based faces render Thai numerals (๐–๙); seven-segment and dot-matrix faces always draw Arabic
digits like the hardware they imitate. `ClockSize.Compact` is for list rows (analog shows a mini
dial + digits). Big sizes shrink to fit the width. TalkBack reads "Time 7:30 AM".

Clock sizes are in dp and do not follow the font scale. Every derived size (AM/PM, prompts, line
heights) is computed in pixels and converted to sp once: multiplying an sp value would be
distorted by Android's non-linear font scaling (at 200 % the label outgrew the room measured for
it). Clocks need no font-scale wrapper; keep new face code in pixels too.

## Fonts

- 42 bundled families in `res/font/<id>_<weight>.ttf` (`tools/fonts/download_fonts.py`); licences
  in `assets/licenses/fonts/<id>.txt` for the licences screen.
- `FontFamilies.resolve(context, id, themeDefaultId)` handles catalog ids, `FontIds.SYSTEM`,
  `FontIds.THEME_DEFAULT` and `custom:<file>`. Latin-only fonts get a matching Thai partner
  (`FontFamilies.thaiPartners`) as per-glyph fallback.
- `CustomFonts.import(context, uri)` / `list` / `delete` manage user .ttf/.otf files in
  `filesDir/fonts`. Map `CustomFonts.ImportException` to `ds_font_import_*` strings.
  `CustomFont.supportsThai` tells from the file's own character map whether it has Thai letters
  (`Paint.hasGlyph` cannot: it counts the system fallback). Imported fonts get the theme's Thai
  font as per-glyph fallback in every weight, like the bundled Latin fonts:
  `FontFamilies.importedThaiFontId(themeDefaultId)` — the theme font itself when it has Thai, else
  its partner, else Noto Sans Thai; the font picker shows it ("Thai: …").

## Appearance gallery

`ThemePreviewCard(themeId, paletteId, dark, selected, onClick)` renders a live miniature of the
theme; `PaletteSwatches(themeId, selectedPaletteId, dark, onSelect)` lists palettes.
`ThemeInfo.localizedName()`, `localizedDescription()`, `PaletteSpec.localizedName()` pick EN/TH.

## Adding or changing a palette

Palettes live in `core:model` `ThemeDefinitions.kt` (shared with Wear OS). Per-theme builders
derive outlines, ghosts and shadows. The contrast rules are `theme/PaletteRules` (≥ 4.5:1 for every
text pair, ≥ 3:1 for clock digits, icons and status colours on the page, what high contrast must
reach); `PaletteContrastTest` applies them to the catalogue — run
`./gradlew :core:designsystem:testDebugUnitTest`.

## User palettes

Users make their own palettes (feature:settings' palette editor): `core:model` `CustomPalette` is a
theme, a name and key colours for light and dark (`PaletteKeyColors`: page, text, main colour,
accent; `CustomPalettes.keysFor(theme)` — Terminal has no separate text, AMOLED only its colour),
stored in `AppearanceSettings.customPalettes`. The theme's own builder derives every other role
(`ThemeDefinitions.fromKeys`, nudging derived roles until they read well), and the editor refuses
what `PaletteRules` refuses. A user palette's id (`custom:…`) carries the whole palette, so
`ThemeCatalog.palette(themeId, id)` resolves it anywhere — `AlarmClockTheme`, `ThemePreviewCard`,
widgets, notifications, the watch, an alarm's own ring look — without the settings.
`AlarmClockTheme` provides the list as `LocalCustomPalettes`; `PaletteSwatches` shows a theme's
user palettes after its built-in ones.

## Screenshots

`ThemeScreenshotTest`, `ClockFaceScreenshotTest` and `GalleryScreenshotTest` write PNGs to
`build/screenshots-out/` (Roborazzi, Robolectric native graphics). They render with reduce motion
so infinite animations cannot stall the test clock; `AnimatedClockTest` covers the animated paths.
`ThemeScreenshotTest.buttonsOnCards` shows every button variant on every card variant
(`ButtonsOnCardsTest` checks their contrast in every palette).
`ClockLargeTextScreenshotTest`, `SegmentedScreenshotTest` and `ListsScreenshotTest` cover 200 %
text (English and Thai), `CategoricalScreenshotTest` the category colours of every theme.
`ThaiLabelsScreenshotTest` shows Thai in the tracked label styles (field label, overline, slider
value, day letters, FAB, snackbar action, Terminal's text switch) in Paper, Analog and Terminal at
100 and 200 %. `TextSwitchTest` checks Terminal's text switch in English and Thai at 100 and 200 %
(whole labels, one width on and off) and writes `text_switch_*.png`.
`NavigationBarScreenshotTest` shows the bottom bar on a 384 dp wide phone at 100, 130 and 200 %
text in English and Thai (six themes); `NavigationBarLabelsTest` checks the same in all 12
themes (whole labels, gaps, aligned tabs, the 130 % cap, the full size unless a word is wider
than its tab).
`HoverCardScreenshotTest` shows `AppHoverCard` in all 12 themes (light and dark), folded to
"+N more", in Thai at 200 %, and as a real popup over a list: popups are separate windows, so it
uses `captureScreenRoboImage` (every window) instead of capturing the compose root.

Robolectric draws a `ModalBottomSheet`'s wrap-content window blank, so capture sheet bodies with
`AppSheetSurface` over the dimmed page instead of copying the sheet's look:

```kotlin
ThemedBackground(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().background(AppTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
        AppSheetSurface(title = title) { SheetContent() }   // what the sheet's content lambda shows
    }
}
```

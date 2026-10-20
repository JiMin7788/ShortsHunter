# M12 — Design system, overlay v2, alert preview, app icon

Wave 5. Goals: G2 (one design system), G1 (F7 preview, F8), G3 (overlay strings en+ko, plurals). Decision: D13.
Binding reference: `docs/04_DESIGN_SYSTEM.md` (tokens, components, overlay, icon) and `docs/05_LOCALIZATION.md`.

## Owned files
- `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/Theme.kt`, `ui/theme/BrandPalette.kt` (pure ARGB Ints)
- `ui/components/*.kt` (all components of 04 §5 + `formatDuration`)
- `effects/OverlayPresenter.kt`, `effects/AlertPreview.kt`
- `res/values*/strings_overlay.xml`, `res/values*/strings_components.xml` (en `values/` + `values-ko/`)
- `res/values/themes.xml`, `res/values-night/themes.xml`, `res/values-v31/themes.xml` (splash attrs) if needed
- `res/drawable/ic_launcher_foreground.xml`, `res/drawable/ic_launcher_background.xml` (or color), `res/drawable/ic_launcher_monochrome.xml`,
  `res/mipmap-anydpi/ic_launcher.xml`, `res/mipmap-anydpi/ic_launcher_round.xml` (Lead 2026-10-21: no `-v26`, lint ObsoleteSdkInt)
- `AndroidManifest.xml`: only the `android:icon`, `android:roundIcon` and `android:theme` attributes of `<application>`

## Inputs (read-only)
Contracts (`OverlayModel` incl. v2 `AllowanceInfo`), `effects/SirenPlayer.kt`, `effects/VibrationController.kt`,
`ui/settings/SettingsScreen.kt` (current private `SectionHeader`/`SwitchRow`/`IntSliderRow`/`TimeRow` — move their
behavior into `ui/components`, but do NOT edit SettingsScreen.kt; M17 switches it over), `ui/home/HomeScreen.kt`
(current `StatusCard`).

## 1. Theme
- `ShortsHunterTheme(darkTheme: Boolean = isSystemInDarkTheme(), content)` → `MaterialTheme(colorScheme, typography, shapes)`
  with exactly the 04 §2 values (light + dark), shapes 8/16/24, default typography (04 §3).
- `BrandPalette` (pure): ARGB `Int` constants for the alert palette and brand primary (`ALERT_WARNING`, `ALERT_SIREN`,
  `ALERT_SIREN_FLASH`, `ALERT_SLEEP`, `ALERT_INFO`, `ALERT_HINT`, `BRAND_PRIMARY`, `ON_ALERT = white`).
  `Color.kt` builds Compose colors; alert colors in Compose (if ever needed) come from `BrandPalette`.
- `themes.xml`: `Theme.ShortsHunter` (parent `android:Theme.Material.Light.NoActionBar`, night variant
  `android:Theme.Material.NoActionBar`), `android:windowBackground` = background token, transparent status/navigation
  bars; `values-v31`: `android:windowSplashScreenBackground` = background token, `android:windowSplashScreenAnimatedIcon`
  = `@mipmap/ic_launcher` (or foreground). Manifest `android:theme="@style/Theme.ShortsHunter"`.

## 2. Components (`ui/components/`)
Exactly the 04 §5 list with those signatures (you may add `modifier: Modifier = Modifier` last-but-content).
- `IntSliderRow` / `TimeRow` / `SwitchRow` / `SectionHeader` keep the current SettingsScreen behavior
  (commit on release, stepper option, 24 h time picker — Material 3 dialog since FIX2 U5) — copy, then restyle per tokens.
- `StatusCard`: leading icon (`Icons.Filled.CheckCircle` OK / `Icons.Filled.Warning` problem — both in icons-core;
  verify, else use `Check`/`Warning`), clickable only when `onClick != null`, problem = errorContainer.
- `HeroStatusCard(active, title, body, onClick?)`: large shape, primaryContainer when active, errorContainer when not.
- `StatTile(value: String, label: String, positive: Boolean = false)`: value in `headlineSmall`, `secondary` when positive.
- `WeeklyBarChart(values: List<Float>, labels: List<String>, highlightLast: Boolean, contentDescription: String)`:
  Canvas bars scaled to max (all-zero → flat baseline), labels below, `semantics { contentDescription }`.
- `NavRow(label, value?, onClick)`: trailing chevron (`Icons.AutoMirrored.Filled.KeyboardArrowRight`).
- `AppTopBar(title, onBack?)`: `TopAppBar` + back arrow with localized content description.
- `formatDuration(ms: Long): String` (@Composable) → plurals/strings in `strings_components.xml`
  (`duration_hm` "%1$dh %2$dm", `duration_m` plural minutes; ko "%1$d시간 %2$d분" / "%1$d분").
- Every component has a `@Preview` (light + dark) — previews compile only, no tests needed.

## 3. Overlay v2 (`OverlayPresenter`)
- 04 §6: rounded 24 dp card (`GradientDrawable`), 12 dp side margins, top margin = status-bar inset + 8 dp
  (window insets of the overlay window or `status_bar_height` dimen fallback), elevation 8 dp, colors from `BrandPalette`.
- Models: Warning (amber, countdown as today), Siren (red flash 500 ms, steps text + horizontal `ProgressBar`
  walked/total, `total` = first `stepsRemaining` after entering Siren; emergency button outlined white),
  Sleep (sleep indigo), StepsUnavailableHint (hint gray, auto-hide 3 s), AllowanceInfo (info teal, auto-hide 3 s).
- Keep all MVP guarantees: update in place without remove/add, `hide()` idempotent, callbacks cleared on every
  show/hide, `WRAP_CONTENT` non-touch-modal window (P4), emergency tap wired only for Siren with emergencyLeft > 0.
- Strings: convert count strings to `<plurals>` where the count can be 1 (`overlay_siren_steps`,
  `overlay_warning_body`, `overlay_emergency`, `overlay_allowance_body`) per 05 §3 and drop their
  `tools:ignore="PluralsCandidate"`. en + ko.

## 4. Alert preview (`effects/AlertPreview.kt`, android tier)
```kotlin
/** Plays the real siren + vibration pattern for [PREVIEW_MS] so the user can check volume (F7). Main thread. */
class AlertPreview(context: Context) {
    val isPlaying: StateFlow<Boolean>   // kotlinx StateFlow allowed (androidx tier then) — or a listener; your choice, document it
    fun play(volume: Float, vibrationCount: Int)   // restarts if already playing
    fun stop()                                     // idempotent; restores alarm volume (D6 via SirenPlayer.stop)
    companion object { const val PREVIEW_MS = 3_000L }
}
```
Uses `SirenPlayer` and `VibrationController` unchanged (do not edit them). Auto-stops after 3 s.

## 5. App icon
04 §7: adaptive icon vector (background `#3F51B5`, white crosshair ring + rounded play triangle foreground inside the
66 dp safe zone of the 108 dp canvas), monochrome layer, round icon. Manifest `android:icon="@mipmap/ic_launcher"`,
`android:roundIcon="@mipmap/ic_launcher_round"`.

## Acceptance criteria
- AC1 Light/dark color schemes equal 04 §2 (Reviewer compares hex by hex); dynamic color not used.
- AC2 All 04 §5 components exist with the listed signatures and previews; no color literal outside `ui/theme/**`.
- AC3 Overlay: all 5 models styled per §3; MVP behavior unchanged (code review against MVP: in-place update,
  idempotent hide, callback clearing, touch flags, emergency wiring); progress bar total logic correct across
  Siren → Siren updates and a new siren.
- AC4 Preview plays ≤ 3 s, `stop()` restores alarm volume, double play/stop safe, no leak (handler callbacks removed).
- AC5 Overlay + component strings: en + ko, plurals for counts, glossary, CJK/en length limits (05 §3).
- AC6 Icon resources valid (aapt), manifest uses them; app theme applied.
- AC7 `local_verify.sh` green (0 lint errors, 0 Kotlin warnings). Runtime rows: overlay look on device, dark mode,
  icon on launcher, preview audible.

## Out of scope
Applying components to screens (M17), SirenPlayer/VibrationController changes.

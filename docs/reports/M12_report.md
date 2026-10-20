# M12 Agent Report — attempt 1

Branch: `wave5/M12` · Goals served: G1 (F7 preview, F8), G2 (one design system), G3 (overlay + component strings en/ko, plurals)

## Files changed
Paths under `app/src/main/java/com/shortshunter/app/` unless absolute; `res/` = `app/src/main/res/`.
- `ui/theme/BrandPalette.kt` — new, pure tier: ARGB `Int` alert palette + `BRAND_PRIMARY` + `ON_ALERT` (04 §2).
- `ui/theme/Color.kt` — new: `LightColorScheme` / `DarkColorScheme` with every 04 §2 role (+ `onBackground` = `onSurface`).
- `ui/theme/Type.kt` — new: default M3 `Typography()` (system font).
- `ui/theme/Theme.kt` — new: `ShortsHunterTheme(darkTheme = isSystemInDarkTheme(), content)`, shapes 8/16/24, no dynamic color.
- `ui/components/AppTopBar.kt` — new: `AppTopBar(title, onBack?)`.
- `ui/components/SettingsRows.kt` — new: `SectionHeader`, `SwitchRow`, `IntSliderRow`, `TimeRow`, `NavRow` (+ pure `snapToStep`, `sliderSteps`). Behavior copied from SettingsScreen (commit on release, stepper, 24 h `TimePickerDialog`), restyled with tokens.
- `ui/components/Cards.kt` — new: `HeroStatusCard`, `StatusCard`, `StatTile`.
- `ui/components/WeeklyBarChart.kt` — new: Canvas chart (+ pure `barFractions`).
- `ui/components/Duration.kt` — new: `@Composable formatDuration(ms)` (+ pure `durationParts`).
- `ui/components/ThemePreviews.kt` — new: `@ThemePreviews` multipreview (light + dark) and `PreviewFrame`.
- `effects/OverlayPresenter.kt` — rewritten as overlay v2 (04 §6) + pure `CardPlacement`/`cardPlacement` and `SirenProgress`.
- `effects/AlertPreview.kt` — new: F7 3 s preview over `SirenPlayer` + `VibrationController`.
- `res/values/strings_overlay.xml`, `res/values-ko/strings_overlay.xml` — 4 count strings → `<plurals>`, `tools:ignore` dropped, steps-unavailable body shortened to the 05 §3 limits.
- `res/values/strings_components.xml`, `res/values-ko/strings_components.xml` — new.
- `res/values/themes.xml`, `res/values-night/themes.xml` — new: `Theme.ShortsHunter` + window color tokens.
- `res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` — new vectors.
- `res/mipmap-anydpi/ic_launcher.xml`, `ic_launcher_round.xml` — new adaptive icons (background + foreground + monochrome); moved from `mipmap-anydpi-v26` per the Lead's spec/ownership update (minSdk 26).
- `app/src/main/AndroidManifest.xml` — `<application>` `android:icon`, `android:roundIcon` (added), `android:theme` only.
- Tests (new): `app/src/test/java/com/shortshunter/app/ui/theme/ColorSchemeTest.kt` (4), `ui/theme/BrandPaletteTest.kt` (2),
  `ui/components/ComponentLogicTest.kt` (9), `effects/OverlayPresenterTest.kt` (8), `effects/AlertPreviewTest.kt` (5).
- `CLAUDE_CODE_TODO.md` — 4 runtime rows appended (Runtime checks section).

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 schemes = 04 §2, no dynamic color | `ColorSchemeTest.lightScheme_matchesDesignTable` / `darkScheme_matchesDesignTable` (25 roles each, hex table copied from 04 §2), `brandPrimary_isLightPrimary`, `shapes_are8_16_24`; `Theme.kt` never calls `dynamic*ColorScheme` | pass |
| AC2 components + signatures + previews, no color literal outside `ui/theme/**` | All 11 entries of 04 §5 exist with the listed parameter order (+ `modifier` last); each has a `@ThemePreviews` (light + dark) preview; `grep -rnE 'Color\(0x\|Color\.rgb\|"#…"' app/src/main/java` outside `ui/theme/` → no hits. Logic: `ComponentLogicTest.*` (snap, slider steps, bar scaling incl. all-zero baseline, duration split) | pass |
| AC3 overlay 5 models, MVP behavior, progress total | `OverlayPresenter.show` branches for Warning/Siren/Sleep/StepsUnavailableHint/AllowanceInfo with `BrandPalette` colors; in-place update (`updateViewLayout` only when placement changes, never remove/add); `hide()` idempotent (`attached` flag); handler callbacks + `onEmergency` cleared at the start of every `show` (now before `addView`) and in `hide`; window `WRAP_CONTENT` high, `FLAG_NOT_TOUCH_MODAL or FLAG_NOT_FOCUSABLE`; emergency handler wired only for Siren with `emergencyLeft > 0`. Progress: `OverlayPresenterTest.firstSirenUpdate_setsTotal_nothingWalked`, `sirenToSirenUpdates_keepTotal_countWalked`, `reset_thenNewSiren_startsNewTotal`, `higherRemainingWithoutReset_isTreatedAsNewSiren`, `negativeRemaining_isClampedToZero`; placement: `portrait_margins12_topIsInsetPlusGap`, `landscapeWithSideNavBar_…`, `degenerateWidth_…`. Look on device: runtime-only | pass (look: runtime) |
| AC4 preview ≤ 3 s, stop restores, double play/stop, no leak | `AlertPreviewTest.play_startsSirenAndVibration_andSchedulesStopAfter3s`, `autoStop_stopsSirenAndVibration`, `stop_cancelsTimer_andIsIdempotent`, `stopWhenIdle_doesNothing`, `playWhilePlaying_restartsCleanly`. Volume restore = `SirenPlayer.stop()` (D6, unchanged). Timer callback removed in `stop()` (`MainLooperTimer.cancel` → `removeCallbacks`). Audibility: runtime-only | pass (audio: runtime) |
| AC5 strings en + ko, plurals, glossary, length limits | `strings_overlay.xml` / `strings_components.xml` in `values/` + `values-ko/`; plurals `overlay_warning_body`, `overlay_siren_steps`, `overlay_emergency`, `overlay_allowance_body`, `duration_m` (en one/other, ko other); lint `MissingTranslation`/`ExtraTranslation`/`StringFormat*`/`*Quantity` = 0; length script (max counts substituted): longest en title 27/30, body 44/45; ko title 14/16, body 23/24 | pass |
| AC6 icon resources valid, manifest, theme | `assembleDebug` (aapt2 link) OK; `aapt2 dump badging app-debug.apk` → `application: label='ShortsHunter' icon='res/mipmap-anydpi-v21/ic_launcher.xml'` (aapt2 versions the `mipmap-anydpi` source); manifest xmltree has `icon`, `roundIcon`, `theme=@style/Theme.ShortsHunter`; compiled style has day + night entries with splash attrs. Launcher look: runtime-only | pass (launcher: runtime) |
| AC7 verify green | see Verify | pass |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines (tests / lint / kotlin warnings / BUILD):
```
== unit tests: 161/161 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 6 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 11s
```
- Run after merging `main` into `wave5/M12` (161 tests = 133 from main + 28 M12) and a `clean` (a stale incremental resource merge after the folder move broke `processDebugResources` once).
- lint warnings: only the 6 pre-existing dependency/AGP version notices (`ObsoleteSdkInt` gone after the `mipmap-anydpi` move). The 7 Compose `ModifierParameter` warnings caused by the contract parameter order are suppressed per function with the reason.

## Design system checklist (04 §8, items that apply)
- §8.1 no color literal outside `ui/theme/**` / `BrandPalette.kt` in Kotlin (grep clean). Hex values in XML exist only in `res/values*/themes.xml` (window/splash tokens mirrored from 04 §2) and the launcher vectors (icon artwork). `Color.Transparent` (named constant, hides stepper ticks) is the only non-token color in `ui/components`.
- §8.3 component strings come from `strings_components.xml`; preview functions use sample literals (preview-only, never shipped to a screen).
- §8.6 all 5 overlay states use §6 styling (rounded 24 dp `GradientDrawable`, 20 dp padding, 8 dp elevation, palette colors, white 20/16/15 sp text).
- §8.8 text uses onX-on-X pairs (onPrimaryContainer/onErrorContainer/onSurface/onSurfaceVariant); `secondary` on `surfaceContainer` only for the 04 §2-mandated "good" stat numbers and the OK check icon.
- 04 §1 design = function: no placeholder controls; `StatusCard`/`HeroStatusCard` are clickable only with `onClick`.
- 04 §4: touch targets ≥ 48 dp on rows, stepper buttons (Material) and the overlay emergency button.

## Localization checklist (05 §2-§3, if strings changed)
- keys added (en + ko): `components_back`, `components_decrease_description`, `components_increase_description`, `duration_hm`, plurals `duration_m`; `translatable="false"` (values/ only): `components_decrease` (−), `components_increase` (+), `components_time_format`.
- changed: `overlay_warning_body`, `overlay_siren_steps`, `overlay_emergency`, `overlay_allowance_body` → `<plurals>` (en `one`+`other`, ko `other`); `overlay_steps_unavailable_body` shortened (en 56 → 44 chars, ko 31 → 23).
- plurals / placeholders / glossary: positional `%1$d`/`%2$d` identical across locales; read via `getQuantityString` (overlay) and `pluralStringResource` (Compose). Glossary: Shorts/쇼츠, steps/걸음, emergency unlock/긴급 해제, free time/자유 시간, Physical activity permission/신체 활동 권한. ko uses 해요체.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Overlay v2 look on device (margins, status-bar offset, shadow via surface insets, flash, progress, pill button) and P4 pass-through in the side margins / status bar.
- Theme + splash in light/dark, TimePickerDialog accent.
- Launcher icon in masks, themed (monochrome) icon on Android 13+.
- Alert preview audible ≤ 3 s, alarm volume restored (needs M17 wiring + device audio).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M12-R1 Overlay v2: trigger Warning, Siren (walk a few steps), Sleep, StepsUnavailableHint (deny Physical activity), AllowanceInfo (free time > 0) → rounded card 12 dp from the sides, 8 dp below the status bar, shadow visible, colors amber / red↔dark-red every 500 ms / indigo / gray / teal; siren progress bar grows per step; emergency pill outlined white, 50 % alpha with "none left" at 0; hint + info auto-hide after 3 s. Tap the screen in the side margins and on the status bar while the card is up → the app below / status bar receives it (P4).
- M12-R2 Dark mode: switch system dark mode → app window background `#121318`, Android 12+ splash on the background token with the adaptive icon, sleep-time picker accent indigo in light / light indigo in dark.
- M12-R3 Icon: home screen + app drawer show crosshair + play on indigo in circle and rounded-square masks; Android 13+ with themed icons on → monochrome version.
- M12-R4 Alert preview (after M17 wiring): preview at 30 % and 100 % volume → siren + vibration ≤ 3 s; alarm volume slider back to its previous value after auto-stop and after a manual stop; double tap restarts.

## Open questions / assumptions
- Overlay window width: 04 §6 asks for 12 dp side margins and "touches outside the card are never consumed". With the MVP's `MATCH_PARENT` window the margins would belong to our window and swallow touches, so the window is now exactly the card (explicit px width from `WindowMetrics` insets on API 30+, `displayMetrics` + `status_bar_height` fallback below), `y` = status-bar inset + 8 dp, `fitInsetsTypes = 0` on API 30+. Height stays `WRAP_CONTENT`, flags unchanged. Placement is recomputed on every `show()` (rotation applies on the next update).
- Splash attrs are in `values/` and `values-night/themes.xml` with `tools:targetApi="31"` instead of a `values-v31` file: night mode outranks API level in resource selection, so a `values-v31` style would be ignored in dark mode unless a `values-night-v31` copy existed (not owned). Older platforms ignore the unknown attributes.
- `AlertPreview.isPlaying` is a kotlinx `StateFlow<Boolean>` (androidx tier). The internal constructor takes `SirenPort`/`VibrationPort`/`TimerPort` for tests; the public constructor uses the application context (no Activity leak). M17 should call `stop()` in `onDispose` of the settings screen.
- For M17 / Lead: (a) call `enableEdgeToEdge()` in `MainActivity` — the theme makes the bars transparent, and on API 26 only the runtime flag gives dark navigation-bar icons (`windowLightNavigationBar` is API 27); (b) the preview and a running service siren use separate `SirenPlayer` instances that both save/restore `STREAM_ALARM`; if their play windows overlap in a specific order the alarm volume can end at the preview level — hiding the preview button while a siren runs or during a call (P4 spirit) would avoid it. (c) resolved by the Lead: icons now in `mipmap-anydpi`.
- Material 3 roles not listed in 04 §2 (`surfaceContainerHigh/Highest/Low/Lowest`, `inverse*`, …) keep library defaults; the shared components set explicit table colors where M3 would use them (Switch unchecked track, Slider colors, Card containers).
- en `overlay_emergency` keeps the same text for `one` and `other` ("left" is invariant in English); the plural exists for the other locales per spec §3.

## blocked_by
- none

## contract_change_request
- none

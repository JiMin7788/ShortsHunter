# FY2 Agent Report — attempt 1 (FIX2: design system)

Branch: `fix2/FY2` (from main `3406839`, FX2 + FX3 merged) · Source: `docs/reports/RUNTIME_EMULATOR_report.md` §4
U1, U3, U5 (screenshots `c1_settings1_dark.png`, `c8_ko_settings3.png`, `c13_timepicker.png`) · Owned for this
task: `ui/theme/**`, `ui/components/**` (+ `res/values*/strings_components.xml`).

## Issue → change → evidence
| Issue | Change | Evidence |
|---|---|---|
| U1 dark sliders read inverted | `IntSliderRow` colors come from pure `sliderPalette(scheme, showTicks)`: thumb + filled track `primary`, empty track `surfaceVariant` (neutral, same token as the Switch "off" track), ticks `onPrimary` on the filled part / `onSurfaceVariant` on the empty part; stepper rows keep hidden ticks (too dense, M12 decision). Before: empty track `primaryContainer`, which in dark is the saturated indigo `#2A3A9E` next to the pale `#BAC3FF` primary, so an empty slider looked full. Never `secondaryContainer` (green success container here, Material's default inactive track). | `SliderPaletteTest`: `lightScheme_tracksAndTicksReadable`, `darkScheme_tracksAndTicksReadable` (all pairs ≥ 3:1, not secondaryContainer), `emptyPart_isNeutralAndCloserToTheBackgroundThanTheFilledPart` (gray, channel spread ≤ 0x10), `stepperRows_hideTicks`; runtime row |
| U1 audit of other components | `ui/components` uses Card (explicit colors), Switch (unchecked track already `surfaceVariant`; checked = primary), TopAppBar, TextButton, Icon, Slider. Only Slider defaulted to `secondaryContainer`; no progress indicators or chips live in `ui/components`. The M3 `TimePicker` defaults were checked in material3 1.3.1 `TimePickerTokens`: dial `surfaceContainerHighest`, selector `primary`, selected time field `primaryContainer`, unselected `surfaceContainerHighest` (period selector `tertiaryContainer`, unused in 24 h): all brand tokens, so no override needed. | code audit (see "Outside my files") |
| U3 Korean breaks inside words | `ui/theme/Type.kt`: every one of the 15 Material roles keeps its size/weight and gets phrase-based word breaking: body + label roles `BodyLineBreak` = `LineBreak.Paragraph.copy(wordBreak = Phrase)` (high-quality strategy, strict CJK rules); display / headline / title roles `LineBreak.Heading` (balanced, loose, phrase). Word style applies on API 33+ where the platform supports phrase breaking for the locale (Japanese since 33; Android 15's `AUTO` maps Korean to `PHRASE`); below 33 only the break strategy applies, so nothing breaks. | `TypographyTest`: `everyRole_breaksByPhrase`, `bodyAndLabelRoles_useParagraphRules_headingRolesTheHeadingPreset`, `onlyLineBreakingChanged_againstTheMaterialDefaults`; runtime row (ko/ja on API 33+ and ≤ 32) |
| U5 legacy framework time picker | `TimeRow` keeps the 04 §5 signature but now opens a private Compose `TimePickerDialog`: `Dialog` + `Surface` (`shapes.large` 24 dp, `surfaceContainerHigh` = 04 §2 dialog token), title = the row label (`labelMedium`, `onSurfaceVariant`), M3 `TimePicker(rememberTimePickerState(h, m, is24Hour = true))` with theme colors, Cancel / OK `TextButton`s from new `components_time_cancel` / `components_time_ok` (5 locales). OK reports `minuteOfDay(state.hour, state.minute)`; Cancel / back / outside tap dismiss without a change. Open state is `rememberSaveable` (survives rotation; the picker state is saveable too). Content scrolls for the landscape picker layout on short windows. `@OptIn(ExperimentalMaterial3Api::class)` only on the dialog. `android.app.TimePickerDialog` / `LocalContext` removed. | `SliderPaletteTest.minuteOfDay_fromPicked24hTime`; dialog look/flow runtime-only (no Compose UI test infra) |

## Files changed
- `app/src/main/java/com/shortshunter/app/ui/components/SettingsRows.kt` — `SliderPalette` / `sliderPalette`, M3 time picker dialog, `minuteOfDay`.
- `app/src/main/java/com/shortshunter/app/ui/theme/Type.kt` — phrase-based line breaking on all roles.
- `app/src/main/res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_components.xml` — `components_time_cancel`, `components_time_ok`.
- Tests (new): `app/src/test/java/com/shortshunter/app/ui/components/SliderPaletteTest.kt` (5), `app/src/test/java/com/shortshunter/app/ui/theme/TypographyTest.kt` (3).
- `CLAUDE_CODE_TODO.md` — 3 FY2 rows (Runtime checks).

## Contrast (WCAG relative luminance, 04 §2 hex)
| Pair | Light | Dark |
|---|---|---|
| filled `primary` vs empty `surfaceVariant` | #3F51B5 / #E3E1EC = 5.32 | #BAC3FF / #46464F = 5.48 |
| active tick `onPrimary` on `primary` | #FFFFFF / #3F51B5 = 6.87 | #08218A / #BAC3FF = 7.74 |
| inactive tick `onSurfaceVariant` on `surfaceVariant` | #46464F / #E3E1EC = 7.22 | #C7C5D0 / #46464F = 5.48 |
| empty track vs background | 1.23 | 1.99 |
| filled track / thumb vs background | 6.54 | 10.90 |
The old dark pair had a similar luminance ratio (5.61); the problem was hue: the saturated brand indigo on the empty
side reads as "filled". The empty side is now a neutral gray in both schemes (asserted by the channel-spread test).

## Verify
- `bash tools/verify/local_verify.sh`: `unit tests: 319/319 passed` · `lint: 0 errors, 7 warnings` (2 AndroidGradlePluginVersion + 5 GradleDependency = the baseline) · `kotlin warnings: 0` · `BUILD SUCCESSFUL`
- `python tools/verify/l10n_check.py --strict-identical` → `162 translatable keys … 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh` → `== design audit: clean`

## Localization
| Key | en | ko | ja | zh-Hans | zh-Hant |
|---|---|---|---|---|---|
| `components_time_cancel` | Cancel | 취소 | キャンセル | 取消 | 取消 |
| `components_time_ok` | OK | 확인 | 決定 | 确定 | 確定 |
- ja uses 決定 rather than "OK": `--strict-identical` rejects a Latin value identical to English. M18 may re-review.

## Outside my files (for the owners / Lead)
- `ui/onboarding/OnboardingScreen.kt` (M17/FX3): `LinearProgressIndicator` keeps Material's default track `secondaryContainer` (light green, runtime note U6). Suggested: `trackColor = MaterialTheme.colorScheme.surfaceVariant` (and leave `color = primary`).
- `res/values/themes.xml` comment still says the window theme covers "framework dialogs (TimePickerDialog)"; `android:colorAccent` is still useful for other framework widgets, so only the comment is stale.

## Proposed doc changes (Lead-owned)
- 04 §2 usage rules: add "sliders: filled track + thumb `primary`, empty track `surfaceVariant`, ticks `onPrimary` / `onSurfaceVariant`; never `secondaryContainer` / `primaryContainer` for an empty track; progress indicators: track `surfaceVariant`".
- 04 §3 Typography: add "all roles use phrase-based word breaking (`LineBreak.Paragraph` + `WordBreak.Phrase` for body/label, `LineBreak.Heading` for display/headline/title); API 33+".
- 04 §5 `TimeRow`: "24 h Material 3 time picker dialog (`large` shape, `surfaceContainerHigh`, title = row label, Cancel / OK)"; M12 spec §2 wording "24 h TimePickerDialog" likewise.
- Runtime plan M12-R2 ("picker accent indigo") → "M3 clock dialog in brand colors, light + dark"; plus rows for FY2 sliders (U1) and ko/ja line breaking (U3), see CLAUDE_CODE_TODO.
- CLAUDE_CODE_TODO "M12 theme + splash" row: drop "TimePickerDialog accent is brand indigo" (covered by the FY2 time-picker row).

## Runtime plan rows (FX5/M18 own the file)
- FY2-1 | Settings sliders in dark + light | filled indigo, empty neutral gray; "Off" looks empty, 100 % looks full; ticks visible |
- FY2-2 | Settings in 한국어 / 日本語, API 33+ and ≤ 32 | no wrap inside a word on 33+; renders unchanged below |
- FY2-3 | Sleep start/end time picker | M3 24 h clock dialog, brand colors, localized Cancel/OK; OK saves, Cancel/back keep; survives rotation; scrolls in landscape |

## Open questions / assumptions
- The legacy dialog's keyboard-entry toggle is not carried over (M3 `TimeInput` switch not added; simplicity). Tell me if a toggle is wanted.
- Whether Korean phrase breaking takes effect on API 33-34 depends on the platform's ICU data; on Android 15+ Korean `PHRASE` is documented (via `AUTO`). Runtime row covers it.

## blocked_by
- none

## contract_change_request
- none

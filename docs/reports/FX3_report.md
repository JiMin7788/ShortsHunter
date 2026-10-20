# FX3 Agent Report — attempt 1 (FIX1, app UI)

Branch: `fix1/FX3` · Issues: FINAL_V1 B1 (UI part), B3, B7, B10, C8, A2 (MainActivity part) · Lead decisions L-A2, L-B1,
L-B3, L-B7

## Files changed
- `app/src/main/java/com/shortshunter/app/ui/Permissions.kt` — `hasStepDetector(context)` =
  `SensorManager.getDefaultSensor(TYPE_STEP_DETECTOR) != null`.
- `app/src/main/java/com/shortshunter/app/ui/home/HomeStatus.kt` — pure `stepSensorMissing(activityAllowed, hasStepDetector)`.
- `app/src/main/java/com/shortshunter/app/ui/home/HomeScreen.kt` — problem `StatusCard(ok = false)`, no `onClick`, when
  the permission is granted (or not needed below API 29) but no step detector exists.
- `app/src/main/java/com/shortshunter/app/ui/onboarding/OnboardingScreen.kt` — the same card on step 3 (both the API 29+
  and the "not needed" branch), same strings as Home.
- `app/src/main/java/com/shortshunter/app/ui/settings/SettingsFormat.kt` — pure `strictWindowMinutes(ms)`.
- `app/src/main/java/com/shortshunter/app/ui/settings/SettingsScreen.kt` — strict-mode caption under "Used today"
  (`pluralStringResource(settings_emergency_caption, strictMinutes, strictMinutes, limit)` from
  `AlertConfig().strictWindowMs` / `emergencyDailyLimit`); the free-time caption now uses the same helper.
- `app/src/main/java/com/shortshunter/app/ui/components/WeeklyBarChart.kt` — optional `valueLabels: List<String>`
  (after `modifier`, default empty), drawn in a row above the bars, one per slot, `labelSmall` / `onSurfaceVariant`,
  bottom-aligned; still inside the single `clearAndSetSemantics` node. The preview passes values too.
- `app/src/main/java/com/shortshunter/app/ui/stats/StatsFormat.kt` — `WeekChart.watchMs` (per-day ms, never negative).
- `app/src/main/java/com/shortshunter/app/ui/stats/StatsScreen.kt` — passes `valueLabels` = compact per-day watch time
  (`stats_chart_value_m` / `_hm` via `durationParts`).
- `app/src/main/java/com/shortshunter/app/MainActivity.kt` — `onCreate` calls
  `AlarmVolumeGuard.restorePending(applicationContext)` right after `super.onCreate` (the guard file is untouched).
- `app/src/main/res/values{,-ko,-ja,-b+zh+Hans,-b+zh+Hant}/strings_{home,settings,onboarding,stats}.xml` — new:
  `home_problem_sensor_label`, `home_problem_sensor_value`, plurals `settings_emergency_caption`,
  `stats_chart_value_m`, `stats_chart_value_hm`; changed: `settings_sleep_caption`, `settings_debug_dump_caption`,
  `onb_a11y_debug_dump`. No other disclosure string touched.
- Tests: `HomeStatusTest`, `SettingsFormatTest`, `StatsFormatTest` (+3 tests).
- `CLAUDE_CODE_TODO.md` — 4 device rows (Runtime checks section).

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| B1/L-B1 `Permissions.hasStepDetector` | `Permissions.kt`; Android-only (sensor lookup) → runtime row 1 | done (runtime-only) |
| B1 Home card only when permission granted + no detector, no tap | `HomeStatusTest.stepSensorMissing_onlyWhenPermittedButNoDetector`; `HomeScreen.kt` `StatusCard` without `onClick` | done |
| B1 same line on onboarding step 3 | `OnboardingScreen.kt` STEP_ACTIVITY uses `stepSensorMissing` + the Home strings | done (runtime row 1) |
| B3/L-B3 strict caption, plurals, from `AlertConfig` | `SettingsFormatTest.strictWindowMinutes_wholeMinutes_fromAlertConfig`; `SettingsScreen.EmergencySection`; en one/other, CJK other | done |
| B7/L-B7 values above bars, labelSmall/onSurfaceVariant | `StatsFormatTest.weekChart_valueLabelSource_isEachDaysWatchMs_alignedWithBars`; drawing is runtime row 3 | done |
| B10 sleep caption | `settings_sleep_caption` in 5 locales | done |
| C8 debug-dump disclosure mentions on-screen text + debug log | `onb_a11y_debug_dump`, `settings_debug_dump_caption` in 5 locales (`ScreenDumper` writes node text to the file and Logcat) | done |
| A2/L-A2 `MainActivity.onCreate` → `restorePending` | `MainActivity.kt`; process-death repair is runtime row 4 (needs FX2's SirenPlayer/AlertPreview on the guard) | done (runtime-only) |

## Verify
- `bash tools/verify/local_verify.sh`:
  `== unit tests: 289/289 passed, 0 failures, 0 errors, 0 skipped` · `== lint: 0 errors, 7 warnings` (all in
  `effects/AlarmVolumeGuard.kt` [ApplySharedPref, UseKtx — FX2/Lead file] and Gradle/AGP version notices) ·
  `== kotlin warnings: 0` · `BUILD SUCCESSFUL in 37s`
- `python tools/verify/l10n_check.py --strict-identical`: `158 translatable keys … 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh`: `== design audit: clean`
- `python docs/release/check_release_docs.py`: overlay + glossary + listing clean (no variants, no wrong-script
  characters); **5 disclosure mismatches, all `onb_a11y_debug_dump` (5 locales)** — the intended C8 rewording.
  FX5 must copy the new string into `docs/release/accessibility_declaration.md` §4.1-§4.5 (not edited here).

## Design system checklist (04 §8, items that apply)
- Only tokens/components: `StatusCard`, `Text` with `MaterialTheme.typography.labelSmall` and `colorScheme.onSurfaceVariant`; no color
  literals, no `.sp`, no hard-coded text (audit clean).
- Design = function: the sensor card has no tap action (nothing the user can fix); the strict caption describes the real
  `AlertStateMachine.detect` order (strict → siren with vibration, no warning, no free time).
- Chart accessibility unchanged: the value row is inside the `clearAndSetSemantics` node; the description string stays.

## Localization checklist (05 §2-§3)
- Keys added/changed in all 5 locales (see Files changed). Positional args identical per key; plurals `one`+`other` (en),
  `other` (ko/ja/zh).
- Glossary: siren 사이렌/サイレン/警报/警報, steps 걸음/歩/步, warning, free time 자유 시간/フリータイム/自由时间/自由時間,
  emergency unlock (implicit in section), bedtime 취침 시간/就寝時間/就寝时间/就寢時間; strict mode = iOS wording
  (엄격 모드 / 厳格モード / 严格模式 / 嚴格模式); step sensor = overlay wording (걸음 센서 / 歩数センサー / 计步传感器 / 計步感應器).
- Disclosure (05 §4): only the debug-dump statement grew ("including on-screen text", "and the debug log"); every other
  statement verbatim.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Sensor-missing card on Home + onboarding (emulator without step detector); chart value row layout at large fonts and
  in CJK; copy in 5 languages; alarm volume repair on app launch after a force stop during a siren/preview.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1 — FX5)
- E6b (update expected copy): device without a step detector, Physical activity allowed → Home red card "Step sensor —
  Not available — this phone can't count steps, so no siren can start. You only get warnings." (no tap action);
  onboarding step 3 shows the same card under "Allowed".
- Settings → Emergency unlocks: caption "You can use up to 3 a day. After each one, for the next 30 minutes the siren
  starts right away, with no warning or free time (strict mode)." (5 locales).
- Stats chart: each day's watch time printed above its bar ("45m", "1h 5m"), aligned with the weekday labels; TalkBack
  description unchanged.
- Force stop during a siren (or the Settings preview) → open the app from the launcher → alarm volume back to the
  original (MainActivity path; the service-connect path is FX1's row).
- Sleep caption + debug-build disclosure wording (5 locales).

## Open questions / assumptions
- Chart values use new compact strings (`stats_chart_value_m` "45m" / `_hm` "1h 5m") instead of `formatDuration`
  ("45 minutes", "1小时5分钟"): a bar slot is 1/7 of the width (~47 dp on a 360 dp phone), where the long forms wrap
  badly in CJK. Seconds are truncated as in `formatDuration`, so a day with < 1 min shows "0m" over a minimum-height bar.
- Value row sits above the plot (one row, like iOS's `WeeklyBarChart`), not floating on each bar top.
- Onboarding step 3 reuses `home_problem_sensor_label/_value` ("the same line"); one string pair to maintain.
- The sensor card follows the spec condition (permission granted, or not needed below API 29, and no detector). With
  the permission denied, only the permission card shows; the sensor card appears after granting.
- 04 §5 component table still lists `WeeklyBarChart(values, labels, highlightLast, contentDescription)`; Lead may add
  `valueLabels` there (doc not owned by FX3).
- M18 re-review of the new ja/zh wording after merge (per FIX1 Lead decisions).

## blocked_by
- none (FX5: `accessibility_declaration.md` §4 must take the new `onb_a11y_debug_dump`).

## contract_change_request
- none

## Follow-up (after FX2 merge) — preview call state
- `ui/settings/SettingsScreen.kt` — `PreviewButton` is disabled with the new caption `settings_preview_in_call` (5
  locales: "Not available during a call." / 통화 중에는 쓸 수 없어요. / 通話中は使えません。 / 通话期间无法使用。 / 通話期間無法使用。)
  while the audio mode is a call mode; a running preview is stopped then too. `rememberCallAudioMode()` samples
  `AudioManager.mode` on composition and on every `ON_RESUME`, and on API 31+ registers an `OnModeChangedListener`
  inside `LifecycleStartEffect` (removed on stop/dispose), so it is live while the screen is visible. It reuses FX2's
  `effects.isCallAudioMode` (internal); `AudioModeWatcher` is private, so the small AudioManager listener lives in the
  screen. No `effects/**` file edited.
- Warning/Siren disabling unchanged and reported first: pure `previewBlock(alertActive, inCall)` → `ALERT` / `CALL` /
  `NONE` in `SettingsFormat.kt`, test `SettingsFormatTest.previewBlock_alertFirst_thenCall_elseAvailable`.
- `PreviewButton` KDoc fixed: `ON_STOP` covers screen-off / leaving the app, not a heads-up incoming call; the preview
  guards calls itself (`AlertPreview` refuses `play()` during a call, stops on API 31+).
- Verify (main with FX2 merged): `== unit tests: 311/311 passed, 0 failures, 0 errors, 0 skipped` ·
  `== lint: 0 errors, 7 warnings` (2 AndroidGradlePluginVersion + 5 GradleDependency notices only) ·
  `== kotlin warnings: 0` · `BUILD SUCCESSFUL in 19s`; `l10n_check.py --strict-identical`: 160 keys, 0 errors,
  0 warnings; `design_audit.sh`: clean; `check_release_docs.py`: still only the 5 `onb_a11y_debug_dump` disclosure
  mismatches (FX5 / M18 must copy the C8 wording into `accessibility_declaration.md` §4).
- Runtime plan row (FX5): Settings open, incoming call rings as a heads-up → preview button disabled with "Not available
  during a call." at once on API 31+ (below 31 after returning to the screen; a tap during the call plays nothing);
  after the call ends the button is enabled again.

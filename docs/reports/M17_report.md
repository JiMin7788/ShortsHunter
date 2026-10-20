# M17 Agent Report — attempt 1

Branch: `wave6/M17` · Goals served: G1 (UI for F3 TikTok, F4 free time, F5 stats/streaks, F6 vibration 0 = off,
F7 preview, F9 language row), G2 (one design system, design = function), G3 (en + ko, plurals, glossary)

## Review minors (verdict attempt 1: PASS with 6 minors; #6 was the Lead's Gradle item)
Done after merging `main` (M16, explicit `lifecycle-runtime-compose`, `* text=auto eol=lf`, glossary "short-form session").
| # | Issue | Fix |
|---|---|---|
| 1 | 5 files committed with CRLF | Rewritten as LF + `git add --renormalize .`; `git ls-files --eol` shows no `i/crlf` (only `gradlew.bat`, `eol=crlf` by attribute). Diff ignoring whitespace = the real changes only |
| 2 | Home "Free time left" truncated, overlay uses ceil minutes | New pure `roundUpToMinute(ms)` in `ui/home/HomeStatus.kt`; Home shows `formatDuration(roundUpToMinute(freeTimeLeftMs(...)))`. Tests `HomeStatusTest.roundUpToMinute_ceilsPartialMinutes`, `freeTimeLeft_roundedUp_matchesOverlayCeilMinutes` |
| 3 | "Shorts session(s)" also counts Reels/TikTok | en `stats_tile_sessions` → "Short-form session(s)" (glossary row; ko "숏폼 시청 횟수" already contains 숏폼 시청). Checked every en string of mine meaning Shorts + Reels + TikTok: `onb_a11y_other_apps` "left Shorts" → "left the short-form video" (ko "쇼츠를 벗어남" → "숏폼을 벗어남"), `onb_battery_body` "may miss Shorts" → "may miss short-form videos" (ko 쇼츠 → 숏폼). Strings naming the apps ("YouTube Shorts, Instagram Reels or TikTok", the hero app list, the YouTube toggle) keep the names |
| 4 | Stats "today" stale past midnight while open | `todayEpochDay = remember(resumeTick, days)` (as Home) |
| 5 | Allowed hero said only "the warning starts" | en + ko `home_hero_allowed_body`: "the usual warning and siren start" / "평소처럼 경고와 사이렌이 시작돼요" (wait 0 s goes straight to the siren) |
| 6 | `lifecycle-runtime-compose` only transitive | Fixed by the Lead on `main` (declared 2.8.3); lint now lists its version notice as a 7th dependency warning |

Verify after the fixes (`gradlew clean`, then `bash tools/verify/local_verify.sh`; `compileDebugKotlin` executed):
```
== unit tests: 286/286 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 7 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 22s
== l10n: 153 translatable keys, locales ko: 0 errors, 0 warnings
== design audit: clean
```
The 7 lint warnings are all Gradle/AGP/dependency version notices (6 before + `lifecycle-runtime-compose` 2.8.3 → 2.11.0). 286 = 247 + M16's
tests from `main` + 2 new M17 tests. For M18: `docs/release/accessibility_declaration.md` §4 should also mirror the "숏폼을 벗어남" wording.

## Files changed
Paths under `app/src/main/java/com/shortshunter/app/` unless absolute; `res/` = `app/src/main/res/`.
- `MainActivity.kt` — `enableEdgeToEdge()`, `ShortsHunterTheme { Surface(background) { … } }`, `Screen { Home, Stats, Settings }`
  (`rememberSaveable`), one `BackHandler` (enabled off Home) → Home, onboarding gate unchanged (plus: whenever onboarding shows,
  the nav state resets to Home so a re-run setup ends on Home), `resumeTick` kept; screens get the stored `settings` from here.
- `ui/home/HomeScreen.kt` — rewritten per §2: hero, problem cards, Today grid, streak tile, Stats/Settings `NavRow`s.
  Siren-mode card and "Run setup again" removed (now in Settings).
- `ui/home/HomeStatus.kt` (new, pure) — `HeroStatus`, `heroStatus(serviceOn, targets, alert)`, `WatchedApp`, `watchedApps(settings)`,
  `freeTimeLeftMs(allowanceMin, todayWatchMs)`.
- `ui/stats/StatsScreen.kt` (new) — §3 screen.
- `ui/stats/StatsFormat.kt` (new, pure) — `lastWeek`, `weekChart`, `weekdayNames`, `hasData`, `formatCount`.
- `ui/stats/StatTileGrid.kt` (new) — 2-column layout of M12 `StatTile`s (layout only; used by Home and Stats).
- `ui/settings/SettingsScreen.kt` — rewritten per §4 on M12 components only (local `SectionHeader`/`SwitchRow`/`IntSliderRow`/
  `TimeRow` copies and the local `TopAppBar` + `Color.Transparent` removed); preview, language and about sections added.
- `ui/settings/SettingsFormat.kt` (new, pure) — `volumePercentRange`, `volumeToPercent`, `percentToVolume`, `formatEmergencyEntries`.
- `ui/onboarding/OnboardingScreen.kt` — restyled (headlineMedium titles, `LinearProgressIndicator`, status lines → M12 `StatusCard`);
  flow, gating, permission launches and the `onboardingDone` write unchanged.
- `ui/Permissions.kt` — added `appLocaleSettingsIntent(packageName)` (`ACTION_APP_LOCALE_SETTINGS`, `package:` Uri) and
  `appLocale(context)` (`LocaleManager.applicationLocales`), both `@RequiresApi(33)`.
- `res/values{,-ko}/strings_home.xml` (new; `home_*` moved here), `res/values{,-ko}/strings_stats.xml` (new),
  `res/values{,-ko}/strings_settings.xml`, `res/values{,-ko}/strings_onboarding.xml` (home keys removed, TikTok disclosure).
- Tests (new): `app/src/test/java/com/shortshunter/app/ui/home/HomeStatusTest.kt` (10),
  `ui/stats/StatsFormatTest.kt` (8), `ui/settings/SettingsFormatTest.kt` (5) = 23.
- `CLAUDE_CODE_TODO.md` — 5 runtime rows appended (Runtime checks section).

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 design audit clean, theme everywhere, `AppTopBar` on secondary screens | `design_audit.sh` → `clean` (the 2 former MainActivity findings fixed). `MainActivity` wraps all screens in `ShortsHunterTheme`; `StatsScreen`/`SettingsScreen` use `Scaffold(topBar = { AppTopBar(title, onBack) })`; only M12 components for rows/cards/tiles/chart; no color literal, no `.sp`, no hard-coded text in owned files | pass |
| AC2 Home order + conditional items + right system screens | `HomeScreen`: title → hero (`heroStatus`: Off → error, tap `accessibilitySettingsIntent`; Siren/Warning/Allowed live from `ServiceStatus.alert`; Protected + localized list of `watchedApps`) → problem `StatusCard`s only when missing (activity → `appDetailsSettingsIntent`, battery → `batteryOptimizationSettingsIntent`) → "Today" grid (watch time `formatDuration`, sessions, resisted positive, sirens, steps; free time left only if `dailyAllowanceMin > 0` via `freeTimeLeftMs` on `StatsRepository.today(now).watchMs`; emergency `n / 3` from `EmergencyLog.countOnDay(entries…)`) → streak tile `StatsMath.currentStreak(days, today, firstEpochDay, lastUncleanEpochDay)` "🔥 N-day streak" → Stats / Settings `NavRow`s. Tests: `HomeStatusTest.serviceOff_isOff_whateverTheAlertState`, `serviceOn_idleOrSleep_isProtected`, `liveAlertStates_areShown`, `runningAlert_winsOverNoTargets`, `noTargets_isNoTargets`, `negativeStepsRemaining_isShownAsZero`, `watchedApps_followTogglesInSettingsOrder`, `freeTimeLeft_*` (3). Opening the system screens: runtime-only | pass (intents: runtime) |
| AC3 Stats per §3 | `StatsScreen`: `AppTopBar`; `WeeklyBarChart(values = minutes, labels = NARROW weekdays, highlightLast = today 0 sirens, contentDescription = "Watch time, last 7 days: <FULL weekday>: <duration>, …" via `ListFormatter`)`; 7-day totals tiles (watch time, sessions, resisted positive, sirens, steps, emergency unlocks) from `StatsMath.totals(lastWeek)`; streak current (4-arg) + best (5-arg `bestStreak(days, today, first, lastUnclean, bestStreakEver)`); empty state when `!hasData(days)`; all from `collectAsState` of `days`/`firstEpochDay`/`lastUncleanEpochDay`/`bestStreakEver`/`loaded`. Tests: `StatsFormatTest.lastWeek_isSevenDaysEndingToday_withZeroRowsForGaps`, `weekChart_mapsWatchMsToMinutes_oldestFirst`, `weekChart_highlightsTodayOnlyWithoutSiren`, `weekChart_negativeWatchMs_countsAsZero`, `weekdayNames_areLocalized` (en + ko, NARROW + FULL), `hasData_*` (2), `formatCount_usesLocaleGrouping`. TalkBack reading: runtime-only | pass (TalkBack: runtime) |
| AC4 Settings per §4 | Field → control (one each): youtubeEnabled, instagramEnabled, tiktokEnabled (caption "Whole app") `SwitchRow`; dailyAllowanceMin `IntSliderRow(ALLOWANCE_RANGE, step 5, "Off" at 0)` + D8 caption; vibrationCount `IntSliderRow(VIBRATION_RANGE, "Off" at 0)`; warningDelaySec `IntSliderRow(DELAY_RANGE)`; sirenVolume `IntSliderRow(volumePercentRange() from VOLUME_RANGE, step 10)`; stopSirenOnExit `SwitchRow`; unlockSteps `IntSliderRow(STEPS_RANGE, stepper)`; sleepEnabled `SwitchRow`; sleepStartMinute / sleepEndMinute `TimeRow`; debugDump `SwitchRow` (debug builds only, D7); onboardingDone — none (only "Run setup again" writes it). Preview: `AlertPreview.play(settings.sirenVolume, settings.vibrationCount)`, label "Stop" while `isPlaying`, `DisposableEffect` onDispose → `stop()`, `LifecycleEventEffect(ON_STOP)` → `stop()`, disabled + caption while `ServiceStatus.alert` is `Warning`/`Siren` (a running preview is stopped then). Emergency: `n / 3` from `entries` (shown once `loaded`), 30-day list via `formatEmergencyEntries` (`ofLocalizedDateTime(SHORT).withLocale(current)`). Language: `LanguageSection` only when `SDK_INT >= 33`, `NavRow` → `appLocaleSettingsIntent`. About: version, offline line, "Run setup again". Tests: `SettingsFormatTest.volumePercentRange_followsAppSettingsRange`, `volumePercent_roundTrips`, `emergencyEntries_newestFirst_inLocaleShortStyle`, `emergencyEntries_useTheGivenZone`, `emergencyEntries_empty`. Preview audio / stop on back, home, screen off; API 32 vs 33 row: runtime-only | pass (audio, API levels: runtime) |
| AC5 Onboarding unchanged in flow, TikTok disclosure en + ko | Same 5 steps, "Next" gating on step 2, permission launcher / app-details fallback, battery button, `onboardingDone = true` write unchanged (diff = styling + `StatusCard`). `onb_a11y_read` / `onb_a11y_why` now cover TikTok ("only which app is open is used") in `values/` and `values-ko/`; every other disclosure statement kept verbatim; intro and done copy mention TikTok | pass |
| AC6 l10n 0 errors, plurals for counts | `l10n_check.py --locales ko` → 0 errors, 0 warnings; lint 0 errors (`MissingTranslation`, `ExtraTranslation`, `StringFormat*`, `*Quantity`); all `tools:ignore="PluralsCandidate"` removed by converting `settings_vibration_value`, `settings_warning_delay_value`, `settings_unlock_steps_value`, `settings_emergency_today`, (old `home_emergency_value` → `home_fraction` %1$d / %2$d, `translatable="false"`) to `<plurals>`; all count labels are plurals | pass |
| AC7 pure helpers unit-tested | 23 tests above (hero mapping, watched apps, free time left, chart mapping, weekday labels, empty state, counts, volume mapping, localized log) | pass |
| AC8 local_verify green + runtime rows | see Verify; runtime rows below and in `CLAUDE_CODE_TODO.md` | pass (device: runtime) |

## Verify
- command: `bash tools/verify/local_verify.sh` (after `gradlew clean`; `compileDebugKotlin` executed, not from cache)
- summary lines (tests / lint / kotlin warnings / BUILD):
```
== unit tests: 247/247 passed, 0 failures, 0 errors, 0 skipped
== lint: 0 errors, 6 warnings
== kotlin warnings: 0
BUILD SUCCESSFUL in 15s
```
- lint warnings: only the 6 pre-existing Gradle/AGP/dependency version notices (same as the wave-6 baseline: 224/224, 0 errors, 6 warnings).
- `python tools/verify/l10n_check.py --locales ko`: `== l10n: 153 translatable keys, locales ko: 0 errors, 0 warnings`
- `bash tools/verify/design_audit.sh`: `== design audit: clean`

## Design system checklist (04 §8, items that apply)
- §8.1 no color literal in owned files (the MVP `Color.Transparent` slider override left with the local `IntSliderRow`).
- §8.2 every screen under `ShortsHunterTheme` (MainActivity root, `Surface` with `background`); Stats + Settings use `AppTopBar`;
  settings rows are `SectionHeader`/`SwitchRow`/`IntSliderRow`/`TimeRow`/`NavRow`; Home uses `HeroStatusCard`/`StatusCard`/`StatTile`/`NavRow`;
  onboarding status lines use `StatusCard`. No local re-implementation of a component.
- §8.3 every visible string from resources (en + ko); numbers via `NumberFormat`, durations via `formatDuration`, lists via `ListFormatter`.
- §8.4 one control per `AppSettings` field (table in AC4); labels/captions match behavior: vibration 0 = Off (F6), free time 0 = Off and
  "info card, then warning + siren, not for 30 min after an emergency unlock" (D8, minutes from `AlertConfig.strictWindowMs`), stop-on-exit (D1),
  sleep caption (E3). Copy fix: `onb_activity_skip_warning` now says the siren never starts and a hint is shown (E6 since M14), not "stops right away".
- 04 §1: design = function — language row hidden below API 33; developer section debug-only; preview disabled with a reason only while an alert
  runs; problem cards only when there is a problem; hero "Nothing to watch" instead of "Protected" when every target is off.
- 04 §1.3 positive reinforcement: resisted and streak tiles `positive` (secondary); sirens / emergency unlocks neutral (never error-red in stats).
- 04 §3/§4: screen titles `headlineMedium` Bold, captions `bodySmall` `onSurfaceVariant`; padding 24 (Home, onboarding) / 16 (Stats, Settings);
  12 dp between cards and tiles.
- §8.8 only onX-on-X pairs (cards come from M12; captions `onSurfaceVariant` on surface; onboarding skip warning `error` on surface).

## Localization checklist (05 §2-§3, if strings changed)
- keys added (en + ko): `strings_home.xml` — `home_hero_{protected,off,no_targets,warning,allowed,siren}_{title,body}` (`home_hero_siren_body` plural),
  `home_app_{shorts,reels,tiktok}`, `home_problem_{activity,battery}_{label,value}`, `home_today_header`, `home_tile_free_time_left`,
  `home_tile_emergency_today`, plural `home_streak_value`, `home_streak_label`, `home_nav_{stats,settings}`; `home_fraction` (`%1$d / %2$d`,
  `translatable="false"`, values/ only). `strings_stats.xml` — `stats_title`, `stats_week_header`, `stats_chart_title`, `stats_chart_description`,
  `stats_chart_day`, `stats_empty`, `stats_tile_watch_time`, plurals `stats_tile_{sessions,resisted,sirens,steps,emergency}`, `stats_streak_{header,current,best,caption}`,
  plural `stats_streak_days`. `strings_settings.xml` — `settings_off`, `settings_tiktok{,_caption}`, `settings_section_{free_time,language,about}`,
  `settings_free_time`, plurals `settings_free_time_value` / `settings_free_time_caption` / `settings_preview`, `settings_preview_{stop,caption,unavailable}`,
  `settings_emergency_history`, `settings_language{,_current,_system}`, `settings_version`, `settings_offline`, `settings_rerun_onboarding`.
- changed: `onb_intro_body`, `onb_a11y_read`, `onb_a11y_why`, `onb_done_body` (TikTok / free time / Stats), `onb_activity_skip_warning` (E6),
  `onb_{a11y,activity,battery}_status` (now `StatusCard` labels, placeholder dropped), `settings_vibration_count`, `settings_warning_delay`,
  `settings_stop_on_exit` ("short-form videos": TikTok too), `settings_section_emergency`, and the four count strings → plurals.
- removed (unused): the 18 MVP `home_*` keys, `settings_back`, `settings_decrease`, `settings_increase`, `settings_time_format`
  (M12 `components_*` cover them).
- plurals / placeholders / glossary: en `one` + `other`, ko `other`; positional args identical per key; read with `pluralStringResource`.
  Glossary (en / ko): Shorts / 쇼츠, Reels / 릴스, TikTok, short-form video / 숏폼, warning / 경고, siren / 사이렌, steps / 걸음,
  steps to unlock / 해제 걸음 수, emergency unlock / 긴급 해제, Sleep mode / 취침 모드, free time / 자유 시간, resisted / 참았어요,
  streak / 연속 기록, watch time / 시청 시간, Stats / 통계, Settings / 설정, setup / 온보딩, accessibility service / 접근성 서비스,
  Physical activity permission / 신체 활동 권한, battery optimization / 배터리 최적화 (also fixed ko "YouTube Shorts" → "YouTube 쇼츠",
  "Shorts를 나가면" → "숏폼을 나가면", "사이렌 볼륨" → "사이렌 음량" to match onboarding). ko voice 해요체; disclosure keeps its formal 합니다체.
- Dates: `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(LocalConfiguration locale)`; weekdays `getDisplayName(NARROW/FULL, locale)`.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Each screen's look in light/dark and en/ko; edge-to-edge insets and bar icon contrast; predictive back.
- Hero live states (needs M16 `ServiceStatus.publish` wiring) and problem cards opening the right system screens.
- TalkBack reading the chart description; tile equal heights (`IntrinsicSize.Min`) on small screens / large font.
- Preview audible ≤ 3 s, stop on Stop / back / home / screen off / incoming call; disabled during a siren.
- Language row on API 33+ (and hidden on ≤ 32), value after picking a language.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M17-R1 Navigation + theme: Home → Stats → back (button, system back, predictive back gesture) → Home; same for Settings; status/navigation
  bars transparent, no content under them, icons readable; repeat in dark mode and with app language ko and en.
- M17-R2 Home hero: accessibility service off → red "Protection is off", tap → Accessibility settings; on → "Protected — Watching Shorts, Reels,
  and TikTok"; turn TikTok off in Settings → list updates; all three off → "Nothing to watch", tap → Settings. Start a siren on Shorts
  (stop-on-exit off), open ShortsHunter → "Siren on — N steps left" decreasing per step, back to "Protected" after the last step.
- M17-R3 Home setup problems: deny Physical activity → card → App info; battery optimized → card → battery list; fix both → cards gone after return.
- M17-R4 Home Today + streak: watch Shorts ~1 min, leave during a warning once → watch time, 1 session, 1 resisted (green), steps after a siren;
  free time 10 min → "Free time left" tile appears (hidden at Off); use an emergency unlock → "1 / 3"; streak tile "🔥 N-day streak".
- M17-R5 Stats: fresh install → empty-state text and streak; after use → 7 bars with narrow weekday labels ending today, today's bar green with
  0 sirens and indigo after a siren; TalkBack on the chart reads "Watch time, last 7 days: …" once; totals and current/best streak shown.
- M17-R6 Settings controls: change every control, kill the app, relaunch → values kept; vibration and free time show "Off" at 0.
- M17-R7 Alert preview: tap "Preview for 3 seconds" at 30 % and 100 % → siren + vibration ≤ 3 s, label "Stop" while playing; tap Stop / press
  back / press home / turn the screen off during the preview → sound stops at once; alarm volume restored; while a siren runs (open the app
  during a siren) the button is disabled with the caption.
- M17-R8 Language: Android 13+ → "App language: System default (English)" → opens the system per-app language screen; pick 한국어 → app in Korean,
  row shows "한국어"; Android 12 or lower → no Language section.
- M17-R9 Emergency log: after an unlock, the entry shows in the short localized style (en e.g. "10/21/26, 9:30 PM", ko "26. 10. 21. 오후 9:30").
- M17-R10 Onboarding: fresh install → 5 steps with progress bar, step 2 lists TikTok ("only which app is open"), "Next" disabled until the
  service is on, status cards flip after returning from system settings; "Run setup again" in Settings → onboarding → ends on Home.

## Open questions / assumptions
- New helper files (`ui/home/HomeStatus.kt`, `ui/stats/StatsFormat.kt`, `ui/stats/StatTileGrid.kt`, `ui/settings/SettingsFormat.kt`) are
  beyond the spec's file list but inside the owned dirs (architecture §3: `ui/home/**`, `ui/stats/**`, `ui/settings/**`); they hold the pure
  logic so it can be unit-tested.
- Hero "Nothing to watch" (error variant, tap → Settings) when every target is off: "Protected" would be untrue there (04 §1). `SleepAlert`
  counts as Protected (spec lists only Siren / Warning / Allowed).
- Tile labels are plurals keyed on the number shown above them (en "1 Siren" / "2 Sirens"); Home reuses the Stats tile labels.
- Resisted and streak tiles are always `positive` (category color, 04 §1.3), also at 0.
- Language value = `settings_language_current` (each locale's own name: M18 must translate it as "日本語", "简体中文", "繁體中文"),
  wrapped in "System default (…)" when `LocaleManager.applicationLocales` is empty.
- Free-time caption cites the strict window (`AlertConfig().strictWindowMs` → 30) as a plural argument instead of a fixed number.
- Data sections wait for `StatsRepository.loaded` / `EmergencyLogRepository.loaded` (no zero flash); emergency counts always from `entries`.
- For M18 (owner of `docs/release/**`): `accessibility_declaration.md` §4 should mirror the new TikTok lines of `onb_a11y_read` / `onb_a11y_why`.
- For Lead: predictive back animation on Android 13/14 needs `android:enableOnBackInvokedCallback="true"` in the manifest (Lead-owned); with
  target 36 it is on by default on Android 15+. `BackHandler` works either way.
- `Permissions.kt` now imports `androidx.annotation.RequiresApi`, so the sandbox `verify.sh` treats it as androidx tier (local Gradle compiles it).
- `LifecycleEventEffect` comes from `lifecycle-runtime-compose` 2.8.3 (declared explicitly by the Lead after review attempt 1).

## blocked_by
- none (hero live states depend on M16 publishing to `ServiceStatus`, coded against its API)

## contract_change_request
- none

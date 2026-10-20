# M17 — App UI v2: Home, Stats, Settings, Onboarding, navigation

Wave 6. Goals: G2 (design ⇄ function), G1 (UI for F3-F7, F9), G3 (en + ko, plurals). Binding: `docs/04_DESIGN_SYSTEM.md`,
`docs/05_LOCALIZATION.md`. Use M12 components/theme only — no local re-implementations, no color literals.

## Owned files
- `MainActivity.kt`, `ui/home/HomeScreen.kt`, `ui/stats/StatsScreen.kt` (new), `ui/settings/SettingsScreen.kt`,
  `ui/onboarding/OnboardingScreen.kt`, `ui/Permissions.kt`
- `res/values*/strings_onboarding.xml`, `res/values*/strings_home.xml` (new; move the `home_*` keys here),
  `res/values*/strings_settings.xml`, `res/values*/strings_stats.xml` (new) — en `values/` + `values-ko/`

## Inputs (read-only)
M12 `ui/theme/*`, `ui/components/*`, `effects/AlertPreview.kt`; M16 `detect/ServiceStatus.kt`; M14 `AppSettings` v2, `SettingsRepository`,
`EmergencyLogRepository` (`entries`, `loaded`); M13 `StatsRepository` (`days`, `firstEpochDay`, `today()`),
`StatsMath`; `Permissions` helpers.

## 1. Navigation (`MainActivity`)
`enableEdgeToEdge()`; `ShortsHunterTheme { Surface { ... } }`; screens Home ⇄ Stats, Home ⇄ Settings
(`rememberSaveable` enum); system/predictive back via `BackHandler` returns to Home; onboarding gate unchanged.
`resumeTick` kept.

## 2. Home
Order (04 §1.4 status first):
1. `HeroStatusCard`: accessibility service on → "Protected" + which apps are watched (from enabled toggles);
   off → error variant, tap opens accessibility settings. While `ServiceStatus.alert` (M16) is `Siren` the hero shows
   "Siren on — N steps left" (live), while `Warning`/`Allowed` it says so too.
2. Setup problems only (`StatusCard`, error): physical-activity permission missing (tap → app details), battery
   optimization not exempt (tap → battery settings). If none, nothing is shown.
3. "Today" (`StatTile` grid): watch time (`formatDuration`), Shorts sessions, resisted (positive), sirens, steps
   walked; free time left today (only when `dailyAllowanceMin > 0`; `max(0, allowance − StatsRepository.today().watchMs)`
   — exact here because opening ShortsHunter closes the watch period, arch §6.4); emergency unlocks today `n / 3` from `EmergencyLogRepository.entries`.
4. Streak tile: "🔥 N-day streak" (positive) using `StatsMath.currentStreak(days, today, firstEpochDay, lastUncleanEpochDay)`.
5. `NavRow`s / buttons: Stats, Settings.
Remove the MVP "siren mode" and "run setup again" items from Home (they live in Settings: one place per setting, G2).

## 3. Stats (new)
`AppTopBar`. 7-day `WeeklyBarChart` of watch minutes (labels = localized narrow weekday, last bar = today), with an
accessible description ("Watch time, last 7 days: …"). Totals for the 7 days (`StatTile`): watch time, sessions,
resisted, sirens, steps walked, emergency unlocks. Streak: current + best (`StatsMath.bestStreak(days, today, firstEpochDay, lastUncleanEpochDay, bestStreakEver)` — M13 attempt 1b signature). Empty state
text when there is no data yet. Data from `StatsRepository.days` / `firstEpochDay` (`collectAsState`).

## 4. Settings
Sections in this order, all with M12 components:
1. Detection targets: YouTube Shorts, Instagram Reels, TikTok (`tiktokEnabled`, caption "whole app").
2. Free time: `IntSliderRow` 0-120 step 5, value "Off" at 0, caption explaining it (D8).
3. Warning: vibration 0-10 ("Off" at 0), wait seconds 0-30.
4. Siren: volume; **Preview** button (plays `AlertPreview` 3 s with the current volume + vibration count; label
   switches to "Stop" while playing; stopped on leaving the screen via `DisposableEffect` **and** on Lifecycle `ON_STOP` (screen off / call / home — P4); disabled with a caption
   while `ServiceStatus.alert` is `Warning` or `Siren`); stop-on-exit switch.
5. Unlock: steps to unlock.
6. Sleep mode: switch + start/end `TimeRow`.
7. Emergency unlocks: today `n / 3` (from `entries`) + last 30 days list with
   `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)`.
8. Language (API 33+ only): `NavRow` showing the current app language, opens
   `Settings.ACTION_APP_LOCALE_SETTINGS` with `package:` Uri (`Permissions.appLocaleSettingsIntent`).
9. About: version name, "No internet permission — everything stays on this device", "Run setup again".
10. Developer (debug builds only, D7): debug dump.
Every `AppSettings` field except `onboardingDone` has exactly one control (04 §8.4).

## 5. Onboarding
Same five steps and Play-policy disclosure, restyled with theme/components; disclosure copy mentions YouTube,
Instagram **and TikTok** (TikTok: only which app is open is used). Keep "Next" gating, permission flows, and
`onboardingDone` write as in MVP.

## 6. Strings
All new/changed keys in en + ko; counts as `<plurals>` (05 §3); remove `tools:ignore="PluralsCandidate"` by
converting the affected strings; glossary terms.

## Acceptance criteria
- AC1 `design_audit.sh` clean for all owned files; every screen under `ShortsHunterTheme`; secondary screens use `AppTopBar`.
- AC2 Home order and conditional items exactly as §2; problem cards open the right system screens.
- AC3 Stats screen per §3 incl. empty state and accessible chart description.
- AC4 Settings per §4: every field once, ranges from `AppSettings.*_RANGE`, "Off" labels at 0, preview start/stop/
  dispose, language row hidden below API 33, localized dates.
- AC5 Onboarding unchanged in flow, disclosure updated for TikTok in en + ko.
- AC6 `l10n_check.py --locales ko` 0 errors; plurals used for counts.
- AC7 Pure helpers (e.g. "free time left" math, value labels) unit-tested if non-trivial.
- AC8 `local_verify.sh` green. Runtime rows: each screen in light/dark, ko/en, TalkBack reads the chart description,
  preview audible and stops on back.

## Out of scope
Translations beyond en/ko (M18), service (M16).

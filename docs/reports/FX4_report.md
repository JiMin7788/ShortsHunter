# FX4 Agent Report — FIX1 attempt 1 (iOS)

Branch: `fix1/FX4` · Goals served: G1 (parity), G2 (design = function), G4 (iOS) · Spec: `docs/modules/FIX1_FINAL_V1.md`
§FX4, `docs/reports/FINAL_V1_B_verdict.json` issues B2, B4, B5, B6, B8, B9, B11, B12.

## Issue → change

| Issue | Change | Evidence |
|---|---|---|
| B2 (major) notifications off: no warning/siren, shield button does nothing visible, Home says nothing | `AppModel.notificationStatusLoaded` + `notificationsOff`; `refreshNotificationStatus()` (runs on every foreground and after the request) saves the permission to the App Group (`SharedStore.loadNotificationsAllowed/saveNotificationsAllowed`, key `notificationsAllowed.v1`). Home: red `NotificationsOffCard` (same `errorContainer` style as the Motion card, both now built on a shared `ProblemCard`) with "Allow notifications" when never asked (step skipped) or "Open Settings" when denied. Shield: when the saved value is false, subtitle `shield_subtitle_open_app` / `…_no_emergency` ("Open ShortsHunter to walk off the shield · N steps left") and the primary button reads `shield_close` "Close", which is what it does (`.close`); never saved → old copy | `testNotificationsAllowedRoundTrip`; `HomeView`, `Components.swift`, `ShieldConfigurationProvider.sirenCard()`; device rows |
| B4 "Run setup again" on Home | Removed from Home; `NavRow(settings_rerun_onboarding)` at the end of Settings › About (Android key). Off-hero tap kept | `SettingsView`, `HomeView` |
| B5 shared concepts: keys / English | Listed items aligned to the Android key and English (ko/ja/zh copied from Android): Home streak `home_streak_value` + `home_streak_label`; Stats streak `stats_streak_days` (no 🔥, as Android) + `stats_streak_current` / `stats_streak_best` (`stats_days`, `stats_streak`, `stats_best_streak` removed); 0 = `settings_off` "Off"; `settings_emergency_today` "Used today: 1 of 3"; `settings_section_emergency` "Emergency unlocks"; `stats_streak_caption`; tiles `stats_tile_sirens/steps/emergency` (en plurals, quantity = the number); `overlay_siren_steps` + `shield_subtitle_no_emergency` "· N steps left" (en plural); `settings_section_language` "Language" + `settings_language` "App language" (`settings_section_general` removed). Cosmetic: `StatTile` padding 16, Home "Today" is a `SectionHeader` with Android's tile grid (`StatTile.gridColumns`, emergency tile `home_tile_emergency_today` "n / 3" like `home_fraction`). Beyond the list, every catalog key that shares an Android name now has the same English: `settings_version %@` "Version 1.0.0" (one line, as Android), `settings_unlock_steps_value` and new `settings_free_time_value` (en plurals "N minutes"); iOS-specific copy under an Android name got an `_ios` key (`home_hero_off_body_ios`, `settings_free_time_caption_ios`). iOS-only keys kept | comparison script: 50 catalog keys share Android names, 50 identical English, 0 different |
| B6 Stats empty state; Home limits | `StatsMath.hasData` (pure, tested); Stats shows `stats_empty_ios` instead of chart + totals until any counter exists, streak section stays. Home "Today" gains the "Limits reached" tile (`stats_tile_limits`) | `testHasDataOnlyWithANonZeroCounter`; `StatsView`, `HomeView` |
| B8 "Resisted" means days on iOS | Tile relabelled `stats_tile_resisted_days` "Days resisted" (iOS-only key: different number than Android) + caption `stats_resisted_caption_ios` under the totals | `StatsView` |
| B9 stale / wrong numbers | (a) `home_state_granted` → "Unlocked: up to %lld min of use, then the shield returns" (5 locales). (b) `LockSnapshot.shieldSteps` = `unlockSteps` when a shield goes up (`reached()`, standing shield in `armLimit()`), cleared when it lifts; tolerant decoding. `walkTotal(fallback:)` = `max(shieldSteps ?? fallback, remaining)`; WalkView uses it, so 100 → 200 with 70 left shows "30 of 100" | 6 new reducer/persistence tests (below) |
| B11 onboarding | `onb_skip` "Skip" on Motion / Notifications while the permission is missing; notifications step shows `notif_denied_body` (the Home card text) when not allowed; `ProgressView` (step + 1) / 6 under the step counter | `OnboardingView` |
| B12 background behind NavigationStack | `View.screenBackground()` (`Theme.background.ignoresSafeArea()`) inside Onboarding, Home, Stats, Settings and Walk; root modifier kept | `Components.swift` + 5 screens; device row |

New core tests: `testShieldRecordsStartingSteps`, `testRaisingStepsMidShieldKeepsWalkTotal`,
`testLoweringStepsMidShieldStaysWithinTotal`, `testShieldStepsClearedWhenShieldLifts`,
`testWalkTotalFallbackForSnapshotsWithoutShieldSteps`, `testShieldStepsSurviveEncoding`,
`testNotificationsAllowedRoundTrip`, `testHasDataOnlyWithANonZeroCounter` (+ `shieldSteps` nil assertion in
`testSnapshotDecodesWithoutNewerFields`).

## Files changed
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/LockStateMachine.swift` — `shieldSteps`, `walkTotal(fallback:)`, set/clear in the reducer
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/SharedStore.swift` — notification permission load/save
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/StatsMath.swift` — `hasData`
- `ios/ShortsHunterCore/Tests/ShortsHunterCoreTests/{LockStateMachineTests,CoreHelpersTests,TestSupport}.swift` — tests, fake store
- `ios/ShortsHunter/{AppModel,Components,HomeView,StatsView,SettingsView,WalkView,OnboardingView}.swift`
- `ios/ShieldConfiguration/ShieldConfigurationProvider.swift`, `ios/ShieldAction/ShieldActionHandler.swift` (doc only)
- `ios/Resources/Localizable.xcstrings` — keys below; `ios/README.md` — notes
- `CLAUDE_CODE_TODO.md` — iOS header count + 6 rows; this report

## Verify
- Core (WSL, Swift 6.4.1, clean copy): `Executed 86 tests, with 0 failures (0 unexpected)` (was 78), 0 compiler warnings.
- Catalogs (Python): both parse as JSON and are byte-identical to Xcode's formatting on a round trip; keys sorted;
  `Localizable.xcstrings: 123 keys, 629 string units`, `InfoPlist.xcstrings: 2 keys, 10 string units` (unchanged);
  every key has en, ko, ja, zh-Hans, zh-Hant, every unit `translated`, plural forms only in en; placeholder
  multiset per unit = the key's (except the 5 tile-label plurals, whose text has no number by design);
  `code keys: 123, catalog keys used: 123/123`; glossary wrong-variant and zh number-spacing scan → `OK: no issues`.
- Android comparison: every catalog key whose name exists in `app/src/main/res/values/strings_*.xml` has the same
  English (50/50).
- LF line endings on every changed file; no color literal outside `Theme.swift`; no network API.
- App / extension Swift is UNVERIFIED (no Xcode): APIs used are iOS 17-era SwiftUI (`ProgressView(value:total:)`,
  `LazyVGrid`, `Text(_:format:)`, `String(localized:)`), all already used elsewhere in the target or standard.

## Localization (05 §2-§3)
- Added (25, of which 11 replace a removed key): `notif_denied_title`, `notif_denied_body`, `shield_close`, `shield_subtitle_open_app %lld`,
  `shield_subtitle_open_app_no_emergency %lld`, `stats_empty_ios`, `stats_resisted_caption_ios`,
  `stats_tile_limits %lld`, `stats_tile_resisted_days %lld`, `onb_skip`, `settings_free_time_value %lld`,
  `home_streak_value %lld`, `home_streak_label`, `home_tile_emergency_today`, `settings_off`,
  `settings_section_language`, `settings_rerun_onboarding`, `settings_version %@`, `stats_streak_current`,
  `stats_streak_best`, `stats_tile_sirens/steps/emergency %lld`, `home_hero_off_body_ios`,
  `settings_free_time_caption_ios`.
- Removed: `home_emergency_label`, `home_emergency_value`, `home_hero_off_body`, `home_rerun_onboarding`,
  `settings_free_time_caption`, `settings_free_time_off`, `settings_section_general`, `settings_version`,
  `stats_best_streak`, `stats_days`, `stats_emergency`, `stats_resisted`, `stats_sessions`, `stats_sirens`,
  `stats_steps`, `stats_streak`.
- Changed: `home_state_granted`, `overlay_siren_steps`, `shield_subtitle_no_emergency`, `settings_emergency_today`,
  `settings_section_emergency`, `settings_language`, `settings_minutes_value` (en "N minutes", same form as the
  free-time value next to it), `settings_unlock_steps_value`, `stats_streak_caption`, `stats_streak_days`.
- Shared keys copy ko/ja/zh from Android verbatim. New iOS-only ja/zh follow M18's conventions (ブロック / 屏蔽 /
  封鎖 for the shield, 歩行画面 / 步行页面 / 步行畫面, ja space around Latin words, zh no space around numbers).

## Design system checklist (04 §8)
- §8.1 no color literal outside `Theme.swift`; §8.3 every visible string from the catalog (numbers via
  `Text(verbatim:)`); §8.7 same keys / order as Android for Home (status → problems → today → streak → nav), Stats
  (empty state, streak) and Settings › About (version, caption, Run setup again); problem cards `errorContainer`,
  positive numbers `secondary`; §2 background token on every screen (B12).

## Unverified / runtime-only (logged in `CLAUDE_CODE_TODO.md` › iOS)
- Notifications-off Home card (Allow / Open Settings); shield copy and "Close" with notifications off, and whether
  the system refreshes a cached shield card after the App Group value changes; plural label variants build;
  screen backgrounds; walk total after a steps change; empty Stats / Home tiles / Settings rerun / onboarding Skip,
  caption and progress bar.

## Runtime plan rows (for `docs/release/runtime_test_plan.md` §v1, FX5)
- iOS notifications off: Home card shown; shield says "Open ShortsHunter to walk off the shield", button "Close";
  allowing notifications restores "Walk to unlock" after the app is opened.
- iOS walking screen total stays at the shield's starting steps after "Steps to unlock" changes.
- iOS fresh install: Stats empty-state text; Home "Today" 4 tiles; Settings › About › Run setup again.

## Open questions / assumptions
- Shield primary label: the verdict only asked for the subtitle; with notifications off the button can only close
  the app, so it is labelled "Close" too (04 §1 design = function). Revert to `walk_unlock` if the Lead prefers.
- The saved permission refreshes whenever the app comes to the foreground; if notifications are turned off in iOS
  Settings and the app is not opened, the shield keeps the walk copy until the next app launch (extensions can't
  read the permission synchronously in `ShieldConfigurationDataSource`).
- Tile labels are en plurals without a number in the text (quantity = the number above, as Android
  `stats_tile_*`). This is valid `.stringsdict` output; build check logged for the Mac.
- ko `stats_tile_resisted_days` = "참은 날" (glossary label form is "참았어요"; ja/zh keep 我慢できた / 忍住了) — for
  M18's ja/zh/ko wording pass, as FIX1 plans.
- FX3 may change Android English of shared keys (B3 strict caption, B10 sleep caption, C8); M18 should re-run the
  name-collision comparison after the merge.

## blocked_by
- none

## contract_change_request
- none (`SharedStore` is the iOS core protocol, `ios/**`)

# FZ2 Agent Report — FIX3 attempt 1 (iOS)

Branch: `fix3/FZ2` (main merged first) · Spec: `docs/modules/FIX3_FINAL_V1_2.md` §FZ2, Lead decisions L-Z1, L-Z2 ·
Issues: `FINAL_V1_B2_verdict.json` 2 and 6, `FINAL_V1_C2_verdict.json` 5.

## Issue → change

| Issue | Change | Evidence |
|---|---|---|
| B2-2 (major), L-Z2 | Core: `LockStateMachine.strictEnded(_:env:)`: same day, `.monitoring`, `strictUntil` passed. `armLimit` now drops an ended `strictUntil`, so the check fires once. App: `onForeground()` sends `.dayRolled`, then `.resync` when `strictEnded`. `resync` → `armLimit` gives the standing shield when no free time is left, else re-arms the remaining free time. Home `.monitoring` line follows the real state: strict (window running), else bedtime only when `AppModel.inSleepWindow` (`LockEnv.make(...).inSleepWindow`), else "Daily free time" only while `freeTimeMin > usageMin`, else new `home_state_limit_next` ("The next N minute of use brings the shield back"; only until the resync lands) | `testStrictEndedOnlyAfterTheWindowWhileMonitoring`, `testResyncAfterStrictEndedWithoutFreeTimeRaisesStandingShield`, `testResyncAfterStrictEndedWithFreeTimeLeftArmsTheRest`, `testResyncInsideStrictWindowKeepsIt`; runtime row in `CLAUDE_CODE_TODO.md` › iOS |
| B2-6 | Rule numbers come from core constants through `%lld` placeholders, all 5 locales: `settings_emergency_caption_ios %lld %lld %lld` (`EmergencyLog.dailyLimit`, new `LockStateMachine.strictWindowMin` = 30 with `strictWindow` derived from it, `strictThresholdMin`), `home_state_strict %@ %lld`, `notif_warning_body %lld`, `home_state_warned %lld`, `notif_denied_body %lld`, `onb_notif_body %lld`, `stats_resisted_caption_ios %lld` (`ThresholdPlan.warningLeadMin`), `onb_intro_body_ios %lld` (`HunterSettings().unlockSteps` default 100). English plurals where the number counts minutes on its own; multi-argument strings use "min" (no plural needed) | `testStrictWindowConstantsAgree`; catalog check |
| C2-5 | `stats_empty_ios` en: "…your sirens, steps and days resisted show up here." | catalog |
| L-Z1 | `Theme.Alert.warning` = `#B35C00`. Nothing references it at the moment (the warning is a notification), so the value is kept for palette parity | `Theme.swift` |

Numbers left in the copy on purpose: `settings_emergency_empty` "last 30 days" (shared Android key and wording),
`stats_week_header` / `stats_chart_a11y` "7 days" (chart length), `settings_free_time_caption_ios` "0 =" (the setting
value).

## Files changed
- `ios/ShortsHunterCore/Sources/ShortsHunterCore/LockStateMachine.swift`, `Tests/.../LockStateMachineTests.swift`
- `ios/ShortsHunter/{AppModel,HomeView,SettingsView,StatsView,OnboardingView,Components,Theme}.swift`, `ios/Shared/Notifier.swift`
- `ios/Resources/Localizable.xcstrings` (124 keys: 8 re-keyed with placeholders, `home_state_limit_next %lld` added, `stats_empty_ios` en)
- `CLAUDE_CODE_TODO.md` (iOS header count, 2 device rows), this report

## Verify
- Core (WSL Swift 6.4.1, clean copy in /tmp): `Executed 91 tests, with 0 failures (0 unexpected)` (86 before), 0 warnings.
- Catalogs (Python): JSON in Xcode formatting, keys sorted, `124 keys, 638 string units` + InfoPlist 2 keys. Every key
  has 5 locales, all `translated`, plural forms only in en. Placeholder multiset per unit = the key's, with positional
  `%1$… %2$…` in multi-argument strings. `code keys: 124, catalog keys used: 124/124`. Glossary / zh spacing scan → `OK: no issues`.
- LF endings on all changed files. App and extension Swift is UNVERIFIED (no Xcode). `ShortsHunterCore` is now
  imported in `OnboardingView` and `Components` for the constants.

## Open questions / assumptions
- L-Z2 is implemented for every ended strict window that is still `.monitoring`, not only the "no free time left"
  case. When free time is left, the stale 1-minute limit is just as wrong, and `resync` re-arms the remainder.
- An ended window is only noticed when the app comes to the foreground; extensions get no callback at expiry.

## contract_change_request
- none

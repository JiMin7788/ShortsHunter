# M09 Agent Report — attempt 1

## Files changed
- `app/src/main/java/com/shortshunter/app/MainActivity.kt` — rewrite: `ComponentActivity` + `setContent { MaterialTheme { … } }`; `resumeTick` (`mutableIntStateOf`) incremented in `onResume`; local-state navigation (onboardingDone=false → Onboarding, else Home ⇄ Settings with `BackHandler`); renders nothing until DataStore's first emission (no onboarding flash).
- `app/src/main/java/com/shortshunter/app/ui/Permissions.kt` — new, android tier: spec API + `isServiceListed` (internal, pure parsing), `appDetailsSettingsIntent`, `open` (ActivityNotFound → `ACTION_SETTINGS` fallback).
- `app/src/main/java/com/shortshunter/app/ui/onboarding/OnboardingScreen.kt` — new: 5-step list (소개 / 접근성 안내 / 신체 활동 / 배터리 / 완료), 다음·이전 + system back.
- `app/src/main/java/com/shortshunter/app/ui/home/HomeScreen.kt` — new: status cards (접근성, 걸음 권한, 배터리 예외, 오늘 긴급 해제 n/3, D1 사이렌 모드), 설정 / 온보딩 다시 보기.
- `app/src/main/res/values/strings_onboarding.xml` — new: all Korean strings (`onb_*`, `home_*`).

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| AC1 | Step 2 strings `onb_a11y_*` copy `docs/release/accessibility_declaration.md` §4 verbatim (read info, why, not stored/transmitted, no actions, other-app events); debug-dump line shown only when `BuildConfig.DEBUG` (D7). Consent text + "동의하고 설정 열기" button is the only path to settings and precedes it; "다음" `enabled = a11yOn`. | code ✔ / runtime-only (visual) |
| AC2 | `if (Build.VERSION.SDK_INT >= Q)` guards the `RequestPermission` launcher; below 29 shows `onb_activity_not_needed`. Denial → `activityDenied` shows E6 warning + "앱 설정에서 허용하기" (permanent-denial fallback); step skippable ("건너뛰기"). | code ✔ / runtime-only |
| AC3 | All status reads are `remember(resumeTick) { … }` in both screens; `MainActivity.onResume` increments the tick. Emergency count also keyed on `EmergencyLogRepository.entries`. | runtime-only (needs resume from system settings) |
| AC4 | Permissions.kt imports `android.*` only → android tier `ANDROID COMPILE OK`. Matching: ad-hoc kotlinc check of `isServiceListed` with 10 cases (null/empty, short `pkg/.detect.X`, full form, upper-case, multi-entry list, other service, other package, malformed) → all pass. | ✔ |
| AC5 | No hard-coded UI text in Kotlin; every string via `stringResource(R.string.onb_*/home_*)`. | ✔ |
| AC6 | Compose files listed UNVERIFIED by verify.sh; logged in CLAUDE_CODE_TODO.md (Build + Runtime sections). | ✔ |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M09 tools/verify/verify.sh all`
- pure: 90/90 tests · android compile: ok (Permissions.kt included)
- unverified (androidx/kotlinx): MainActivity.kt, ui/onboarding/OnboardingScreen.kt, ui/home/HomeScreen.kt (plus other modules' files)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- Compose compile of the three M09 Compose files (BOM 2024.12.01 / activity-compose 1.9.3).
- Device flow: disclosure → settings → status refresh; permission dialog + denial; battery screen; onboardingDone persistence; Home refresh; Home ⇄ Settings back.

## Open questions / assumptions
- `isServiceListed` has no JUnit test in `app/src/test` because Permissions.kt is android tier (the pure-tier test run does not put android.jar on the classpath). Covered by an ad-hoc scratch check only. If the Lead wants a permanent test, the parser could move to a pure-tier helper file (outside M09's ownership row as specified).
- Emergency limit shown as `AlertConfig().emergencyDailyLimit` (3) since AppSettings has no such field.
- Home's step-permission card opens App info (not a runtime request) — the request launcher lives in onboarding only; keeps Home simple.
- `onb_a11y_debug_dump` is shown in debug builds only, matching D7 ("release never dumps") and the declaration's optional line.
- `onRerunOnboarding` / `onDone` are invoked after the DataStore write; navigation is driven by the settings Flow, so the callbacks only reset the Home/Settings sub-state.

## blocked_by
- M08 `SettingsScreen(onBack)` must compile for MainActivity to compile (present at `ui/settings/SettingsScreen.kt`, signature matches).

## contract_change_request
- none

## Attempt 1 follow-up (Lead minors after PASS)
- "시작하기" (OnboardingScreen) and "온보딩 다시 보기" (HomeScreen): `saving` state disables the button while the DataStore write is in flight (`enabled = !saving`, reset in `finally`). Navigation relies solely on the `onboardingDone` Flow; the `onDone()`/`onRerunOnboarding()` calls after the write are best-effort (the scope may be cancelled when the screen leaves composition) and only reset MainActivity's Home/Settings sub-state.
- MainActivity: removed the redundant outer `BackHandler` (and its import) in the Settings branch; `SettingsScreen` handles back itself.
- Re-verify: `VERIFY_OUT=/tmp/sh-verify-M09 tools/verify/verify.sh all` → pure 90/90, android compile OK; Compose files remain UNVERIFIED (CLAUDE_CODE_TODO.md entries unchanged).

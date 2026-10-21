# FZ5 Agent Report — attempt 1

Branch: `fix3/FZ5` (main merged first) · Source: `docs/modules/FIX3_FINAL_V1_2.md` §FZ5,
`docs/reports/FINAL_V1_A2_verdict.json` issue 3, Lead decision (a) · Rules kept: P1-P4, E1-E6, D1-D13, FIX1/FIX2

## Problem
After a reconnect (crash / LMK restart, accessibility toggled off and on, `uiautomator dump`) the strict window
comes back from the emergency log (A11), but `rearmRequired` lived only in the old controller. The L-R4 first
classification then saw the Short that the emergency unlock had released and started a strict siren at once (counted,
streak broken). The E6 re-arm was lost the same way.

## Files changed
- `detect/RearmPersistence.kt` (new, pure) — `RearmStore` (load / save / clear one timestamp) and `RearmPersistence`:
  `onTransition(prev, next, now)` saves `now` when `rearmRequired` turns true and clears the time when it turns false;
  `onFirstClassification(shortsVisible)` re-applies the re-arm through `seed` if the first classification after connect
  shows Shorts, and drops the persisted value in every other case.
- `alert/AlertController.kt` — `seedRearm(rearmAtMs): Boolean`. It works only from Idle with nothing visible and only
  inside one strict window of the re-arm time (`rearmAtMs <= now < rearmAtMs + strictWindowMs`). It sets
  `rearmRequired = true` right before the first ShortsVisible is dispatched, so that ShortsVisible is reduced to Idle
  with no effects. It is not an event: no effects and no `onTransition`.
- `detect/VisibilityTracker.kt` — optional constructor callback `onFirstClassification(shortsVisible)`, called once per
  connection with the first classification's result, before anything is dispatched.
- `detect/ShortsHunterService.kt` — wiring:
  - `PrefsRearmStore`: app-private SharedPreferences `rearm_guard`, one long `rearm_at_ms`, written with `commit()`.
  - `onTransition` forwards to `RearmPersistence`.
  - The tracker's `onFirstClassification` goes to `RearmPersistence`.
  - `rearm = null` at the start of `tearDown()`, so the ScreenOff from `shutdown()` (not a real screen off) does not
    clear the value. A real screen off still clears it (L-A1).
- `detect/VisibilityTrackerTest.kt` — the Rig optionally wires a fake store and shares the emergency log across
  "connections"; 7 tests.
- `CLAUDE_CODE_TODO.md` — 1 device row.

## AC → test
| Requirement | Test |
|---|---|
| Emergency unlock on a Short → new tracker + controller with the strict window seeded → the L-R4 classification sees the Short → no siren (Idle, re-armed, no siren counted); Shorts left and reopened → strict siren; value cleared on ShortsGone | `fz5_reconnectOnTheReleasedShort_strictSeedFirst_noSiren_thenLeaveAndReopen_strictSiren` |
| Emergency log loaded after the first classification (coroutine order) | `fz5_reconnect_strictSeedAfterTheClassification_stillNoSiren` |
| E6 re-arm survives a reconnect; after leaving, a normal warning | `fz5_e6RearmSurvivesAReconnect_noWarningAgainOnTheSameShort` |
| Stale value (older than the strict window) ignored and dropped | `fz5_staleFlag_olderThanTheStrictWindow_isDroppedAndAlerts` |
| First classification without Shorts → value dropped, later Shorts alert (no stuck re-arm, `rearmRequired ⇒ shortsVisible`) | `fz5_firstClassificationWithoutShorts_dropsTheFlag_laterShortsAlert` |
| Real screen off clears the value; it applies only to the first classification | `fz5_realScreenOffClearsTheFlag_andItOnlyAppliesToTheFirstClassification` |
| `seedRearm` guards: Idle and not visible only, within one window, clock moved back refused | `fz5_seedRearm_onlyFromIdleNotVisible_withinOneStrictWindow` |
| Teardown's `shutdown()` does not clear the value | code review (service, android tier); runtime row |

## Verify
- `bash tools/verify/local_verify.sh` → `== unit tests: 405/405 passed`, `== lint: 0 errors, 7 warnings`,
  `== kotlin warnings: 0`, `BUILD SUCCESSFUL`
- `python tools/verify/l10n_check.py --strict-identical` → 0 errors (no strings changed)

## Hard rules
- P1: the value lives in app-private prefs. `allowBackup=false` and `data_extraction_rules` exclude the sharedpref
  domain from cloud backup and device transfer. No network.
- P2: only one timestamp is stored, with no content and no package names.
- P3: untouched.
- P4: a call or screen off still stops everything, and a real screen off clears the value.
- FIX1/FIX2 behavior is unchanged; all earlier tests pass.

## Runtime plan row (for docs/release/runtime_test_plan.md §v1, M18)
- Siren on a Short → emergency unlock while staying on it → toggle the accessibility service off and on (or
  `adb shell uiautomator dump`) within 30 min → no siren on that Short. Swipe home and reopen Shorts → siren at once
  (strict). Same with the E6 gray card instead of the unlock → no second warning on the same Short.

## Open questions / assumptions
- The E6 re-arm uses the same one-strict-window bound as the emergency case, so the value always has an expiry. An E6
  value older than 30 min is dropped, and the same Short then gets the warning and hint again (harmless).
- A Keep result from the first classification (for example the shade is down) also drops the value, as decided ("only
  the first post-connect classification").
- The "within the strict window" check uses the persisted re-arm time, not the seeded `strictUntilMs`. That way it does
  not depend on whether the emergency log loads before or after the first classification.

## FW1 follow-up (FINAL_V1_A3 issue 1)
- Seam: a real screen off before the first post-connect classification, or a connect with the screen already off, did
  not clear the persisted re-arm. The fresh controller has nothing to clear, and L-R4 skips the classification while
  the screen is off. Result: a later Short within 30 min got no alert instead of the strict siren.
- Fix: `VisibilityTracker` resolves `onFirstClassification(false)` on a screen off seen before the first
  classification, and in `init` when it is constructed with `screenOn = false`. This drops the value (`resolveFirstClassification`
  makes sure the callback runs once per connection). A screen off after the first classification is still handled by
  the controller transition (L-A1 → `RearmPersistence.onTransition`).
- Tests: `fw1_connectWithTheScreenOff_dropsThePersistedRearm_thenShortsWithinTheWindow_strictSiren`,
  `fw1_screenOffBeforeTheFirstClassification_dropsThePersistedRearm_thenStrictSiren`,
  `fw1_screenOffAfterTheFirstClassification_isHandledByTheControllerTransition`.
- Verify: `local_verify.sh` → 410/410 tests, lint 0 errors / 7 warnings, 0 Kotlin warnings, BUILD SUCCESSFUL.

## blocked_by
- none

## contract_change_request
- none

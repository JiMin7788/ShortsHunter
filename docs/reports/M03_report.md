# M03 Agent Report — attempt 1

## Files changed
- `app/src/main/java/com/shortshunter/app/alert/AlertStateMachine.kt` — new; pure reducer `AlertStateMachine.reduce(s, e, env, cfg): Transition` per the M03 transition table (global E1/E2 first, then per-state rows; helpers `stop`, `enterSiren`, `detect`, `left`, `secs`).
- `app/src/test/java/com/shortshunter/app/alert/AlertStateMachineTest.kt` — new; 28 JUnit4 tests asserting exact snapshots and exact ordered effect lists.

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | `ac1_happyPath_idleWarningSirenStepsIdle` | pass |
| AC2 | `ac2_shortsGoneDuringWarningCancels`, `ac2_shortsVisibleDuringWarningIsNoOp` | pass |
| AC3 | `ac3_d1_sirenPersistsOnExitAndUnlocksBySteps`, `ac3_d1_stopSirenOnExitTrueStops`, `ac3_shortsVisibleDuringSirenOnlySetsFlag` | pass |
| AC4 | `ac4_d3_stepsCompletedWhileVisibleRestartsWarning`, `ac4_d3_stepsCompletedAfterShortsGoneGoesIdle` | pass |
| AC5 | `ac5_screenOffFromEveryState` (Idle/Warning/Siren/SleepAlert; rearm + strict unchanged) | pass |
| AC6 | `ac6_callStartedFromEveryState`, `ac6_inCallAnyEventStops`, `ac6_shortsVisibleIgnoredInCallThenWarningAfterCall`, `ac6_shortsGoneInCallClearsVisibleAndRearm` | pass |
| AC7 | `ac7_sleepDetectGoesToSleepAlert`, `ac7_warningElapsingInSleepGoesToSleepAlert`, `ac7_shortsGoneClearsSleepAlert`, `ac7_sleepAlertOtherEventsNoOp` | pass |
| AC8 | `ac8_emergencyAllowedUnderLimit`, `ac8_emergencyWhileNotVisibleNoRearm`, `ac8_emergencyRejectedAtLimit`, `ac8_emergencyOutsideSirenIsNoOp`, `ac8_strictWindowSkipsWarningThenExpires` | pass |
| AC9 | `ac9_rearmIgnoresShortsVisibleUntilShortsGone` | pass |
| AC10 | `ac10_stepsUnavailableUnlocksWithoutRecordAndRearms` | pass |
| AC11 | `ac11_zeroDelayGoesStraightToSirenWithVibrate` | pass |
| AC12 | `ac12_overlayModelsCarryCorrectValues` (2500 ms → 3 s, 1000 ms → 1 s, emergencyLeft clamped at 0, stepsRemaining) | pass |
| AC13 | `ac13_staleWarningElapsedIsNoOp`, plus `idleOtherEventsNoOp` | pass |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M03 tools/verify/verify.sh all`
- pure: 69/69 tests passed (28 of them M03) · android compile: ok
- unverified (androidx/kotlinx): none in M03 (others: `MainActivity.kt`, `settings/EmergencyLogRepository.kt`, `settings/SettingsRepository.kt` — not owned)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- none new — M03 is pure tier, fully compiled and tested in the sandbox. Gradle run is covered by the existing "Full build + unit tests" item.

## Open questions / assumptions
- In-call `ShortsVisible`/`ShortsGone`: state forced to Idle with `stop(state)`; only the shortsVisible/rearm bookkeeping from the global row is applied (strictUntilMs untouched).
- `ShortsVisible` while in Warning/SleepAlert/Idle-with-rearm also sets `shortsVisible=true` (per the "no-op except shortsVisible bookkeeping" note). Harmless since those states imply it was already true.
- `Warning → WarningElapsed` inside the sleep window emits only `[ShowOverlay(Sleep)]` (no second Vibrate, no CancelWarning) — literal table reading; the timer has already fired.
- D3 re-detect after a step unlock is evaluated on the post-stop Idle snapshot, so an active strict window or sleep window applies (strict → siren again immediately; sleep → SleepAlert). Effects = `stop(Siren) + detect effects`, in that order.
- `Step` with `stepsRemaining <= 1` (including a malformed `Siren(0)`) is treated as completion (`rem <= 0`).
- `secs` uses `ceil(ms / 1000.0).toInt()` (saturating, never throws); only reached when `warningDelayMs > 0`.

## blocked_by
- none

## contract_change_request
- none

---

# Attempt 2 — contract change (E6: `AlertEnv.stepsAvailable`, `OverlayModel.StepsUnavailableHint`)

## Files changed
- `alert/AlertStateMachine.kt` — `enterSiren`: if `!env.stepsAvailable` → Idle, `rearmRequired = true`, effects `prefix + [ShowOverlay(StepsUnavailableHint)]` (no StartSiren/StartSteps). Because every siren entry path (WarningElapsed, strict window, delay 0, D3 re-detect) goes through `enterSiren`, the rule covers all of them. Siren + StepsUnavailable now emits `stop(Siren) + [ShowOverlay(StepsUnavailableHint)]`.
- `alert/AlertStateMachineTest.kt` — AC10 updated (hint last); new AC10b tests: `ac10b_warningElapsedWithoutSteps` (`[hint]`), `ac10b_strictWindowWithoutSteps` (`[Vibrate(3), hint]`), `ac10b_zeroDelayWithoutSteps` (`[Vibrate(3), hint]`), `ac10b_d3RedetectWithoutSteps` (`stop(Siren) + [Vibrate(3), hint]`), `ac10b_rearmAfterHintHoldsUntilShortsGone`. 33 M03 tests total.

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M03 tools/verify/verify.sh pure` (real JUnit 4.13.2)
- M03: all 33 tests pass. Whole pure tier: OK (100 tests). The first run failed 1/96 in M07's `AlertControllerTest.stepsUnavailable_isQueuedAndProcessedAfterCurrentEffects`, which still expected the attempt-1 effects. On the retry about 1 minute later (after M07's update) everything was green.
- android tier was not run (Lead: OverlayPresenter is pending M05).

## Open questions / assumptions
- On the stepsAvailable=false path, any detect prefix (`Vibrate(n)`) is kept before the hint. In a WarningElapsed entry the hint replaces the Warning overlay without an explicit CancelWarning/HideOverlay; the timer has already fired, and the overlay is replaced in place (OverlayPort.show "show or update in place").
- `rearmRequired = true` is set unconditionally per the spec. Every path reaching enterSiren has `shortsVisible = true`, so this matches `rearmRequired = shortsVisible`.

## blocked_by
- none (the transient M07 test mismatch was resolved by M07, see Verify)

## contract_change_request
- none

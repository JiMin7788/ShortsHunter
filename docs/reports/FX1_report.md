# FX1 Agent Report — attempt 1

Branch: `fix1/FX1` · Source: `docs/modules/FIX1_FINAL_V1.md` (FX1 + Lead decisions), `docs/reports/FINAL_V1_A_verdict.json`
issues A1, A2 (service part), A3, A4, A6, A7, A11, A13, A15, A16 · Goals: G1, G5, G6 · Rules kept: P1-P4, E1-E6, D1-D13

## Files changed
- `alert/AlertStateMachine.kt` — L-A1: ScreenOff also clears `rearmRequired` (strict window kept). L-A4: Allowed +
  AllowanceElapsed runs detection with `env.allowanceLeftMs` when it is >= `ALLOWANCE_JITTER_MS` (1 000 ms), else
  with 0. New public pure helper `sirenOverlay(stepsRemaining, emergencyUsedToday, cfg)` (one "unlocks left" formula
  for the reducer and the controller refresh).
- `alert/AlertController.kt` — A11 `seedStrictWindow(lastEmergencyAtMs: Long?)`; A16 `refreshOverlay()`; A15 KDoc
  note at the StartSteps mapping (accepted edge, runtime-only).
- `detect/VisibilityTracker.kt` (new, pure) — A13/A3/A6: the service's visibility bookkeeping (§6.3 dedup, GoneFilter
  re-check flag, 300 ms throttle, L3 checkpoint, screen state, settings gate) behind `TimerPort`s and a small
  `ActiveWindowPort` (reads `rootInActiveWindow` once).
- `detect/ShortsHunterService.kt` — thin Android adapter around `VisibilityTracker`; `AlarmVolumeGuard.restorePending(this)`
  first in `onServiceConnected` (A2 part); initial screen state from `PowerManager.isInteractive` + screen on/off
  forwarded (A3); settings emissions forwarded (A6); once `EmergencyLogRepository.loaded`, seeds the strict window
  from the latest entry and refreshes a running Siren card (A11/A16).
- `env/CallStateMonitor.kt` — A7: `isCallMode(mode) = mode != MODE_NORMAL && mode >= 0` (top-level, internal, pure).
- `stats/StatsRepository.kt` — A13: merge steps extracted into pure `internal object StatsMerge`
  (`applyDeltas`, `onLoad`, `toDisk`, `afterWrite`) over `internal data class StatsValues`; the class keeps only
  DataStore I/O + coalescing. Behavior unchanged (same keys, same min/max merges, same "write only changed keys").
- Tests: `alert/AlertStateMachineTest.kt`, `alert/AlertControllerTest.kt` (updated + new), new
  `detect/VisibilityTrackerTest.kt`, `stats/StatsMergeTest.kt`, `env/CallStateMonitorTest.kt`;
  `stats/StatsTrackerTest.kt` (2-line fixture fix, see "Ownership exception").
- `CLAUDE_CODE_TODO.md` — 9 device rows appended (Runtime checks).

## Issue → change → test
| Issue | Change | Test / evidence | Status |
|---|---|---|---|
| A1 (L-A1) re-arm stuck after screen off | `reduce(ScreenOff)` → `rearmRequired = false`, strict kept | `AlertStateMachineTest.ac5_screenOffFromEveryState` (updated: re-arm cleared), `lA1_emergencyOnShortsThenScreenOff_nextShortsInStrictWindowGoesStraightToSiren`, `lA1_…AfterStrictWindowWarns`, `lA1_stepsUnavailableRearmThenScreenOff_nextShortsAlertsAgain`; `AlertControllerTest.fix1_lA1_…strictSiren`; scenario with tracker + controller: `VisibilityTrackerTest.scenario_lA1_emergencyOnShorts_screenOff_otherApps_shortsAgainInStrictWindow_sirenAtOnce`, `scenario_lA1_…shortsHoursLater_warns` | done |
| A2 (service part) | `AlarmVolumeGuard.restorePending(this)` first in `onServiceConnected` (guard API not edited) | code review (android tier); runtime row "FX1 L-A2" | done (runtime-only) |
| A3 screen-off guard | tracker ignores every event and never emits ShortsVisible while the screen is off; initial state from `PowerManager.isInteractive`; ScreenOff cancels throttle + checkpoint | `VisibilityTrackerTest.a3_screenOff_dispatchesScreenOff_forgetsVisibility_cancelsPendingWork`, `a3_whileScreenOff_noEventIsClassified_untilScreenOn`, `a3_screenOffAtConnect_ignoresEventsUntilScreenOn`, `a3_classificationQueuedBeforeScreenOff_neverEmitsVisible`, `scenario_a3_screenOffDuringSiren_stopsIt_andShortsEventsWhileOffStartNothing`; runtime row (screen lock None) | done |
| A4 (L-A4) Allowed across midnight | `left >= 1 000 ms` → detect with that free time (re-enters Allowed; sleep window still beats it), else 0 | `AlertStateMachineTest.lA4_allowanceElapsedWithNewDaysFreeTime_reentersAllowed`, `lA4_jitterThresholdIsOneSecond`, `lA4_newDayInsideSleepWindow_sleepStillBeatsFreeTime`, `m14ac5_allowanceElapsedStartsNormalWarning` (0 / 1 / 999 ms → warning); `AlertControllerTest.fix1_lA4_allowedAcrossMidnight_reentersAllowedWithNewDaysFreeTime` (service formula + StatsTracker, UTC) | done |
| A6 settings loaded | tracker has no targets until the first `onSettings` → every event ignored | `VisibilityTrackerTest.a6_beforeSettingsLoad_everyEventIsIgnored` | done |
| A7 call mode | `mode != MODE_NORMAL && mode >= 0` | `CallStateMonitorTest` (normal, 6 known modes, unknown 7/42/…, negative) | done |
| A11 strict seed | `AlertController.seedStrictWindow(last)`: `until = min(last, now) + strictWindowMs`, max-merged, no effects/observer; service calls it once the log is loaded | `AlertControllerTest.fix1_a11_seedStrictWindow_fromLatestUnlock_nextDetectionGoesStraightToSiren`, `…_expiredOrNone_normalWarning`, `…_neverShortensAndIsBoundedToOneWindowFromNow`, `…_isNotAnEvent` | done |
| A13 extract + test glue | `VisibilityTracker` (service bookkeeping) + `StatsMerge` (repository merge) | `VisibilityTrackerTest` (20 tests: throttle/dedup, GoneFilter L1/L2/GONE_NOW/IGNORE, checkpoint, reset, 6 scenarios with real `AlertController` + `StatsTracker` incl. checkpoint + ShortsGone / ScreenOff / teardown-order totals); `StatsMergeTest` (10 tests: load merge, add, disk merge min/max/clamp, resync after failed read, load→add→write invariant) | done |
| A15 E6 edge | accepted per L-A15; KDoc at `AlertController` StartSteps mapping | existing `AlertControllerTest.stepsUnavailable_isQueuedAndProcessedAfterCurrentEffects` documents the order; runtime row "FX1 L-A15" | documented |
| A16 emergency count on cold-start siren | `AlertController.refreshOverlay()` re-shows `Siren(steps, left)` (same tap wiring), no-op outside Siren, errors → onError; service calls it once the log is loaded | `AlertControllerTest.fix1_a16_refreshOverlay_duringSiren_showsRealEmergencyCount_andTapWorks`, `…_outsideSiren_isNoOp_andNeverObserved`, `…_throwingOverlay_goesToOnError` | done |

## Verify
- command: `bash tools/verify/local_verify.sh` (worktree root, JDK 21)
- `== unit tests: 336/336 passed, 0 failures, 0 errors, 0 skipped` (was 286; +50)
- `== lint: 0 errors, 11 warnings` — 7 as before (AGP/dependency versions) + 4 in `effects/AlarmVolumeGuard.kt`
  (Lead file, FX2-owned: ApplySharedPref ×2 for the intentional synchronous `commit()`, UseKtx ×2). None in FX1 files.
- `== kotlin warnings: 0` · `BUILD SUCCESSFUL`
- also `bash tools/verify/local_verify.sh assembleRelease lintRelease` → BUILD SUCCESSFUL, release lint 0 errors / 11 warnings
- `python tools/verify/l10n_check.py --strict-identical` → 153 keys, 0 errors, 0 warnings (no strings changed)

## Hard rules / guarantees check
- P1: no network code; no new permission (PowerManager.isInteractive needs none). P2: the tracker holds booleans and
  the enabled package set only; `lastWindowClass` unchanged (debug header, target packages only). P3: no
  performAction/dispatchGesture/performGlobalAction. P4/E1: screen off now also blocks new detections; E2 broadened.
- E3-E6, D1, D3 (step unlock re-detect), D8 order, free-time fail-closed, checkpoint, teardown flush order: unchanged and
  covered by the existing tests (all pass) plus the scenario tests. Contracts (`AlertContracts.kt`, `UiNode.kt`,
  `TargetApps.kt`) untouched.

## Design system / localization
- n/a (no UI, no user strings).

## Unverified / runtime-only (logged in CLAUDE_CODE_TODO.md)
- A3 with screen lock None; L-A1 on device; A6 restart with a toggled-off target in front; A11 reconnect within 30 min;
  A16 cold-start siren; A7 real/VoIP calls; A2 service restore after force-stop (with FX2's SirenPlayer); L-A4 at real
  midnight; L-A15 (not provokable).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1 — M18/FX5)
- Screen lock None: TikTok in front, press power during a warning → stops; screen off ≥ 1 min → no sound/vibration;
  power on → flow starts again.
- Emergency unlock on Shorts → power off/on → other app → Shorts within 30 min → siren at once; after 30 min → warning.
- Emergency unlock → re-enable the service (or force-stop + re-enable) within 30 min → Shorts → siren at once.
- Cold start straight into a siren → emergency button shows the real count within ~1 s, no step needed.
- Force stop during a siren → re-enable the service → alarm volume back to the original (with FX2).
- VoIP call during a siren → siren stops.
- Free time across midnight → free-time card again at 00:xx, no warning.

## Ownership exception (please confirm)
- `stats/StatsTrackerTest.kt` (M13-owned, not in the FX1 list): `ac1_allowed_elapsed_warning_thenLeave_resisted` and
  `ac1_allowed_elapsed_zeroWarningDelay_countsSiren` fed a constant `allowanceLeftMs = 60_000` into `AllowanceElapsed`,
  relying on the old "residual allowance forced to 0" rule that L-A4 replaces. I added one line to each
  (`r.allowanceLeftMs = 0L` before `AllowanceElapsed`, which is what the real env reports when the timer fires). Their
  intent (resisted / siren counted after free time) is unchanged. Without it the gate cannot be green.

## Open questions / assumptions
- L-A4 "re-enter Allowed" is implemented as "run detection with the new day's free time", so the D8 order still holds:
  inside the sleep window the result is SleepAlert, not Allowed (`lA4_newDayInsideSleepWindow_sleepStillBeatsFreeTime`).
  Rearm/strict cannot apply there (Allowed is only entered without them).
- A11: the seed is bounded to `min(lastEntry, now) + 30 min`, so a log entry dated in the future (clock moved back) never
  gives more than one strict window from now.
- Docs still describe the old behavior (Lead C-items): M03 line "ScreenOff … (rearm/strict unchanged)" and M14 §2 /
  AC5 ("AllowanceElapsed → detect with allowanceLeftMs forced to 0").
- No screen-on re-classification was added: after screen on the next accessibility event classifies (target apps emit
  content changes continuously); runtime row covers it.

## blocked_by
- none (lint warnings in `effects/AlarmVolumeGuard.kt` belong to Lead/FX2).

## contract_change_request
- none

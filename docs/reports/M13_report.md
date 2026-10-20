# M13 Agent Report — attempt 1

Branch: `wave5/M13` · Goals served: G1 (F5 stats, streaks), G5, G6 (D10: counts only)

## Files changed
Paths under `app/src/{main,test}/java/com/shortshunter/app/`.
- `stats/DailyStats.kt` (pure): `DailyStats` (+ `plus(StatsDelta)`), `StatsDelta`, exactly as in spec §API.
- `stats/StatsTracker.kt` (pure): recording rules; watch periods split at local midnight; `openSessionMs`, `flush`.
- `stats/StatsMath.kt` (pure): `apply` (merge/sort/prune), `lastNDays`, `isClean`, `currentStreak`, `bestStreak`,
  `totals`, `encode`/`decode` (tolerant).
- `stats/StatsRepository.kt` (androidx tier): DataStore file `stats`, keys `days` (string) + `first_day` (long);
  memory-first `add`, coalesced writes (≥ 2 s apart), `flush`, early-add merge, singleton `get(context)`.
- tests `stats/StatsTrackerTest.kt` (24 tests), `stats/StatsMathTest.kt` (20 tests).
- `CLAUDE_CODE_TODO.md` — appended one runtime item (Runtime checks section).

No file outside the M13 ownership row was touched. Contracts unchanged. §API signatures unchanged.

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | `StatsTrackerTest` drives each event through real `AlertStateMachine.reduce` (`Run.send`). warning→leave: `ac1_warningThenLeave_countsResisted`; warning→siren: `ac1_warningThenSiren_countsSiren`; 3 steps: `ac1_threeSteps_countStepsWalked` (+ `ac1_stepsOutsideSiren_notCounted`); emergency: `ac1_emergencyUnlock_countsOne` (+ `ac1_rejectedEmergency_notCounted`); strict re-detect: `ac1_strictRedetect_sirenWithoutWarning_andNewSirenAfterStepsCounted` (+ `ac1_redetectAfterSteps_withWarning_countsSirenOnNextEntryOnly`, `ac1_redetectAfterSteps_zeroWarningDelay_countsNewSiren`); ScreenOff closes watch: `ac1_screenOff_closesWatchPeriod` (+ `ac1_screenOffDuringWarning_isNotResisted`). Extra: call, sleep window, E6, no-op events. | PASS |
| AC2 | `ac2_visible10to1005_is300000ms`; `ac2_periodAcrossMidnight_splitPerDay` (60 000 + 60 000); `ac2_openSessionMs_onlyTodaysPart`; `ac2_flush_closesPeriodOnce` (second flush empty). Extra: multi-day split, flush across midnight, no open period, clock backwards, zone (`ac2_daysFollowTheZone`). | PASS |
| AC3 | `ac3_apply_mergesByDay`, `ac3_apply_keepsAscendingOrder`, `ac3_apply_prunesOlderThan90Days`, `ac3_apply_dropsRowsAfterToday`, `ac3_apply_sumsDuplicateRows`, `ac3_lastNDays_fillsGapsWithZeroRows`, `ac3_lastNDays_nonPositiveIsEmpty` | PASS |
| AC4 | `ac4_cleanTodayPlusTwoCleanDays_is3`, `ac4_todayNotClean_is0` (siren and emergency), `ac4_missingRowsAreClean`, `ac4_daysBeforeFirstDayDontCount`, `ac4_bestStreak_twoRuns_returnsLonger`, `ac4_bestStreak_allDirty_is0`, `ac4_streaksLimitedToKeptWindow`, `ac4_isClean` | PASS (see open question 2) |
| AC5 | `ac5_roundTrip`, `ac5_malformedTokensSkipped` (wrong field count, non-number, negative, blank row, whitespace), `ac5_nullOrBlankIsEmpty` | PASS |
| AC6 | Code review: `StatsRepository.scheduleWrite` (one delayed job on `Dispatchers.Main.immediate`; `writeJob` is cleared before the write, so the next write starts ≥ 2 s after the previous one); `flush` cancels the waiting job and writes now; `init` merges `pending` (deltas added before load) into the stored rows; writes wait for `loaded`, so nothing is persisted before the load and nothing is counted twice; `write` merges the batch into what DataStore holds (never a blind overwrite); a failed edit puts the batch back into `pending`. Persistence across process restart = runtime-only (row below + CLAUDE_CODE_TODO). | PASS (code) / runtime pending |
| AC7 | Only `stringPreferencesKey("days")` (7 numeric fields per row: epochDay, 6 counters) and `longPreferencesKey("first_day")` are written. No package names, no screen text, no timestamps of events. `grep -n "Key(" stats/` shows only these two keys. | PASS |
| AC8 | `local_verify.sh` green (below). | PASS |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  ```
  == unit tests: 144/144 passed, 0 failures, 0 errors, 0 skipped
  == lint: 0 errors, 6 warnings
  == kotlin warnings: 0
  BUILD SUCCESSFUL
  ```
  44 of the 144 tests are new (StatsMathTest 20, StatsTrackerTest 24). The 6 lint warnings are all dependency /
  AGP version notices in `gradle/`, none in M13 files.

## Design system checklist (04 §8, items that apply)
- N/A: no UI, no overlay, no strings.

## Localization checklist (05 §2-§3, if strings changed)
- No strings added.

## Hard rules
- P1: no network. P2: only counts and durations are recorded or stored; no package names, no screen content
  (D10). P3: no UI actions. P4: no effect on the alert flow (the tracker only observes transitions).

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- DataStore persistence across process restart, write frequency on device, teardown flush, day rollover. All need
  the M16 wiring and a device.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M13-1 Persistence: watch Shorts ~1 min, leave during a warning, wait > 2 s, force-stop, relaunch → today's
  watch time / sessions / resisted are unchanged; `firstEpochDay` unchanged.
- M13-2 Teardown flush: disable the accessibility service while on Shorts → watch time up to that moment is kept
  (M16 calls `tracker.flush(now)` → `repo.add(...)` → `repo.flush()`).
- M13-3 Write coalescing: during a 100-step siren, `files/datastore/stats.preferences_pb` is rewritten at most once
  per 2 s (`adb shell run-as com.shortshunter.app ls -l --time-style=full-iso files/datastore/`).
- M13-4 Day rollover: watch across local midnight → the time is split across the two day rows; the streak counts
  the new day.

## Open questions / assumptions
1. **Siren re-entry in one transition counts as a siren.** The literal rule (`prev.state !is Siren && next.state
   is Siren`) misses D3 re-detect when the warning is skipped (strict mode, or `warningDelayMs = 0`): the last Step
   goes Siren(1) → Siren(unlockSteps) in one reduce, with StopSiren + StartSiren effects. With a warning, the same
   user behavior goes Siren → Warning → Siren and is counted, so not counting it under strict mode would be
   inconsistent and would undercount the field's documented meaning ("entered AlertState.Siren"). The tracker also
   counts `prev is Siren && event == Step && next is Siren && next.stepsRemaining >= prev.stepsRemaining` (a Step
   can only lower the count). Tested by `ac1_strictRedetect_…` and `ac1_redetectAfterSteps_zeroWarningDelay_…`.
   Lead: confirm, or I revert to the literal rule.
2. **Streaks stop at the 90-day window.** `apply` prunes rows older than 90 days, so a siren day older than that
   becomes a missing row. Read literally, "missing rows between firstEpochDay and today are clean" would then credit
   the whole install period (for example a siren 95 days ago and firstEpochDay 300 days ago gives 301), which breaks
   D10 ("consecutive days with 0 sirens"). `currentStreak`/`bestStreak` start at
   `max(firstEpochDay, today - KEEP_DAYS + 1)`, so a streak is never wrong, but it stops at 90. The UI could show
   "90+". A longer streak would need one more persisted value (for example the last dirty day), which AC7 forbids
   today. Lead: confirm the cap or extend the stored fields.
3. `apply` also drops rows dated after today. They can only come from a wrong clock, and dropping them keeps the
   "≤ KEEP_DAYS rows" bound and the streak math sane.
4. A watch period opens on the first transition with `next.shortsVisible` while none is open. This is the same as
   "visible becomes true" in every reducer flow (snapshots start not visible); it only matters after `flush()`,
   where a still-visible screen reopens at the next event instead of being lost. Sessions use the literal edge rule.
5. `firstEpochDay` is set on the first load that finds no stored value (the first run; the repository loads on
   construction, so this comes before or with the first `add`). Per the API it stays null until loaded. Disk keeps
   the earliest value (written only when absent); after a failed initial read, memory takes the stored value once a
   write succeeds.
6. Notes for M16 (no action for M13): before `loaded` is true, `today()` holds only this process's deltas, so a
   free-time check could briefly overestimate the time left; M16 may want to gate on `loaded`. Feed every
   `onTransition` result to `repo.add`. On teardown: `repo.add(tracker.flush(now)); repo.flush()`.
7. `StatsTrackerTest` depends on the current `AlertStateMachine` (M14 edits it in parallel; the D8 `Allowed` row is
   not used, allowance stays 0). Re-run it after the wave-5 merge.
8. A failed DataStore edit puts its batch back into `pending`. It is retried on the next `add`/`flush`; there is no
   retry timer.

## blocked_by
- none

## contract_change_request
- none (§API implemented exactly; see open questions 1-2 for two recording/streak rules interpreted beyond the
  literal text)

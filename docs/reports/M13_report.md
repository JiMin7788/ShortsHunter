# M13 Agent Report — attempt 1 (+ 1b Lead amendment)

Branch: `wave5/M13` · Goals served: G1 (F5 stats, streaks), G5, G6 (D10: counts only)

## Files changed
Paths under `app/src/{main,test}/java/com/shortshunter/app/`.
- `stats/DailyStats.kt` (pure): `DailyStats` (+ `plus(StatsDelta)`), `StatsDelta`, exactly as in spec §API.
- `stats/StatsTracker.kt` (pure): recording rules; watch periods split at local midnight; `openSessionMs`, `flush`.
- `stats/StatsMath.kt` (pure): `apply` (merge/sort/prune), `lastNDays`, `isClean`, `currentStreak`, `bestStreak`
  (3-arg + amendment overloads), `latestUnclean`, `bestStreakAfter`, `totals`, `encode`/`decode` (tolerant).
- `stats/StatsRepository.kt` (androidx tier): DataStore file `stats`, keys `days` (string), `first_day` (long),
  `last_unclean_day` (long), `best_streak` (int); memory-first `add`, coalesced writes (≥ 2 s apart), `flush`,
  early-add merge, `lastUncleanEpochDay` / `bestStreakEver` StateFlows, singleton `get(context)`.
- tests `stats/StatsTrackerTest.kt` (24 tests), `stats/StatsMathTest.kt` (31 tests).
- `CLAUDE_CODE_TODO.md` — appended one runtime item (Runtime checks section).

No file outside the M13 ownership row was touched. Contracts unchanged. §API signatures unchanged.

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | `StatsTrackerTest` drives each event through real `AlertStateMachine.reduce` (`Run.send`). warning→leave: `ac1_warningThenLeave_countsResisted`; warning→siren: `ac1_warningThenSiren_countsSiren`; 3 steps: `ac1_threeSteps_countStepsWalked` (+ `ac1_stepsOutsideSiren_notCounted`); emergency: `ac1_emergencyUnlock_countsOne` (+ `ac1_rejectedEmergency_notCounted`); strict re-detect: `ac1_strictRedetect_sirenWithoutWarning_andNewSirenAfterStepsCounted` (+ `ac1_redetectAfterSteps_withWarning_countsSirenOnNextEntryOnly`, `ac1_redetectAfterSteps_zeroWarningDelay_countsNewSiren`); ScreenOff closes watch: `ac1_screenOff_closesWatchPeriod` (+ `ac1_screenOffDuringWarning_isNotResisted`). Extra: call, sleep window, E6, no-op events. | PASS |
| AC2 | `ac2_visible10to1005_is300000ms`; `ac2_periodAcrossMidnight_splitPerDay` (60 000 + 60 000); `ac2_openSessionMs_onlyTodaysPart`; `ac2_flush_closesPeriodOnce` (second flush empty). Extra: multi-day split, flush across midnight, no open period, clock backwards, zone (`ac2_daysFollowTheZone`). | PASS |
| AC3 | `ac3_apply_mergesByDay`, `ac3_apply_keepsAscendingOrder`, `ac3_apply_prunesOlderThan90Days`, `ac3_apply_dropsRowsAfterToday`, `ac3_apply_sumsDuplicateRows`, `ac3_lastNDays_fillsGapsWithZeroRows`, `ac3_lastNDays_nonPositiveIsEmpty` | PASS |
| AC4 | `ac4_cleanTodayPlusTwoCleanDays_is3`, `ac4_todayNotClean_is0` (siren and emergency), `ac4_missingRowsAreClean`, `ac4_daysBeforeFirstDayDontCount`, `ac4_bestStreak_twoRuns_returnsLonger`, `ac4_bestStreak_allDirty_is0`, `ac4_threeArgOverloads_missingRowsCleanBackToFirstDay`, `ac4_isClean`. 120-day streak: `ac4_streak120Days_lastUncleanNull`, `ac4_streak120Days_lastUncleanOlderThanWindow` (= 120, best ≥ 120). Persisted-value paths: `ac4_lastUncleanInsideWindow`, `ac4_lastUncleanNull_rowsDecide`, `ac4_lastUncleanToday_is0`, `ac4_lastUncleanAfterToday_onlyKeptWindowCounts`, `ac4_bestStreakOverload_neverBelowCurrent_respectsFirstDay`, `latestUnclean_latestDayUpToToday`, `bestStreakAfter_*` (3 tests) | PASS |
| AC5 | `ac5_roundTrip`, `ac5_malformedTokensSkipped` (wrong field count, non-number, negative, blank row, whitespace), `ac5_nullOrBlankIsEmpty` | PASS |
| AC6 | Code review: `StatsRepository.scheduleWrite` (one delayed job on `Dispatchers.Main.immediate`; `writeJob` is cleared before the write, so the next write starts ≥ 2 s after the previous one); `flush` cancels the waiting job and writes now; `init` merges `pending` (deltas added before load) into the stored rows; writes wait for `loaded`, so nothing is persisted before the load and nothing is counted twice; `write` merges the batch into what DataStore holds (never a blind overwrite); a failed edit puts the batch back into `pending`. Persistence across process restart = runtime-only (row below + CLAUDE_CODE_TODO). | PASS (code) / runtime pending |
| AC7 | Only four keys are written: `stringPreferencesKey("days")` (7 numeric fields per row: epochDay, 6 counters), `longPreferencesKey("first_day")`, `longPreferencesKey("last_unclean_day")`, `intPreferencesKey("best_streak")` (the last two per the Lead amendment). No package names, no screen text, no event timestamps. `grep -n "Key(" stats/` shows only these four. | PASS |
| AC8 | `local_verify.sh` green (below). | PASS |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  ```
  == unit tests: 155/155 passed, 0 failures, 0 errors, 0 skipped
  == lint: 0 errors, 6 warnings
  == kotlin warnings: 0
  BUILD SUCCESSFUL
  ```
  55 of the 155 tests are M13 tests (StatsMathTest 31, StatsTrackerTest 24). The 6 lint warnings are all
  dependency / AGP version notices in `gradle/`, none in M13 files.
- `python tools/verify/l10n_check.py --locales ko` → `0 errors, 0 warnings` (M13 adds no strings).
  `design_audit.sh` does not apply (no UI).

## Design system checklist (04 §8, items that apply)
- N/A: no UI, no overlay, no strings.

## Localization checklist (05 §2-§3, if strings changed)
- No strings added.

## Hard rules
- P1: no network. P2: only counts and durations are recorded or stored; no package names, no screen content
  (D10). P3: no UI actions. P4: no effect on the alert flow (the tracker only observes transitions).

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- DataStore persistence across process restart (incl. `last_unclean_day` / `best_streak`), write frequency on
  device, teardown flush, day rollover. All need the M16 wiring and a device.

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M13-1 Persistence: watch Shorts ~1 min, leave during a warning, wait > 2 s, force-stop, relaunch → today's
  watch time / sessions / resisted are unchanged; `firstEpochDay` unchanged. Trigger a siren, wait > 2 s,
  force-stop, relaunch → current streak 0, `lastUncleanEpochDay` = today, best streak unchanged.
- M13-2 Teardown flush: disable the accessibility service while on Shorts → watch time up to that moment is kept
  (M16 calls `tracker.flush(now)` → `repo.add(...)` → `repo.flush()`).
- M13-3 Write coalescing: during a 100-step siren, `files/datastore/stats.preferences_pb` is rewritten at most once
  per 2 s (`adb shell run-as com.shortshunter.app ls -l --time-style=full-iso files/datastore/`).
- M13-4 Day rollover: watch across local midnight → the time is split across the two day rows; the streak counts
  the new day.

## Lead amendment (attempt 1b, after the Lead decisions in the spec)
- **Q1 accepted.** A siren that starts again in the same step (Siren → Siren, D3 re-detect in strict mode or with
  `warningDelayMs = 0`) counts as a new siren. Code unchanged (`StatsTracker.enteredSiren`). Covered by
  `ac1_strictRedetect_sirenWithoutWarning_andNewSirenAfterStepsCounted` and
  `ac1_redetectAfterSteps_zeroWarningDelay_countsNewSiren`.
- **Q2: exact streaks beyond 90 days (the 90-day cap is removed).**
  - `StatsMath.currentStreak(days, today, firstEpochDay, lastUncleanEpochDay: Long?)`: the streak runs back to
    the later of the latest unclean row and the persisted `lastUncleanEpochDay`, never before `firstEpochDay`. A
    persisted value after today (the clock moved back) hides older unclean days, so then only the kept window
    counts (conservative).
  - `StatsMath.bestStreak(days, today, firstEpochDay, lastUncleanEpochDay: Long?, bestStreakEver: Int)`: the max of
    `bestStreakEver`, the exact current streak and the longest run inside the kept window. I read the spec's
    `bestStreak(..., bestStreakEver)` as "the arguments of the new `currentStreak` overload plus
    `bestStreakEver`". `lastUncleanEpochDay` is needed so the result is never below the current streak: the
    current streak keeps growing on days without any `add`, so `bestStreakEver` alone can lag behind it.
  - The 3-arg `currentStreak` / `bestStreak` still work and now follow the original spec text literally (missing
    rows are clean back to `firstEpochDay`, no cap). They are exact only while `days` is not pruned; the KDoc points
    to the overloads. The 3-arg `currentStreak` is the 4-arg one with `null`.
  - Two extra pure helpers, so the repository logic is unit-tested (architecture §5): `StatsMath.latestUnclean(current,
    days, today)` and `StatsMath.bestStreakAfter(best, beforeDays, beforeUnclean, afterDays, afterUnclean, today,
    firstEpochDay)`. Both are additive public API; M16/M17 do not need them.
  - `StatsRepository` exposes `lastUncleanEpochDay: StateFlow<Long?>` and `bestStreakEver: StateFlow<Int>` and
    persists them (`last_unclean_day`, `best_streak`) in the same coalesced write.
    - Both are updated on every `add` and on load. On load, `lastUncleanEpochDay` is also derived from the stored
      rows.
    - Both are max-merged inside `edit`, so overlapping writes never lose an update and the values only move
      forward.
    - When the first siren of a day arrives, `bestStreakAfter` also takes the streak that ran until yesterday, so
      a long streak is kept even if no `add` happened on its last days.
    - It does this only while today was still clean (a self-found bug, fixed before commit and regression-tested
      by `bestStreakAfter_secondSirenToday_doesNotRecountOlderHistory`). Otherwise a second siren the same day
      would recompute "until yesterday" without the older unclean day and over-credit.
  - M17 should show `StatsMath.currentStreak(days, today, first, repo.lastUncleanEpochDay.value)` and
    `StatsMath.bestStreak(days, today, first, repo.lastUncleanEpochDay.value, repo.bestStreakEver.value)`.
- **Q3** goes to M16 (free time fail-closed until `loaded`). **Q4** noted: the Lead re-runs everything after the
  wave-5 merge.

## Open questions / assumptions
1. `apply` also drops rows dated after today. They can only come from a wrong clock, and dropping them keeps the
   "≤ KEEP_DAYS rows" bound and the streak math sane.
2. A watch period opens on the first transition with `next.shortsVisible` while none is open. This is the same as
   "visible becomes true" in every reducer flow (snapshots start not visible); it only matters after `flush()`,
   where a still-visible screen reopens at the next event instead of being lost. Sessions use the literal edge rule.
3. `firstEpochDay` is set on the first load that finds no stored value (the first run; the repository loads on
   construction, so this comes before or with the first `add`). Per the API it stays null until loaded. Disk keeps
   the earliest value (written only when absent); after a failed initial read, memory takes the stored value
   (and the stored `last_unclean_day` / `best_streak`, if further along) once a write succeeds.
4. Notes for M16: feed every `onTransition` result to `repo.add`. On teardown: `repo.add(tracker.flush(now));
   repo.flush()`.
5. A failed DataStore edit puts its batch back into `pending`. It is retried on the next `add`/`flush`; there is no
   retry timer.
6. Known edge, not handled: an unclean delta dated yesterday that arrives after midnight (an event just before
   midnight, added just after) can over-credit `bestStreakEver` by one day.

## blocked_by
- none

## contract_change_request
- none. §API implemented exactly, plus the Lead-amendment overloads and StateFlows. Additive helpers:
  `StatsMath.latestUnclean` and `StatsMath.bestStreakAfter`. The 5-arg `bestStreak` signature is my reading of the
  spec's `bestStreak(..., bestStreakEver)`; see "Lead amendment".

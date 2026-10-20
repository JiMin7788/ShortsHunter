# M13 Agent Report — attempt 1 (+ 1b Lead amendment, + review minors)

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
- tests `stats/StatsTrackerTest.kt` (27 tests), `stats/StatsMathTest.kt` (32 tests).
- `CLAUDE_CODE_TODO.md` — appended one runtime item (Runtime checks section).

No file outside the M13 ownership row was touched. Contracts unchanged. §API signatures unchanged.

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 | `StatsTrackerTest` drives each event through real `AlertStateMachine.reduce` (`Run.send`). warning→leave: `ac1_warningThenLeave_countsResisted`; warning→siren: `ac1_warningThenSiren_countsSiren`; 3 steps: `ac1_threeSteps_countStepsWalked` (+ `ac1_stepsOutsideSiren_notCounted`); emergency: `ac1_emergencyUnlock_countsOne` (+ `ac1_rejectedEmergency_notCounted`); strict re-detect: `ac1_strictRedetect_sirenWithoutWarning_andNewSirenAfterStepsCounted` (+ `ac1_redetectAfterSteps_withWarning_countsSirenOnNextEntryOnly`, `ac1_redetectAfterSteps_zeroWarningDelay_countsNewSiren`); ScreenOff closes watch: `ac1_screenOff_closesWatchPeriod` (+ `ac1_screenOffDuringWarning_isNotResisted`). Extra: call, sleep window, E6, no-op events. D8 free time on the merged M14 reducer: `ac1_allowed_thenLeave_sessionAndWatch_notResisted`, `ac1_allowed_elapsed_warning_thenLeave_resisted`, `ac1_allowed_elapsed_zeroWarningDelay_countsSiren`. | PASS |
| AC2 | `ac2_visible10to1005_is300000ms`; `ac2_periodAcrossMidnight_splitPerDay` (60 000 + 60 000); `ac2_openSessionMs_onlyTodaysPart`; `ac2_flush_closesPeriodOnce` (second flush empty). Extra: multi-day split, flush across midnight, no open period, clock backwards, zone (`ac2_daysFollowTheZone`). | PASS |
| AC3 | `ac3_apply_mergesByDay`, `ac3_apply_keepsAscendingOrder`, `ac3_apply_prunesOlderThan90Days`, `ac3_apply_keepsRowsUpToTwoDaysAhead`, `ac3_apply_sumsDuplicateRows`, `ac3_lastNDays_fillsGapsWithZeroRows`, `ac3_lastNDays_nonPositiveIsEmpty` | PASS |
| AC4 | `ac4_cleanTodayPlusTwoCleanDays_is3`, `ac4_todayNotClean_is0` (siren and emergency), `ac4_missingRowsAreClean`, `ac4_daysBeforeFirstDayDontCount`, `ac4_bestStreak_twoRuns_returnsLonger`, `ac4_bestStreak_allDirty_is0`, `ac4_threeArgOverloads_missingRowsCleanBackToFirstDay`, `ac4_isClean`. 120-day streak: `ac4_streak120Days_lastUncleanNull`, `ac4_streak120Days_lastUncleanOlderThanWindow` (= 120, best ≥ 120). Persisted-value paths: `ac4_lastUncleanInsideWindow`, `ac4_lastUncleanNull_rowsDecide`, `ac4_lastUncleanToday_is0`, `ac4_uncleanAfterToday_is0`, `ac4_bestStreakOverload_neverBelowCurrent_respectsFirstDay`, `latestUnclean_latestDayUpToToday`, `bestStreakAfter_*` (4 tests) | PASS |
| AC5 | `ac5_roundTrip`, `ac5_malformedTokensSkipped` (wrong field count, non-number, negative, blank row, whitespace), `ac5_nullOrBlankIsEmpty` | PASS |
| AC6 | Code review: `StatsRepository.scheduleWrite` (one delayed job on `Dispatchers.Main.immediate`; `writeJob` is cleared before the write, so the next write starts ≥ 2 s after the previous one); `flush` cancels the waiting job and writes now; `init` merges `pending` (deltas added before load) into the stored rows; writes wait for `loaded`, so nothing is persisted before the load and nothing is counted twice; `write` merges the batch into what DataStore holds (never a blind overwrite); a failed edit puts the batch back into `pending`. Persistence across process restart = runtime-only (row below + CLAUDE_CODE_TODO). | PASS (code) / runtime pending |
| AC7 | Only four keys are written: `stringPreferencesKey("days")` (7 numeric fields per row: epochDay, 6 counters), `longPreferencesKey("first_day")`, `longPreferencesKey("last_unclean_day")`, `intPreferencesKey("best_streak")` (the last two per the Lead amendment). No package names, no screen text, no event timestamps. `grep -n "Key(" stats/` shows only these four. | PASS |
| AC8 | `local_verify.sh` green (below). | PASS |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  ```
  == unit tests: 192/192 passed, 0 failures, 0 errors, 0 skipped
  == lint: 0 errors, 6 warnings
  == kotlin warnings: 0
  BUILD SUCCESSFUL
  ```
  59 of the 192 tests are M13 tests (StatsMathTest 32, StatsTrackerTest 27). The 6 lint warnings are all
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
    the later of the latest unclean row and the persisted `lastUncleanEpochDay`, never before `firstEpochDay`. An
    unclean day after today returns 0 (changed by review minor 1).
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

## Review minors (M13_verdict.json attempt 1: PASS, 4 minors, all fixed)
1. **Unclean day after today (local date moved back).**
   - `StatsMath.currentStreak` (4-arg, which the 3-arg form also uses) returns 0 when `lastUncleanEpochDay` or
     any unclean row is dated after today ("unclean on or after today"). This replaces the old "only the kept
     window counts" branch, which could report up to 90.
   - `StatsMath.bestStreakAfter` returns `best` unchanged while `afterUnclean > today`, so no false streak reaches
     the persisted, max-merged `best_streak`.
   - Tests: `ac4_uncleanAfterToday_is0` (incl. the reviewer probe: siren on today+1, older unclean pruned, first
     day 300 days ago → 0) and `bestStreakAfter_uncleanAfterToday_doesNotRaiseBest`.
2. **`apply` keeps rows dated after today.** Only rows older than `today - KEEP_DAYS + 1` are pruned. Rows up to
   `today + StatsMath.MAX_FUTURE_DAYS` (= 2, the largest date jump from a zone change) are kept; rows further ahead
   are dropped. Test: `ac3_apply_keepsRowsUpToTwoDaysAhead` (a today+1 row with sessions 5 / sirens 1 and a
   today+2 delta survive; today+3 is dropped).
3. **D8 free time tests.** `Run` now has `allowanceLeftMs`, and three tests drive the merged M14 reducer:
   - Allowed → ShortsGone (sessions 1, resisted 0, watch counted; Step / EmergencyUnlock during Allowed change
     nothing).
   - Allowed → AllowanceElapsed → Warning → ShortsGone (resisted 1, sessions 1).
   - Allowed → AllowanceElapsed with `warningDelayMs = 0` (sirens 1).
   No tracker code change was needed.
4. **Read-failure paths in `StatsRepository`.**
   - The DataStore delegate now uses `corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }`.
   - After each successful edit, memory is re-synced from the result:
     - `days = StatsMath.apply(decode(saved days), pending, today)`;
     - `lastUncleanEpochDay = latestUnclean(max(memory, saved), days, today)`;
     - `firstEpochDay` takes the min of memory and saved; `bestStreakEver` takes the max.
     So memory always equals disk + pending, and a failed initial read heals on the first successful write. In
     the normal case this is a no-op.
   - To keep that exact, writes are now serialized with a `Mutex`: one edit in flight at a time, so no other
     batch is on its way to disk while memory is rebuilt. `flush()` still writes right away, after any edit
     already in progress. The 2 s coalescing is unchanged.
5. **Delta review (2 minors, fixed).** A `lastUncleanEpochDay` more than `MAX_FUTURE_DAYS` ahead (broken clock) is clamped to today in every StatsMath streak function and in `latestUnclean`, so memory, load and edit all clamp it; the edit lowers such a stored value instead of max-merging it. The same applies to the first day: a stored first day after today is min-merged to today. Test: `brokenClockUnclean_clampedToToday_doesNotFreezeStreak` (the streak resumes the next day instead of in a year). `ac1_allowed_elapsed_warning_thenLeave_resisted` now asserts that Allowed is entered (redundant line dropped). local_verify: 193/193 (M13 60), lint 0 errors, 0 Kotlin warnings.

## Open questions / assumptions
1. `apply` keeps rows up to `today + MAX_FUTURE_DAYS` (2) and drops rows further ahead, which only a broken
   clock can produce (review minor 2). `days` can therefore hold up to KEEP_DAYS + 2 = 92 rows; the spec's
   "≤ KEEP_DAYS rows" comment on `StatsRepository.days` is updated in the KDoc.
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
  `StatsMath.latestUnclean`, `StatsMath.bestStreakAfter` and `StatsMath.MAX_FUTURE_DAYS`. The 5-arg `bestStreak` signature is my reading of the
  spec's `bestStreak(..., bestStreakEver)`; see "Lead amendment".

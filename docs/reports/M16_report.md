# M16 Agent Report — attempt 1 (+ 1b: Lead decision Q1, immediate re-check; 1c: Lead decisions L1-L3)

Branch: `wave6/M16` · Goals served: G1 (F1 floating-window fix, F4 free time runtime, F5 stats recording), G5, G6

## Files changed
- `app/src/main/java/com/shortshunter/app/alert/AlertController.kt` — new last constructor parameter
  `onTransition: (prev, event, next, nowMs) -> Unit = { _, _, _, _ -> }`. `process()` keeps `prev`, reduces, updates
  `snapshot`, then calls the observer once with the same `now` used for `AlertEnv`, inside its own try/catch (exception →
  `onError`), and only then runs the effects (each still in its own try/catch). The v2 effect mapping
  (ScheduleAllowanceEnd → `timer.schedule { dispatch(AllowanceElapsed) }`, CancelAllowanceEnd → `timer.cancel()`,
  `allowanceLeftMs = env.allowanceLeftMs(now)`) is unchanged from the Lead seam. KDoc updated.
- `app/src/main/java/com/shortshunter/app/detect/GoneFilter.kt` (new, pure) — `ForeignWindowDecision`, `RootDecision`,
  `GoneFilter.onForeignWindowChange` / `onActiveRoot` exactly as spec §3. 1b adds the pure flag rules
  `pendingAfter(ForeignWindowDecision, pending)` (RECHECK sets, GONE_NOW clears, IGNORE keeps) and
  `pendingAfter(RootDecision, pending)`. 1c (L1, L2) replaces the latter with
  `pendingAfter(RootDecision, pending, immediate)` (the immediate check clears it only on Gone; the follow-up always
  clears it) and adds `forVisibility(decision, shortsVisible)` (RECHECK → IGNORE while Shorts is not visible).
- `app/src/main/java/com/shortshunter/app/detect/ShortsHunterService.kt`:
  - Non-target `TYPE_WINDOW_STATE_CHANGED` goes through `GoneFilter.onForeignWindowChange`. IGNORE → nothing. GONE_NOW →
    cancel the pending classification, clear `goneCheckPending`, `emit(false)`. RECHECK (1b, Lead decision Q1) →
    `goneCheckPending = true`, one `classifyActiveWindow()` right away, then `scheduleClassify()` for the follow-up
    (the same 300 ms trailing runnable and guard as target events, which stay throttled). The flag is updated through
    `GoneFilter.pendingAfter`. 1c: the foreign decision first goes through `GoneFilter.forVisibility(..., lastVisible)`
    (L2). Non-window events from non-targets still return on line 1.
  - `classifyActiveWindow()` asks `GoneFilter.onActiveRoot(rootPkg, enabledPackages, packageName, ime, goneCheckPending)`,
    then sets `goneCheckPending = GoneFilter.pendingAfter(decision, goneCheckPending, immediate)` (1c, L1). Keep →
    nothing, Gone → `emit(false)`, Classify → classifier.
    Debug dump is skipped when `ShortFormRules.DEFAULT[pkg]?.wholeApp == true` (TikTok).
  - ScreenOff and tearDown reset `goneCheckPending`. The old private `isExemptFromGone` and `SYSTEM_UI` constant were
    removed (now in `GoneFilter`).
  - Stats + free time: `StatsRepository.get(this)` and one `StatsTracker()` per connection. The observer is
    `ServiceStatus.publish(next.state); stats.add(tracker.onTransition(...))`. `EnvPort.allowanceLeftMs(now)` returns
    `0` while `!stats.loaded.value` (fail-closed), else
    `max(0, settings.dailyAllowanceMin * 60_000 - (stats.today(now).watchMs + tracker.openSessionMs(now)))`. Both are
    memory reads only.
  - tearDown: `controller.shutdown()` (its ScreenOff closes the visible period through the observer). The `finally` block
    keeps every MVP stop (siren, overlay, vibration, steps, timer, monitors, dumper, scope), then
    `ServiceStatus.publish(Idle)`, releases references (incl. `stats`, `tracker`), and last does
    `stats.add(tracker.flush(now))` + `stats.flush()` from local vals. tearDown is still idempotent (`tornDown`), so
    stats are flushed once per teardown.
  - 1c (L3): `checkpointRunnable` on the main Handler. It is posted every 60 s (`CHECKPOINT_MS`) while `lastVisible`:
    started/stopped in `emit()`, removed on screen off and at the start of `tearDown`. Each run does
    `stats.add(tracker.checkpoint(now))` and re-posts itself. It returns without re-posting once `tracker` is released.
- `app/src/main/java/com/shortshunter/app/stats/StatsTracker.kt` (1c, Lead re-assignment for L3 only) — added
  `fun checkpoint(nowMs: Long): List<StatsDelta>`. It closes the open period at `nowMs` (midnight split via the existing
  `split`) and reopens it at `nowMs`; with no open period it is a no-op. Nothing else in the M13 file changed.
- `app/src/test/java/com/shortshunter/app/stats/StatsTrackerTest.kt` (1c, same re-assignment) — 4 tests `m16l3_*`.
- `app/src/main/java/com/shortshunter/app/detect/ServiceStatus.kt` — unchanged. The Lead's version already matches §4;
  `publish()` is now called by the service.
- `app/src/test/java/com/shortshunter/app/alert/AlertControllerTest.kt` — 10 new tests (`m16*`). `FakeEnv` gained
  `tick`, `allowance`/`allowanceFn` and records of the `nowMs` args. Two existing tests now pass `onError =` by name, because a
  trailing lambda would now bind to the new last parameter. Their assertions are unchanged.
- `app/src/test/java/com/shortshunter/app/detect/GoneFilterTest.kt` (new) — 23 tests: 15 branch tests plus, after 1c,
  `forVisibility`, both `pendingAfter` overloads, and the immediate + follow-up sequences.
- `CLAUDE_CODE_TODO.md` — 5 device-only rows appended (Runtime checks).
- Not changed: `HandlerTimer.kt`, `AccessibilityUiNode.kt`, `ScreenDumper.kt`, manifest `<service>`.

## Acceptance criteria → evidence
| AC | Evidence (test name / code ref / runtime-only reason) | Status |
|---|---|---|
| AC1 observer once per event, (prev, event, next, now), in order, re-entrancy, throwing observer | `AlertControllerTest.m16ac1_onTransitionCalledOncePerEvent_withPrevEventNextNow_inOrder` (exact `Rec` list incl. a no-op Step in Idle), `m16ac1_onTransitionRunsAfterSnapshotUpdate_beforeEffects` (`snapshot == next` inside the observer; "transition" logged before the first effect), `m16ac1_onTransitionGetsTheSameNowAsAlertEnv_clockSampledOncePerEvent` (clock advances on each `nowMs()` call; observer `now` = reducer's `AlertEnv.nowMs` = arg of `inSleepWindow`/`allowanceLeftMs`), `m16ac1_reentrantEventsObservedInOrder_afterTheCurrentEffects` (WarningElapsed then queued StepsUnavailable; second `prev` = first `next`; observed after `steps.start`), `m16ac1_throwingObserver_goesToOnError_effectsStillApplied` (3 events → 3 errors, all effects applied, shutdown still stops everything) | PASS |
| AC2 allowance effects ↔ timer, AllowanceElapsed dispatched, `allowanceLeftMs` reaches AlertEnv, Idle → Allowed → Warning | `m16ac2_freeTimeFlow_idleAllowedWarningSiren_viaAllowanceTimer` (AllowanceInfo(2) + `timer.schedule(90000)`, no vibration; firing the timer dispatches AllowanceElapsed → warning → siren), `m16ac2_cancelAllowanceEnd_onShortsGoneAndShutdown_cancelsTimer`, `m16ac2_allowanceLeftMs_sampledPerEvent_reachesAlertEnv`, plus `m16_statsTrackerAsObserver_freeTimeSpentAcrossSessions_thenWarning` (real `StatsTracker` as observer, env built with the service's formula: 1 min free time used as 20 s + 40 s across two sessions, then warning, siren, D3 → warning; totals sessions 2 / sirens 1 / steps 3 / watch 80 s; nothing left for `flush`) | PASS |
| AC3 GoneFilter every branch | `GoneFilterTest`: foreign — system UI (any class, null IME), current keyboard, keyboard with null IME → RECHECK, own MainActivity → GONE_NOW (with and without IME), own overlay/other class/null/simple name → IGNORE, MainActivity class from another package → RECHECK, other apps and a toggled-off target → RECHECK. Root — null pending → Gone, null not pending → Keep, system UI / own / IME → Keep (pending and not), keyboard with null IME → Gone, enabled targets incl. all TikTok → Classify, disabled target → Gone, other apps → Gone (pending and not), chat-head and go-home scenarios. 1b/1c: `forVisibility_recheckOnlyWhileShortsVisible_otherDecisionsUnchanged` (L2), `pendingAfterForeign_recheckSets_goneNowClears_ignoreKeeps`, `pendingAfterRoot_immediate_clearsOnlyOnGone`, `pendingAfterRoot_followUp_alwaysClears`, `recheck_leavingToAnotherApp_isGoneAtTheImmediateCheck`, `recheck_immediateSeesOldTargetRoot_flagKept_followUpNullRoot_isGone` (L1), `recheck_immediateKeep_followUpNullRoot_isGone`, `recheck_chatHeadOverShorts_targetStillInFront_isNotGone_followUpClearsTheFlag` | PASS |
| AC4 service uses GoneFilter as §3; MVP §6 rules | Code review: `ShortsHunterService.onAccessibilityEvent` (IGNORE / GONE_NOW / RECHECK as updated §3: RECHECK classifies at once + schedules the follow-up), `scheduleClassify()` (one guard for target events and the RECHECK follow-up, ≤ 1 per 300 ms), `classifyActiveWindow(immediate)` (`onActiveRoot` then `pendingAfter(..., immediate)`), RECHECK gated by `forVisibility(..., lastVisible)` (L2), `onScreenOff` + `tearDown` reset it. System UI / IME / own overlay never emit Gone (IGNORE / Keep). MainActivity → GONE_NOW. Per-app toggles via `settings.enabledPackages()` on both paths. Device behavior: runtime rows M16-1..3 | PASS (+ runtime) |
| AC5 stats + free-time wiring, one flush on teardown, no DataStore per Step beyond `add` | Code review: `onServiceConnected` (repo, tracker, observer, `allowanceLeftMs` fail-closed formula), `tearDown` (after `shutdown()`: `add(tracker.flush(now))`, `flush()` once, guarded by `tornDown`). Per event only `loaded.value`, `today(now)` (memory) and `add` (memory + coalesced write). Formula behavior: `m16_statsTrackerAsObserver_...`. 1c L3: `StatsTrackerTest.m16l3_checkpoint_recordsSoFarAndReopens_totalUnchanged`, `m16l3_checkpoint_acrossMidnight_splitsAndReopensAtNow`, `m16l3_checkpoint_withoutOpenPeriod_isNoOp`, `m16l3_checkpoint_clockWentBackwards_noWatchTime_reopensAtNow`. 60 s scheduling is in the service (review). Persistence: runtime rows M16-4/5/8 | PASS (+ runtime) |
| AC7 ServiceStatus mirrors `snapshot.state` after every event; Idle after teardown | `m16ac7_serviceStatusMirrorsSnapshotAfterEveryEvent_andIsIdleAfterShutdown` (Idle before connect; Warning → Siren(3) → Siren(2) → Idle on shutdown; re-entrant sequence published as [Warning, Siren(3), Idle]). Service: observer publishes `next.state` first; `tearDown` publishes Idle in `finally` (review) | PASS |
| AC6 verify green + runtime rows | See Verify; rows below and in `CLAUDE_CODE_TODO.md` | PASS |

## Verify
- command: `bash tools/verify/local_verify.sh`
- summary lines:
  - `== unit tests: 261/261 passed, 0 failures, 0 errors, 0 skipped` (AlertControllerTest 34 (24 → 34), GoneFilterTest 23 (new), StatsTrackerTest 31 (27 → 31, L3), others unchanged)
  - `== lint: 0 errors, 6 warnings` (all dependency/AGP version notices in Lead-owned `gradle/**`)
  - `== kotlin warnings: 0`
  - `BUILD SUCCESSFUL` (1c re-run after merging main with the L1-L3 spec)
- `python tools/verify/l10n_check.py --locales ko` → `== l10n: 109 translatable keys, locales ko: 0 errors, 0 warnings`
- Contract hashes (`AlertContracts.kt`, `UiNode.kt`, `TargetApps.kt`) match `docs/reports/contract_hashes.txt`.

## Design system checklist (04 §8, items that apply)
- N/A — no UI, overlay or resource changes.

## Localization checklist (05 §2-§3, if strings changed)
- N/A — no strings added or changed.

## Hard rules
- P1: no network code or permission. P2: stats record counts/durations only (M13). Screen text is never stored, and debug dump
  stays debug-build + opt-in, now also skipped for whole-app packages. P3: no `performAction` / `dispatchGesture` /
  `performGlobalAction` (grep). P4: ScreenOff / CallStarted paths unchanged. The observer runs before effects but cannot
  block them (try/catch). Teardown keeps every stop, and stats work runs after them.

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- GoneFilter on a device: floating windows (chat heads, Edge panel) over Shorts, go home, open ShortsHunter, shade, keyboard.
- Free-time runtime (1 min, across sessions, fail-closed only until stats load).
- Stats persistence after a siren / resisted warning / service disabled mid-session.
- TikTok trigger + no debug dumps for TikTok.
- ServiceStatus on Home (needs M17).

## Runtime plan rows (for docs/release/runtime_test_plan.md §v1)
- M16-1 Chat head over Shorts: start a warning on YouTube Shorts, then make a floating window appear or update over it
  (Messenger chat head, Samsung Edge panel, floating video). The warning keeps counting and the siren starts. No false
  "left Shorts".
- M16-2 Going home cancels: during a warning, swipe home or switch to another app. The warning card disappears at once
  (immediate re-check; at the latest after the ~0.3 s follow-up). Leaving ~0.2 s before the countdown ends gives no siren.
  During a siren, it continues (D1).
- M16-8 Watch-time checkpoint (L3): watch Shorts for 3 min, then force-stop the app or kill the process
  (`adb shell am force-stop com.shortshunter.app`) while Shorts is still visible. After a relaunch today's watch time
  includes at least 2 min, so at most 60 s is lost. With free time set, the used free time is remembered too.
- M16-3 Exemptions: pull the notification shade or open the comment keyboard during a warning, and it continues. Open
  ShortsHunter (launcher / recents) during a warning, and it cancels at once.
- M16-4 Free time 1 min: set daily free time to 1 min and open Shorts. A free-time card appears with no vibration. Leave
  after ~20 s and come back: the card shows again and the vibration + warning start ~40 s later, then the siren.
- M16-5 Stats after a siren: walk off a siren. Today's sessions +1, sirens +1, steps walked = unlock steps, and watch
  time increases. Leave during a warning: resisted +1. Disable the service while watching, then relaunch: the watch time
  is kept.
- M16-6 TikTok: with the toggle on, opening any TikTok-family app starts the flow. Toggle it off and nothing happens.
- M16-7 Live status (with M17): during a siren Home shows the steps left and the alert preview is disabled. It goes back
  to idle after the unlock or after the service is disabled.

## Open questions / assumptions
- **Lead decision Q1 (applied in 1b, spec §3 updated):** RECHECK must not delay "left Shorts" into a siren. RECHECK sets
  `goneCheckPending`, runs one classification immediately and also schedules the throttled 300 ms follow-up. The
  throttle still applies to ordinary target-package events. The flag rules were refined by L1 (below).
- **Q2 accepted:** the old floating-window TODO row stays until runtime row M16-1 confirms the fix.
- **Trailing-lambda source break:** `onTransition` is the last parameter (spec), so `AlertController(..., { cfg }) { e -> }`
  now binds the trailing lambda to `onTransition`. Only two tests did that (now `onError =`). The service already used
  named arguments.
- The observer catches `Exception` (same as the effects), not `Throwable`.
- In the service observer `ServiceStatus.publish` runs before `stats.add`, so a stats failure cannot leave the status stale.
- `currentImePackage()` is now read for every non-target window-state event, including system UI and our own windows.
  MVP short-circuited those. The cost is one `Settings.Secure` read per window-state event, which is low.
- `allowanceLeftMs` uses `settings.dailyAllowanceMin` as the spec writes it. The repository only emits normalized
  settings, and the default before the first emission is 0, which also fails closed.

## Lead decisions L1-L3 (after review attempt 1, applied in 1c)
- **L1 (review minor 1):** the immediate RECHECK classification clears `goneCheckPending` only on Gone. A Classify
  there may still see the old window, so the flag is kept, and a null root on the 300 ms follow-up means Gone. The
  follow-up (any throttled classification) always clears the flag, as do GONE_NOW (MainActivity), ScreenOff and
  teardown. Pure rule: `GoneFilter.pendingAfter(decision, pending, immediate)`. Tests:
  `recheck_immediateSeesOldTargetRoot_flagKept_followUpNullRoot_isGone` and the other `pendingAfterRoot_*` / `recheck_*`
  tests. Accepted trade-off (lenient): a chat head whose follow-up sees a null root gives a false Gone.
- **Report correction (review minor 1):** the 1b note said that if the immediate check still saw the old target root,
  "the follow-up decides, as before". That was wrong for a null follow-up root: the Classify had already cleared the
  flag, so the follow-up decided Keep and "left Shorts" was missed. L1 fixes this. The follow-up now decides Gone in
  that case.
- **L2 (review minor 2):** RECHECK is skipped entirely while `lastVisible == false`: no flag, no immediate check, no
  follow-up, and so no `rootInActiveWindow` IPC or classification for other apps' windows when nothing can be
  cancelled. Pure rule: `GoneFilter.forVisibility(decision, shortsVisible)`, test
  `forVisibility_recheckOnlyWhileShortsVisible_otherDecisionsUnchanged`. The IME read for foreign window-state events
  stays, as in MVP.
- **L3 (review minor 3):** `StatsTracker.checkpoint(now)` (Lead re-assignment of that one function + tests). The
  service calls it every 60 s while Shorts is visible and adds the deltas to `StatsRepository` (memory now, write
  coalesced). That adds at most one DataStore write per minute while watching. A process death now loses ≤ 60 s of
  watch time and used free time. `today.watchMs + openSessionMs` stays exact because the checkpoint moves the time
  from the open part into the recorded row. Runtime row M16-8 and a `CLAUDE_CODE_TODO.md` row were added.
- **Review minor 4 accepted:** `AlertControllerTest` imports `detect.ServiceStatus` (kotlinx tier), so the cloud
  sandbox `verify.sh` cannot compile that pure-tier test. This was already the case through `AlertPreviewTest`.
  `local_verify.sh` is the gate, and the AC7 test is kept as is.

## blocked_by
- none

## contract_change_request
- none

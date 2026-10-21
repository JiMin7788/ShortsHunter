# M16 — Integration v2: controller hook, stats + free-time wiring, GoneFilter

Wave 6. Goals: G1 (F1 floating-window fix, F4 free time runtime, F5 stats recording), G5, G6.
Decisions: D8, D9, D10. Architecture §6 pipeline still applies except where §3 below refines it.

## Owned files
- `alert/AlertController.kt` + test `alert/AlertControllerTest.kt`
- `alert/HandlerTimer.kt`, `detect/AccessibilityUiNode.kt`, `detect/ScreenDumper.kt` (unchanged unless needed)
- `detect/ShortsHunterService.kt`
- `detect/GoneFilter.kt` (new, pure) + test `detect/GoneFilterTest.kt`
- `detect/ServiceStatus.kt` (new): process-wide live alert status for the app UI (§4)
- Manifest: the `<service>` element only (no change expected)

## Inputs (read-only)
Contracts v2, `detect/TargetApps.kt`, M14 (`AlertStateMachine` with D8, `AppSettings` v2 incl. `dailyAllowanceMin`,
`tiktokEnabled`, `EmergencyLogRepository.loaded`), M13 (`stats/*` — `StatsTracker`, `StatsRepository` API in
`docs/modules/M13_STATS.md` §API), M12 (`OverlayPresenter` v2, unchanged constructor), env monitors.

## 1. AlertController
- New constructor parameter (last, with default):
  `onTransition: (prev: AlertSnapshot, event: AlertEvent, next: AlertSnapshot, nowMs: Long) -> Unit = { _, _, _, _ -> }`.
- Called exactly once per reduced event, after `snapshot` is updated and **before** effects run, with the same
  `nowMs` used to build `AlertEnv`. An exception from it goes to `onError` and never skips the effects.
- Effect mapping for v2 effects stays as the Lead seam wrote it (ScheduleAllowanceEnd → `timer.schedule { dispatch(AllowanceElapsed) }`,
  CancelAllowanceEnd → `timer.cancel()`); `AlertEnv.allowanceLeftMs = env.allowanceLeftMs(now)`. Add tests for them.

## 2. Service wiring
- `onServiceConnected`: `val stats = StatsRepository.get(this)`, `val tracker = StatsTracker()`;
  controller `onTransition = { p, e, n, now -> stats.add(tracker.onTransition(p, e, n, now)) }`.
- `EnvPort.allowanceLeftMs(now)` = `0` while `!stats.loaded.value` (fail-closed, M13 Q3), else
  `max(0, settings.dailyAllowanceMin * 60_000L - (stats.today(now).watchMs + tracker.openSessionMs(now)))`.
- TikTok needs no special code beyond `settings.enabledPackages()` + the M14 classifier rule; do not dump (debug
  dump) whole-app packages (nothing to learn) — skip `ScreenDumper` when the rule is `wholeApp`.
- `tearDown`: after `controller.shutdown()` → `stats.add(tracker.flush(now))` then `stats.flush()`; release
  references. Keep every MVP teardown guarantee (siren stop, overlay hide, sensor stop, monitors stop, scope cancel).

## 3. GoneFilter (F1: fewer false "left Shorts")
MVP emits ShortsGone immediately on any non-target `TYPE_WINDOW_STATE_CHANGED`. Floating windows of other apps
(chat heads, edge panels) can fire that event while Shorts stays in front. v2: re-check the active window instead.
```kotlin
enum class ForeignWindowDecision { IGNORE, GONE_NOW, RECHECK }
sealed interface RootDecision { data class Classify(val pkg: String) : RootDecision; data object Gone : RootDecision; data object Keep : RootDecision }
object GoneFilter {
    const val SYSTEM_UI = "com.android.systemui"
    /** Non-target window-state change from [pkg]. */
    fun onForeignWindowChange(pkg: String, className: String?, ownPackage: String, mainActivityClass: String, imePackage: String?): ForeignWindowDecision
    //  SYSTEM_UI, imePackage, own package with className != mainActivityClass → IGNORE
    //  own package with className == mainActivityClass → GONE_NOW (opening ShortsHunter = leaving)
    //  anything else → RECHECK
    /** Decision for the throttled active-window classification. */
    fun onActiveRoot(rootPkg: String?, enabledTargets: Set<String>, ownPackage: String, imePackage: String?, goneCheckPending: Boolean): RootDecision
    //  rootPkg == null → Gone if goneCheckPending else Keep
    //  rootPkg in {SYSTEM_UI, ownPackage, imePackage} → Keep
    //  rootPkg in enabledTargets → Classify(rootPkg)
    //  else → Gone
}
```
Service: RECHECK sets `goneCheckPending = true`, runs one classification **immediately** (so leaving Shorts right
before the warning deadline is not delayed into a siren — Lead decision after attempt 1) and also schedules the
throttled follow-up classification (same 300 ms trailing runnable) in case the active-window root had not switched
yet; GONE_NOW cancels pending work and emits false; a classification clears `goneCheckPending` only once it decided
Gone or Classify (a `Keep` from the immediate check leaves it pending for the follow-up). ScreenOff resets it.

## Lead decisions (after review attempt 1)
- L1 The immediate RECHECK classification never clears `goneCheckPending` when it decides Classify (the window may not
  have switched yet); only a Gone, the 300 ms follow-up, MainActivity, ScreenOff or teardown clear it. A null root on
  the follow-up therefore means Gone (lenient: a rare chat-head false Gone beats a siren after leaving in time).
- L2 RECHECK is skipped entirely while `lastVisible == false` (nothing to cancel; target events already classify).
- L3 Watch-time checkpoint: while Shorts is visible the service calls `StatsTracker.checkpoint(now)` every 60 s
  (main Handler) and adds its deltas, so a process death loses ≤ 60 s of watch time / free time. Lead re-assigns the
  addition of `fun checkpoint(nowMs: Long): List<StatsDelta>` (close the open period at now and reopen it at now if
  still visible; no-op otherwise) in `stats/StatsTracker.kt` + its test to M16 for this change.

## 4. ServiceStatus (for M17)
```kotlin
/** Live alert status published by the service (same process) for the app UI. Main thread writes. */
object ServiceStatus {
    val alert: StateFlow<AlertState>     // AlertState.Idle when the service is not connected
    internal fun publish(state: AlertState)
}
```
Updated from `onTransition` (next.state) and reset to Idle in `tearDown`. M17 uses it to show "siren active — N steps
left" on Home and to disable the alert preview while a Warning/Siren is running (the preview and the service siren
each save/restore the alarm volume — overlapping runs could leave the volume high, M12 Q3).

## Acceptance criteria
- AC1 `onTransition` called once per event with (prev, event, next, now) in order, including events queued during
  effects (re-entrancy); a throwing observer → `onError`, effects still applied (tests).
- AC2 ScheduleAllowanceEnd / CancelAllowanceEnd mapped to the timer; AllowanceElapsed dispatched when it fires;
  `allowanceLeftMs` reaches `AlertEnv` (tests with fakes, full flow Idle → Allowed → Warning).
- AC3 GoneFilter: every branch of both functions tested (incl. null IME, MainActivity vs overlay class, pending vs not).
- AC4 Service uses GoneFilter exactly as §3 (code review); MVP §6 rules still hold (system UI / IME / own overlay
  never emit Gone; MainActivity does; per-app toggles; throttle ≤ 1 per 300 ms).
- AC5 Stats + free-time wiring per §2; teardown flushes stats once; no DataStore access on every Step beyond
  `StatsRepository.add` (which coalesces).
- AC7 ServiceStatus mirrors `snapshot.state` after every event and is Idle after teardown (controller-level test
  with the observer lambda; service wiring by review).
- AC6 `local_verify.sh` green. Runtime rows: TikTok triggers; free time 1 min then warning; stats increase after a
  siren; chat head over Shorts does not cancel the warning; going home cancels it.

## Out of scope
UI (M17), stats internals (M13), state machine (M14).

## FIX1/FIX2/FIX3 note
The service bookkeeping moved to `detect/VisibilityTracker.kt` (FIX1 A13) and classification to
`GoneFilter.onWindows` over the window list (FIX2 L-R1..L-R4); see 01 §6 for the current pipeline.
FIX3 FZ5: the re-arm survives a reconnect via `RearmPersistence` (01 §6 step 7).

# M07 Agent Report — attempt 1

## Files changed
- `app/src/main/java/com/shortshunter/app/alert/AlertController.kt` — new (pure). Reduces via `AlertStateMachine`, builds `AlertEnv` per event, maps effects to ports per spec, FIFO queue for re-entrant events; `onCallEnded()`, `shutdown()`. If a port throws, the queue is cleared and the controller stays usable.
- `app/src/test/java/com/shortshunter/app/alert/AlertControllerTest.kt` — new, 19 tests with hand-written fakes (shared ordered call log).
- `app/src/main/java/com/shortshunter/app/alert/HandlerTimer.kt` — new (android). Single-slot `TimerPort` on a main-looper `Handler`.
- `app/src/main/java/com/shortshunter/app/detect/AccessibilityUiNode.kt` — new (android). Lazy `UiNode` adapter over `AccessibilityNodeInfo`, no caching.
- `app/src/main/java/com/shortshunter/app/detect/ScreenDumper.kt` — new (android). Dump walk/format/file rotation moved verbatim from `ScreenDumpService` (same logcat tag `SH-Dump`, same file name/format/location, 300-file cap, signature dedupe). Event logging (`SH-Event`) dropped with the old service. No BuildConfig reference.
- `app/src/main/java/com/shortshunter/app/detect/ShortsHunterService.kt` — new (androidx/kotlinx tier, UNVERIFIED).
- `app/src/main/java/com/shortshunter/app/detect/ScreenDumpService.kt` — content replaced by a one-line comment stub; deletion logged in `CLAUDE_CODE_TODO.md` → File deletions.
- `app/src/main/AndroidManifest.xml` — `<service android:name>` → `.detect.ShortsHunterService` (only change).
- `CLAUDE_CODE_TODO.md` — appended M07 items (deletion, compile, runtime).

## Acceptance criteria → evidence
| AC | Evidence | Status |
|---|---|---|
| AC1 happy path / fake timer / steps unlock | `shortsVisible_vibratesShowsWarningAndSchedulesTimer_inOrder`, `warningElapsedViaTimer_startsSirenOverlayAndSteps_inOrder`, `stepsUnlock_afterLeavingShorts_stopsSirenAndGoesIdle`, `stepsUnlock_whileStillOnShorts_restartsWarning_D3`, `shortsGoneDuringWarning_cancelsEverything`, `configIsReadPerEvent`, `envIsSampledPerEvent_sleepWindowGivesSleepAlert`, `inCall_detectionIgnored` | PASS |
| AC2 re-entrancy (StepsUnavailable after current effects) | `stepsUnavailable_isQueuedAndProcessedAfterCurrentEffects`, `stepsUnavailable_rearmRequiredUntilShortsGone`, `eventDispatchedFromInsideEffect_isNotReducedReentrantly`, `portException_doesNotLeaveQueuedEventsBehind` | PASS |
| AC3 emergency tap records once + stops siren | `emergencyTap_recordsOnceStopsSirenAndEntersStrictMode` (incl. stale second tap), `emergencyTap_afterLimit_isRejectedAndSirenContinues`, `strictMode_afterEmergency_skipsWarning` | PASS |
| AC4 onCallEnded re-triggers | `onCallEnded_whileShortsStillVisible_retriggersDetection`, `onCallEnded_whenShortsNotVisible_doesNothing` | PASS |
| AC5 shutdown from Siren | `shutdown_fromSiren_stopsEverything`, `shutdown_fromWarning_cancelsTimer` | PASS |
| AC6 service pipeline §6 | Code: `ShortsHunterService.onAccessibilityEvent` — non-enabled pkg + `TYPE_WINDOW_STATE_CHANGED` + not systemui/own pkg → ShortsGone; enabled pkg → 300 ms trailing throttle (`classifyPending` + `postDelayed`); `classifyActiveWindow` re-checks root pkg (systemui ignored, disabled pkg → gone), classifies, `emit()` forwards only changes. Per-app toggles via `settings.enabledPackages()`. Runtime-only: needs device. | code / runtime-only |
| AC7 android tier compiles; service unverified | verify.sh: `ANDROID COMPILE OK`; service listed UNVERIFIED and logged in TODO | PASS / UNVERIFIED |
| AC8 manifest renamed; stub + deletion logged | `AndroidManifest.xml` service name; stub file; TODO "File deletions" entry | PASS |

## Verify
- command: `VERIFY_OUT=/tmp/sh-verify-M07 tools/verify/verify.sh all`
- pure: 90/90 tests passed (19 new in AlertControllerTest) · android compile: ok
- unverified (androidx/kotlinx): `detect/ShortsHunterService.kt` (others listed belong to M04/M08/M09)

## Unverified / runtime-only (also logged in CLAUDE_CODE_TODO.md)
- ShortsHunterService compile against coroutines 1.9.0 + BuildConfig.
- Pipeline on device (Shorts → warning → siren; leaving Shorts; notification shade; per-app toggle; throttle).
- Teardown/exceptions on device (screen off, calls, disabling the service mid-siren).
- Debug dump output parity and release-build no-dump (D7).
- HandlerTimer / AccessibilityUiNode runtime behavior.

## Open questions / assumptions
- Own-package events (`packageName == com.shortshunter.app`, e.g. our overlay window) are treated like system UI: never emit ShortsGone. Otherwise showing the warning overlay could, if it ever produced a window-state event, cancel the warning. Same check applied to the root package in `classifyActiveWindow`.
- When the throttled classification finds the active root is a non-enabled package (other than systemui/own), it emits ShortsGone — consistent with §6.1 intent; covers the case where the window-change event was missed.
- Screen-on does nothing; the next accessibility event re-classifies (spec: "on → nothing").
- Settings are collected on `Dispatchers.Main` into a `@Volatile` field; until the first emission, defaults are used (both apps enabled, sleep window on).
- `tearDown()` is idempotent and runs from both `onUnbind` and `onDestroy`; the coroutine scope is created per `onServiceConnected` so a rebind works.
- `AccessibilityUiNode` does not recycle child nodes (no-op on API 33+; GC below). `ScreenDumper` keeps the old recycle-on-<33 behavior; the service recycles the root it obtained.

## blocked_by
- none

## contract_change_request
- none

## Attempt 1 follow-up (Lead request after PASS; §6 items 4-5)
- **IME exemption.** `ShortsHunterService.currentImePackage()` reads `Settings.Secure.DEFAULT_INPUT_METHOD` fresh on each use and turns it into a package name with `ComponentName.unflattenFromString`. Reading it fresh means a keyboard switch is always picked up. The keyboard package never emits ShortsGone, in either the event path (`isExemptFromGone`) or the root path (`classifyActiveWindow`).
- **Own package.** A `TYPE_WINDOW_STATE_CHANGED` from our package with className `com.shortshunter.app.MainActivity` now counts as leaving Shorts. Any other window from our package (the overlays) stays exempt. The root path keeps exempting our whole package, because a root node carries no activity class; MainActivity is handled by the event path.
- **Throwing ports.** `AlertController` now runs each effect in its own try/catch. Any `Exception` goes to a new constructor parameter, `onError: (Throwable) -> Unit = {}`, and the remaining effects still run. The service passes a `Log.w` lambda, so the controller stays pure. The old test `portException_doesNotLeaveQueuedEventsBehind` covered the previous throw-through behaviour, so it was replaced by `throwingPort_isReportedAndLaterEffectsStillRun` and `throwingStopSiren_stillStopsStepsAndHidesOverlay`. Because `onError` is now the trailing lambda, existing test call sites pass `config` as a regular argument (`{ cfg }`).
- **Reconnect.** `onServiceConnected` now calls `tearDown()` first if a controller already exists.
- **Verify.** Re-ran `VERIFY_OUT=/tmp/sh-verify-M07 tools/verify/verify.sh all`: 91/91 pure-tier tests pass (20 in AlertControllerTest) and the android tier compiles. The service is still unverified (androidx/kotlinx tier).

## Attempt 2 (contract change 2026-10-21: `AlertEnv.stepsAvailable`, `StepPort.isAvailable()`, `OverlayModel.StepsUnavailableHint`)
- **Controller.** `AlertController.process` now sets `stepsAvailable = steps.isAvailable()` in the `AlertEnv` it builds for every event. The pre-check is sampled per event, so a permission granted during a warning takes effect immediately.
- **New tests (AlertControllerTest, now 24 tests).**
  - `stepsNotAvailable_warningElapsedShowsHint_neverStartsSirenOrSteps`: WarningElapsed shows the hint, and `siren.start` and `steps.start` are never called. The state goes to Idle with `rearmRequired`, and nothing is recorded as an emergency.
  - `stepsNotAvailable_hintOverlayCallbackDoesNotRecordEmergency`: `show()` still receives the lambda, but invoking it from Idle does nothing.
  - `stepsNotAvailable_strictMode_showsHintInsteadOfSiren`.
  - `stepsAvailability_isSampledPerEvent`.
- **Updated test.** `stepsUnavailable_isQueuedAndProcessedAfterCurrentEffects` covers the case where `isAvailable()` returns true but `start()` returns false. It now expects the trailing `overlay.show(StepsUnavailableHint)` that the M03 reducer emits.
- **Fake.** `FakeSteps` has a separate `preCheck` (`isAvailable()`) and `available` (`start()` result).
- **ShortsHunterService.** No change needed. It passes the M06 `StepSensor`, which overrides `isAvailable()`, and the controller handles the rest. `OverlayPresenter` (M05) renders and self-hides the hint.
- **Verify.** `VERIFY_OUT=/tmp/sh-verify-M07 tools/verify/verify.sh all` passes on the first run, with the M03 reducer change already present: 100/100 pure-tier tests pass and the android tier compiles. ShortsHunterService remains unverified (kotlinx tier).
- **blocked_by:** none. **contract_change_request:** none.

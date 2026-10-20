# M07 — Controller & accessibility service integration

## Owned files
- `alert/AlertController.kt` (pure) + test `alert/AlertControllerTest.kt`
- `alert/HandlerTimer.kt` (android) : `TimerPort`
- `detect/AccessibilityUiNode.kt` (android) : `UiNode`
- `detect/ScreenDumper.kt` (android) — dump logic moved from `ScreenDumpService`
- `detect/ShortsHunterService.kt` (androidx/kotlinx tier)
- `detect/ScreenDumpService.kt` → replace content with a one-line stub comment; log deletion in CLAUDE_CODE_TODO
- Manifest: only the `<service>` element (rename to `.detect.ShortsHunterService`)

## Inputs (read-only)
Contracts, M02 `ShortFormClassifier`, M03 `AlertStateMachine`, M04 `AppSettings`/repositories, M05 effect classes,
M06 monitors/`SleepWindow`/`StepSensor`.

## AlertController (pure)
```kotlin
class AlertController(
    vibration: VibrationPort, siren: SirenPort, overlay: OverlayPort, steps: StepPort, timer: TimerPort,
    emergencyLog: EmergencyLogPort, env: EnvPort, config: () -> AlertConfig,
) {
    val snapshot: AlertSnapshot
    fun dispatch(event: AlertEvent)
    fun onCallEnded()     // if snapshot.shortsVisible → dispatch(ShortsVisible)
    fun shutdown()        // dispatch(ScreenOff) semantics: stop everything
}
```
- Re-entrancy safe: events raised while applying effects (StepsUnavailable, emergency tap, timer) are queued (FIFO) and processed after the current transition.
- `AlertEnv` built per event: `now = env.nowMs()`, `env.inSleepWindow(now)`, `env.inCall()`, `emergencyLog.usedToday(now)`, `stepsAvailable = steps.isAvailable()` (contract change 2026-10-21).
- Effect mapping: Vibrate→`pulse`, CancelVibration→`cancel`, ShowOverlay→`show(model){ dispatch(EmergencyUnlock) }`, HideOverlay→`hide`, StartSiren→`start`, StopSiren→`stop`, StartSteps→`if (!steps.start { dispatch(Step) }) dispatch(StepsUnavailable)`, StopSteps→`stop`, ScheduleWarning→`timer.schedule(d){ dispatch(WarningElapsed) }`, CancelWarning→`timer.cancel()`, RecordEmergency→`emergencyLog.record`, EmergencyRejected→ no-op (overlay already shows 0 left).

## ShortsHunterService (AccessibilityService)
- `onServiceConnected`: build ports (M05/M06/HandlerTimer), `EnvPort` (clock = `System.currentTimeMillis`, sleep = `settings.sleepEnabled && SleepWindow.contains(...)`, call = `CallStateMonitor.isInCall()`), controller, start ScreenStateMonitor (off → reset `lastVisible=false` + dispatch ScreenOff; on → nothing) and CallStateMonitor (true → CallStarted, false → `onCallEnded()`). Collect `SettingsRepository.settings` on `Dispatchers.Main` into a `@Volatile var settings`.
- `CallStateMonitor.start()` does not fire `onChange` for the initial state; the controller's `EnvPort.inCall()` already samples it per event, so no extra call is needed. `StepSensor.start()` may also return false if `registerListener` fails → same StepsUnavailable path.
- `onAccessibilityEvent` pipeline exactly as `01_SYSTEM_ARCHITECTURE.md` §6; throttle with a 300 ms trailing `Handler` post; emit ShortsVisible/ShortsGone on change of `lastVisible`. When `BuildConfig.DEBUG && settings.debugDump` (D7; reference BuildConfig only in the service, never in android-tier files) → `ScreenDumper.dump(root, pkg, windowClass)` (same output as the old service). P2: no screen text stored unless debugDump.
- Obtain `EmergencyLogRepository.get(this)` in `onServiceConnected` (its async load must finish long before any siren — M04 review note).
- `onInterrupt`: no-op. `onDestroy` / `onUnbind`: `controller.shutdown()`, then defensively `siren.stop()` + `overlay.hide()` + `vibration.cancel()` + `steps.stop()` (restores alarm volume, removes window — M05 review note), stop monitors, cancel scope.
- P3: never call `performAction`, `dispatchGesture`, `performGlobalAction`.

## Acceptance criteria
- AC1 Controller tests with fakes: happy path through ports in order; WarningElapsed via fake timer; steps unlock.
- AC2 Re-entrancy: StepPort.start returning false → StepsUnavailable processed after current effects (test).
- AC3 Emergency tap via the overlay callback records once and stops siren (test).
- AC4 `onCallEnded` re-triggers detection when still visible (test).
- AC5 `shutdown` stops everything from Siren (test).
- AC6 Service pipeline matches §6 (system UI ignored, non-target window → ShortsGone, per-app toggles respected, throttle).
- AC7 Android-tier files compile; service is androidx tier → logged unverified.
- AC8 Manifest service renamed; old dump service stubbed + deletion logged.

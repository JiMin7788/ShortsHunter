# M06 — Environment monitors & step sensor

## Owned files
- `env/SleepWindow.kt` (pure) + test `env/SleepWindowTest.kt`
- `env/ScreenStateMonitor.kt`, `env/CallStateMonitor.kt`, `env/StepSensor.kt` (android tier, no androidx/kotlinx)

## SleepWindow (pure)
```kotlin
object SleepWindow {
    /** start == end → false. start < end → [start, end). start > end → wraps midnight. */
    fun contains(startMinute: Int, endMinute: Int, minuteOfDay: Int): Boolean
    fun minuteOfDay(nowMs: Long, zone: java.time.ZoneId): Int
}
```

## ScreenStateMonitor(context, onScreenOff: () -> Unit, onScreenOn: () -> Unit)
`start()` registers a receiver for `ACTION_SCREEN_OFF` / `ACTION_SCREEN_ON` (API 33+: `Context.RECEIVER_NOT_EXPORTED`); `stop()` unregisters. Idempotent.

## CallStateMonitor(context, onChange: (inCall: Boolean) -> Unit)
- `isInCall()`: `AudioManager.mode` ∈ {RINGTONE, IN_CALL, IN_COMMUNICATION} plus, when the API has them, CALL_SCREENING (30), CALL_REDIRECT (33), COMMUNICATION_REDIRECT (33). No extra permission.
- `start()`: API 31+ `addOnModeChangedListener(context.mainExecutor, …)`; below 31 poll every 1000 ms with a main `Handler`. `onChange` fires only when the boolean changes. `stop()` removes listener/callbacks. Idempotent.

## StepSensor(context) : StepPort
- `start(onStep)`: returns false if API ≥ 29 and `ACTIVITY_RECOGNITION` not granted (`checkSelfPermission`), or no `Sensor.TYPE_STEP_DETECTOR`. Otherwise registers listener (`SENSOR_DELAY_NORMAL`, main `Handler`), calls `onStep()` once per detector event, returns true. Already started → replace callback, return true.
- `isAvailable()`: same permission + sensor checks as start(), without registering (contract change 2026-10-21).
- `stop()`: unregister. Idempotent.

## Acceptance criteria
- AC1 SleepWindow: same-day window, midnight-wrap (23:00-07:00 at 23:00 true, 06:59 true, 07:00 false, 12:00 false), start==end false, boundaries (unit tests).
- AC2 `minuteOfDay` in Asia/Seoul vs UTC (test).
- AC3 Android classes compile in android tier; API guards correct for minSdk 26.
- AC4 Receivers/listeners/callbacks always removed in `stop()`; no leaks; no extra permissions.
- AC5 Runtime checks (real call, screen off, step counting on a Samsung device) logged in CLAUDE_CODE_TODO.

package com.shortshunter.app.alert

/**
 * Drives [AlertStateMachine] and executes its effects through the ports (M07, v2 M16; pure tier).
 *
 * - Builds a fresh [AlertEnv] and reads [config] for every event.
 * - Re-entrancy safe: events raised while effects are being applied (step callback, overlay emergency tap,
 *   timer, [AlertEvent.StepsUnavailable]) are queued FIFO and reduced after the current transition finishes.
 * - [onTransition] observes every reduced event exactly once, after [snapshot] is updated and before the effects run,
 *   with the same `nowMs` used to build the [AlertEnv] (stats recording, live status for the UI).
 * - A port or the observer throwing does not skip later effects (§6.5): the observer and each effect run in their own
 *   try/catch, the exception goes to [onError] and the remaining effects still run (e.g. StopSiren after a failing
 *   hide).
 * - Main thread only; not thread-safe by design (architecture §2).
 */
class AlertController(
    private val vibration: VibrationPort,
    private val siren: SirenPort,
    private val overlay: OverlayPort,
    private val steps: StepPort,
    private val timer: TimerPort,
    private val emergencyLog: EmergencyLogPort,
    private val env: EnvPort,
    private val config: () -> AlertConfig,
    private val onError: (Throwable) -> Unit = {},
    private val onTransition: (prev: AlertSnapshot, event: AlertEvent, next: AlertSnapshot, nowMs: Long) -> Unit =
        { _, _, _, _ -> },
) {
    /** Current state-machine snapshot. */
    var snapshot: AlertSnapshot = AlertSnapshot()
        private set

    private val queue = ArrayDeque<AlertEvent>()
    private var draining = false

    /** Reduces [event] (or queues it if called from inside an effect) and applies the resulting effects. */
    fun dispatch(event: AlertEvent) {
        queue.addLast(event)
        if (draining) return
        draining = true
        try {
            while (queue.isNotEmpty()) process(queue.removeFirst())
        } finally {
            // Only non-empty if env/config/onError threw; drop the rest instead of replaying stale events later.
            queue.clear()
            draining = false
        }
    }

    /** Call ended (E2): re-run detection if Shorts is still on screen. */
    fun onCallEnded() {
        if (snapshot.shortsVisible) dispatch(AlertEvent.ShortsVisible)
    }

    /** Stops everything with [AlertEvent.ScreenOff] semantics (service teardown). */
    fun shutdown() {
        dispatch(AlertEvent.ScreenOff)
    }

    private fun process(event: AlertEvent) {
        val now = env.nowMs()
        val alertEnv = AlertEnv(
            nowMs = now,
            inSleepWindow = env.inSleepWindow(now),
            inCall = env.inCall(),
            emergencyUsedToday = emergencyLog.usedToday(now),
            stepsAvailable = steps.isAvailable(),
            allowanceLeftMs = env.allowanceLeftMs(now),
        )
        val prev = snapshot
        val t = AlertStateMachine.reduce(prev, event, alertEnv, config())
        snapshot = t.snapshot
        try {
            onTransition(prev, event, t.snapshot, now)
        } catch (e: Exception) {
            onError(e)
        }
        for (effect in t.effects) {
            try {
                apply(effect)
            } catch (e: Exception) {
                onError(e)
            }
        }
    }

    private fun apply(effect: AlertEffect) {
        when (effect) {
            is AlertEffect.Vibrate -> vibration.pulse(effect.count)
            AlertEffect.CancelVibration -> vibration.cancel()
            is AlertEffect.ShowOverlay -> overlay.show(effect.model) { dispatch(AlertEvent.EmergencyUnlock) }
            AlertEffect.HideOverlay -> overlay.hide()
            is AlertEffect.StartSiren -> siren.start(effect.volume)
            AlertEffect.StopSiren -> siren.stop()
            AlertEffect.StartSteps ->
                if (!steps.start { dispatch(AlertEvent.Step) }) dispatch(AlertEvent.StepsUnavailable)
            AlertEffect.StopSteps -> steps.stop()
            is AlertEffect.ScheduleWarning -> timer.schedule(effect.delayMs) { dispatch(AlertEvent.WarningElapsed) }
            AlertEffect.CancelWarning -> timer.cancel()
            is AlertEffect.RecordEmergency -> emergencyLog.record(effect.atMs)
            AlertEffect.EmergencyRejected -> Unit // Overlay already shows 0 left.
            is AlertEffect.ScheduleAllowanceEnd ->
                timer.schedule(effect.delayMs) { dispatch(AlertEvent.AllowanceElapsed) }
            AlertEffect.CancelAllowanceEnd -> timer.cancel()
        }
    }
}

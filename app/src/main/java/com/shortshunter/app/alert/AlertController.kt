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

    /**
     * FIX1 A11: restores strict mode (E4) after a service reconnect or process restart from the persisted emergency
     * log. [lastEmergencyAtMs] = latest logged unlock (null = none); its strict window is merged into [snapshot], which
     * only ever extends `strictUntilMs`. The window is counted from `min(lastEmergencyAtMs, now)`, so an entry dated
     * in the future (clock moved back) never yields more than one strict window from now. Not an event: no effects,
     * no [onTransition]; the next detection uses it.
     */
    fun seedStrictWindow(lastEmergencyAtMs: Long?) {
        if (lastEmergencyAtMs == null) return
        val until = minOf(lastEmergencyAtMs, env.nowMs()) + config().strictWindowMs
        if (until > snapshot.strictUntilMs) snapshot = snapshot.copy(strictUntilMs = until)
    }

    /**
     * FZ5: re-applies a re-arm persisted before a reconnect (started at [rearmAtMs]). Call it only right before
     * dispatching the ShortsVisible of the first post-connect classification (see `RearmPersistence`), so
     * `rearmRequired => shortsVisible` holds once that event is reduced (it stays Idle, no effects). Applied only from
     * Idle with nothing visible yet and only within one strict window of [rearmAtMs] (the emergency unlock's strict
     * window; an E6 re-arm uses the same bound, so a stale flag is dropped). Returns whether it was applied. Not an
     * event: no effects, no [onTransition].
     */
    fun seedRearm(rearmAtMs: Long): Boolean {
        if (snapshot.state != AlertState.Idle || snapshot.shortsVisible) return false
        val now = env.nowMs()
        if (now < rearmAtMs || now >= rearmAtMs + config().strictWindowMs) return false
        snapshot = snapshot.copy(rearmRequired = true)
        return true
    }

    /**
     * FIX1 A16: re-renders the Siren card with the current emergency count, e.g. once the emergency log finished
     * loading during a siren (until then the fail-closed log makes the card show no unlocks left). No-op unless the
     * state is [AlertState.Siren]. Not an event: snapshot, timers and [onTransition] are untouched. Failures go to
     * [onError].
     */
    fun refreshOverlay() {
        val state = snapshot.state as? AlertState.Siren ?: return
        try {
            val used = emergencyLog.usedToday(env.nowMs())
            apply(AlertEffect.ShowOverlay(AlertStateMachine.sirenOverlay(state.stepsRemaining, used, config())))
        } catch (e: Exception) {
            onError(e)
        }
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
            // E6 edge (FIX1 L-A15, accepted, runtime-only): isAvailable() was true but start() fails (registerListener
            // refused on a present, permitted sensor) -> StartSiren/ShowOverlay of this transition already ran, so the
            // siren sounds for this one effect pass and counts as a siren before StepsUnavailable stops it.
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
            is AlertEffect.UpdateSiren -> siren.progress(effect.stepsRemaining, effect.totalSteps)
            is AlertEffect.PlayUnlockSound -> siren.playUnlock(effect.volume)
        }
    }
}

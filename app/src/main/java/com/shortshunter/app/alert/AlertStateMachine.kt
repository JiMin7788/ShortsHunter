package com.shortshunter.app.alert

import kotlin.math.ceil

/**
 * Pure reducer for the alert flow (M03). Implements the core flow plus exceptions E1-E6 and decisions D1/D3
 * from `00_PROJECT_OVERVIEW.md`.
 *
 * Pure: no clocks, no randomness, no I/O. Never throws. All time comes from [AlertEnv.nowMs].
 */
object AlertStateMachine {

    /**
     * Reduces [e] against snapshot [s] and returns the next snapshot plus the ordered effects the controller
     * must execute.
     */
    fun reduce(s: AlertSnapshot, e: AlertEvent, env: AlertEnv, cfg: AlertConfig): Transition {
        // ---- Global first (E1 / E2) ----
        if (e == AlertEvent.ScreenOff) {
            return Transition(s.copy(state = AlertState.Idle, shortsVisible = false), stop(s.state))
        }
        if (e == AlertEvent.CallStarted) {
            return Transition(s.copy(state = AlertState.Idle), stop(s.state))
        }
        if (env.inCall) {
            val next = when (e) {
                AlertEvent.ShortsVisible -> s.copy(state = AlertState.Idle, shortsVisible = true)
                AlertEvent.ShortsGone ->
                    s.copy(state = AlertState.Idle, shortsVisible = false, rearmRequired = false)
                else -> s.copy(state = AlertState.Idle)
            }
            return Transition(next, stop(s.state))
        }

        // ---- ShortsGone bookkeeping for every state ----
        val base = when (e) {
            AlertEvent.ShortsGone -> s.copy(shortsVisible = false, rearmRequired = false)
            AlertEvent.ShortsVisible -> s.copy(shortsVisible = true)
            else -> s
        }

        // ---- Per-state rows ----
        return when (val state = s.state) {
            AlertState.Idle -> when (e) {
                AlertEvent.ShortsVisible -> detect(base, env, cfg)
                else -> noOp(base)
            }

            is AlertState.Warning -> when (e) {
                AlertEvent.ShortsGone -> Transition(base.copy(state = AlertState.Idle), stop(state))
                AlertEvent.WarningElapsed ->
                    if (env.inSleepWindow) {
                        Transition(
                            base.copy(state = AlertState.SleepAlert),
                            listOf(AlertEffect.ShowOverlay(OverlayModel.Sleep)),
                        )
                    } else {
                        enterSiren(base, env, cfg, emptyList())
                    }
                else -> noOp(base)
            }

            is AlertState.Siren -> reduceSiren(base, state, e, env, cfg)

            AlertState.SleepAlert -> when (e) {
                AlertEvent.ShortsGone -> Transition(base.copy(state = AlertState.Idle), stop(state))
                else -> noOp(base)
            }

            // Lead seam (wave 4): D8 not implemented yet; M24 replaces this row. Unreachable while allowance is 0.
            is AlertState.Allowed -> noOp(base)
        }
    }

    private fun reduceSiren(
        s: AlertSnapshot,
        state: AlertState.Siren,
        e: AlertEvent,
        env: AlertEnv,
        cfg: AlertConfig,
    ): Transition = when (e) {
        AlertEvent.Step -> {
            val rem = state.stepsRemaining - 1
            if (rem > 0) {
                Transition(
                    s.copy(state = AlertState.Siren(rem)),
                    listOf(AlertEffect.ShowOverlay(OverlayModel.Siren(rem, left(env, cfg)))),
                )
            } else {
                val idle = s.copy(state = AlertState.Idle)
                val stopEffects = stop(state)
                if (s.shortsVisible) {
                    // D3: walking clears the siren, not the right to watch -> re-detect immediately.
                    val again = detect(idle, env, cfg)
                    Transition(again.snapshot, stopEffects + again.effects)
                } else {
                    Transition(idle, stopEffects)
                }
            }
        }

        AlertEvent.ShortsGone ->
            if (cfg.stopSirenOnExit) Transition(s.copy(state = AlertState.Idle), stop(state))
            else noOp(s) // D1: siren continues until steps are walked.

        AlertEvent.ShortsVisible -> noOp(s)

        AlertEvent.EmergencyUnlock ->
            if (left(env, cfg) > 0) {
                Transition(
                    s.copy(
                        state = AlertState.Idle,
                        strictUntilMs = env.nowMs + cfg.strictWindowMs,
                        rearmRequired = s.shortsVisible,
                    ),
                    stop(state) + AlertEffect.RecordEmergency(env.nowMs),
                )
            } else {
                Transition(s, listOf(AlertEffect.EmergencyRejected))
            }

        // E6: cannot be satisfied -> treated as an unlock, not recorded as emergency.
        AlertEvent.StepsUnavailable ->
            Transition(
                s.copy(state = AlertState.Idle, rearmRequired = s.shortsVisible),
                stop(state) + AlertEffect.ShowOverlay(OverlayModel.StepsUnavailableHint),
            )

        else -> noOp(s) // WarningElapsed (stale timer) and anything else.
    }

    /** What happens when Shorts is seen while Idle. [s] must already have `shortsVisible = true`. */
    private fun detect(s: AlertSnapshot, env: AlertEnv, cfg: AlertConfig): Transition {
        val vibrate = AlertEffect.Vibrate(cfg.vibrationCount)
        return when {
            s.rearmRequired -> Transition(s.copy(state = AlertState.Idle), emptyList())
            env.inSleepWindow -> Transition(
                s.copy(state = AlertState.SleepAlert),
                listOf(vibrate, AlertEffect.ShowOverlay(OverlayModel.Sleep)),
            )
            env.nowMs < s.strictUntilMs -> enterSiren(s, env, cfg, listOf(vibrate))
            cfg.warningDelayMs <= 0L -> enterSiren(s, env, cfg, listOf(vibrate))
            else -> Transition(
                s.copy(state = AlertState.Warning(env.nowMs + cfg.warningDelayMs)),
                listOf(
                    vibrate,
                    AlertEffect.ShowOverlay(OverlayModel.Warning(secs(cfg))),
                    AlertEffect.ScheduleWarning(cfg.warningDelayMs),
                ),
            )
        }
    }

    /**
     * Starts the siren, or (E6) when steps cannot be counted, never starts a siren that cannot be walked off:
     * stays Idle with `rearmRequired = true` and shows the hint overlay instead.
     */
    private fun enterSiren(
        s: AlertSnapshot,
        env: AlertEnv,
        cfg: AlertConfig,
        prefix: List<AlertEffect>,
    ): Transition =
        if (!env.stepsAvailable) {
            Transition(
                s.copy(state = AlertState.Idle, rearmRequired = true),
                prefix + AlertEffect.ShowOverlay(OverlayModel.StepsUnavailableHint),
            )
        } else {
            Transition(
                s.copy(state = AlertState.Siren(cfg.unlockSteps)),
                prefix + listOf(
                    AlertEffect.StartSiren(cfg.sirenVolume),
                    AlertEffect.ShowOverlay(OverlayModel.Siren(cfg.unlockSteps, left(env, cfg))),
                    AlertEffect.StartSteps,
                ),
            )
        }

    /** Effects that tear down whatever [state] has started. */
    private fun stop(state: AlertState): List<AlertEffect> = when (state) {
        AlertState.Idle -> emptyList()
        is AlertState.Warning ->
            listOf(AlertEffect.CancelWarning, AlertEffect.CancelVibration, AlertEffect.HideOverlay)
        is AlertState.Siren ->
            listOf(AlertEffect.StopSiren, AlertEffect.StopSteps, AlertEffect.CancelVibration, AlertEffect.HideOverlay)
        AlertState.SleepAlert -> listOf(AlertEffect.CancelVibration, AlertEffect.HideOverlay)
        is AlertState.Allowed -> listOf(AlertEffect.CancelAllowanceEnd)
    }

    private fun noOp(s: AlertSnapshot) = Transition(s, emptyList())

    private fun left(env: AlertEnv, cfg: AlertConfig): Int =
        maxOf(0, cfg.emergencyDailyLimit - env.emergencyUsedToday)

    /** `ceil(warningDelayMs / 1000)`; Double->Int conversion saturates, so this never throws. */
    private fun secs(cfg: AlertConfig): Int = ceil(cfg.warningDelayMs / 1000.0).toInt()
}

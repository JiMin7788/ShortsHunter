package com.shortshunter.app.alert

import kotlin.math.ceil

/**
 * Pure reducer for the alert flow (M03, v2 M14). Implements the core flow plus exceptions E1-E6 and decisions
 * D1/D3/D8 (daily free time, [AlertState.Allowed]) and the D15 sound effects from `00_PROJECT_OVERVIEW.md`.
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
            // FIX1 L-A1: ScreenOff also clears the re-arm (strict window kept). The service sends no ShortsGone after a
            // screen off, so a kept re-arm would silence the next Shorts session; this keeps rearmRequired => visible.
            return Transition(
                s.copy(state = AlertState.Idle, shortsVisible = false, rearmRequired = false),
                stop(s.state),
            )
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

            is AlertState.Allowed -> when (e) {
                AlertEvent.ShortsGone -> Transition(base.copy(state = AlertState.Idle), stop(state))
                // D8: free time used up while watching -> normal detection with no free time left. FIX1 L-A4: at least
                // ALLOWANCE_JITTER_MS left means a new day began while watching (Allowed crossed local midnight) ->
                // detection with today's free time, which re-enters Allowed (the sleep window still beats it, as on
                // every detection); less is early-timer jitter -> free time 0. Strict cannot apply here (strict skips
                // free time, so Allowed is never entered inside a strict window).
                AlertEvent.AllowanceElapsed -> {
                    val left = if (env.allowanceLeftMs >= ALLOWANCE_JITTER_MS) env.allowanceLeftMs else 0L
                    detect(base.copy(state = AlertState.Idle), env.copy(allowanceLeftMs = left), cfg)
                }
                else -> noOp(base) // ShortsVisible, Step, EmergencyUnlock, StepsUnavailable, WarningElapsed.
            }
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
                    listOf(
                        AlertEffect.ShowOverlay(sirenOverlay(rem, env.emergencyUsedToday, cfg)),
                        // D15: walking progress; total never below rem (unlockSteps may shrink mid-siren).
                        AlertEffect.UpdateSiren(rem, maxOf(cfg.unlockSteps, rem)),
                    ),
                )
            } else {
                val idle = s.copy(state = AlertState.Idle)
                // D15: the unlock sound only on a walked unlock, after the siren is stopped and before the D3 re-detect
                // (a siren the re-detect starts cuts it).
                val stopEffects = stop(state) + AlertEffect.PlayUnlockSound(cfg.sirenVolume)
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

    /**
     * What happens when Shorts is seen while Idle (also D3 re-detect and AllowanceElapsed). [s] must already have
     * `shortsVisible = true`. Order (D8): re-arm -> sleep window -> strict -> free time -> zero delay -> warning.
     */
    private fun detect(s: AlertSnapshot, env: AlertEnv, cfg: AlertConfig): Transition {
        val vibrate = AlertEffect.Vibrate(cfg.vibrationCount)
        return when {
            s.rearmRequired -> Transition(s.copy(state = AlertState.Idle), emptyList())
            env.inSleepWindow -> Transition(
                s.copy(state = AlertState.SleepAlert),
                listOf(vibrate, AlertEffect.ShowOverlay(OverlayModel.Sleep)),
            )
            env.nowMs < s.strictUntilMs -> enterSiren(s, env, cfg, listOf(vibrate))
            // D8: free time is not shamed -> info card + end timer only, no vibration, no warning.
            env.allowanceLeftMs > 0L -> Transition(
                s.copy(state = AlertState.Allowed(env.nowMs + env.allowanceLeftMs)),
                listOf(
                    AlertEffect.ShowOverlay(OverlayModel.AllowanceInfo(minutesLeft(env.allowanceLeftMs))),
                    AlertEffect.ScheduleAllowanceEnd(env.allowanceLeftMs),
                ),
            )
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
                    AlertEffect.ShowOverlay(sirenOverlay(cfg.unlockSteps, env.emergencyUsedToday, cfg)),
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
        is AlertState.Allowed -> listOf(AlertEffect.CancelAllowanceEnd, AlertEffect.HideOverlay)
    }

    /**
     * The Siren card for [stepsRemaining] steps with the emergency unlocks left today
     * (`max(0, emergencyDailyLimit - emergencyUsedToday)`). Also used by [AlertController.refreshOverlay].
     */
    fun sirenOverlay(stepsRemaining: Int, emergencyUsedToday: Int, cfg: AlertConfig): OverlayModel.Siren =
        OverlayModel.Siren(stepsRemaining, emergencyLeft(emergencyUsedToday, cfg))

    /**
     * FIX1 L-A4: an AllowanceElapsed that still sees at least this much free time left re-enters free time (a new day
     * began while watching); anything less is timer jitter and counts as used up.
     */
    const val ALLOWANCE_JITTER_MS = 1_000L

    private fun noOp(s: AlertSnapshot) = Transition(s, emptyList())

    private fun left(env: AlertEnv, cfg: AlertConfig): Int = emergencyLeft(env.emergencyUsedToday, cfg)

    private fun emergencyLeft(emergencyUsedToday: Int, cfg: AlertConfig): Int =
        maxOf(0, cfg.emergencyDailyLimit - emergencyUsedToday)

    /** `ceil(warningDelayMs / 1000)`; Double->Int conversion saturates, so this never throws. */
    private fun secs(cfg: AlertConfig): Int = ceil(cfg.warningDelayMs / 1000.0).toInt()

    /** D8: `ceil(leftMs / 60 000)`, >= 1 for any `leftMs > 0`; Double->Int conversion saturates, never throws. */
    private fun minutesLeft(leftMs: Long): Int = ceil(leftMs / 60_000.0).toInt()
}

package com.shortshunter.app.alert

/*
 * SHARED CONTRACT — owned by Lead. Agents must not edit this file.
 * Pure Kotlin only (no android.* imports) so it compiles with plain kotlinc.
 * Change requests go to Lead via the Agent Report "contract_change_request" field.
 */

/** Runtime config for the alert flow, derived from AppSettings (M04). */
data class AlertConfig(
    val vibrationCount: Int = 3,
    val warningDelayMs: Long = 3_000L,
    val sirenVolume: Float = 1f,
    val unlockSteps: Int = 100,
    /** D1: false = siren keeps going after leaving Shorts until steps are done. */
    val stopSirenOnExit: Boolean = false,
    val emergencyDailyLimit: Int = 3,
    /** After an emergency unlock, detection skips the warning and goes straight to siren. */
    val strictWindowMs: Long = 30 * 60_000L,
    /** D8: daily free Shorts time. 0 = off (original zero-tolerance behavior). */
    val dailyAllowanceMs: Long = 0L,
)

/** Environment sampled by the controller at the moment an event is reduced. */
data class AlertEnv(
    val nowMs: Long,
    val inSleepWindow: Boolean,
    val inCall: Boolean,
    val emergencyUsedToday: Int,
    /** E6: StepPort.isAvailable(). false → never start a siren that cannot be walked off. */
    val stepsAvailable: Boolean = true,
    /** D8: EnvPort.allowanceLeftMs(); remaining free Shorts time today (0 when allowance is off or used up). */
    val allowanceLeftMs: Long = 0L,
)

sealed interface AlertState {
    data object Idle : AlertState
    data class Warning(val deadlineMs: Long) : AlertState
    data class Siren(val stepsRemaining: Int) : AlertState
    /** Sleep window: vibration + overlay only, no siren, no steps. */
    data object SleepAlert : AlertState
    /** D8: Shorts visible inside today's free time; no alert until [untilMs] (AllowanceElapsed). */
    data class Allowed(val untilMs: Long) : AlertState
}

data class AlertSnapshot(
    val state: AlertState = AlertState.Idle,
    /** Last known classifier result. */
    val shortsVisible: Boolean = false,
    /** True after an emergency/unavailable-sensor unlock while Shorts still visible; cleared on ShortsGone. */
    val rearmRequired: Boolean = false,
    val strictUntilMs: Long = 0L,
)

sealed interface AlertEvent {
    data object ShortsVisible : AlertEvent
    data object ShortsGone : AlertEvent
    data object WarningElapsed : AlertEvent
    data object Step : AlertEvent
    data object ScreenOff : AlertEvent
    data object CallStarted : AlertEvent
    data object EmergencyUnlock : AlertEvent
    /** StepPort.start() returned false (no sensor or no permission). */
    data object StepsUnavailable : AlertEvent
    /** D8: the timer scheduled by ScheduleAllowanceEnd fired (free time used up while watching). */
    data object AllowanceElapsed : AlertEvent
}

sealed interface OverlayModel {
    data class Warning(val seconds: Int) : OverlayModel
    data class Siren(val stepsRemaining: Int, val emergencyLeft: Int) : OverlayModel
    data object Sleep : OverlayModel
    /** E6: shown instead of a siren when steps can't be counted; presenter auto-hides after ~3 s. */
    data object StepsUnavailableHint : OverlayModel
    /** D8: entering free time; presenter auto-hides after ~3 s. [minutesLeft] = ceil(allowanceLeftMs / 60 000). */
    data class AllowanceInfo(val minutesLeft: Int) : OverlayModel
}

sealed interface AlertEffect {
    data class Vibrate(val count: Int) : AlertEffect
    data object CancelVibration : AlertEffect
    data class ShowOverlay(val model: OverlayModel) : AlertEffect
    data object HideOverlay : AlertEffect
    data class StartSiren(val volume: Float) : AlertEffect
    data object StopSiren : AlertEffect
    data object StartSteps : AlertEffect
    data object StopSteps : AlertEffect
    data class ScheduleWarning(val delayMs: Long) : AlertEffect
    data object CancelWarning : AlertEffect
    data class RecordEmergency(val atMs: Long) : AlertEffect
    data object EmergencyRejected : AlertEffect
    /** D8: schedule AllowanceElapsed. Shares the single TimerPort slot with ScheduleWarning. */
    data class ScheduleAllowanceEnd(val delayMs: Long) : AlertEffect
    data object CancelAllowanceEnd : AlertEffect
    /** Sound v1 (D15): a Step was walked during a Siren; the siren may change with progress (e.g. slow down). */
    data class UpdateSiren(val stepsRemaining: Int, val totalSteps: Int) : AlertEffect
    /** Sound v1 (D15): the steps were all walked; play the one-shot unlock sound (never on emergency / screen off / call). */
    data class PlayUnlockSound(val volume: Float) : AlertEffect
}

data class Transition(val snapshot: AlertSnapshot, val effects: List<AlertEffect>)

// ---- Ports: implemented by Android adapters (M04/M05/M06), consumed by AlertController (M07) ----
// All ports are called on the main thread only.

interface VibrationPort { fun pulse(count: Int); fun cancel() }

interface SirenPort {
    fun start(volume: Float)
    fun stop()
    /** D15: walking progress while the siren runs; default no-op keeps simple fakes valid. */
    fun progress(stepsRemaining: Int, totalSteps: Int) {}
    /** D15: one-shot unlock sound after the steps are walked; a later [start] or [stop] cuts it. Default no-op. */
    fun playUnlock(volume: Float) {}
}

interface OverlayPort {
    /** Show or update in place. [onEmergencyTap] is only wired for OverlayModel.Siren. */
    fun show(model: OverlayModel, onEmergencyTap: () -> Unit)
    fun hide()
}

interface StepPort {
    /** Sensor present and permission granted. Default true keeps simple fakes valid. */
    fun isAvailable(): Boolean = true
    /** @return false if the step detector sensor or ACTIVITY_RECOGNITION permission is missing. */
    fun start(onStep: () -> Unit): Boolean
    fun stop()
}

/** Single-slot timer: schedule() replaces any pending action. */
interface TimerPort { fun schedule(delayMs: Long, action: () -> Unit); fun cancel() }

interface EmergencyLogPort {
    fun usedToday(nowMs: Long): Int
    fun record(atMs: Long)
}

interface EnvPort {
    fun nowMs(): Long
    fun inSleepWindow(nowMs: Long): Boolean
    fun inCall(): Boolean
    /** D8: remaining free Shorts time today in ms (>= 0). Default 0 = allowance off, keeps simple fakes valid. */
    fun allowanceLeftMs(nowMs: Long): Long = 0L
}

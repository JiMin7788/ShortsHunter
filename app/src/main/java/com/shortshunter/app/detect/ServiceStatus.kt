package com.shortshunter.app.detect

import com.shortshunter.app.alert.AlertState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live alert status published by [ShortsHunterService] (same process) for the app UI (M16 §4, consumed by M17).
 * Main thread writes. Owned by M16; created by the Lead in wave 6 so M16 and M17 can work in parallel.
 */
object ServiceStatus {
    private val _alert = MutableStateFlow<AlertState>(AlertState.Idle)

    /** Current alert state; [AlertState.Idle] while the service is not connected. */
    val alert: StateFlow<AlertState> = _alert.asStateFlow()

    /** Called by the service after every reduced event and with Idle on teardown. */
    internal fun publish(state: AlertState) {
        _alert.value = state
    }
}

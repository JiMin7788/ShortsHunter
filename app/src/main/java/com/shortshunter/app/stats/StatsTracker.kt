package com.shortshunter.app.stats

import com.shortshunter.app.alert.AlertEvent
import com.shortshunter.app.alert.AlertSnapshot
import com.shortshunter.app.alert.AlertState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Turns reduced alert transitions into [StatsDelta]s (M13 recording rules, D10). Pure; main thread only; one
 * instance per service connection. Its only state is the start time of the open visible period.
 * Records counts and durations only: no package names, no screen content (P2).
 *
 * @param zone time zone used to date every delta; read on each call so zone changes apply from the next event.
 */
class StatsTracker(private val zone: () -> ZoneId = { ZoneId.systemDefault() }) {

    /** Start (epoch ms) of the open visible period; null while Shorts is not visible. */
    private var visibleSinceMs: Long? = null

    /**
     * Deltas caused by one reduced event ([prev] --[event]--> [next], reduced at [nowMs]). Counters go to the local
     * date of [nowMs]. Watch time is emitted when a visible period ends, split at local midnight.
     * Returns an empty list when the transition changes no statistic.
     */
    fun onTransition(prev: AlertSnapshot, event: AlertEvent, next: AlertSnapshot, nowMs: Long): List<StatsDelta> {
        val z = zone()
        val counters = StatsDelta(
            epochDay = epochDay(nowMs, z),
            sessions = flag(!prev.shortsVisible && next.shortsVisible),
            resisted = flag(
                prev.state is AlertState.Warning && event == AlertEvent.ShortsGone && next.state == AlertState.Idle,
            ),
            sirens = flag(enteredSiren(prev.state, event, next.state)),
            stepsWalked = flag(prev.state is AlertState.Siren && event == AlertEvent.Step),
            emergencyUnlocks = flag(
                prev.state is AlertState.Siren && event == AlertEvent.EmergencyUnlock && next.state == AlertState.Idle,
            ),
        )
        val out = ArrayList<StatsDelta>(2)
        if (counters != StatsDelta(counters.epochDay)) out += counters

        val since = visibleSinceMs
        if (since != null && !next.shortsVisible) {
            // ShortsGone, ScreenOff (or ShortsGone during a call) ends the visible period.
            out += split(since, nowMs, z)
            visibleSinceMs = null
        } else if (since == null && next.shortsVisible) {
            visibleSinceMs = nowMs
        }
        return out
    }

    /** Watch time of the still-open visible period that falls on today's local date (0 if none). */
    fun openSessionMs(nowMs: Long): Long {
        val since = visibleSinceMs ?: return 0L
        val z = zone()
        val todayStart = startOfDay(epochDay(nowMs, z), z)
        return maxOf(0L, nowMs - maxOf(since, todayStart))
    }

    /** Closes an open visible period at [nowMs] (service teardown); returns its watch deltas (empty if none open). */
    fun flush(nowMs: Long): List<StatsDelta> {
        val since = visibleSinceMs ?: return emptyList()
        visibleSinceMs = null
        return split(since, nowMs, zone())
    }

    /**
     * Watch-time checkpoint (M16 L3, called every 60 s while Shorts is visible): closes the open visible period at
     * [nowMs] (split at local midnight like [flush]) and reopens it at [nowMs], so a process death loses at most the
     * time since the last checkpoint. No-op (empty) if no period is open.
     */
    fun checkpoint(nowMs: Long): List<StatsDelta> {
        val since = visibleSinceMs ?: return emptyList()
        visibleSinceMs = nowMs
        return split(since, nowMs, zone())
    }

    /**
     * Siren entered: from any other state, or a new siren started in the same transition that walked off the
     * previous one (D3 re-detect in strict mode or with `warningDelayMs = 0` goes Siren → Siren). A Step can only
     * lower the remaining count, so a count that did not go down is a new siren.
     */
    private fun enteredSiren(prev: AlertState, event: AlertEvent, next: AlertState): Boolean = when {
        next !is AlertState.Siren -> false
        prev !is AlertState.Siren -> true
        else -> event == AlertEvent.Step && next.stepsRemaining >= prev.stepsRemaining
    }

    /** One `watchMs` delta per local date touched by [startMs, endMs); empty if the clock went backwards. */
    private fun split(startMs: Long, endMs: Long, z: ZoneId): List<StatsDelta> {
        val out = ArrayList<StatsDelta>(1)
        var day = epochDay(startMs, z)
        var segStart = startMs
        while (segStart < endMs) {
            val segEnd = minOf(endMs, startOfDay(day + 1, z))
            out += StatsDelta(day, watchMs = segEnd - segStart)
            segStart = segEnd
            day++
        }
        return out
    }

    private fun flag(b: Boolean): Int = if (b) 1 else 0

    private fun epochDay(ms: Long, z: ZoneId): Long = Instant.ofEpochMilli(ms).atZone(z).toLocalDate().toEpochDay()

    private fun startOfDay(epochDay: Long, z: ZoneId): Long =
        LocalDate.ofEpochDay(epochDay).atStartOfDay(z).toInstant().toEpochMilli()
}

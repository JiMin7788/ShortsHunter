package com.shortshunter.app.detect

import com.shortshunter.app.alert.AlertSnapshot

/** Persists the time a re-arm started (FZ5). Synchronous, app-private, excluded from backup (P1); no content (P2). */
interface RearmStore {
    /** Time (epoch ms) the persisted re-arm started, or null if none. */
    fun load(): Long?
    fun save(atMs: Long)
    fun clear()
}

/**
 * Keeps `rearmRequired` across a service reconnect (FINAL_V1 A2 issue 3, Lead decision (a); pure tier, main thread).
 * Without it, a fresh controller plus the strict-window seed (A11) and the first post-connect classification (L-R4)
 * would turn the very Short an emergency unlock released into a strict siren (and drop the E6 re-arm).
 *
 * - [onTransition] (from the controller's observer): saves the time when `rearmRequired` turns true, clears it when it
 *   turns false. The service stops calling it before its teardown `shutdown()`, whose ScreenOff is not a real screen
 *   off and must not clear the flag.
 * - [onFirstClassification] (from [VisibilityTracker], once per connection): if the first classification shows Shorts,
 *   [seed] re-applies the re-arm to the controller right before that ShortsVisible is dispatched (it stays Idle, no
 *   effects); in every other case, or when [seed] refuses (outside the window), the persisted flag is dropped. So
 *   `rearmRequired => shortsVisible` keeps holding.
 *
 * @param seed `AlertController.seedRearm`
 */
class RearmPersistence(
    private val store: RearmStore,
    private val seed: (rearmAtMs: Long) -> Boolean,
) {
    /** Controller observer: one call per reduced event. */
    fun onTransition(prev: AlertSnapshot, next: AlertSnapshot, nowMs: Long) {
        if (!prev.rearmRequired && next.rearmRequired) store.save(nowMs)
        else if (prev.rearmRequired && !next.rearmRequired) store.clear()
    }

    /** First classification after connect; [shortsVisible] = it is about to dispatch ShortsVisible. */
    fun onFirstClassification(shortsVisible: Boolean) {
        val at = store.load() ?: return
        if (!(shortsVisible && seed(at))) store.clear()
    }
}

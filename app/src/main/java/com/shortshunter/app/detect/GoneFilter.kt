package com.shortshunter.app.detect

/** What the service does with a `TYPE_WINDOW_STATE_CHANGED` from a non-target (or toggled-off) package. */
enum class ForeignWindowDecision {
    /** Never means "left Shorts" (system UI, keyboard, our own overlay windows). */
    IGNORE,

    /** Left Shorts for sure (our MainActivity opened): emit ShortsGone now. */
    GONE_NOW,

    /**
     * Maybe left Shorts (another app's window, possibly floating): re-check the active window now and once more after
     * the throttle, in case the root had not switched yet.
     */
    RECHECK,
}

/** Outcome of an active-window classification (immediate re-check or throttled). */
sealed interface RootDecision {
    /** An enabled target is in front: run the classifier for [pkg]. */
    data class Classify(val pkg: String) : RootDecision

    /** Shorts is no longer in front: emit ShortsGone. */
    data object Gone : RootDecision

    /** No information: keep the last emitted result. */
    data object Keep : RootDecision
}

/**
 * Decides when a window change means "left Shorts" (M16 §3, F1; pure tier). MVP emitted ShortsGone on any non-target
 * window-state change, so floating windows of other apps (chat heads, edge panels) cancelled a warning while Shorts
 * stayed in front. Now another app's window change only triggers a re-check of the active window; the §6.4
 * exemptions (system UI, current keyboard, own overlay windows) are kept and opening our MainActivity still counts.
 */
object GoneFilter {
    /** Notification shade, quick settings and other system UI windows. */
    const val SYSTEM_UI = "com.android.systemui"

    /**
     * Non-target window-state change from [pkg] with event class [className]. [imePackage] is the current default
     * keyboard's package, or null when unknown (then no package matches it).
     */
    fun onForeignWindowChange(
        pkg: String,
        className: String?,
        ownPackage: String,
        mainActivityClass: String,
        imePackage: String?,
    ): ForeignWindowDecision = when {
        pkg == SYSTEM_UI || pkg == imePackage -> ForeignWindowDecision.IGNORE
        pkg == ownPackage ->
            if (className == mainActivityClass) ForeignWindowDecision.GONE_NOW else ForeignWindowDecision.IGNORE
        else -> ForeignWindowDecision.RECHECK
    }

    /**
     * Decision for an active-window classification (the immediate re-check or the throttled one). [rootPkg] is the
     * package of `rootInActiveWindow` (null if there is no root or it has no package); [goneCheckPending] is true while
     * a foreign window change's re-check is unanswered.
     */
    fun onActiveRoot(
        rootPkg: String?,
        enabledTargets: Set<String>,
        ownPackage: String,
        imePackage: String?,
        goneCheckPending: Boolean,
    ): RootDecision = when {
        rootPkg == null -> if (goneCheckPending) RootDecision.Gone else RootDecision.Keep
        rootPkg == SYSTEM_UI || rootPkg == ownPackage || rootPkg == imePackage -> RootDecision.Keep
        rootPkg in enabledTargets -> RootDecision.Classify(rootPkg)
        else -> RootDecision.Gone
    }

    /**
     * Lead decision L2: while Shorts is not visible ([shortsVisible] = last emitted result) a RECHECK can change
     * nothing (there is no warning to cancel and the target's own events already classify), so it becomes IGNORE: no
     * flag, no immediate check, no follow-up. Other decisions are returned unchanged.
     */
    fun forVisibility(decision: ForeignWindowDecision, shortsVisible: Boolean): ForeignWindowDecision =
        if (decision == ForeignWindowDecision.RECHECK && !shortsVisible) ForeignWindowDecision.IGNORE else decision

    /**
     * `goneCheckPending` after a foreign window change decided [decision]: RECHECK sets it (the service then classifies
     * at once and schedules the throttled follow-up), GONE_NOW clears it (pending work is cancelled), IGNORE keeps it.
     */
    fun pendingAfter(decision: ForeignWindowDecision, goneCheckPending: Boolean): Boolean = when (decision) {
        ForeignWindowDecision.IGNORE -> goneCheckPending
        ForeignWindowDecision.GONE_NOW -> false
        ForeignWindowDecision.RECHECK -> true
    }

    /**
     * `goneCheckPending` after a classification decided [decision] (Lead decision L1). The [immediate] RECHECK
     * classification clears it only on Gone: a Classify may still see the old window, so the 300 ms follow-up must
     * still be able to turn a null root into Gone. The throttled follow-up (any throttled classification) always
     * answers the re-check and clears it.
     */
    fun pendingAfter(decision: RootDecision, goneCheckPending: Boolean, immediate: Boolean): Boolean =
        immediate && goneCheckPending && decision != RootDecision.Gone
}

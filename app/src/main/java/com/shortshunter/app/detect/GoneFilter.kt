package com.shortshunter.app.detect

/** What the service does with a `TYPE_WINDOW_STATE_CHANGED` from a non-target (or toggled-off) package. */
enum class ForeignWindowDecision {
    /** Never means "left Shorts" (system UI, keyboard, our own overlay windows). */
    IGNORE,

    /** Left Shorts for sure (our MainActivity opened): emit ShortsGone now. */
    GONE_NOW,

    /** Maybe left Shorts (another app's window, possibly floating): re-check the active window, throttled. */
    RECHECK,
}

/** Outcome of the throttled active-window classification. */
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
     * Decision for the throttled active-window classification. [rootPkg] is the package of `rootInActiveWindow`
     * (null if there is no root or it has no package); [goneCheckPending] is true when a foreign window change asked
     * for this re-check.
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
}

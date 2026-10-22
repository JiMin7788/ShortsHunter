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
 * One on-screen window from `AccessibilityService.getWindows()` (FIX2 L-R3). P2: only the window type, the package
 * and the PiP flag of other apps' windows are looked at; content is read only through
 * [GoneFilter.onWindows]'s `inspect` for enabled target windows.
 */
data class WindowSnapshot(
    /** Package of an application window's root; null for other window types or when unknown. */
    val pkg: String?,
    /** `AccessibilityWindowInfo.TYPE_APPLICATION` (activities, their dialogs, toasts). */
    val isApplication: Boolean,
    /** `AccessibilityWindowInfo.isInPictureInPictureMode`. */
    val inPictureInPicture: Boolean,
)

/** What reading one enabled target window's root found (FIX2 L-R2/L-R3). */
data class TargetWindow(
    /** The window's root classifies as short-form ([ShortFormClassifier]). */
    val shortForm: Boolean,
    /** The window is smaller than the screen in both directions ([GoneFilter.isDialogLike]): a dialog, not a screen. */
    val dialogLike: Boolean,
)

/** Outcome of one classification of what is on screen (window list, or the active root as fallback). */
sealed interface ScreenDecision {
    /** No information: keep the last emitted result. */
    data object Keep : ScreenDecision

    /** Shorts is no longer in front (another app is): emit ShortsGone. */
    data object Gone : ScreenDecision

    /**
     * An enabled target is in front and was classified: emit [shortsVisible]. [shortsPkg] is the package of the window
     * that classified as short-form (set only with [shortsVisible] = true; FIX6 L-P3: only a PiP window of that
     * package keeps the last result later).
     */
    data class Classified(val shortsVisible: Boolean, val shortsPkg: String? = null) : ScreenDecision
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
     * FIX2 L-R3 (+ L-R2, FIX6 L-P1/L-P3): what the on-screen [windows] (top first, non-empty; an empty list falls
     * back to [onActiveRoot]) say about Shorts. [inspect] reads one window's root and is called only for candidates, i.e.
     * application windows of an [enabledTargets] package, picture-in-picture included (P2: still only enabled target
     * windows), in list order until one classifies:
     * 1. a candidate whose root classifies → `Classified(true, its package)` (also with a same-app dialog or another
     *    app's floating window on top, as long as the Shorts window is still reported, and for a Short in a PiP
     *    window: L-P1);
     * 2. a full-size candidate that does not classify (e.g. YouTube home) → `Classified(false)`;
     * 3. a PiP candidate of package [shortsPkg] (the window that last classified as Shorts) that does not classify →
     *    [ScreenDecision.Keep] (L-P1: the app may hide the Shorts UI in PiP, so a Short moved to PiP stays Shorts and
     *    a long video in PiP stays not-Shorts; its size is not looked at);
     * 4. an application window of another app (launcher, other app, toggled-off target, PiP of a toggled-off target,
     *    or a non-classifying PiP candidate of any other package than [shortsPkg], L-P3: a long video in PiP never
     *    keeps another app's Reels alive) → [ScreenDecision.Gone]; a PiP window that disappeared from the list is not
     *    listed, so closing it is leaving;
     * 5. only dialog-like candidates left → [ScreenDecision.Keep] (L-R2: a same-app modal dialog hides the Shorts
     *    window behind it from the window list; that is not leaving);
     * 6. nothing informative → Keep; Gone only if a re-check is pending and an application window with an
     *    unreadable package is listed (the transient app switch Lead decision L1 was written for, like a null root
     *    in [onActiveRoot]). A list of only system / keyboard / overlay windows or SYSTEM_UI / own / keyboard app
     *    windows (expanded shade, power menu) stays Keep, so the shade never cancels (§6.4).
     *
     * A target window that classifies counts as watching whatever its size or mode (freeform / pop-up view and
     * picture-in-picture included: L-P1 replaces FIX2 L-R1). [shortsPkg] is null while Shorts is not visible (or its
     * package is unknown): then no PiP window keeps.
     */
    fun onWindows(
        windows: List<WindowSnapshot>,
        enabledTargets: Set<String>,
        ownPackage: String,
        imePackage: String?,
        goneCheckPending: Boolean,
        shortsPkg: String?,
        inspect: (index: Int) -> TargetWindow,
    ): ScreenDecision {
        var fullSizeTarget = false
        var pipTarget = false
        var dialogTarget = false
        var otherApp = false
        var unknownApp = false
        windows.forEachIndexed { i, w ->
            val pkg = w.pkg
            if (!w.isApplication) return@forEachIndexed
            if (pkg == null) {
                unknownApp = true
                return@forEachIndexed
            }
            if (pkg in enabledTargets) {
                val t = inspect(i)
                when {
                    t.shortForm -> return ScreenDecision.Classified(true, pkg)
                    // L-P1: the Short moved to PiP keeps the last result (dialogLike ignored); L-P3: any other
                    // target's PiP that does not classify counts as another app.
                    w.inPictureInPicture -> if (pkg == shortsPkg) pipTarget = true else otherApp = true
                    t.dialogLike -> dialogTarget = true
                    else -> fullSizeTarget = true
                }
            } else if (pkg != SYSTEM_UI && pkg != ownPackage && pkg != imePackage) {
                otherApp = true
            }
        }
        return when {
            fullSizeTarget -> ScreenDecision.Classified(false)
            pipTarget -> ScreenDecision.Keep
            otherApp -> ScreenDecision.Gone
            dialogTarget -> ScreenDecision.Keep
            goneCheckPending && unknownApp -> ScreenDecision.Gone
            else -> ScreenDecision.Keep
        }
    }

    /**
     * The fallback decision of [onActiveRoot] as a [ScreenDecision]; [isShortForm] classifies the active root (a Short
     * carries its package, L-P3).
     */
    fun fromActiveRoot(decision: RootDecision, isShortForm: (pkg: String) -> Boolean): ScreenDecision =
        when (decision) {
            RootDecision.Keep -> ScreenDecision.Keep
            RootDecision.Gone -> ScreenDecision.Gone
            is RootDecision.Classify ->
                if (isShortForm(decision.pkg)) ScreenDecision.Classified(true, decision.pkg)
                else ScreenDecision.Classified(false)
        }

    /**
     * FIX2 L-R2: a [window] narrower and shorter than [DIALOG_MAX_FRACTION] of the [screen] is a dialog, not a
     * screen. Split-screen halves span the full width (portrait) or height (landscape), so they are never dialog-like.
     * An unknown screen size (<= 0) makes nothing dialog-like.
     */
    fun isDialogLike(window: Box, screen: Box): Boolean =
        screen.width > 0 && screen.height > 0 &&
            window.width < DIALOG_MAX_FRACTION * screen.width && window.height < DIALOG_MAX_FRACTION * screen.height

    /** See [isDialogLike]. */
    const val DIALOG_MAX_FRACTION = 0.9f

    /**
     * `goneCheckPending` after a classification decided [decision] (Lead decision L1). The [immediate] RECHECK
     * classification clears it only on Gone: a classification may still see the old window, so the 300 ms follow-up
     * must still be able to turn "nothing informative" (null root) into Gone. The throttled follow-up (any throttled
     * classification) always answers the re-check and clears it.
     */
    fun pendingAfter(decision: ScreenDecision, goneCheckPending: Boolean, immediate: Boolean): Boolean =
        immediate && goneCheckPending && decision != ScreenDecision.Gone
}

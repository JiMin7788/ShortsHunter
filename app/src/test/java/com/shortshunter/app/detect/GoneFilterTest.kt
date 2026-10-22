package com.shortshunter.app.detect

import org.junit.Assert.assertEquals
import org.junit.Test

class GoneFilterTest {

    private val own = "com.shortshunter.app"
    private val main = "com.shortshunter.app.MainActivity"
    private val ime = "com.samsung.android.honeyboard"
    private val youtube = TargetApps.YOUTUBE
    private val instagram = TargetApps.INSTAGRAM
    private val launcher = "com.sec.android.app.launcher"
    private val messenger = "com.facebook.orca"
    private val targets = setOf(youtube, instagram)

    private fun foreign(pkg: String, className: String?, imePackage: String? = ime) =
        GoneFilter.onForeignWindowChange(pkg, className, own, main, imePackage)

    private fun root(rootPkg: String?, pending: Boolean, imePackage: String? = ime, enabled: Set<String> = targets) =
        GoneFilter.onActiveRoot(rootPkg, enabled, own, imePackage, pending)

    /** The active-root fallback as a [ScreenDecision] (the classifier is irrelevant for the re-check flag). */
    private fun screen(d: RootDecision): ScreenDecision = GoneFilter.fromActiveRoot(d) { true }

    @Test
    fun systemUiConstant() {
        assertEquals("com.android.systemui", GoneFilter.SYSTEM_UI)
    }

    // ---- onForeignWindowChange ----

    @Test
    fun foreign_systemUi_isIgnored_withAnyClassAndWithOrWithoutIme() {
        for (cls in listOf("com.android.systemui.statusbar.phone.NotificationShadeWindowView", main, null)) {
            assertEquals(ForeignWindowDecision.IGNORE, foreign(GoneFilter.SYSTEM_UI, cls))
            assertEquals(ForeignWindowDecision.IGNORE, foreign(GoneFilter.SYSTEM_UI, cls, imePackage = null))
        }
    }

    @Test
    fun foreign_currentKeyboard_isIgnored() {
        assertEquals(ForeignWindowDecision.IGNORE, foreign(ime, "android.inputmethodservice.SoftInputWindow"))
        assertEquals(ForeignWindowDecision.IGNORE, foreign(ime, null))
    }

    @Test
    fun foreign_keyboardWhenImeUnknown_isRechecked() {
        // Null IME (unset / unreadable) matches no package: the keyboard is treated like any other app, which
        // only re-checks the active window instead of emitting Gone (MVP emitted Gone here).
        assertEquals(
            ForeignWindowDecision.RECHECK,
            foreign(ime, "android.inputmethodservice.SoftInputWindow", imePackage = null),
        )
    }

    @Test
    fun foreign_ownMainActivity_isGoneNow() {
        assertEquals(ForeignWindowDecision.GONE_NOW, foreign(own, main))
        assertEquals(ForeignWindowDecision.GONE_NOW, foreign(own, main, imePackage = null))
    }

    @Test
    fun foreign_ownOverlayOrOtherClass_isIgnored() {
        assertEquals(ForeignWindowDecision.IGNORE, foreign(own, "android.widget.FrameLayout")) // overlay window
        assertEquals(ForeignWindowDecision.IGNORE, foreign(own, "android.app.Dialog"))
        assertEquals(ForeignWindowDecision.IGNORE, foreign(own, null))
        assertEquals(ForeignWindowDecision.IGNORE, foreign(own, "MainActivity")) // simple name is not the class
    }

    @Test
    fun foreign_mainActivityClassFromAnotherPackage_isRechecked() {
        assertEquals(ForeignWindowDecision.RECHECK, foreign(launcher, main))
    }

    @Test
    fun foreign_otherApps_areRechecked() {
        assertEquals(ForeignWindowDecision.RECHECK, foreign(launcher, "com.android.launcher3.Launcher"))
        assertEquals(ForeignWindowDecision.RECHECK, foreign(messenger, "com.facebook.messaging.chatheads.ChatHead"))
        assertEquals(ForeignWindowDecision.RECHECK, foreign(messenger, null, imePackage = null))
        // A toggled-off target reaches this path too (it is not in the enabled set): re-check, never Gone at once.
        assertEquals(
            ForeignWindowDecision.RECHECK,
            foreign(youtube, "com.google.android.apps.youtube.app.WatchWhileActivity"),
        )
    }

    // ---- onActiveRoot ----

    @Test
    fun root_null_isGoneOnlyWhenACheckIsPending() {
        assertEquals(RootDecision.Gone, root(null, pending = true))
        assertEquals(RootDecision.Keep, root(null, pending = false))
        assertEquals(RootDecision.Gone, root(null, pending = true, imePackage = null))
        assertEquals(RootDecision.Keep, root(null, pending = false, imePackage = null))
    }

    @Test
    fun root_systemUiOwnPackageAndKeyboard_areKept_pendingOrNot() {
        for (pending in listOf(true, false)) {
            assertEquals(RootDecision.Keep, root(GoneFilter.SYSTEM_UI, pending))
            assertEquals(RootDecision.Keep, root(own, pending))
            assertEquals(RootDecision.Keep, root(ime, pending))
        }
    }

    @Test
    fun root_keyboardWhenImeUnknown_isGone() {
        assertEquals(RootDecision.Gone, root(ime, pending = true, imePackage = null))
        assertEquals(RootDecision.Gone, root(ime, pending = false, imePackage = null))
    }

    @Test
    fun root_enabledTarget_isClassified_pendingOrNot() {
        for (pending in listOf(true, false)) {
            assertEquals(RootDecision.Classify(youtube), root(youtube, pending))
            assertEquals(RootDecision.Classify(instagram), root(instagram, pending))
        }
        for (tiktok in TargetApps.TIKTOK) {
            assertEquals(RootDecision.Classify(tiktok), root(tiktok, pending = true, enabled = TargetApps.TIKTOK))
        }
    }

    @Test
    fun root_disabledTarget_isGone() {
        assertEquals(RootDecision.Gone, root(youtube, pending = false, enabled = setOf(instagram)))
        assertEquals(RootDecision.Gone, root(youtube, pending = true, enabled = emptySet()))
    }

    @Test
    fun root_otherApp_isGone_pendingOrNot() {
        for (pending in listOf(true, false)) {
            assertEquals(RootDecision.Gone, root(launcher, pending))
            assertEquals(RootDecision.Gone, root(messenger, pending))
            assertEquals(RootDecision.Gone, root(messenger, pending, imePackage = null))
        }
    }

    @Test
    fun floatingWindowOverShorts_recheckThenTargetStillInFront_isClassifiedNotGone() {
        // F1: a chat head's window event re-checks; the active root is still YouTube -> classify (no false Gone).
        assertEquals(ForeignWindowDecision.RECHECK, foreign(messenger, "com.facebook.messaging.chatheads.ChatHead"))
        assertEquals(RootDecision.Classify(youtube), root(youtube, pending = true))
        // Going home: the re-check sees the launcher in front -> Gone.
        assertEquals(ForeignWindowDecision.RECHECK, foreign(launcher, "com.android.launcher3.Launcher"))
        assertEquals(RootDecision.Gone, root(launcher, pending = true))
    }

    // ---- forVisibility (Lead decision L2) ----

    @Test
    fun forVisibility_recheckOnlyWhileShortsVisible_otherDecisionsUnchanged() {
        assertEquals(ForeignWindowDecision.IGNORE, GoneFilter.forVisibility(ForeignWindowDecision.RECHECK, false))
        assertEquals(ForeignWindowDecision.RECHECK, GoneFilter.forVisibility(ForeignWindowDecision.RECHECK, true))
        for (visible in listOf(true, false)) {
            val goneNow = GoneFilter.forVisibility(ForeignWindowDecision.GONE_NOW, visible)
            assertEquals(ForeignWindowDecision.GONE_NOW, goneNow)
            assertEquals(ForeignWindowDecision.IGNORE, GoneFilter.forVisibility(ForeignWindowDecision.IGNORE, visible))
        }
        // Not visible: the gated decision sets no flag, so no immediate check and no follow-up are needed.
        val gated = GoneFilter.forVisibility(foreign(launcher, "com.android.launcher3.Launcher"), false)
        assertEquals(false, GoneFilter.pendingAfter(gated, false))
    }

    // ---- pendingAfter (Lead decisions Q1 + L1: immediate re-check + throttled follow-up) ----

    @Test
    fun pendingAfterForeign_recheckSets_goneNowClears_ignoreKeeps() {
        for (pending in listOf(true, false)) {
            assertEquals(true, GoneFilter.pendingAfter(ForeignWindowDecision.RECHECK, pending))
            assertEquals(false, GoneFilter.pendingAfter(ForeignWindowDecision.GONE_NOW, pending))
            assertEquals(pending, GoneFilter.pendingAfter(ForeignWindowDecision.IGNORE, pending))
        }
    }

    @Test
    fun pendingAfterClassification_immediate_clearsOnlyOnGone() {
        for (pending in listOf(true, false)) {
            assertEquals(pending, GoneFilter.pendingAfter(ScreenDecision.Keep, pending, immediate = true))
            for (visible in listOf(true, false)) {
                val classified = ScreenDecision.Classified(visible)
                assertEquals(pending, GoneFilter.pendingAfter(classified, pending, immediate = true))
            }
            assertEquals(false, GoneFilter.pendingAfter(ScreenDecision.Gone, pending, immediate = true))
        }
    }

    @Test
    fun pendingAfterClassification_followUp_alwaysClears() {
        val all = listOf(ScreenDecision.Keep, ScreenDecision.Gone, ScreenDecision.Classified(true))
        for (pending in listOf(true, false)) {
            for (d in all + ScreenDecision.Classified(false)) {
                assertEquals(false, GoneFilter.pendingAfter(d, pending, immediate = false))
            }
        }
    }

    @Test
    fun fromActiveRoot_mapsDecisions_classifiesOnlyTheTargetRoot() {
        val asked = ArrayList<String>()
        val classifier = { pkg: String -> asked += pkg; pkg == youtube }
        assertEquals(ScreenDecision.Keep, GoneFilter.fromActiveRoot(RootDecision.Keep, classifier))
        assertEquals(ScreenDecision.Gone, GoneFilter.fromActiveRoot(RootDecision.Gone, classifier))
        assertEquals(
            ScreenDecision.Classified(true, youtube),
            GoneFilter.fromActiveRoot(RootDecision.Classify(youtube), classifier),
        )
        assertEquals(
            ScreenDecision.Classified(false),
            GoneFilter.fromActiveRoot(RootDecision.Classify(instagram), classifier),
        )
        assertEquals(listOf(youtube, instagram), asked)
    }

    /**
     * The service's sequence for one RECHECK while Shorts is visible: flag set, immediate classification, then the
     * throttled follow-up. Returns both decisions and the flag left afterwards.
     */
    private fun recheckSequence(immediateRoot: String?, followUpRoot: String?): Pair<List<RootDecision>, Boolean> {
        var pending = GoneFilter.pendingAfter(GoneFilter.forVisibility(ForeignWindowDecision.RECHECK, true), false)
        val out = ArrayList<RootDecision>()
        for ((rootPkg, immediate) in listOf(immediateRoot to true, followUpRoot to false)) {
            val d = root(rootPkg, pending)
            pending = GoneFilter.pendingAfter(screen(d), pending, immediate)
            out += d
        }
        return out to pending
    }

    @Test
    fun recheck_leavingToAnotherApp_isGoneAtTheImmediateCheck() {
        // Root already switched: Gone without waiting for the throttle (no siren from a late WarningElapsed).
        assertEquals(listOf(RootDecision.Gone, RootDecision.Gone) to false, recheckSequence(launcher, launcher))
    }

    @Test
    fun recheck_immediateSeesOldTargetRoot_flagKept_followUpNullRoot_isGone() {
        // L1: the window had not switched yet, so the immediate check classifies the old target and keeps the flag...
        val afterImmediate = GoneFilter.pendingAfter(screen(root(youtube, pending = true)), true, immediate = true)
        assertEquals(true, afterImmediate)
        // ...and a transient null root on the follow-up means Gone (lenient; also for a chat head with a null root).
        assertEquals(listOf(RootDecision.Classify(youtube), RootDecision.Gone) to false, recheckSequence(youtube, null))
        // Old target root at the immediate check, the new app on the follow-up: Gone as well.
        assertEquals(
            listOf(RootDecision.Classify(youtube), RootDecision.Gone) to false,
            recheckSequence(youtube, launcher),
        )
    }

    @Test
    fun recheck_immediateKeep_followUpNullRoot_isGone() {
        assertEquals(listOf(RootDecision.Keep, RootDecision.Gone) to false, recheckSequence(GoneFilter.SYSTEM_UI, null))
    }

    @Test
    fun recheck_chatHeadOverShorts_targetStillInFront_isNotGone_followUpClearsTheFlag() {
        assertEquals(
            listOf(RootDecision.Classify(youtube), RootDecision.Classify(youtube)) to false,
            recheckSequence(youtube, youtube),
        )
        // The follow-up answers the re-check even with Keep: no stale flag for a later null root.
        assertEquals(listOf(RootDecision.Keep, RootDecision.Keep) to false, recheckSequence(ime, GoneFilter.SYSTEM_UI))
    }

    // ==== FIX2 L-R3: classification over the on-screen windows ====

    private fun app(pkg: String?, pip: Boolean = false) =
        WindowSnapshot(pkg, isApplication = true, inPictureInPicture = pip)
    private fun system() = WindowSnapshot(null, isApplication = false, inPictureInPicture = false)
    private val statusBar = system() // non-application windows carry no package (not read, P2)
    private val navBar = system()
    private val ourOverlay = system() // TYPE_ACCESSIBILITY_OVERLAY
    private val chatHead = system() // TYPE_APPLICATION_OVERLAY is TYPE_SYSTEM for accessibility
    private val divider = system()

    private val shorts = TargetWindow(shortForm = true, dialogLike = false)
    private val notShorts = TargetWindow(shortForm = false, dialogLike = false)
    private val dialog = TargetWindow(shortForm = false, dialogLike = true)

    /** Indices passed to inspect, in call order. */
    private val inspected = ArrayList<Int>()

    private fun windows(
        list: List<WindowSnapshot>,
        targetWindows: Map<Int, TargetWindow>,
        pending: Boolean = false,
        enabled: Set<String> = targets,
        shortsPkg: String? = null,
    ): ScreenDecision = GoneFilter.onWindows(list, enabled, own, ime, pending, shortsPkg) { i ->
        inspected += i
        targetWindows[i] ?: throw AssertionError("window $i must not be inspected (P2)")
    }

    @Test
    fun windows_fullScreenShorts_isVisible() {
        val list = listOf(ourOverlay, statusBar, app(youtube), navBar)
        assertEquals(ScreenDecision.Classified(true, youtube), windows(list, mapOf(2 to shorts)))
        assertEquals(listOf(2), inspected)
    }

    @Test
    fun windows_targetScreenWithoutShorts_isClassifiedNotVisible() {
        // YouTube home feed / watch page: a full-size target window that does not classify.
        val list = listOf(statusBar, app(youtube), navBar)
        assertEquals(ScreenDecision.Classified(false), windows(list, mapOf(1 to notShorts)))
    }

    // ---- FIX6 L-P1: a target window in picture-in-picture is still watched content ----

    /** A small PiP player window (dialog-sized: its dialogLike is ignored, L-P1). */
    private val pipNotShorts = TargetWindow(shortForm = false, dialogLike = true)

    /** [list] with window [pipIndex] a PiP window that does not classify; [shortsPkg] last classified as Shorts. */
    private fun pipNotClassifying(list: List<WindowSnapshot>, pipIndex: Int, pending: Boolean, shortsPkg: String?) =
        windows(list, mapOf(pipIndex to pipNotShorts), pending, shortsPkg = shortsPkg)

    @Test
    fun windows_pipShortsThatClassifiesOverLauncher_isVisible_LP1() {
        val list = listOf(ourOverlay, app(youtube, pip = true), statusBar, app(launcher), navBar)
        val pipShorts = TargetWindow(shortForm = true, dialogLike = true)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Classified(true, youtube), windows(list, mapOf(1 to pipShorts), pending))
        }
        assertEquals(listOf(1, 1), inspected) // the PiP window is a candidate (enabled target, P2)
    }

    @Test
    fun windows_pipOfTheShortsPackageThatDoesNotClassify_overLauncherOrAnotherAppOrAlone_keepsTheLastResult_LP1() {
        // The YouTube Short that moved to PiP (Shorts UI hidden): YouTube is the package that last classified.
        val overLauncher = listOf(ourOverlay, app(youtube, pip = true), statusBar, app(launcher), navBar)
        val overAnotherApp = listOf(app(youtube, pip = true), app(messenger))
        val alone = listOf(app(youtube, pip = true), statusBar)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Keep, pipNotClassifying(overLauncher, 1, pending, shortsPkg = youtube))
            assertEquals(ScreenDecision.Keep, pipNotClassifying(overAnotherApp, 0, pending, shortsPkg = youtube))
            assertEquals(ScreenDecision.Keep, pipNotClassifying(alone, 0, pending, shortsPkg = youtube))
        }
        // A full-size-looking PiP report (dialogLike false) is still only a PiP window: Keep, not Classified(false).
        val fullSizePip = TargetWindow(shortForm = false, dialogLike = false)
        assertEquals(ScreenDecision.Keep, windows(overAnotherApp, mapOf(0 to fullSizePip), shortsPkg = youtube))
    }

    @Test
    fun windows_pipOfAnotherPackageThatDoesNotClassify_countsAsAnotherApp_LP3() {
        // Reviewer case: a long YouTube video in PiP, Instagram Reels full screen -> HOME. Instagram was the Shorts
        // package, so the YouTube PiP must not keep Reels alive (no false siren without short-form on screen).
        val overLauncher = listOf(app(youtube, pip = true), statusBar, app(launcher), navBar)
        val alone = listOf(app(youtube, pip = true), statusBar)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Gone, pipNotClassifying(overLauncher, 0, pending, shortsPkg = instagram))
            assertEquals(ScreenDecision.Gone, pipNotClassifying(alone, 0, pending, shortsPkg = instagram))
            // Shorts not visible / package unknown (null): no PiP window keeps.
            assertEquals(ScreenDecision.Gone, pipNotClassifying(overLauncher, 0, pending, shortsPkg = null))
        }
        // Still inspected (enabled target): a PiP of another package that does classify is Shorts.
        val pipShorts = TargetWindow(shortForm = true, dialogLike = true)
        val decision = windows(overLauncher, mapOf(0 to pipShorts), shortsPkg = instagram)
        assertEquals(ScreenDecision.Classified(true, youtube), decision)
    }

    @Test
    fun windows_pipClosed_onlyTheLauncherLeft_isGone_LP1() {
        val list = listOf(ourOverlay, statusBar, app(launcher), navBar)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Gone, windows(list, emptyMap(), pending))
        }
        assertEquals(emptyList<Int>(), inspected)
    }

    @Test
    fun windows_pipOfOneTargetNotClassifying_fullScreenNonShortsOfAnother_isNotVisible_LP1() {
        // YouTube PiP (Shorts UI hidden) over Instagram's feed: the full-size target decides.
        val list = listOf(app(youtube, pip = true), app(instagram))
        for (shortsPkg in listOf(null, youtube)) {
            val decision = windows(list, mapOf(0 to pipNotShorts, 1 to notShorts), shortsPkg = shortsPkg)
            assertEquals(ScreenDecision.Classified(false), decision)
        }
        assertEquals(listOf(0, 1, 0, 1), inspected)
    }

    @Test
    fun windows_toggledOffTargetInPip_overLauncher_isGone_notInspected_LP1() {
        val list = listOf(app(youtube, pip = true), app(launcher))
        for (shortsPkg in listOf(null, youtube)) {
            val decision = windows(list, emptyMap(), enabled = setOf(instagram), shortsPkg = shortsPkg)
            assertEquals(ScreenDecision.Gone, decision)
        }
        assertEquals(emptyList<Int>(), inspected)
    }

    @Test
    fun windows_pipOfOneTarget_fullScreenShortsOfAnother_isVisible() {
        val list = listOf(app(youtube, pip = true), app(instagram))
        val decision = windows(list, mapOf(0 to pipNotShorts, 1 to shorts), shortsPkg = youtube)
        assertEquals(ScreenDecision.Classified(true, instagram), decision)
        assertEquals(listOf(0, 1), inspected)
    }

    @Test
    fun windows_sameAppModalDialogOverShorts_onlyTheDialogReported_keepsTheLastResult_LR2() {
        // getWindows() reports only a modal dialog, not the Shorts window behind it (B3: account picker).
        val list = listOf(ourOverlay, statusBar, app(youtube), navBar)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Keep, windows(list, mapOf(2 to dialog), pending))
        }
    }

    @Test
    fun windows_sameAppNonModalDialogOverShorts_shortsWindowStillReported_isVisible() {
        val list = listOf(app(youtube), app(youtube), navBar) // dialog on top, Shorts window behind
        assertEquals(ScreenDecision.Classified(true, youtube), windows(list, mapOf(0 to dialog, 1 to shorts)))
        assertEquals(listOf(0, 1), inspected)
    }

    @Test
    fun windows_sameAppDialogOverNonShortsScreen_isNotVisible() {
        val list = listOf(app(youtube), app(youtube))
        assertEquals(ScreenDecision.Classified(false), windows(list, mapOf(0 to dialog, 1 to notShorts)))
    }

    @Test
    fun windows_sameAppDialog_withAnotherAppOnScreen_isGone() {
        // e.g. a small target window (a popup) while the launcher is in front: it never keeps Shorts alive then.
        assertEquals(ScreenDecision.Gone, windows(listOf(app(youtube), app(launcher)), mapOf(0 to dialog)))
    }

    @Test
    fun windows_chatHeadOverShorts_isVisible_chatHeadNotInspected() {
        val list = listOf(chatHead, app(youtube), navBar)
        assertEquals(ScreenDecision.Classified(true, youtube), windows(list, mapOf(1 to shorts)))
        assertEquals(listOf(1), inspected)
    }

    @Test
    fun windows_otherAppsDialogOverShorts_modalIsGone_nonModalKeepsShorts() {
        // Modal: only the other app's dialog is reported. Non-modal: the Shorts window is still reported.
        assertEquals(ScreenDecision.Gone, windows(listOf(app(messenger), navBar), emptyMap()))
        val nonModal = listOf(app(messenger), app(youtube))
        assertEquals(ScreenDecision.Classified(true, youtube), windows(nonModal, mapOf(1 to shorts)))
    }

    @Test
    fun windows_splitScreen_shortsHalf_isVisible_targetHomeHalf_isNotVisible() {
        val split = listOf(app(youtube), divider, app(messenger))
        assertEquals(ScreenDecision.Classified(true, youtube), windows(split, mapOf(0 to shorts)))
        assertEquals(ScreenDecision.Classified(false), windows(split, mapOf(0 to notShorts)))
    }

    @Test
    fun windows_twoTargets_firstNotShorts_secondShorts_isVisible_stopsAtTheFirstShorts() {
        val list = listOf(app(instagram), app(youtube), app(TargetApps.TIKTOK.first()))
        val enabled = targets + TargetApps.TIKTOK
        val decision = windows(list, mapOf(0 to notShorts, 1 to shorts), enabled = enabled)
        assertEquals(ScreenDecision.Classified(true, youtube), decision)
        assertEquals(listOf(0, 1), inspected)
    }

    @Test
    fun windows_toggledOffTargetInFront_isGone_notInspected() {
        assertEquals(ScreenDecision.Gone, windows(listOf(app(youtube)), emptyMap(), enabled = setOf(instagram)))
    }

    @Test
    fun windows_onlySystemUiOwnAppOrKeyboard_isKeep_evenWithAPendingCheck() {
        // Expanded shade / power menu: the Shorts window is not reported; a chat-head event meanwhile set a re-check.
        val neutral = listOf(statusBar, app(GoneFilter.SYSTEM_UI), app(own), app(ime), navBar)
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Keep, windows(neutral, emptyMap(), pending))
        }
        assertEquals(emptyList<Int>(), inspected)
    }

    @Test
    fun windows_onlySystemWindows_withAPendingCheck_isKeep() {
        val systemOnly = listOf(ourOverlay, statusBar, chatHead, navBar)
        assertEquals(ScreenDecision.Keep, windows(systemOnly, emptyMap(), pending = true))
    }

    @Test
    fun windows_appWindowWithUnreadablePackage_isGoneOnlyWhenACheckIsPending() {
        // The transient app switch of Lead decision L1 (root not readable yet).
        val switching = listOf(statusBar, app(null), navBar)
        assertEquals(ScreenDecision.Gone, windows(switching, emptyMap(), pending = true))
        assertEquals(ScreenDecision.Keep, windows(switching, emptyMap(), pending = false))
        assertEquals(emptyList<Int>(), inspected)
    }

    @Test
    fun windows_dialogSizedWindowThatClassifies_isWatching() {
        // Freeform / pop-up view Shorts: watching whatever the window size (picture-in-picture too, FIX6 L-P1).
        val freeformShorts = TargetWindow(shortForm = true, dialogLike = true)
        val list = listOf(app(youtube), app(launcher))
        assertEquals(ScreenDecision.Classified(true, youtube), windows(list, mapOf(0 to freeformShorts)))
    }

    @Test
    fun windows_emptyList_hasNoInformation() {
        // The tracker falls back to the active root before calling onWindows; on its own an empty list says nothing.
        for (pending in listOf(true, false)) {
            assertEquals(ScreenDecision.Keep, windows(emptyList(), emptyMap(), pending))
        }
    }

    @Test
    fun isDialogLike_onlyWhenNarrowerAndShorterThanTheScreen() {
        val screen = Box(0, 0, 1080, 2400)
        assertEquals(true, GoneFilter.isDialogLike(Box(162, 1045, 918, 1355), screen)) // B3 account picker
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 0, 1080, 2400), screen)) // full screen
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 0, 1080, 1180), screen)) // split screen, top half
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 0, 1200, 1080), Box(0, 0, 2400, 1080))) // landscape half
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 63, 1080, 2337), screen)) // between the system bars
        assertEquals(true, GoneFilter.isDialogLike(Box(0, 0, 971, 2159), screen)) // just under 0.9 both ways
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 0, 972, 2159), screen)) // 0.9 of the width
        assertEquals(false, GoneFilter.isDialogLike(Box(0, 0, 971, 2160), screen)) // 0.9 of the height
        assertEquals(true, GoneFilter.isDialogLike(Box(780, 343, 1620, 737), Box(0, 0, 2400, 1080))) // landscape dialog
        assertEquals(false, GoneFilter.isDialogLike(Box(10, 10, 20, 20), Box(0, 0, 0, 0))) // unknown screen
        assertEquals(0.9f, GoneFilter.DIALOG_MAX_FRACTION)
    }
}

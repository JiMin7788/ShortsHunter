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
}

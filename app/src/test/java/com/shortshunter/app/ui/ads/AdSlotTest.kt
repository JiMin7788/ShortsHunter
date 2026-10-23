package com.shortshunter.app.ui.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure ads helpers (FIX8 FA1 item 4): banner slot (L-AD4), consent gate (L-AD2), debug-only UMP options. */
class AdSlotTest {

    @Test
    fun bannerSlot_reservedWhileAdsAllowed_untilLoadFails() {
        assertEquals(BannerSlot.RESERVED, bannerSlot(canRequestAds = true, load = BannerLoad.PENDING))
        assertEquals(BannerSlot.RESERVED, bannerSlot(canRequestAds = true, load = BannerLoad.LOADED))
        assertEquals(BannerSlot.HIDDEN, bannerSlot(canRequestAds = true, load = BannerLoad.FAILED))
    }

    @Test
    fun bannerSlot_hiddenWithoutConsent_whateverTheLoadState() {
        for (load in BannerLoad.entries) assertEquals(BannerSlot.HIDDEN, bannerSlot(canRequestAds = false, load = load))
    }

    @Test
    fun consentGate_requestsOncePerProcess() {
        val gate = ConsentGate {}
        assertTrue(gate.shouldRequest())
        assertFalse(gate.shouldRequest())
        assertFalse(gate.shouldRequest())
    }

    @Test
    fun consentGate_initializesOnlyAfterCanRequestAds_andOnlyOnce() {
        var inits = 0
        val gate = ConsentGate { inits++ }
        gate.update(canRequestAds = false)
        gate.update(canRequestAds = false)
        assertEquals(0, inits)
        gate.update(canRequestAds = true)
        assertEquals(1, inits)
        // Recreations, privacy-options changes and later starts in the same process never initialize again.
        gate.update(canRequestAds = true)
        gate.update(canRequestAds = false)
        gate.update(canRequestAds = true)
        gate.onInitialized()
        gate.update(canRequestAds = true)
        assertEquals(1, inits)
    }

    @Test
    fun consentGate_adsAllowedOnlyAfterBackgroundInitReturned_andWhileConsentHolds() {
        val gate = ConsentGate {}
        assertFalse(gate.update(canRequestAds = true)) // L-AD7: initialization started, not yet returned
        assertTrue(gate.onInitialized())
        assertTrue(gate.update(canRequestAds = true))
        assertFalse(gate.update(canRequestAds = false)) // consent withdrawn via Privacy options
        assertTrue(gate.update(canRequestAds = true))
    }

    @Test
    fun consentGate_initReturningWithoutConsent_allowsNothing() {
        val gate = ConsentGate {}
        gate.update(canRequestAds = true)
        gate.update(canRequestAds = false) // withdrawn while the SDK was still initializing
        assertFalse(gate.onInitialized())
    }

    @Test
    fun initializeSafely_reportsSuccess() {
        var errors = 0
        assertTrue(initializeSafely(initialize = {}, onError = { errors++ }))
        assertEquals(0, errors)
    }

    @Test
    fun initializeSafely_swallowsAndReportsFailure() {
        val boom = IllegalStateException("init failed")
        var reported: Exception? = null
        assertFalse(initializeSafely(initialize = { throw boom }, onError = { reported = it }))
        assertEquals(boom, reported)
        // The caller never calls onInitialized after a failure, so banners stay off (L-AD4).
        val gate = ConsentGate {}
        assertFalse(gate.update(canRequestAds = true))
        assertFalse(gate.update(canRequestAds = true))
    }

    @Test
    fun consentDebugOptions_neverInRelease() {
        assertNull(consentDebugOptions(debugBuild = false, eea = true, testDeviceHashedId = "ABC123"))
        assertNull(consentDebugOptions(debugBuild = false, eea = false, testDeviceHashedId = null))
    }

    @Test
    fun consentDebugOptions_debugOnlyWhenEeaAsked() {
        assertNull(consentDebugOptions(debugBuild = true, eea = false, testDeviceHashedId = "ABC123"))
        assertEquals(
            ConsentDebugOptions(null),
            consentDebugOptions(debugBuild = true, eea = true, testDeviceHashedId = null),
        )
        assertEquals(
            ConsentDebugOptions("ABC123"),
            consentDebugOptions(debugBuild = true, eea = true, testDeviceHashedId = " ABC123 "),
        )
        assertEquals(
            ConsentDebugOptions(null),
            consentDebugOptions(debugBuild = true, eea = true, testDeviceHashedId = " "),
        )
    }
}

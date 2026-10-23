package com.shortshunter.app.ui.ads

/** Load state of one banner `AdView` (one per composition of the slot). */
internal enum class BannerLoad { PENDING, LOADED, FAILED }

/** What the banner slot occupies (L-AD4): the adaptive banner height, or nothing at all. */
internal enum class BannerSlot { RESERVED, HIDDEN }

/**
 * L-AD4: while ads can be requested the slot reserves the banner height before the ad arrives (no layout jump);
 * without consent / after a UMP error ([canRequestAds] false) or after a failed load it collapses to 0.
 */
internal fun bannerSlot(canRequestAds: Boolean, load: BannerLoad): BannerSlot = when {
    !canRequestAds -> BannerSlot.HIDDEN
    load == BannerLoad.FAILED -> BannerSlot.HIDDEN
    else -> BannerSlot.RESERVED
}

/**
 * Consent bookkeeping for one process (L-AD2, L-AD7): the UMP consent request is sent once ([shouldRequest]);
 * [startInitialization] (request configuration + `MobileAds.initialize` on a background thread) starts once, the first
 * time [update] reports that ads can be requested; banners may load only after [onInitialized] and while UMP still
 * allows ads. Main thread, not synchronized.
 */
internal class ConsentGate(private val startInitialization: () -> Unit) {
    private var requested = false
    private var initStarted = false
    private var sdkReady = false
    private var canRequestAds = false

    /** True on the first call only: the caller then sends the consent info update. */
    fun shouldRequest(): Boolean {
        if (requested) return false
        requested = true
        return true
    }

    /**
     * Records UMP's latest `canRequestAds()`; starts the SDK initialization the first time it is true (never again).
     * Returns whether banners may load now.
     */
    fun update(canRequestAds: Boolean): Boolean {
        this.canRequestAds = canRequestAds
        if (canRequestAds && !initStarted) {
            initStarted = true
            startInitialization()
        }
        return adsAllowed()
    }

    /** The background `MobileAds.initialize` call returned (posted to the main thread). Returns [update]'s answer. */
    fun onInitialized(): Boolean {
        sdkReady = true
        return adsAllowed()
    }

    private fun adsAllowed(): Boolean = canRequestAds && sdkReady
}

/**
 * Runs [initialize] (`MobileAds.initialize` on the L-AD7 background thread) and returns whether it returned normally.
 * An exception goes to [onError] and is never rethrown (it would kill the process from that thread); the caller then
 * never reports the SDK ready, so banners stay off and the slot stays collapsed (L-AD4).
 */
internal fun initializeSafely(initialize: () -> Unit, onError: (Exception) -> Unit): Boolean =
    try {
        initialize()
        true
    } catch (e: Exception) {
        onError(e)
        false
    }

/**
 * UMP debug options for runtime tests (FIX8 item 6): force the EEA debug geography; [testDeviceHashedId] registers a
 * real phone as a test device (emulators are test devices already).
 */
internal data class ConsentDebugOptions(val testDeviceHashedId: String?)

/** Launch extra (boolean) that forces the UMP EEA debug geography; read in debug builds only. */
internal const val EXTRA_UMP_DEBUG_EEA = "ump_debug_eea"

/** Launch extra (string): the hashed device ID that UMP prints to logcat; read in debug builds only. */
internal const val EXTRA_UMP_TEST_DEVICE = "ump_test_device"

/**
 * Debug options from the launch extras ([eea], [testDeviceHashedId]); always null in release builds ([debugBuild]
 * false) and when no EEA geography is asked for, so normal launches use the real geography.
 */
internal fun consentDebugOptions(debugBuild: Boolean, eea: Boolean, testDeviceHashedId: String?): ConsentDebugOptions? {
    if (!debugBuild || !eea) return null
    return ConsentDebugOptions(testDeviceHashedId?.trim()?.takeIf { it.isNotEmpty() })
}

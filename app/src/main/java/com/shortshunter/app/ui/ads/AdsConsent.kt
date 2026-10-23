package com.shortshunter.app.ui.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import kotlin.concurrent.thread

/**
 * UMP consent and Mobile Ads start-up (D16, L-AD2/L-AD3), process-wide. [gather] runs from `MainActivity` once
 * onboarding is done (never during onboarding): consent info update → consent form if required →
 * `MobileAds.initialize` once, only after `canRequestAds()`. Consent stored in an earlier session takes effect
 * immediately. Safe to call on every activity creation: the request is sent once per process ([ConsentGate]). All
 * calls and UMP callbacks are on the main thread, except `MobileAds.initialize` (L-AD7, FIX8: an exception to 01 §2,
 * on a background thread as Google recommends; its completion is posted back to the main thread). Nothing from
 * detection, alert, stats or settings is passed to the SDKs (L-AD5).
 */
object AdsConsent {

    private const val TAG = "ShortsHunterAds"

    private val _canRequestAds = MutableStateFlow(false)
    private val _privacyOptionsRequired = MutableStateFlow(false)

    /** True when ads may be requested (consent obtained or not required) and `MobileAds.initialize` has returned. */
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    /** True when UMP requires a "Privacy options" entry point (`privacyOptionsRequirementStatus == REQUIRED`). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private var appContext: Context? = null
    private val gate = ConsentGate { appContext?.let(::startInitialization) }

    /** The latest activity that asked: the consent form is shown on it, never on one destroyed in between. */
    private var latest: WeakReference<Activity>? = null

    /**
     * Publishes the stored consent state and, on the first call in this process, requests a consent info update and
     * shows the consent form if UMP requires one. [debug] (debug builds only, see [consentDebugOptions]) forces the
     * EEA debug geography.
     */
    internal fun gather(activity: Activity, debug: ConsentDebugOptions?) {
        appContext = activity.applicationContext
        latest = WeakReference(activity)
        val info = UserMessagingPlatform.getConsentInformation(activity)
        publish(info)
        if (!gate.shouldRequest()) return
        val params = ConsentRequestParameters.Builder()
            .apply { debug?.let { setConsentDebugSettings(it.toSettings(activity)) } }
            .build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                val current = latest?.get()
                if (current == null || current.isFinishing || current.isDestroyed) {
                    publish(info)
                } else {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(current) { publish(info) }
                }
            },
            // UMP error (e.g. offline): keep whatever consent is stored; without it the banner slot stays collapsed.
            { publish(info) },
        )
    }

    /**
     * Opens the UMP privacy options form on the activity behind [context] (Settings row, shown only while
     * [privacyOptionsRequired]); the new choice is published when the form closes.
     */
    fun showPrivacyOptions(context: Context) {
        val activity = context.findActivity() ?: return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { publish(info) }
    }

    private fun publish(info: ConsentInformation) {
        _privacyOptionsRequired.value =
            info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        _canRequestAds.value = gate.update(info.canRequestAds())
    }

    /**
     * L-AD3: content rating PG; child-directed / under-age tags stay unspecified (SDK default). L-AD7 (FIX8, exception
     * to 01 §2): `MobileAds.initialize` runs once on a background thread; the UI-observed state is published on main.
     */
    private fun startInitialization(context: Context) {
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
                .build()
        )
        val main = Handler(Looper.getMainLooper())
        thread(name = "ads-init", isDaemon = true) {
            val ok = initializeSafely(
                initialize = { MobileAds.initialize(context) },
                onError = { Log.w(TAG, "MobileAds.initialize failed", it) },
            )
            if (ok) main.post { _canRequestAds.value = gate.onInitialized() }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private fun ConsentDebugOptions.toSettings(context: Context): ConsentDebugSettings =
        ConsentDebugSettings.Builder(context)
            .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
            .apply { testDeviceHashedId?.let { addTestDeviceHashedId(it) } }
            .build()
}

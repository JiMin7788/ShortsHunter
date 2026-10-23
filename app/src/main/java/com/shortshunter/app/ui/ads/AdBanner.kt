package com.shortshunter.app.ui.ads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.shortshunter.app.BuildConfig

/**
 * Anchored adaptive banner (D16, L-AD1/L-AD4) for the bottom bar of Home, Stats and Settings only. Nothing is
 * composed until [AdsConsent.canRequestAds]; then the slot (surface background, 1 dp outline-variant top divider)
 * reserves the adaptive height for the available width, loads one ad per composition, and collapses to 0 if the load
 * fails. The `AdView` pauses / resumes with the lifecycle and is destroyed when the slot leaves composition. The
 * request carries no targeting, keywords or content URL (L-AD5).
 */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val canRequestAds by AdsConsent.canRequestAds.collectAsState()
    if (!canRequestAds) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val context = LocalContext.current
        val widthDp = maxWidth.value.toInt()
        val adSize = remember(context, widthDp) {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
        }
        // An AdView's size can be set once: a new width gets a new AdView (and a new load state).
        key(adSize) {
            var load by remember { mutableStateOf(BannerLoad.PENDING) }
            if (bannerSlot(canRequestAds, load) == BannerSlot.RESERVED) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    BannerView(
                        adSize = adSize,
                        onLoad = { load = it },
                        modifier = Modifier.fillMaxWidth().height(adSize.height.dp),
                    )
                }
            }
        }
    }
}

/** One `AdView` for [adSize]: loads once, reports [onLoad], follows ON_PAUSE / ON_RESUME, destroyed on dispose. */
@Composable
private fun BannerView(adSize: AdSize, onLoad: (BannerLoad) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val adView = remember(context, adSize) {
        AdView(context).apply {
            setAdSize(adSize)
            adUnitId = BuildConfig.ADMOB_BANNER_ID
        }
    }
    DisposableEffect(adView, lifecycle) {
        adView.adListener = object : AdListener() {
            override fun onAdLoaded() = onLoad(BannerLoad.LOADED)
            override fun onAdFailedToLoad(error: LoadAdError) = onLoad(BannerLoad.FAILED)
        }
        // One observer, removed exactly once in onDispose (lifecycle-compose effects may clean up twice, wiki lesson).
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> adView.resume()
                Lifecycle.Event.ON_PAUSE -> adView.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        adView.loadAd(AdRequest.Builder().build())
        onDispose {
            lifecycle.removeObserver(observer)
            adView.destroy()
        }
    }
    AndroidView(factory = { adView }, modifier = modifier)
}

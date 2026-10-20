package com.shortshunter.app.ui

import android.Manifest
import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import java.util.Locale

/** Permission / system-setting status checks and settings intents used by onboarding, home and settings. */
object Permissions {
    /** Fully-qualified class of the detection accessibility service (M07). */
    const val SERVICE_CLASS = "com.shortshunter.app.detect.ShortsHunterService"

    /**
     * True when [SERVICE_CLASS] of this app's package is listed in `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`.
     * Entries are matched case-insensitively in both short (`pkg/.detect.X`) and full (`pkg/pkg.detect.X`) forms.
     */
    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        return isServiceListed(enabled, context.packageName, SERVICE_CLASS)
    }

    /**
     * Parses a colon-separated flattened-ComponentName list and reports whether [pkg]/[cls] is in it.
     * A class part starting with '.' is relative to its package (same rule as `ComponentName.unflattenFromString`).
     */
    internal fun isServiceListed(enabledList: String?, pkg: String, cls: String): Boolean {
        if (enabledList.isNullOrBlank()) return false
        return enabledList.split(':').any { entry ->
            val slash = entry.indexOf('/')
            if (slash <= 0 || slash == entry.length - 1) return@any false
            val entryPkg = entry.substring(0, slash).trim()
            val rawCls = entry.substring(slash + 1).trim()
            val entryCls = if (rawCls.startsWith(".")) entryPkg + rawCls else rawCls
            entryPkg.equals(pkg, ignoreCase = true) && entryCls.equals(cls, ignoreCase = true)
        }
    }

    /** True when step counting may use the sensor: always below API 29, otherwise `ACTIVITY_RECOGNITION` granted. */
    fun hasActivityRecognition(context: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            true
        } else {
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        }

    /**
     * True when the phone has a step detector (`Sensor.TYPE_STEP_DETECTOR`), the sensor the siren is walked off with.
     * Without one no siren can start (E6); Home and onboarding say so (L-B1). Hardware only: no permission involved.
     */
    fun hasStepDetector(context: Context): Boolean =
        context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null

    /** True when this app is exempt from battery optimization (Doze / app standby). */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** System accessibility settings screen. */
    fun accessibilitySettingsIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    /** Battery-optimization list screen; needs no permission (unlike ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS). */
    fun batteryOptimizationSettingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    /** This app's system "App info" screen (used when a runtime permission was permanently denied). */
    fun appDetailsSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

    /**
     * System per-app language screen (Android 13+) for [packageName], opened with a `package:` Uri. The Settings row
     * that uses it is shown on API 33+ only (05 §1).
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun appLocaleSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", packageName, null))

    /**
     * The app language picked in the system per-app language screen (Android 13+), or null when the app follows the
     * system language.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun appLocale(context: Context): Locale? {
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return null
        return if (locales.isEmpty) null else locales[0]
    }

    /**
     * Starts [intent]; if no activity handles it, falls back to the main system settings screen.
     * Returns false only when neither could be opened.
     */
    fun open(context: Context, intent: Intent): Boolean {
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            } catch (e2: ActivityNotFoundException) {
                false
            }
        }
    }
}

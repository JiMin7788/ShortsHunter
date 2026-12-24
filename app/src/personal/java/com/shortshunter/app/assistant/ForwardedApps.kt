package com.shortshunter.app.assistant

import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Never forwarded: it announces every mail the forwarder itself delivers. Other accounts use Gmail's own forwarding. */
internal const val GMAIL_PACKAGE = "com.google.android.gm"

/** An app whose notifications are forwarded besides SMS and KakaoTalk; [label] names it in the mail subject. */
data class ForwardedApp(val pkg: String, val label: String, val enabled: Boolean = true)

private val NAME_NOISE = Regex("[\\s_\\-.]+")

/** Whether an installed app is the HelloLMS client, by its launcher name or package (schools ship their own). */
fun isHelloLms(label: String, pkg: String): Boolean {
    val name = label.lowercase().replace(NAME_NOISE, "")
    return "hellolms" in name || "헬로lms" in name || "hellolms" in pkg.lowercase().replace(NAME_NOISE, "")
}

// Stored format: one app per line, tab-separated, label last.
internal fun encodeApps(apps: List<ForwardedApp>): String =
    apps.joinToString("\n") { "${it.pkg}\t${it.enabled}\t${it.label.replace(Regex("\\s+"), " ")}" }

internal fun decodeApps(s: String): List<ForwardedApp> = s.lines().mapNotNull { line ->
    val f = line.split('\t', limit = 3)
    if (f.size < 3 || f[0].isEmpty()) null else ForwardedApp(f[0], f[2], f[1].toBoolean())
}

/** The added apps, in app-private SharedPreferences (file `forwarded_apps`), shared process-wide. Main thread only. */
class ForwardedAppsStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("forwarded_apps", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(decodeApps(prefs.getString(APPS, null).orEmpty()).filter { it.pkg != GMAIL_PACKAGE })
    val apps: StateFlow<List<ForwardedApp>> = flow.asStateFlow()

    /** HelloLMS was found and added once; it is not added again after the user removes it. */
    val lmsAdded: Boolean get() = prefs.getBoolean(LMS_ADDED, false)

    fun add(app: ForwardedApp) {
        if (flow.value.none { it.pkg == app.pkg }) save(flow.value + app)
        if (isHelloLms(app.label, app.pkg)) prefs.edit { putBoolean(LMS_ADDED, true) }
    }

    fun remove(pkg: String) = save(flow.value.filter { it.pkg != pkg })

    fun setEnabled(pkg: String, on: Boolean) =
        save(flow.value.map { if (it.pkg == pkg) it.copy(enabled = on) else it })

    private fun save(apps: List<ForwardedApp>) {
        prefs.edit { putString(APPS, encodeApps(apps)) }
        flow.value = apps
    }

    companion object {
        private const val APPS = "apps"
        private const val LMS_ADDED = "lms_added"
        private var instance: ForwardedAppsStore? = null

        fun get(context: Context): ForwardedAppsStore =
            instance ?: ForwardedAppsStore(context.applicationContext).also { instance = it }
    }
}

/**
 * Apps with a launcher icon, by name; without this app, Gmail, KakaoTalk and the SMS app, which have their own switches.
 * Slow (reads every label): call it off the main thread.
 */
internal fun installedApps(context: Context): List<ForwardedApp> {
    val own = setOf(context.packageName, GMAIL_PACKAGE, KAKAO_PACKAGE, Telephony.Sms.getDefaultSmsPackage(context))
    val pm = context.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName !in own }
        .distinctBy { it.activityInfo.packageName }
        .map { ForwardedApp(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
        .sortedBy { it.label.lowercase() }
}

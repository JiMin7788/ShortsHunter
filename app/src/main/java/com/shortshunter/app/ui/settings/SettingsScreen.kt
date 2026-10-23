package com.shortshunter.app.ui.settings

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.annotation.PluralsRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.R
import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.detect.ServiceStatus
import com.shortshunter.app.effects.AlertPreview
import com.shortshunter.app.effects.isCallAudioMode
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLog
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.ads.AdBanner
import com.shortshunter.app.ui.ads.AdsConsent
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.components.IntSliderRow
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.SwitchRow
import com.shortshunter.app.ui.components.TimeRow
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Free-time slider increment in minutes (D8). */
private const val FREE_TIME_STEP = 5

/**
 * Settings (04 §8.4: exactly one control per [AppSettings] field except `onboardingDone`). Writes go through
 * [SettingsRepository.update]; [settings] is the latest stored value. Also: alert preview (F7), emergency-unlock
 * history from [EmergencyLogRepository.entries], app language (API 33+), About with the on-device / ads note, the UMP
 * "Privacy options" row while UMP requires it (D16) and "Run setup again", and the debug-dump switch in debug builds
 * only (D7). The ad banner is the bottom bar. [onRerunOnboarding] runs after `onboardingDone = false` is stored.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    resumeTick: Int,
    onBack: () -> Unit,
    onRerunOnboarding: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository.get(context) }
    val edit: ((AppSettings) -> AppSettings) -> Unit = { transform -> scope.launch { settingsRepo.update(transform) } }

    Scaffold(
        topBar = { AppTopBar(title = stringResource(R.string.settings_title), onBack = onBack) },
        bottomBar = { AdBanner() },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 1. Detection targets
            SectionHeader(stringResource(R.string.settings_section_targets))
            SwitchRow(
                label = stringResource(R.string.settings_youtube),
                checked = settings.youtubeEnabled,
                onCheckedChange = { v -> edit { it.copy(youtubeEnabled = v) } },
            )
            SwitchRow(
                label = stringResource(R.string.settings_instagram),
                checked = settings.instagramEnabled,
                onCheckedChange = { v -> edit { it.copy(instagramEnabled = v) } },
            )
            SwitchRow(
                label = stringResource(R.string.settings_tiktok),
                caption = stringResource(R.string.settings_tiktok_caption),
                checked = settings.tiktokEnabled,
                onCheckedChange = { v -> edit { it.copy(tiktokEnabled = v) } },
            )

            // 2. Free time (D8)
            SectionHeader(stringResource(R.string.settings_section_free_time))
            IntSliderRow(
                label = stringResource(R.string.settings_free_time),
                value = settings.dailyAllowanceMin,
                range = AppSettings.ALLOWANCE_RANGE,
                step = FREE_TIME_STEP,
                valueText = { offOr(it, R.plurals.settings_free_time_value) },
                onCommit = { v -> edit { it.copy(dailyAllowanceMin = v) } },
            )
            val strictMinutes = strictWindowMinutes(AlertConfig().strictWindowMs)
            Caption(pluralStringResource(R.plurals.settings_free_time_caption, strictMinutes, strictMinutes))

            // 3. Warning
            SectionHeader(stringResource(R.string.settings_section_warning))
            IntSliderRow(
                label = stringResource(R.string.settings_vibration_count),
                value = settings.vibrationCount,
                range = AppSettings.VIBRATION_RANGE,
                step = 1,
                valueText = { offOr(it, R.plurals.settings_vibration_value) },
                onCommit = { v -> edit { it.copy(vibrationCount = v) } },
            )
            IntSliderRow(
                label = stringResource(R.string.settings_warning_delay),
                value = settings.warningDelaySec,
                range = AppSettings.DELAY_RANGE,
                step = 1,
                valueText = { pluralStringResource(R.plurals.settings_warning_delay_value, it, it) },
                onCommit = { v -> edit { it.copy(warningDelaySec = v) } },
            )

            // 4. Siren
            SectionHeader(stringResource(R.string.settings_section_siren))
            IntSliderRow(
                label = stringResource(R.string.settings_volume),
                value = volumeToPercent(settings.sirenVolume),
                range = volumePercentRange(),
                step = 10,
                valueText = { stringResource(R.string.settings_volume_value, it) },
                onCommit = { v -> edit { it.copy(sirenVolume = percentToVolume(v)) } },
            )
            PreviewButton(settings)
            SwitchRow(
                label = stringResource(R.string.settings_stop_on_exit),
                caption = stringResource(R.string.settings_stop_on_exit_caption),
                checked = settings.stopSirenOnExit,
                onCheckedChange = { v -> edit { it.copy(stopSirenOnExit = v) } },
            )

            // 5. Unlock
            SectionHeader(stringResource(R.string.settings_section_unlock))
            IntSliderRow(
                label = stringResource(R.string.settings_unlock_steps),
                value = settings.unlockSteps,
                range = AppSettings.STEPS_RANGE,
                step = 10,
                valueText = { pluralStringResource(R.plurals.settings_unlock_steps_value, it, it) },
                onCommit = { v -> edit { it.copy(unlockSteps = v) } },
                withStepper = true,
            )

            // 6. Sleep mode
            SectionHeader(stringResource(R.string.settings_section_sleep))
            SwitchRow(
                label = stringResource(R.string.settings_sleep_enabled),
                caption = stringResource(R.string.settings_sleep_caption),
                checked = settings.sleepEnabled,
                onCheckedChange = { v -> edit { it.copy(sleepEnabled = v) } },
            )
            TimeRow(
                label = stringResource(R.string.settings_sleep_start),
                minuteOfDay = settings.sleepStartMinute,
                onPicked = { m -> edit { it.copy(sleepStartMinute = m) } },
            )
            TimeRow(
                label = stringResource(R.string.settings_sleep_end),
                minuteOfDay = settings.sleepEndMinute,
                onPicked = { m -> edit { it.copy(sleepEndMinute = m) } },
            )

            // 7. Emergency unlocks
            EmergencySection(resumeTick)

            // 8. Language (Android 13+ only: no per-app language below, 05 §1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LanguageSection(resumeTick)

            // 9. About
            SectionHeader(stringResource(R.string.settings_section_about))
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyLarge,
            )
            Caption(stringResource(R.string.settings_privacy_note))
            // L-AD2: only where UMP requires an entry point (e.g. EEA / UK); opens the UMP privacy options form.
            val privacyOptionsRequired by AdsConsent.privacyOptionsRequired.collectAsState()
            if (privacyOptionsRequired) {
                NavRow(
                    label = stringResource(R.string.settings_privacy_options),
                    onClick = { AdsConsent.showPrivacyOptions(context) },
                )
            }
            // True while the onboardingDone=false write is in flight; prevents double submission.
            var rerunning by remember { mutableStateOf(false) }
            NavRow(
                label = stringResource(R.string.settings_rerun_onboarding),
                onClick = {
                    if (!rerunning) {
                        rerunning = true
                        scope.launch {
                            // Navigation follows onboardingDone from the settings Flow; this screen may leave
                            // composition (and cancel the scope) once the write lands.
                            try {
                                settingsRepo.update { it.copy(onboardingDone = false) }
                                onRerunOnboarding()
                            } finally {
                                rerunning = false
                            }
                        }
                    }
                },
            )

            // 10. Developer (debug builds only, D7)
            if (BuildConfig.DEBUG) {
                SectionHeader(stringResource(R.string.settings_section_developer))
                SwitchRow(
                    label = stringResource(R.string.settings_debug_dump),
                    caption = stringResource(R.string.settings_debug_dump_caption),
                    checked = settings.debugDump,
                    onCheckedChange = { v -> edit { it.copy(debugDump = v) } },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Alert preview (F7): plays the real siren + vibration for [AlertPreview.PREVIEW_MS] with the stored volume and
 * vibration count; the label switches to "Stop" while playing. Stopped when the screen leaves composition and on
 * `ON_STOP` (screen off, leaving the app: P4). `ON_STOP` does not cover a heads-up incoming call (the activity keeps
 * running), so [AlertPreview] itself refuses to play during a call and, on API 31+, stops when one starts. Disabled,
 * with a caption, while the service shows a warning or siren and while a call is ringing or active
 * ([rememberCallAudioMode]); a running preview is stopped then too.
 */
@Composable
private fun PreviewButton(settings: AppSettings) {
    val context = LocalContext.current
    val preview = remember(context) { AlertPreview(context) }
    val playing by preview.isPlaying.collectAsState()
    val alert by ServiceStatus.alert.collectAsState()
    val alertActive = alert is AlertState.Warning || alert is AlertState.Siren
    val block = previewBlock(alertActive, rememberCallAudioMode())

    DisposableEffect(preview) { onDispose { preview.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { preview.stop() }
    LaunchedEffect(block) { if (block != PreviewBlock.NONE) preview.stop() }

    val seconds = (AlertPreview.PREVIEW_MS / 1000).toInt()
    Button(
        onClick = {
            if (playing) preview.stop() else preview.play(settings.sirenVolume, settings.vibrationCount)
        },
        enabled = block == PreviewBlock.NONE,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            if (playing) {
                stringResource(R.string.settings_preview_stop)
            } else {
                pluralStringResource(R.plurals.settings_preview, seconds, seconds)
            }
        )
    }
    Caption(
        stringResource(
            when (block) {
                PreviewBlock.ALERT -> R.string.settings_preview_unavailable
                PreviewBlock.CALL -> R.string.settings_preview_in_call
                PreviewBlock.NONE -> R.string.settings_preview_caption
            }
        )
    )
}

/**
 * True while a call is ringing or active (`AudioManager.mode` is a call mode, [isCallAudioMode] as in [AlertPreview]).
 * Sampled when the screen composes and on every `ON_RESUME`; on API 31+ also updated live by a mode-changed listener
 * while the screen is started (a heads-up incoming call neither pauses nor stops the activity). Below API 31 a call
 * that starts while the screen stays resumed is caught by [AlertPreview]'s own check on play.
 */
@Composable
private fun rememberCallAudioMode(): Boolean {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    var inCall by remember(audio) { mutableStateOf(audio.inCallMode()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { inCall = audio.inCallMode() }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        LifecycleStartEffect(audio) {
            inCall = audio.inCallMode()
            val unregister = audio?.let { am -> listenModeChanges(context, am) { inCall = isCallAudioMode(it) } }
            // lifecycle-runtime-compose runs this on ON_STOP and again on dispose (rotation, dark mode, language,
            // activity destroyed while stopped): the removal is a RunOnce, so the second call is a no-op.
            onStopOrDispose { unregister?.run() }
        }
    }
    return inCall
}

/** True when this AudioManager reports a call mode; no AudioManager counts as no call. */
private fun AudioManager?.inCallMode(): Boolean = this != null && isCallAudioMode(mode)

/**
 * Adds an `OnModeChangedListener` called on the main thread (API 31+); returns the removal as a [RunOnce], because
 * `removeOnModeChangedListener` throws `IllegalArgumentException` for a listener that is no longer registered.
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun listenModeChanges(context: Context, audio: AudioManager, onMode: (Int) -> Unit): RunOnce {
    val listener = AudioManager.OnModeChangedListener { mode -> onMode(mode) }
    audio.addOnModeChangedListener(context.mainExecutor, listener)
    return RunOnce { audio.removeOnModeChangedListener(listener) }
}

/**
 * Today's emergency unlocks `n / limit`, the strict-mode caption (E4), and the last 30 days, newest first, in the
 * locale's SHORT date-time style. Counts come from [EmergencyLogRepository.entries] (never the fail-closed
 * `usedToday`), shown once the log is loaded.
 */
@Composable
private fun EmergencySection(resumeTick: Int) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val repo = remember(context) { EmergencyLogRepository.get(context) }
    val entries by repo.entries.collectAsState()
    val loaded by repo.loaded.collectAsState()
    val nowMs = remember(resumeTick, entries) { System.currentTimeMillis() }
    val zone = ZoneId.systemDefault()

    SectionHeader(stringResource(R.string.settings_section_emergency))
    if (loaded) {
        val recent = EmergencyLog.prune(entries, nowMs)
        val usedToday = EmergencyLog.countOnDay(recent, nowMs, zone)
        val limit = AlertConfig().emergencyDailyLimit
        Text(
            text = pluralStringResource(R.plurals.settings_emergency_today, usedToday, usedToday, limit),
            style = MaterialTheme.typography.bodyLarge,
        )
        // L-B3: discloses strict mode (E4) — after an emergency unlock the siren skips the warning and free time.
        val strictMinutes = strictWindowMinutes(AlertConfig().strictWindowMs)
        Caption(pluralStringResource(R.plurals.settings_emergency_caption, strictMinutes, strictMinutes, limit))
        if (recent.isEmpty()) {
            Caption(stringResource(R.string.settings_emergency_empty))
        } else {
            Text(
                text = stringResource(R.string.settings_emergency_history),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            formatEmergencyEntries(recent, zone, locale).forEach { row ->
                Text(text = row, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * App language (05 §1): shows the language the app is displayed in (and "system default" when no app language is
 * picked); opens the system per-app language screen. API 33+ only — the caller hides it below.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LanguageSection(resumeTick: Int) {
    val context = LocalContext.current
    val followsSystem = remember(resumeTick) { Permissions.appLocale(context) == null }
    val current = stringResource(R.string.settings_language_current)
    SectionHeader(stringResource(R.string.settings_section_language))
    NavRow(
        label = stringResource(R.string.settings_language),
        value = if (followsSystem) stringResource(R.string.settings_language_system, current) else current,
        onClick = { Permissions.open(context, Permissions.appLocaleSettingsIntent(context.packageName)) },
    )
}

/** "Off" at 0 (04 §8.4 value labels), otherwise the [pluralsRes] quantity string for [value]. */
@Composable
private fun offOr(value: Int, @PluralsRes pluralsRes: Int): String =
    if (value == 0) stringResource(R.string.settings_off) else pluralStringResource(pluralsRes, value, value)

/** 04 §3 caption: `bodySmall` in `onSurfaceVariant`. */
@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

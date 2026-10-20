package com.shortshunter.app.ui.settings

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
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.R
import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.alert.AlertState
import com.shortshunter.app.detect.ServiceStatus
import com.shortshunter.app.effects.AlertPreview
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLog
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.Permissions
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
 * history from [EmergencyLogRepository.entries], app language (API 33+), About with "Run setup again", and the
 * debug-dump switch in debug builds only (D7). [onRerunOnboarding] runs after `onboardingDone = false` is stored.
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

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.settings_title), onBack = onBack) }) { innerPadding ->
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
            Caption(stringResource(R.string.settings_offline))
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
 * `ON_STOP` (screen off, call, home: P4). Disabled, with a caption, while the service shows a warning or siren —
 * a running preview is stopped then too.
 */
@Composable
private fun PreviewButton(settings: AppSettings) {
    val context = LocalContext.current
    val preview = remember(context) { AlertPreview(context) }
    val playing by preview.isPlaying.collectAsState()
    val alert by ServiceStatus.alert.collectAsState()
    val alertActive = alert is AlertState.Warning || alert is AlertState.Siren

    DisposableEffect(preview) { onDispose { preview.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { preview.stop() }
    LaunchedEffect(alertActive) { if (alertActive) preview.stop() }

    val seconds = (AlertPreview.PREVIEW_MS / 1000).toInt()
    Button(
        onClick = {
            if (playing) preview.stop() else preview.play(settings.sirenVolume, settings.vibrationCount)
        },
        enabled = !alertActive,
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
        stringResource(if (alertActive) R.string.settings_preview_unavailable else R.string.settings_preview_caption)
    )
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

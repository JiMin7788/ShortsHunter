package com.shortshunter.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.alert.AlertConfig
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.EmergencyLogRepository
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.Permissions
import kotlinx.coroutines.launch

/**
 * Status dashboard: accessibility service, step permission, battery-optimization exemption, today's emergency
 * unlocks and the current D1 siren mode. Problem cards are tappable and open the matching system screen.
 * [resumeTick] changes on every activity resume and triggers a re-read of permission status.
 * [onRerunOnboarding] is invoked after `onboardingDone = false` has been persisted.
 */
@Composable
fun HomeScreen(resumeTick: Int, onOpenSettings: () -> Unit, onRerunOnboarding: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository.get(context) }
    val emergencyRepo = remember(context) { EmergencyLogRepository.get(context) }

    val settingsFlow = remember(settingsRepo) { settingsRepo.settings }
    val settings by settingsFlow.collectAsState(initial = AppSettings())
    val emergencyEntries by emergencyRepo.entries.collectAsState()
    // True while the onboardingDone=false write is in flight; prevents double submission.
    var saving by remember { mutableStateOf(false) }

    val a11yOn = remember(resumeTick) { Permissions.isAccessibilityEnabled(context) }
    val activityOn = remember(resumeTick) { Permissions.hasActivityRecognition(context) }
    val batteryOn = remember(resumeTick) { Permissions.isIgnoringBatteryOptimizations(context) }
    // Keyed on entries (live updates) and resumeTick (day rollover while the app was in background).
    val usedToday = remember(emergencyEntries, resumeTick) {
        emergencyRepo.usedToday(System.currentTimeMillis())
    }
    val dailyLimit = AlertConfig().emergencyDailyLimit
    val openA11y: () -> Unit = { Permissions.open(context, Permissions.accessibilitySettingsIntent()) }
    val openAppDetails: () -> Unit = {
        Permissions.open(context, Permissions.appDetailsSettingsIntent(context.packageName))
    }
    val openBattery: () -> Unit = { Permissions.open(context, Permissions.batteryOptimizationSettingsIntent()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(stringResource(R.string.home_status_header), style = MaterialTheme.typography.titleMedium)

        StatusCard(
            label = stringResource(R.string.home_a11y_label),
            value = stringResource(if (a11yOn) R.string.home_a11y_on else R.string.home_a11y_off),
            ok = a11yOn,
            onClick = openA11y,
        )
        StatusCard(
            label = stringResource(R.string.home_activity_label),
            value = stringResource(if (activityOn) R.string.home_activity_on else R.string.home_activity_off),
            ok = activityOn,
            onClick = if (activityOn) null else openAppDetails,
        )
        StatusCard(
            label = stringResource(R.string.home_battery_label),
            value = stringResource(if (batteryOn) R.string.home_battery_on else R.string.home_battery_off),
            ok = batteryOn,
            onClick = if (batteryOn) null else openBattery,
        )
        StatusCard(
            label = stringResource(R.string.home_emergency_label),
            value = stringResource(R.string.home_emergency_value, usedToday, dailyLimit),
            ok = usedToday < dailyLimit,
            onClick = null,
        )
        StatusCard(
            label = stringResource(R.string.home_siren_mode_label),
            value = stringResource(
                if (settings.stopSirenOnExit) R.string.home_siren_mode_stop else R.string.home_siren_mode_continue
            ),
            ok = true,
            onClick = null,
        )

        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_open_settings))
        }
        OutlinedButton(
            onClick = {
                saving = true
                scope.launch {
                    // Navigation follows onboardingDone from the settings Flow; Home may leave composition (and
                    // cancel this scope) once the write lands, so nothing after the write is relied upon.
                    try {
                        settingsRepo.update { it.copy(onboardingDone = false) }
                        onRerunOnboarding()
                    } finally {
                        saving = false
                    }
                }
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.home_rerun_onboarding)) }
    }
}

@Composable
private fun StatusCard(label: String, value: String, ok: Boolean, onClick: (() -> Unit)?) {
    val colors = if (ok) {
        CardDefaults.cardColors()
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
    val base = Modifier.fillMaxWidth()
    Card(modifier = if (onClick != null) base.clickable(onClick = onClick) else base, colors = colors) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

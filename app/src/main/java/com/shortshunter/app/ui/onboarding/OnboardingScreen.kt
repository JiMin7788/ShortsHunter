package com.shortshunter.app.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shortshunter.app.BuildConfig
import com.shortshunter.app.R
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.components.StatusCard
import kotlinx.coroutines.launch

private const val STEP_INTRO = 0
private const val STEP_A11Y = 1
private const val STEP_ACTIVITY = 2
private const val STEP_BATTERY = 3
private const val STEP_DONE = 4
private const val STEP_COUNT = 5

/**
 * Five-step onboarding, one step visible at a time (Next / Back). Step 2 is the Play-policy prominent disclosure for
 * the accessibility service; "Next" there is enabled only once the service is on. The last step persists
 * `onboardingDone = true` and then calls [onDone]. [resumeTick] changes on every activity resume and triggers a
 * re-read of permission status. Styled with the theme and `StatusCard` (04 §3, §5).
 */
@Composable
fun OnboardingScreen(resumeTick: Int, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(STEP_INTRO) }

    val a11yOn = remember(resumeTick) { Permissions.isAccessibilityEnabled(context) }
    var activityGranted by remember(resumeTick) { mutableStateOf(Permissions.hasActivityRecognition(context)) }
    var activityDenied by rememberSaveable { mutableStateOf(false) }
    // True while the onboardingDone write is in flight; prevents double submission.
    var saving by remember { mutableStateOf(false) }
    val batteryExempt = remember(resumeTick) { Permissions.isIgnoringBatteryOptimizations(context) }
    val stepDetector = remember(context) { Permissions.hasStepDetector(context) }

    val activityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        activityGranted = granted
        activityDenied = !granted
    }

    BackHandler(enabled = step > STEP_INTRO) { step-- }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.onb_step_progress, step + 1, STEP_COUNT),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // U6: explicit brand colors. M3 1.3 defaults the track to secondaryContainer (light green = success in
            // our palette, 04 §1.3/§2); the track is neutral surfaceVariant instead. No stop dot: 04 has none (overlay
            // siren bar, iOS progress), and the "n / 5" label above already marks the end.
            LinearProgressIndicator(
                progress = { (step + 1) / STEP_COUNT.toFloat() },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                STEP_INTRO -> {
                    Title(stringResource(R.string.onb_intro_title))
                    Body(stringResource(R.string.onb_intro_body))
                }
                STEP_A11Y -> {
                    Title(stringResource(R.string.onb_a11y_title))
                    Body(stringResource(R.string.onb_a11y_intro))
                    Body(stringResource(R.string.onb_a11y_read))
                    Body(stringResource(R.string.onb_a11y_why))
                    Body(stringResource(R.string.onb_a11y_not_stored))
                    Body(stringResource(R.string.onb_a11y_no_actions))
                    Body(stringResource(R.string.onb_a11y_other_apps))
                    if (BuildConfig.DEBUG) Body(stringResource(R.string.onb_a11y_debug_dump))
                    Body(stringResource(R.string.onb_a11y_consent_hint))
                    Button(
                        onClick = { Permissions.open(context, Permissions.accessibilitySettingsIntent()) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.onb_a11y_consent_button)) }
                    StatusCard(
                        label = stringResource(R.string.onb_a11y_status),
                        value = stringResource(if (a11yOn) R.string.onb_status_on else R.string.onb_status_off),
                        ok = a11yOn,
                    )
                    if (!a11yOn) Body(stringResource(R.string.onb_a11y_need_enable))
                }
                STEP_ACTIVITY -> {
                    Title(stringResource(R.string.onb_activity_title))
                    // FINAL_V1 B3 #3: the body asks for the permission, which cannot help without a step detector.
                    if (stepDetector) Body(stringResource(R.string.onb_activity_body))
                    if (!stepDetector) {
                        // L-B1 / FINAL_V1 A2 #2: no step detector, so granting cannot make sirens work: only the title,
                        // the sensor line (the same strings as the Home card) and a plain Next.
                        StatusCard(
                            label = stringResource(R.string.home_problem_sensor_label),
                            value = stringResource(R.string.home_problem_sensor_value),
                            ok = false,
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (!activityGranted) {
                            Button(
                                onClick = { activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.onb_activity_button)) }
                            if (activityDenied) {
                                // A second denial is permanent on API 30+; the system dialog no longer appears.
                                OutlinedButton(
                                    onClick = {
                                        Permissions.open(
                                            context, Permissions.appDetailsSettingsIntent(context.packageName)
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(R.string.onb_activity_open_app_settings)) }
                            }
                        }
                        StatusCard(
                            label = stringResource(R.string.onb_activity_status),
                            value = stringResource(
                                if (activityGranted) R.string.onb_activity_granted else R.string.onb_activity_denied
                            ),
                            ok = activityGranted,
                        )
                        if (!activityGranted) Warning(stringResource(R.string.onb_activity_skip_warning))
                    } else {
                        Body(stringResource(R.string.onb_activity_not_needed))
                    }
                }
                STEP_BATTERY -> {
                    Title(stringResource(R.string.onb_battery_title))
                    Body(stringResource(R.string.onb_battery_body))
                    if (!batteryExempt) {
                        Button(
                            onClick = { Permissions.open(context, Permissions.batteryOptimizationSettingsIntent()) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.onb_battery_button)) }
                    }
                    StatusCard(
                        label = stringResource(R.string.onb_battery_status),
                        value = stringResource(
                            if (batteryExempt) R.string.onb_battery_exempt else R.string.onb_battery_not_exempt
                        ),
                        ok = batteryExempt,
                    )
                    if (!batteryExempt) Body(stringResource(R.string.onb_battery_skip_note))
                }
                else -> {
                    Title(stringResource(R.string.onb_done_title))
                    Body(stringResource(R.string.onb_done_body))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > STEP_INTRO) {
                TextButton(onClick = { step-- }) { Text(stringResource(R.string.onb_prev)) }
            }
            Spacer(Modifier.weight(1f))
            when (step) {
                STEP_DONE -> Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            // Navigation is driven by the settings Flow (onboardingDone): this screen may leave
                            // composition and cancel the scope as soon as the write lands, so nothing after the
                            // write is relied upon; onDone() only resets the caller's sub-state.
                            try {
                                SettingsRepository.get(context).update { it.copy(onboardingDone = true) }
                                onDone()
                            } finally {
                                saving = false
                            }
                        }
                    },
                    enabled = !saving,
                ) { Text(stringResource(R.string.onb_done_button)) }
                STEP_ACTIVITY -> Button(onClick = { step++ }) {
                    Text(stringResource(if (activityGranted || !stepDetector) R.string.onb_next else R.string.onb_skip))
                }
                STEP_BATTERY -> Button(onClick = { step++ }) {
                    Text(stringResource(if (batteryExempt) R.string.onb_next else R.string.onb_skip))
                }
                else -> Button(
                    onClick = { step++ },
                    enabled = step != STEP_A11Y || a11yOn,
                ) { Text(stringResource(R.string.onb_next)) }
            }
        }
    }
}

/** 04 §3 screen title: `headlineMedium` Bold. */
@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

/** Consequence of skipping a permission: `bodyMedium` in `error` (text on the background surface). */
@Composable
private fun Warning(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

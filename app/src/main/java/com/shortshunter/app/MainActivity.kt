package com.shortshunter.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shortshunter.app.effects.AlarmVolumeGuard
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.home.HomeScreen
import com.shortshunter.app.ui.onboarding.OnboardingScreen
import com.shortshunter.app.ui.settings.SettingsScreen
import com.shortshunter.app.ui.stats.StatsScreen
import com.shortshunter.app.ui.theme.ShortsHunterTheme

/**
 * Single activity, edge-to-edge, every screen inside [ShortsHunterTheme]. Navigation is local state: onboarding until
 * [AppSettings.onboardingDone], then Home ⇄ Stats and Home ⇄ Settings; system / predictive back returns to Home.
 * [resumeTick] increments on every resume so screens re-read permission status after returning from system settings.
 * On create, restores an alarm volume left raised by a process that died during a siren or preview (L-A2).
 */
class MainActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // L-A2: a siren or preview cut off by a process death (force stop, crash) left the alarm volume raised.
        AlarmVolumeGuard.restorePending(applicationContext)
        val repo = SettingsRepository.get(applicationContext)
        setContent {
            ShortsHunterTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        val settingsFlow = remember(repo) { repo.settings }
                        val settings by settingsFlow.collectAsState(initial = null)
                        // Null until DataStore's first emission: render nothing rather than flash onboarding.
                        settings?.let { AppNav(it, resumeTick) }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

private enum class Screen { Home, Stats, Settings }

@Composable
private fun AppNav(settings: AppSettings, resumeTick: Int) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    if (!settings.onboardingDone) {
        // Setup always ends on Home, also when it was re-run from Settings.
        LaunchedEffect(Unit) { screen = Screen.Home }
        OnboardingScreen(resumeTick = resumeTick, onDone = { screen = Screen.Home })
        return
    }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
    when (screen) {
        Screen.Home -> HomeScreen(
            settings = settings,
            resumeTick = resumeTick,
            onOpenStats = { screen = Screen.Stats },
            onOpenSettings = { screen = Screen.Settings },
        )
        Screen.Stats -> StatsScreen(resumeTick = resumeTick, onBack = { screen = Screen.Home })
        Screen.Settings -> SettingsScreen(
            settings = settings,
            resumeTick = resumeTick,
            onBack = { screen = Screen.Home },
            onRerunOnboarding = { screen = Screen.Home },
        )
    }
}

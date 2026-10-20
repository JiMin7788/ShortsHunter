package com.shortshunter.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shortshunter.app.settings.AppSettings
import com.shortshunter.app.settings.SettingsRepository
import com.shortshunter.app.ui.home.HomeScreen
import com.shortshunter.app.ui.onboarding.OnboardingScreen
import com.shortshunter.app.ui.settings.SettingsScreen

/**
 * Single activity. Navigation is local state: onboarding until [AppSettings.onboardingDone], then Home ⇄ Settings.
 * [resumeTick] increments on every resume so screens re-read permission status after returning from system settings.
 */
class MainActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = SettingsRepository.get(applicationContext)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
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

private enum class Screen { Home, Settings }

@Composable
private fun AppNav(settings: AppSettings, resumeTick: Int) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    if (!settings.onboardingDone) {
        OnboardingScreen(resumeTick = resumeTick, onDone = { screen = Screen.Home })
        return
    }
    when (screen) {
        Screen.Home -> HomeScreen(
            resumeTick = resumeTick,
            onOpenSettings = { screen = Screen.Settings },
            onRerunOnboarding = { screen = Screen.Home },
        )
        Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Home })
    }
}

package com.po4yka.runatal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.rememberNavBackStack
import com.po4yka.runatal.notification.NotificationPublisher
import com.po4yka.runatal.ui.navigation.NavGraph
import com.po4yka.runatal.ui.navigation.QuoteRoute
import com.po4yka.runatal.ui.screens.settings.SettingsViewModel
import com.po4yka.runatal.ui.theme.RunatalTheme
import com.po4yka.runatal.util.AppIconManager
import com.po4yka.runatal.util.AppIconVariant
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Main Activity for Runic Quotes.
 * Uses Jetpack Compose for the UI with Navigation.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    internal lateinit var notificationPublisher: NotificationPublisher

    override fun onResume() {
        super.onResume()
        notificationPublisher.refreshAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RunatalApp()
        }
    }
}

/**
 * Root composable for the Runic Quotes app.
 * Handles theme preferences and navigation.
 */
@Composable
fun RunatalApp() {
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val preferences by settingsViewModel.userPreferences.collectAsStateWithLifecycle()
    val onboardingCompleted by settingsViewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val systemInDarkTheme = isSystemInDarkTheme()
    val context = LocalContext.current

    // Determine dark theme based on preferences
    val darkTheme = when (preferences.themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemInDarkTheme // "system" or default
    }

    LaunchedEffect(preferences.appIconVariant) {
        AppIconManager.apply(
            context = context,
            variant = AppIconVariant.fromPersistedValue(preferences.appIconVariant)
        )
    }

    RunatalTheme(
        darkTheme = darkTheme,
        dynamicColorEnabled = preferences.dynamicColorEnabled,
        themePack = preferences.themePack,
        runicFontScale = preferences.runicFontScale,
        highContrast = preferences.highContrastEnabled,
        reducedMotion = preferences.reducedMotionEnabled
    ) {
        val backStack = rememberNavBackStack(QuoteRoute)
        NavGraph(
            backStack = backStack,
            hasCompletedOnboarding = onboardingCompleted,
            selectedScript = preferences.selectedScript,
            onSelectOnboardingStyle = { script, themePack ->
                settingsViewModel.updateSelectedScript(script)
                settingsViewModel.updateThemePack(themePack)
            },
            onCompleteOnboarding = {
                settingsViewModel.completeOnboarding()
            }
        )
    }
}

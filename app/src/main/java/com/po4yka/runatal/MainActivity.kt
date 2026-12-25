package com.po4yka.runatal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.rememberNavBackStack
import com.po4yka.runatal.notification.NotificationPublisher
import com.po4yka.runatal.ui.navigation.NavGraph
import com.po4yka.runatal.ui.navigation.QuoteRoute
import com.po4yka.runatal.ui.AppViewModel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.po4yka.runatal.util.AppIconManager
import com.po4yka.runatal.ui.theme.RunatalTheme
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

    @Inject
    internal lateinit var iconManager: AppIconManager

    override fun onResume() {
        super.onResume()
        notificationPublisher.refreshAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RunatalApp(iconManager)
        }
    }
}

/**
 * Root composable for the Runic Quotes app.
 * Handles theme preferences and navigation.
 */
@Composable
private fun RunatalApp(iconManager: AppIconManager, viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(QuoteRoute)
    val preferences = state.preferences
    if (state.readFailed || state.writeFailed) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (state.readFailed) "Cannot load settings" else "Cannot save settings") },
            confirmButton = {
                TextButton(onClick = {
                    if (state.readFailed) viewModel.loadPreferences() else viewModel.retryWrite()
                }) { Text("Try again") }
            }
        )
    }
    if (preferences == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val darkTheme = when (preferences.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    LaunchedEffect(preferences.appIconVariant) {
        iconManager.apply(AppIconVariant.fromPersistedValue(preferences.appIconVariant))
    }

    RunatalTheme(
        darkTheme = darkTheme,
        dynamicColorEnabled = preferences.dynamicColorEnabled,
        themePack = preferences.themePack,
        runicFontScale = preferences.runicFontScale,
        highContrast = preferences.highContrastEnabled,
        reducedMotion = preferences.reducedMotionEnabled
    ) {
        NavGraph(
            backStack = backStack,
            hasCompletedOnboarding = preferences.hasCompletedOnboarding,
            selectedScript = preferences.selectedScript,
            onSelectOnboardingStyle = viewModel::chooseStyle,
            onCompleteOnboarding = viewModel::completeOnboarding
        )
    }
}

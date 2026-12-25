package com.po4yka.runatal.ui.screens.notificationsettings

import com.po4yka.runatal.notification.NotificationScheduler
import androidx.compose.ui.res.stringResource
import com.po4yka.runatal.R
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.components.SettingSection
import com.po4yka.runatal.ui.components.toggleStateDescription

@Composable
internal fun NotificationSettingsScreen(
    onNavigateBack: () -> Unit = {},
    viewModel: NotificationSettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var settingsUnavailable by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshSystemAccess()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = viewModel::refreshSystemAccess)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RunicTopBar(navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back_to_settings))
                }
            }) {
                Text(stringResource(R.string.ui_notifications), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                stringResource(
                    R.string.reminder_schedule, NotificationScheduler.MORNING_HOUR, NotificationScheduler.EVENING_HOUR
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            state.deliveryNotice?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            if (!state.permissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Button(onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.ui_allow_notifications))
                }
            }
            SettingItem(
                title = stringResource(R.string.ui_android_notification_settings),
                subtitle = stringResource(R.string.ui_manage_permission_and_individual_notification_channels),
                onClick = {
                    settingsUnavailable = try {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        false
                    } catch (_: ActivityNotFoundException) {
                        true
                    } catch (_: SecurityException) {
                        true
                    }
                }
            )

            if (settingsUnavailable) {
                Text(stringResource(R.string.ui_open_settings_then_apps_runatal_notifications))
            }

            SettingSection(title = stringResource(R.string.ui_reminders)) {
                NotificationToggleItem(
                    title = stringResource(R.string.ui_daily_quote_alert),
                    subtitle = state.reminderText(
                        "Remind me to read today’s quote.", state.dailyQuote, state.dailyAllowed
                    ),
                    checked = state.dailyQuote,
                    onCheckedChange = viewModel::updateDailyQuote
                )
                NotificationToggleItem(
                    title = stringResource(R.string.ui_streak_reminders),
                    subtitle = state.reminderText(
                        "Remind me when my reading streak is at risk.", state.streak, state.streakAllowed
                    ),
                    checked = state.streak,
                    onCheckedChange = viewModel::updateStreak
                )
                NotificationToggleItem(
                    title = "Pack Updates",
                    subtitle = state.reminderText(
                        "Tell me when an update changes a pack.", state.packUpdates, state.packsAllowed
                    ),
                    checked = state.packUpdates,
                    onCheckedChange = viewModel::updatePackUpdates
                )
            }

        }
    }
}

@Composable
private fun NotificationToggleItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingItem(
        title = title,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        checked = checked,
        stateDescription = toggleStateDescription(checked),
        trailing = { Switch(checked = checked, onCheckedChange = null) }
    )
}

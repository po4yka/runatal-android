package com.po4yka.runatal.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.ScriptPicker
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.components.SettingSection
import com.po4yka.runatal.ui.components.selectionStateDescription
import com.po4yka.runatal.ui.components.toggleStateDescription
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import com.po4yka.runatal.util.AppIconVariant
import com.po4yka.runatal.util.rememberHapticFeedback

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToNotifications: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToReferences: () -> Unit = {},
    onNavigateToTranslation: () -> Unit = {},
    onNavigateToPacks: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val writeFailed by viewModel.writeFailed.collectAsStateWithLifecycle()
    if (writeFailed) {
        AlertDialog(
            onDismissRequest = viewModel::dismissWriteError,
            title = { Text("Cannot save settings") },
            text = { Text("Your previous settings are still in use. Please try again.") },
            confirmButton = { TextButton(onClick = viewModel::dismissWriteError) { Text("OK") } }
        )
    }
    val haptics = rememberHapticFeedback()
    val spacing = RunicExpressiveTheme.spacing
    val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            RunicTopBar(navigationIcon = {
                IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            }) { Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.roomy, vertical = spacing.standard),
            verticalArrangement = Arrangement.spacedBy(spacing.roomy)
        ) {
            SettingSection("Reading") {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text("Default script")
                    ScriptPicker(preferences.selectedScript, viewModel::updateSelectedScript)
                }
                ToggleSettingItem(
                    title = stringResource(R.string.settings_show_transliteration_title),
                    subtitle = stringResource(R.string.settings_show_transliteration_subtitle),
                    icon = Icons.Default.Visibility,
                    checked = preferences.showTransliteration,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateShowTransliteration(it)
                    }
                )
                ToggleSettingItem(
                    title = stringResource(R.string.settings_word_by_word_transliteration_title),
                    subtitle = stringResource(
                        if (preferences.showTransliteration) R.string.settings_word_by_word_transliteration_subtitle
                        else R.string.settings_word_needs_original
                    ),
                    icon = Icons.Default.Translate,
                    checked = preferences.showTransliteration && preferences.wordByWordTransliterationEnabled,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateWordByWordTransliterationEnabled(it)
                    }
                )
            }

            ReadingSettings(
                writeFailed = writeFailed,
                preferences = preferences,
                onFontChange = viewModel::updateSelectedFont,
                onSizeChange = viewModel::updateFontSize,
                onDisplayChange = viewModel::updateWidgetDisplayMode,
                onUpdateChange = viewModel::updateWidgetUpdateMode
            )

            SettingSection("Appearance") {
                FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("light" to R.string.settings_light, "dark" to R.string.settings_dark,
                        "system" to R.string.settings_system).forEach { (value, label) ->
                        val active = preferences.themeMode == value
                        Row(
                            Modifier.selectable(active, role = Role.RadioButton) { viewModel.updateThemeMode(value) }
                                .heightIn(min = 48.dp).padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (active) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(label))
                        }
                    }
                }
                ToggleSettingItem(
                    title = stringResource(R.string.settings_dynamic_color_title),
                    subtitle = if (dynamicColorSupported) {
                        "Match system wallpaper (Material You)"
                    } else {
                        stringResource(R.string.settings_dynamic_color_subtitle_unsupported)
                    },
                    icon = Icons.Default.Palette,
                    checked = preferences.dynamicColorEnabled && dynamicColorSupported,
                    enabled = dynamicColorSupported,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateDynamicColorEnabled(it)
                    }
                )
            }

            SettingSection(title = "App icon") {
                AppIconVariant.entries.forEach { variant ->
                    AppIconSettingItem(
                        variant = variant,
                        selected = preferences.appIconVariant == variant.persistedValue,
                        onClick = {
                            haptics.lightToggle()
                            viewModel.updateAppIconVariant(variant.persistedValue)
                        }
                    )
                }
            }

            SettingSection(title = "Reminders") {
                LinkSettingItem(
                    title = "Notification schedule",
                    icon = Icons.Default.Notifications,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToNotifications()
                    }
                )
            }

            SettingSection(title = "Accessibility") {
                ToggleSettingItem(
                    title = stringResource(R.string.settings_large_runes_title),
                    subtitle = "Increase rune size across reading surfaces",
                    icon = Icons.Default.FormatSize,
                    checked = preferences.largeRunesEnabled,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateLargeRunesEnabled(it)
                    }
                )
                ToggleSettingItem(
                    title = stringResource(R.string.settings_high_contrast_title),
                    subtitle = "Increase text and border contrast",
                    icon = Icons.Default.Contrast,
                    checked = preferences.highContrastEnabled,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateHighContrastEnabled(it)
                    }
                )
                ToggleSettingItem(
                    title = stringResource(R.string.settings_reduced_motion_title),
                    subtitle = "Disable rune reveal and screen animations",
                    icon = Icons.Default.SlowMotionVideo,
                    checked = preferences.reducedMotionEnabled,
                    onCheckedChange = {
                        haptics.lightToggle()
                        viewModel.updateReducedMotionEnabled(it)
                    }
                )
            }

            SettingSection(title = "More") {
                LinkSettingItem(
                    title = stringResource(R.string.settings_profile),
                    icon = Icons.Default.Person,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToProfile()
                    }
                )
                LinkSettingItem(
                    title = stringResource(R.string.settings_about),
                    icon = Icons.Default.Info,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToAbout()
                    }
                )
                LinkSettingItem(
                    title = "Rune References",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToReferences()
                    }
                )
                LinkSettingItem(
                    title = "Rune tools",
                    icon = Icons.Default.Translate,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToTranslation()
                    }
                )
                LinkSettingItem(
                    title = "Quote Packs",
                    icon = Icons.Default.Star,
                    onClick = {
                        haptics.lightToggle()
                        onNavigateToPacks()
                    }
                )
            }
        }
    }
}

@Composable
private fun AppIconSettingItem(
    variant: AppIconVariant,
    selected: Boolean,
    onClick: () -> Unit
) {
    SettingItem(
        title = variant.title,
        selected = selected,
        onClick = onClick,
        role = Role.RadioButton,
        stateDescription = selectionStateDescription(selected),
        leadingIcon = { AppIconBadge(variant) }
    )
}

@Composable
private fun ToggleSettingItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingItem(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        onClick = if (enabled) {
            { onCheckedChange(!checked) }
        } else {
            null
        },
        checked = checked,
        stateDescription = toggleStateDescription(checked),
        leadingIcon = { SettingsIconBadge(icon = icon, emphasized = checked) },
        trailing = {
            Switch(checked = checked, enabled = enabled, onCheckedChange = null)
        }
    )
}

@Composable
private fun LinkSettingItem(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val iconSizes = RunicExpressiveTheme.icons
    SettingItem(
        title = title,
        onClick = onClick,
        leadingIcon = { SettingsIconBadge(icon = icon) },
        trailing = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSizes.standard)
            )
        }
    )
}

@Composable
private fun AppIconBadge(variant: AppIconVariant) {
    val controls = RunicExpressiveTheme.controls
    Box(
        modifier = Modifier
            .size(controls.leadingBadgeLarge)
            .background(
                color = colorResource(id = variant.backgroundColorRes),
                shape = RunicExpressiveTheme.shapes.segment
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = variant.foregroundDrawableRes),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector, emphasized: Boolean = false) {
    Icon(icon, null,
        tint = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}

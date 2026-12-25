package com.po4yka.runatal.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.model.WidgetDisplayMode
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.components.SettingSection
import com.po4yka.runatal.ui.components.selectionStateDescription
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import kotlin.math.roundToInt

private val futharkFonts = mapOf(
    "noto" to "Noto Sans Runic",
    "babelstone" to "BabelStone Runic",
    "babelstone_ruled" to "BabelStone Runic Ruled"
)

@Composable
internal fun ReadingSettings(
    preferences: UserPreferences,
    writeFailed: Boolean,
    onFontChange: (String) -> Unit,
    onSizeChange: (Float) -> Unit,
    onDisplayChange: (WidgetDisplayMode) -> Unit,
    onUpdateChange: (WidgetUpdateMode) -> Unit
) {
    SettingSection(title = "Futhark font", subtitle = "Cirth uses its own font.") {
        futharkFonts.forEach { (key, name) ->
            PreferenceChoice(name, preferences.selectedFont == key) { onFontChange(key) }
        }
    }

    // Keep one state: the state stores the drag position, so a new instance would break a drag in progress.
    val scaleState = remember {
        SliderState(value = preferences.fontSize, steps = 6, trackRange = 0.8f..1.5f)
    }
    // A rejected write leaves the stored size unchanged, so also restore it when the error appears.
    LaunchedEffect(preferences.fontSize, writeFailed) { scaleState.value = preferences.fontSize }
    SettingSection(title = "Rune size", subtitle = "${(scaleState.value * 100).roundToInt()}% before Large Runes") {
        Slider(
            state = scaleState,
            onValueChange = { scaleState.value = it },
            onValueChangeFinished = { onSizeChange(scaleState.value) },
            modifier = Modifier
                .padding(horizontal = RunicExpressiveTheme.spacing.comfortable)
                .semantics { contentDescription = "Rune size" }
        )
    }

    val display = WidgetDisplayMode.fromPersistedValue(preferences.widgetDisplayMode)
    SettingSection(title = "Widget content") {
        WidgetDisplayMode.entries.forEach { mode ->
            PreferenceChoice(mode.displayName, display == mode, mode.subtitle) { onDisplayChange(mode) }
        }
    }
    val update = WidgetUpdateMode.fromPersistedValue(preferences.widgetUpdateMode)
    SettingSection(title = "Widget updates") {
        WidgetUpdateMode.entries.forEach { mode ->
            PreferenceChoice(mode.displayName, update == mode, mode.subtitle) { onUpdateChange(mode) }
        }
    }
}

@Composable
private fun PreferenceChoice(
    title: String,
    selected: Boolean,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    SettingItem(
        title = title,
        subtitle = subtitle,
        selected = selected,
        role = Role.RadioButton,
        stateDescription = selectionStateDescription(selected),
        onClick = onClick
    )
}

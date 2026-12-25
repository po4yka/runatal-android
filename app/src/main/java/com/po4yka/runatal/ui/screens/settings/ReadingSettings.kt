package com.po4yka.runatal.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.po4yka.runatal.data.preferences.UserPreferences
import com.po4yka.runatal.data.preferences.WidgetDisplayMode
import com.po4yka.runatal.data.preferences.WidgetUpdateMode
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

    var scale by remember(preferences.fontSize) { mutableFloatStateOf(preferences.fontSize) }
    SettingSection(title = "Rune size", subtitle = "${(scale * 100).roundToInt()}% before Large Runes") {
        Slider(
            value = scale,
            onValueChange = { scale = it },
            onValueChangeFinished = { onSizeChange(scale) },
            valueRange = 0.8f..1.5f,
            steps = 6,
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

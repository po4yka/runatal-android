package com.po4yka.runatal.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.po4yka.runatal.R
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.model.WidgetDisplayMode
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.components.SettingSection
import com.po4yka.runatal.ui.components.selectionStateDescription
import com.po4yka.runatal.ui.theme.LocalRunicFontScale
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
    ReadingControls(preferences, writeFailed, onFontChange, onSizeChange)

    val display = WidgetDisplayMode.fromPersistedValue(preferences.widgetDisplayMode)
    SettingSection(title = stringResource(R.string.ui_widget_content)) {
        WidgetDisplayMode.entries.forEach { mode ->
            PreferenceChoice(mode.displayName, display == mode, mode.subtitle) { onDisplayChange(mode) }
        }
    }
    val update = WidgetUpdateMode.fromPersistedValue(preferences.widgetUpdateMode)
    SettingSection(title = stringResource(R.string.ui_widget_updates)) {
        WidgetUpdateMode.entries.forEach { mode ->
            PreferenceChoice(mode.displayName, update == mode, mode.subtitle) { onUpdateChange(mode) }
        }
    }
}

@Composable
internal fun ReadingControls(
    preferences: UserPreferences,
    writeFailed: Boolean,
    onFontChange: (String) -> Unit,
    onSizeChange: (Float) -> Unit,
    sample: String? = null
) {

    // Keep one state: the state stores the drag position, so a new instance would break a drag in progress.
    val scaleState = remember {
        SliderState(value = preferences.fontSize, steps = 6, trackRange = 0.8f..1.5f)
    }
    LaunchedEffect(preferences.fontSize, writeFailed) { scaleState.value = preferences.fontSize }
    val scale = preferences.copy(fontSize = scaleState.value).runicFontScale
    val percent = "${(scaleState.value * 100).roundToInt()}%"
    val size = if (preferences.largeRunesEnabled) {
        "$percent · ${(scale * 100).roundToInt()}% with Large Runes"
    } else {
        percent
    }
    val sizeLabel = stringResource(R.string.rune_size)
    SettingSection(title = sizeLabel, subtitle = size) {
        CompositionLocalProvider(LocalRunicFontScale provides scale) {
            val word = sample?.split(" ")?.firstOrNull { it.length in 3..8 }
                ?: sample?.take(6)?.trim()?.ifEmpty { null }
            val script = if (word == null) RunicScript.ELDER_FUTHARK else preferences.selectedScript
            RunicText(
                word ?: "ᚠᚢᚦᚨᚱᚲ", font = preferences.selectedFont, script = script,
                modifier = Modifier.padding(horizontal = 8.dp).testTag("size_sample").clearAndSetSemantics { },
                fontSize = 28.sp, overrideLineHeight = 42.sp
            )
        }
        Slider(
            state = scaleState,
            onValueChange = { scaleState.value = it },
            onValueChangeFinished = { onSizeChange(scaleState.value) },
            modifier = Modifier
                .padding(horizontal = RunicExpressiveTheme.spacing.comfortable)
                .semantics { contentDescription = sizeLabel }
        )
    }
    SettingSection(title = stringResource(R.string.ui_futhark_font),
        subtitle = stringResource(R.string.ui_cirth_uses_its_own_font)) {
        futharkFonts.forEach { (key, name) ->
            SettingItem(
                title = name, selected = preferences.selectedFont == key,
                role = Role.RadioButton, onClick = { onFontChange(key) },
                leadingIcon = {
                    CompositionLocalProvider(LocalRunicFontScale provides 1f) {
                        RunicText("ᚠᚢᚦ", font = key, script = RunicScript.ELDER_FUTHARK,
                            modifier = Modifier.clearAndSetSemantics { },
                            fontSize = 19.sp, overrideLineHeight = 30.sp)
                    }
                }
            )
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

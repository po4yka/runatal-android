package com.po4yka.runatal.ui.screens.quote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.components.toggleStateDescription
import com.po4yka.runatal.ui.screens.settings.ReadingControls
import com.po4yka.runatal.ui.screens.settings.SettingsViewModel
import com.po4yka.runatal.ui.theme.RunicTextRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingOptions(
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    sample: String?,
    settings: SettingsViewModel = hiltViewModel()
) {
    val preferences by settings.userPreferences.collectAsStateWithLifecycle()
    val writeFailed by settings.writeFailed.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text("Reading", style = MaterialTheme.typography.headlineSmall)
                TextButton(modifier = Modifier.testTag("tab_settings"), onClick = {
                    onDismiss()
                    onSettings()
                }) { Text("All settings") }
            }
            SettingItem(
                title = "Show original", checked = preferences.showTransliteration,
                stateDescription = toggleStateDescription(preferences.showTransliteration),
                onClick = { settings.updateShowTransliteration(!preferences.showTransliteration) },
                trailing = { Switch(checked = preferences.showTransliteration, onCheckedChange = null) }
            )
            if (writeFailed) {
                TextButton(onClick = settings::dismissWriteError) { Text("Could not save settings. Dismiss") }
            }
            ReadingControls(preferences, writeFailed, settings::updateSelectedFont, settings::updateFontSize, sample)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScriptComparison(
    content: QuoteShareContent,
    onScript: (RunicScript) -> Unit,
    changesDefault: Boolean,
    model: ScriptComparisonViewModel = hiltViewModel(),
    settings: SettingsViewModel = hiltViewModel()
) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) {
        Text(content.script.displayName)
        Icon(Icons.Default.KeyboardArrowDown, "Compare scripts")
    }
    if (!open) return
    LaunchedEffect(content.quote) { model.compare(content.quote) }
    val versions by model.uiState.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = { open = false }, sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp).selectableGroup()) {
            Text("Compare scripts", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (changesDefault) "Changes Today and your widget."
                else "Applies to this quote only.",
                Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium
            )
            Text(content.textLatin, style = MaterialTheme.typography.titleLarge)
            RunicScript.entries.forEach { script ->
                val active = content.script == script
                val version = versions[script]
                HorizontalDivider(Modifier.padding(top = 12.dp))
                Column(Modifier.fillMaxWidth().selectable(
                    selected = active, enabled = version?.isAvailable == true, role = Role.RadioButton
                ) {
                    onScript(script)
                    open = false
                }.padding(vertical = 12.dp)) {
                    Row {
                        Text(if (script == RunicScript.CIRTH) "Cirth · Tolkien" else script.displayName,
                            modifier = Modifier.weight(1f))
                        if (active) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    when {
                        !versions.containsKey(script) -> Text("Preparing…")
                        version == null || !version.isAvailable -> Text("No verified output")
                        else -> RunicText(version.glyphOutput, script = script, font = content.font,
                            role = RunicTextRole.EditorPreview, accessibilityText = version.label)
                    }
                }
            }
            if (!changesDefault) {
                TextButton(enabled = versions[content.script]?.isAvailable == true, onClick = {
                    settings.updateSelectedScript(content.script)
                    open = false
                }) { Text("Make ${content.script.displayName} the default") }
            }
        }
    }
}

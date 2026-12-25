package com.po4yka.runatal.ui.screens.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import com.po4yka.runatal.ui.components.EditionHeader
import com.po4yka.runatal.ui.components.LakeIllustration
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicText

/**
 * Compare a word from the first reading before choosing a script.
 */
@Composable
internal fun OnboardingScreen(
    selectedScript: RunicScript,
    onChooseStyle: (RunicScript, String) -> Unit,
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val daily by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingContent(selectedScript, onChooseStyle, onComplete, daily)
}

@Composable
internal fun OnboardingContent(
    selectedScript: RunicScript,
    onChooseStyle: (RunicScript, String) -> Unit,
    onComplete: () -> Unit,
    daily: Quote?
) {
    val example = remember(daily) {
        Regex("\\b[A-Za-z]{3,9}\\b").findAll(daily?.textLatin.orEmpty()).map { it.value }
            .maxByOrNull { it.length } ?: "wander"
    }
    Column(
        Modifier.fillMaxSize().testTag("onboarding_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.weight(1f).widthIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            EditionHeader()
            LakeIllustration()
            Column(Modifier.padding(horizontal = 22.dp).selectableGroup()) {
                Text(
                    "Choose a script", Modifier.padding(top = 12.dp).semantics { heading() },
                    style = MaterialTheme.typography.displaySmall
                )
                daily?.let {
                    Text(it.textLatin, Modifier.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.titleLarge)
                    Text(it.author, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(20.dp))
                ReadingLabel("“$example” in each script")
                RunicScript.entries.forEach { script ->
                    val active = script == selectedScript
                    val sample = remember(script, example) {
                        onboardingTransliterationFactory.transliterate(example, script)
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                    Row(
                        Modifier.fillMaxWidth().testTag("onboarding_${script.name.lowercase()}_card")
                            .selectable(active, role = Role.RadioButton) {
                            onChooseStyle(script, script.themePack())
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(if (script == RunicScript.CIRTH) "Cirth · Tolkien" else script.displayName)
                            RunicText(sample, script = script, fontSize = 24.sp,
                                overrideLineHeight = 36.sp, accessibilityText = example)
                        }
                        if (active) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text("You can change the script at any time.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = onComplete, shape = MaterialTheme.shapes.small,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(20.dp).heightIn(min = 52.dp)
                .testTag("onboarding_finish_button")
        ) { Text(stringResource(R.string.start_reading)) }
    }
}

private fun RunicScript.themePack() = when (this) {
    RunicScript.ELDER_FUTHARK -> "stone"
    RunicScript.YOUNGER_FUTHARK -> "night_ink"
    RunicScript.CIRTH -> "parchment"
}

private val onboardingTransliterationFactory = TransliterationFactory(
    elderFutharkTransliterator = ElderFutharkTransliterator(),
    youngerFutharkTransliterator = YoungerFutharkTransliterator(),
    cirthTransliterator = CirthTransliterator()
)

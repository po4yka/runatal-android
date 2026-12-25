package com.po4yka.runatal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.RuneReference
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.ui.screens.references.WordStudyViewModel
import com.po4yka.runatal.ui.screens.references.isCirthCatalogueEntry
import com.po4yka.runatal.ui.screens.references.readingMeaning

/** Select a word in place, then inspect one of its verified glyphs. */
@Composable
internal fun WordByWordBreakdown(
    wordPairs: List<WordTransliterationPair>,
    selectedScript: RunicScript,
    selectedFont: String,
    onOpenRune: (Long, RuneExample) -> Unit,
    modifier: Modifier = Modifier,
    variant: YoungerFutharkVariant = YoungerFutharkVariant.DEFAULT,
    direct: Boolean = true,
    viewModel: WordStudyViewModel = hiltViewModel()
) {
    var picked by rememberSaveable(wordPairs, selectedScript) { mutableIntStateOf(0) }
    val references by viewModel.uiState.collectAsStateWithLifecycle()
    Column(modifier.selectableGroup()) {
        if (direct) {
            ReadingLabel("Word ${picked + 1} of ${wordPairs.size}", Modifier.padding(vertical = 10.dp))
        }
        HorizontalDivider()
        wordPairs.forEachIndexed { index, word ->
            val active = index == picked && direct
            WordLine(word, selectedScript, selectedFont, active, direct, index) { picked = index }
            if (active) {
                val letters = remember(word, selectedScript, variant) {
                    viewModel.letters(word, selectedScript, variant)
                }
                var position by rememberSaveable(index, word, variant, selectedScript) { mutableIntStateOf(0) }
                val current = letters.getOrNull(position) ?: letters.firstOrNull()
                if (current != null) {
                    FlowRow(Modifier.fillMaxWidth().selectableGroup()) {
                        letters.forEachIndexed { i, rune ->
                            val name = references.lookup(selectedScript, rune.glyph)?.name
                            RuneChoice(
                                selectedScript, selectedFont, rune.glyph, rune.source,
                                "${name ?: "Sign"}, ${i + 1} of ${letters.size}", rune == current
                            ) { position = i }
                        }
                    }
                    val reference = references.lookup(selectedScript, current.glyph)
                    when {
                        reference != null -> TextButton(
                            modifier = Modifier.fillMaxWidth().testTag("word_reference"),
                            onClick = {
                                val example = RuneExample(
                                    word.sourceToken, word.runicToken, current.glyphStart,
                                    current.sourceStart, current.source.length
                                )
                                onOpenRune(reference.id, example)
                            }
                        ) {
                            ReferenceLabel(reference, Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open rune")
                        }
                        references.loading -> Text("Loading reference…")
                        references.failed -> Text("Could not load the rune reference.")
                        else -> Text("No matching entry for this form.", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text("No verified letter matches.", Modifier.padding(vertical = 12.dp))
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ReferenceLabel(reference: RuneReference, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(reference.name, style = MaterialTheme.typography.titleLarge)
        val hint = if (!reference.isCirthCatalogueEntry) {
            "/${reference.pronunciation}/ · ${reference.meaning}"
        } else {
            reference.readingMeaning
        }
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WordLine(
    word: WordTransliterationPair,
    script: RunicScript,
    font: String,
    active: Boolean,
    interactive: Boolean,
    index: Int,
    select: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = if (interactive) Modifier.selectable(active, role = Role.RadioButton, onClick = select)
        else Modifier
    Row(
        Modifier.fillMaxWidth().testTag("word_$index")
            .background(if (active) colors.primaryContainer else colors.surface)
            .then(interaction).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val ink = if (active) colors.onPrimaryContainer else colors.onSurface
        Text(word.sourceToken, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = ink)
        RunicText(
            text = word.runicToken, font = font, script = script, modifier = Modifier.weight(1.3f),
            fontSize = 23.sp, overrideLineHeight = 32.sp, textAlign = TextAlign.End, color = ink,
            accessibilityText = script.displayName
        )
    }
}

@Composable
private fun RuneChoice(
    script: RunicScript,
    font: String,
    glyph: String,
    source: String,
    label: String,
    active: Boolean,
    select: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(min = 48.dp).selectable(active, role = Role.RadioButton, onClick = select)
            .background(if (active) colors.primaryContainer else colors.surface)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RunicText(
            text = glyph, font = font, script = script, modifier = Modifier.clearAndSetSemantics { },
            fontSize = 28.sp, overrideLineHeight = 42.sp,
            color = if (active) colors.onPrimaryContainer else colors.onSurface
        )
        Text(source, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        if (active) HorizontalDivider(Modifier.width(44.dp), thickness = 2.dp, color = colors.primary)
    }
}

/**
 * Compact toggle chip for the local word-by-word presentation override.
 */
@Composable
fun WordByWordModeToggleChip(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    RunicChoiceChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics {
            contentDescription = if (selected) {
                "Show full transliteration"
            } else {
                "Show word-by-word transliteration"
            }
        },
        role = Role.Switch,
        stateDescription = toggleStateDescription(selected),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) { contentColor ->
        Text(
            text = "Words",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = contentColor
        )
    }
}

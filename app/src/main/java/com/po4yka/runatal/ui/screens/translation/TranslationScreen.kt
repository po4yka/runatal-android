@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.screens.translation

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.res.stringResource
import com.po4yka.runatal.R
import com.po4yka.runatal.ui.util.CollectWhileResumed
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.QuoteInputPolicy
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.segmentLabel
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.TranslationProvenanceEntry
import com.po4yka.runatal.domain.translation.TranslationResolutionStatus
import com.po4yka.runatal.domain.translation.TranslationTokenBreakdown
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.translation.label
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import com.po4yka.runatal.ui.components.ReadingTabs
import com.po4yka.runatal.ui.components.RunicActionButton
import com.po4yka.runatal.ui.components.RunicActionButtonStyle
import com.po4yka.runatal.ui.components.RunicArticleLinkCard
import com.po4yka.runatal.ui.components.RunicInputCard
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.components.WordByWordBreakdown
import com.po4yka.runatal.ui.components.WordByWordModeToggleChip
import com.po4yka.runatal.ui.components.glyphCountLabel
import com.po4yka.runatal.ui.components.runicActionButtonColors
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.ui.theme.RunicTextRole
import com.po4yka.runatal.util.takeUtf16Budget
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
internal fun TranslationScreen(
    draftText: String = "",
    draftAuthor: String = "",
    onOpenRune: (Long, RuneExample) -> Unit,
    onNavigateBack: () -> Unit = {},
    onNavigateToAccuracyContext: () -> Unit = {},
    viewModel: TranslationViewModel = hiltViewModel()
) {
    val renderedState by viewModel.uiState.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val uiState = renderedState.forInput(inputText)
    // The ViewModel restores the text. After that, edits start only here, so that a late update cannot undo typing.
    val inputState = remember(viewModel) { TextFieldState(inputText) }
    var author by rememberSaveable { mutableStateOf("") }
    val authorError = author.trim().takeIf { it.isNotEmpty() }?.let(QuoteInputPolicy::authorError)
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val showHistoricalBreakdown = uiState.wordByWordEnabled &&
        uiState.translationMode == TranslationMode.TRANSLATE &&
        uiState.tokenBreakdown.isNotEmpty()
    val showTransliterationBreakdown = uiState.wordByWordEnabled && uiState.wordBreakdown.isNotEmpty()

    LaunchedEffect(viewModel, inputState) {
        snapshotFlow { inputState.text.toString() }.collect(viewModel::updateInputText)
    }

    CollectWhileResumed(viewModel.events) { event ->
        when (event) {
            is TranslationEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        }
    }

    Scaffold(
        topBar = {
            TranslationTopBar(onNavigateBack = onNavigateBack)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (uiState.translateFeatureEnabled) {
                TranslationModeSelector(
                    selectedMode = uiState.translationMode,
                    onSelectMode = viewModel::selectMode
                )
            }

            TranslationScriptSelector(
                selectedScript = uiState.selectedScript,
                translationMode = uiState.translationMode,
                onSelectScript = viewModel::selectScript
            )

            if (uiState.translationMode == TranslationMode.TRANSLATE) {
                TranslationFidelitySelector(
                    selectedFidelity = uiState.selectedFidelity,
                    onSelectFidelity = viewModel::selectFidelity
                )
            }

            if (uiState.selectedScript == RunicScript.YOUNGER_FUTHARK) {
                YoungerVariantSelector(
                    selectedVariant = uiState.selectedYoungerVariant,
                    onSelectVariant = viewModel::selectYoungerVariant
                )
            }

            ImportDraft(draftText, inputText) {
                inputState.setTextAndPlaceCursorAtEnd(draftText)
                author = author.ifEmpty { draftAuthor }
            }
            TranslationSectionLabel("English text")

            TranslationInputCard(
                state = inputState,
                focusRequester = focusRequester
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            if (uiState.resolutionStatus != TranslationResolutionStatus.UNAVAILABLE) {
                TranslationOutputHeader(
                    title = uiState.outputTitle(),
                    hasOutput = uiState.transliteratedText.isNotBlank(),
                    canStudy = uiState.wordBreakdown.isNotEmpty() || uiState.tokenBreakdown.isNotEmpty(),
                    wordByWordEnabled = uiState.wordByWordEnabled,
                    onToggleWordByWord = viewModel::toggleWordByWordMode,
                    onCopy = {
                        copyToClipboard(context, uiState.transliteratedText)
                        scope.launch {
                            snackbarHostState.showSnackbar("Copied to clipboard")
                        }
                    }
                )
            }

            TranslationOutputCard(
                outputText = uiState.transliteratedText,
                accessibilityText = uiState.inputText,
                translationMode = uiState.translationMode,
                selectedScript = uiState.selectedScript,
                selectedFont = uiState.selectedFont,
                glyphCount = uiState.outputGlyphCount,
                errorMessage = uiState.errorMessage,
                resolutionStatus = uiState.resolutionStatus,
                translationTrackLabel = uiState.translationTrackLabel,
                unavailableExplanation = uiState.unavailableExplanation
            )

            TranslationAuthor(uiState, author, authorError) { author = it }
            TranslationActionRow(
                hasInput = uiState.inputText.isNotBlank(),
                isSaving = uiState.isSaving,
                canSave = uiState.canSave && authorError == null,
                onCycleScript = viewModel::cycleScript,
                onFocusInput = {
                    focusRequester.requestFocus()
                },
                onClear = {
                    focusManager.clearFocus(force = true)
                    inputState.clearText()
                    author = ""
                    viewModel.clearInput()
                },
                onSave = {
                    focusManager.clearFocus(force = true)
                    viewModel.saveToLibrary(author)
                }
            )

            if (uiState.translationMode == TranslationMode.TRANSLATE) {
                HistoricalTranslationMetaSection(
                    normalizedForm = uiState.normalizedForm,
                    diplomaticForm = uiState.diplomaticForm,
                    confidence = uiState.confidence,
                    notes = uiState.notes,
                    resolutionStatus = uiState.resolutionStatus,
                    unresolvedTokens = uiState.unresolvedTokens,
                    provenance = uiState.provenance,
                    fallbackSuggestion = uiState.fallbackSuggestion,
                    derivationKindLabel = uiState.derivationKindLabel,
                    unavailableExplanation = uiState.unavailableExplanation
                )
            }

            if (showHistoricalBreakdown) {
                TranslationTokenBreakdownSection(
                    tokenBreakdown = uiState.tokenBreakdown,
                    selectedScript = uiState.selectedScript,
                    selectedFont = uiState.selectedFont
                )
            } else if (showTransliterationBreakdown) {
                TranslationWordByWordSection(
                    onOpenRune = onOpenRune,
                    variant = uiState.selectedYoungerVariant,
                    wordPairs = uiState.wordBreakdown,
                    selectedScript = uiState.selectedScript,
                    selectedFont = uiState.selectedFont
                )
            }

            AccuracyContextLink(
                onClick = onNavigateToAccuracyContext
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ImportDraft(draft: String, input: String, onImport: () -> Unit) {
    if (draft.isNotBlank() && input.isEmpty() && draft.length <= QuoteInputPolicy.MAX_QUOTE_LENGTH) {
        TextButton(onClick = onImport) { Text(stringResource(R.string.use_write_draft)) }
    }
}

@Composable
private fun TranslationAuthor(state: TranslationUiState, value: String, error: String?, onEdit: (String) -> Unit) {
    if (state.canSave) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= QuoteInputPolicy.MAX_AUTHOR_LENGTH) onEdit(it) },
            modifier = Modifier.fillMaxWidth().testTag("translation_author"),
            label = { Text(stringResource(R.string.tools_author)) },
            placeholder = { Text("Runatal") }, singleLine = true, enabled = !state.isSaving,
            isError = error != null,
            supportingText = { Text(error ?: stringResource(R.string.tools_author_hint)) }
        )
    }
}

@Composable
private fun TranslationTopBar(onNavigateBack: () -> Unit) {
    RunicTopBar(
        navigationIcon = {
            RunicTopBarIconAction(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onNavigateBack
            )
        },
        titleContent = {
            Text(
                text = "Rune tools",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
    )
}

@Composable
private fun TranslationModeSelector(
    selectedMode: TranslationMode,
    onSelectMode: (TranslationMode) -> Unit
) {
    ReadingTabs(
        TranslationMode.entries, selectedMode, onSelectMode,
        label = { if (it == TranslationMode.TRANSLITERATE) "Transliterate" else "Translate" },
        modifier = Modifier.testTag("translation_mode_selector"),
        tag = { "translation_mode_${it.name.lowercase()}" }
    )
}

@Composable
private fun TranslationScriptSelector(
    selectedScript: RunicScript,
    translationMode: TranslationMode,
    onSelectScript: (RunicScript) -> Unit
) {
    ReadingTabs(
        RunicScript.entries, selectedScript, onSelectScript,
        label = {
            if (translationMode == TranslationMode.TRANSLATE && it == RunicScript.CIRTH) "Erebor"
            else it.segmentLabel
        },
        modifier = Modifier.testTag("translation_script_selector"),
        tag = { "translation_script_${it.name.lowercase()}" }
    )
}

@Composable
private fun TranslationFidelitySelector(
    selectedFidelity: TranslationFidelity,
    onSelectFidelity: (TranslationFidelity) -> Unit
) {
    TranslationSectionLabel("Historical fidelity")
    ReadingTabs(
        TranslationFidelity.entries, selectedFidelity, onSelectFidelity,
        label = { it.name.lowercase().replaceFirstChar(Char::titlecase) },
        modifier = Modifier.testTag("translation_fidelity_selector"),
        tag = { "translation_fidelity_${it.name.lowercase()}" }
    )
}

@Composable
private fun YoungerVariantSelector(
    selectedVariant: YoungerFutharkVariant,
    onSelectVariant: (YoungerFutharkVariant) -> Unit
) {
    TranslationSectionLabel("Younger Futhark variant")
    ReadingTabs(
        YoungerFutharkVariant.entries, selectedVariant, onSelectVariant,
        label = { it.label },
        modifier = Modifier.testTag("translation_variant_selector"),
        tag = { "translation_variant_${it.name.lowercase()}" }
    )
}

@Composable
private fun TranslationSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = 2.dp)
            .semantics { heading() }
    )
}

/** Trim a paste only within the inserted range. Never delete a pre-existing suffix. */
private val quoteLengthLimit = InputTransformation {
    val excess = length - QuoteInputPolicy.MAX_QUOTE_LENGTH
    if (excess > 0) {
        if (changes.changeCount != 1) {
            revertAllChanges()
        } else {
            val range = changes.getRange(0)
            val inserted = asCharSequence().subSequence(range.min, range.max).toString()
            val kept = inserted.takeUtf16Budget((inserted.length - excess).coerceAtLeast(0))
            if (kept.isEmpty()) revertAllChanges() else delete(range.min + kept.length, range.max)
        }
    }
}

@Composable
private fun TranslationInputCard(
    state: TextFieldState,
    focusRequester: FocusRequester
) {
    val text = state.text
    val characterCount = text.length
    RunicInputCard(
        borderWidth = 1.5.dp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BasicTextField(
                state = state,
                inputTransformation = quoteLengthLimit,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("translation_input_text")
                    .semantics {
                        contentDescription = "English text input"
                        stateDescription = "$characterCount of 280 characters"
                    },
                textStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 4),
                decorator = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        if (text.isBlank()) {
                            Text(
                                text = "Enter English text",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                }
            )

            Text(
                text = "$characterCount / 280",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

private fun TranslationUiState.outputTitle(): String = when {
    inputText.isBlank() -> "Runic output"
    translationMode == TranslationMode.TRANSLATE -> translationTrackLabel.ifBlank { "$scriptDisplayName translation" }
    else -> scriptDisplayName
}

@Composable
private fun TranslationOutputHeader(
    title: String,
    hasOutput: Boolean,
    canStudy: Boolean,
    wordByWordEnabled: Boolean,
    onToggleWordByWord: () -> Unit,
    onCopy: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (hasOutput) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canStudy) WordByWordModeToggleChip(
                    selected = wordByWordEnabled,
                    enabled = hasOutput,
                    onClick = onToggleWordByWord,
                    modifier = Modifier.testTag("translation_word_by_word_toggle")
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onCopy)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TranslationOutputCard(
    outputText: String,
    accessibilityText: String,
    translationMode: TranslationMode,
    selectedScript: RunicScript,
    selectedFont: String,
    glyphCount: Int,
    errorMessage: String?,
    resolutionStatus: TranslationResolutionStatus?,
    translationTrackLabel: String,
    unavailableExplanation: String?
) {
    Column(Modifier.fillMaxWidth().testTag("translation_output_card")) {
        when {
            errorMessage != null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (translationMode == TranslationMode.TRANSLATE) {
                        "Historical translation failed"
                    } else {
                        "Transliteration failed"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            outputText.isBlank() && resolutionStatus == TranslationResolutionStatus.UNAVAILABLE -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${translationTrackLabel.ifBlank { "Historical translation" }} unavailable",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = unavailableExplanation
                        ?: "This strict request does not have a defensible historical " +
                        "result yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            outputText.isBlank() -> Text(
                if (accessibilityText.isBlank()) "Enter a word to see its runes."
                else "No runes to display.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            else -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RunicText(
                    text = outputText,
                    font = selectedFont,
                    script = selectedScript,
                    role = RunicTextRole.TranslationResult,
                    accessibilityText = accessibilityText,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                    Text(
                        text = glyphCountLabel(glyphCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoricalTranslationMetaSection(
    normalizedForm: String,
    diplomaticForm: String,
    confidence: Float?,
    notes: List<String>,
    resolutionStatus: TranslationResolutionStatus?,
    unresolvedTokens: List<String>,
    provenance: List<TranslationProvenanceEntry>,
    fallbackSuggestion: String?,
    derivationKindLabel: String,
    unavailableExplanation: String?
) {
    val hasNoMetadata = normalizedForm.isBlank() &&
        diplomaticForm.isBlank() &&
        confidence == null &&
        notes.isEmpty() &&
        resolutionStatus == null &&
        unresolvedTokens.isEmpty() &&
        provenance.isEmpty() &&
        fallbackSuggestion == null &&
        derivationKindLabel.isBlank() &&
        unavailableExplanation == null
    if (hasNoMetadata) {
        return
    }

    Column(Modifier.fillMaxWidth().testTag("translation_meta_section")) {
        HorizontalDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (resolutionStatus != TranslationResolutionStatus.UNAVAILABLE) {
                TranslationStatusRow(
                    resolutionStatus = resolutionStatus,
                    confidence = confidence,
                    derivationKindLabel = derivationKindLabel
                )
                if (confidence != null) {
                    Text(
                        text = "This heuristic summarizes local evidence and rule coverage. " +
                            "It is not a measured probability of correctness.",
                        modifier = Modifier.testTag("translation_score_context"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TranslationLayersSection(
                normalizedForm = normalizedForm,
                diplomaticForm = diplomaticForm,
                unresolvedTokens = unresolvedTokens,
                fallbackSuggestion = fallbackSuggestion
            )
            val additionalNotes = notes.filterNot { note ->
                note.removeSuffix(" for this phrase.").trimEnd('.') == unavailableExplanation?.trimEnd('.')
            }
            NotesSection(notes = additionalNotes)
            ProvenanceSection(provenance = provenance)
        }
    }
}

@Composable
private fun TranslationStatusRow(
    resolutionStatus: TranslationResolutionStatus?,
    confidence: Float?,
    derivationKindLabel: String
) {
    if (resolutionStatus != null || derivationKindLabel.isNotBlank()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag("translation_status_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                resolutionStatus?.let { status ->
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (derivationKindLabel.isNotBlank()) {
                    Text(
                        text = derivationKindLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            confidence?.let { value ->
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Heuristic score",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "%.2f / 1".format(Locale.ROOT, value),
                        modifier = Modifier.testTag("translation_heuristic_score"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TranslationLayersSection(
    normalizedForm: String,
    diplomaticForm: String,
    unresolvedTokens: List<String>,
    fallbackSuggestion: String?
) {
    if (normalizedForm.isNotBlank()) {
        TranslationLayerRow(
            title = "Normalized form",
            body = normalizedForm
        )
    }

    if (diplomaticForm.isNotBlank()) {
        TranslationLayerRow(
            title = "Diplomatic form",
            body = diplomaticForm
        )
    }

    if (unresolvedTokens.isNotEmpty()) {
        TranslationLayerRow(
            title = "Unavailable tokens",
            body = unresolvedTokens.joinToString(", ")
        )
    }

    fallbackSuggestion?.let { suggestion ->
        TranslationLayerRow(
            title = "Suggested fallback",
            body = suggestion
        )
    }
}

private val grammaticalForm = Regex(
    """\b(?:PRESENT|PAST|DEFINITE|NOMINATIVE|ACCUSATIVE|DATIVE|GENITIVE)[_ ][A-Z0-9_]+\b"""
)

internal fun readableGrammarNote(note: String): String = grammaticalForm.replace(note) { match ->
    match.value.split('_', ' ').joinToString(", ") { term ->
        when (term) {
            "1" -> "first person"
            "2" -> "second person"
            "3" -> "third person"
            else -> term.lowercase(Locale.ROOT)
        }
    }
}

@Composable
private fun NotesSection(notes: List<String>) {
    if (notes.isEmpty()) {
        return
    }

    Column(Modifier.testTag("translation_notes_section"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TranslationSectionLabel("Notes")
        notes.forEach { note ->
            Text(readableGrammarNote(note), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ProvenanceSection(provenance: List<TranslationProvenanceEntry>) {
    if (provenance.isEmpty()) return
    Column(Modifier.testTag("translation_provenance_section"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider()
        TranslationSectionLabel("Sources")
        provenance.forEach { entry ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.role,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (entry.detail != null || entry.referenceId != null) {
                    var expanded by rememberSaveable(entry.referenceId, entry.detail) { mutableStateOf(false) }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(stringResource(if (expanded) R.string.hide_citation else R.string.show_citation))
                    }
                    if (expanded) {
                        entry.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        entry.referenceId?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationLayerRow(
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TranslationWordByWordSection(
    wordPairs: List<WordTransliterationPair>,
    selectedScript: RunicScript,
    selectedFont: String,
    onOpenRune: (Long, RuneExample) -> Unit,
    variant: YoungerFutharkVariant
) {
    WordByWordBreakdown(
        wordPairs, selectedScript, selectedFont, onOpenRune,
        Modifier.fillMaxWidth().testTag("translation_word_breakdown"), variant
    )
}

@Composable
private fun TranslationTokenBreakdownSection(
    tokenBreakdown: List<TranslationTokenBreakdown>,
    selectedScript: RunicScript,
    selectedFont: String
) {
    Column(Modifier.fillMaxWidth().testTag("translation_token_breakdown")) {
        HorizontalDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Token breakdown",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            tokenBreakdown.forEach { token ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = token.sourceToken,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Status: ${token.resolutionStatus.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Normalized: ${token.normalizedToken}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Diplomatic: ${token.diplomaticToken}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RunicText(
                        text = token.glyphToken,
                        font = selectedFont,
                        script = selectedScript,
                        role = RunicTextRole.TranslationResult,
                        accessibilityText = token.sourceToken,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (token.provenance.isNotEmpty()) {
                        Text(
                            text = "Sources: ${token.provenance.joinToString { provenance -> provenance.label }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationActionRow(
    hasInput: Boolean,
    isSaving: Boolean,
    canSave: Boolean,
    onCycleScript: () -> Unit,
    onFocusInput: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val secondaryActionColors = runicActionButtonColors(
            style = RunicActionButtonStyle.Secondary
        )
        val primaryActionColors = if (canSave || !hasInput) {
            runicActionButtonColors(style = RunicActionButtonStyle.Primary)
        } else {
            runicActionButtonColors(style = RunicActionButtonStyle.Tonal)
        }
        val saveLeadingContent: (@Composable BoxScope.() -> Unit)? = if (isSaving) {
            {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
            }
        } else {
            null
        }

        RunicActionButton(
            label = if (hasInput) "Clear" else "Next script",
            modifier = Modifier
                .weight(1.2f)
                .testTag("translation_secondary_action"),
            enabled = true,
            onClick = if (hasInput) onClear else onCycleScript,
            colors = secondaryActionColors,
            textStyle = MaterialTheme.typography.titleMedium
        )
        RunicActionButton(
            label = if (hasInput) "Save to library" else "Enter text",
            modifier = Modifier
                .weight(1.8f)
                .testTag("translation_save_action"),
            enabled = if (hasInput) canSave else true,
            onClick = if (hasInput) onSave else onFocusInput,
            colors = primaryActionColors,
            textStyle = MaterialTheme.typography.titleMedium,
            leadingContent = saveLeadingContent
        )
    }
}

@Composable
private fun AccuracyContextLink(onClick: () -> Unit) {
    RunicArticleLinkCard(
        title = "Accuracy & context",
        description = "How spelling and historical evidence affect the result",
        onClick = onClick,
        modifier = Modifier.testTag("translation_accuracy_link"),
        titleColor = MaterialTheme.colorScheme.onSurface
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Runic transliteration", text))
}

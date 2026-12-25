@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.screens.addeditquote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.QuoteInputPolicy
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.domain.model.glyphCount
import com.po4yka.runatal.domain.translation.label
import com.po4yka.runatal.ui.components.ConfirmationDialog
import com.po4yka.runatal.ui.components.DialogQuotePreview
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicActionButton
import com.po4yka.runatal.ui.components.RunicActionButtonStyle
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.ScriptPicker
import com.po4yka.runatal.ui.components.WordByWordBreakdown
import com.po4yka.runatal.ui.components.glyphCountLabel
import com.po4yka.runatal.ui.components.runicActionButtonColors
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.ui.screens.references.WordStudyViewModel
import com.po4yka.runatal.ui.screens.settings.SettingsViewModel
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import com.po4yka.runatal.ui.theme.RunicTextRole
import com.po4yka.runatal.ui.util.CollectWhileResumed
import com.po4yka.runatal.ui.util.rememberQuoteShareManager
import com.po4yka.runatal.util.rememberHapticFeedback

@Composable
internal fun AddEditQuoteScreen(
    quoteId: Long,
    onNavigateBack: () -> Unit,
    onViewLibrary: () -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    onOpenTools: ((String, String) -> Unit)? = null,
    viewModel: AddEditQuoteViewModel = hiltViewModel<AddEditQuoteViewModel, AddEditQuoteViewModel.Factory>(
        creationCallback = { factory -> factory.create(quoteId) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    if (uiState.finished) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = onNavigateBack)
        return
    }

    CollectWhileResumed(viewModel.events) { event ->
        when (event) {
            is AddEditQuoteEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        }
    }

    if (uiState.showConfirmation) {
        ConfirmationContent(
            uiState = uiState,
            onViewInLibrary = {
                if (onOpenTools != null) viewModel.resetForNewQuote()
                onViewLibrary()
            },
            onCreateAnother = viewModel::resetForNewQuote
        )
        return
    }

    val requestExit = {
        when {
            uiState.isMutating -> Unit
            uiState.hasUnsavedChanges -> showDiscardDialog = true
            else -> onNavigateBack()
        }
    }

    BackHandler(enabled = uiState.hasUnsavedChanges || uiState.isMutating) {
        requestExit()
    }

    if (uiState.isLoading || uiState.loadError != null) {
        EditorLoadState(uiState, requestExit, viewModel::retryLoading)
        return
    }

    EditorContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onOpenTools = onOpenTools,
        onOpenRune = onOpenRune,
        onNavigateBack = requestExit,
        onSave = viewModel::saveQuote,
        onUpdateText = viewModel::updateTextLatin,
        onUpdateAuthor = viewModel::updateAuthor,
        onUpdateScript = viewModel::updateSelectedScript,
        onRequestDelete = { showDeleteDialog = true }
    )

    if (showDiscardDialog) {
        DiscardDialog(
            quoteText = uiState.textLatin,
            author = uiState.author,
            onDiscard = {
                showDiscardDialog = false
                if (onOpenTools != null) viewModel.resetForNewQuote()
                onNavigateBack()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }

    if (showDeleteDialog) {
        DeleteDialog(
            quoteText = uiState.textLatin,
            author = uiState.author,
            onDelete = {
                showDeleteDialog = false
                viewModel.deleteQuote()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun EditorContent(
    uiState: AddEditQuoteUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onSave: () -> Unit,
    onUpdateText: (String) -> Unit,
    onUpdateAuthor: (String) -> Unit,
    onUpdateScript: (RunicScript) -> Unit,
    onOpenTools: ((String, String) -> Unit)?,
    onOpenRune: (Long, RuneExample) -> Unit,
    onRequestDelete: () -> Unit
) {
    val haptics = rememberHapticFeedback()
    val saveEnabled = uiState.canSave && !uiState.isMutating
    val focus = LocalFocusManager.current
    var wordsOpen by rememberSaveable(uiState.textLatin, uiState.selectedScript) { mutableStateOf(false) }
    BackHandler(enabled = wordsOpen) { wordsOpen = false }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            EditorTopBar(
                uiState = uiState,
                root = onOpenTools != null,
                saveEnabled = saveEnabled,
                onNavigateBack = { if (wordsOpen) wordsOpen = false else onNavigateBack() },
                onSave = {
                    haptics.mediumAction()
                    onSave()
                }
            )
        },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = MaterialTheme.shapes.small
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            QuoteTextField(
                value = uiState.textLatin,
                onValueChange = onUpdateText,
                error = uiState.quoteTextError,
                enabled = uiState.isEditable
            )

            EditorPreview(uiState, onUpdateScript, onOpenRune, wordsOpen, toggle = {
                focus.clearFocus()
                wordsOpen = !wordsOpen
            })
            AuthorTextField(
                value = uiState.author,
                onValueChange = onUpdateAuthor,
                error = uiState.authorError,
                enabled = uiState.isEditable
            )

            if (onOpenTools != null) {
                TextButton(onClick = { onOpenTools(uiState.textLatin, uiState.author) }) {
                    Text(stringResource(R.string.ui_rune_tools))
                }
            }

            if (uiState.isEditing) {
                DeleteQuoteButton(
                    enabled = uiState.isEditable,
                    onDelete = {
                        haptics.mediumAction()
                        onRequestDelete()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun EditorTopBar(
    uiState: AddEditQuoteUiState,
    saveEnabled: Boolean,
    onNavigateBack: () -> Unit,
    onSave: () -> Unit,
    root: Boolean = false
) {
    RunicTopBar(
        navigationIcon = {
            if (!root) IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        trailingContent = {
            TextButton(onClick = onSave, enabled = saveEnabled, modifier = Modifier.testTag("add_edit_save_button")) {
                Text(if (uiState.isSaving) "Saving…" else "Save quote")
            }
        }
    ) {
        Text(if (uiState.isEditing) "Edit quote" else "Write", Modifier.semantics { heading() },
            style = if (root) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun EditorPreview(
    state: AddEditQuoteUiState,
    onSelect: (RunicScript) -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    open: Boolean,
    toggle: () -> Unit,
    study: WordStudyViewModel = hiltViewModel(),
    settings: SettingsViewModel = hiltViewModel()
) {
    val clipboard = rememberQuoteShareManager()
    val output = state.selectedPreview
    val script = state.selectedScript
    val source = QuoteInputPolicy.prepareSourceText(state.textLatin)
    val words = remember(source, script, output, state.youngerVariant, state.historicalFidelity) {
        if (state.historicalFidelity == null && output.isNotBlank()) {
            study.preview(source, script, state.youngerVariant, output)
        } else emptyList()
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ScriptPicker(script, onSelect, enabled = state.isEditable, onMakeDefault = settings::updateSelectedScript)
        IconButton(
            onClick = { clipboard.copyPlainTextToClipboard(script.displayName, output) },
            enabled = output.isNotBlank() && !state.isPreviewLoading
        ) { Icon(Icons.Default.ContentCopy, "Copy runes") }
    }
    when {
        state.isPreviewLoading -> Text("Preparing preview…")
        output.isNotBlank() -> {
            RunicText(output, font = state.selectedFont, script = script,
                role = RunicTextRole.EditorPreview, accessibilityText = source)
            Text("${state.renderingLabel()} · ${glyphCountLabel(output.glyphCount())}",
                style = MaterialTheme.typography.bodyMedium)
            if (script == RunicScript.CIRTH) {
                Text("Copied Cirth needs a Cirth font.", style = MaterialTheme.typography.bodySmall)
            }
            if (words.isNotEmpty()) {
                TextButton(onClick = toggle) {
                    Text(stringResource(if (open) R.string.return_to_text else R.string.read_by_word))
                }
                if (open) WordByWordBreakdown(words, script, state.selectedFont, onOpenRune,
                    variant = state.youngerVariant)
            }
        }
        source.isNotBlank() -> Text("No output available. Change the text or script.")
        else -> Unit
    }
    HorizontalDivider()
}

@Composable
private fun QuoteTextField(
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    enabled: Boolean
) {
    EditorTextField(
        label = "Quote",
        value = value,
        onValueChange = onValueChange,
        placeholder = "Write in Latin letters",
        error = error,
        enabled = enabled,
        singleLine = false,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = KeyboardType.Text
        ),
        modifier = Modifier.testTag("add_edit_quote_text"),
        minLines = 3,
        maxLines = 5
    )
}

@Composable
private fun AuthorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    enabled: Boolean
) {
    EditorTextField(
        label = "Author",
        value = value,
        onValueChange = onValueChange,
        placeholder = "Name or source (required)",
        error = error,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            keyboardType = KeyboardType.Text
        ),
        modifier = Modifier.testTag("add_edit_author_text"),
    )
}

@Composable
private fun EditorTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    error: String?,
    enabled: Boolean,
    singleLine: Boolean,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLines: Int = 1
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            val limit = if (singleLine) QuoteInputPolicy.MAX_AUTHOR_LENGTH else QuoteInputPolicy.MAX_QUOTE_LENGTH
            Text("${value.length} / $limit", style = MaterialTheme.typography.labelMedium,
                color = if (value.length > limit) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            enabled = enabled, singleLine = singleLine, minLines = minLines, maxLines = maxLines,
            isError = error != null, textStyle = MaterialTheme.typography.titleLarge,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            keyboardOptions = keyboardOptions,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            )
        )
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun DeleteQuoteButton(
    enabled: Boolean,
    onDelete: () -> Unit
) {
    RunicActionButton(
        label = "Delete quote",
        onClick = onDelete,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        colors = runicActionButtonColors(
            style = RunicActionButtonStyle.DestructiveOutlined
        ),
        leadingContent = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                modifier = Modifier.size(RunicExpressiveTheme.icons.compact)
            )
        }
    )
}

@Composable
private fun DiscardDialog(
    quoteText: String,
    author: String,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmationDialog(
        title = "Discard changes?",
        message = "Your latest edits haven't been saved yet.",
        confirmLabel = "Discard",
        dismissLabel = "Keep editing",
        onConfirm = onDiscard,
        onDismiss = onDismiss,
        isDestructive = true,
        supportingContent = {
            DialogQuotePreview(
                text = quoteText,
                author = author.ifBlank { "Unknown" }
            )
        }
    )
}

@Composable
private fun DeleteDialog(
    quoteText: String,
    author: String,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    ConfirmationDialog(
        title = "Delete this quote?",
        message = "This removes the quote from your library immediately.",
        confirmLabel = "Delete",
        onConfirm = onDelete,
        onDismiss = onDismiss,
        isDestructive = true,
        supportingContent = {
            DialogQuotePreview(
                text = quoteText,
                author = author.ifBlank { "Unknown" }
            )
        }
    )
}

@Composable
private fun ConfirmationContent(
    uiState: AddEditQuoteUiState,
    onViewInLibrary: () -> Unit,
    onCreateAnother: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ReadingLabel(stringResource(R.string.ui_saved_to_your_library))
        HorizontalDivider()
        if (uiState.selectedPreview.isNotEmpty()) {
            RunicText(uiState.selectedPreview, script = uiState.selectedScript, font = uiState.selectedFont,
                role = RunicTextRole.EditorPreview, accessibilityText = uiState.selectedScript.displayName)
        }
        Text(uiState.textLatin, style = MaterialTheme.typography.headlineSmall)
        Text(uiState.author, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onViewInLibrary, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
            Text(stringResource(R.string.ui_view_in_library))
        }
        TextButton(onClick = onCreateAnother) { Text("Write another quote") }
    }
}

@Composable
private fun EditorLoadState(uiState: AddEditQuoteUiState, requestExit: () -> Unit, retry: () -> Unit) {
    Scaffold(
        topBar = { EditorTopBar(uiState, false, requestExit, {}) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            if (uiState.isLoading) {
                CircularProgressIndicator()
            } else {
                ErrorState(
                    title = "Unable to edit quote",
                    description = uiState.loadError.orEmpty(),
                    onRetry = retry
                )
            }
        }
    }
}

private fun AddEditQuoteUiState.renderingLabel(): String {
    val mode = historicalFidelity?.let { "Historical translation · ${it.label}" } ?: "Transliteration"
    return if (selectedScript == RunicScript.YOUNGER_FUTHARK) "$mode · ${youngerVariant.label}" else mode
}

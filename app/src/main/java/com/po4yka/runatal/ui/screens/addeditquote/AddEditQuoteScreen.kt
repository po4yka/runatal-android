@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.screens.addeditquote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.glyphCount
import com.po4yka.runatal.domain.translation.label
import com.po4yka.runatal.ui.components.ConfirmationDialog
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.RunicActionButton
import com.po4yka.runatal.ui.components.RunicActionButtonStyle
import com.po4yka.runatal.ui.components.RunicChoiceChip
import com.po4yka.runatal.ui.components.RunicChoiceGroup
import com.po4yka.runatal.ui.components.RunicInfoCard
import com.po4yka.runatal.ui.components.RunicInlineBanner
import com.po4yka.runatal.ui.components.RunicInlineBannerStyle
import com.po4yka.runatal.ui.components.RunicInputCard
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.glyphCountLabel
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarActionStyle
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.components.runicActionButtonColors
import com.po4yka.runatal.ui.components.runicInlineBannerColors
import com.po4yka.runatal.ui.components.runicChoiceChipColors
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import com.po4yka.runatal.ui.theme.RunicTextRole
import com.po4yka.runatal.ui.theme.RunicTypeRoles
import com.po4yka.runatal.ui.theme.SupportingTextRole
import com.po4yka.runatal.util.rememberHapticFeedback
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun AddEditQuoteScreen(
    quoteId: Long,
    onNavigateBack: () -> Unit,
    onViewLibrary: () -> Unit,
    viewModel: AddEditQuoteViewModel = hiltViewModel<AddEditQuoteViewModel, AddEditQuoteViewModel.Factory>(
        creationCallback = { factory -> factory.create(quoteId) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val currentNavigateBack by rememberUpdatedState(onNavigateBack)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AddEditQuoteEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                AddEditQuoteEvent.NavigateBackAfterDelete,
                AddEditQuoteEvent.NavigateBackAfterEdit -> currentNavigateBack()
            }
        }
    }

    if (uiState.showConfirmation) {
        ConfirmationContent(
            uiState = uiState,
            onViewInLibrary = onViewLibrary,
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
                        onRetry = viewModel::retryLoading
                    )
                }
            }
        }
        return
    }

    EditorContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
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
    onRequestDelete: () -> Unit
) {
    val haptics = rememberHapticFeedback()
    val saveEnabled = uiState.canSave && !uiState.isMutating

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            EditorTopBar(
                uiState = uiState,
                saveEnabled = saveEnabled,
                onNavigateBack = onNavigateBack,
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
                    shape = RoundedCornerShape(12.dp)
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
            EditorPreviewCard(
                uiState = uiState,
                onScriptSelected = { script ->
                    haptics.lightToggle()
                    onUpdateScript(script)
                },
                enabled = uiState.isEditable
            )

            QuoteTextField(
                value = uiState.textLatin,
                onValueChange = onUpdateText,
                error = uiState.quoteTextError,
                enabled = uiState.isEditable
            )

            AuthorTextField(
                value = uiState.author,
                onValueChange = onUpdateAuthor,
                error = uiState.authorError,
                enabled = uiState.isEditable
            )

            SaveButton(
                uiState = uiState,
                saveEnabled = saveEnabled,
                onSave = {
                    haptics.mediumAction()
                    onSave()
                }
            )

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
    onSave: () -> Unit
) {
    val title = if (uiState.isEditing) "Edit Quote" else "Create Quote"

    RunicTopBar(
        navigationIcon = {
            RunicTopBarIconAction(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onNavigateBack,
                style = RunicTopBarActionStyle.Surface
            )
        },
        trailingContent = {
            FilledIconButton(
                onClick = onSave,
                enabled = saveEnabled,
                modifier = Modifier.size(RunicExpressiveTheme.controls.minimumTouchTarget),
                shape = RoundedCornerShape(12.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Save"
                )
            }
        },
        titleContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            if (uiState.isEditing) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Custom",
                            style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = formatCreatedAt(uiState.createdAtMillis),
                        style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}

@Composable
private fun EditorPreviewCard(
    uiState: AddEditQuoteUiState,
    onScriptSelected: (RunicScript) -> Unit,
    enabled: Boolean
) {
    val previewText = uiState.selectedPreview
    val hasText = uiState.textLatin.isNotBlank()
    val charsLabel = if (hasText) {
        val glyphs = remember(previewText) { previewText.glyphCount() }
        "${uiState.textLatin.trim().length} chars · ${glyphCountLabel(glyphs)}"
    } else {
        null
    }

    RunicInfoCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Preview",
                    style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
                CompactScriptSelector(
                    selectedScript = uiState.selectedScript,
                    onScriptSelected = onScriptSelected,
                    enabled = enabled
                )
            }

            val variant = if (uiState.selectedScript == RunicScript.YOUNGER_FUTHARK) {
                " · ${uiState.youngerVariant.label}"
            } else {
                ""
            }
            val mode = uiState.historicalFidelity?.let { "Historical translation · ${it.label}" } ?: "Transliteration"
            Text(
                text = mode + variant,
                style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            if (previewText.isNotBlank()) {
                RunicText(
                    text = previewText,
                    script = uiState.selectedScript,
                    font = uiState.selectedFont,
                    role = RunicTextRole.EditorPreview,
                    accessibilityText = uiState.textLatin.trim(),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
            } else if (hasText && uiState.historicalFidelity != null) {
                Text(
                    text = if (uiState.isPreviewLoading) {
                        "Preparing translation…"
                    } else {
                        "Translation unavailable. Try another script or change the text."
                    },
                    style = RunicTypeRoles.supporting(SupportingTextRole.HelperText),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasText) {
                    Text(
                        text = "\u201C${uiState.textLatin.trim()}\u201D",
                        style = RunicTypeRoles.supporting(SupportingTextRole.SupportingBodyItalic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Your live preview appears here as you type.",
                        style = RunicTypeRoles.supporting(SupportingTextRole.HelperText),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (uiState.author.isNotBlank()) {
                            "\u2014 ${uiState.author.trim()}"
                        } else {
                            "\u2014 Add an author"
                        },
                        style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (charsLabel != null) {
                        Text(
                            text = charsLabel,
                            style = RunicTypeRoles.supporting(SupportingTextRole.CompactMeta),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactScriptSelector(
    selectedScript: RunicScript,
    onScriptSelected: (RunicScript) -> Unit,
    enabled: Boolean
) {
    val scripts = RunicScript.entries

    RunicChoiceGroup(
        shape = RoundedCornerShape(12.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        contentPadding = PaddingValues(1.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        scripts.forEach { script ->
            val selected = script == selectedScript
            val label = when (script) {
                RunicScript.ELDER_FUTHARK -> "Elder"
                RunicScript.YOUNGER_FUTHARK -> "Younger"
                RunicScript.CIRTH -> "Cirth"
            }

            RunicChoiceChip(
                selected = selected,
                onClick = {
                    if (enabled) {
                        onScriptSelected(script)
                    }
                },
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                colors = runicChoiceChipColors(
                    selected = selected,
                    unselectedContainerColor = Color.Transparent,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) { contentColor ->
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                        tint = contentColor
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor
                )
            }
        }
    }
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
        placeholder = "Enter your quote in Latin script...",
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
        placeholder = "Enter author name...",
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
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(3.dp)
                    .background(
                        color = if (error != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        shape = RoundedCornerShape(2.dp)
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (error != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            if (error != null) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        RunicInputCard(
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            isError = error != null,
            borderColor = if (error != null) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.88f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
            },
            contentPadding = PaddingValues(0.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        if (error != null) {
                            error(error)
                        }
                    },
                enabled = enabled,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                isError = error != null,
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.bodyMedium,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = RunicTypeRoles.supporting(SupportingTextRole.FormPlaceholder),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                },
                keyboardOptions = keyboardOptions,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    errorContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                    errorBorderColor = Color.Transparent,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    cursorColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }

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
private fun SaveButton(
    uiState: AddEditQuoteUiState,
    saveEnabled: Boolean,
    onSave: () -> Unit
) {
    RunicActionButton(
        label = when {
            uiState.isSaving -> "Saving..."
            uiState.isEditing -> "Save Changes"
            else -> "Create Quote"
        },
        onClick = onSave,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("add_edit_save_button"),
        enabled = saveEnabled,
        colors = runicActionButtonColors(
            style = RunicActionButtonStyle.Primary
        )
    )
}

@Composable
private fun DeleteQuoteButton(
    enabled: Boolean,
    onDelete: () -> Unit
) {
    RunicActionButton(
        label = "Delete Quote",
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
            AddEditDialogPreview(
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
            AddEditDialogPreview(
                text = quoteText,
                author = author.ifBlank { "Unknown" }
            )
        }
    )
}

@Composable
private fun AddEditDialogPreview(text: String, author: String) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceContainerHighest.copy(alpha = 0.18f),
        border = BorderStroke(
            width = 1.dp,
            color = colors.outlineVariant.copy(alpha = 0.46f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = text.ifBlank { "Untitled quote" },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = author,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ConfirmationContent(
    uiState: AddEditQuoteUiState,
    onViewInLibrary: () -> Unit,
    onCreateAnother: () -> Unit
) {
    val previewText = uiState.selectedPreview

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = RunicExpressiveTheme.shapes.pill,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                Text(
                    text = "Quote created",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Added to your library and ready to share.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 19.dp, vertical = 17.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RunicText(
                            text = previewText,
                            script = uiState.selectedScript,
                            font = uiState.selectedFont,
                            role = RunicTextRole.EditorConfirmation,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "\u2014 ${uiState.author.trim()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                RunicActionButton(
                    label = "View in Library",
                    onClick = onViewInLibrary,
                    modifier = Modifier.fillMaxWidth(),
                    colors = runicActionButtonColors(
                        style = RunicActionButtonStyle.Primary
                    )
                )

                RunicActionButton(
                    label = "Create Another",
                    onClick = onCreateAnother,
                    modifier = Modifier.fillMaxWidth(),
                    colors = runicActionButtonColors(
                        style = RunicActionButtonStyle.Secondary
                    )
                )
            }

            RunicInlineBanner(
                message = "Quote saved successfully",
                trailingText = "Undo",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                shape = RunicExpressiveTheme.shapes.segment,
                colors = runicInlineBannerColors(RunicInlineBannerStyle.Inverse),
                shadowElevation = RunicExpressiveTheme.elevations.flat
            )
        }
    }
}

private fun formatCreatedAt(createdAtMillis: Long): String {
    if (createdAtMillis == 0L) {
        return ""
    }
    return DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
        .format(
            Instant.ofEpochMilli(createdAtMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
        )
}

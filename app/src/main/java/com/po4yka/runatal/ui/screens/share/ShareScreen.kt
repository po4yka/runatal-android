@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.screens.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.util.rememberQuoteShareManager
import com.po4yka.runatal.util.ShareAppearance
import com.po4yka.runatal.util.ShareTemplate
import kotlinx.coroutines.launch

@Composable
internal fun ShareScreen(
    quoteId: Long,
    script: RunicScript? = null,
    onNavigateBack: () -> Unit = {},
    viewModel: ShareViewModel = hiltViewModel<ShareViewModel, ShareViewModel.Factory>(
        creationCallback = { factory -> factory.create(quoteId, script) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTemplate by viewModel.selectedTemplate.collectAsStateWithLifecycle()
    val selectedAppearance by viewModel.selectedAppearance.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val quoteShareManager = rememberQuoteShareManager()
    val coroutineScope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShareTopBar(
                title = "Share",
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        when (val state = uiState) {
            is ShareUiState.Loading -> ShareLoading(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )

            is ShareUiState.Error -> ErrorState(
                title = "Cannot prepare this quote",
                description = state.message,
                onRetry = viewModel::retry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(vertical = 48.dp)
            )

            is ShareUiState.Success -> ShareContent(
                content = state.content,
                selectedTemplate = selectedTemplate,
                selectedAppearance = selectedAppearance,
                onSelectTemplate = viewModel::selectTemplate,
                onSelectAppearance = viewModel::selectAppearance,
                onShareAsText = {
                    if (!quoteShareManager.shareQuoteText(state.content.textLatin, state.content.author)) {
                        coroutineScope.launch {
                            val result = snackbarHostState.showSnackbar("Cannot open sharing.", actionLabel = "Copy")
                            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                quoteShareManager.copyQuoteToClipboard(state.content.textLatin, state.content.author)
                            }
                        }
                    }
                },
                exporting = exporting,
                onShareAsImage = share@{
                    if (exporting) return@share
                    exporting = true
                    coroutineScope.launch {
                        val didShare = try {
                            quoteShareManager.shareQuoteAsImage(
                                content = state.content,
                                template = selectedTemplate,
                                appearance = selectedAppearance
                            )
                        } finally {
                            exporting = false
                        }
                        if (!didShare) {
                            snackbarHostState.showSnackbar("Couldn't share image")
                        }
                    }
                },
                onCopyQuote = {
                    quoteShareManager.copyQuoteToClipboard(
                        latinText = state.content.textLatin,
                        author = state.content.author
                    )
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Quote copied")
                    }
                },
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun ShareTopBar(
    title: String,
    onNavigateBack: () -> Unit
) {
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
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
        }
    )
}

private sealed interface SharePreviewState {
    data object Loading : SharePreviewState
    data object Overflow : SharePreviewState
    data class Ready(val bitmap: android.graphics.Bitmap) : SharePreviewState
}

@Composable
private fun ShareContent(
    content: QuoteShareContent,
    selectedTemplate: ShareTemplate,
    selectedAppearance: ShareAppearance,
    onSelectTemplate: (ShareTemplate) -> Unit,
    onSelectAppearance: (ShareAppearance) -> Unit,
    onShareAsText: () -> Unit,
    exporting: Boolean,
    onShareAsImage: () -> Unit,
    onCopyQuote: () -> Unit,
    modifier: Modifier = Modifier
) {
    val manager = rememberQuoteShareManager()
    var preview by remember(content, selectedTemplate, selectedAppearance) {
        mutableStateOf<SharePreviewState>(SharePreviewState.Loading)
    }
    LaunchedEffect(content, selectedTemplate, selectedAppearance) {
        val bitmap = manager.renderQuoteImage(content, selectedTemplate, selectedAppearance)
        preview = if (bitmap == null) SharePreviewState.Overflow else SharePreviewState.Ready(bitmap)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ShareTemplate.entries.forEach { option ->
                val active = option == selectedTemplate
                Text(
                    option.displayName,
                    Modifier.selectable(active, role = Role.RadioButton) { onSelectTemplate(option) }
                        .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = if (active) TextDecoration.Underline else null
                )
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { menu = true }) {
                    Text(selectedAppearance.displayName)
                    Icon(Icons.Default.KeyboardArrowDown, "Image appearance")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    ShareAppearance.entries.forEach { option ->
                        DropdownMenuItem(text = { Text(option.displayName) }, onClick = {
                            menu = false
                            onSelectAppearance(option)
                        })
                    }
                }
            }
        }
        SharePreview(content, selectedTemplate, preview)
        Button(
            onClick = onShareAsImage, enabled = !exporting && preview is SharePreviewState.Ready,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .semantics { contentDescription = "Export quote as image" },
            shape = MaterialTheme.shapes.small
        ) { Text(if (exporting) "Preparing image…" else "Share image") }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onCopyQuote, modifier = Modifier.semantics { contentDescription = "Copy quote" }) {
                Icon(Icons.Default.ContentCopy, null)
                Text("  Copy text")
            }
            TextButton(onClick = onShareAsText) {
                Icon(Icons.Default.Share, null)
                Text("  Share text")
            }
        }
        Text(
            if (content.script == RunicScript.CIRTH) "Share an image to keep Cirth legible without the font."
            else "Text includes the quote and author. Images also include the runes.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SharePreview(content: QuoteShareContent, selectedTemplate: ShareTemplate, preview: SharePreviewState) {
    val wide = selectedTemplate == ShareTemplate.LANDSCAPE
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = if (wide) 580.dp else 224.dp).fillMaxWidth()
                .aspectRatio(if (wide) 16f / 9 else 9f / 16),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            when (preview) {
                is SharePreviewState.Ready -> androidx.compose.foundation.Image(
                    bitmap = preview.bitmap.asImageBitmap(),
                    contentDescription = "${content.scriptLabel}. ${content.textLatin}. By ${content.author}",
                    modifier = Modifier.fillMaxSize()
                )
                SharePreviewState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                SharePreviewState.Overflow -> Box(Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "This quote does not fit the image. Share it as text or try another template.",
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

package com.po4yka.runatal.ui.screens.references

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.RuneReference
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.util.RunicTextRenderer

@Composable
fun RuneDetailScreen(
    runeId: Long,
    example: RuneExample?,
    onAdjacent: (Long) -> Unit,
    onNavigateBack: () -> Unit = {},
    viewModel: RuneDetailViewModel = hiltViewModel<RuneDetailViewModel, RuneDetailViewModel.Factory>(
        creationCallback = { factory -> factory.create(runeId) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.bookmarkMessages.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val detail = uiState as? RuneDetailUiState.Success
            RunicTopBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                trailingContent = {
                    if (detail != null) {
                        IconButton(onClick = viewModel::toggleBookmark) {
                            if (detail.isBookmarked) Icon(Icons.Default.Bookmark, "Remove saved rune")
                            else Icon(Icons.Default.BookmarkBorder, "Save rune")
                        }
                    }
                }
            ) {
                Text(detail?.let { formatScriptName(it.rune.script) } ?: "Rune",
                    style = MaterialTheme.typography.titleLarge)
            }

            when (val state = uiState) {
                is RuneDetailUiState.Loading -> RuneDetailLoading()
                is RuneDetailUiState.Error -> ErrorState(
                    title = "Cannot open rune",
                    description = state.message,
                    onRetry = viewModel::retry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 48.dp)
                )

                is RuneDetailUiState.Success -> {
                    RuneDetailContent(state.rune, example, onAdjacent)
                }
            }
        }
    }
}

@Composable
private fun RuneDetailContent(
    rune: RuneReference,
    example: RuneExample?,
    onAdjacent: (Long) -> Unit,
    catalogue: WordStudyViewModel = hiltViewModel()
) {
    val references by catalogue.uiState.collectAsStateWithLifecycle()
    val tab = ScriptTab.entries.first { it.scriptKey == rune.script }
    val ordered = buildRuneSections(tab, references.references.filter { it.script == rune.script })
        .flatMap { it.runes }
    val position = ordered.indexOfFirst { it.id == rune.id }
    val script = RunicScript.valueOf(rune.script.uppercase())
    val rule = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (position >= 0) ReadingLabel("Rune ${position + 1} / ${ordered.size}")
                ReadingLabel("U+" + rune.character.codePointAt(0).toString(16).uppercase())
            }
            RunicText(
                text = rune.character, script = script, accessibilityText = rune.name,
                color = MaterialTheme.colorScheme.primary, fontSize = 138.sp, overrideLineHeight = 196.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().drawBehind {
                    for (i in 1..4) {
                        val x = size.width * i / 5
                        val y = size.height * i / 5
                        drawLine(rule, Offset(x, 0f), Offset(x, size.height))
                        drawLine(rule, Offset(0f, y), Offset(size.width, y))
                    }
                }
            )
            HorizontalDivider()
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(rune.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                if (!rune.isCirthCatalogueEntry) {
                    Text("/${rune.pronunciation}/", style = MaterialTheme.typography.titleLarge)
                }
            }
            if (example != null) RuneInContext(example, script)
            RuneExplanation(rune)
            HorizontalDivider()
            Text(scriptContext(rune.script), style = MaterialTheme.typography.bodyMedium)
            if (position >= 0) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ordered.getOrNull(position - 1)?.let {
                        TextButton(onClick = { onAdjacent(it.id) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous rune")
                            Text(it.name)
                        }
                    }
                    ordered.getOrNull(position + 1)?.let {
                        TextButton(onClick = { onAdjacent(it.id) }) {
                            Text(it.name)
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next rune")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuneExplanation(rune: RuneReference) {
    if (rune.isCirthCatalogueEntry && rune.history.startsWith("UCSUR Cirth glyph catalogue:")) {
        Text("Runatal uses this sign for “${rune.pronunciation}”. In Tolkien’s title-page inscriptions, " +
            "the same sign can stand for a different sound.")
        val source = rune.history.substringAfter("https://", "")
        if (source.isNotBlank()) {
            ReadingLabel("UCSUR character chart")
            SelectionContainer { Text("https://$source", style = MaterialTheme.typography.bodyMedium) }
        }
    } else {
        Text(rune.readingMeaning, style = MaterialTheme.typography.headlineSmall)
        Text(rune.history)
    }
}

@Composable
private fun RuneInContext(example: RuneExample, script: RunicScript) {
    HorizontalDivider()
    ReadingLabel("In this word", Modifier.testTag("rune_example"))
    val accent = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(
            buildAnnotatedString {
                append(example.output)
                addStyle(accent, example.glyphStart, example.glyphStart + 1)
            },
            modifier = Modifier.clearAndSetSemantics { contentDescription = script.displayName },
            fontFamily = FontFamily(Font(RunicTextRenderer.getFontResource("noto", script))),
            fontSize = 26.sp, lineHeight = 38.sp
        )
        Text(
            buildAnnotatedString {
                append(example.source)
                addStyle(accent, example.sourceStart, example.sourceStart + example.sourceLength)
            },
            style = MaterialTheme.typography.titleLarge
        )
    }
}

@Composable
private fun RuneDetailLoading() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.CircularProgressIndicator()
    }
}

private fun scriptContext(script: String): String = when (script) {
    "elder_futhark" -> "The oldest canonical rune row, used across early Germanic inscriptions."
    "younger_futhark" -> "The Viking Age simplification of Elder Futhark, compressed into 16 signs."
    "cirth" -> "Tolkien's Cirth tradition, designed as a systematic family of sound-based runes."
    else -> formatScriptName(script)
}

private fun formatScriptName(script: String): String = when (script) {
    "elder_futhark" -> "Elder Futhark"
    "younger_futhark" -> "Younger Futhark"
    "cirth" -> "Cirth"
    else -> script.replaceFirstChar { it.uppercase() }
}

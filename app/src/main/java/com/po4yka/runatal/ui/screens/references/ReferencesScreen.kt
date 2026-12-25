package com.po4yka.runatal.ui.screens.references

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.RuneReference
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicSearchField
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.ScriptPicker
import com.po4yka.runatal.ui.components.SkeletonCard
import com.po4yka.runatal.ui.components.rememberShimmerBrush

@Composable
fun ReferencesScreen(
    initialScript: RunicScript,
    onSavedRunes: () -> Unit,
    onNavigateToRuneDetail: (Long) -> Unit,
    onNavigateBack: (() -> Unit)? = null,
    viewModel: ReferencesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var script by rememberSaveable { mutableStateOf(initialScript) }
    LaunchedEffect(script) {
        val tab = ScriptTab.entries.first { it.scriptKey == script.name.lowercase() }
        if (state.selectedTab != tab) viewModel.selectTab(tab)
    }
    val search = remember { FocusRequester() }
    var focusOnOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.isSearchVisible) {
        if (focusOnOpen && state.isSearchVisible) search.requestFocus()
        focusOnOpen = false
    }
    BackHandler(state.isSearchVisible, viewModel::toggleSearch)
    Column(Modifier.fillMaxSize()) {
        RunicTopBar(
            navigationIcon = onNavigateBack?.let {
                {
                    IconButton(onClick = if (state.isSearchVisible) viewModel::toggleSearch else it) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            },
            trailingContent = {
                IconButton(onClick = onSavedRunes) { Icon(Icons.Default.Bookmarks, "Saved runes") }
                IconButton(onClick = {
                    focusOnOpen = !state.isSearchVisible
                    viewModel.toggleSearch()
                }) {
                    if (state.isSearchVisible) Icon(Icons.Default.Close, "Close search")
                    else Icon(Icons.Default.Search, "Search runes")
                }
            }
        ) { Text("Runes", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall) }
        if (state.isSearchVisible) {
            ReferencesSearchField(state.searchQuery, viewModel::updateSearchQuery,
                Modifier.padding(horizontal = 20.dp).focusRequester(search).testTag("rune_search"))
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ScriptPicker(script, { script = it })
            if (!state.isLoading && state.errorMessage == null) {
                ReadingLabel(countLabel(state.runes.size), Modifier.padding(end = 8.dp))
            }
        }
        key(script, state.searchQuery) {
            ReferencesContent(state, onNavigateToRuneDetail, viewModel::retry, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ReferencesSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    RunicSearchField(
        query = query,
        onQueryChange = onQueryChange,
        modifier = modifier,
        placeholderText = "Name, sound or meaning"
    )
}

@Composable
private fun ReferencesContent(
    uiState: ReferencesUiState,
    onNavigateToRuneDetail: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sections = buildRuneSections(uiState.selectedTab, uiState.runes)
    val loadingBrush = rememberShimmerBrush()

    LazyVerticalGrid(
        columns = GridCells.Adaptive((74 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp),
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            uiState.isLoading -> referencesLoadingItems(brush = loadingBrush)
            uiState.errorMessage != null -> item(span = { GridItemSpan(maxLineSpan) }) {
                ErrorState(
                    title = "Cannot load runes",
                    description = uiState.errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp, bottom = 60.dp)
                )
            }

            uiState.runes.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = Icons.Default.Search,
                    title = if (uiState.searchQuery.isBlank()) "No runes found" else "No matching runes",
                    description = if (uiState.searchQuery.isBlank()) {
                        "Rune references for this script will appear here."
                    } else {
                        "Try another name, sound, or meaning."
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp, bottom = 60.dp)
                )
            }

            else -> {
                sections.forEach { section ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        RuneSectionHeader(section = section)
                    }
                    items(section.runes, key = { it.id }) { rune ->
                        RuneCell(
                            rune = rune,
                            onClick = { onNavigateToRuneDetail(rune.id) }
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.referencesLoadingItems(brush: Brush) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        Spacer(modifier = Modifier.height(4.dp))
    }
    items(count = 12, contentType = { "loading_rune_card" }) {
        SkeletonCard(
            height = 76.dp,
            brush = brush
        )
    }
}

@Composable
private fun RuneSectionHeader(section: RuneSection) {
    Column(Modifier.padding(top = 12.dp)) {
        ReadingLabel(section.title, Modifier.padding(bottom = 10.dp).semantics { heading() })
        HorizontalDivider()
    }
}

@Composable
private fun RuneCell(rune: RuneReference, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${rune.name}, ${rune.pronunciation}" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RunicText(
            text = rune.character, script = RunicScript.fromKey(rune.script) ?: RunicScript.DEFAULT,
            modifier = Modifier.clearAndSetSemantics { },
            fontSize = 34.sp, overrideLineHeight = 54.sp
        )
        Text(rune.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        HorizontalDivider(Modifier.padding(top = 12.dp))
    }
}

internal fun buildRuneSections(tab: ScriptTab, runes: List<RuneReference>): List<RuneSection> = when (tab) {
    ScriptTab.ELDER -> futharkSections(runes, listOf("Freyr's Aett", "Heimdall's Aett", "Tyr's Aett"))
    ScriptTab.YOUNGER -> futharkSections(runes, listOf("Early Sequence", "Later Sequence"))

    ScriptTab.CIRTH -> {
        val vowels = runes.filter { it.pronunciation.lowercase() in setOf("a", "e", "i", "o", "u") }
        val consonants = runes - vowels.toSet()
        listOf(
            RuneSection("Consonants", consonants),
            RuneSection("Vowels", vowels)
        )
    }
}.filter { it.runes.isNotEmpty() }

private const val RUNES_PER_SECTION = 8

private fun futharkSections(runes: List<RuneReference>, titles: List<String>): List<RuneSection> {
    val groups = runes.sortedBy { it.sequenceIndex }.groupBy { rune ->
        rune.sequenceIndex?.let { titles.getOrNull(it / RUNES_PER_SECTION) }
    }
    return titles.map { RuneSection(it, groups[it].orEmpty()) } + RuneSection("Other runes", groups[null].orEmpty())
}

private fun countLabel(count: Int): String = if (count == 1) "1 rune" else "$count runes"

internal data class RuneSection(
    val title: String,
    val runes: List<RuneReference>
)

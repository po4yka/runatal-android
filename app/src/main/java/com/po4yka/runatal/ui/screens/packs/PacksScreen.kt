package com.po4yka.runatal.ui.screens.packs

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.po4yka.runatal.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.QuotePack
import com.po4yka.runatal.domain.model.QuotePackContentCatalog
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.RunicSearchField
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.components.SkeletonCard
import com.po4yka.runatal.ui.components.rememberShimmerBrush
import com.po4yka.runatal.ui.util.CollectWhileResumed

@Composable
fun PacksScreen(
    embedded: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onNavigateToPackDetail: (Long) -> Unit = {},
    viewModel: PacksViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectWhileResumed(viewModel.events) { event ->
        when (event) {
            is PacksEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        }
    }

    Scaffold(
        topBar = { if (!embedded) PacksTopBar(onNavigateBack = onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        when {
            uiState.isLoading -> PacksLoadingSkeleton(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )

            uiState.errorMessage != null -> ErrorState(
                title = "Cannot load packs",
                description = uiState.errorMessage ?: "An unexpected error occurred.",
                onRetry = viewModel::retry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(vertical = 48.dp)
            )

            else -> PacksContent(
                embedded = embedded,
                uiState = uiState,
                onNavigateToPackDetail = onNavigateToPackDetail,
                onToggleLibrary = viewModel::toggleLibrary,
                onQueryChange = viewModel::updateSearchQuery,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

@Composable
private fun PacksTopBar(onNavigateBack: () -> Unit) {
    RunicTopBar(
        navigationIcon = {
            RunicTopBarIconAction(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onNavigateBack
            )
        },
        titleContent = { Text("Packs", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
    )
}

@Composable
private fun PacksContent(
    embedded: Boolean,
    uiState: PacksUiState,
    onNavigateToPackDetail: (Long) -> Unit,
    onToggleLibrary: (QuotePack) -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.packs.isEmpty()) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
            if (!embedded) PacksSearchBar(uiState.searchQuery, onQueryChange)
            val searching = uiState.searchQuery.isNotBlank()
            EmptyState(
                Icons.Default.Search, if (searching) "No matching packs" else "No packs available",
                if (searching) "Try a different title or source." else "You can still write your own quotes.",
                primaryActionLabel = if (searching) "Clear search" else null,
                onPrimaryAction = { onQueryChange("") }
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (embedded) 0.dp else 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!embedded) item {
            PacksSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onQueryChange
            )
        }

        item {
            PacksStats(uiState)
        }

        items(uiState.packs, key = { it.id }) { pack ->
            PackListCard(
                pack = pack,
                onClick = { onNavigateToPackDetail(pack.id) },
                onToggleLibrary = { onToggleLibrary(pack) }
            )
        }
    }
}

@Composable
private fun PacksSearchBar(query: String, onQueryChange: (String) -> Unit) {
    RunicSearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholderText = "Search packs and quotes",
        leadingContentDescription = "Search packs"
    )
}

@Composable
private fun PacksStats(state: PacksUiState) {
    val count = state.packs.size
    val summary = if (state.searchQuery.isBlank()) {
        pluralStringResource(R.plurals.packs_available, state.totalCount, state.totalCount, state.libraryCount)
    } else {
        pluralStringResource(R.plurals.packs_matching, count, count)
    }
    Text(
        text = summary,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PackListCard(
    pack: QuotePack,
    onClick: () -> Unit,
    onToggleLibrary: () -> Unit
) {
    val quotes = QuotePackContentCatalog.previewQuotes(pack)
    val excerpt = quotes.firstOrNull { it.isHighlighted } ?: quotes.firstOrNull()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RunicText(pack.coverRune, fontSize = 24.sp, overrideLineHeight = 36.sp,
                        modifier = Modifier.clearAndSetSemantics { }, color = MaterialTheme.colorScheme.primary)
                    Text(pack.name, style = MaterialTheme.typography.headlineSmall)
                }
                Text(excerpt?.let { "“${it.text}”" } ?: pack.description, style = MaterialTheme.typography.bodyLarge)
                Text(QuotePackContentCatalog.sourceLabel(pack), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(packCountLabel(pack), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onToggleLibrary) {
                Text(stringResource(
                    if (pack.isInLibrary) R.string.ui_remove_from_library else R.string.ui_add_to_library
                ))
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun PacksLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonCard(height = 32.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.48f))
                SkeletonCard(height = 18.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.58f))
            }
        }

        item {
            SkeletonCard(height = 56.dp, brush = brush)
        }

        item {
            SkeletonCard(height = 18.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.42f))
        }

        items(4) {
            SkeletonCard(height = 112.dp, brush = brush)
        }
    }
}

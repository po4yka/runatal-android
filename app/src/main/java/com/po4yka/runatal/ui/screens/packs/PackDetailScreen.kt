package com.po4yka.runatal.ui.screens.packs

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.PackContentQuote
import com.po4yka.runatal.domain.model.QuotePack
import com.po4yka.runatal.domain.model.QuotePackContentCatalog
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.LakeIllustration
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.components.SkeletonCard
import com.po4yka.runatal.ui.components.SkeletonCircle
import com.po4yka.runatal.ui.components.rememberShimmerBrush

@Composable
fun PackDetailScreen(
    packId: Long,
    onNavigateBack: () -> Unit = {},
    onViewLibrary: () -> Unit = {},
    viewModel: PackDetailViewModel = hiltViewModel<PackDetailViewModel, PackDetailViewModel.Factory>(
        creationCallback = { factory -> factory.create(packId) }
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PackDetailEvent.ShowMessage -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = event.actionLabel
                    )
                    if (result == SnackbarResult.ActionPerformed &&
                        event.action == PackDetailEventAction.VIEW_LIBRARY
                    ) {
                        onViewLibrary()
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            PackDetailTopBar(
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val state = uiState) {
                is PackDetailUiState.Loading -> PackDetailLoadingSkeleton(
                    modifier = Modifier.fillMaxSize()
                )

                is PackDetailUiState.Error -> ErrorState(
                    title = "Cannot open pack",
                    description = state.message,
                    onRetry = viewModel::retry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 48.dp)
                )

                is PackDetailUiState.Success -> PackDetailContent(
                    pack = state.pack,
                    onToggleLibrary = viewModel::toggleLibrary
                )
            }
        }
    }
}

@Composable
private fun PackDetailTopBar(onNavigateBack: () -> Unit) {
    RunicTopBar(
        navigationIcon = {
            RunicTopBarIconAction(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onNavigateBack
            )
        },
        titleContent = { Text("Pack", style = MaterialTheme.typography.titleLarge) }
    )
}

@Composable
private fun PackDetailContent(
    pack: QuotePack,
    onToggleLibrary: () -> Unit
) {
    val previewQuotes = QuotePackContentCatalog.previewQuotes(pack)
    val sourceLabel = QuotePackContentCatalog.sourceLabel(pack)
    val readTimeLabel = QuotePackContentCatalog.readTimeLabel(pack)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PackHeroCard(
                pack = pack,
                sourceLabel = sourceLabel,
                readTimeLabel = readTimeLabel,
                onToggleLibrary = onToggleLibrary
            )
        }

        item {
            Text(
                text = "Quotes in this pack",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(previewQuotes) { quote ->
            PackQuoteCard(quote = quote)
        }
    }
}

@Composable
private fun PackHeroCard(
    pack: QuotePack,
    sourceLabel: String,
    readTimeLabel: String,
    onToggleLibrary: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(pack.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
        if (pack.name == "Path of the Wanderer") LakeIllustration()
        Text(pack.description)
        Text("$sourceLabel · ${pack.quoteCount} quotes · $readTimeLabel", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onToggleLibrary, shape = MaterialTheme.shapes.small) {
            Text(if (pack.isInLibrary) "Remove from library" else "Add to library")
        }
        HorizontalDivider()
    }
}

@Composable
private fun PackQuoteCard(quote: PackContentQuote) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReadingLabel(quote.label)
        Text(quote.text, style = MaterialTheme.typography.titleLarge)
        HorizontalDivider()
    }
}

@Composable
private fun PackDetailLoadingSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberShimmerBrush()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SkeletonCircle(size = 48.dp, brush = brush)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonCard(height = 24.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.5f))
                            SkeletonCard(height = 16.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.35f))
                        }
                    }
                    SkeletonCard(height = 56.dp, brush = brush)
                    SkeletonCard(height = 40.dp, brush = brush)
                }
            }
        }

        item {
            SkeletonCard(height = 24.dp, brush = brush, modifier = Modifier.fillMaxWidth(0.36f))
        }

        items(4) {
            SkeletonCard(height = 104.dp, brush = brush)
        }
    }
}

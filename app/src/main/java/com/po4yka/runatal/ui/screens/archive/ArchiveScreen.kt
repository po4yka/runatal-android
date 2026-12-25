package com.po4yka.runatal.ui.screens.archive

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.ArchivedQuote
import com.po4yka.runatal.domain.model.QuoteLifecycleState
import com.po4yka.runatal.ui.components.ConfirmationDialog
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.ReadingTabs
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import com.po4yka.runatal.ui.components.SkeletonCard
import com.po4yka.runatal.ui.components.rememberShimmerBrush
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ArchiveScreen(
    onNavigateBack: () -> Unit,
    viewModel: ArchiveViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvent.collect { event ->
            val (message, undoPayload) = when (event) {
                is ArchiveSnackbarEvent.RestoredQuote -> {
                    "Quote restored to library" to event.changes
                }

                is ArchiveSnackbarEvent.RestoredBatch -> {
                    "${event.changes.size} quotes restored to library" to event.changes
                }
                is ArchiveSnackbarEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                    return@collect
                }
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoRestore(undoPayload)
            }
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .navigationBarsPadding()
            ) { data ->
                ArchiveSnackbar(data)
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                ArchiveTopBar(onNavigateBack = onNavigateBack)
                ArchiveTabSelector(
                    selectedTab = uiState.selectedTab,
                    onTabSelected = viewModel::selectTab
                )

                when {
                    uiState.isLoading -> ArchiveLoadingState(uiState.selectedTab)
                    uiState.errorMessage != null -> ErrorState(
                        title = "Couldn’t load archive",
                        description = uiState.errorMessage ?: "An unexpected error occurred.",
                        onRetry = viewModel::retry,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 48.dp)
                    )

                    else -> ArchiveContent(
                        uiState = uiState,
                        onRestoreQuote = viewModel::restoreQuote,
                        onDeleteQuote = viewModel::softDeleteQuote,
                        onRestoreAll = viewModel::restoreAllArchivedQuotes,
                        onEmptyTrash = { showEmptyTrashDialog = true }
                    )
                }
            }

            if (showEmptyTrashDialog) {
                ConfirmationDialog(
                    title = "Empty trash?",
                    message = "Quotes in trash · ${uiState.deletedQuotes.size}\n" +
                        "This permanently deletes them. You cannot undo it.",
                    confirmLabel = "Empty Trash",
                    confirmIcon = Icons.Default.Delete,
                    onConfirm = {
                        showEmptyTrashDialog = false
                        viewModel.emptyTrash()
                    },
                    onDismiss = { showEmptyTrashDialog = false }
                )
            }
        }
    }
}

@Composable
private fun ArchiveTopBar(onNavigateBack: () -> Unit) {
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
                text = "Archive",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
    )
}

@Composable
private fun ArchiveTabSelector(selectedTab: ArchiveTab, onTabSelected: (ArchiveTab) -> Unit) {
    ReadingTabs(
        ArchiveTab.entries, selectedTab, onTabSelected,
        label = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
        modifier = Modifier.padding(horizontal = 20.dp)
    )
}

@Composable
private fun ArchiveContent(
    uiState: ArchiveUiState,
    onRestoreQuote: (ArchivedQuote) -> Unit,
    onDeleteQuote: (ArchivedQuote) -> Unit,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit
) {
    val quotes = uiState.quotesForSelectedTab
    val showBottomAction = quotes.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        ArchiveInfoRow(uiState)

        if (quotes.isEmpty()) {
            ArchiveEmptyState(
                selectedTab = uiState.selectedTab,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            )
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f).testTag("archive_list_lazy"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 10.dp,
                bottom = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(quotes, key = { _, quote -> quote.id }) { index, quote ->
                ArchiveQuoteCard(
                    quote = quote,
                    selectedTab = uiState.selectedTab,
                    onRestore = { onRestoreQuote(quote) },
                    onDelete = { onDeleteQuote(quote) }
                )
                if (index == 0 && uiState.selectedTab == ArchiveTab.ARCHIVED && quotes.size > 1) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }

        if (showBottomAction) {
            ArchiveBottomAction(
                selectedTab = uiState.selectedTab,
                onRestoreAll = onRestoreAll,
                onEmptyTrash = onEmptyTrash
            )
        }
    }
}

@Composable
private fun ArchiveInfoRow(uiState: ArchiveUiState) {
    val count = uiState.quotesForSelectedTab.size
    if (count == 0) return
    val text = when (uiState.selectedTab) {
        ArchiveTab.ARCHIVED -> "Excluded from Today"
        ArchiveTab.HIDDEN -> "Hidden from the library"
        ArchiveTab.DELETED -> "Emptying trash permanently deletes these quotes"
    }
    Text("$count · $text", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ArchiveQuoteCard(
    quote: ArchivedQuote,
    selectedTab: ArchiveTab,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    Column(Modifier.fillMaxWidth().testTag("archive_quote_${quote.id}").padding(vertical = 12.dp)) {
        Text(
            text = "\u201C${quote.textLatin}\u201D",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = buildMetaText(quote, selectedTab),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRestore,
                modifier = Modifier.size(RunicExpressiveTheme.controls.minimumTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Default.Restore, contentDescription = "Restore quote",
                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selectedTab != ArchiveTab.DELETED) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(RunicExpressiveTheme.controls.minimumTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete, contentDescription = "Move to trash",
                        modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 10.dp))
    }
}

private fun buildMetaText(quote: ArchivedQuote, selectedTab: ArchiveTab): String {
    val base = "${quote.author} · ${formatDate(quote.archivedAt)}"
    return when (selectedTab) {
        ArchiveTab.ARCHIVED -> base
        ArchiveTab.HIDDEN -> "$base · Hidden"
        ArchiveTab.DELETED -> "$base · In trash"
    }
}

@Composable
private fun ArchiveBottomAction(
    selectedTab: ArchiveTab,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit
) {
    val actionConfig = when (selectedTab) {
        ArchiveTab.ARCHIVED, ArchiveTab.HIDDEN -> ArchiveActionConfig(
            label = "Restore all",
            icon = Icons.Default.Restore,
            onClick = onRestoreAll,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            )
        )

        ArchiveTab.DELETED -> ArchiveActionConfig(
            label = "Empty Trash",
            icon = Icons.Default.Delete,
            onClick = onEmptyTrash,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        )

    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding()
    ) {
        Button(
            onClick = actionConfig.onClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RunicExpressiveTheme.controls.minimumTouchTarget),
            shape = RunicExpressiveTheme.shapes.segmentedControl,
            colors = actionConfig.colors
        ) {
            Icon(
                imageVector = actionConfig.icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(text = actionConfig.label)
        }
    }
}

@Composable
private fun ArchiveSnackbar(data: SnackbarData) {
    Snackbar(
        snackbarData = data,
        modifier = Modifier.clip(RunicExpressiveTheme.shapes.segmentedControl),
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        actionColor = MaterialTheme.colorScheme.inversePrimary,
        dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface
    )
}

@Composable
private fun ArchiveEmptyState(selectedTab: ArchiveTab, modifier: Modifier = Modifier) {
    val (icon, title, description) = when (selectedTab) {
        ArchiveTab.ARCHIVED -> Triple(
            Icons.Default.Archive,
            "Nothing archived",
            "Quotes you archive from the library will appear here."
        )

        ArchiveTab.HIDDEN -> Triple(
            Icons.Default.VisibilityOff,
            "Nothing hidden",
            "Quotes you hide will appear here."
        )

        ArchiveTab.DELETED -> Triple(
            Icons.Default.Delete,
            "Nothing deleted",
            "Deleted quotes stay here until you restore them or empty the trash."
        )
    }

    EmptyState(icon, title, description, modifier)
}

@Composable
private fun ArchiveLoadingState(selectedTab: ArchiveTab) {
    val brush = rememberShimmerBrush()
    Column(modifier = Modifier.fillMaxSize()) {
        ArchiveInfoRow(
            ArchiveUiState(
                selectedTab = selectedTab,
                archivedQuotes = List(4) { ArchivedQuote(0, "", "", 0L) },
                deletedQuotes = List(2) { ArchivedQuote(0, "", "", 0L, QuoteLifecycleState.TRASH) }
            )
        )
        ArchiveLoadingSkeleton(
            modifier = Modifier.weight(1f),
            brush = brush
        )
        if (selectedTab != ArchiveTab.HIDDEN) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .navigationBarsPadding()
            ) {
                SkeletonCard(height = 44.dp, brush = brush)
            }
        }
    }
}

@Composable
private fun ArchiveLoadingSkeleton(
    modifier: Modifier = Modifier,
    brush: Brush
) {
    Column(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(5) { index ->
            SkeletonCard(
                height = if (index % 2 == 0) 90.dp else 70.dp,
                brush = brush
            )
        }
    }
}

private data class ArchiveActionConfig(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val colors: ButtonColors
)

private fun formatDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Feb 14"
    val formatter = SimpleDateFormat("MMM d", Locale.getDefault())
    return formatter.format(Date(timestamp))
}

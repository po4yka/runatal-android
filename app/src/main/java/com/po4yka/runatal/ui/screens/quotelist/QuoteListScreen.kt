package com.po4yka.runatal.ui.screens.quotelist

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalResources
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteLifecycleState
import com.po4yka.runatal.domain.model.ResolvedQuoteRendering
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.ui.components.BottomSheetAction
import com.po4yka.runatal.ui.components.BottomSheetQuotePreview
import com.po4yka.runatal.ui.components.ConfirmationDialog
import com.po4yka.runatal.ui.components.DialogQuotePreview
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.ReadingTabs
import com.po4yka.runatal.ui.components.RunicBottomSheet
import com.po4yka.runatal.ui.components.RunicSearchField
import com.po4yka.runatal.ui.components.SkeletonCard
import com.po4yka.runatal.ui.components.rememberShimmerBrush
import com.po4yka.runatal.ui.screens.packs.PacksScreen
import com.po4yka.runatal.ui.screens.packs.PacksViewModel
import com.po4yka.runatal.ui.util.CollectWhileResumed
import com.po4yka.runatal.ui.util.rememberQuoteShareManager
import com.po4yka.runatal.util.rememberHapticFeedback
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuoteListScreen(
    reveal: QuoteFilter?,
    onRevealed: () -> Unit,
    onRead: (Long, RunicScript) -> Unit,
    onNavigateToAddQuote: () -> Unit,
    onNavigateToEditQuote: (Long) -> Unit,
    onNavigateToShare: (Long) -> Unit = {},
    onNavigateToArchive: () -> Unit = {},
    showingPacks: Boolean,
    onShowPacks: (Boolean) -> Unit,
    onOpenPack: (Long) -> Unit,
    viewModel: QuoteListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var listGeneration by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(reveal) {
        if (reveal != null) {
            viewModel.updateSearchQuery("")
            viewModel.setFilter(reveal)
            listGeneration++
            onRevealed()
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberHapticFeedback()
    val packs: PacksViewModel? = if (showingPacks) hiltViewModel<PacksViewModel>() else null
    val focus = LocalFocusManager.current
    val compactSearch = WindowInsets.ime.getBottom(LocalDensity.current) > 0 &&
        LocalWindowInfo.current.containerDpSize.height < 500.dp
    BackHandler(showingPacks) { onShowPacks(false) }
    BackHandler(!showingPacks && uiState.searchQuery.isNotEmpty()) {
        focus.clearFocus()
        viewModel.updateSearchQuery("")
    }
    val coroutineScope = rememberCoroutineScope()
    val quoteShareManager = rememberQuoteShareManager()
    var deleteCandidate by remember { mutableStateOf<Quote?>(null) }
    var bottomSheetQuote by remember { mutableStateOf<QuoteListItemUiModel?>(null) }

    LibraryMessages(viewModel, snackbarHostState)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = if (compactSearch) 0.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!compactSearch) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nav_library), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.displaySmall)
                IconButton(onClick = onNavigateToArchive) {
                    Icon(Icons.Default.Archive, stringResource(R.string.ui_open_archive))
                }
            }

            LibrarySearch(packs, uiState.searchQuery, viewModel::updateSearchQuery)
            val resources = LocalResources.current
            if (!compactSearch) ReadingTabs(
                items = QuoteFilter.entries + listOf(null),
                current = uiState.currentFilter.takeUnless { showingPacks },
                onSelect = { filter ->
                    focus.clearFocus()
                    onShowPacks(filter == null)
                    if (filter != null) viewModel.setFilter(filter)
                },
                label = { resources.getString(it.filterLabel()) }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                key(listGeneration) {
                    LibraryResults(uiState, viewModel, packs, onOpenPack, onRead, onNavigateToAddQuote) {
                        bottomSheetQuote = it
                    }
                }
            }
        }
    }

    bottomSheetQuote?.let { quoteItem ->
        LibraryActionsBottomSheet(
            quote = quoteItem.quote,
            rendering = quoteItem.rendering,
            onDismiss = { bottomSheetQuote = null },
            onToggleFavorite = {
                haptics.lightToggle()
                viewModel.toggleFavorite(quoteItem.quote)
                bottomSheetQuote = null
            },
            onShare = {
                haptics.mediumAction()
                onNavigateToShare(quoteItem.quote.id)
                bottomSheetQuote = null
            },
            onCopyText = {
                haptics.lightToggle()
                quoteShareManager.copyQuoteToClipboard(
                    latinText = quoteItem.quote.textLatin,
                    author = quoteItem.quote.author
                )
                bottomSheetQuote = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Quote text copied")
                }
            },
            onCopyRunes = {
                haptics.lightToggle()
                quoteShareManager.copyPlainTextToClipboard(
                    label = "Runic transliteration",
                    text = quoteItem.runicPreviewText
                )
                bottomSheetQuote = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Runes copied")
                }
            },
            onEdit = {
                haptics.mediumAction()
                onNavigateToEditQuote(quoteItem.quote.id)
                bottomSheetQuote = null
            },
            onDelete = {
                bottomSheetQuote = null
                deleteCandidate = quoteItem.quote
            },
            onArchive = {
                bottomSheetQuote = null
                viewModel.archiveQuote(quoteItem.quote)
            },
            onHide = {
                bottomSheetQuote = null
                viewModel.hideQuote(quoteItem.quote)
            }
        )
    }

    deleteCandidate?.let { quote ->
        ConfirmationDialog(
            title = "Delete quote?",
            message = "This quote will move to trash. You can restore it from the archive until you empty trash.",
            confirmLabel = "Delete",
            onConfirm = {
                deleteCandidate = null
                haptics.mediumAction()
                viewModel.deleteQuote(quote)
            },
            onDismiss = { deleteCandidate = null },
            isDestructive = true,
            supportingContent = {
                DialogQuotePreview(
                    text = quote.textLatin,
                    author = quote.author
                )
            }
        )
    }
}

@Composable
private fun LibraryMessages(viewModel: QuoteListViewModel, snackbarHostState: SnackbarHostState) {
    val haptics = rememberHapticFeedback()
    val resources = LocalResources.current
    CollectWhileResumed(viewModel.events) { event ->
        when (event) {
            is QuoteListEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
                viewModel.snackbarHandled(event)
            }
            is QuoteListEvent.QuoteMoved -> {
                if (!viewModel.canUndo(event.change)) {
                    viewModel.snackbarHandled(event)
                    return@CollectWhileResumed
                }
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(event.change.state.moveMessage()),
                    actionLabel = resources.getString(R.string.ui_undo),
                    duration = SnackbarDuration.Short
                )
                if (viewModel.snackbarHandled(event) && result == SnackbarResult.ActionPerformed) {
                    haptics.lightToggle()
                    viewModel.undoQuoteMove(event.change)
                }
            }
        }
    }
}

@Composable
private fun LibrarySearch(packs: PacksViewModel?, query: String, onQueryChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    if (packs != null) {
        val packState by packs.uiState.collectAsStateWithLifecycle()
        BackHandler(packState.searchQuery.isNotEmpty()) {
            focus.clearFocus()
            packs.updateSearchQuery("")
        }
        RunicSearchField(
            query = packState.searchQuery, onQueryChange = packs::updateSearchQuery,
            placeholderText = stringResource(R.string.ui_search_packs_and_quotes),
                leadingContentDescription = stringResource(R.string.ui_search_packs)
        )
    } else {
        RunicSearchField(
            query = query, onQueryChange = onQueryChange,
            placeholderText = stringResource(R.string.ui_search_quotes_or_authors),
                leadingContentDescription = stringResource(R.string.ui_search_quotes)
        )
    }
}

@Composable
private fun LibraryEmptyState(
    currentFilter: QuoteFilter,
    onNavigateToAddQuote: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (currentFilter) {
        QuoteFilter.ALL -> EmptyState(
            icon = Icons.Default.Edit,
            title = "No quotes yet",
            description = "Add a pack or write your first quote.",
            primaryActionLabel = "Write a quote",
            onPrimaryAction = onNavigateToAddQuote,
            modifier = modifier
        )

        QuoteFilter.FAVORITES -> EmptyState(
            icon = Icons.Default.BookmarkBorder,
            title = "No saved quotes",
            description = "Use the bookmark beside a quote to save it here.",
            modifier = modifier
        )

        QuoteFilter.USER_CREATED -> EmptyState(
            icon = Icons.Default.Edit,
            title = "No quotes of your own",
            description = "Write a quote to see it in runes.",
            primaryActionLabel = "Write a quote",
            onPrimaryAction = onNavigateToAddQuote,
            modifier = modifier
        )
    }
}

@Composable
private fun LibraryLoadingSkeleton() {
    val brush = rememberShimmerBrush()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(4) {
            SkeletonCard(height = 96.dp, brush = brush)
        }
    }
}

@Composable
private fun QuoteListItem(
    quote: Quote,
    renderingLabel: String?,
    onRead: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowActions: () -> Unit
) {
    Row(Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = onRead).padding(vertical = 12.dp)) {
            Text(quote.textLatin, style = MaterialTheme.typography.titleLarge,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(quote.author, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            if (renderingLabel != null) Text(renderingLabel, style = MaterialTheme.typography.labelSmall)
        }
        IconButton(onClick = onToggleFavorite) {
            if (quote.isFavorite) Icon(Icons.Default.Bookmark, stringResource(R.string.remove_saved_quote))
            else Icon(Icons.Default.BookmarkBorder, stringResource(R.string.save_quote))
        }
        IconButton(onClick = onShowActions) { Icon(Icons.Default.MoreVert, stringResource(R.string.ui_more)) }
    }
    HorizontalDivider()
}

@Composable
private fun LibraryActionsBottomSheet(
    quote: Quote,
    rendering: ResolvedQuoteRendering,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onCopyText: () -> Unit,
    onCopyRunes: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onArchive: () -> Unit,
    onHide: () -> Unit
) {
    val actions = buildList {
        add(
            BottomSheetAction(
                icon = if (quote.isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                title = stringResource(
                    if (quote.isFavorite) R.string.ui_remove_mark else R.string.save_quote
                ),
                onClick = onToggleFavorite
            )
        )
        add(
            BottomSheetAction(
                icon = Icons.Default.Share,
                title = stringResource(R.string.ui_share),
                onClick = onShare
            )
        )
        add(
            BottomSheetAction(
                icon = Icons.Outlined.ContentCopy,
                title = stringResource(R.string.ui_copy_text),
                onClick = onCopyText
            )
        )
        if (rendering.isAvailable) {
            add(
                BottomSheetAction(
                    icon = Icons.Default.TextFields,
                    title = stringResource(R.string.ui_copy_runes),
                    subtitle = rendering.label,
                    onClick = onCopyRunes
                )
            )
        }

        add(
            BottomSheetAction(
                icon = Icons.Default.Archive, title = stringResource(R.string.ui_archive),
                subtitle = stringResource(R.string.ui_archive_hint), onClick = onArchive
            )
        )
        add(
            BottomSheetAction(
                icon = Icons.Default.VisibilityOff, title = stringResource(R.string.ui_hide),
                subtitle = stringResource(R.string.ui_hide_hint), onClick = onHide
            )
        )
        if (quote.isUserCreated) {
            add(
                BottomSheetAction(
                    icon = Icons.Default.Edit,
                    title = stringResource(R.string.ui_edit),
                    onClick = onEdit
                )
            )
            add(
                BottomSheetAction(
                    icon = Icons.Default.Delete,
                    title = stringResource(R.string.ui_delete),
                    subtitle = stringResource(R.string.ui_trash_hint),
                    isDestructive = true,
                    onClick = onDelete
                )
            )
        }
    }

    RunicBottomSheet(
        actions = actions,
        preview = BottomSheetQuotePreview(quote.textLatin, quote.author),
        onDismiss = onDismiss
    )
}

@Composable
private fun LibraryResults(
    uiState: QuoteListUiState,
    viewModel: QuoteListViewModel,
    packs: PacksViewModel?,
    onOpenPack: (Long) -> Unit,
    onRead: (Long, RunicScript) -> Unit,
    onNavigateToAddQuote: () -> Unit,
    onActions: (QuoteListItemUiModel) -> Unit
) {
    val haptics = rememberHapticFeedback()
    Box(Modifier.fillMaxSize()) {
        when {
            packs != null -> PacksScreen(
                embedded = true, onNavigateToPackDetail = onOpenPack, viewModel = packs
            )
            uiState.isLoading -> LibraryLoadingSkeleton()
            uiState.loadError -> ErrorState(
                title = "Cannot load the library", description = "Your quotes are still on this device.",
                onRetry = viewModel::retry
            )
            uiState.quoteItems.isEmpty() && uiState.searchQuery.isNotBlank() -> EmptyState(
                icon = Icons.Default.Search,
                title = stringResource(R.string.no_matches, stringResource(uiState.currentFilter.filterLabel())),
                description = stringResource(R.string.no_results_help),
                primaryActionLabel = "Clear search",
                onPrimaryAction = { viewModel.updateSearchQuery("") },
                secondaryActionLabel = if (uiState.currentFilter != QuoteFilter.ALL) "Search all quotes"
                else null,
                onSecondaryAction = { viewModel.setFilter(QuoteFilter.ALL) },
                modifier = Modifier.fillMaxSize()
            )

            uiState.quoteItems.isEmpty() -> LibraryEmptyState(
                currentFilter = uiState.currentFilter,
                onNavigateToAddQuote = {
                    haptics.mediumAction()
                    onNavigateToAddQuote()
                },
                modifier = Modifier.fillMaxSize()
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("quote_list_lazy"),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(
                    items = uiState.quoteItems,
                    key = { it.quote.id }
                ) { quoteItem ->
                    QuoteListItem(
                        quote = quoteItem.quote,
                        onRead = { onRead(quoteItem.quote.id, uiState.selectedScript) },
                        renderingLabel = quoteItem.rendering.takeIf {
                            it.mode == TranslationMode.TRANSLATE || it.notes.isNotEmpty()
                        }?.label,
                        onToggleFavorite = {
                            haptics.lightToggle()
                            viewModel.toggleFavorite(quoteItem.quote)
                        },
                        onShowActions = {
                            haptics.lightToggle()
                            onActions(quoteItem)
                        }
                    )
                }
            }
        }
    }
}

private fun QuoteFilter?.filterLabel(): Int = when (this) {
    QuoteFilter.ALL -> R.string.ui_all
    QuoteFilter.FAVORITES -> R.string.ui_saved
    QuoteFilter.USER_CREATED -> R.string.ui_mine
    null -> R.string.ui_packs
}

private fun QuoteLifecycleState.moveMessage(): Int = when (this) {
    QuoteLifecycleState.TRASH -> R.string.ui_moved
    QuoteLifecycleState.ARCHIVED -> R.string.ui_archived
    QuoteLifecycleState.HIDDEN -> R.string.ui_hidden
    QuoteLifecycleState.ACTIVE -> R.string.ui_restored
}

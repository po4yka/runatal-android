package com.po4yka.runatal.ui.screens.quote

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.components.EditionHeader
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.ErrorState
import com.po4yka.runatal.ui.components.LakeIllustration
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.SkeletonRect
import com.po4yka.runatal.ui.components.rememberShimmerBrush
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.ui.screens.share.ShareUiState
import com.po4yka.runatal.ui.screens.share.ShareViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive

@Composable
internal fun QuoteScreen(
    onNavigateToHistory: () -> Unit,
    onNavigateToShare: (Long, RunicScript) -> Unit,
    onRead: (Long, RunicScript) -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    onBrowseLibrary: () -> Unit,
    onSettings: () -> Unit,
    viewModel: QuoteViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var controls by rememberSaveable { mutableStateOf(false) }
    var calendarDay by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                calendarDay = LocalDate.now()
                viewModel.refreshCalendarDay(calendarDay)
                delay(java.time.Duration.ofMinutes(1).toMillis())
            }
        }
    }
    if (controls) ReadingOptions(
        onDismiss = { controls = false }, onSettings = onSettings,
        sample = (uiState as? QuoteUiState.Success)?.runicText
    )
    ReadingFrame(viewModel.bookmarkMessages) {
        EditionHeader {
            val quote = uiState as? QuoteUiState.Success
            if (quote != null && LocalDensity.current.fontScale < 1.4f) {
                IconButton(onClick = viewModel::toggleTransliterationVisibility,
                    modifier = Modifier.testTag("quote_transliteration_toggle")) {
                    Icon(
                        if (quote.showTransliteration) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        stringResource(
                            if (quote.showTransliteration) R.string.hide_original else R.string.show_original
                        )
                    )
                }
            }
            IconButton(onClick = onNavigateToHistory) {
                Icon(Icons.Default.History, stringResource(R.string.reading_history))
            }
            IconButton(onClick = { controls = true }, modifier = Modifier.testTag("quick_settings")) {
                Icon(Icons.Default.Tune, stringResource(R.string.settings))
            }
        }
        when (val state = uiState) {
            QuoteUiState.Loading -> ReadingSkeleton()
            QuoteUiState.Empty -> EmptyState(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                title = stringResource(R.string.ui_no_quotes_to_read),
                description = stringResource(R.string.ui_add_a_collection_or_restore_a_quote_from_the_archive),
                primaryActionLabel = stringResource(R.string.ui_open_library), onPrimaryAction = onBrowseLibrary
            )
            is QuoteUiState.Error -> ErrorState(
                title = stringResource(R.string.ui_could_not_load_the_quote),
                    description = state.message, onRetry = viewModel::refreshQuote
            )
            is QuoteUiState.Success -> key(state.quote.id) {
                TodayPage(state, calendarDay, viewModel, onNavigateToShare, onOpenRune, onRead, onNavigateToHistory)
            }
        }
    }
}

@Composable
private fun ReadingFrame(messages: Flow<String>, content: @Composable () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(messages) { messages.collect { snackbar.showSnackbar(it) } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) { content() }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun RecentReadings(
    state: QuoteUiState.Success,
    onRead: (Long, RunicScript) -> Unit,
    onHistory: () -> Unit
) {
    Column(Modifier.padding(horizontal = 22.dp, vertical = 28.dp)) {
        if (state.recentQuotes.isNotEmpty()) ReadingLabel(stringResource(R.string.ui_recent_quotes))
        state.recentQuotes.forEach { item ->
            Column(
                Modifier.fillMaxWidth().clickable { onRead(item.quote.id, state.selectedScript) }
                    .padding(vertical = 16.dp)
            ) {
                if (state.showTransliteration || !item.rendering.isAvailable) {
                    Text(item.quote.textLatin, style = MaterialTheme.typography.titleLarge, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                } else {
                    RunicText(item.runicText, script = state.selectedScript, font = state.selectedFont,
                        accessibilityText = item.quote.textLatin, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(item.quote.author, style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
        }
        TextButton(onClick = onHistory) { Text(stringResource(R.string.ui_view_full_quote_history)) }
    }
}

@Composable
internal fun QuoteReader(
    quoteId: Long,
    script: RunicScript,
    onBack: () -> Unit,
    onShare: (RunicScript) -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    viewModel: ShareViewModel = hiltViewModel<ShareViewModel, ShareViewModel.Factory>(
        creationCallback = { factory -> factory.create(quoteId, script) }
    )
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reading = state as? ShareUiState.Success
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, viewModel, reading?.content?.script) {
        if (reading != null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.recordReading()
        }
    }
    var words by rememberSaveable(reading?.readByWord) { mutableStateOf(reading?.readByWord == true) }
    val studying = words && reading?.showOriginal == true && reading.content.rendering.wordBreakdown.isNotEmpty()
    ReadingFrame(viewModel.bookmarkMessages) {
        RunicTopBar(navigationIcon = {
            IconButton(onClick = { if (studying) words = false else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
            }
        }) { Text(stringResource(R.string.ui_read), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge) }
        when (val value = state) {
            ShareUiState.Loading -> ReadingSkeleton()
            is ShareUiState.Error -> ErrorState(
                title = stringResource(R.string.ui_cannot_open_quote),
                    description = value.message, onRetry = viewModel::retry
            )
            is ShareUiState.Success -> Column(Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                ReadingPage(
                    value.content, stringResource(R.string.ui_quote), value.showOriginal, words,
                        { words = !words }, viewModel::selectScript,
                    viewModel::toggleSaved, { onShare(value.content.script) }, onOpenRune
                )
            }
        }
    }
}

@Composable
private fun ReadingSkeleton() {
    val brush = rememberShimmerBrush()
    Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SkeletonRect(height = 126.dp, brush = brush)
        SkeletonRect(height = 36.dp, brush = brush)
        SkeletonRect(Modifier.fillMaxWidth(0.7f), height = 36.dp, brush = brush)
        SkeletonRect(Modifier.fillMaxWidth(0.45f), height = 18.dp, brush = brush)
    }
}

@Composable
private fun TodayPage(
    state: QuoteUiState.Success,
    calendarDay: LocalDate,
    viewModel: QuoteViewModel,
    onNavigateToShare: (Long, RunicScript) -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    onRead: (Long, RunicScript) -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val content = QuoteShareContent(state.quote, state.selectedScript, state.selectedFont, state.rendering)
    val today = calendarDay.format(DateTimeFormatter.ofPattern("d MMMM", LocalLocale.current.platformLocale))
    BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
        val study = state.wordByWordEnabled && state.showTransliteration && state.rendering.wordBreakdown.isNotEmpty()
        val drawPrint = maxHeight >= 540.dp && LocalDensity.current.fontScale < 1.5f &&
            !study && content.runicText.length <= 90
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (drawPrint && !state.quote.isUserCreated && !state.random) LakeIllustration()
            ReadingPage(
                content, if (state.random) stringResource(R.string.ui_another_quote) else today,
                state.showTransliteration, state.wordByWordEnabled,
                viewModel::toggleWordByWordMode, viewModel::updateSelectedScript,
                viewModel::toggleFavorite, { onNavigateToShare(content.quote.id, content.script) },
                onOpenRune, viewModel::getRandomQuote,
                if (state.random) viewModel::refreshQuote else null
            )
            RecentReadings(state, onRead, onNavigateToHistory)
        }
    }
}

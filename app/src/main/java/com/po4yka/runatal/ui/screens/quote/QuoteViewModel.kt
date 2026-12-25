package com.po4yka.runatal.ui.screens.quote

import com.po4yka.runatal.domain.repository.tryRecordRead
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.NoOpTranslationRepository
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.domain.repository.TranslationRepository
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.usecase.quote.BuildQuotePresentationUseCase
import com.po4yka.runatal.domain.usecase.quote.LoadQuoteSurfaceUseCase
import com.po4yka.runatal.domain.usecase.quote.QuotePresentation
import com.po4yka.runatal.domain.usecase.quote.QuoteSurfaceSource
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import com.po4yka.runatal.util.retryStorageFailures
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for the Quote screen.
 * Manages UI state and coordinates between repository and preferences.
 * Business logic is delegated to domain layer.
 */
@HiltViewModel
@Suppress("TooManyFunctions")
internal class QuoteViewModel @Inject constructor(
    private val quoteRepository: QuoteRepository,
    private val userPreferencesManager: UserPreferencesRepository,
    private val loadQuoteSurfaceUseCase: LoadQuoteSurfaceUseCase,
    private val buildQuotePresentationUseCase: BuildQuotePresentationUseCase,
    private val readingHistoryRepository: ReadingHistoryRepository
) : ViewModel() {

    internal constructor(
        quoteRepository: QuoteRepository,
        userPreferencesManager: UserPreferencesRepository,
        transliterationFactory: TransliterationFactory,
        readingHistoryRepository: ReadingHistoryRepository,
        translationRepository: TranslationRepository = NoOpTranslationRepository
    ) : this(
        quoteRepository = quoteRepository,
        userPreferencesManager = userPreferencesManager,
        readingHistoryRepository = readingHistoryRepository,
        loadQuoteSurfaceUseCase = LoadQuoteSurfaceUseCase(
            quoteRepository = quoteRepository,
            buildQuotePresentationUseCase = BuildQuotePresentationUseCase(
                ResolveQuoteRenderingUseCase(transliterationFactory, translationRepository)
            ),
            readingHistoryRepository = readingHistoryRepository
        ),
        buildQuotePresentationUseCase = BuildQuotePresentationUseCase(
            ResolveQuoteRenderingUseCase(transliterationFactory, translationRepository)
        )
    )

    private val messages = Channel<String>(Channel.BUFFERED)
    val bookmarkMessages = messages.receiveAsFlow()
    private var random = false
    private val _uiState = MutableStateFlow<QuoteUiState>(QuoteUiState.Loading)
    val uiState: StateFlow<QuoteUiState> = _uiState.asStateFlow()
    private val localWordByWordOverride = MutableStateFlow<Boolean?>(null)
    // Each explicit selection has its own identity, even for consecutive random requests.
    private class Selection(val source: QuoteSurfaceSource)
    private data class Refresh(
        val selection: Selection,
        val preferences: UserPreferences,
        val wordByWord: Boolean?
    )

    private val selection = MutableStateFlow(Selection(QuoteSurfaceSource.DAILY))
    private var displayedSelection: Selection? = null
    private var currentQuote: Quote? = null
    private var pendingScriptRead: Pair<Long, RunicScript>? = null
    private var displayedDay: java.time.LocalDate? = null
    private var latestPreferences: UserPreferences = UserPreferences()

    init {
        observeRecentQuotes()
        // Observe preferences changes and keep quote rendering in sync.
        viewModelScope.launch {
            combine(
                selection,
                userPreferencesManager.userPreferencesFlow,
                localWordByWordOverride,
                quoteRepository.observeQuoteChanges().onStart { emit(Unit) }
            ) { request, preferences, wordByWordOverride, _ ->
                Refresh(request, preferences, wordByWordOverride)
            }.retryStorageFailures {
                Log.w(TAG, "Quote observation interrupted. Retrying.", it)
                _uiState.value = QuoteUiState.Error("Could not read the library. Retrying…")
            }.collectLatest { refresh ->
                refreshObservedQuote(refresh)
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeRecentQuotes() {
        viewModelScope.launch {
            val visible = uiState.map { state ->
                (state as? QuoteUiState.Success)?.let { it.quote.id to it.selectedScript }
            }.distinctUntilChanged()
            combine(visible, readingHistoryRepository.recentQuotes()) { key, quotes -> key to quotes }
                .transformLatest { (key, quotes) ->
                    if (key != null) {
                        val items = quotes.filter { it.id != key.first }.take(3).map {
                            val item = buildQuotePresentationUseCase.renderRecent(it, key.second)
                            RecentQuoteItem(item.quote, item.runicText, item.rendering)
                        }
                        emit(key to items)
                    }
                }.retryStorageFailures {
                    _uiState.update { state ->
                        (state as? QuoteUiState.Success)?.copy(recentQuotes = emptyList()) ?: state
                    }
                    Log.w(TAG, "Recent readings unavailable", it)
                }.collect { (key, items) ->
                    _uiState.update { state ->
                        if (state is QuoteUiState.Success && state.quote.id == key.first &&
                            state.selectedScript == key.second
                        ) state.copy(recentQuotes = items) else state
                    }
                }
        }
    }

    private suspend fun refreshObservedQuote(refresh: Refresh) {
        val request = refresh.selection
        if (request !== selection.value) return
        if (latestPreferences.wordByWordTransliterationEnabled !=
            refresh.preferences.wordByWordTransliterationEnabled && refresh.wordByWord != null
        ) {
            localWordByWordOverride.value = null
            return
        }
        latestPreferences = refresh.preferences
        try {
            val selected = if (displayedSelection === request) {
                currentQuote?.let { quoteRepository.getQuoteById(it.id) }
            } else {
                null
            }
            currentCoroutineContext().ensureActive()
            if (request !== selection.value) return
            if (selected == null) {
                loadSelection(refresh)
            } else {
                applyPreferencesToCurrentQuote(selected, refresh)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IOException) {
            reportFailure(request, e)
        } catch (e: android.database.SQLException) {
            reportFailure(request, e)
        } catch (e: IllegalStateException) {
            reportFailure(request, e)
        }
    }

    private suspend fun reportFailure(request: Selection, error: Exception) {
        Log.e(TAG, "Could not load quote", error)
        currentCoroutineContext().ensureActive()
        if (request === selection.value) {
            _uiState.value = QuoteUiState.Error("Try again or choose a quote from Library.")
        }
    }

    private suspend fun loadSelection(refresh: Refresh) {
        pendingScriptRead = null
        _uiState.value = QuoteUiState.Loading
        // If Room removed the visible quote, fall back to Today instead of drawing another random one.
        val source = if (refresh.selection === displayedSelection) {
            QuoteSurfaceSource.DAILY
        } else {
            refresh.selection.source
        }
        val loaded = loadQuoteSurfaceUseCase(source, refresh.preferences.selectedScript)
        currentCoroutineContext().ensureActive()
        if (refresh.selection !== selection.value) return
        random = source == QuoteSurfaceSource.RANDOM
        displayedSelection = refresh.selection
        currentQuote = loaded?.quote
        if (loaded == null) {
            _uiState.value = QuoteUiState.Empty
        } else {
            emitSuccessState(loaded.presentation, refresh.preferences, refresh.wordByWord)
            if (!loaded.recorded) messages.send("Could not save this reading.")
        }
    }

    /** Gets a random quote instead of the daily quote. */
    fun getRandomQuote() {
        selection.value = Selection(QuoteSurfaceSource.RANDOM)
    }

    /** Refreshes once when the visible screen observes a new local calendar date. */
    fun refreshCalendarDay(day: java.time.LocalDate) {
        val previous = displayedDay
        displayedDay = day
        if (previous != null && previous != day) refreshQuote()
    }

    /**
     * Refreshes the current quote (reloads quote of the day).
     */
    fun refreshQuote() {
        selection.value = Selection(QuoteSurfaceSource.DAILY)
    }

    /**
     * Toggles the favorite status of the current quote.
     */
    fun toggleFavorite() {
        val visible = _uiState.value as? QuoteUiState.Success ?: return
        val request = displayedSelection
        viewModelScope.launch {
            try {
                val favorite = !visible.quote.isFavorite
                quoteRepository.toggleFavorite(visible.quote.id, favorite)
                val latest = _uiState.value as? QuoteUiState.Success ?: return@launch
                if (selection.value !== request || latest.quote.id != visible.quote.id) return@launch
                // The glyphs do not depend on the favorite flag. Keep the latest rendered snapshot.
                val updated = latest.quote.copy(isFavorite = favorite)
                currentQuote = updated
                _uiState.value = latest.copy(quote = updated)
            } catch (e: IOException) {
                Log.e(TAG, "Could not save favorite", e)
                messages.send("Could not update the bookmark. Try again.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Invalid favorite state", e)
                messages.send("Could not update the bookmark. Try again.")
            }
        }
    }

    /**
     * Deletes the current quote and loads a new one.
     */
    fun deleteQuote() {
        viewModelScope.launch {
            val currentState = _uiState.value
            if (currentState is QuoteUiState.Success) {
                try {
                    val request = displayedSelection
                    quoteRepository.deleteUserQuote(currentState.quote.id)
                    if (selection.value === request && currentQuote?.id == currentState.quote.id) refreshQuote()
                } catch (e: IOException) {
                    Log.e(TAG, "IO error deleting quote", e)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Invalid state deleting quote", e)
                }
            }
        }
    }

    /**
     * Updates selected script and keeps preview responsive.
     */
    fun updateSelectedScript(script: RunicScript) {
        val visible = _uiState.value as? QuoteUiState.Success ?: return
        val scriptRead = visible.quote.id to script
        pendingScriptRead = scriptRead.takeIf { visible.selectedScript != script }
        viewModelScope.launch {
            try {
                userPreferencesManager.updateSelectedScript(script)
            } catch (exception: IOException) {
                if (pendingScriptRead === scriptRead) pendingScriptRead = null
                Log.e(TAG, "Failed to save the selected script", exception)
                messages.send("Could not save your script. Try again.")
            }
        }
    }

    /** Toggles whether the Latin transliteration is visible on quote surfaces. */
    fun toggleTransliterationVisibility() {
        viewModelScope.launch {
            try {
                userPreferencesManager.toggleShowTransliteration()
            } catch (exception: IOException) {
                Log.e(TAG, "Failed to save transliteration visibility", exception)
                messages.send("Could not save your reading preference. Try again.")
            }
        }
    }

    /**
     * Toggles the local word-by-word transliteration presentation for the current screen session.
     */
    fun toggleWordByWordMode() {
        localWordByWordOverride.update { currentOverride ->
            !(currentOverride ?: latestPreferences.wordByWordTransliterationEnabled)
        }
    }

    private suspend fun applyPreferencesToCurrentQuote(quote: Quote, refresh: Refresh) {
        val preferences = refresh.preferences
        val presentation = buildQuotePresentationUseCase(
            quote = quote,
            selectedScript = preferences.selectedScript,
            recentQuoteCandidates = emptyList()
        )
        currentCoroutineContext().ensureActive()
        if (refresh.selection !== selection.value) return
        currentQuote = quote
        emitSuccessState(presentation, preferences, refresh.wordByWord)
        // Only a user selection that reached the visible quote counts as a new reading.
        val pending = pendingScriptRead ?: return
        if (pending.first != quote.id) {
            pendingScriptRead = null
        } else if (pending.second == preferences.selectedScript) {
            pendingScriptRead = null
            viewModelScope.launch {
                if (!readingHistoryRepository.tryRecordRead(quote.id, preferences.selectedScript)) {
                    messages.send("Could not save this reading.")
                }
            }
        }
    }

    private fun emitSuccessState(
        presentation: QuotePresentation,
        preferences: UserPreferences,
        wordByWordOverride: Boolean?
    ) {
        val wordByWordEnabled = wordByWordOverride ?: preferences.wordByWordTransliterationEnabled
        _uiState.update { previous ->
            val updatedRecent = (previous as? QuoteUiState.Success)?.takeIf {
                it.quote.id == presentation.quote.id && it.selectedScript == preferences.selectedScript
            }?.recentQuotes.orEmpty()
            QuoteUiState.Success(
                quote = presentation.quote,
                runicText = presentation.runicText,
                selectedScript = preferences.selectedScript,
                selectedFont = preferences.selectedFont,
                showTransliteration = preferences.showTransliteration,
                wordByWordEnabled = wordByWordEnabled,
                wordBreakdown = presentation.wordBreakdown,
                rendering = presentation.rendering,
                recentQuotes = updatedRecent,
                random = random
            )
        }
    }

    private companion object {
        const val TAG = "QuoteViewModel"
    }
}

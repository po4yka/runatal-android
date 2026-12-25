package com.po4yka.runatal.ui.screens.quotelist

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.di.DefaultDispatcher
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteLifecycleChange
import com.po4yka.runatal.domain.model.ResolvedQuoteRendering
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import com.po4yka.runatal.util.PendingMessages
import com.po4yka.runatal.util.retryStorageFailures
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ViewModel for the Library screen with tab filtering. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
internal class QuoteListViewModel @Inject constructor(
    private val quoteRepository: QuoteRepository,
    private val userPreferencesManager: UserPreferencesRepository,
    resolveQuoteRenderingUseCase: ResolveQuoteRenderingUseCase,
    @param:DefaultDispatcher private val preparationDispatcher: CoroutineDispatcher
) : ViewModel() {

    private val preparation = QuoteListPreparation(resolveQuoteRenderingUseCase)

    private val _uiState = MutableStateFlow(QuoteListUiState(isLoading = true))
    val uiState: StateFlow<QuoteListUiState> = _uiState.asStateFlow()
    private val currentFilter = MutableStateFlow(QuoteFilter.ALL)
    private val searchQuery = MutableStateFlow("")
    private val pendingSearchWrite = MutableStateFlow<SearchWrite?>(null)
    private var lastPersistedSearch: SearchWrite? = null
    private var filterWasChanged = false
    private var observer: Job? = null
    private val _events = PendingMessages<QuoteListEvent>()
    val events = _events.current

    /** @suppress */
    companion object {
        private const val SEARCH_PERSIST_DELAY_MS = 300L
        private const val TAG = "QuoteListViewModel"
    }

    init {
        viewModelScope.launch { persistSearchUpdates() }
        observer = viewModelScope.launch {
            // Restore filters only on the first load. A retry must keep edits made during the outage.
            val prefs = userPreferencesManager.userPreferencesFlow.first()
            if (!filterWasChanged) currentFilter.value = QuoteFilter.fromPersistedValue(prefs.quoteListFilter)
            if (pendingSearchWrite.value == null) searchQuery.value = prefs.quoteSearchQuery
            observeQuotes()
        }
    }

    /** Restart the same observation immediately instead of waiting for its automatic retry. */
    fun retry() {
        if (!_uiState.value.loadError) return
        observer?.cancel()
        _uiState.update { it.copy(isLoading = true, loadError = false) }
        observer = viewModelScope.launch { observeQuotes() }
    }

    private suspend fun observeQuotes() {
        var loadFailureReported = false
        fun reportLoadFailure(failure: Throwable) {
            if (loadFailureReported) return
            loadFailureReported = true
            Log.e(TAG, "Cannot load quotes", failure)
            _uiState.update { it.copy(isLoading = false, loadError = true) }
            _events.add(QuoteListEvent.ShowMessage("Failed to load quotes"))
        }

        fun <T> Flow<T>.recoverLibraryRead() = catch { failure ->
            if (failure is CancellationException || failure !is IllegalStateException) throw failure
            throw IOException("Library state unavailable", failure)
        }.retryStorageFailures(::reportLoadFailure)

        val sources = combine(
            quoteRepository.getAllQuotesFlow(),
            userPreferencesManager.userPreferencesFlow
        ) { quotes, preferences -> QuoteListSourceState(quotes, preferences) }
        val filters = combine(currentFilter, searchQuery) { filter, query -> QuoteListFilterState(filter, query) }

        combine(sources, filters) { source, filter -> source to filter }
            .recoverLibraryRead()
            .flatMapLatest { (source, filter) ->
                // A different filter, query, or library snapshot cancels an obsolete retry immediately.
                flow {
                    val result = withContext(preparationDispatcher) {
                        preparation.prepare(
                            source.allQuotes, source.preferences.selectedScript,
                            source.preferences.selectedFont, filter.currentFilter, filter.searchQuery
                        )
                    }
                    emit(result)
                }.recoverLibraryRead()
            }.collect { newState ->
                if (newState.currentFilter == currentFilter.value && newState.searchQuery == searchQuery.value) {
                    loadFailureReported = false
                    _uiState.value = newState
                }
            }
    }

    /** Acknowledge only after the snackbar returns a result. */
    suspend fun canUndo(change: QuoteLifecycleChange): Boolean = try {
        quoteRepository.isCurrentChange(change)
    } catch (exception: IOException) {
        showLifecycleFailure(exception)
        false
    }

    fun snackbarHandled(event: QuoteListEvent): Boolean = _events.acknowledge(event)

    /** Changes the active tab filter and persists it. */
    fun setFilter(filter: QuoteFilter) {
        filterWasChanged = true
        currentFilter.value = filter
        _uiState.update { it.copy(currentFilter = filter) }
        viewModelScope.launch {
            try {
                userPreferencesManager.updateQuoteListFilter(filter.persistedValue)
            } catch (exception: IOException) {
                Log.e(TAG, "Failed to save the library filter", exception)
                _events.add(QuoteListEvent.ShowMessage("Could not save the library filter"))
            }
        }
    }

    /** Applies search immediately; one writer coalesces pending edits and flushes on navigation. */
    fun updateSearchQuery(query: String) {
        searchQuery.value = query
        _uiState.update { it.copy(searchQuery = query) }
        pendingSearchWrite.value = SearchWrite(query, userPreferencesManager.reserveQuoteSearchWrite())
    }

    private suspend fun persistSearchUpdates() {
        try {
            pendingSearchWrite.filterNotNull().debounce(SEARCH_PERSIST_DELAY_MS).collect { persistSearch(it) }
        } finally {
            withContext(NonCancellable) {
                pendingSearchWrite.value?.let { if (it != lastPersistedSearch) persistSearch(it) }
            }
        }
    }

    private suspend fun persistSearch(write: SearchWrite) {
        try {
            // Finish the in-flight durable edit; cancellation then flushes only the newest pending value.
            withContext(NonCancellable) {
                userPreferencesManager.updateQuoteSearchQuery(write.query, write.generation)
                lastPersistedSearch = write
            }
        } catch (exception: IOException) {
            Log.e(TAG, "Failed to persist Library search", exception)
            val message = "Couldn't save the search. Your current results remain available."
            _events.add(QuoteListEvent.ShowMessage(message))
        }
    }

    /** Toggles the favorite status of a quote. */
    fun toggleFavorite(quote: Quote) {
        viewModelScope.launch {
            try {
                quoteRepository.toggleFavorite(quote.id, !quote.isFavorite)
            } catch (e: IOException) {
                Log.e(TAG, "IO error toggling favorite", e)
                _events.add(QuoteListEvent.ShowMessage("Could not update the bookmark. Try again."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Invalid state toggling favorite", e)
                _events.add(QuoteListEvent.ShowMessage("Could not update the bookmark. Try again."))
            }
        }
    }

    /** Moves a custom quote to retained trash and provides an exact undo receipt. */
    fun deleteQuote(quote: Quote) = moveQuote(quote, quoteRepository::deleteUserQuote)

    /** Archives an active quote until it is restored. */
    fun archiveQuote(quote: Quote) = moveQuote(quote, quoteRepository::archiveQuote)

    /** Hides an active quote until it is restored from the Hidden tab. */
    fun hideQuote(quote: Quote) = moveQuote(quote, quoteRepository::hideQuote)

    private fun moveQuote(quote: Quote, command: suspend (Long) -> QuoteLifecycleChange) {
        viewModelScope.launch {
            try {
                val change = command(quote.id)
                _events.add(QuoteListEvent.QuoteMoved(change))
            } catch (exception: IOException) {
                showLifecycleFailure(exception)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IllegalStateException) {
                showLifecycleFailure(exception)
            }
        }
    }

    /** Undoes a state mutation without reinserting a stale quote snapshot. */
    fun undoQuoteMove(change: QuoteLifecycleChange) {
        viewModelScope.launch {
            try {
                quoteRepository.undoLifecycleChange(change)
            } catch (exception: IOException) {
                showLifecycleFailure(exception)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IllegalStateException) {
                showLifecycleFailure(exception)
            }
        }
    }

    private fun showLifecycleFailure(exception: Exception) {
        Log.e(TAG, "Quote lifecycle action failed", exception)
        _events.add(QuoteListEvent.ShowMessage("Could not change this quote. Try again."))
    }

    private data class SearchWrite(val query: String, val generation: Long)
}

private data class QuoteListSourceState(
    val allQuotes: List<Quote>,
    val preferences: UserPreferences
)

private data class QuoteListFilterState(
    val currentFilter: QuoteFilter,
    val searchQuery: String
)

/** UI state for the Library screen. */
data class QuoteListUiState(
    val quotes: List<Quote> = emptyList(),
    val quoteItems: List<QuoteListItemUiModel> = emptyList(),
    val currentFilter: QuoteFilter = QuoteFilter.ALL,
    val searchQuery: String = "",
    val selectedScript: RunicScript = RunicScript.ELDER_FUTHARK,
    val selectedFont: String = "noto",
    val isLoading: Boolean = false,
    val loadError: Boolean = false,
    val filterCounts: Map<QuoteFilter, Int> = emptyMap()
)

/** Presentation model for quotes rendered in the library list and actions sheet. */
data class QuoteListItemUiModel(
    val quote: Quote,
    val runicPreviewText: String,
    val rendering: ResolvedQuoteRendering
)

/** One-off UI events emitted by the library screen. */
sealed interface QuoteListEvent {
    /** Shows transient feedback to the user. */
    data class ShowMessage(val message: String) : QuoteListEvent

    /** Provides the exact receipt for a successful, reversible lifecycle action. */
    data class QuoteMoved(val change: QuoteLifecycleChange) : QuoteListEvent
}

/** Library tabs keep stable keys for saved filter preferences. */
enum class QuoteFilter(
    val displayName: String,
    val persistedValue: String
) {
    ALL("All", "all"),
    FAVORITES("Saved", "favorites"),
    USER_CREATED("Mine", "user_created");

    /** @suppress */
    companion object {
        /** Restores filter from persisted string value. */
        fun fromPersistedValue(value: String): QuoteFilter {
            return entries.firstOrNull { it.persistedValue == value } ?: ALL
        }
    }
}

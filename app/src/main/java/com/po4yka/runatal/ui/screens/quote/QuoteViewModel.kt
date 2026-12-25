package com.po4yka.runatal.ui.screens.quote

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.data.preferences.UserPreferences
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.repository.NoOpTranslationRepository
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.domain.repository.TranslationRepository
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.usecase.quote.BuildQuotePresentationUseCase
import com.po4yka.runatal.domain.usecase.quote.LoadQuoteSurfaceUseCase
import com.po4yka.runatal.domain.usecase.quote.QuotePresentation
import com.po4yka.runatal.domain.usecase.quote.QuoteSurfaceSource
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    private val userPreferencesManager: UserPreferencesManager,
    private val loadQuoteSurfaceUseCase: LoadQuoteSurfaceUseCase,
    private val buildQuotePresentationUseCase: BuildQuotePresentationUseCase,
    private val readingHistoryRepository: ReadingHistoryRepository
) : ViewModel() {

    internal constructor(
        quoteRepository: QuoteRepository,
        userPreferencesManager: UserPreferencesManager,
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

    private val _uiState = MutableStateFlow<QuoteUiState>(QuoteUiState.Loading)
    val uiState: StateFlow<QuoteUiState> = _uiState.asStateFlow()
    private val localWordByWordOverride = MutableStateFlow<Boolean?>(null)
    private var random = false
    private var currentQuote: Quote? = null
    private var pendingScriptRead: Pair<Long, RunicScript>? = null
    private var displayedDay: java.time.LocalDate? = null
    private var recentQuoteCandidates: List<Quote> = emptyList()
    private var latestPreferences: UserPreferences = UserPreferences()

    init {
        // Observe preferences changes and keep quote rendering in sync.
        viewModelScope.launch {
            combine(
                userPreferencesManager.userPreferencesFlow,
                localWordByWordOverride,
                quoteRepository.observeQuoteChanges().onStart { emit(Unit) }
            ) { preferences, wordByWordOverride, _ ->
                preferences to wordByWordOverride
            }.collectLatest { (preferences, wordByWordOverride) ->
                refreshObservedQuote(preferences, wordByWordOverride)
            }
        }
    }

    private suspend fun refreshObservedQuote(preferences: UserPreferences, wordByWordOverride: Boolean?) {
        try {
            latestPreferences = preferences
            currentQuote = currentQuote?.let { quoteRepository.getQuoteById(it.id) }
            if (currentQuote == null) {
                loadQuoteOfTheDay(preferences = preferences, showLoading = true)
            } else {
                applyPreferencesToCurrentQuote(preferences, wordByWordOverride)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IOException) {
            showReadingError(e)
        } catch (e: IllegalStateException) {
            showReadingError(e)
        }
    }

    /**
     * Loads the quote of the day based on current preferences.
     */
    private suspend fun loadQuoteOfTheDay(
        preferences: UserPreferences? = null,
        showLoading: Boolean = true
    ) {
        pendingScriptRead = null
        if (showLoading) {
            _uiState.update { QuoteUiState.Loading }
        }

        try {
            val resolvedPreferences = preferences ?: userPreferencesManager.userPreferencesFlow.first()
            val loadedQuoteSurface = loadQuoteSurfaceUseCase(
                source = QuoteSurfaceSource.DAILY,
                selectedScript = resolvedPreferences.selectedScript
            )

            if (loadedQuoteSurface != null) {
                random = false
                currentQuote = loadedQuoteSurface.quote
                recentQuoteCandidates = loadedQuoteSurface.recentQuoteCandidates
                emitSuccessState(loadedQuoteSurface.presentation, resolvedPreferences)
            } else {
                currentQuote = null
                recentQuoteCandidates = emptyList()
                _uiState.update { QuoteUiState.Empty }
            }
        } catch (e: IOException) {
            showReadingError(e)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            showReadingError(e)
        }
    }

    /**
     * Gets a random quote instead of the daily quote.
     */
    fun getRandomQuote() {
        pendingScriptRead = null
        viewModelScope.launch {
            _uiState.update { QuoteUiState.Loading }

            try {
                val preferences = userPreferencesManager.userPreferencesFlow.first()
                val loadedQuoteSurface = loadQuoteSurfaceUseCase(
                    source = QuoteSurfaceSource.RANDOM,
                    selectedScript = preferences.selectedScript
                )

                if (loadedQuoteSurface != null) {
                    random = true
                    currentQuote = loadedQuoteSurface.quote
                    recentQuoteCandidates = loadedQuoteSurface.recentQuoteCandidates
                    emitSuccessState(loadedQuoteSurface.presentation, preferences)
                } else {
                    currentQuote = null
                    recentQuoteCandidates = emptyList()
                    _uiState.update { QuoteUiState.Empty }
                }
            } catch (e: IOException) {
                showReadingError(e)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                showReadingError(e)
            }
        }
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
        viewModelScope.launch {
            loadQuoteOfTheDay(showLoading = true)
        }
    }

    /**
     * Toggles the favorite status of the current quote.
     */
    fun toggleFavorite() {
        val quote = (_uiState.value as? QuoteUiState.Success)?.quote ?: return
        viewModelScope.launch {
            try {
                val saved = !quote.isFavorite
                quoteRepository.toggleFavorite(quote.id, saved)
                if (currentQuote?.id == quote.id) {
                    currentQuote = currentQuote?.copy(isFavorite = saved)
                    applyPreferencesToCurrentQuote(latestPreferences)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                Log.e(TAG, "Bookmark write failed", error)
                messages.send("Could not update the bookmark. Try again.")
            } catch (error: IllegalStateException) {
                Log.e(TAG, "Bookmark state changed", error)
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
                    quoteRepository.deleteUserQuote(currentState.quote.id)
                    currentQuote = null
                    loadQuoteOfTheDay(showLoading = true)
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
        val selection = visible.quote.id to script
        pendingScriptRead = selection.takeIf { visible.selectedScript != script }
        viewModelScope.launch {
            try {
                userPreferencesManager.updateSelectedScript(script)
            } catch (exception: IOException) {
                if (pendingScriptRead === selection) pendingScriptRead = null
                Log.e(TAG, "Failed to save the selected script", exception)
            }
        }
    }

    /** Toggles whether the Latin transliteration is visible on quote surfaces. */
    fun toggleTransliterationVisibility() {
        viewModelScope.launch {
            val currentPreferences = userPreferencesManager.userPreferencesFlow.first()
            userPreferencesManager.updateShowTransliteration(!currentPreferences.showTransliteration)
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

    private suspend fun applyPreferencesToCurrentQuote(
        preferences: UserPreferences,
        wordByWordOverride: Boolean? = localWordByWordOverride.value
    ) {
        val quote = currentQuote ?: return
        val presentation = buildQuotePresentationUseCase(
            quote = quote,
            selectedScript = preferences.selectedScript,
            recentQuoteCandidates = recentQuoteCandidates
        )
        emitSuccessState(presentation, preferences, wordByWordOverride)
        // Only a user selection that reached the visible quote counts as a new reading.
        val pending = pendingScriptRead ?: return
        if (pending.first != quote.id) {
            pendingScriptRead = null
        } else if (pending.second == preferences.selectedScript) {
            pendingScriptRead = null
            viewModelScope.launch {
                try {
                    readingHistoryRepository.recordRead(quote.id, preferences.selectedScript)
                } catch (exception: IOException) {
                    Log.e(TAG, "Failed to record the selected script", exception)
                }
            }
        }
    }

    private suspend fun emitSuccessState(
        presentation: QuotePresentation,
        preferences: UserPreferences,
        wordByWordOverride: Boolean? = localWordByWordOverride.value
    ) {
        val wordByWordEnabled = wordByWordOverride ?: preferences.wordByWordTransliterationEnabled
        val updatedRecent = presentation.recentQuotes.map { item ->
            RecentQuoteItem(
                quote = item.quote,
                runicText = item.runicText,
                rendering = item.rendering
            )
        }
        _uiState.update {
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

    private fun showReadingError(error: Exception) {
        Log.e(TAG, "Could not load quote", error)
        _uiState.value = QuoteUiState.Error("Try again or choose a quote from Library.")
    }

    private companion object {
        const val TAG = "QuoteViewModel"
    }
}

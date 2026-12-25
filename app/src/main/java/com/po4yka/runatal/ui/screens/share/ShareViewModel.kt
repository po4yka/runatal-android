package com.po4yka.runatal.ui.screens.share

import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.domain.repository.tryRecordRead
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.domain.usecase.quote.BuildQuotePresentationUseCase
import com.po4yka.runatal.util.ShareAppearance
import com.po4yka.runatal.util.ShareTemplate
import com.po4yka.runatal.util.retryStorageFailures
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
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
 * ViewModel for the share quote screen.
 */
@HiltViewModel(assistedFactory = ShareViewModel.Factory::class)
internal class ShareViewModel @AssistedInject constructor(
    private val quoteRepository: QuoteRepository,
    @Assisted private val quoteId: Long,
    private val buildQuotePresentationUseCase: BuildQuotePresentationUseCase,
    private val userPreferencesManager: UserPreferencesRepository,
    private val history: ReadingHistoryRepository,
    @Assisted script: RunicScript? = null
) : ViewModel() {

    private val scriptChoice = MutableStateFlow(script)
    private var loadJob: Job? = null
    private val messages = Channel<String>(Channel.BUFFERED)
    val bookmarkMessages = messages.receiveAsFlow()

    private val _uiState = MutableStateFlow<ShareUiState>(ShareUiState.Loading)
    val uiState: StateFlow<ShareUiState> = _uiState.asStateFlow()

    private val _selectedTemplate = MutableStateFlow(ShareTemplate.CARD)
    val selectedTemplate: StateFlow<ShareTemplate> = _selectedTemplate.asStateFlow()

    private val _selectedAppearance = MutableStateFlow(ShareAppearance.DARK)
    val selectedAppearance: StateFlow<ShareAppearance> = _selectedAppearance.asStateFlow()

    /** Creates an entry-scoped ViewModel with the typed navigation argument. */
    @AssistedFactory
    interface Factory {
        /** Creates the ViewModel for the selected navigation entry. */
        fun create(quoteId: Long, script: RunicScript?): ShareViewModel
    }

    /** @suppress */
    companion object {
        private const val TAG = "ShareViewModel"
    }

    init {
        if (quoteId > 0L) {
            loadQuote()
        } else {
            _uiState.value = ShareUiState.Error("Quote not found")
        }
    }

    /** Preview another alphabet without changing the global default. */
    fun selectScript(script: RunicScript) {
        scriptChoice.value = script
    }

    /** Only a visible reader counts. Share previews use the same rendering without this event. */
    fun recordReading() {
        val content = (_uiState.value as? ShareUiState.Success)?.content ?: return
        viewModelScope.launch {
            if (!history.tryRecordRead(content.quote.id, content.script)) {
                messages.send("Could not save this reading.")
            }
        }
    }

    /** Save the visible quote without changing the reading selection. */
    fun toggleSaved() {
        val quote = (_uiState.value as? ShareUiState.Success)?.content?.quote ?: return
        viewModelScope.launch {
            try {
                quoteRepository.toggleFavorite(quote.id, !quote.isFavorite)
            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: IOException) {
                Log.e(TAG, "Bookmark write failed", exception)
                messages.send("Could not update the bookmark. Try again.")
            } catch (exception: IllegalStateException) {
                Log.e(TAG, "Bookmark state changed", exception)
                messages.send("Could not update the bookmark. Try again.")
            }
        }
    }

    private fun loadQuote() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.value = ShareUiState.Loading
            combine(
                userPreferencesManager.userPreferencesFlow,
                quoteRepository.observeQuoteChanges().onStart { emit(Unit) },
                scriptChoice
            ) { preferences, _, choice ->
                preferences.copy(selectedScript = choice ?: preferences.selectedScript)
            }.retryStorageFailures {
                Log.w(TAG, "Share observation interrupted. Retrying.", it)
                _uiState.value = ShareUiState.Error("Could not read the library. Retrying…")
            }.collectLatest { preferences ->
                try {
                    val quote = quoteRepository.getQuoteById(quoteId)
                    _uiState.value = if (quote == null) ShareUiState.Error("Quote not found")
                        else ShareUiState.Success(
                            resolveShareQuote(quote, preferences), preferences.showTransliteration,
                            preferences.wordByWordTransliterationEnabled
                        )
                } catch (e: android.database.SQLException) {
                    Log.e(TAG, "Cannot read shared quote", e)
                    _uiState.value = ShareUiState.Error("Could not read the library")
                } catch (e: IOException) {
                    Log.e(TAG, "IO error loading quote", e)
                    _uiState.value = ShareUiState.Error("Cannot read this quote right now. Try opening it again.")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Invalid state loading quote", e)
                    _uiState.value = ShareUiState.Error("Cannot read this quote right now. Try opening it again.")
                }
            }
        }
    }

    /** Selects a share template style. */
    fun selectTemplate(template: ShareTemplate) {
        _selectedTemplate.update { template }
    }

    /** Selects the preview appearance and export theme. */
    fun selectAppearance(appearance: ShareAppearance) {
        _selectedAppearance.update { appearance }
    }

    /** Retries loading the quote after an error. */
    fun retry() {
        if (quoteId != 0L) {
            loadQuote()
        }
    }

    private suspend fun resolveShareQuote(quote: Quote, preferences: UserPreferences): QuoteShareContent {
        val presentation = buildQuotePresentationUseCase(quote, preferences.selectedScript, emptyList())
        return QuoteShareContent(quote, preferences.selectedScript, preferences.selectedFont, presentation.rendering)
    }

}

/**
 * UI state for the share screen.
 */
sealed interface ShareUiState {
    /** Quote data is being loaded. */
    data object Loading : ShareUiState

    /** Quote loaded successfully. */
    data class Success(
        val content: QuoteShareContent,
        val showOriginal: Boolean,
        val readByWord: Boolean
    ) : ShareUiState

    /** An error occurred while loading the quote. */
    data class Error(val message: String) : ShareUiState
}

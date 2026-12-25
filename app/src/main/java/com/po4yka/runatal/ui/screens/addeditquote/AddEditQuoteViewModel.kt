package com.po4yka.runatal.ui.screens.addeditquote

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteInputPolicy
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.di.DefaultDispatcher
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.usecase.addeditquote.AddEditQuoteEditorInteractors
import com.po4yka.runatal.domain.usecase.addeditquote.QuotePreviewSet
import com.po4yka.runatal.domain.usecase.addeditquote.SaveEditableQuoteRequest
import com.po4yka.runatal.util.takeUtf16Budget
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * ViewModel for adding or editing user-created quotes.
 * Provides live preview of runic transliteration as user types.
 */
@HiltViewModel(assistedFactory = AddEditQuoteViewModel.Factory::class)
internal class AddEditQuoteViewModel @AssistedInject constructor(
    private val quoteRepository: QuoteRepository,
    private val userPreferencesManager: UserPreferencesRepository,
    @Assisted private var quoteId: Long,
    private val editorInteractors: AddEditQuoteEditorInteractors,
    @param:DefaultDispatcher private val translationDispatcher: CoroutineDispatcher,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private var draftScript = savedStateHandle.get<String>(DRAFT_SCRIPT)?.let { name ->
        RunicScript.entries.firstOrNull { it.name == name }
    }
    private var previewJob: Job? = null
    private var loadedQuoteId: Long? = null
    private var loadedQuote: Quote? = null
    private var initialTextLatin: String = ""
    private var initialAuthor: String = ""
    private var hasAttemptedSave: Boolean = false

    private val _uiState = MutableStateFlow(
        AddEditQuoteUiState(
            selectedScript = draftScript ?: RunicScript.DEFAULT,
            textLatin = restoreDraft(DRAFT_TEXT, QuoteInputPolicy.MAX_QUOTE_LENGTH),
            author = restoreDraft(DRAFT_AUTHOR, QuoteInputPolicy.MAX_AUTHOR_LENGTH),
            finished = savedStateHandle[FINISHED] ?: false,
            showConfirmation = savedStateHandle[SAVED_CONFIRMATION] ?: false
        )
    )
    val uiState: StateFlow<AddEditQuoteUiState> = _uiState.asStateFlow()
    private val _events = Channel<AddEditQuoteEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Creates an entry-scoped editor for a new quote (zero) or the selected quote. */
    @AssistedFactory
    interface Factory {
        /** Creates the ViewModel for the selected navigation entry. */
        fun create(quoteId: Long): AddEditQuoteViewModel
    }

    /** Constants for validation limits. */
    companion object {
        private const val TAG = "AddEditQuoteViewModel"
        private const val OVERFLOW_UNITS = 2
        private const val FINISHED = "editor.finished"
        private const val DRAFT_SCRIPT = "editor.script"
        private const val DRAFT_TEXT = "editor.text"
        private const val DRAFT_AUTHOR = "editor.author"
        private const val SAVED_QUOTE_ID = "editor.quoteId"
        private const val SAVED_CONFIRMATION = "editor.confirmation"
        private const val INITIAL_TEXT = "editor.initialText"
        private const val INITIAL_AUTHOR = "editor.initialAuthor"
    }

    init {
        viewModelScope.launch {
            // Load preferences
            userPreferencesManager.userPreferencesFlow.collectLatest { prefs ->
                _uiState.update {
                    it.copy(
                        selectedScript = draftScript ?: prefs.selectedScript,
                        selectedFont = prefs.selectedFont
                    )
                }
                recomputeDerivedState()
            }
        }

        this.quoteId = savedStateHandle[SAVED_QUOTE_ID] ?: quoteId
        updateRunicPreviews(_uiState.value.textLatin)
        recomputeDerivedState()
        if (!_uiState.value.finished) initializeQuoteIfNeeded(this.quoteId)
    }

    /**
     * Loads quote data for editing when a quote ID is provided.
     * Safe to call multiple times; already-loaded IDs are ignored.
     */
    fun initializeQuoteIfNeeded(quoteId: Long) {
        if (quoteId == 0L || loadedQuoteId == quoteId) {
            return
        }

        this.quoteId = quoteId
        loadedQuoteId = quoteId
        _uiState.update { it.copy(isLoading = true, loadError = null, canSave = false) }

        viewModelScope.launch {
            try {
                val loadedEditableQuote = editorInteractors.loadEditableQuoteUseCase(quoteId)
                if (loadedEditableQuote == null) {
                    _uiState.update { it.copy(loadError = "Quote is missing or cannot be edited") }
                    return@launch
                }
                loadedQuote = loadedEditableQuote
                initialTextLatin = savedStateHandle[INITIAL_TEXT] ?: loadedEditableQuote.textLatin
                initialAuthor = savedStateHandle[INITIAL_AUTHOR] ?: loadedEditableQuote.author
                savedStateHandle[INITIAL_TEXT] = initialTextLatin
                savedStateHandle[INITIAL_AUTHOR] = initialAuthor
                _uiState.update {
                    it.copy(
                        textLatin = savedStateHandle[DRAFT_TEXT] ?: loadedEditableQuote.textLatin,
                        author = savedStateHandle[DRAFT_AUTHOR] ?: loadedEditableQuote.author,
                        historicalFidelity = loadedEditableQuote.renderingFidelity.takeIf {
                            loadedEditableQuote.renderingMode == TranslationMode.TRANSLATE
                        },
                        youngerVariant = loadedEditableQuote.renderingYoungerVariant,
                        createdAtMillis = loadedEditableQuote.createdAt,
                        isEditing = true
                    )
                }
                savedStateHandle[DRAFT_TEXT] = _uiState.value.textLatin
                savedStateHandle[DRAFT_AUTHOR] = _uiState.value.author
                updateRunicPreviews(_uiState.value.textLatin)
            } catch (exception: IOException) {
                Log.e(TAG, "Failed to load editable quote", exception)
                _uiState.update { it.copy(loadError = "Failed to load quote") }
            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: IllegalStateException) {
                Log.e(TAG, "Invalid editable quote state", exception)
                _uiState.update { it.copy(loadError = "Failed to load quote") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
                recomputeDerivedState()
            }
        }
    }

    /** Retries loading an existing quote after an error. */
    fun retryLoading() {
        if (_uiState.value.isLoading || quoteId == 0L) return
        loadedQuoteId = null
        initializeQuoteIfNeeded(quoteId)
    }

    private fun restoreDraft(key: String, limit: Int): String {
        val raw = savedStateHandle.get<String>(key) ?: return ""
        return raw.limitDraft(limit).also { savedStateHandle[key] = it }
    }

    // Keep a complete overflow character so validation cannot accept a truncated paste.
    private fun String.limitDraft(limit: Int): String = takeUtf16Budget(limit + OVERFLOW_UNITS)

    /**
     * Updates the Latin text and regenerates runic previews.
     */
    fun updateTextLatin(text: String) {
        if (!_uiState.value.isEditable) return
        val bounded = text.limitDraft(QuoteInputPolicy.MAX_QUOTE_LENGTH)
        savedStateHandle[DRAFT_TEXT] = bounded
        _uiState.update { it.copy(textLatin = bounded) }
        updateRunicPreviews(bounded)
        recomputeDerivedState()
    }

    /**
     * Updates the author name.
     */
    fun updateAuthor(author: String) {
        if (!_uiState.value.isEditable) return
        val bounded = author.limitDraft(QuoteInputPolicy.MAX_AUTHOR_LENGTH)
        savedStateHandle[DRAFT_AUTHOR] = bounded
        _uiState.update { it.copy(author = bounded) }
        recomputeDerivedState()
    }

    /**
     * Updates the selected script for preview.
     */
    fun updateSelectedScript(script: RunicScript) {
        draftScript = script
        savedStateHandle[DRAFT_SCRIPT] = script.name
        _uiState.update { it.copy(selectedScript = script) }
        recomputeDerivedState()
    }

    /**
     * Saves the quote to the database and shows confirmation.
     */
    fun saveQuote() {
        if (!_uiState.value.isEditable) return
        hasAttemptedSave = true
        recomputeDerivedState()
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(isSaving = true, canSave = false) }

        viewModelScope.launch {
            try {
                val result = editorInteractors.saveEditableQuoteUseCase(
                    SaveEditableQuoteRequest(
                        quoteId = quoteId,
                        textLatin = state.textLatin,
                        author = state.author,
                        existingQuote = loadedQuote,
                        createdAtMillis = state.createdAtMillis,
                        isEditing = state.isEditing,
                        initialTextLatin = initialTextLatin,
                        initialAuthor = initialAuthor
                    )
                )
                quoteId = result.savedQuote.id
                savedStateHandle[SAVED_QUOTE_ID] = quoteId
                savedStateHandle[DRAFT_TEXT] = result.savedQuote.textLatin
                savedStateHandle[DRAFT_AUTHOR] = result.savedQuote.author
                savedStateHandle[SAVED_CONFIRMATION] = !state.isEditing
                loadedQuoteId = result.savedQuote.id
                loadedQuote = result.savedQuote
                initialTextLatin = result.savedQuote.textLatin
                initialAuthor = result.savedQuote.author
                savedStateHandle[INITIAL_TEXT] = initialTextLatin
                savedStateHandle[INITIAL_AUTHOR] = initialAuthor
                if (state.isEditing) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            hasUnsavedChanges = false,
                            createdAtMillis = result.savedQuote.createdAt
                        )
                    }
                    finishEditing()
                } else {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            hasUnsavedChanges = false,
                            createdAtMillis = result.savedQuote.createdAt,
                            showConfirmation = true
                        )
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "IO error saving quote", e)
                _uiState.update { it.copy(isSaving = false) }
                recomputeDerivedState()
                _events.send(AddEditQuoteEvent.ShowMessage("Could not save. Your draft is still here."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Invalid state saving quote", e)
                _uiState.update { it.copy(isSaving = false) }
                recomputeDerivedState()
                _events.send(AddEditQuoteEvent.ShowMessage("Could not save. Copy your draft and reopen the quote."))
            }
        }
    }

    /**
     * Deletes the current quote being edited.
     */
    fun deleteQuote() {
        if (quoteId == 0L || !_uiState.value.isEditable) return
        _uiState.update { it.copy(isDeleting = true, canSave = false) }
        viewModelScope.launch {
            try {
                quoteRepository.deleteUserQuote(quoteId)
                finishEditing()
            } catch (e: IOException) {
                Log.e(TAG, "IO error deleting quote", e)
                _uiState.update { it.copy(isDeleting = false) }
                recomputeDerivedState()
                _events.send(AddEditQuoteEvent.ShowMessage("Could not move this quote to trash."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Invalid state deleting quote", e)
                _uiState.update { it.copy(isDeleting = false) }
                recomputeDerivedState()
                _events.send(AddEditQuoteEvent.ShowMessage("Could not move this quote to trash."))
            }
        }
    }

    private fun finishEditing() {
        savedStateHandle[FINISHED] = true
        _uiState.update {
            it.copy(finished = true, isDeleting = false, hasUnsavedChanges = false, canSave = false)
        }
    }

    /**
     * Resets the form for creating another quote after confirmation.
     */
    fun resetForNewQuote() {
        previewJob?.cancel()
        savedStateHandle.remove<String>(INITIAL_TEXT)
        savedStateHandle.remove<String>(INITIAL_AUTHOR)
        savedStateHandle.remove<String>(DRAFT_TEXT)
        savedStateHandle.remove<String>(DRAFT_AUTHOR)
        savedStateHandle.remove<Long>(SAVED_QUOTE_ID)
        savedStateHandle.remove<Boolean>(SAVED_CONFIRMATION)
        savedStateHandle.remove<Boolean>(FINISHED)
        quoteId = 0L
        loadedQuoteId = null
        loadedQuote = null
        initialTextLatin = ""
        initialAuthor = ""
        hasAttemptedSave = false
        _uiState.update {
            AddEditQuoteUiState(
                selectedScript = it.selectedScript,
                selectedFont = it.selectedFont
            )
        }
    }

    private fun updateRunicPreviews(text: String) {
        previewJob?.cancel()
        val quote = loadedQuote
        if (quote?.renderingMode != TranslationMode.TRANSLATE) {
            applyPreviews(editorInteractors.buildQuotePreviewsUseCase(text, quote))
            return
        }

        val source = QuoteInputPolicy.prepareSourceText(text)
        applyPreviews(QuotePreviewSet(), pending = source.isNotBlank())
        if (source.isBlank()) return
        previewJob = viewModelScope.launch {
            val previews = withContext(translationDispatcher) {
                editorInteractors.historicalPreviews(source, quote)
            }
            applyPreviews(previews)
            recomputeDerivedState()
        }
    }

    private fun applyPreviews(previews: QuotePreviewSet, pending: Boolean = false) {
        _uiState.update {
            it.copy(
                runicElderPreview = previews.elder,
                runicYoungerPreview = previews.younger,
                runicCirthPreview = previews.cirth,
                isPreviewLoading = pending
            )
        }
    }

    private fun recomputeDerivedState() {
        val state = _uiState.value
        val evaluation = editorInteractors.evaluateQuoteDraftUseCase(
            textLatin = state.textLatin,
            author = state.author,
            isEditing = state.isEditing,
            initialTextLatin = initialTextLatin,
            initialAuthor = initialAuthor,
            hasAttemptedSave = hasAttemptedSave
        )

        val sourceUnchanged = QuoteInputPolicy.prepareSourceText(state.textLatin) == initialTextLatin
        val previewAllowsSave = state.historicalFidelity == null || sourceUnchanged ||
            (!state.isPreviewLoading && state.selectedPreview.isNotBlank())
        _uiState.update {
            it.copy(
                quoteTextError = evaluation.quoteTextError,
                authorError = evaluation.authorError,
                quoteCharCount = evaluation.quoteCharCount,
                authorCharCount = evaluation.authorCharCount,
                hasUnsavedChanges = !it.finished && evaluation.hasUnsavedChanges,
                canSave = evaluation.canSave && it.isEditable && previewAllowsSave
            )
        }
    }

}

/**
 * UI state for add/edit quote screen.
 */
data class AddEditQuoteUiState(
    val textLatin: String = "",
    val author: String = "",
    val runicElderPreview: String = "",
    val runicYoungerPreview: String = "",
    val runicCirthPreview: String = "",
    val historicalFidelity: TranslationFidelity? = null,
    val youngerVariant: YoungerFutharkVariant = YoungerFutharkVariant.DEFAULT,
    val isPreviewLoading: Boolean = false,
    val quoteTextError: String? = null,
    val authorError: String? = null,
    val quoteCharCount: Int = 0,
    val authorCharCount: Int = 0,
    val selectedScript: RunicScript = RunicScript.ELDER_FUTHARK,
    val selectedFont: String = "noto",
    val createdAtMillis: Long = 0L,
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val canSave: Boolean = false,
    val finished: Boolean = false,
    val showConfirmation: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null
) {
    /** Output for the current script. An unavailable historical result has no direct fallback. */
    val selectedPreview: String
        get() = when (selectedScript) {
            RunicScript.ELDER_FUTHARK -> runicElderPreview
            RunicScript.YOUNGER_FUTHARK -> runicYoungerPreview
            RunicScript.CIRTH -> runicCirthPreview
        }

    /** Whether a mutually exclusive save or delete is in flight. */
    val isMutating: Boolean get() = isSaving || isDeleting

    /** Editing requires a successfully loaded quote and no pending mutation. */
    val isEditable: Boolean get() = !finished && !isMutating && !isLoading && loadError == null
}

/** Transient messages emitted by the add/edit quote screen. */
sealed interface AddEditQuoteEvent {
    /** Shows transient feedback to the user. */
    data class ShowMessage(val message: String) : AddEditQuoteEvent
}

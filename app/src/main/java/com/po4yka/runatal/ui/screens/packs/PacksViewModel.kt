package com.po4yka.runatal.ui.screens.packs

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.QuotePack
import com.po4yka.runatal.domain.model.QuotePackContentCatalog
import com.po4yka.runatal.domain.repository.QuotePackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for browsing curated quote packs with search and library management.
 */
@HiltViewModel
class PacksViewModel @Inject constructor(
    private val quotePackRepository: QuotePackRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PacksUiState())
    val uiState: StateFlow<PacksUiState> = _uiState.asStateFlow()

    private var allPacks: List<QuotePack> = emptyList()
    private val _events = Channel<PacksEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** @suppress */
    companion object {
        private const val TAG = "PacksViewModel"
        private val combiningMarks = "\\p{Mn}+".toRegex()
    }

    private var loadJob: Job? = null

    init {
        loadPacks()
    }

    private fun loadPacks() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                quotePackRepository.seedIfNeeded()
                quotePackRepository.getAllPacksFlow().collect { packs ->
                    allPacks = packs
                    _uiState.update { state ->
                        state.copy(
                            packs = filterPacks(state.searchQuery),
                            totalCount = packs.size,
                            libraryCount = packs.count { it.isInLibrary },
                            isLoading = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                showLoadError(e)
            } catch (e: IllegalStateException) {
                showLoadError(e)
            } catch (e: SQLException) {
                showLoadError(e)
            }
        }
    }

    /**
     * Updates the search query for filtering packs.
     */
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query, packs = filterPacks(query)) }
    }

    private fun filterPacks(query: String): List<QuotePack> {
        if (query.isBlank()) return allPacks
        val normalized = normalize(query.trim())
        return allPacks.filter { matches(it, normalized) }
    }

    /**
     * Toggles library membership for a pack.
     */
    fun toggleLibrary(pack: QuotePack) {
        viewModelScope.launch {
            try {
                quotePackRepository.toggleLibrary(pack.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                showUpdateError(e)
            } catch (e: IllegalStateException) {
                showUpdateError(e)
            } catch (e: SQLException) {
                showUpdateError(e)
            }
        }
    }

    /**
     * Retries loading packs after an error.
     */
    fun retry() {
        _uiState.update { it.copy(errorMessage = null) }
        loadPacks()
    }

    private fun showLoadError(error: Exception) {
        Log.e(TAG, "Error loading packs", error)
        _uiState.update {
            it.copy(isLoading = false, errorMessage = "Try reopening Packs to load your collections.")
        }
    }

    private suspend fun showUpdateError(error: Exception) {
        Log.e(TAG, "Error toggling library status", error)
        _events.send(PacksEvent.ShowMessage("Could not change this pack. Please try again."))
    }

    private fun matches(pack: QuotePack, query: String): Boolean {
        val fields = listOf(pack.name, pack.description, pack.coverRune, QuotePackContentCatalog.sourceLabel(pack))
        return fields.any { normalize(it).contains(query) } ||
            QuotePackContentCatalog.previewQuotes(pack).any {
                normalize(it.text).contains(query) || normalize(it.label).contains(query)
            }
    }

    private fun normalize(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .lowercase()
    }
}

/**
 * UI state for the packs browsing screen.
 */
data class PacksUiState(
    val packs: List<QuotePack> = emptyList(),
    val totalCount: Int = 0,
    val libraryCount: Int = 0,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/** One-off UI events emitted by the packs screen. */
sealed interface PacksEvent {
    /** Shows transient feedback to the user. */
    data class ShowMessage(val message: String) : PacksEvent
}

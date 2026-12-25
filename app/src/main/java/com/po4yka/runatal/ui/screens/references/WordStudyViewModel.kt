package com.po4yka.runatal.ui.screens.references

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.repository.RuneReferenceRepository
import com.po4yka.runatal.domain.model.RuneReference
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import com.po4yka.runatal.domain.usecase.quote.ReadRuneWord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Associates a displayed glyph only with an unambiguous reference in the current script. */
internal data class WordStudyUiState(
    val references: List<RuneReference> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false
) {
    /** Ambiguous alternatives cannot open a single reference. */
    fun lookup(script: RunicScript, glyph: String): RuneReference? =
        references.singleOrNull { it.script == script.name.lowercase() && it.character == glyph }
}

/** Loads the same local catalogue as the reference grid, including user edits. */
@HiltViewModel
internal class WordStudyViewModel @Inject constructor(
    repository: RuneReferenceRepository,
    private val factory: TransliterationFactory,
    private val readRuneWord: ReadRuneWord
) : ViewModel() {
    val uiState = flow {
        repository.seedIfNeeded()
        emitAll(repository.getAllRunesFlow())
    }.map { WordStudyUiState(it, loading = false) }
        .catch { emit(WordStudyUiState(loading = false, failed = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WordStudyUiState())

    /** Do not attach spelling to an edited or historical output. */
    fun preview(text: String, script: RunicScript, variant: YoungerFutharkVariant, output: String) =
        factory.transliterateWordByWord(text, script, variant).takeIf { it.fullText == output }?.wordPairs.orEmpty()

    /** Identifies the source span for each rune. */
    fun letters(pair: WordTransliterationPair, script: RunicScript, variant: YoungerFutharkVariant) =
        readRuneWord(pair, script, variant)
}

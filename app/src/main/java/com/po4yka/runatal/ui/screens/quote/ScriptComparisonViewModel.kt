package com.po4yka.runatal.ui.screens.quote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.ResolvedQuoteRendering
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** Compare the quote's actual versions, including stored glyphs and limited historical results. */
@HiltViewModel
internal class ScriptComparisonViewModel @Inject constructor(
    private val resolve: ResolveQuoteRenderingUseCase
) : ViewModel() {
    private val versions = MutableStateFlow<Map<RunicScript, ResolvedQuoteRendering?>>(emptyMap())
    val uiState = versions.asStateFlow()
    private var request: Job? = null

    /** A missing entry is pending. A null entry means that the output cannot be loaded. */
    fun compare(quote: Quote) {
        request?.cancel()
        versions.value = emptyMap()
        request = viewModelScope.launch {
            for (script in RunicScript.entries) {
                val output = try {
                    resolve(quote, script)
                } catch (_: IOException) {
                    null
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: IllegalStateException) {
                    null
                }
                versions.value += script to output
            }
        }
    }
}

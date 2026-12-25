package com.po4yka.runatal.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.repository.QuoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Preview the actual daily selection without recording a read before the reader starts. */
@HiltViewModel
internal class OnboardingViewModel @Inject constructor(repository: QuoteRepository) : ViewModel() {
    val uiState = flow<Quote?> { emit(repository.quoteOfTheDay()) }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
}

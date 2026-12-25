package com.po4yka.runatal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Only a committed preference snapshot can select the first screen or change the launcher icon. */
internal data class AppUiState(
    val preferences: UserPreferences? = null,
    val readFailed: Boolean = false,
    val writeFailed: Boolean = false
)

/** Owns startup and onboarding independently of the Settings navigation entry. */
@HiltViewModel
internal class AppViewModel @Inject constructor(
    private val repository: UserPreferencesRepository
) : ViewModel() {
    private val state = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = state.asStateFlow()
    private var reader: Job? = null
    private var writer: Job? = null
    private var pendingStyle: Style? = null
    private var finishRequested = false

    init {
        loadPreferences()
    }

    fun loadPreferences() {
        if (reader?.isActive == true) return
        state.update { it.copy(readFailed = false) }
        reader = viewModelScope.launch {
            try {
                repository.persistedPreferences.collect { preferences ->
                    state.update { it.copy(preferences = preferences, readFailed = false) }
                }
            } catch (_: IOException) {
                state.update { it.copy(readFailed = true) }
            }
        }
    }

    fun chooseStyle(script: RunicScript, themePack: String) {
        pendingStyle = Style(script, themePack)
        flushWrites()
    }

    fun completeOnboarding() {
        finishRequested = true
        flushWrites()
    }

    fun retryWrite() {
        if (!state.value.writeFailed) return
        state.update { it.copy(writeFailed = false) }
        flushWrites()
    }

    // UI actions and this writer share the main thread. A failed write keeps the latest intent for retry.
    private fun flushWrites() {
        if (writer?.isActive == true || state.value.writeFailed) return
        writer = viewModelScope.launch {
            try {
                while (pendingStyle != null || finishRequested) {
                    val style = pendingStyle
                    if (style != null) {
                        repository.updateOnboardingStyle(style.script, style.themePack)
                        if (pendingStyle == style) pendingStyle = null
                    } else {
                        repository.updateHasCompletedOnboarding(true)
                        finishRequested = false
                    }
                }
            } catch (_: IOException) {
                state.update { it.copy(writeFailed = true) }
            }
        }
    }

    private data class Style(val script: RunicScript, val themePack: String)
}

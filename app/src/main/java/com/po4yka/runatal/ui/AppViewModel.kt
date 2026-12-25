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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    private val writes = Mutex()
    private var failedWrite: (suspend () -> Unit)? = null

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

    fun chooseStyle(script: RunicScript, themePack: String) = save {
        repository.updateOnboardingStyle(script, themePack)
    }

    fun completeOnboarding() = save { repository.updateHasCompletedOnboarding(true) }

    fun retryWrite() {
        failedWrite?.let { action ->
            failedWrite = null
            save(action)
        }
    }

    private fun save(action: suspend () -> Unit) {
        viewModelScope.launch {
            writes.withLock {
                if (failedWrite != null) return@withLock
                try {
                    action()
                    state.update { it.copy(writeFailed = false) }
                } catch (_: IOException) {
                    failedWrite = action
                    state.update { it.copy(writeFailed = true) }
                }
            }
        }
    }
}

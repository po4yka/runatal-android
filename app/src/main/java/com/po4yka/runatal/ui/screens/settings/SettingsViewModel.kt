package com.po4yka.runatal.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.domain.model.WidgetDisplayMode
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.domain.model.RunicScript
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the Settings screen.
 * Manages user preferences.
 */
@HiltViewModel
@Suppress("TooManyFunctions")
class SettingsViewModel @Inject constructor(
    private val userPreferencesManager: UserPreferencesRepository
) : ViewModel() {

    /**
     * Current user preferences as StateFlow.
     */
    val userPreferences: StateFlow<UserPreferences> =
        userPreferencesManager.userPreferencesFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    private val saveError = MutableStateFlow(false)
    /** Whether the last attempted change failed to reach DataStore. */
    val writeFailed: StateFlow<Boolean> = saveError.asStateFlow()

    /** Dismisses the storage error after the user reads it. */
    fun dismissWriteError() {
        saveError.value = false
    }

    /**
     * Updates the selected runic script.
     */
    fun updateSelectedScript(script: RunicScript) {
        save {
            userPreferencesManager.updateSelectedScript(script)
        }
    }

    /**
     * Updates the selected font.
     */
    fun updateSelectedFont(font: String) {
        save {
            userPreferencesManager.updateSelectedFont(font)
        }
    }

    /**
     * Updates the theme mode.
     */
    fun updateThemeMode(mode: String) {
        save {
            userPreferencesManager.updateThemeMode(mode)
        }
    }

    /**
     * Updates whether dynamic color is enabled.
     */
    fun updateDynamicColorEnabled(enabled: Boolean) {
        save {
            userPreferencesManager.updateDynamicColorEnabled(enabled)
        }
    }

    /**
     * Updates the visual theme pack.
     */
    fun updateThemePack(themePack: String) {
        save {
            userPreferencesManager.updateThemePack(themePack)
        }
    }

    /**
     * Updates the launcher icon variant.
     */
    fun updateAppIconVariant(variant: String) {
        save {
            userPreferencesManager.updateAppIconVariant(variant)
        }
    }

    /**
     * Updates whether to show transliteration.
     */
    fun updateShowTransliteration(show: Boolean) {
        save {
            userPreferencesManager.updateShowTransliteration(show)
        }
    }

    /**
     * Updates the default transliteration presentation mode.
     */
    fun updateWordByWordTransliterationEnabled(enabled: Boolean) {
        save {
            if (enabled && !userPreferences.value.showTransliteration) {
                userPreferencesManager.enableAlignedReading()
            } else {
                userPreferencesManager.updateWordByWordTransliterationEnabled(enabled)
            }
        }
    }

    /**
     * Updates the font size multiplier.
     */
    fun updateFontSize(size: Float) {
        save {
            userPreferencesManager.updateFontSize(size)
        }
    }

    /**
     * Updates widget content mode.
     */
    fun updateWidgetDisplayMode(mode: WidgetDisplayMode) {
        save {
            userPreferencesManager.updateWidgetDisplayMode(mode.persistedValue)
        }
    }

    /**
     * Updates widget refresh mode.
     */
    fun updateWidgetUpdateMode(mode: WidgetUpdateMode) {
        save {
            userPreferencesManager.updateWidgetUpdateMode(mode.persistedValue)
        }
    }

    /**
     * Toggles large runes accessibility preset.
     */
    fun updateLargeRunesEnabled(enabled: Boolean) {
        save {
            userPreferencesManager.updateLargeRunesEnabled(enabled)
        }
    }

    /**
     * Toggles high contrast accessibility preset.
     */
    fun updateHighContrastEnabled(enabled: Boolean) {
        save {
            userPreferencesManager.updateHighContrastEnabled(enabled)
        }
    }

    /**
     * Toggles reduced motion accessibility preset.
     */
    fun updateReducedMotionEnabled(enabled: Boolean) {
        save {
            userPreferencesManager.updateReducedMotionEnabled(enabled)
        }
    }

    /** Toggles daily quote notifications. */
    fun updateDailyQuoteNotifications(enabled: Boolean) {
        save {
            userPreferencesManager.updateDailyQuoteNotifications(enabled)
        }
    }

    /** Toggles streak reminder notifications. */
    fun updateStreakNotifications(enabled: Boolean) {
        save {
            userPreferencesManager.updateStreakNotifications(enabled)
        }
    }

    /** Toggles pack update notifications. */
    fun updatePackUpdateNotifications(enabled: Boolean) {
        save {
            userPreferencesManager.updatePackUpdateNotifications(enabled)
        }
    }

    private fun save(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (_: IOException) {
                saveError.value = true
            }
        }
    }
}

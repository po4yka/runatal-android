package com.po4yka.runatal.domain.repository

import com.po4yka.runatal.domain.model.NotificationPreferencesSnapshot
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

/** Preferences shared by the app, screens and widget. Storage details stay in the data layer. */
interface UserPreferencesRepository {
    /** Only committed values. Startup must distinguish an unreadable store from a first launch. */
    val persistedPreferences: Flow<UserPreferences>

    /** Display values with defaults during a transient read failure. */
    val userPreferencesFlow: Flow<UserPreferences>

    /** Notification delivery must not substitute defaults for read errors. */
    val notificationPreferencesFlow: Flow<NotificationPreferencesSnapshot>

    /** Store the script and theme in one transaction. */
    suspend fun updateOnboardingStyle(script: RunicScript, themePack: String)

    /** Invert the latest stored value in one transaction. */
    suspend fun toggleShowTransliteration()

    /** Updates the selected runic script. */
    suspend fun updateSelectedScript(script: RunicScript)

    /** Updates the selected font. */
    suspend fun updateSelectedFont(font: String)

    /** Updates the widget update mode. */
    suspend fun updateWidgetUpdateMode(mode: String)

    /** Updates the widget display mode. */
    suspend fun updateWidgetDisplayMode(mode: String)

    /** Updates quote list base filter. */
    suspend fun updateQuoteListFilter(filter: String)

    /** Reserves a generation for a search edit before debounce. */
    fun reserveQuoteSearchWrite(): Long

    /** Save the query only if no newer edit has superseded it. */
    suspend fun updateQuoteSearchQuery(query: String, generation: Long)

    /** Updates the theme mode. */
    suspend fun updateThemeMode(mode: String)

    /** Updates whether dynamic color should be used. */
    suspend fun updateDynamicColorEnabled(enabled: Boolean)

    /** Updates the visual theme pack. */
    suspend fun updateThemePack(themePack: String)

    /** Updates the selected app icon variant. */
    suspend fun updateAppIconVariant(variant: String)

    /** Updates whether to show transliteration. */
    suspend fun updateShowTransliteration(show: Boolean)

    /** Updates the default transliteration presentation mode. */
    suspend fun updateWordByWordTransliterationEnabled(enabled: Boolean)

    /** Enable aligned reading with the original visible in one edit. */
    suspend fun enableAlignedReading()

    /** Updates the font size multiplier. */
    suspend fun updateFontSize(size: Float)

    /** Updates large runes accessibility preset. */
    suspend fun updateLargeRunesEnabled(enabled: Boolean)

    /** Updates high contrast accessibility preset. */
    suspend fun updateHighContrastEnabled(enabled: Boolean)

    /** Updates reduced motion accessibility preset. */
    suspend fun updateReducedMotionEnabled(enabled: Boolean)

    /** Updates onboarding completion flag. */
    suspend fun updateHasCompletedOnboarding(completed: Boolean)

    /** Updates daily quote notification preference. */
    suspend fun updateDailyQuoteNotifications(enabled: Boolean)

    /** Updates streak notification preference. */
    suspend fun updateStreakNotifications(enabled: Boolean)

    /** Updates pack update notification preference. */
    suspend fun updatePackUpdateNotifications(enabled: Boolean)
}

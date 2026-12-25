package com.po4yka.runatal.data.preferences

import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.model.NotificationPreferencesSnapshot
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.distinctUntilChanged
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manager for user preferences using Jetpack DataStore.
 */
@Singleton
@Suppress("TooManyFunctions")
class UserPreferencesManager @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : UserPreferencesRepository {
    private val quoteSearchGeneration = AtomicLong()

    override val persistedPreferences: Flow<UserPreferences> = dataStore.data
        .map { preferences ->
            UserPreferences(
                selectedScript = preferences[SELECTED_SCRIPT]
                    ?.let { scriptName -> RunicScript.entries.firstOrNull { it.name == scriptName } }
                    ?: RunicScript.DEFAULT,
                selectedFont = preferences[SELECTED_FONT] ?: "noto",
                widgetUpdateMode = preferences[WIDGET_UPDATE_MODE] ?: "daily",
                widgetDisplayMode = preferences[WIDGET_DISPLAY_MODE] ?: "rune_latin",
                quoteListFilter = preferences[QUOTE_LIST_FILTER] ?: "all",
                quoteSearchQuery = preferences[QUOTE_SEARCH_QUERY] ?: "",
                quoteAuthorFilter = preferences[QUOTE_AUTHOR_FILTER] ?: "",
                quoteLengthFilter = preferences[QUOTE_LENGTH_FILTER] ?: "any",
                quoteCollectionFilter = preferences[QUOTE_COLLECTION_FILTER] ?: "all",
                lastQuoteDate = preferences[LAST_QUOTE_DATE] ?: 0L,
                lastDailyQuoteId = preferences[LAST_DAILY_QUOTE_ID] ?: 0L,
                themeMode = preferences[THEME_MODE] ?: "system",
                dynamicColorEnabled = preferences[DYNAMIC_COLOR_ENABLED] ?: false,
                themePack = preferences[THEME_PACK] ?: "stone",
                appIconVariant = preferences[APP_ICON_VARIANT] ?: "storm_slate",
                showTransliteration = preferences[SHOW_TRANSLITERATION] ?: true,
                wordByWordTransliterationEnabled = preferences[WORD_BY_WORD_TRANSLITERATION_ENABLED] ?: false,
                fontSize = preferences[FONT_SIZE] ?: 1.0f,
                largeRunesEnabled = preferences[LARGE_RUNES_ENABLED] ?: false,
                highContrastEnabled = preferences[HIGH_CONTRAST_ENABLED] ?: false,
                reducedMotionEnabled = preferences[REDUCED_MOTION_ENABLED] ?: false,
                hasCompletedOnboarding = preferences[HAS_COMPLETED_ONBOARDING] ?: false,
                dailyQuoteNotifications = preferences[DAILY_QUOTE_NOTIFICATIONS] ?: true,
                streakNotifications = preferences[STREAK_NOTIFICATIONS] ?: true,
                packUpdateNotifications = preferences[PACK_UPDATE_NOTIFICATIONS] ?: true
            )
        }

        .distinctUntilChanged()

    // One-shot display reads can use defaults. Long-lived observers must recover after a disk error.
    override val userPreferencesFlow: Flow<UserPreferences> = persistedPreferences.retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt == 0L) emit(UserPreferences())
        delay(READ_RETRY_MS)
        true
    }

    /** Notification delivery must fail closed if reading the persisted preferences fails. */
    override val notificationPreferencesFlow = dataStore.data.map { preferences ->
        NotificationPreferencesSnapshot(
            preferences[DAILY_QUOTE_NOTIFICATIONS] ?: true,
            preferences[STREAK_NOTIFICATIONS] ?: true,
            preferences[PACK_UPDATE_NOTIFICATIONS] ?: true,
            preferences[SELECTED_SCRIPT]?.let { name -> RunicScript.entries.firstOrNull { it.name == name } }
                ?: RunicScript.DEFAULT
        )
    }

    internal suspend fun lastNotificationDay(kind: String): Long? =
        dataStore.data.first()[longPreferencesKey("notification_delivered_$kind")]

    internal suspend fun markNotificationDelivered(kind: String, epochDay: Long) {
        dataStore.edit { it[longPreferencesKey("notification_delivered_$kind")] = epochDay }
    }

    internal suspend fun rollbackNotificationDay(kind: String, reserved: Long, previous: Long?) {
        dataStore.edit { values ->
            val key = longPreferencesKey("notification_delivered_$kind")
            if (values[key] == reserved) {
                if (previous == null) values.remove(key) else values[key] = previous
            }
        }
    }

    internal suspend fun notificationPackCatalogue(): Map<String, String>? =
        dataStore.data.first()[NOTIFICATION_PACK_CATALOGUE]?.let {
            Json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), it)
        }

    internal suspend fun markNotificationPackCatalogue(catalogue: Map<String, String>) {
        dataStore.edit {
            it[NOTIFICATION_PACK_CATALOGUE] = Json.encodeToString(
                MapSerializer(String.serializer(), String.serializer()), catalogue
            )
        }
    }

    internal suspend fun rollbackNotificationCatalogue(reserved: Map<String, String>, previous: Map<String, String>) {
        dataStore.edit { values ->
            val serializer = MapSerializer(String.serializer(), String.serializer())
            val actual = values[NOTIFICATION_PACK_CATALOGUE]?.let { Json.decodeFromString(serializer, it) }
            if (actual == reserved) values[NOTIFICATION_PACK_CATALOGUE] = Json.encodeToString(serializer, previous)
        }
    }

    override suspend fun updateOnboardingStyle(script: RunicScript, themePack: String) {
        dataStore.edit {
            it[SELECTED_SCRIPT] = script.name
            it[THEME_PACK] = themePack
        }
    }

    override suspend fun toggleShowTransliteration() {
        dataStore.edit { it[SHOW_TRANSLITERATION] = !(it[SHOW_TRANSLITERATION] ?: true) }
    }

    /**
     * Updates the selected runic script.
     */
    override suspend fun updateSelectedScript(script: RunicScript) {
        dataStore.edit { preferences ->
            preferences[SELECTED_SCRIPT] = script.name
        }
    }

    /**
     * Updates the selected font.
     */
    override suspend fun updateSelectedFont(font: String) {
        dataStore.edit { preferences ->
            preferences[SELECTED_FONT] = font
        }
    }

    /**
     * Updates the widget update mode.
     */
    override suspend fun updateWidgetUpdateMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[WIDGET_UPDATE_MODE] = mode
        }
    }

    /**
     * Updates the widget display mode.
     */
    override suspend fun updateWidgetDisplayMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[WIDGET_DISPLAY_MODE] = mode
        }
    }

    /**
     * Updates quote list base filter.
     */
    override suspend fun updateQuoteListFilter(filter: String) {
        dataStore.edit { preferences ->
            preferences[QUOTE_LIST_FILTER] = filter
        }
    }

    /**
     * Updates quote search query.
     */
    override fun reserveQuoteSearchWrite(): Long = quoteSearchGeneration.incrementAndGet()

    override suspend fun updateQuoteSearchQuery(query: String, generation: Long) {
        dataStore.edit { preferences ->
            // Check within the serialized mutation, not before awaiting another writer.
            if (quoteSearchGeneration.get() == generation) preferences[QUOTE_SEARCH_QUERY] = query
        }
    }

    /**
     * Updates quote author filter.
     */
    suspend fun updateQuoteAuthorFilter(author: String) {
        dataStore.edit { preferences ->
            preferences[QUOTE_AUTHOR_FILTER] = author
        }
    }

    /**
     * Updates quote length filter.
     */
    suspend fun updateQuoteLengthFilter(lengthFilter: String) {
        dataStore.edit { preferences ->
            preferences[QUOTE_LENGTH_FILTER] = lengthFilter
        }
    }

    /**
     * Updates quote collection filter.
     */
    suspend fun updateQuoteCollectionFilter(collectionFilter: String) {
        dataStore.edit { preferences ->
            preferences[QUOTE_COLLECTION_FILTER] = collectionFilter
        }
    }

    /** Selects and persists one identity per local epoch day in a single serialized DataStore transaction. */
    suspend fun selectDailyQuote(epochDay: Long, availableQuoteIds: suspend () -> List<Long>): Long? {
        val updated = dataStore.edit { preferences ->
            // Load candidates inside the serialized edit so competing readers cannot use older catalog snapshots.
            val ids = availableQuoteIds().distinct().sorted()
            require(ids.all { it > 0L })
            if (ids.isEmpty()) {
                preferences.remove(LAST_QUOTE_DATE)
                preferences.remove(LAST_DAILY_QUOTE_ID)
                return@edit
            }
            val previousId = preferences[LAST_DAILY_QUOTE_ID]
            if (preferences[LAST_QUOTE_DATE] == epochDay && previousId in ids) return@edit
            val index = Math.floorMod(epochDay, ids.size.toLong()).toInt()
            val selectedId = if (ids.size > 1 && ids[index] == previousId) ids[(index + 1) % ids.size] else ids[index]
            preferences[LAST_QUOTE_DATE] = epochDay
            preferences[LAST_DAILY_QUOTE_ID] = selectedId
        }
        return updated[LAST_DAILY_QUOTE_ID]
    }

    /**
     * Updates the theme mode.
     */
    override suspend fun updateThemeMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[THEME_MODE] = mode
        }
    }

    /**
     * Updates whether dynamic color should be used.
     */
    override suspend fun updateDynamicColorEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    /**
     * Updates the visual theme pack.
     */
    override suspend fun updateThemePack(themePack: String) {
        dataStore.edit { preferences ->
            preferences[THEME_PACK] = themePack
        }
    }

    /**
     * Updates the selected app icon variant.
     */
    override suspend fun updateAppIconVariant(variant: String) {
        dataStore.edit { preferences ->
            preferences[APP_ICON_VARIANT] = variant
        }
    }

    /**
     * Updates whether to show transliteration.
     */
    override suspend fun updateShowTransliteration(show: Boolean) {
        dataStore.edit { preferences ->
            preferences[SHOW_TRANSLITERATION] = show
        }
    }

    /**
     * Updates the default transliteration presentation mode.
     */
    override suspend fun enableAlignedReading() {
        dataStore.edit { preferences ->
            preferences[SHOW_TRANSLITERATION] = true
            preferences[WORD_BY_WORD_TRANSLITERATION_ENABLED] = true
        }
    }

    override suspend fun updateWordByWordTransliterationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[WORD_BY_WORD_TRANSLITERATION_ENABLED] = enabled
        }
    }

    /**
     * Updates the font size multiplier.
     */
    override suspend fun updateFontSize(size: Float) {
        dataStore.edit { preferences ->
            preferences[FONT_SIZE] = size
        }
    }

    /**
     * Updates large runes accessibility preset.
     */
    override suspend fun updateLargeRunesEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[LARGE_RUNES_ENABLED] = enabled
        }
    }

    /**
     * Updates high contrast accessibility preset.
     */
    override suspend fun updateHighContrastEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[HIGH_CONTRAST_ENABLED] = enabled
        }
    }

    /**
     * Updates reduced motion accessibility preset.
     */
    override suspend fun updateReducedMotionEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[REDUCED_MOTION_ENABLED] = enabled
        }
    }

    /**
     * Updates onboarding completion flag.
     */
    override suspend fun updateHasCompletedOnboarding(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    /** Updates daily quote notification preference. */
    override suspend fun updateDailyQuoteNotifications(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[DAILY_QUOTE_NOTIFICATIONS] = enabled
        }
    }

    /** Updates streak notification preference. */
    override suspend fun updateStreakNotifications(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[STREAK_NOTIFICATIONS] = enabled
        }
    }

    /** Updates pack update notification preference. */
    override suspend fun updatePackUpdateNotifications(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PACK_UPDATE_NOTIFICATIONS] = enabled
        }
    }

    /**
     * Clears all preferences.
     */
    suspend fun clearPreferences() {
        dataStore.edit { preferences ->
            preferences.clear()
        }
    }

    /** DataStore preference keys. */
    companion object {
        // The old consent and refresh schedule are unknown. Require an explicit opt-in after recovery.
        internal fun recoveredPreferences(): Preferences = preferencesOf(
            DAILY_QUOTE_NOTIFICATIONS to false,
            STREAK_NOTIFICATIONS to false,
            PACK_UPDATE_NOTIFICATIONS to false,
            WIDGET_UPDATE_MODE to WidgetUpdateMode.MANUAL.persistedValue
        )

        private val SELECTED_SCRIPT = stringPreferencesKey("selected_script")
        private val SELECTED_FONT = stringPreferencesKey("selected_font")
        private val WIDGET_UPDATE_MODE = stringPreferencesKey("widget_update_mode")
        private val WIDGET_DISPLAY_MODE = stringPreferencesKey("widget_display_mode")
        private val QUOTE_LIST_FILTER = stringPreferencesKey("quote_list_filter")
        private val QUOTE_SEARCH_QUERY = stringPreferencesKey("quote_search_query")
        private val QUOTE_AUTHOR_FILTER = stringPreferencesKey("quote_author_filter")
        private val QUOTE_LENGTH_FILTER = stringPreferencesKey("quote_length_filter")
        private val QUOTE_COLLECTION_FILTER = stringPreferencesKey("quote_collection_filter")
        private val LAST_QUOTE_DATE = longPreferencesKey("last_quote_date")
        private val LAST_DAILY_QUOTE_ID = longPreferencesKey("last_daily_quote_id")
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        private val THEME_PACK = stringPreferencesKey("theme_pack")
        private val APP_ICON_VARIANT = stringPreferencesKey("app_icon_variant")
        private val SHOW_TRANSLITERATION = booleanPreferencesKey("show_transliteration")
        private val WORD_BY_WORD_TRANSLITERATION_ENABLED =
            booleanPreferencesKey("word_by_word_transliteration_enabled")
        private val FONT_SIZE = floatPreferencesKey("font_size")
        private val LARGE_RUNES_ENABLED = booleanPreferencesKey("large_runes_enabled")
        private val HIGH_CONTRAST_ENABLED = booleanPreferencesKey("high_contrast_enabled")
        private val REDUCED_MOTION_ENABLED = booleanPreferencesKey("reduced_motion_enabled")
        private val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        private val DAILY_QUOTE_NOTIFICATIONS = booleanPreferencesKey("daily_quote_notifications")
        private val STREAK_NOTIFICATIONS = booleanPreferencesKey("streak_notifications")
        private val NOTIFICATION_PACK_CATALOGUE = stringPreferencesKey("notification_pack_catalogue")
        private val PACK_UPDATE_NOTIFICATIONS = booleanPreferencesKey("pack_update_notifications")
    }
}

private const val READ_RETRY_MS = 2_000L

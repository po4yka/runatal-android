package com.po4yka.runatal.ui.widget

import android.app.Application
import android.content.Context
import androidx.glance.GlanceId
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.model.Quote
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class WidgetLibraryInvalidationTest {
    private val context = RuntimeEnvironment.getApplication()
    private val date = LocalDate.of(2026, 10, 9)
    private val preferences = UserPreferences()

    @After
    fun tearDown() {
        WidgetStateCache.clear()
        PersistentWidgetStateCache.clear(context)
    }

    @Test
    fun `failed Room observation keeps the selection until a valid snapshot arrives`() = runTest {
        val state = WidgetState(quoteId = 7L, latinText = "Selected", author = "Author")
        WidgetStateCache.put("widget", date, preferences, 300, 151, "test", state)
        var subscriptions = 0
        val quotes = kotlinx.coroutines.flow.flow<List<Quote>> {
            if (++subscriptions == 1) throw android.database.sqlite.SQLiteException("Read failed")
            emit(emptyList())
        }
        var refreshes = 0
        val manager = WidgetSyncManager(backgroundScope, refreshRunner = object : WidgetRefreshRunner {
            override suspend fun refreshAll(context: Context) { refreshes++ }
            override suspend fun refresh(context: Context, glanceId: GlanceId) = Unit
        })
        val observer = manager.observeLibrary(context, quotes)
        runCurrent()
        assertThat(WidgetStateCache.quoteId("widget", date)).isEqualTo(7L)
        assertThat(refreshes).isEqualTo(0)
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(subscriptions).isEqualTo(2)
        assertThat(refreshes).isEqualTo(1)
        assertThat(WidgetStateCache.quoteId("widget", date)).isNull()
        observer.cancel()
    }

    @Test
    fun `startup and unrelated writes preserve a selection until its source disappears`() = runTest {
        val selected = Quote(7, "Selected", "Author", "ᚠ", null, null)
        val other = selected.copy(id = 8)
        val quotes = MutableStateFlow(listOf(selected, other))
        val state = WidgetState(quoteId = selected.id, latinText = selected.textLatin, author = selected.author)
        WidgetStateCache.put("widget", date, preferences, 300, 151, "test", state)
        PersistentWidgetStateCache.put(context, "widget", date, preferences, 300, 151, "test", state, null)
        var refreshes = 0
        val manager = WidgetSyncManager(backgroundScope, refreshRunner = object : WidgetRefreshRunner {
            override suspend fun refreshAll(context: Context) { refreshes++ }
            override suspend fun refresh(context: Context, glanceId: GlanceId) = Unit
        })
        val observer = manager.observeLibrary(context, quotes)
        runCurrent()
        quotes.value = listOf(selected.copy(isFavorite = true), other)
        runCurrent()
        assertThat(refreshes).isEqualTo(1)
        quotes.value = listOf(selected, other.copy(textLatin = "Edited"))
        runCurrent()
        assertThat(WidgetStateCache.quoteId("widget", date)).isEqualTo(selected.id)
        assertThat(PersistentWidgetStateCache.quoteId(context, "widget", date)).isEqualTo(selected.id)
        quotes.value = listOf(other)
        runCurrent()
        assertThat(WidgetStateCache.quoteId("widget", date)).isNull()
        assertThat(PersistentWidgetStateCache.quoteId(context, "widget", date)).isNull()
        assertThat(refreshes).isEqualTo(3)
        observer.cancel()
    }

    @Test
    fun `a tap that selects a new quote before Room finishes notifying the widget keeps its choice`() = runTest {
        val daily = Quote(1, "Daily", "Author", "ᚠ", null, null)
        val selected = daily.copy(id = 2L, textLatin = "New quote", author = "New author")
        val quotes = MutableStateFlow(listOf(daily))
        val manual = preferences.copy(widgetUpdateMode = "manual")
        val manager = WidgetSyncManager(backgroundScope, refreshRunner = object : WidgetRefreshRunner {
            override suspend fun refreshAll(context: Context) = Unit
            override suspend fun refresh(context: Context, glanceId: GlanceId) = Unit
        })
        val observer = manager.observeLibrary(context, quotes)
        runCurrent()
        WidgetContentLock.mutex.lock()
        try {
            quotes.value = listOf(daily, selected)
            runCurrent()
            val state = WidgetState(quoteId = selected.id, latinText = selected.textLatin, author = selected.author)
            WidgetStateCache.put("widget", date, manual, 300, 151, "test", state)
            PersistentWidgetStateCache.put(context, "widget", date, manual, 300, 151, "test", state, null)
        } finally {
            WidgetContentLock.mutex.unlock()
        }
        runCurrent()
        assertThat(WidgetStateCache.quoteId("widget", null)).isEqualTo(selected.id)
        assertThat(PersistentWidgetStateCache.quoteId(context, "widget", null)).isEqualTo(selected.id)
        observer.cancel()
    }

    @Test
    fun `committed source change invalidates snapshots after an older loader finishes`() = runTest {
        val quotes = MutableStateFlow(emptyList<Quote>())
        var refreshes = 0
        val manager = WidgetSyncManager(backgroundScope, refreshRunner = object : WidgetRefreshRunner {
            override suspend fun refreshAll(context: Context) {
                refreshes++
                assertThat(WidgetStateCache.quoteId("widget", date)).isNull()
                assertThat(PersistentWidgetStateCache.quoteId(context, "widget", date)).isNull()
            }

            override suspend fun refresh(context: Context, glanceId: GlanceId) = Unit
        })
        val observer = manager.observeLibrary(context, quotes)
        runCurrent()
        assertThat(refreshes).isEqualTo(1)

        WidgetContentLock.mutex.lock()
        try {
            quotes.value = listOf(Quote(7, "Edited", "Author", "ᚾ", null, null))
            runCurrent()
            assertThat(refreshes).isEqualTo(1)
            val stale = WidgetState(quoteId = 7, latinText = "Before edit", author = "Author", runicText = "ᚠ")
            WidgetStateCache.put("widget", date, preferences, 300, 151, "test", stale)
            PersistentWidgetStateCache.put(context, "widget", date, preferences, 300, 151, "test", stale, null)
        } finally {
            WidgetContentLock.mutex.unlock()
        }
        runCurrent()

        assertThat(refreshes).isEqualTo(2)
        assertThat(WidgetStateCache.quoteId("widget", date)).isNull()
        assertThat(PersistentWidgetStateCache.quoteId(context, "widget", date)).isNull()
        observer.cancel()
    }
}

package com.po4yka.runatal.ui.widget

import android.content.Context
import android.content.res.Resources
import android.util.DisplayMetrics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.SizeMode
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.data.preferences.UserPreferences
import com.po4yka.runatal.data.preferences.WidgetDisplayMode
import com.po4yka.runatal.data.preferences.WidgetUpdateMode
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.repository.QuoteRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RunatalWidgetTest {

    @Test
    fun `resizing an open widget loads the new size before any preference refresh`() = runTest {
        val context = mockk<Context>()
        val id = mockk<GlanceId>()
        val changes = MutableSharedFlow<Long>()
        val loader = object : WidgetStateLoader {
            override suspend fun load(context: Context, id: GlanceId, size: DpSize) = WidgetState(
                sizeClass = RunatalWidgetMetrics.resolveSizeClass(size.height.value.toInt())
            )
        }
        assertThat(RunatalWidget(loader).sizeMode).isEqualTo(SizeMode.Exact)
        val expanded = DpSize(360.dp, 220.dp)
        val compact = DpSize(250.dp, 72.dp)
        loader.states(context, id, compact, expanded, changes).test {
            assertThat(awaitItem().sizeClass).isEqualTo(WidgetSizeClass.COMPACT)
            changes.emit(1L)
            assertThat(awaitItem().sizeClass).isEqualTo(WidgetSizeClass.COMPACT)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `manual widgets refresh on tap and recheck the selected source in every display mode`() = runTest {
        val repository = mockk<QuoteRepository>()
        val selected = Quote(7L, "Edited", "Author", null, null, null)
        val daily = selected.copy(id = 8L)
        val random = selected.copy(id = 9L)
        coEvery { repository.quoteOfTheDay() } returns daily
        coEvery { repository.randomQuote() } returns random
        coEvery { repository.getQuoteById(selected.id) } returns selected
        coEvery { repository.getQuoteById(10L) } returns null

        val manual = WidgetUpdateMode.MANUAL
        WidgetDisplayMode.entries.forEach { mode ->
            val state = WidgetState(updateMode = manual, displayMode = mode)
            assertThat(widgetAccessibilityDescription(state)).contains("Double tap to refresh quote")
            assertThat(selectWidgetQuote(repository, mode, manual, true, selected.id)).isEqualTo(random)
            assertThat(selectWidgetQuote(repository, mode, manual, false, selected.id)).isEqualTo(selected)
            assertThat(selectWidgetQuote(repository, mode, manual, false, 10L)).isEqualTo(daily)
        }
        assertThat(selectWidgetQuote(repository, WidgetDisplayMode.RUNE_ONLY, WidgetUpdateMode.DAILY, false, selected.id))
            .isEqualTo(daily)
    }

    @Test
    fun `resolveSizeClass uses compact and medium thresholds`() {
        assertThat(RunatalWidgetMetrics.resolveSizeClass(99)).isEqualTo(WidgetSizeClass.COMPACT)
        assertThat(RunatalWidgetMetrics.resolveSizeClass(100)).isEqualTo(WidgetSizeClass.MEDIUM)
        assertThat(RunatalWidgetMetrics.resolveSizeClass(180)).isEqualTo(WidgetSizeClass.EXPANDED)
    }

    @Test
    fun `runicTextSize scales by widget class`() {
        assertThat(RunatalWidgetMetrics.runicTextSize(WidgetSizeClass.COMPACT, UserPreferences())).isEqualTo(12f)
        assertThat(RunatalWidgetMetrics.runicTextSize(WidgetSizeClass.MEDIUM, UserPreferences())).isEqualTo(14f)
        assertThat(RunatalWidgetMetrics.runicTextSize(WidgetSizeClass.EXPANDED, UserPreferences())).isEqualTo(15f)
    }

    @Test
    fun `widget uses the same runic size preferences as app reading surfaces`() {
        val preferences = UserPreferences(fontSize = 1.5f, largeRunesEnabled = true)

        assertThat(preferences.runicFontScale).isEqualTo(1.875f)
        assertThat(RunatalWidgetMetrics.runicTextSize(WidgetSizeClass.MEDIUM, preferences)).isEqualTo(26.25f)
    }

    @Test
    fun `maxRunicWidthPx applies density and minimum content width`() {
        val metrics = DisplayMetrics().apply { density = 2f }
        val resources = mockk<Resources>()
        every { resources.displayMetrics } returns metrics

        val compactWidth = RunatalWidgetMetrics.maxRunicWidthPx(resources, 300, WidgetSizeClass.COMPACT)
        val minimumWidth = RunatalWidgetMetrics.maxRunicWidthPx(resources, 100, WidgetSizeClass.EXPANDED)

        assertThat(compactWidth).isEqualTo(476)
        assertThat(minimumWidth).isEqualTo(240)
    }

    @Test
    fun `smallest compact widget reserves a readable line without exceeding its host`() {
        val resources = mockk<Resources>()
        every { resources.displayMetrics } returns DisplayMetrics().apply { density = 1f }
        val width = RunatalWidgetMetrics.maxRunicWidthPx(resources, 250, WidgetSizeClass.COMPACT)
        assertThat(width).isEqualTo(188)
        assertThat(width + CompactWidgetMetrics.SIDE_SPACE).isEqualTo(250)
        val availableHeight = 72 - CompactWidgetMetrics.VERTICAL_SPACE
        assertThat(CompactWidgetMetrics.BADGE).isAtMost(availableHeight)
        val captionHeight = availableHeight - CompactWidgetMetrics.RUNES - CompactWidgetMetrics.LINE_GAP
        assertThat(captionHeight).isAtLeast(24)
    }

    @Test
    fun `widget accessibility description reflects interaction mode and quote summary`() {
        val description = widgetAccessibilityDescription(
            WidgetState(
                latinText = "Seek wisdom",
                author = "Havamal",
                scriptLabel = "Elder Futhark",
                displayMode = WidgetDisplayMode.DAILY_RANDOM_TAP
            )
        )

        assertThat(description)
            .isEqualTo(
                "Runatal widget. Double tap to refresh quote. Seek wisdom. By Havamal. " +
                    "Script: Elder Futhark"
            )
    }

    @Test
    fun `widget accessibility description covers loading and error states`() {
        assertThat(widgetAccessibilityDescription(WidgetState(isLoading = true)))
            .isEqualTo("Runatal widget loading quote")
        assertThat(widgetAccessibilityDescription(WidgetState(error = "Unavailable")))
            .isEqualTo("Runatal widget unavailable. Tap to open app.")
    }
}

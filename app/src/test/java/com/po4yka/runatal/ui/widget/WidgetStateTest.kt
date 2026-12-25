package com.po4yka.runatal.ui.widget

import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.data.preferences.WidgetDisplayMode
import com.po4yka.runatal.ui.theme.foundationRunicColorScheme
import org.junit.Test

class WidgetStateTest {

    @Test
    fun `widget state defaults align with medium rune latin presentation`() {
        val state = WidgetState()

        assertThat(state.runicText).isEmpty()
        assertThat(state.sizeClass).isEqualTo(WidgetSizeClass.MEDIUM)
        assertThat(state.displayMode).isEqualTo(WidgetDisplayMode.RUNE_LATIN)
        assertThat(state.isLoading).isFalse()
        assertThat(state.error).isNull()
    }

    @Test
    fun `every widget size shows the requested caption and keeps the quote accessible`() {
        for (size in WidgetSizeClass.entries) {
            val state = WidgetState(
                quoteId = 7, runicText = "ᚠ", latinText = "Wealth", author = "Author", sizeClass = size
            )
            val runes = state.copy(displayMode = WidgetDisplayMode.RUNE_ONLY)
            assertThat(runes.caption).isNull()
            assertThat(widgetAccessibilityDescription(runes)).contains("Wealth. By Author")
            val caption = WidgetCaption("Wealth", "Author")
            assertThat(state.copy(displayMode = WidgetDisplayMode.RUNE_LATIN).caption).isEqualTo(caption)
            assertThat(state.copy(displayMode = WidgetDisplayMode.DAILY_RANDOM_TAP).caption).isEqualTo(caption)
        }
    }

    @Test
    fun `rune only mode keeps the empty library message visible`() {
        val empty = WidgetState(latinText = "No quote available", displayMode = WidgetDisplayMode.RUNE_ONLY)
        assertThat(empty.caption?.latinText).isEqualTo("No quote available")
    }

    @Test
    fun `default palette matches dark foundation scheme`() {
        val palette = WidgetPalette.default()

        assertThat(palette).isEqualTo(
            widgetPaletteFromColorScheme(foundationRunicColorScheme(darkTheme = true))
        )
    }
}

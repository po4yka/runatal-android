package com.po4yka.runatal.ui.widget

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

class WidgetInteractionStateTest {

    @After
    fun tearDown() {
        WidgetInteractionState.clear()
    }

    @Test
    fun `an active session sees refreshes during initial load and later global updates`() = runTest {
        val changes = WidgetInteractionState.refreshes("widget-1")
        WidgetInteractionState.invalidate("widget-1")
        changes.test {
            assertThat(awaitItem()).isEqualTo(1L)
            WidgetInteractionState.invalidate("widget-2")
            expectNoEvents()
            WidgetInteractionState.invalidate()
            assertThat(awaitItem()).isEqualTo(2L)
            WidgetInteractionState.invalidate("widget-1")
            assertThat(awaitItem()).isEqualTo(3L)
        }
    }

    @Test
    fun `requestRandomQuote is consumed only once per widget`() {
        WidgetInteractionState.requestRandomQuote("widget-1")

        assertThat(WidgetInteractionState.consumeRandomQuoteRequest("widget-1")).isTrue()
        assertThat(WidgetInteractionState.consumeRandomQuoteRequest("widget-1")).isFalse()
    }

    @Test
    fun `clear removes a single widget state`() {
        WidgetInteractionState.requestRandomQuote("widget-1")
        WidgetInteractionState.requestRandomQuote("widget-2")

        WidgetInteractionState.clear("widget-1")

        assertThat(WidgetInteractionState.consumeRandomQuoteRequest("widget-1")).isFalse()
        assertThat(WidgetInteractionState.consumeRandomQuoteRequest("widget-2")).isTrue()
    }
}

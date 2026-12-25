package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso

/** Save through the visible editor controls after the keyboard releases the scrollable form. */
internal fun AndroidComposeTestRule<*, *>.saveNewQuoteAndOpenLibrary(text: String, author: String) {
    waitUntil(10_000) {
        onAllNodesWithTag("add_edit_quote_text").fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithTag("add_edit_quote_text").performTextInput(text)
    onNodeWithTag("add_edit_quote_text").assertTextContains(text)
    onNodeWithTag("add_edit_author_text").performScrollTo().performTextInput(author)
    onNodeWithTag("add_edit_author_text").assertTextContains(author)
    Espresso.closeSoftKeyboard()
    waitForIdle()
    onNodeWithTag("add_edit_save_button").assertIsDisplayed().assertIsEnabled().performClick()
    waitUntil(10_000) {
        onAllNodesWithText("View in Library").fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithText("View in Library").assertIsDisplayed().performClick()
}

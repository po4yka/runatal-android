package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.po4yka.runatal.MainActivity
import com.po4yka.runatal.ui.dismissOnboardingIfNeeded
import org.junit.Rule
import org.junit.Test

class ReadingEditionUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun draftAndSelectedWordSurviveTabsAndRuneDetail() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_create").performClick()
        await("add_edit_quote_text")
        val input = composeRule.onNodeWithTag("add_edit_quote_text")
        input.performTextInput("those wander")
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.currentFocus?.let { view ->
                val keyboard = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                keyboard.hideSoftInputFromWindow(view.windowToken, 0)
            }
        }
        composeRule.onNodeWithTag("tab_runes").performClick()
        composeRule.onNodeWithContentDescription("Search runes").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_create").performClick()
        await("add_edit_quote_text")
        input.assertTextContains("those wander")
        composeRule.onNodeWithText("Read by word").performScrollTo().performClick()
        input.assertIsNotFocused()
        val secondWord = composeRule.onNodeWithTag("word_1")
        secondWord.performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        await("word_reference")
        composeRule.onNodeWithTag("word_reference").performScrollTo().performClick()
        await("rune_example")
        composeRule.onNodeWithTag("rune_example").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("wander").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        await("word_1")
        composeRule.onNodeWithTag("word_1").assertIsSelected()
        input.assertTextContains("those wander")
    }

    @Test
    fun runeSearchAndSavedRunesAreAvailableWithoutSettings() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_runes").performClick()
        composeRule.onNodeWithContentDescription("Search runes").performClick()
        composeRule.onNodeWithContentDescription("Close search").performClick()
        composeRule.onNodeWithContentDescription("Saved runes").performClick()
        composeRule.onNodeWithText("Saved runes").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("tab_runes").assertIsSelected()
    }

    @Test
    fun searchFocusAndEmptyResultRecoverWithoutLeavingRunes() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_runes").performClick()
        composeRule.onNodeWithContentDescription("Search runes").performClick()
        await("rune_search")
        val field = composeRule.onNodeWithTag("rune_search")
        field.assertIsFocused().performTextInput("no-such-rune")
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("No matching runes").fetchSemanticsNodes().isNotEmpty()
        }
        field.performTextClearance()
        composeRule.onNodeWithContentDescription("Close search").performClick()
        composeRule.onNodeWithTag("rune_search").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_runes").assertIsSelected()
    }

    private fun await(tag: String) {
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNode(hasTestTag(tag)).assertExists()
    }
}

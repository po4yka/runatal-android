package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.MainActivity
import com.po4yka.runatal.ui.dismissOnboardingIfNeeded
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoreFlowsUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun todayScreen_opensActualReadingHistory() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("View full quote history").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View full quote history").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("reading days", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val summary = composeRule.onNodeWithText("reading days", substring = true).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString { it.text }
        assertTrue(summary, Regex("[1-9][0-9]* reading days").containsMatchIn(summary))
    }

    @Test
    fun todayScreen_canOpenShareAndCopyQuote() {
        dismissOnboardingIfNeeded(composeRule)

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Share quote").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithContentDescription("Share quote").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Verse").fetchSemanticsNodes().isNotEmpty()
        }
        // performScrollTo moves only the closest scroll parent, which for a template is the horizontal row.
        // Scroll the page to an action below that row first, so that the template is on screen for the click.
        composeRule.onNodeWithContentDescription("Export quote as image").performScrollTo()
        // The Card template offers export actions; Verse also exposes the copy action.
        composeRule.onNodeWithText("Verse").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Copy quote").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithContentDescription("Copy quote").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Quote copied").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun settingsScreen_opensPrivacyPolicyInsideTheApp() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_settings").performClick()
        composeRule.onNode(hasText("About") and hasClickAction()).performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Privacy Policy").fetchSemanticsNodes().isNotEmpty()
        }
        val policy = composeRule.onNodeWithText("Privacy Policy")
        policy.performScrollTo().performClick()
        composeRule.onNodeWithText("Runatal works offline.", substring = true).performScrollTo()
        composeRule.onNodeWithText("Android may back up", substring = true).performScrollTo()
        policy.performScrollTo().performClick()
        composeRule.onNodeWithText("Runatal works offline.", substring = true).assertDoesNotExist()
    }

    @Test
    fun settingsScreen_keepsReadingAndWidgetChoices() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_settings").performClick()
        val choices = listOf("BabelStone Runic", "Rune Only", "Manual")
        choices.forEach { composeRule.onNodeWithText(it).performScrollTo().performClick() }
        val slider = composeRule.onNodeWithContentDescription("Rune size")
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            assertTrue("Rune size change to 1.2f was rejected", setProgress(1.2f))
        }
        composeRule.onNodeWithTag("tab_today").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Widget content").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("tab_settings").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("120% before Large Runes").fetchSemanticsNodes().isNotEmpty()
        }
        choices.forEach { composeRule.onNodeWithText(it).assertIsSelected() }
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            assertTrue("Rune size change to 1f was rejected", setProgress(1f))
        }
        listOf("Noto Sans Runic", "Rune + Latin", "Daily").forEach {
            composeRule.onNodeWithText(it).performScrollTo().performClick()
        }
    }

    @Test
    fun settingsScreen_canOpenNotificationSchedule_andReturn() {
        dismissOnboardingIfNeeded(composeRule)

        composeRule.onNodeWithTag("tab_settings").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Notification schedule").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Notifications").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Daily Quote Alert").performClick()
        composeRule.onNodeWithText("Pack Updates").performClick()
        composeRule.onNodeWithText("Back to settings").performScrollTo().performClick()

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun createTab_canCreateQuote_andOpenItFromLibrary() {
        val quoteText = "Create flow quote ${System.currentTimeMillis()}"
        val quoteAuthor = "Create Flow"

        dismissOnboardingIfNeeded(composeRule)

        composeRule.onNodeWithTag("tab_create").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Create").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("New custom quote").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Create Quote").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("add_edit_quote_text").performTextInput(quoteText)
        composeRule.onNodeWithTag("add_edit_author_text").performTextInput(quoteAuthor)
        composeRule.onNodeWithTag("add_edit_save_button").performClick()

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("View in Library").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("View in Library").performClick()

        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithText("Your collection").fetchSemanticsNodes().isEmpty() &&
            composeRule.onAllNodesWithTag("tab_library").fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onNodeWithTag("tab_library").performClick()
        }

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Your collection").fetchSemanticsNodes().isNotEmpty()
        }

        val customFilter = hasText("Custom ", substring = true) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        composeRule.onNode(customFilter).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(customFilter and isSelected()).fetchSemanticsNodes().size == 1
        }
        composeRule.onNode(customFilter).assertIsSelected()

        val quoteLabel = "\"$quoteText\""
        composeRule.onNodeWithTag("quote_list_lazy")
            .performScrollToNode(hasText(quoteLabel, substring = false))
        composeRule.onNodeWithText(quoteLabel)
            .onParent().onChildren()
            .filterToOne(hasContentDescription("More actions"))
            .performClick()

        composeRule.onNodeWithText("Edit Quote").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("add_edit_quote_text") and hasText(quoteText))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("add_edit_quote_text").assertTextContains(quoteText)
        composeRule.onNodeWithTag("add_edit_author_text").assertTextContains(quoteAuthor)
    }
}

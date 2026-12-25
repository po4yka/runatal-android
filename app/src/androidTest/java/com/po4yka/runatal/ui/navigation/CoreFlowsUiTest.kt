package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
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
            composeRule.onAllNodesWithText("reading day", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val summary = composeRule.onNodeWithText("reading day", substring = true).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString { it.text }
        assertTrue(summary, Regex("[1-9][0-9]* reading days?").containsMatchIn(summary))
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
        composeRule.onNodeWithContentDescription("Export quote as image").performScrollTo()
        composeRule.onNodeWithContentDescription("Copy quote").assertExists()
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
        composeRule.onNodeWithTag("quick_settings").performClick()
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
        composeRule.onNodeWithTag("quick_settings").performClick()
        composeRule.onNodeWithTag("tab_settings").performClick()
        val choices = listOf("BabelStone Runic", "Rune Only", "Manual")
        choices.forEach { composeRule.onNodeWithText(it).performScrollTo().performClick() }
        val slider = composeRule.onNodeWithContentDescription("Rune size")
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { check(it(1.2f)) }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Widget content").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("quick_settings").performClick()
        composeRule.onNodeWithTag("tab_settings").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("120%").fetchSemanticsNodes().isNotEmpty()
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

        composeRule.onNodeWithTag("quick_settings").performClick()
        composeRule.onNodeWithTag("tab_settings").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Notification schedule").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Notifications").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("09:00", substring = true).assertExists()
        composeRule.onNodeWithText("20:00", substring = true).assertExists()

        composeRule.onNodeWithText("Daily Quote Alert").performClick()
        composeRule.onNodeWithText("Pack Updates").performClick()
        composeRule.onNodeWithContentDescription("Back to settings").performClick()

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun installedPack_opensItsActiveQuoteInReader() {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_library").performClick()
        composeRule.onNodeWithText("Packs").performClick()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("Elder Voices")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        val pack = hasText("Elder Voices") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeRule.waitUntil(10_000) { composeRule.onAllNodes(pack).fetchSemanticsNodes().size == 1 }
        composeRule.onNode(pack).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("4 of 4 in Library", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Wealth must be shared", substring = true).performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Share quote").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Wealth must be shared", substring = true).assertExists()
    }

    @Test
    fun createTab_canCreateQuote_andOpenItFromLibrary() {
        val quoteText = "Create flow quote ${System.currentTimeMillis()}"
        val quoteAuthor = "Create Flow"

        dismissOnboardingIfNeeded(composeRule)

        composeRule.onNodeWithTag("tab_library").performClick()
        composeRule.onNode(hasSetTextAction()).performTextReplacement("unrelated previous search")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithTag("tab_create").performClick()

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("add_edit_quote_text").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.saveNewQuoteAndOpenLibrary(quoteText, quoteAuthor)

        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithText("Mine").fetchSemanticsNodes().isEmpty() &&
            composeRule.onAllNodesWithTag("tab_library").fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onNodeWithTag("tab_library").performClick()
        }

        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Mine").fetchSemanticsNodes().isNotEmpty()
        }

        val customFilter = hasText("Mine") and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        composeRule.onNode(customFilter).assertIsSelected()
        composeRule.onNode(customFilter).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(customFilter and isSelected()).fetchSemanticsNodes().size == 1
        }
        composeRule.onNode(customFilter).assertIsSelected()

        val quoteLabel = quoteText
        composeRule.onNodeWithTag("quote_list_lazy")
            .performScrollToNode(hasText(quoteLabel, substring = false))
        composeRule.onNodeWithText(quoteLabel)
            .onParent().onChildren()
            .filterToOne(hasContentDescription("More actions"))
            .performClick()

        composeRule.onNodeWithText("Edit quote").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("add_edit_quote_text") and hasText(quoteText))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("add_edit_quote_text").assertTextContains(quoteText)
        composeRule.onNodeWithTag("add_edit_author_text").assertTextContains(quoteAuthor)
    }
}

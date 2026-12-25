package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.MainActivity
import com.po4yka.runatal.ui.dismissOnboardingIfNeeded
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real application journeys verify that retained states have reachable positive restore actions. */
@RunWith(AndroidJUnit4::class)
class QuoteLifecycleUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun library_undoRemainsAvailableAfterPauseAndResume() {
        val text = "Paused undo ${System.nanoTime()}"
        createQuote(text)
        openActions(text)
        composeRule.onNodeWithText("Archive quote").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }
        val list = composeRule.onNodeWithTag("quote_list_lazy")
        fun rowCount() = composeRule.onAllNodesWithTag("quote_list_lazy").fetchSemanticsNodes()
            .singleOrNull()?.config?.get(SemanticsProperties.CollectionInfo)?.rowCount ?: 0
        waitUntilAbsent(text)
        val archivedCount = rowCount()
        val scenario = composeRule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.waitForIdle()
        scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
        // Wait for the Room invalidation before scrolling through the previous snapshot.
        composeRule.waitUntil(10_000) { rowCount() == archivedCount + 1 }
        list.performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun library_readerUpdatesTodayAndHideRemovesTheRecentEntry() {
        val text = "Recently read ${System.nanoTime()}"
        createQuote(text)
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithContentDescription("Share quote").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("tab_today").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("tab_library").performClick()
        openActions(text)
        composeRule.onNodeWithText("Hide quote").performScrollTo().performClick()
        waitUntilAbsent(text)
        composeRule.onNodeWithTag("tab_today").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("View full quote history").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(text).assertDoesNotExist()
    }

    @Test
    fun library_hideQuoteAppearsInHiddenAndRestoresToLibrary() {
        val text = "Lifecycle hidden ${System.nanoTime()}"
        createQuote(text)
        openActions(text)
        composeRule.onNodeWithText("Hide quote").performScrollTo().performClick()
        waitUntilAbsent(text)
        restoreFromArchive(text, "Hidden")
    }

    @Test
    fun library_archiveQuoteAppearsInArchiveAndRestoresToLibrary() {
        val text = "Lifecycle archived ${System.nanoTime()}"
        createQuote(text)
        openActions(text)
        composeRule.onNodeWithText("Archive quote").performScrollTo().performClick()
        waitUntilAbsent(text)
        restoreFromArchive(text, "Archived")
    }

    @Test
    fun library_deleteMovesToTrashAndRestoreRemainsAvailableBeyondSnackbar() {
        val text = "Lifecycle trash ${System.nanoTime()}"
        createQuote(text)
        openActions(text)
        composeRule.onNodeWithText("Delete quote").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete").performClick()
        waitUntilAbsent(text)
        restoreFromArchive(text, "Deleted")
    }

    private fun createQuote(text: String) {
        dismissOnboardingIfNeeded(composeRule)
        composeRule.onNodeWithTag("tab_create").performClick()
        composeRule.saveNewQuoteAndOpenLibrary(text, "Lifecycle UI")
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Mine").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasSetTextAction()).performTextClearance()
        val custom = hasText("Mine") and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        composeRule.onNode(custom).performClick()
        composeRule.onNodeWithTag("quote_list_lazy").performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun openActions(text: String) {
        composeRule.onNodeWithText(text).onParent().onChildren()
            .filterToOne(hasContentDescription("More actions")).performClick()
    }

    private fun restoreFromArchive(text: String, tab: String) {
        composeRule.onNodeWithContentDescription("Open archive").performClick()
        composeRule.onNodeWithText(tab).performClick()
        val label = "\u201C$text\u201D"
        composeRule.onNodeWithTag("archive_list_lazy").performScrollToNode(hasText(label))
        composeRule.onNodeWithText(label).assertIsDisplayed()
        composeRule.onNodeWithText(label).onParent().onChildren()
            .filterToOne(hasContentDescription("Restore quote")).performClick()
        waitUntilAbsent(label)
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithTag("quote_list_lazy").performScrollToNode(hasText(text))
        composeRule.onNodeWithText("Undo").assertDoesNotExist()
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun waitUntilAbsent(text: String) {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }
}

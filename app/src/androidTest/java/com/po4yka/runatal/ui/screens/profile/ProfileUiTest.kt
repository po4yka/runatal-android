package com.po4yka.runatal.ui.screens.profile

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.ui.theme.RunatalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun navigationRemainsAvailableWhileStatisticsLoadAndRecover() {
        val state = mutableStateOf(ProfileUiState())
        val actions = mutableListOf<String>()
        composeRule.setContent {
            RunatalTheme {
                ProfileContent(
                    state = state.value,
                    onNavigateBack = {},
                    onNavigateToHistory = { actions += "history" },
                    onNavigateToSavedRunes = { actions += "runes" },
                    onShare = { actions += "share" }
                )
            }
        }
        openBothDestinations()
        composeRule.onNodeWithText("Share Profile").assertDoesNotExist()

        composeRule.runOnIdle { state.value = ProfileUiState(isLoading = false, unavailable = true) }
        composeRule.onNodeWithText("Statistics unavailable. Retrying…").assertExists()
        composeRule.onNodeWithText("Share Profile").assertDoesNotExist()
        composeRule.onNodeWithText("Favorites").assertDoesNotExist()
        openBothDestinations()

        composeRule.runOnIdle { state.value = ProfileUiState(isLoading = false, streakDays = 3) }
        composeRule.onNodeWithText("Favorites").assertExists()
        composeRule.onNodeWithText("Share Profile").performScrollTo().performClick()
        openBothDestinations()
        composeRule.runOnIdle {
            assertEquals(listOf("history", "runes", "history", "runes", "share", "history", "runes"), actions)
        }
    }

    private fun openBothDestinations() {
        composeRule.onNodeWithText("Streak History").performScrollTo().performClick()
        composeRule.onNodeWithText("Saved Runes").performScrollTo().performClick()
    }
}

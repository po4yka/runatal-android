package com.po4yka.runatal.ui.screens.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.RunatalApplication
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.ui.theme.RunatalTheme
import java.io.IOException
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingSettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun failedSizeWriteRestoresTheCommittedThumbAndLabel() {
        val app = ApplicationProvider.getApplicationContext<RunatalApplication>()
        val repository = object : UserPreferencesRepository by app.userPreferencesManager {
            override val userPreferencesFlow = flowOf(UserPreferences(fontSize = 1.1f))

            override suspend fun updateFontSize(size: Float) {
                throw IOException("Storage unavailable")
            }
        }
        composeRule.setContent {
            RunatalTheme {
                val settings = viewModel { SettingsViewModel(repository) }
                SettingsScreen(viewModel = settings)
            }
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("110% before Large Runes").fetchSemanticsNodes().isNotEmpty()
        }
        val slider = composeRule.onNodeWithContentDescription("Rune size")
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            assertTrue(setProgress(1.2f))
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Cannot save settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("OK").performClick()
        composeRule.onNodeWithText("110% before Large Runes").assertExists()
        composeRule.onNodeWithText("120% before Large Runes").assertDoesNotExist()
        val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(1.1f, range.current, 0.001f)
    }
}

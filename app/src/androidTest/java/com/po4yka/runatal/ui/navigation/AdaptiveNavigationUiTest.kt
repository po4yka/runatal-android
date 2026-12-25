package com.po4yka.runatal.ui.navigation

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.MainActivity
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.theme.RunatalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveNavigationUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun resizingAcrossTheRailThresholdKeepsTheSelectedDestination() {
        val width = mutableStateOf(599.dp)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                val stack = rememberNavBackStack(CreateRoute)
                RunatalTheme(reducedMotion = true) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(width.value, 720.dp))) {
                        NavGraph(
                            backStack = stack,
                            hasCompletedOnboarding = true,
                            selectedScript = RunicScript.DEFAULT,
                            onSelectOnboardingStyle = { _, _ -> },
                            onCompleteOnboarding = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("navigation_rail").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_create").assertIsSelected()
        composeRule.onNodeWithTag("tab_create_indicator", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("add_edit_quote_text").assertExists()

        composeRule.runOnIdle { width.value = 600.dp }
        composeRule.onNodeWithTag("navigation_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_create").assertIsSelected()
        composeRule.onNodeWithTag("tab_create_indicator", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("add_edit_quote_text").assertExists()
        composeRule.onNodeWithTag("tab_library").performClick()
        composeRule.onNodeWithTag("tab_library").assertIsSelected()
        composeRule.onNodeWithTag("tab_library_indicator", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mine").assertExists()

        composeRule.runOnIdle { width.value = 599.dp }
        composeRule.onNodeWithTag("navigation_rail").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_library").assertIsSelected()
        composeRule.onNodeWithTag("tab_library_indicator", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mine").assertExists()
    }
}

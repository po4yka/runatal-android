package com.po4yka.runatal.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.screens.onboarding.OnboardingContent
import com.po4yka.runatal.ui.theme.RunatalTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingScrollTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shortWindowKeepsStartAvailableAfterScrollingToCirth() {
        var completed = false
        composeRule.setContent {
            RunatalTheme(reducedMotion = true) {
                var script by remember { mutableStateOf(RunicScript.ELDER_FUTHARK) }
                Box(Modifier.height(310.dp)) {
                    OnboardingContent(
                        selectedScript = script,
                        onChooseStyle = { choice, _ -> script = choice },
                        onComplete = { completed = true },
                        daily = null
                    )
                }
            }
        }

        composeRule.onNodeWithText("Choose a script").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_cirth_card").performScrollTo().performClick().assertIsSelected()
        composeRule.onNodeWithText("Choose a script").assertIsNotDisplayed()
        composeRule.onNodeWithTag("onboarding_finish_button").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue(completed) }
    }
}

package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.ui.OnboardingScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnboardingSmokeTest {
    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun onboardingDisplaysWelcomeAndNextStep() {
        composeTestRule.setContent {
            MyApplicationTheme {
                OnboardingScreen(onComplete = { _, _, _, _ -> })
            }
        }

        composeTestRule.onNodeWithText("Benvenuto in GenitoriAI").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continua").assertExists()
    }
}

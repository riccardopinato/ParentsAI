package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.LogEntry
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ActiveSleepCardTest {
    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun newerCompletedSleepCannotHideActiveTimerOrChangeWakeTarget() {
        var endedId: Long? = null
        val now = System.currentTimeMillis()
        composeTestRule.setContent {
            MyApplicationTheme {
                ActiveTrackerCard(
                    profile = null,
                    logs = listOf(
                        LogEntry(id = 41, type = "SLEEP", timestamp = now - 60_000, durationMins = 1),
                        LogEntry(id = 12, type = "SLEEP", timestamp = now - 120_000, isSleepActive = true),
                    ),
                    onNavigateToCopilot = {},
                    onWakeUp = { endedId = it },
                )
            }
        }

        composeTestRule.onNodeWithText("Nanna in corso").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sveglia!", substring = true).performClick()
        composeTestRule.runOnIdle { assertEquals(12L, endedId) }
    }
}

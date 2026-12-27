package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
                    onWakeUp = { endedId = it; true },
                )
            }
        }

        composeTestRule.onNodeWithText("Nanna in corso").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sveglia!", substring = true).performClick()
        composeTestRule.runOnIdle { assertEquals(12L, endedId) }
    }

    @Test
    fun quickSleepStartWaitsForCommitAndClosesOnlyOnce() {
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        var calls = 0
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickSleepDialog(null, { shown.value = false }, { notes ->
                assertEquals("fixture notes", notes)
                calls++
                completion.await()
            }, { false }, { _, _ -> false })
        } }
        composeTestRule.onNodeWithTag("quick_sleep_notes").performTextReplacement("fixture notes")
        composeTestRule.onNodeWithTag("quick_sleep_submit").performClick()
        composeTestRule.onNodeWithTag("quick_sleep_submit").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_sleep_close").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            assertEquals(1, calls)
            assertTrue(shown.value)
            completion.complete(true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(1, calls); assertFalse(shown.value) }
    }

    @Test
    fun uncertainQuickSleepStartKeepsNotesAndBlocksBlindRetry() {
        val shown = mutableStateOf(true)
        var calls = 0
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickSleepDialog(null, { shown.value = false }, { notes ->
                assertEquals("fixture notes", notes)
                calls++
                throw java.io.IOException("commit outcome unknown")
            }, { false }, { _, _ -> false })
        } }
        composeTestRule.onNodeWithTag("quick_sleep_notes").performTextReplacement("fixture notes")
        composeTestRule.onNodeWithTag("quick_sleep_submit").performClick()
        composeTestRule.onNodeWithTag("quick_sleep_failure").assertIsDisplayed()
        composeTestRule.onNodeWithText("fixture notes").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_sleep_submit").assertIsNotEnabled()
        composeTestRule.runOnIdle { assertEquals(1, calls); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("quick_sleep_close").performClick()
        composeTestRule.runOnIdle { assertFalse(shown.value); assertEquals(1, calls) }
    }

    @Test
    fun staleQuickSleepStopDoesNotDismissOrRepeatAndUsesDisplayedId() {
        val shown = mutableStateOf(true)
        val sleep = LogEntry(id = 12, type = "SLEEP", timestamp = 1000L, isSleepActive = true)
        val displayed = mutableStateOf(sleep)
        val ids = mutableListOf<Long>()
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickSleepDialog(displayed.value, { shown.value = false }, { false }, { id ->
                ids.add(id)
                false
            }, { _, _ -> false })
        } }
        // Room publishes a replacement timer while the original dialog is open.
        composeTestRule.runOnIdle { displayed.value = sleep.copy(id = 13, timestamp = 2000L) }
        composeTestRule.onNodeWithTag("quick_sleep_submit").performClick()
        composeTestRule.onNodeWithTag("quick_sleep_failure").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_sleep_submit").assertIsNotEnabled()
        composeTestRule.runOnIdle { assertTrue(shown.value); assertEquals(listOf(12L), ids) }
    }

    @Test
    fun replacementDialogShowsLateUnresolvedNoticeAndOnlyOffersRegisterReview() {
        val notice = mutableStateOf<String?>(null)
        var submissions = 0
        var openedRegister = false
        composeTestRule.setContent { MyApplicationTheme {
            QuickSleepDialog(null, {}, { submissions++; true }, { false }, { _, _ -> false },
                unresolvedNotice = notice.value, onReviewHistory = { openedRegister = true })
        } }
        composeTestRule.onNodeWithTag("quick_sleep_notes").performTextReplacement("replacement notes")
        composeTestRule.runOnIdle { notice.value = "Salvataggio non confermato. Verifica lo storico." }
        composeTestRule.onNodeWithTag("quick_sleep_failure").assertIsDisplayed()
        composeTestRule.onNodeWithText("replacement notes").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_sleep_submit").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_sleep_close").performClick()
        composeTestRule.runOnIdle { assertTrue(openedRegister); assertEquals(0, submissions) }
    }

    @Test
    fun registerAcknowledgesOnlyOnExplicitReviewAction() {
        val notice = com.example.viewmodel.SleepWriteNotice(1, "Salvataggio non confermato.")
        val acknowledged = mutableListOf<com.example.viewmodel.SleepWriteNotice>()
        val row = LogEntry(id = 12, type = "SLEEP", timestamp = 1000L, durationMins = 30)
        composeTestRule.setContent { MyApplicationTheme {
            RegistroTab(listOf(row), {}, { false }, { false }, notice, { acknowledged.add(it) })
        } }
        composeTestRule.onNodeWithTag("sleep_review_notice").assertIsDisplayed()
        composeTestRule.runOnIdle { assertTrue(acknowledged.isEmpty()) }
        composeTestRule.onNodeWithTag("sleep_review_acknowledge").performClick()
        composeTestRule.runOnIdle { assertEquals(listOf(notice), acknowledged) }
    }
}

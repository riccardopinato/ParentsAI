package com.example

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiUnavailableUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun allDisabledAnalysisInputsReturnBeforeAnyPickerOrUserEntry() {
        val selected = mutableStateOf("diaper")
        var requests = 0
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent {
            MyApplicationTheme {
                when (selected.value) {
                    "diaper" -> DiaperAnalysisInputView { _, _ -> requests++ }
                    "development" -> DevelopAnalysisInputView { requests++ }
                    "cry" -> CryAnalysisInputView { _, _, _, _, _, _, _, _, _ -> requests++ }
                    "routine" -> RoutineAnalysisInputView { requests++ }
                    else -> AskAiInputView { requests++ }
                }
            }
        }
        for (tool in listOf("diaper", "development", "cry", "routine", "ask")) {
            compose.runOnIdle { selected.value = tool }
            compose.onNodeWithTag("ai_unavailable_notice").assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.ai_unavailable_title)).assertIsDisplayed()
            compose.onNodeWithText("Galleria").assertDoesNotExist()
            compose.onNodeWithText("Analizza Pianto con l'AI").assertDoesNotExist()
            compose.onNodeWithText("Chiedi all'AI").assertDoesNotExist()
        }
        compose.runOnIdle { assertEquals(0, requests) }
    }

    @Test
    fun inactiveSleepShowsNoFabricatedRecommendationOrAiAction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var aiRequests = 0
        compose.setContent {
            MyApplicationTheme {
                ActiveTrackerCard(profile = null, logs = emptyList(),
                    onNavigateToCopilot = { aiRequests++ }, onWakeUp = { true })
            }
        }
        compose.onNodeWithText(context.getString(R.string.sleep_timer_inactive)).assertIsDisplayed()
        compose.onNodeWithText("01:42:00").assertDoesNotExist()
        compose.onNodeWithText("Previsto: 13:15").assertDoesNotExist()
        compose.onNodeWithText("Ottimizza routine con AI").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, aiRequests) }
    }

    @Test
    fun manualRoutineStillOperatesWhileAiAdviceIsNotAnAction() {
        var requests = 0
        compose.setContent {
            MyApplicationTheme {
                RoutineTimeline(emptyList(), { requests++ }, { _, _, _, _ -> true }, { true })
            }
        }
        compose.onNodeWithTag("routine_add").assertIsDisplayed()
        compose.onNodeWithText("Ottimizza").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, requests) }
    }
}

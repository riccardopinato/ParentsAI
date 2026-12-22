package com.example

import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.LogEntry
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.util.Calendar
import java.util.GregorianCalendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiaryHistoryUiTest {
    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun typeFilterKeepsOtherRecordsAndHidesGlobalDeleteUntilReset() {
        var clearCalls = 0
        var deleteCalls = 0
        val logs = listOf(
            LogEntry(id = 2, type = "FEED", timestamp = 2000, feedType = "BREAST", durationMins = 9),
            LogEntry(id = 1, type = "SOLID", timestamp = 1000, pappaType = "PIECES", quantityMl = 30)
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                RegistroTab(logs, {}, { deleteCalls++ }, { clearCalls++ })
            }
        }
        composeTestRule.onNodeWithTag("history_type_FEED").performClick()
        composeTestRule.onNodeWithText("1 di 2 eventi").assertIsDisplayed()
        composeTestRule.onNodeWithText("Al seno · 9 min").assertIsDisplayed()
        composeTestRule.onNodeWithTag("log_item_1").assertDoesNotExist()
        composeTestRule.onNodeWithText("Svuota tutto").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_reset_filters").performClick()
        composeTestRule.onNodeWithText("2 di 2 eventi").assertIsDisplayed()
        composeTestRule.onNodeWithText("Svuota tutto").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertEquals(0, clearCalls)
            assertEquals(0, deleteCalls)
        }
    }
    @Test
    fun dateSelectionCancellationAndLeavingRegisterDoNotApplyPendingDates() {
        val shown = mutableStateOf(true)
        val dayOne = GregorianCalendar(2026, Calendar.MARCH, 29, 12, 0).timeInMillis
        val dayTwo = GregorianCalendar(2026, Calendar.MARCH, 30, 12, 0).timeInMillis
        val logs = listOf(
            LogEntry(id = 1, type = "FEED", timestamp = dayOne),
            LogEntry(id = 2, type = "SLEEP", timestamp = dayTwo)
        )
        composeTestRule.setContent {
            MyApplicationTheme {
                if (shown.value) RegistroTab(logs, {}, {}, {})
            }
        }

        composeTestRule.onNodeWithTag("history_date_picker").performClick()
        composeTestRule.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
            assertTrue(dialog.isShowing)
            dialog.datePicker.updateDate(2026, Calendar.MARCH, 29)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        }
        composeTestRule.onNodeWithText("1 di 2 eventi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("log_item_2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_date_picker").performClick()
        composeTestRule.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
            dialog.datePicker.updateDate(2026, Calendar.MARCH, 30)
            dialog.cancel()
        }
        composeTestRule.onNodeWithTag("log_item_2").assertDoesNotExist()
        composeTestRule.onNodeWithText("1 di 2 eventi").assertIsDisplayed()

        composeTestRule.onNodeWithTag("history_date_picker").performClick()
        lateinit var departingDialog: DatePickerDialog
        composeTestRule.runOnIdle {
            departingDialog = ShadowDialog.getLatestDialog() as DatePickerDialog
            assertTrue(departingDialog.isShowing)
            shown.value = false
        }
        composeTestRule.runOnIdle { assertFalse(departingDialog.isShowing) }
    }
}

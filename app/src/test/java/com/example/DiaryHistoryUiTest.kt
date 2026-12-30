package com.example

import android.app.Application
import android.app.DatePickerDialog
import android.content.DialogInterface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import com.example.data.LogEntry
import com.example.data.BabyDatabase
import com.example.data.BabyRepository
import com.example.viewmodel.BabyViewModel
import com.example.viewmodel.DiaryLoadState
import kotlinx.coroutines.cancel
import com.example.data.GrowthRecord
import com.example.data.Milestone
import com.example.ui.MilestoneDetailDialog
import com.example.ui.MilestoneTimelineScreen
import com.example.viewmodel.MilestoneWriteState
import kotlinx.coroutines.CompletableDeferred
import com.example.ui.GrowthRecordDeleteDialog
import com.example.ui.GrowthScreen
import com.example.data.DiaryLogSaveResult
import com.example.data.RoutineItem
import com.example.data.PhotoEntry
import com.example.ui.PhotoDetailDialog
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun dashboardMeasurementPreviewShowsOnlyRecordedValuesAndOpensDetails() {
        var opened = 0
        composeTestRule.setContent { MyApplicationTheme {
            GrowthPreviewCard(latestWeight = 8.5, latestHeight = 71.0, latestHead = null,
                onTap = { opened++ })
        } }
        composeTestRule.onNodeWithText("Misure registrate", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("8.5 kg", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("71.0 cm", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Non registrato", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("growth_preview_card").performClick()
        composeTestRule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    @Config(qualifiers = "w480dp-h800dp")
    fun dashboardMeasurementPreviewStacksAtNarrowWidthWithNormalFont() {
        assertStackedMeasurementPreview(widthDp = 280, fontScale = 1f)
    }

    @Test
    @Config(qualifiers = "w480dp-h800dp")
    fun dashboardMeasurementPreviewStacksAtLargeFontWithWideCard() {
        // A 400dp outer card leaves 368dp after card padding: width alone
        // does not activate the 300dp breakpoint.
        assertStackedMeasurementPreview(widthDp = 400, fontScale = 2f)
    }

    @Test
    @Config(qualifiers = "w480dp-h800dp")
    fun dashboardMeasurementPreviewKeepsTwoColumnsAtWideWidthAndNormalFont() {
        composeTestRule.setContent { MyApplicationTheme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                Column(Modifier.size(400.dp, 640.dp).verticalScroll(rememberScrollState())) {
                    GrowthPreviewCard(latestWeight = null, latestHeight = 71.0, latestHead = 40.8,
                        onTap = {})
                }
            }
        } }
        composeTestRule.onNodeWithTag("growth_primary_measurements_stacked", useUnmergedTree = true)
            .assertDoesNotExist()
        assertMeasurementValuesReachable()
    }

    private fun assertStackedMeasurementPreview(widthDp: Int, fontScale: Float) {
        composeTestRule.setContent { MyApplicationTheme {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = fontScale)) {
                Column(
                    Modifier.size(widthDp.dp, 640.dp).verticalScroll(rememberScrollState())
                ) {
                    GrowthPreviewCard(
                        latestWeight = null,
                        latestHeight = 71.0,
                        latestHead = 40.8,
                        onTap = {}
                    )
                }
            }
        } }
        composeTestRule.onNodeWithTag("growth_primary_measurements_stacked", useUnmergedTree = true)
            .assertExists()
        assertMeasurementValuesReachable()
    }

    private fun assertMeasurementValuesReachable() {
        for (text in listOf("Misure registrate", "Peso", "Non registrato", "Altezza",
            "71.0 cm", "Circonferenza cranica", "40.8 cm")) {
            composeTestRule.onNodeWithText(text, useUnmergedTree = true)
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    fun failedDiaryReadKeepsIndependentDashboardNavigation() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, BabyDatabase::class.java).build()
        val model = BabyViewModel(app, BabyRepository(db.babyDao()))
        val state = mutableStateOf<DiaryLoadState>(DiaryLoadState.Failed)
        val independentRoutes = mutableListOf<SubScreen>()
        try {
            composeTestRule.setContent { MyApplicationTheme {
                DashboardTab(
                    profile = null,
                    diaryState = state.value,
                    routineItems = emptyList(),
                    dailyAdvice = "",
                    patternInsight = "",
                    milestones = emptyList(),
                    growthRecords = emptyList(),
                    photoEntries = emptyList(),
                    onAddLogClick = { error("unconfirmed diary action") },
                    onNavigateToCopilot = {},
                    onNavigateToSubScreen = { independentRoutes.add(it) },
                    onAskQuestionClick = {},
                    viewModel = model
                )
            } }
            composeTestRule.onNodeWithTag("diary_retry_button").assertIsDisplayed()
            for (tag in listOf("quick_feed", "quick_sleep", "quick_diaper", "quick_solid",
                "progress_summary_card", "share_summary_card", "weekly_report_card")) {
                composeTestRule.onNodeWithTag(tag).assertDoesNotExist()
            }
            for (tag in listOf("growth_preview_card", "last_milestone_card", "photo_book_preview_card")) {
                composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag(tag))
                composeTestRule.onNodeWithTag(tag).performClick()
            }
            composeTestRule.runOnIdle {
                assertEquals(listOf(SubScreen.GROWTH, SubScreen.MILESTONES, SubScreen.PHOTO_BOOK), independentRoutes)
                state.value = DiaryLoadState.Ready(emptyList())
            }
            composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("quick_feed"))
            composeTestRule.onNodeWithTag("quick_feed").assertIsDisplayed()
            composeTestRule.onNodeWithTag("diary_retry_button").assertDoesNotExist()
        } finally {
            model.viewModelScope.cancel()
            db.close()
        }
    }

    @Test
    fun newMilestoneEditorClosesOnlyOnConfirmedReceipt() {
        val state = mutableStateOf<MilestoneWriteState>(MilestoneWriteState.Idle)
        var calls = 0
        val attempt = MilestoneWriteState.Saving()
        composeTestRule.setContent { MyApplicationTheme {
            MilestoneTimelineScreen(
                milestones = emptyList(),
                onBackClick = {},
                onAddMilestone = { _, _, _, _, _, _ -> calls++; state.value = attempt },
                onDeleteMilestone = { true },
                onUpdateMilestone = { _, _ -> },
                writeState = state.value,
                onAcknowledgeWrite = { state.value = MilestoneWriteState.Idle }
            )
        } }
        composeTestRule.onNodeWithTag("add_milestone_fab").performClick()
        composeTestRule.onNodeWithTag("milestone_title_input").performTextInput("A memory")
        composeTestRule.onNodeWithTag("milestone_write_save").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("milestone_write_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_write_cancel").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_title_input").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertEquals(1, calls)
            state.value = MilestoneWriteState.Saved(attempt)
        }
        composeTestRule.onNodeWithTag("milestone_title_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_milestone_fab").assertIsDisplayed()
    }

    @Test
    fun milestoneUnconfirmedReceiptRequiresTimelineReviewBeforeAnotherInsert() {
        val state = mutableStateOf<MilestoneWriteState>(MilestoneWriteState.Idle)
        val attempt = MilestoneWriteState.Saving()
        var calls = 0
        composeTestRule.setContent { MyApplicationTheme {
            MilestoneTimelineScreen(
                milestones = emptyList(),
                onBackClick = {},
                onAddMilestone = { _, _, _, _, _, _ -> calls++; state.value = attempt },
                onDeleteMilestone = { true },
                onUpdateMilestone = { _, _ -> },
                writeState = state.value,
                onAcknowledgeWrite = { state.value = MilestoneWriteState.Idle }
            )
        } }
        composeTestRule.onNodeWithTag("add_milestone_fab").performClick()
        composeTestRule.onNodeWithTag("milestone_title_input").performTextInput("Uncertain memory")
        composeTestRule.onNodeWithTag("milestone_write_save").performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertEquals(1, calls)
            state.value = MilestoneWriteState.Unconfirmed(attempt)
        }
        composeTestRule.onNodeWithTag("milestone_write_error").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("milestone_write_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_write_cancel").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("add_milestone_fab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("milestone_write_ack").performClick()
        composeTestRule.onNodeWithTag("add_milestone_fab").assertIsDisplayed()
    }

    @Test
    fun milestoneDeleteRequiresExplicitConfirmationAndUsesDisplayedMemory() {
        val expected = Milestone(id = 7, title = "Primi passi", description = "Un ricordo", timestamp = 1000L, category = "MOTORIO")
        val shown = mutableStateOf(true)
        var deleted: Milestone? = null
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) MilestoneDetailDialog(expected, { shown.value = false }, {
                deleted = it
                true
            }, {})
        } }
        composeTestRule.onNodeWithTag("milestone_delete_request").performScrollTo().performClick()
        composeTestRule.runOnIdle { assertNull(deleted); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("milestone_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertNull(deleted); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("milestone_delete_request").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(expected, deleted); assertFalse(shown.value) }
    }

    @Test
    fun milestoneDeleteBusyDisablesAllActionsUntilSingleCompletion() {
        val expected = Milestone(id = 7, title = "Primi passi", description = null, timestamp = 1000L, category = "MOTORIO")
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        var calls = 0
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) MilestoneDetailDialog(expected, { shown.value = false }, {
                assertEquals(expected, it)
                calls++
                completion.await()
            }, {})
        } }
        composeTestRule.onNodeWithTag("milestone_delete_request").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("milestone_delete_request").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_detail_edit").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_detail_close").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").performClick()
        for (tag in listOf("milestone_delete_confirm", "milestone_delete_cancel",
            "milestone_delete_request", "milestone_detail_edit", "milestone_detail_close")) {
            composeTestRule.onNodeWithTag(tag).assertIsNotEnabled()
        }
        composeTestRule.runOnIdle {
            assertEquals(1, calls)
            assertTrue(shown.value)
            completion.complete(true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(1, calls); assertFalse(shown.value) }
    }

    @Test
    fun uncertainMilestoneDeleteShowsErrorAndDoesNotOfferBlindRetry() {
        val expected = Milestone(id = 7, title = "Primi passi", description = null, timestamp = 1000L, category = "MOTORIO")
        val shown = mutableStateOf(true)
        var calls = 0
        var uncertain = false
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) MilestoneDetailDialog(expected, { shown.value = false }, {
                assertEquals(expected, it)
                calls++
                if (uncertain) throw IllegalStateException("fixture")
                false
            }, {})
        } }
        composeTestRule.onNodeWithTag("milestone_delete_request").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").performClick()
        composeTestRule.onNodeWithText("Il ricordo è cambiato o non esiste più. Chiudi e verifica lo storico.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(1, calls); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("milestone_delete_cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("milestone_delete_request").assertDoesNotExist()
        composeTestRule.runOnIdle { assertFalse(shown.value); uncertain = true; shown.value = true }
        composeTestRule.onNodeWithTag("milestone_delete_request").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").performClick()
        composeTestRule.onNodeWithText("Eliminazione non confermata. Chiudi e verifica lo storico.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("milestone_delete_confirm").assertDoesNotExist()
        composeTestRule.runOnIdle { assertEquals(2, calls); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("milestone_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertFalse(shown.value) }
    }

    @Test
    fun growthDeleteRequiresConfirmationAndUsesDisplayedRecord() {
        val measurement = GrowthRecord(id = 7, timestamp = 1000L, weightKg = 6.4, heightCm = 62.0, headCircumferenceCm = 39.0)
        val shown = mutableStateOf(true)
        var deleted: GrowthRecord? = null
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) GrowthRecordDeleteDialog(measurement, {
                deleted = it
                true
            }, { shown.value = false })
        } }
        composeTestRule.onNodeWithTag("growth_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertNull(deleted); assertFalse(shown.value); shown.value = true }
        composeTestRule.onNodeWithTag("growth_delete_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(measurement, deleted); assertFalse(shown.value) }
    }

    @Test
    fun growthHistoryTrashActionOpensConfirmationBeforeMutation() {
        val measurement = GrowthRecord(id = 7, timestamp = 1000L, weightKg = 6.4, heightCm = 62.0, headCircumferenceCm = 39.0)
        val profile = com.example.data.BabyProfile(name = "Fixture", birthDateTimestamp = 1000L, feedingType = "MIXED")
        var deleted: GrowthRecord? = null
        composeTestRule.setContent { MyApplicationTheme {
            GrowthScreen(profile, listOf(measurement), {}, { _, _, _, _, _ -> }, {
                deleted = it
                true
            })
        } }
        composeTestRule.onNodeWithTag("growth_history_list").performScrollToNode(hasTestTag("growth_delete_request_7"))
        composeTestRule.onNodeWithTag("growth_delete_request_7").performClick()
        composeTestRule.onNodeWithTag("growth_delete_confirm").assertExists()
        composeTestRule.runOnIdle { assertNull(deleted) }
        composeTestRule.onNodeWithTag("growth_delete_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(measurement, deleted) }
    }

    @Test
    fun growthDeleteStaleOrFailedDoesNotRepeatOrDismissSilently() {
        val measurement = GrowthRecord(id = 7, timestamp = 1000L, weightKg = 6.4, heightCm = 62.0, headCircumferenceCm = 39.0)
        val shown = mutableStateOf(true)
        var attempts = 0
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) GrowthRecordDeleteDialog(measurement, {
                attempts++
                if (attempts == 1) false else throw java.io.IOException("uncertain")
            }, { shown.value = false })
        } }
        composeTestRule.onNodeWithTag("growth_delete_confirm").performClick()
        composeTestRule.onNodeWithText("La misurazione è cambiata o non esiste più. Chiudi e verifica lo storico.").assertExists()
        composeTestRule.onNodeWithTag("growth_delete_confirm").assertDoesNotExist()
        composeTestRule.runOnIdle { assertTrue(shown.value); assertEquals(1, attempts) }
        composeTestRule.onNodeWithTag("growth_delete_cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertFalse(shown.value); shown.value = true }
        composeTestRule.onNodeWithTag("growth_delete_confirm").performClick()
        composeTestRule.onNodeWithText("Eliminazione non confermata. Chiudi e verifica lo storico.").assertExists()
        composeTestRule.onNodeWithTag("growth_delete_confirm").assertDoesNotExist()
        composeTestRule.runOnIdle { assertTrue(shown.value); assertEquals(2, attempts) }
    }

    @Test
    fun photoDeleteRequiresExplicitConfirmation() {
        val original = PhotoEntry(id = 7, localPath = "synthetic_missing", timestamp = 1000L,
            caption = "Ricordo personale", tag = "FAMIGLIA")
        var deleted = 0
        val shown = mutableStateOf(true)
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) PhotoDetailDialog(original, { shown.value = false }, {
                deleted++
                shown.value = false
            })
        } }
        composeTestRule.onNodeWithTag("photo_delete_request").performClick()
        composeTestRule.onNodeWithTag("photo_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertEquals(0, deleted); assertTrue(shown.value) }
        composeTestRule.onNodeWithTag("photo_delete_request").performClick()
        composeTestRule.onNodeWithTag("photo_delete_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(1, deleted); assertFalse(shown.value) }
    }

    @Test
    fun editorPrefillsAndKeepsInputWhenWriteFails() {
        val entry = LogEntry(id = 7, type = "FEED", timestamp = 1000L, quantityMl = 90, feedType = "BOTTLE", diaperNotes = "old")
        var attempts = 0
        var saved = false
        composeTestRule.setContent { MyApplicationTheme {
            EditDiaryLogDialog(entry, { expected, edit ->
                assertEquals(entry, expected)
                assertEquals(entry.copy(quantityMl = 120), edit.applyTo(expected))
                attempts++
                if (attempts > 1) DiaryLogSaveResult.SAVED else throw java.io.IOException("transient")
            }, {}, { saved = true })
        } }
        composeTestRule.onNodeWithTag("diary_edit_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("diary_edit_quantity").performScrollTo().performTextReplacement("12a")
        composeTestRule.onNodeWithText("Usa un numero intero non negativo.").assertExists()
        composeTestRule.onNodeWithTag("diary_edit_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("diary_edit_quantity").performTextReplacement("120")
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.onNodeWithText("Modifica non salvata. Riprova senza perdere le correzioni.").assertExists()
        composeTestRule.runOnIdle { assertFalse(saved); assertEquals(1, attempts) }
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.runOnIdle { assertTrue(saved); assertEquals(2, attempts) }
    }

    @Test
    fun editorIdentifiesRecordAndRequiresConfirmationForRemovingMeasurement() {
        val first = LogEntry(id = 7, type = "FEED", timestamp = 1000L, quantityMl = 90, feedType = "BOTTLE")
        val second = first.copy(id = 8, timestamp = 3_601_000L)
        val selected = mutableStateOf(first)
        var saved = first
        var attempts = 0
        composeTestRule.setContent { MyApplicationTheme {
            EditDiaryLogDialog(selected.value, { expected, change ->
                attempts++
                saved = requireNotNull(change.applyTo(expected))
                DiaryLogSaveResult.SAVED
            }, {}, {})
        } }
        fun dateFor(entry: LogEntry): String {
            val config = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration
            val locale = config.locales[0]
            val zone = java.util.TimeZone.getDefault()
            return "Registrato: " + java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
                .apply { calendar = GregorianCalendar(zone, locale) }.format(java.util.Date(entry.timestamp))
        }
        composeTestRule.onNodeWithText(dateFor(first)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Biberon · 90 ml").assertIsDisplayed()
        composeTestRule.runOnIdle { selected.value = second }
        composeTestRule.onNodeWithText(dateFor(second)).assertIsDisplayed()
        composeTestRule.onNodeWithText(dateFor(first)).assertDoesNotExist()
        composeTestRule.onNodeWithTag("diary_edit_quantity").performScrollTo().performTextReplacement("")
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.onNodeWithTag("diary_edit_cancel_removal").performClick()
        composeTestRule.runOnIdle { assertEquals(0, attempts); assertEquals(90, saved.quantityMl) }
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.onNodeWithTag("diary_edit_confirm_removal").performClick()
        composeTestRule.runOnIdle { assertEquals(1, attempts); assertEquals(0, saved.quantityMl); assertEquals(second.id, saved.id) }
    }

    @Test
    fun staleEditorClosesBothDialogsWithoutReofferingOldSnapshot() {
        val entry = LogEntry(id = 7, type = "FEED", timestamp = 1000L, quantityMl = 90, feedType = "BOTTLE")
        val shown = mutableStateOf(true)
        var attempts = 0
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) LogDetailsDialog(entry, { shown.value = false }, { expected, _ ->
                assertEquals(entry, expected)
                attempts++
                DiaryLogSaveResult.STALE_OR_DELETED
            })
        } }
        composeTestRule.onNodeWithTag("diary_edit_open").performClick()
        composeTestRule.onNodeWithTag("diary_edit_quantity").performScrollTo().performTextReplacement("120")
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.onNodeWithTag("diary_edit_save").assertDoesNotExist()
        composeTestRule.onNodeWithTag("diary_edit_close_stale").performClick()
        composeTestRule.onNodeWithTag("diary_edit_open").assertDoesNotExist()
        composeTestRule.runOnIdle { assertFalse(shown.value); assertEquals(1, attempts) }
    }

    @Test
    fun quickFeedClosesOnlyAfterConfirmedPersistenceAndKeepsSingleSubmission() {
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        val submissions = mutableListOf<List<Any>>()
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickFeedDialog({ shown.value = false }, { type, ml, mins, notes ->
                submissions.add(listOf(type, ml, mins, notes))
                completion.await()
            })
        } }
        composeTestRule.onNodeWithTag("quick_feed_notes").performScrollTo().performTextInput("submitted feed")
        composeTestRule.onNodeWithTag("quick_feed_submit").performClick()
        composeTestRule.onNodeWithTag("quick_feed_submit").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_feed_close").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_feed_notes").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            assertTrue(shown.value)
            assertEquals(listOf(listOf("BOTTLE", 120, 0, "submitted feed")), submissions)
            completion.complete(true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertFalse(shown.value); assertEquals(1, submissions.size) }
    }

    @Test
    fun quickFeedUncertainOutcomeRetainsNotesAndOffersReviewInsteadOfRetry() {
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        val notice = mutableStateOf<String?>(null)
        var calls = 0
        var reviewed = false
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickFeedDialog({ shown.value = false }, { _, _, _, _ ->
                calls++
                completion.await()
            }, unresolvedNotice = notice.value, onReviewHistory = { reviewed = true; shown.value = false })
        } }
        composeTestRule.onNodeWithTag("quick_feed_notes").performScrollTo().performTextInput("retain feed notes")
        composeTestRule.onNodeWithTag("quick_feed_submit").performClick()
        composeTestRule.runOnIdle {
            notice.value = "Salvataggio non confermato. Verifica lo storico prima di riprovare."
            completion.complete(false)
        }
        composeTestRule.onNodeWithTag("quick_feed_failure").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_feed_notes").assertTextContains("retain feed notes")
        composeTestRule.onNodeWithTag("quick_feed_submit").assertIsNotEnabled()
        composeTestRule.runOnIdle { assertTrue(shown.value); assertEquals(1, calls) }
        composeTestRule.onNodeWithTag("quick_feed_close").performClick()
        composeTestRule.runOnIdle { assertTrue(reviewed); assertFalse(shown.value); assertEquals(1, calls) }
    }

    @Test
    fun quickDiaperDoesNotInventColorAndClearsSelectionWhenStatusChanges() {
        val saves = mutableListOf<Triple<String, String, String>>()
        val shown = mutableStateOf(true)
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickDiaperDialog({ shown.value = false }, { status, color, notes ->
                saves.add(Triple(status, color, notes))
                true
            })
        } }
        fun saveAndReopen(expected: Triple<String, String, String>) {
            composeTestRule.onNodeWithTag("quick_diaper_save").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.runOnIdle {
                assertEquals(expected, saves.last())
                assertFalse(shown.value)
                shown.value = true
            }
        }
        composeTestRule.onNodeWithText("Non indicato").assertIsDisplayed()
        saveAndReopen(Triple("BOTH", "", ""))

        composeTestRule.onNodeWithTag("quick_diaper_color").performClick()
        composeTestRule.onNodeWithText("Marrone").performClick()
        saveAndReopen(Triple("BOTH", "Marrone", ""))

        // Preserve the original within-dialog transition from stored color to
        // WET, and prove that returning to DIRTY cannot resurrect that color.
        composeTestRule.onNodeWithTag("quick_diaper_color").performClick()
        composeTestRule.onNodeWithText("Marrone").performClick()
        composeTestRule.onNodeWithTag("quick_diaper_status_WET").performClick()
        composeTestRule.onNodeWithTag("quick_diaper_color").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_diaper_status_DIRTY").performClick()
        composeTestRule.onNodeWithText("Non indicato").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_diaper_status_WET").performClick()
        composeTestRule.onNodeWithTag("quick_diaper_color").assertDoesNotExist()
        saveAndReopen(Triple("WET", "", ""))

        composeTestRule.onNodeWithTag("quick_diaper_status_DIRTY").performClick()
        composeTestRule.onNodeWithText("Non indicato").assertIsDisplayed()
        saveAndReopen(Triple("DIRTY", "", ""))

        composeTestRule.onNodeWithTag("quick_diaper_status_DRY").performClick()
        composeTestRule.onNodeWithTag("quick_diaper_color").assertDoesNotExist()
        composeTestRule.onNodeWithTag("quick_diaper_save").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            assertEquals(Triple("DRY", "", ""), saves.last())
            assertEquals(listOf(Triple("BOTH", "", ""), Triple("BOTH", "Marrone", ""),
                Triple("WET", "", ""), Triple("DIRTY", "", ""), Triple("DRY", "", "")), saves)
            assertFalse(shown.value)
        }
    }

    @Test
    fun quickDiaperClosesOnlyAfterConfirmedPersistenceAndDisablesControls() {
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        val submissions = mutableListOf<Triple<String, String, String>>()
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickDiaperDialog({ shown.value = false }, { status, color, notes ->
                submissions.add(Triple(status, color, notes))
                completion.await()
            })
        } }
        composeTestRule.onNodeWithTag("quick_diaper_notes").performScrollTo().performTextInput("submitted diaper")
        composeTestRule.onNodeWithTag("quick_diaper_save").performClick()
        composeTestRule.onNodeWithTag("quick_diaper_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_diaper_notes").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_diaper_close").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_diaper_status_WET").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            assertTrue(shown.value)
            assertEquals(listOf(Triple("BOTH", "", "submitted diaper")), submissions)
            completion.complete(true)
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertFalse(shown.value); assertEquals(1, submissions.size) }
    }

    @Test
    fun quickSolidUncertainOutcomeRetainsNotesAndOffersReviewInsteadOfRetry() {
        val shown = mutableStateOf(true)
        val completion = CompletableDeferred<Boolean>()
        val notice = mutableStateOf<String?>(null)
        val submissions = mutableListOf<Triple<String, Int, String>>()
        var reviewed = false
        composeTestRule.setContent { MyApplicationTheme {
            if (shown.value) QuickSolidDialog({ shown.value = false }, { type, ml, notes ->
                submissions.add(Triple(type, ml, notes))
                completion.await()
            }, unresolvedNotice = notice.value, onReviewHistory = { reviewed = true; shown.value = false })
        } }
        composeTestRule.onNodeWithTag("quick_solid_notes").performScrollTo().performTextInput("retain meal notes")
        composeTestRule.onNodeWithTag("quick_solid_save").performClick()
        composeTestRule.onNodeWithTag("quick_solid_save").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("quick_solid_close").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            notice.value = "Salvataggio non confermato. Verifica lo storico prima di riprovare."
            completion.complete(false)
        }
        composeTestRule.onNodeWithTag("quick_solid_failure").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_solid_notes").assertTextContains("retain meal notes")
        composeTestRule.onNodeWithTag("quick_solid_save").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            assertTrue(shown.value)
            assertEquals(listOf(Triple("PUREE", 100, "retain meal notes")), submissions)
        }
        composeTestRule.onNodeWithTag("quick_solid_close").performClick()
        composeTestRule.runOnIdle { assertTrue(reviewed); assertFalse(shown.value); assertEquals(1, submissions.size) }
    }

    @Test
    fun existingDiaperColorRemainsAvailableAndNoteEditPreservesIt() {
        val entry = LogEntry(id = 7, type = "DIAPER", timestamp = 1000L,
            diaperStatus = "WET", diaperColor = "Giallo senape", diaperNotes = "old")
        var saved: LogEntry? = null
        composeTestRule.setContent { MyApplicationTheme {
            LogDetailsDialog(entry, {}, { expected, edit ->
                assertEquals(entry, expected)
                saved = edit.applyTo(expected)
                DiaryLogSaveResult.SAVED
            })
        } }
        composeTestRule.onNodeWithTag("diary_detail_color").assertIsDisplayed()
        composeTestRule.onNodeWithText("Colore registrato: Giallo senape").assertExists()
        composeTestRule.onNodeWithTag("diary_edit_open").performClick()
        composeTestRule.onNodeWithTag("diary_edit_color").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Giallo senape", substring = false).assertExists()
        composeTestRule.onNodeWithTag("diary_edit_notes").performScrollTo().performTextReplacement("corrected")
        composeTestRule.onNodeWithTag("diary_edit_save").performClick()
        composeTestRule.runOnIdle { assertEquals(entry.copy(diaperNotes = "corrected"), saved) }
    }

    @Test
    fun singleDiaryDeletionRequiresConfirmationAndRejectsChangedSnapshot() {
        val first = LogEntry(id = 7, type = "SLEEP", timestamp = 60_000L, isSleepActive = true)
        val rows = mutableStateOf(listOf(first))
        var calls = 0
        var accepted = false
        composeTestRule.setContent { MyApplicationTheme {
            RegistroTab(rows.value, {}, { expected ->
                calls++
                assertEquals(rows.value.single(), expected)
                if (accepted) rows.value = emptyList()
                accepted
            }, { false })
        } }
        composeTestRule.onNodeWithTag("history_delete_7").performClick()
        composeTestRule.runOnIdle { assertEquals(0, calls) }
        composeTestRule.onNodeWithTag("history_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertEquals(0, calls) }
        composeTestRule.onNodeWithTag("history_delete_7").performClick()
        composeTestRule.runOnIdle { rows.value = listOf(first.copy(isSleepActive = false, sleepEndTime = 120_000L, durationMins = 1)) }
        composeTestRule.onNodeWithTag("history_delete_confirm").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("history_delete_cancel").performClick()
        composeTestRule.runOnIdle { assertEquals(0, calls) }
        composeTestRule.onNodeWithTag("history_delete_7").performClick()
        composeTestRule.onNodeWithTag("history_delete_confirm").performClick()
        composeTestRule.onNodeWithTag("history_delete_confirm").assertIsNotEnabled()
        composeTestRule.runOnIdle { assertEquals(1, calls); assertEquals(1, rows.value.size) }
        composeTestRule.onNodeWithTag("history_delete_cancel").performClick()
        composeTestRule.runOnIdle { accepted = true }
        composeTestRule.onNodeWithTag("history_delete_7").performClick()
        composeTestRule.onNodeWithTag("history_delete_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(2, calls); assertTrue(rows.value.isEmpty()) }
    }

    @Test
    fun bulkDiaryDeletionConfirmsOnlyTheCapturedSnapshotAndReportsFailure() {
        val first = LogEntry(id = 7, type = "SLEEP", timestamp = 60_000L, isSleepActive = true)
        val later = LogEntry(id = 8, type = "FEED", timestamp = 120_000L, quantityMl = 90)
        val rows = mutableStateOf(listOf(first))
        val requests = mutableListOf<List<LogEntry>>()
        var accepted = false
        composeTestRule.setContent { MyApplicationTheme {
            RegistroTab(rows.value, {}, { false }, { expected ->
                requests.add(expected)
                if (accepted) rows.value = emptyList()
                accepted
            })
        } }
        composeTestRule.onNodeWithTag("history_clear_request").performClick()
        composeTestRule.onNodeWithText("Verrà eliminato definitivamente 1 evento del Registro.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Anche i timer in corso verranno interrotti ed eliminati.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_clear_cancel").performClick()
        composeTestRule.runOnIdle { assertTrue(requests.isEmpty()) }

        composeTestRule.onNodeWithTag("history_clear_request").performClick()
        composeTestRule.runOnIdle { rows.value = listOf(later, first) }
        composeTestRule.onNodeWithTag("history_clear_confirm").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("history_clear_cancel").performClick()
        composeTestRule.runOnIdle { assertTrue(requests.isEmpty()) }

        composeTestRule.onNodeWithTag("history_clear_request").performClick()
        composeTestRule.runOnIdle { rows.value = listOf(first, later) }
        composeTestRule.onNodeWithTag("history_clear_confirm").performClick()
        composeTestRule.onNodeWithText("Il Registro è cambiato. Chiudi e controlla gli eventi prima di confermare di nuovo.").assertExists()
        composeTestRule.onNodeWithTag("history_clear_confirm").assertIsNotEnabled()
        composeTestRule.runOnIdle { assertEquals(listOf(listOf(later, first)), requests) }
        composeTestRule.onNodeWithTag("history_clear_cancel").performClick()
        composeTestRule.runOnIdle { accepted = true }
        composeTestRule.onNodeWithTag("history_clear_request").performClick()
        composeTestRule.onNodeWithText("Verranno eliminati definitivamente 2 eventi del Registro.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_clear_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(2, requests.size); assertTrue(rows.value.isEmpty()) }
        composeTestRule.onNodeWithTag("history_clear_confirm").assertDoesNotExist()
    }

    @Test
    fun bulkDiaryDeletionUncertainOutcomeCannotRetryAutomatically() {
        val rows = listOf(LogEntry(id = 7, type = "FEED", timestamp = 60_000L))
        var calls = 0
        composeTestRule.setContent { MyApplicationTheme {
            RegistroTab(rows, {}, { false }, {
                calls++
                throw java.io.IOException("synthetic uncertain outcome")
            })
        } }
        composeTestRule.onNodeWithTag("history_clear_request").performClick()
        composeTestRule.onNodeWithTag("history_clear_confirm").performClick()
        composeTestRule.onNodeWithText("Esito non confermato. Chiudi e controlla il Registro.").assertExists()
        composeTestRule.onNodeWithTag("history_clear_confirm").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("history_clear_cancel").performClick()
        composeTestRule.runOnIdle { assertEquals(1, calls) }
    }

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
                RegistroTab(logs, {}, { deleteCalls++; true }, { clearCalls++; true })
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
                if (shown.value) RegistroTab(logs, {}, { false }, { false })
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
    @Test
    fun manualRoutineShareRequiresPreviewAndExplicitConfirmation() {
        val rows = mutableStateOf(emptyList<RoutineItem>())
        val sent = mutableListOf<String>()
        composeTestRule.setContent { MyApplicationTheme {
            RoutineShareAction(rows.value) { sent.add(it) }
        } }
        composeTestRule.onNodeWithTag("routine_share_request").assertIsNotEnabled()
        composeTestRule.runOnIdle {
            rows.value = listOf(RoutineItem(17, "07:30", "Pappa", "FEED"), RoutineItem(18, "09:00", "Nanna", "SLEEP"))
        }
        val expected = "Routine di oggi\nOrari indicativi, da adattare alla giornata. Non sono prescrizioni.\n07:30 — Pappa\n09:00 — Nanna"
        composeTestRule.onNodeWithTag("routine_share_request").performClick()
        composeTestRule.onNodeWithText(expected).assertExists()
        composeTestRule.onNodeWithTag("routine_share_cancel").performClick()
        composeTestRule.runOnIdle { assertTrue(sent.isEmpty()) }
        composeTestRule.onNodeWithTag("routine_share_request").performClick()
        composeTestRule.runOnIdle { rows.value = listOf(RoutineItem(19, "12:00", "Nuovo orario", "OTHER")) }
        composeTestRule.onNodeWithText(expected).assertExists()
        composeTestRule.onNodeWithTag("routine_share_confirm").performClick()
        composeTestRule.runOnIdle { assertEquals(listOf(expected), sent) }
        composeTestRule.onNodeWithTag("routine_share_preview").assertDoesNotExist()
    }

    @Test
    fun manualRoutineControlsSaveAndRequireExplicitDeleteConfirmation() {
        val rows = mutableStateOf(emptyList<RoutineItem>())
        var deleted = 0
        var rejectEdit = false
        var saves = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                RoutineTimeline(rows.value, {}, { expected, time, label, type ->
                    saves++
                    if (rejectEdit) false else {
                        assertEquals(rows.value.singleOrNull(), expected)
                        rows.value = listOf(RoutineItem(id = 1, time = time, label = label, type = type))
                        true
                    }
                }, { item -> deleted++; rows.value = rows.value - item; true })
            }
        }
        composeTestRule.onNodeWithTag("routine_add").performClick()
        composeTestRule.onNodeWithTag("routine_commit").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("routine_time").performTextInput("07:30")
        composeTestRule.onNodeWithTag("routine_label").performTextInput("Pappa")
        composeTestRule.onNodeWithTag("routine_type_FEED").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("routine_commit").performClick()
        composeTestRule.onNodeWithTag("routine_edit_1").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("routine_time").performTextReplacement("08:30")
        composeTestRule.onNodeWithTag("routine_label").performTextReplacement("poppata")
        composeTestRule.onNodeWithTag("routine_type_SLEEP").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("routine_commit").performClick()
        composeTestRule.runOnIdle {
            assertEquals(RoutineItem(1, "08:30", "poppata", "SLEEP"), rows.value.single())
            assertEquals(2, saves)
        }
        composeTestRule.onNodeWithText("😴").assertIsDisplayed()
        composeTestRule.onNodeWithTag("routine_edit_1").performClick()
        composeTestRule.onNodeWithTag("routine_type_OTHER").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("routine_commit").performClick()
        composeTestRule.onNodeWithText("✨").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertEquals("OTHER", rows.value.single().type)
            assertEquals("poppata", rows.value.single().label)
            assertEquals(3, saves)
        }
        composeTestRule.onNodeWithTag("routine_edit_1").performClick()
        composeTestRule.onNodeWithTag("routine_time").performTextReplacement("09:00")
        composeTestRule.runOnIdle { rejectEdit = true }
        composeTestRule.onNodeWithTag("routine_commit").performClick()
        composeTestRule.onNodeWithTag("routine_commit").assertIsDisplayed()
        composeTestRule.onNodeWithText("Impossibile salvare la modifica. Chiudi e riapri la routine per riprovare.").assertExists()
        composeTestRule.runOnIdle { assertEquals("08:30", rows.value.single().time) }
        composeTestRule.onNodeWithText("Annulla").performClick()
        composeTestRule.onNodeWithTag("routine_edit_1").performClick()
        composeTestRule.onNodeWithTag("routine_time").performTextReplacement("10:00")
        composeTestRule.onNodeWithText("Annulla").performClick()
        composeTestRule.runOnIdle { assertEquals(4, saves); assertEquals("08:30", rows.value.single().time) }
        composeTestRule.onNodeWithTag("routine_edit_1").performClick()
        composeTestRule.onNodeWithText("Elimina orario").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Annulla").performClick()
        composeTestRule.runOnIdle { assertEquals(0, deleted) }
        composeTestRule.onNodeWithText("Elimina orario").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("routine_commit").performClick()
        composeTestRule.runOnIdle { assertEquals(1, deleted); assertTrue(rows.value.isEmpty()) }
    }
}

package com.example

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineDiaryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlineDiary() {
        assertOfflineApplicationManifest()
        if (InstrumentationRegistry.getArguments().getString("diary_phase") == "reopen") {
            reopenDiaryOffline()
        } else {
            recordDiaryEntriesOffline()
        }
    }

    @Suppress("DEPRECATION")
    private fun assertOfflineApplicationManifest() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val info = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_PROVIDERS
        )
        assertFalse(
            "The installed offline diary must not request INTERNET",
            Manifest.permission.INTERNET in info.requestedPermissions.orEmpty()
        )
        // User-selected content URIs do not need broad access to the child's device library.
        val forbiddenPermissions = listOf(
            Manifest.permission.CAMERA,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        for (permission in forbiddenPermissions) {
            assertFalse(
                "The installed offline diary must not request $permission",
                permission in info.requestedPermissions.orEmpty()
            )
        }
        assertFalse(
            "The installed offline diary must not auto-initialize Firebase",
            info.providers.orEmpty().any { it.name == "com.google.firebase.provider.FirebaseInitProvider" }
        )
    }

    private fun recordDiaryEntriesOffline() {
        // Room emits the initial profile asynchronously. Wait for the real
        // onboarding field, not just Compose's idle state after Activity launch.
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("onboarding_baby_name_input").fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithTag("onboarding_baby_name_input")
            .assertIsDisplayed()
            .performTextInput("Profilo di prova")
        closeSoftKeyboard()
        compose.onNodeWithTag("onboarding_continue_button").performClick()
        compose.onNodeWithTag("onboarding_birth_date").performClick()
        onView(withId(android.R.id.button1)).perform(click())
        repeat(2) { compose.onNodeWithTag("onboarding_continue_button").performClick() }
        compose.onNodeWithTag("onboarding_feeding_FORMULA").performClick()
        compose.onNodeWithTag("onboarding_continue_button").performClick()

        waitForDashboard()
        compose.onNodeWithTag("nav_registro").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Nessun evento registrato").fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("Nessun evento registrato").assertIsDisplayed()
        compose.onNodeWithTag("nav_dashboard").performClick()

        openQuickAction("quick_feed")
        compose.onNodeWithText("Salva").performClick()
        openQuickAction("quick_sleep")
        compose.onNodeWithText("Avvia Nanna ⏱️").performClick()
        openQuickAction("quick_diaper")
        compose.onNodeWithText("Salva").performClick()

        verifyDiary()
    }

    private fun reopenDiaryOffline() {
        waitForDashboard()
        compose.onNodeWithText("Profilo di prova").assertIsDisplayed()
        // Profile readiness does not imply that the separate Room diary flow
        // has emitted. Return to the top of the list and await the actual
        // persisted active timer, never a placeholder or fixed delay.
        compose.onNodeWithTag("dashboard_list").performScrollToIndex(0)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Nanna in corso").fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithTag("dashboard_list").performScrollToNode(hasText("Nanna in corso"))
        compose.onNodeWithText("Nanna in corso").assertIsDisplayed()
        verifyDiary()
    }

    private fun waitForDashboard() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("nav_dashboard").fetchSemanticsNodes().size == 1
        }
    }

    private fun openQuickAction(tag: String) {
        compose.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performClick()
    }

    private fun verifyDiary() {
        compose.onNodeWithTag("nav_registro").performClick()
        // Wait for all three persisted records rather than matching the filter
        // chip labels, which are present even without records.
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("3 di 3 eventi").fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("3 di 3 eventi").assertIsDisplayed()
        for ((type, label) in listOf("FEED" to "Pappa", "SLEEP" to "Nanna", "DIAPER" to "Pannolino")) {
            val rowTag = "history_row_type_$type"
            compose.onNodeWithTag("history_list", useUnmergedTree = true)
                .performScrollToNode(hasTestTag(rowTag))
            compose.onNodeWithTag(rowTag, useUnmergedTree = true)
                .assertTextEquals(label)
                .assertIsDisplayed()
        }
    }
}

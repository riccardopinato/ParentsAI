package com.example

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import com.example.data.BabyDao
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.data.BabyRepository
import com.example.viewmodel.BabyViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.runBlocking
import java.io.IOException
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
    @Test
    fun existingProfileIsNotMistakenForEmptyDiaryWhileRoomLoads() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, BabyDatabase::class.java).build()
        val dao = db.babyDao()
        val gate = CompletableDeferred<Unit>()
        val existing = BabyProfile(name = "Synthetic", birthDateTimestamp = 1000L, feedingType = "MIXED")
        runBlocking { dao.insertBabyProfile(existing) }
        val delayed = object : BabyDao by dao {
            override fun getBabyProfileFlow(): Flow<BabyProfile?> = flow {
                gate.await()
                emitAll(dao.getBabyProfileFlow())
            }
        }
        val model = BabyViewModel(app, BabyRepository(delayed))
        try {
            composeTestRule.setContent { MyApplicationTheme { MainScreen(viewModel = model) } }
            composeTestRule.onNodeWithTag("onboarding_continue_button").assertDoesNotExist()
            composeTestRule.runOnIdle { gate.complete(Unit) }
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("bottom_nav_bar").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("onboarding_continue_button").assertDoesNotExist()
        } finally {
            gate.complete(Unit)
            model.viewModelScope.cancel()
            db.close()
        }
    }

    @Test
    fun failedProfileLoadOffersRetryInsteadOfOnboarding() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, BabyDatabase::class.java).build()
        val dao = db.babyDao()
        runBlocking {
            dao.insertBabyProfile(BabyProfile(name = "Synthetic", birthDateTimestamp = 1000L, feedingType = "MIXED"))
        }
        var reads = 0
        val failing = object : BabyDao by dao {
            override fun getBabyProfileFlow(): Flow<BabyProfile?> = flow {
                if (++reads == 1) throw IOException("synthetic read failure")
                emitAll(dao.getBabyProfileFlow())
            }
        }
        val model = BabyViewModel(app, BabyRepository(failing))
        try {
            composeTestRule.setContent { MyApplicationTheme { MainScreen(viewModel = model) } }
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("profile_retry_button").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("onboarding_continue_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("profile_retry_button").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodesWithTag("bottom_nav_bar").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("profile_retry_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("onboarding_continue_button").assertDoesNotExist()
        } finally {
            model.viewModelScope.cancel()
            db.close()
        }
    }

}

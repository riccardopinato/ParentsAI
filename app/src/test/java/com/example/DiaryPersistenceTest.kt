package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.data.LogEntry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiaryPersistenceTest {
    @Test
    fun newDiaryStartsEmptyAndRetainsEntriesAfterDatabaseReopen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "diary-test-${UUID.randomUUID()}"
        val profile = BabyProfile(name = "Test", birthDateTimestamp = 1000L, feedingType = "MIXED")
        val feed = LogEntry(id = 1, type = "FEED", timestamp = 2000L, quantityMl = 90, feedType = "BOTTLE")
        val sleep = LogEntry(id = 2, type = "SLEEP", timestamp = 3000L, durationMins = 25)
        val diaper = LogEntry(id = 3, type = "DIAPER", timestamp = 4000L, diaperStatus = "WET")

        try {
            withDatabase(context, databaseName) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    assertNull(dao.getBabyProfile())
                    assertTrue(dao.getAllLogs().isEmpty())
                    assertTrue(dao.getAllRoutineItems().isEmpty())
                    assertTrue(dao.getAllMilestones().isEmpty())
                    assertTrue(dao.getAllGrowthRecords().isEmpty())
                    assertTrue(dao.getAllPhotoEntries().isEmpty())

                    dao.insertBabyProfile(profile)
                    dao.insertLog(feed)
                    dao.insertLog(sleep)
                    dao.insertLog(diaper)
                }
            }

            withDatabase(context, databaseName) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    assertEquals(profile, dao.getBabyProfile())
                    assertEquals(listOf(diaper, sleep, feed), dao.getAllLogs())
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
    private fun withDatabase(context: Context, name: String, block: (BabyDatabase) -> Unit) {
        val database = Room.databaseBuilder(context, BabyDatabase::class.java, name).build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }
}

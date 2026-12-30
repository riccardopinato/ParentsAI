package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BabyDao
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.data.BabyRepository
import com.example.viewmodel.BabyViewModel
import com.example.viewmodel.MilestoneWriteState
import com.example.viewmodel.ProfileLoadState
import com.example.viewmodel.DiaryLoadState
import java.io.IOException
import com.example.data.LogEntry
import com.example.data.DiaryLogEdit
import com.example.data.DiaryLogSaveResult
import com.example.data.Milestone
import com.example.data.PhotoEntry
import com.example.data.GrowthRecord
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiaryPersistenceTest {
    @Test
    fun failedDiaryReadNeverBecomesEmptyAndRetryRestoresStoredRows() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val app = ApplicationProvider.getApplicationContext<Application>()
        val name = "diary-read-failure-" + UUID.randomUUID()
        val row = LogEntry(id = 74, type = "FEED", timestamp = 3000L, quantityMl = 90)
        try {
            val db = Room.databaseBuilder(app, BabyDatabase::class.java, name).build()
            val dao = db.babyDao()
            dao.insertLog(row)
            val failure = CompletableDeferred<Unit>()
            var reads = 0
            val failing = object : BabyDao by dao {
                override fun getLogsFlow() = flow {
                    reads++
                    if (reads == 1) {
                        emit(listOf(row))
                        failure.await()
                        throw IOException("synthetic read failure")
                    }
                    emitAll(dao.getLogsFlow())
                }
            }
            val model = BabyViewModel(app, BabyRepository(failing))
            assertEquals(DiaryLoadState.Loading, model.diaryLoadState.value)
            val subscription = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                model.diaryLoadState.collect { }
            }
            try {
                val before = model.diaryLoadState.first { it is DiaryLoadState.Ready }
                assertEquals(DiaryLoadState.Ready(listOf(row)), before)
                failure.complete(Unit)
                model.diaryLoadState.first { it == DiaryLoadState.Failed }
                assertEquals(listOf(row), dao.getAllLogs())
                model.retryDiaryLoad()
                val recovered = model.diaryLoadState.first { it is DiaryLoadState.Ready }
                assertEquals(DiaryLoadState.Ready(listOf(row)), recovered)
                assertEquals(2, reads)
                assertEquals(listOf(row), dao.getAllLogs())
            } finally {
                failure.complete(Unit)
                subscription.cancel()
                model.viewModelScope.cancel()
                db.close()
            }
        } finally {
            Dispatchers.resetMain()
            app.deleteDatabase(name)
        }
    }

    @Test
    fun profileEditorRequiresExactExistingRowAndNeverOverwritesNewerChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "profile-edit-" + UUID.randomUUID()
        val initial = BabyProfile(name = "Fixture", birthDateTimestamp = 1000L, feedingType = "MIXED")
        val edited = initial.copy(name = "Updated", birthDateTimestamp = 2000L, isMale = false)
        val unrelated = LogEntry(id = 77, type = "FEED", timestamp = 3000L, quantityMl = 90)
        try {
            withDatabase(context, name) { db -> runBlocking {
                val dao = db.babyDao()
                val repo = BabyRepository(dao)
                assertEquals(false, repo.saveExistingBabyProfile(initial, "First", 1000L, "MIXED", true))
                assertNull(dao.getBabyProfile())
                dao.insertBabyProfile(initial)
                dao.insertLog(unrelated)
                assertEquals(false, repo.saveExistingBabyProfile(initial, "  ", 1000L, "MIXED", true))
                assertEquals(initial, dao.getBabyProfile())
                assertEquals(false, repo.saveExistingBabyProfile(initial, "Fixture", 1000L, "INVALID", true))
                assertTrue(repo.saveExistingBabyProfile(initial, " Updated ", 2000L, "MIXED", false))
                assertEquals(edited, dao.getBabyProfile())
                assertEquals(false, repo.saveExistingBabyProfile(initial, "Stale", 1000L, "BREAST", true))
                assertEquals(edited, dao.getBabyProfile())
            } }
            withDatabase(context, name) { db -> runBlocking {
                assertEquals(edited, db.babyDao().getBabyProfile())
                assertEquals(listOf(unrelated), db.babyDao().getAllLogs())
            } }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun onlyOneConcurrentProfileEditFromSameSnapshotCanReplaceRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "profile-edit-race-" + UUID.randomUUID()
        val initial = BabyProfile(name = "Fixture", birthDateTimestamp = 1000L, feedingType = "MIXED")
        try {
            withDatabase(context, name) { db -> runBlocking {
                val dao = db.babyDao()
                dao.insertBabyProfile(initial)
                val repo = BabyRepository(dao)
                val results = listOf(
                    async(Dispatchers.IO) { repo.saveExistingBabyProfile(initial, "First", 2000L, "FORMULA", false) },
                    async(Dispatchers.IO) { repo.saveExistingBabyProfile(initial, "Second", 3000L, "BREAST", true) }
                ).awaitAll()
                assertEquals(1, results.count { it })
                val expected = if (results.first()) initial.copy(name = "First", birthDateTimestamp = 2000L, feedingType = "FORMULA", isMale = false)
                    else initial.copy(name = "Second", birthDateTimestamp = 3000L, feedingType = "BREAST")
                assertEquals(expected, dao.getBabyProfile())
            } }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun confirmedGrowthDeleteRejectsChangedRowsAndPreservesOtherRowsAfterReopen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "growth-delete-${UUID.randomUUID()}"
        val original = GrowthRecord(id = 7, timestamp = 1000L, weightKg = 6.4, heightCm = 62.0, headCircumferenceCm = 39.0)
        val edited = original.copy(note = "Updated measurement note")
        val other = original.copy(id = 8, timestamp = 2000L)
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    dao.insertGrowthRecord(original)
                    dao.insertGrowthRecord(other)
                    dao.insertGrowthRecord(edited)
                    assertEquals(false, dao.deleteExistingGrowthRecord(original))
                    assertEquals(edited, dao.getGrowthRecord(edited.id))
                    assertEquals(false, dao.deleteExistingGrowthRecord(edited.copy(id = 0)))
                    assertTrue(dao.deleteExistingGrowthRecord(edited))
                    assertEquals(false, dao.deleteExistingGrowthRecord(edited))
                }
            }
            withDatabase(context, name) { database ->
                runBlocking { assertEquals(listOf(other), database.babyDao().getAllGrowthRecords()) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun confirmedPhotoDeleteRejectsChangedRowsAndPreservesOtherRowsAfterReopen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "photo-delete-${UUID.randomUUID()}"
        val original = PhotoEntry(id = 7, localPath = "synthetic_key", timestamp = 1000L, tag = "FAMIGLIA")
        val edited = original.copy(caption = "New caption")
        val other = original.copy(id = 8, localPath = "synthetic_other")
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    dao.insertPhotoEntry(original)
                    dao.insertPhotoEntry(other)
                    dao.insertPhotoEntry(edited)
                    assertEquals(false, dao.deleteExistingPhotoEntry(original))
                    assertEquals(edited, dao.getPhotoEntry(edited.id))
                    assertTrue(dao.deleteExistingPhotoEntry(edited))
                    assertEquals(false, dao.deleteExistingPhotoEntry(edited))
                }
            }
            withDatabase(context, name) { database ->
                runBlocking { assertEquals(listOf(other), database.babyDao().getAllPhotoEntries()) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun confirmedDeleteCannotRemoveChangedTimerOrResurrectDeletedRecord() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "diary-delete-${UUID.randomUUID()}"
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    assertTrue(dao.startSleepTimer(60_000L, "synthetic"))
                    val active = dao.getActiveSleepTimers().single()
                    assertTrue(dao.stopSleepTimer(120_000L, active.id))
                    val stopped = dao.getAllLogs().single()
                    assertEquals(false, dao.deleteExistingLog(active))
                    assertEquals(listOf(stopped), dao.getAllLogs())
                    assertTrue(dao.deleteExistingLog(stopped))
                    assertEquals(false, dao.deleteExistingLog(stopped))
                }
            }
            withDatabase(context, name) { database ->
                runBlocking { assertTrue(database.babyDao().getAllLogs().isEmpty()) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun bulkDeletionRejectsNewOrChangedRowsAndPreservesUnrelatedTablesAfterReopen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "diary-bulk-delete-${UUID.randomUUID()}"
        val profile = BabyProfile(name = "Fixture", birthDateTimestamp = 1000L, feedingType = "MIXED")
        val feed = LogEntry(id = 11, type = "FEED", timestamp = 60_000L, quantityMl = 90)
        val later = LogEntry(id = 12, type = "DIAPER", timestamp = 60_000L, diaperStatus = "WET")
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    dao.insertBabyProfile(profile)
                    dao.insertLog(feed)
                    val firstSnapshot = dao.getAllLogs()
                    dao.insertLog(later)
                    assertEquals(false, dao.clearExistingLogs(firstSnapshot))
                    assertEquals(setOf(feed, later), dao.getAllLogs().toSet())
                    assertTrue(dao.startSleepTimer(60_000L, "fixture"))
                    val active = dao.getActiveSleepTimers().single()
                    val timerSnapshot = dao.getAllLogs()
                    assertTrue(dao.stopSleepTimer(120_000L, active.id))
                    val completed = dao.getAllLogs()
                    assertEquals(false, dao.clearExistingLogs(timerSnapshot))
                    assertEquals(completed.toSet(), dao.getAllLogs().toSet())
                    assertEquals(false, dao.clearExistingLogs(completed + completed.first()))
                    assertEquals(false, dao.clearExistingLogs(emptyList()))
                    assertEquals(completed.toSet(), dao.getAllLogs().toSet())
                    assertTrue(dao.clearExistingLogs(completed.reversed()))
                    assertEquals(false, dao.clearExistingLogs(completed))
                }
            }
            withDatabase(context, name) { database ->
                runBlocking {
                    assertTrue(database.babyDao().getAllLogs().isEmpty())
                    assertEquals(profile, database.babyDao().getBabyProfile())
                }
            }
        } finally { context.deleteDatabase(name) }
    }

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
    @Test
    fun acceptedSleepWriteSurvivesUiCancellationWithoutQueuingAnotherWrite() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Boolean>()
        val delayed = object : BabyDao by dao {
            override suspend fun startSleepTimer(timestamp: Long, notes: String): Boolean {
                assertEquals("submitted before rotation", notes)
                entered.complete(Unit)
                release.await()
                return dao.startSleepTimer(timestamp, notes).also { finished.complete(it) }
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val uiWaiter = launch { viewModel.persistSleepStart("submitted before rotation") }
            entered.await()
            uiWaiter.cancelAndJoin()
            // A replacement dialog cannot queue another write while the first is accepted.
            assertEquals(false, viewModel.persistManualSleep(30, "duplicate"))
            release.complete(Unit)
            assertTrue(finished.await())
            val row = dao.getAllLogs().single()
            assertTrue(row.isSleepActive)
            assertEquals("submitted before rotation", row.diaperNotes)
            val notice = requireNotNull(viewModel.sleepWriteNotice.first { it != null })
            assertTrue(notice.message.contains("Salvataggio completato"))
            assertEquals(false, viewModel.persistManualSleep(30, "duplicate after detached success"))
            assertEquals(1, dao.getAllLogs().size)
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertNull(viewModel.sleepWriteNotice.value)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun acceptedWriteFailureIsRetainedAfterUiCancellation() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : BabyDao by dao {
            override suspend fun startSleepTimer(timestamp: Long, notes: String): Boolean {
                entered.complete(Unit)
                release.await()
                throw IOException("fixture commit outcome unknown")
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val uiWaiter = launch { viewModel.persistSleepStart("fixture") }
            entered.await()
            uiWaiter.cancelAndJoin()
            release.complete(Unit)
            val message = viewModel.sleepWriteNotice.first { it != null }
            assertTrue(message?.message.orEmpty().contains("Salvataggio non confermato"))
            assertTrue(dao.getAllLogs().isEmpty())
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun committedManualSleepWithUncertainOutcomeBlocksAnotherWriteUntilReview() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var inserts = 0
        val delayed = object : BabyDao by dao {
            override suspend fun insertLog(entry: LogEntry) {
                inserts++
                if (inserts == 1) {
                    entered.complete(Unit)
                    release.await()
                    dao.insertLog(entry)
                    throw IOException("fixture commit succeeded but caller saw failure")
                }
                dao.insertLog(entry)
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val uiWaiter = launch { viewModel.persistManualSleep(30, "original notes") }
            entered.await()
            uiWaiter.cancelAndJoin()
            release.complete(Unit)
            val notice = requireNotNull(viewModel.sleepWriteNotice.first { it != null })
            assertEquals("original notes", dao.getAllLogs().single().diaperNotes)
            assertEquals(false, viewModel.persistManualSleep(30, "original notes"))
            assertEquals(1, inserts)
            assertEquals(1, dao.getAllLogs().size)
            // Reading/reopening does not acknowledge the uncertain result.
            assertEquals(notice, viewModel.sleepWriteNotice.value)
            viewModel.acknowledgeSleepWriteNotice(notice.copy(sequence = notice.sequence - 1))
            assertEquals(false, viewModel.persistManualSleep(30, "original notes"))
            // Explicit review releases the gate for an intentionally separate record.
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertNull(viewModel.sleepWriteNotice.value)
            assertTrue(viewModel.persistManualSleep(20, "new reviewed record"))
            assertEquals(2, inserts)
            assertEquals(setOf("original notes", "new reviewed record"), dao.getAllLogs().map { it.diaperNotes }.toSet())
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    private class PausedUiDispatcher : CoroutineDispatcher() {
        val enqueued = CompletableDeferred<Unit>()
        private val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.add(block)
            enqueued.complete(Unit)
        }
        fun resumeAll() {
            while (true) (queue.poll() ?: return).run()
        }
    }

    @Test
    fun committedQuickFeedReceiptCancellationRecordsReviewBeforeReleasingGate() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val viewModel = BabyViewModel(application, BabyRepository(dao))
        val paused = PausedUiDispatcher()
        val waiter = launch(paused, start = CoroutineStart.UNDISPATCHED) {
            viewModel.persistQuickFeed("BOTTLE", 120, 0, "committed before UI resumed")
        }
        try {
            // The ViewModel has completed successfully and queued the awaiting UI.
            // That UI is deliberately not allowed to resume/acknowledge the receipt.
            paused.enqueued.await()
            assertEquals("committed before UI resumed", dao.getAllLogs().single().diaperNotes)
            assertNull(viewModel.sleepWriteNotice.value)
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "premature duplicate"))
            waiter.cancel()
            paused.resumeAll()
            waiter.join()
            val notice = requireNotNull(viewModel.sleepWriteNotice.value)
            assertTrue(notice.message.contains("Salvataggio completato"))
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "unreviewed duplicate"))
            assertEquals(1, dao.getAllLogs().size)
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertTrue(viewModel.persistManualSleep(20, "intentional reviewed record"))
            assertEquals(2, dao.getAllLogs().size)
        } finally {
            waiter.cancel()
            paused.resumeAll()
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun successfulDetachedQuickFeedRequiresReviewBeforeAnotherGuardedWrite() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var inserts = 0
        val delayed = object : BabyDao by dao {
            override suspend fun insertLog(entry: LogEntry) {
                inserts++
                if (inserts == 1) {
                    entered.complete(Unit)
                    release.await()
                }
                dao.insertLog(entry)
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val uiWaiter = launch { viewModel.persistQuickFeed("BOTTLE", 120, 0, "detached feed") }
            entered.await()
            uiWaiter.cancelAndJoin()
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "duplicate"))
            release.complete(Unit)
            val notice = requireNotNull(viewModel.sleepWriteNotice.first { it != null })
            assertTrue(notice.message.contains("Salvataggio completato"))
            assertEquals("detached feed", dao.getAllLogs().single().diaperNotes)
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "duplicate"))
            assertEquals(false, viewModel.persistManualSleep(30, "blocked until review"))
            assertEquals(1, inserts)
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertTrue(viewModel.persistQuickFeed("BREAST", 0, 15, "intentional next feed"))
            assertEquals(2, inserts)
            assertEquals(setOf("detached feed", "intentional next feed"), dao.getAllLogs().map { it.diaperNotes }.toSet())
            assertNull(viewModel.sleepWriteNotice.value)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun cancelledUnstartedAndDeniedQuickFeedNeverCreateReviewNotice() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : BabyDao by dao {
            override suspend fun insertLog(entry: LogEntry) {
                entered.complete(Unit)
                release.await()
                dao.insertLog(entry)
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val unstarted = launch(start = CoroutineStart.UNDISPATCHED) {
                viewModel.persistQuickFeed("BOTTLE", 120, 0, "never started")
            }
            unstarted.cancelAndJoin()
            testScheduler.runCurrent()
            assertEquals(false, entered.isCompleted)
            assertTrue(dao.getAllLogs().isEmpty())
            assertNull(viewModel.sleepWriteNotice.value)

            val accepted = async { viewModel.persistQuickFeed("BOTTLE", 120, 0, "visible feed") }
            entered.await()
            val paused = PausedUiDispatcher()
            val denied = launch(paused, start = CoroutineStart.UNDISPATCHED) {
                viewModel.persistQuickFeed("BOTTLE", 120, 0, "never admitted")
            }
            try {
                // Receipt is ready (tryLock denied), but the UI cannot consume it yet.
                paused.enqueued.await()
                denied.cancel()
                paused.resumeAll()
                denied.join()
                assertNull(viewModel.sleepWriteNotice.value)
            } finally {
                denied.cancel()
                paused.resumeAll()
            }
            release.complete(Unit)
            assertTrue(accepted.await())
            assertEquals("visible feed", dao.getAllLogs().single().diaperNotes)
            assertNull(viewModel.sleepWriteNotice.value)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun committedQuickFeedAfterUiCancellationBlocksDuplicateAndSleepUntilExplicitReview() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var inserts = 0
        val delayed = object : BabyDao by dao {
            override suspend fun insertLog(entry: LogEntry) {
                inserts++
                if (inserts == 1) {
                    entered.complete(Unit)
                    release.await()
                    dao.insertLog(entry)
                    throw IOException("fixture commit succeeded but caller saw failure")
                }
                dao.insertLog(entry)
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val uiWaiter = launch { viewModel.persistQuickFeed("BOTTLE", 120, 0, "original feed notes") }
            entered.await()
            uiWaiter.cancelAndJoin()
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "original feed notes"))
            assertEquals(false, viewModel.persistManualSleep(30, "blocked while feed persists"))
            release.complete(Unit)
            val notice = requireNotNull(viewModel.sleepWriteNotice.first { it != null })
            val feed = dao.getAllLogs().single()
            assertEquals("FEED", feed.type)
            assertEquals("BOTTLE", feed.feedType)
            assertEquals(120, feed.quantityMl)
            assertEquals(0, feed.durationMins)
            assertEquals("original feed notes", feed.diaperNotes)
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "original feed notes"))
            assertEquals(false, viewModel.persistManualSleep(30, "blocked until review"))
            assertEquals(1, inserts)
            assertEquals(1, dao.getAllLogs().size)
            viewModel.acknowledgeSleepWriteNotice(notice.copy(sequence = notice.sequence - 1))
            assertEquals(false, viewModel.persistManualSleep(30, "stale acknowledgement"))
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertNull(viewModel.sleepWriteNotice.value)
            assertTrue(viewModel.persistManualSleep(20, "intentional reviewed sleep"))
            assertEquals(2, inserts)
            assertEquals(setOf("FEED", "SLEEP"), dao.getAllLogs().map { it.type }.toSet())
            assertEquals(setOf("original feed notes", "intentional reviewed sleep"),
                dao.getAllLogs().map { it.diaperNotes }.toSet())
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun detachedUncertainDiaperBlocksOtherQuickTypesUntilReviewThenSolidPersists() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var inserts = 0
        val delayed = object : BabyDao by dao {
            override suspend fun insertLog(entry: LogEntry) {
                inserts++
                if (inserts == 1) {
                    entered.complete(Unit)
                    release.await()
                    dao.insertLog(entry)
                    throw IOException("fixture diaper committed before observed failure")
                }
                dao.insertLog(entry)
            }
        }
        val viewModel = BabyViewModel(application, BabyRepository(delayed))
        try {
            val waiter = launch { viewModel.persistQuickDiaper("BOTH", "Marrone", "diaper notes") }
            entered.await()
            waiter.cancelAndJoin()
            assertEquals(false, viewModel.persistQuickSolid("PUREE", 100, "blocked meal"))
            release.complete(Unit)
            val notice = requireNotNull(viewModel.sleepWriteNotice.first { it != null })
            assertTrue(notice.message.contains("Salvataggio non confermato"))
            val diaper = dao.getAllLogs().single()
            assertEquals("DIAPER", diaper.type)
            assertEquals("BOTH", diaper.diaperStatus)
            assertEquals("Marrone", diaper.diaperColor)
            assertEquals("diaper notes", diaper.diaperNotes)
            assertEquals(false, viewModel.persistQuickDiaper("BOTH", "Marrone", "diaper notes"))
            assertEquals(false, viewModel.persistQuickSolid("PUREE", 100, "blocked meal"))
            assertEquals(false, viewModel.persistQuickFeed("BOTTLE", 120, 0, "blocked feed"))
            assertEquals(false, viewModel.persistManualSleep(30, "blocked sleep"))
            assertEquals(1, inserts)
            assertEquals(1, dao.getAllLogs().size)
            viewModel.acknowledgeSleepWriteNotice(notice.copy(sequence = notice.sequence - 1))
            assertEquals(false, viewModel.persistQuickSolid("PUREE", 100, "still blocked"))
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertTrue(viewModel.persistQuickSolid("PIECES", 150, "reviewed meal"))
            assertEquals(2, inserts)
            val rows = dao.getAllLogs()
            assertEquals(2, rows.size)
            val meal = rows.single { it.type == "SOLID" }
            assertEquals("PIECES", meal.pappaType)
            assertEquals(150, meal.quantityMl)
            assertEquals("reviewed meal", meal.diaperNotes)
            assertEquals(diaper, rows.single { it.type == "DIAPER" })
            assertNull(viewModel.sleepWriteNotice.value)
        } finally {
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun successfulDetachedSolidReceiptBlocksReplacementUntilExplicitReview() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val database = Room.inMemoryDatabaseBuilder(application, BabyDatabase::class.java).build()
        val dao = database.babyDao()
        val viewModel = BabyViewModel(application, BabyRepository(dao))
        val paused = PausedUiDispatcher()
        val waiter = launch(paused, start = CoroutineStart.UNDISPATCHED) {
            viewModel.persistQuickSolid("PUREE", 100, "committed meal")
        }
        try {
            paused.enqueued.await()
            val meal = dao.getAllLogs().single()
            assertEquals("SOLID", meal.type)
            assertEquals("PUREE", meal.pappaType)
            assertEquals(100, meal.quantityMl)
            assertEquals("committed meal", meal.diaperNotes)
            assertEquals(false, viewModel.persistQuickSolid("PUREE", 100, "premature duplicate"))
            waiter.cancel()
            paused.resumeAll()
            waiter.join()
            val notice = requireNotNull(viewModel.sleepWriteNotice.value)
            assertTrue(notice.message.contains("Salvataggio completato"))
            assertEquals(false, viewModel.persistQuickSolid("PUREE", 100, "unreviewed duplicate"))
            assertEquals(false, viewModel.persistQuickDiaper("WET", "", "blocked diaper"))
            assertEquals(1, dao.getAllLogs().size)
            viewModel.acknowledgeSleepWriteNotice(notice)
            assertTrue(viewModel.persistQuickDiaper("WET", "", "reviewed diaper"))
            val rows = dao.getAllLogs()
            assertEquals(meal, rows.single { it.type == "SOLID" })
            val diaper = rows.single { it.type == "DIAPER" }
            assertEquals("WET", diaper.diaperStatus)
            assertEquals("", diaper.diaperColor)
            assertEquals("reviewed diaper", diaper.diaperNotes)
            assertEquals(2, rows.size)
            assertNull(viewModel.sleepWriteNotice.value)
        } finally {
            waiter.cancel()
            paused.resumeAll()
            viewModel.viewModelScope.cancel()
            database.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun concurrentStartPersistsExactlyOneActiveTimer() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val name = "nanna-race-${UUID.randomUUID()}"
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val database = Room.databaseBuilder(application, BabyDatabase::class.java, name).build()
            val dao = database.babyDao()
            val first = BabyViewModel(application, BabyRepository(dao))
            val second = BabyViewModel(application, BabyRepository(dao))
            try {
                joinAll(first.startSleep(timestamp = 60_000), second.startSleep(timestamp = 60_001))
                val logs = dao.getAllLogs()
                assertEquals(1, logs.size)
                assertTrue(logs.single().isSleepActive)
                assertTrue(logs.single().id > 0)
            } finally {
                first.viewModelScope.cancel()
                second.viewModelScope.cancel()
                database.close()
            }
        } finally {
            Dispatchers.resetMain()
            application.deleteDatabase(name)
        }
    }

    @Test
    fun coldStopUsesTheSamePersistedTimerBeforeAnyUiCollector() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val name = "nanna-reopen-${UUID.randomUUID()}"
        val startAt = 60_000L
        val stopAt = startAt + 5 * 60_000
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val before = Room.databaseBuilder(application, BabyDatabase::class.java, name).build()
            val first = BabyViewModel(application, BabyRepository(before.babyDao()))
            val saved = try {
                first.startSleep(timestamp = startAt, notes = "synthetic note").join()
                before.babyDao().getAllLogs().single()
            } finally {
                first.viewModelScope.cancel()
                before.close()
            }

            val after = Room.databaseBuilder(application, BabyDatabase::class.java, name).build()
            val reopened = BabyViewModel(application, BabyRepository(after.babyDao()))
            try {
                assertEquals(saved, after.babyDao().getAllLogs().single())
                assertEquals(DiaryLoadState.Loading, reopened.diaryLoadState.value)
                reopened.stopSleep(timestamp = stopAt).join()
                assertEquals(
                    saved.copy(isSleepActive = false, sleepEndTime = stopAt, durationMins = 5),
                    after.babyDao().getAllLogs().single(),
                )
                reopened.stopSleep(timestamp = stopAt + 60_000).join()
                assertEquals(stopAt, after.babyDao().getAllLogs().single().sleepEndTime)
                reopened.startSleep(timestamp = stopAt + 120_000).join()
                val active = after.babyDao().getAllLogs().filter { it.isSleepActive }
                assertEquals(1, active.size)
                assertTrue(saved.id != active.single().id)
                assertEquals(stopAt + 120_000, active.single().timestamp)
            } finally {
                reopened.viewModelScope.cancel()
                after.close()
            }
        } finally {
            Dispatchers.resetMain()
            application.deleteDatabase(name)
        }
    }

    @Test
    fun legacyDuplicatesRemainUntouchedUntilAnExplicitTimerIsStopped() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val name = "nanna-legacy-${UUID.randomUUID()}"
        val database = Room.databaseBuilder(application, BabyDatabase::class.java, name).build()
        try {
            val dao = database.babyDao()
            val old = LogEntry(id = 10, type = "SLEEP", timestamp = 60_000, isSleepActive = true)
            val shown = otherTimer(id = 12)
            val feed = LogEntry(id = 13, type = "FEED", timestamp = 240_000, quantityMl = 90)
            dao.insertLog(old)
            dao.insertLog(shown)
            dao.insertLog(feed)
            val original = dao.getAllLogs().associateBy { it.id }

            assertEquals(false, dao.startSleepTimer(timestamp = 245_000, notes = "no duplicate"))
            assertEquals(false, dao.stopSleepTimer(timestamp = 300_000, expectedId = null))
            assertEquals(original, dao.getAllLogs().associateBy { it.id })

            assertEquals(true, dao.stopSleepTimer(timestamp = 300_000, expectedId = shown.id))
            assertEquals(false, dao.stopSleepTimer(timestamp = 360_000, expectedId = shown.id))
            assertEquals(
                original + (shown.id to shown.copy(isSleepActive = false, sleepEndTime = 300_000, durationMins = 2)),
                dao.getAllLogs().associateBy { it.id },
            )
        } finally {
            database.close()
            application.deleteDatabase(name)
        }
    }

    @Test
    fun staleStopIdCannotCloseANewTimer() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val name = "nanna-stale-stop-${UUID.randomUUID()}"
        val database = Room.databaseBuilder(application, BabyDatabase::class.java, name).build()
        try {
            val dao = database.babyDao()
            dao.startSleepTimer(timestamp = 60_000, notes = "")
            val first = dao.getActiveSleepTimers().single()
            assertTrue(dao.stopSleepTimer(timestamp = 120_000, expectedId = first.id))
            assertTrue(dao.startSleepTimer(timestamp = 180_000, notes = "new nap"))
            val second = dao.getActiveSleepTimers().single()
            assertEquals(false, dao.stopSleepTimer(timestamp = 240_000, expectedId = first.id))
            assertEquals(second, dao.getActiveSleepTimers().single())
        } finally {
            database.close()
            application.deleteDatabase(name)
        }
    }

    @Test
    fun newMilestoneAwaitsReceiptAndRejectsDuplicateUntilAcknowledged() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val db = Room.inMemoryDatabaseBuilder(app, BabyDatabase::class.java).build()
        val dao = db.babyDao()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var attempts = 0
        val delayed = object : BabyDao by dao {
            override suspend fun insertMilestone(milestone: Milestone) {
                attempts++
                entered.complete(Unit)
                release.await()
                dao.insertMilestone(milestone)
            }
        }
        val model = BabyViewModel(app, BabyRepository(delayed))
        try {
            val accepted = requireNotNull(model.addMilestone("First memory", "note", "MOTORIO", 1000L))
            entered.await()
            assertTrue(model.milestoneWriteState.value is MilestoneWriteState.Saving)
            assertNull(model.addMilestone("First memory", "note", "MOTORIO", 1000L))
            assertTrue(dao.getAllMilestones().isEmpty())
            release.complete(Unit)
            accepted.join()
            val receipt = model.milestoneWriteState.value as MilestoneWriteState.Saved
            assertEquals("First memory", dao.getAllMilestones().single().title)
            assertNull(model.addMilestone("First memory", "note", "MOTORIO", 1000L))
            model.acknowledgeMilestoneWrite(MilestoneWriteState.Saved(MilestoneWriteState.Saving()))
            assertEquals(receipt, model.milestoneWriteState.value)
            model.acknowledgeMilestoneWrite(receipt)
            assertEquals(MilestoneWriteState.Idle, model.milestoneWriteState.value)
            assertEquals(1, attempts)
        } finally {
            model.viewModelScope.cancel()
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun ambiguousNewMilestoneCommitRetainsReceiptAndNeverBlindlyRepeats() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val db = Room.inMemoryDatabaseBuilder(app, BabyDatabase::class.java).build()
        val dao = db.babyDao()
        var attempts = 0
        val uncertain = object : BabyDao by dao {
            override suspend fun insertMilestone(milestone: Milestone) {
                attempts++
                dao.insertMilestone(milestone)
                throw IOException("fixture lost insert receipt")
            }
        }
        val model = BabyViewModel(app, BabyRepository(uncertain))
        try {
            requireNotNull(model.addMilestone("Only memory", null, "SOCIALE", 2000L)).join()
            val receipt = model.milestoneWriteState.value as MilestoneWriteState.Unconfirmed
            assertEquals("Only memory", dao.getAllMilestones().single().title)
            assertNull(model.addMilestone("Only memory", null, "SOCIALE", 2000L))
            assertEquals(1, attempts)
            model.acknowledgeMilestoneWrite(receipt)
            assertEquals(MilestoneWriteState.Idle, model.milestoneWriteState.value)
        } finally {
            model.viewModelScope.cancel()
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleMilestoneCannotOverwriteNewerMemoryOrReviveDeletedRow() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "milestone-stale-${UUID.randomUUID()}"
        val stored = Milestone(
            id = 1, title = "Synthetic memory", description = "Original note", timestamp = 60_000L,
            category = "MOTORIO", photoPaths = "import_0123456789abcdef0123456789abcdef",
            weightKg = 3.0, heightCm = 45.0, isAiSuggested = true,
        )
        val unrelated = stored.copy(id = 2, title = "Unrelated")
        val edited = stored.copy(title = "Current note", description = "Updated", timestamp = 120_000L,
            category = "SOCIALE", photoPaths = "", weightKg = null, heightCm = null, isAiSuggested = false)
        val current = stored.copy(title = edited.title, description = edited.description,
            category = edited.category, timestamp = edited.timestamp)
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    dao.insertMilestone(stored)
                    dao.insertMilestone(unrelated)
                    assertTrue(dao.saveExistingMilestone(stored, edited))
                    assertEquals(current, dao.getMilestone(stored.id))
                    // An open dialog still holds the old complete row.
                    assertEquals(false, dao.saveExistingMilestone(stored, stored.copy(title = "Stale edit")))
                    assertEquals(false, dao.deleteExistingMilestone(stored))
                    assertEquals(current, dao.getMilestone(stored.id))
                    assertEquals(unrelated, dao.getMilestone(unrelated.id))
                    assertEquals(false, dao.saveExistingMilestone(current, current.copy(id = unrelated.id)))
                    assertTrue(dao.deleteExistingMilestone(current))
                    assertEquals(false, dao.saveExistingMilestone(current, current.copy(title = "Resurrected")))
                    assertEquals(false, dao.deleteExistingMilestone(current))
                    assertNull(dao.getMilestone(stored.id))
                }
            }
            withDatabase(context, name) { database ->
                runBlocking {
                    assertEquals(listOf(unrelated), database.babyDao().getAllMilestones())
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun concurrentMilestoneWritersWithSameDisplayedRowAllowOnlyOneMutation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "milestone-concurrent-${UUID.randomUUID()}"
        val stored = Milestone(
            id = 1, title = "Synthetic", description = null, timestamp = 60_000L, category = "MOTORIO",
        )
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    dao.insertMilestone(stored)
                    val outcomes = listOf(
                        async(Dispatchers.IO) { dao.saveExistingMilestone(stored, stored.copy(title = "Updated")) },
                        async(Dispatchers.IO) { dao.deleteExistingMilestone(stored) },
                    ).awaitAll()
                    assertEquals(1, outcomes.count { it })
                    if (outcomes[0]) assertEquals(stored.copy(title = "Updated"), dao.getMilestone(stored.id))
                    else assertNull(dao.getMilestone(stored.id))
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun manualRoutinePersistsAndRejectsStaleEditsWithoutChangingOtherEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "routine-test-${UUID.randomUUID()}"
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    assertTrue(dao.saveManualRoutine(null, "07:30", "Pappa", "FEED"))
                    assertTrue(dao.saveManualRoutine(null, "12:15", "Nanna", "SLEEP"))
                    assertTrue(dao.saveManualRoutine(null, "12:15", "Cambio", "DIAPER"))
                    assertEquals(listOf("Pappa", "Nanna", "Cambio"), dao.getAllRoutineItems().map { it.label })
                    val first = dao.getAllRoutineItems().first()
                    assertTrue(first.id > 0)
                    assertTrue(dao.saveManualRoutine(first, "08:00", "Pappa", "FEED"))
                    assertEquals(false, dao.saveManualRoutine(first, "09:00", "Stale", "OTHER"))
                    assertEquals(false, dao.deleteManualRoutine(first))
                    assertEquals(listOf("08:00", "12:15", "12:15"), dao.getAllRoutineItems().map { it.time })
                }
            }
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    val rows = dao.getAllRoutineItems()
                    assertEquals(listOf("08:00", "12:15", "12:15"), rows.map { it.time })
                    assertTrue(dao.deleteManualRoutine(rows.first()))
                    assertEquals(false, dao.deleteManualRoutine(rows.first()))
                    assertEquals(rows.drop(1), dao.getAllRoutineItems())
                    assertTrue(dao.getAllLogs().isEmpty())
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun concurrentRoutineWritersWithSameExpectedRowAllowOnlyOneEdit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "routine-concurrent-${UUID.randomUUID()}"
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    assertTrue(dao.saveManualRoutine(null, "07:30", "Pappa", "FEED"))
                    val before = dao.getAllRoutineItems().single()
                    val edits = listOf(
                        async(Dispatchers.IO) { dao.saveManualRoutine(before, "08:00", "Primo", "SLEEP") },
                        async(Dispatchers.IO) { dao.saveManualRoutine(before, "09:00", "Secondo", "OTHER") }
                    ).awaitAll()
                    assertEquals(1, edits.count { it })
                    val after = dao.getAllRoutineItems().single()
                    assertEquals(before.id, after.id)
                    assertTrue(after == before.copy(time = "08:00", label = "Primo", type = "SLEEP") ||
                        after == before.copy(time = "09:00", label = "Secondo", type = "OTHER"))
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun manualRoutineRejectsInvalidTimesLabelsAndTypes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "routine-invalid-${UUID.randomUUID()}"
        try {
            withDatabase(context, name) { database ->
                runBlocking {
                    val dao = database.babyDao()
                    for ((time, label, type) in listOf(
                        Triple("24:00", "Pappa", "FEED"),
                        Triple("7:00", "Pappa", "FEED"),
                        Triple("08:60", "Pappa", "FEED"),
                        Triple("08:00", " ", "FEED"),
                        Triple("08:00", "a".repeat(81), "FEED"),
                        Triple("08:00", "Pappa", "INVALID")
                    )) {
                        try {
                            dao.saveManualRoutine(null, time, label, type)
                            throw AssertionError("Invalid manual routine accepted")
                        } catch (_: IllegalArgumentException) { }
                    }
                    assertTrue(dao.getAllRoutineItems().isEmpty())
                    assertTrue(dao.saveManualRoutine(null, "00:00", "  Nanna  ", "SLEEP"))
                    assertEquals("Nanna", dao.getAllRoutineItems().single().label)
                }
            }
        } finally { context.deleteDatabase(name) }
    }


    @Test
    fun initialProfileNeverReplacesExistingProfileAndOnlyOneConcurrentCreateWins() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "initial-profile-${UUID.randomUUID()}"
        val first = BabyProfile(id = 1, name = "Synthetic one", birthDateTimestamp = 1000L, feedingType = "MIXED", isMale = true)
        val second = first.copy(name = "Synthetic two", isMale = false, feedingType = "FORMULA")
        try {
            var winner: BabyProfile? = null
            withDatabase(context, name) { db ->
                runBlocking {
                    val dao = db.babyDao()
                    val repo = BabyRepository(dao)
                    val results = listOf(
                        async(Dispatchers.IO) { repo.insertInitialProfile(first) },
                        async(Dispatchers.IO) { repo.insertInitialProfile(second) },
                    ).awaitAll()
                    assertEquals(1, results.count { it })
                    winner = if (results[0]) first else second
                    assertEquals(winner, dao.getBabyProfile())
                    assertEquals(false, repo.insertInitialProfile(first.copy(name = "Stale onboarding")))
                    assertEquals(winner, dao.getBabyProfile())
                }
            }
            withDatabase(context, name) { db ->
                runBlocking { assertEquals(winner, db.babyDao().getBabyProfile()) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun onboardingDoubleSubmitAndFailedWriteDoNotLoseRetryOrOverwrite() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val name = "onboarding-submit-${UUID.randomUUID()}"
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val db = Room.databaseBuilder(app, BabyDatabase::class.java, name).build()
            val dao = db.babyDao()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            var inserts = 0
            val failing = object : BabyDao by dao {
                override suspend fun insertInitialProfile(profile: BabyProfile): Long {
                    inserts++
                    if (inserts == 1) {
                        entered.complete(Unit)
                        release.await()
                        throw IOException("synthetic write failure")
                    }
                    return dao.insertInitialProfile(profile)
                }
            }
            val model = BabyViewModel(app, BabyRepository(failing))
            val subscription = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                model.profileLoadState.collect { }
            }
            try {
                model.profileLoadState.first { it is ProfileLoadState.Ready }
                val pending = checkNotNull(model.completeOnboarding("Synthetic", 1000L, true, "MIXED"))
                entered.await()
                assertTrue(model.onboardingSaving.value)
                assertNull(model.completeOnboarding("Duplicate", 1001L, false, "FORMULA"))
                assertEquals(1, inserts)
                release.complete(Unit)
                pending.join()
                assertEquals(false, model.onboardingSaving.value)
                assertTrue(model.onboardingError.value)
                assertNull(dao.getBabyProfile())
                checkNotNull(model.completeOnboarding("Synthetic", 1000L, true, "MIXED")).join()
                val ready = model.profileLoadState.first {
                    it is ProfileLoadState.Ready && it.profile != null
                } as ProfileLoadState.Ready
                assertEquals("Synthetic", ready.profile?.name)
                assertEquals(2, inserts)
                assertEquals(false, model.onboardingSaving.value)
                assertEquals(false, model.onboardingError.value)
                assertNull(model.completeOnboarding("Late duplicate", 1001L, false, "FORMULA"))
                assertEquals(ready.profile, dao.getBabyProfile())
            } finally {
                release.complete(Unit)
                subscription.cancel()
                model.viewModelScope.cancel()
                db.close()
            }
        } finally {
            Dispatchers.resetMain()
            app.deleteDatabase(name)
        }
    }

    @Test
    fun manualDiaryCorrectionsPersistAndRejectStaleOrDeletedRows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "diary-edit-${UUID.randomUUID()}"
        val feed = LogEntry(id = 1, type = "FEED", timestamp = 2000L, quantityMl = 90, feedType = "BOTTLE", diaperNotes = "old")
        val solid = LogEntry(id = 2, type = "SOLID", timestamp = 3000L, quantityMl = 20, pappaType = "PIECES")
        val edited = feed.copy(quantityMl = 120, diaperNotes = "new")
        val edit = DiaryLogEdit("BOTTLE", "120", "", "", "new")
        try {
            withDatabase(context, name) { db -> runBlocking {
                val dao = db.babyDao()
                dao.insertLog(feed); dao.insertLog(solid)
                assertEquals(DiaryLogSaveResult.SAVED, dao.saveExistingLog(feed, edit))
                assertEquals(DiaryLogSaveResult.STALE_OR_DELETED, dao.saveExistingLog(feed, edit.copy(quantity = "999")))
                assertEquals(DiaryLogSaveResult.INVALID, dao.saveExistingLog(edited, edit.copy(quantity = "-1")))
                assertEquals(edited, dao.getLog(feed.id))
                assertEquals(solid, dao.getLog(solid.id))
            } }
            withDatabase(context, name) { db -> runBlocking {
                val dao = db.babyDao()
                assertEquals(edited, dao.getLog(feed.id))
                dao.deleteLogById(feed.id)
                assertEquals(DiaryLogSaveResult.STALE_OR_DELETED, dao.saveExistingLog(edited, edit))
                assertNull(dao.getLog(feed.id))
                assertEquals(solid, dao.getLog(solid.id))
            } }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun manualDiaryEditPreservesTimerFactsAndArchivedAi() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "diary-timer-edit-${UUID.randomUUID()}"
        val active = LogEntry(id = 1, type = "SLEEP", timestamp = 1000, isSleepActive = true)
        val timed = LogEntry(id = 2, type = "SLEEP", timestamp = 1000, sleepEndTime = 62500, durationMins = 1)
        val manual = LogEntry(id = 3, type = "SLEEP", timestamp = 3000, durationMins = 25)
        val ai = LogEntry(id = 4, type = "DIAPER", timestamp = 4000, isAiAnalyzed = true, aiAnalysisText = "archive")
        val diaper = LogEntry(id = 5, type = "DIAPER", timestamp = 5000, diaperStatus = "WET")
        val edit = DiaryLogEdit("", "", "40", "", "corrected")
        try {
            withDatabase(context, name) { db -> runBlocking {
                val dao = db.babyDao()
                listOf(active, timed, manual, ai, diaper).forEach { dao.insertLog(it) }
                assertEquals(DiaryLogSaveResult.INVALID, dao.saveExistingLog(active, edit))
                assertEquals(DiaryLogSaveResult.INVALID, dao.saveExistingLog(ai, edit.copy(kind = "BOTH")))
                assertEquals(DiaryLogSaveResult.SAVED, dao.saveExistingLog(timed, edit))
                assertEquals(timed.copy(diaperNotes = "corrected"), dao.getLog(timed.id))
                assertEquals(DiaryLogSaveResult.SAVED, dao.saveExistingLog(manual, edit))
                assertEquals(manual.copy(durationMins = 40, diaperNotes = "corrected"), dao.getLog(manual.id))
                assertEquals(DiaryLogSaveResult.SAVED, dao.saveExistingLog(diaper, edit.copy(kind = "BOTH", color = "Marrone")))
                assertEquals(diaper.copy(diaperStatus = "BOTH", diaperColor = "Marrone", diaperNotes = "corrected"), dao.getLog(diaper.id))
                assertEquals(active, dao.getLog(active.id)); assertEquals(ai, dao.getLog(ai.id))
            } }
        } finally { context.deleteDatabase(name) }
    }

    private fun otherTimer(id: Long): LogEntry =
        LogEntry(id = id, type = "SLEEP", timestamp = 180_000, diaperNotes = "keep", isSleepActive = true)

    private fun withDatabase(context: Context, name: String, block: (BabyDatabase) -> Unit) {
        val database = Room.databaseBuilder(context, BabyDatabase::class.java, name).build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }
}

package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BabyDao {
    @Query("SELECT * FROM baby_profile WHERE id = 1")
    fun getBabyProfileFlow(): Flow<BabyProfile?>

    @Query("SELECT * FROM baby_profile WHERE id = 1")
    suspend fun getBabyProfile(): BabyProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBabyProfile(profile: BabyProfile)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertInitialProfile(profile: BabyProfile): Long

    @Update
    suspend fun updateBabyProfile(profile: BabyProfile): Int

    /** Replace only the exact existing profile the editor displayed; never insert. */
    @Transaction
    suspend fun saveExistingBabyProfile(expected: BabyProfile, name: String, birthDateMs: Long, feedingType: String, isMale: Boolean): Boolean {
        if (expected.id != 1 || getBabyProfile() != expected || name.isBlank()) return false
        if (feedingType !in setOf("BREAST", "FORMULA", "SOLIDS", "MIXED")) return false
        return updateBabyProfile(expected.copy(name = name.trim(), birthDateTimestamp = birthDateMs, feedingType = feedingType, isMale = isMale)) == 1
    }

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC")
    fun getLogsFlow(): Flow<List<LogEntry>>

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getLogsRecent(limit: Int): List<LogEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entry: LogEntry)

    @Query("SELECT * FROM log_entries WHERE type = 'SLEEP' AND isSleepActive = 1 ORDER BY timestamp DESC, id DESC LIMIT 2")
    suspend fun getActiveSleepTimers(): List<LogEntry>

    @Query("SELECT * FROM log_entries WHERE id = :id AND type = 'SLEEP' AND isSleepActive = 1")
    suspend fun getActiveSleepTimer(id: Long): LogEntry?

    @Query("UPDATE log_entries SET isSleepActive = 0, sleepEndTime = :endTime, durationMins = :duration WHERE id = :id AND type = 'SLEEP' AND isSleepActive = 1")
    suspend fun finishSleepTimer(id: Long, endTime: Long, duration: Int): Int

    @Transaction
    suspend fun startSleepTimer(timestamp: Long, notes: String): Boolean {
        if (getActiveSleepTimers().isNotEmpty()) return false
        insertLog(LogEntry(type = "SLEEP", timestamp = timestamp, isSleepActive = true, diaperNotes = notes))
        return true
    }

    @Transaction
    suspend fun stopSleepTimer(timestamp: Long, expectedId: Long?): Boolean {
        // An explicit ID from the screen lets us stop the displayed timer
        // without touching a different or historical duplicate. A cold stop
        // with no ID may only operate on an unambiguous active record.
        val active = if (expectedId == null) getActiveSleepTimers().singleOrNull() else getActiveSleepTimer(expectedId)
        if (active == null) return false
        val endTime = timestamp.coerceAtLeast(active.timestamp)
        val duration = ((endTime - active.timestamp) / 60_000L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        return finishSleepTimer(active.id, endTime, duration) == 1
    }

    @Query("SELECT * FROM log_entries WHERE id = :id")
    suspend fun getLog(id: Long): LogEntry?

    @Update
    suspend fun updateLog(entry: LogEntry): Int

    @Transaction
    suspend fun saveExistingLog(expected: LogEntry, edit: DiaryLogEdit): DiaryLogSaveResult {
        val replacement = edit.applyTo(expected) ?: return DiaryLogSaveResult.INVALID
        if (getLog(expected.id) != expected) return DiaryLogSaveResult.STALE_OR_DELETED
        return if (updateLog(replacement) == 1) DiaryLogSaveResult.SAVED else DiaryLogSaveResult.STALE_OR_DELETED
    }

    @Query("DELETE FROM log_entries WHERE id = :id")
    suspend fun deleteLogById(id: Long): Int

    @Transaction
    suspend fun deleteExistingLog(expected: LogEntry): Boolean {
        if (getLog(expected.id) != expected) return false
        return deleteLogById(expected.id) == 1
    }

    @Query("DELETE FROM log_entries")
    suspend fun clearAllLogs(): Int

    /** Delete only the complete snapshot the user explicitly confirmed. */
    @Transaction
    suspend fun clearExistingLogs(expected: List<LogEntry>): Boolean {
        if (expected.isEmpty() || !sameDiarySnapshot(expected, getAllLogs())) return false
        // A count mismatch must roll back, not report a failed deletion after committing it.
        check(clearAllLogs() == expected.size) { "Diary deletion count mismatch" }
        return true
    }

    @Query("SELECT * FROM routine_items ORDER BY time ASC, id ASC")
    fun getRoutineFlow(): Flow<List<RoutineItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineItem(item: RoutineItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineItems(items: List<RoutineItem>)

    @Query("SELECT * FROM routine_items WHERE id = :id")
    suspend fun getRoutineItem(id: Long): RoutineItem?

    @Update
    suspend fun updateRoutineItem(item: RoutineItem): Int

    @Query("DELETE FROM routine_items WHERE id = :id")
    suspend fun deleteRoutineItem(id: Long): Int

    /** Compare the exact displayed entry inside Room's write transaction. */
    @Transaction
    suspend fun saveManualRoutine(expected: RoutineItem?, time: String, label: String, type: String): Boolean {
        require(validManualRoutine(time, label, type))
        if (expected == null) {
            insertRoutineItem(RoutineItem(time = time, label = label.trim(), type = type))
            return true
        }
        if (getRoutineItem(expected.id) != expected) return false
        return updateRoutineItem(expected.copy(time = time, label = label.trim(), type = type)) == 1
    }

    @Transaction
    suspend fun deleteManualRoutine(expected: RoutineItem): Boolean {
        if (getRoutineItem(expected.id) != expected) return false
        return deleteRoutineItem(expected.id) == 1
    }

    @Query("DELETE FROM routine_items")
    suspend fun clearRoutine()

    // Milestones
    @Query("SELECT * FROM milestones ORDER BY timestamp DESC")
    fun getMilestonesFlow(): Flow<List<Milestone>>

    @Query("SELECT * FROM milestones ORDER BY timestamp DESC")
    suspend fun getAllMilestones(): List<Milestone>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestone(milestone: Milestone)

    @Query("SELECT * FROM milestones WHERE id = :id")
    suspend fun getMilestone(id: Long): Milestone?

    @Update
    suspend fun updateMilestone(milestone: Milestone): Int

    @Query("DELETE FROM milestones WHERE id = :id")
    suspend fun deleteMilestoneById(id: Long): Int

    /** Compare the displayed row before saving; never insert or revive a deleted memory. */
    @Transaction
    suspend fun saveExistingMilestone(expected: Milestone, edited: Milestone): Boolean {
        if (expected.id <= 0 || edited.id != expected.id || getMilestone(expected.id) != expected) return false
        // Only these four fields are editable in the detail dialog. Historical
        // photo references, measurements and origin remain exactly as stored.
        return updateMilestone(expected.copy(
            title = edited.title,
            description = edited.description,
            category = edited.category,
            timestamp = edited.timestamp,
        )) == 1
    }

    @Transaction
    suspend fun deleteExistingMilestone(expected: Milestone): Boolean {
        if (expected.id <= 0 || getMilestone(expected.id) != expected) return false
        return deleteMilestoneById(expected.id) == 1
    }

    @Query("DELETE FROM milestones")
    suspend fun clearAllMilestones()

    // Growth Records
    @Query("SELECT * FROM growth_records ORDER BY timestamp ASC")
    fun getGrowthRecordsFlow(): Flow<List<GrowthRecord>>

    @Query("SELECT * FROM growth_records ORDER BY timestamp ASC")
    suspend fun getAllGrowthRecords(): List<GrowthRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrowthRecord(record: GrowthRecord)

    @Query("SELECT * FROM growth_records WHERE id = :id")
    suspend fun getGrowthRecord(id: Long): GrowthRecord?

    @Query("DELETE FROM growth_records WHERE id = :id")
    suspend fun deleteGrowthRecordById(id: Long): Int

    /** Delete only the unchanged measurement explicitly confirmed by the caregiver. */
    @Transaction
    suspend fun deleteExistingGrowthRecord(expected: GrowthRecord): Boolean {
        if (expected.id <= 0L || getGrowthRecord(expected.id) != expected) return false
        return deleteGrowthRecordById(expected.id) == 1
    }

    @Query("DELETE FROM growth_records")
    suspend fun clearAllGrowthRecords()

    // Photo Entries
    @Query("SELECT * FROM photo_entries ORDER BY timestamp DESC")
    fun getPhotoEntriesFlow(): Flow<List<PhotoEntry>>

    @Query("SELECT * FROM photo_entries ORDER BY timestamp DESC")
    suspend fun getAllPhotoEntries(): List<PhotoEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotoEntry(entry: PhotoEntry)

    @Query("SELECT * FROM photo_entries WHERE id = :id")
    suspend fun getPhotoEntry(id: Long): PhotoEntry?

    @Query("DELETE FROM photo_entries WHERE id = :id")
    suspend fun deletePhotoEntryById(id: Long): Int

    @Transaction
    suspend fun deleteExistingPhotoEntry(expected: PhotoEntry): Boolean {
        if (expected.id <= 0 || getPhotoEntry(expected.id) != expected) return false
        return deletePhotoEntryById(expected.id) == 1
    }

    @Query("DELETE FROM photo_entries")
    suspend fun clearAllPhotoEntries()

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC")
    suspend fun getAllLogs(): List<LogEntry>

    @Query("SELECT * FROM routine_items ORDER BY time ASC, id ASC")
    suspend fun getAllRoutineItems(): List<RoutineItem>

    /** Read all diary tables from one Room transaction, before doing any file I/O. */
    @Transaction
    suspend fun readBackupSnapshot(): BackupSnapshot = BackupSnapshot(
        profile = getBabyProfile(),
        logs = getAllLogs(),
        routines = getAllRoutineItems(),
        milestones = getAllMilestones(),
        growthRecords = getAllGrowthRecords(),
        photos = getAllPhotoEntries(),
    )
}

data class BackupSnapshot(
    val profile: BabyProfile?,
    val logs: List<LogEntry>,
    val routines: List<RoutineItem>,
    val milestones: List<Milestone>,
    val growthRecords: List<GrowthRecord>,
    val photos: List<PhotoEntry>,
)

internal val manualRoutineTypes = listOf("FEED", "SLEEP", "DIAPER", "SOLID", "OTHER")

internal fun validManualRoutine(time: String, label: String, type: String): Boolean =
    Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]").matches(time) &&
        label.trim().length in 1..80 && type in manualRoutineTypes

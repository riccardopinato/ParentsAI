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

    @Query("DELETE FROM log_entries WHERE id = :id")
    suspend fun deleteLogById(id: Long)

    @Query("DELETE FROM log_entries")
    suspend fun clearAllLogs()

    @Query("SELECT * FROM routine_items ORDER BY time ASC")
    fun getRoutineFlow(): Flow<List<RoutineItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineItem(item: RoutineItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineItems(items: List<RoutineItem>)

    @Query("DELETE FROM routine_items")
    suspend fun clearRoutine()

    // Milestones
    @Query("SELECT * FROM milestones ORDER BY timestamp DESC")
    fun getMilestonesFlow(): Flow<List<Milestone>>

    @Query("SELECT * FROM milestones ORDER BY timestamp DESC")
    suspend fun getAllMilestones(): List<Milestone>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestone(milestone: Milestone)

    @Query("DELETE FROM milestones WHERE id = :id")
    suspend fun deleteMilestoneById(id: Long)

    @Query("DELETE FROM milestones")
    suspend fun clearAllMilestones()

    // Growth Records
    @Query("SELECT * FROM growth_records ORDER BY timestamp ASC")
    fun getGrowthRecordsFlow(): Flow<List<GrowthRecord>>

    @Query("SELECT * FROM growth_records ORDER BY timestamp ASC")
    suspend fun getAllGrowthRecords(): List<GrowthRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrowthRecord(record: GrowthRecord)

    @Query("DELETE FROM growth_records WHERE id = :id")
    suspend fun deleteGrowthRecordById(id: Long)

    @Query("DELETE FROM growth_records")
    suspend fun clearAllGrowthRecords()

    // Photo Entries
    @Query("SELECT * FROM photo_entries ORDER BY timestamp DESC")
    fun getPhotoEntriesFlow(): Flow<List<PhotoEntry>>

    @Query("SELECT * FROM photo_entries ORDER BY timestamp DESC")
    suspend fun getAllPhotoEntries(): List<PhotoEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotoEntry(entry: PhotoEntry)

    @Query("DELETE FROM photo_entries WHERE id = :id")
    suspend fun deletePhotoEntryById(id: Long)

    @Query("DELETE FROM photo_entries")
    suspend fun clearAllPhotoEntries()

    @Query("SELECT * FROM log_entries ORDER BY timestamp DESC")
    suspend fun getAllLogs(): List<LogEntry>

    @Query("SELECT * FROM routine_items ORDER BY time ASC")
    suspend fun getAllRoutineItems(): List<RoutineItem>
}

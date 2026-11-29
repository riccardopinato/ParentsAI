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

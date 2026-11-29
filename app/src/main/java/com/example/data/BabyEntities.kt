package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "baby_profile")
data class BabyProfile(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val birthDateTimestamp: Long,
    val feedingType: String, // "BREAST", "FORMULA", "SOLIDS", "MIXED"
    val isMale: Boolean = true
)

@Entity(tableName = "log_entries")
data class LogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "FEED", "SLEEP", "DIAPER", "SOLID"
    val timestamp: Long,
    val quantityMl: Int = 0, // for feeds
    val durationMins: Int = 0, // for sleep
    val diaperStatus: String = "", // "WET", "DIRTY", "BOTH", "DRY"
    val diaperColor: String = "",
    val diaperNotes: String = "",
    val aiAnalysisText: String = "",
    val aiConfidence: String = "",
    val isAiAnalyzed: Boolean = false,
    val feedType: String = "", // "BREAST", "BOTTLE"
    val pappaType: String = "", // "PUREE", "PIECES", "MERENDA", "OTHER"
    val sleepEndTime: Long? = null,
    val isSleepActive: Boolean = false
)

@Entity(tableName = "routine_items")
data class RoutineItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: String,
    val label: String,
    val type: String // "FEED", "SLEEP"
)

@Entity(tableName = "milestones")
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String?,
    val timestamp: Long,
    val category: String, // "MOTORIO", "COGNITIVO", "SOCIALE", "LINGUAGGIO"
    val photoPaths: String = "", // Comma-separated list of local paths
    val weightKg: Double? = null,
    val heightCm: Double? = null,
    val isAiSuggested: Boolean = false
)

@Entity(tableName = "growth_records")
data class GrowthRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val weightKg: Double,
    val heightCm: Double,
    val headCircumferenceCm: Double,
    val note: String? = null
)

@Entity(tableName = "photo_entries")
data class PhotoEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localPath: String,
    val timestamp: Long,
    val caption: String? = null,
    val milestoneId: Long? = null,
    val tag: String // "MILESTONE", "QUOTIDIANO", "MEDICO", "FAMIGLIA"
)

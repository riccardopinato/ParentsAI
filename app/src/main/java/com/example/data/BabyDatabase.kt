package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [BabyProfile::class, LogEntry::class, RoutineItem::class, Milestone::class, GrowthRecord::class, PhotoEntry::class], version = 5, exportSchema = false)
abstract class BabyDatabase : RoomDatabase() {
    abstract fun babyDao(): BabyDao

    companion object {
        @Volatile
        private var INSTANCE: BabyDatabase? = null

        fun getDatabase(context: Context): BabyDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BabyDatabase::class.java,
                    "baby_database"
                )
                // Do not wipe a family diary when an old schema cannot be migrated.
                // Add explicit migrations once legacy schemas have been recovered.
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

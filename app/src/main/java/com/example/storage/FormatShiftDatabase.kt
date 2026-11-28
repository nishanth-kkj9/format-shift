package com.example.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HistoryEntity::class, TaskJournalEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FormatShiftDatabase : RoomDatabase() {
    abstract fun formatShiftDao(): FormatShiftDao

    companion object {
        @Volatile
        private var INSTANCE: FormatShiftDatabase? = null

        fun getInstance(context: Context): FormatShiftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FormatShiftDatabase::class.java,
                    "formatshift_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

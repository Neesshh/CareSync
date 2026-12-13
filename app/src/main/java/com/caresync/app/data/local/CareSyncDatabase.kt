package com.caresync.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

// Central Room SQLite database for CareSync's offline local cache.

@Database(
    entities = [
        MedicationEntity::class,
        ScheduleEntity::class,
        DoseLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(CareSyncTypeConverters::class)
abstract class CareSyncDatabase : RoomDatabase() {

    // Interface for local medication queries and supply updates
    abstract fun medicationDao(): MedicationDao

    // Interface for local schedule queries
    abstract fun scheduleDao(): ScheduleDao

    // Interface for local dose log queries and offline dose recording
    abstract fun doseLogDao(): DoseLogDao

    companion object {
        private const val DATABASE_NAME = "caresync_local.db"

        @Volatile
        private var INSTANCE: CareSyncDatabase? = null

        // Returns database instance using applicationContext
        fun getInstance(context: Context): CareSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CareSyncDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

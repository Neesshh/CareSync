package com.caresync.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Data Access Object for reading and updating cached medication schedules in Room
@Dao
interface ScheduleDao {

    // Inserts a new schedule or updates an existing scheduleId
    @Upsert
    suspend fun upsert(schedule: ScheduleEntity)

    // Batch inserts or updates cached schedules from Firestore
    @Upsert
    suspend fun upsertAll(schedules: List<ScheduleEntity>)

    // Pulls all schedules for a patientId
    @Query("SELECT * FROM schedules WHERE patientId = :patientId")
    fun observeForPatient(patientId: String): Flow<List<ScheduleEntity>>

    // Pulls all schedules linked to a medicationId
    @Query("SELECT * FROM schedules WHERE medicationId = :medicationId")
    fun observeForMedication(medicationId: String): Flow<List<ScheduleEntity>>

    // Looks up a scheduleId
    @Query("SELECT * FROM schedules WHERE scheduleId = :scheduleId LIMIT 1")
    suspend fun getById(scheduleId: String): ScheduleEntity?

    // Pulls all schedules pending upload to cloud
    @Query("SELECT * FROM schedules WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<ScheduleEntity>

    // Updates a schedule's sync flag after upload attempt
    @Query("UPDATE schedules SET syncStatus = :status, lastUpdatedLocal = :updatedAt WHERE scheduleId = :scheduleId")
    suspend fun updateSyncStatus(
        scheduleId: String,
        status: SyncStatus,
        updatedAt: Long = System.currentTimeMillis()
    )
}

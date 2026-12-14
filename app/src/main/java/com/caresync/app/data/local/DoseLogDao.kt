package com.caresync.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Data Access Object for reading and recording dose logs in Room
@Dao
interface DoseLogDao {

    // Inserts a new dose log or updates an existing row with the same logId
    @Upsert
    suspend fun upsert(doseLog: DoseLogEntity)

    // Batch inserts or updates cached dose logs from Firestore
    @Upsert
    suspend fun upsertAll(doseLogs: List<DoseLogEntity>)

    // Pulls dose logs within a time window
    @Query(
        """
        SELECT * FROM dose_logs
        WHERE patientId = :patientId
          AND scheduledAtMillis BETWEEN :startMillis AND :endMillis
        ORDER BY scheduledAtMillis ASC
        """
    )
    fun observeForPatientInRange(
        patientId: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<List<DoseLogEntity>>

    // Pulls a patientId's full dose history
    @Query("SELECT * FROM dose_logs WHERE patientId = :patientId ORDER BY scheduledAtMillis DESC")
    fun observeAllForPatient(patientId: String): Flow<List<DoseLogEntity>>

    // Looks up a logId
    @Query("SELECT * FROM dose_logs WHERE logId = :logId LIMIT 1")
    suspend fun getById(logId: String): DoseLogEntity?

    // Pulls all cached logs pending upload to cloud
    @Query("SELECT * FROM dose_logs WHERE syncStatus != 'SYNCED' ORDER BY lastUpdatedLocal ASC")
    suspend fun getPendingSync(): List<DoseLogEntity>

    // Updates logId's sync flag after upload attempt
    @Query("UPDATE dose_logs SET syncStatus = :status, lastUpdatedLocal = :updatedAt WHERE logId = :logId")
    suspend fun updateSyncStatus(
        logId: String,
        status: SyncStatus,
        updatedAt: Long = System.currentTimeMillis()
    )
}

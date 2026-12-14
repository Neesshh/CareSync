package com.caresync.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// Data Access Object for reading and updating cached medications in Room
@Dao
interface MedicationDao {

    // Insert a new medication or updates the existing row with the same medicationId
    @Upsert
    suspend fun upsert(medication: MedicationEntity)

    // Batch inserts or updates cached medications from Firestore
    @Upsert
    suspend fun upsertAll(medications: List<MedicationEntity>)

    // Pulls all medications for a patientId
    @Query("SELECT * FROM medications WHERE patientId = :patientId ORDER BY name ASC")
    fun observeAllForPatient(patientId: String): Flow<List<MedicationEntity>>

    // Looks up active medications for daily alarm scheduling for a patientId
    @Query("SELECT * FROM medications WHERE patientId = :patientId AND status = 'active' ORDER BY name ASC")
    fun observeActiveForPatient(patientId: String): Flow<List<MedicationEntity>>

    // Looks up a single medication in local store, null if not locally cached
    @Query("SELECT * FROM medications WHERE medicationId = :medicationId LIMIT 1")
    suspend fun getById(medicationId: String): MedicationEntity?

    // Pulls all medications pending upload to cloud
    @Query("SELECT * FROM medications WHERE syncStatus != 'SYNCED'")
    suspend fun getPendingSync(): List<MedicationEntity>

    // Updates a row's sync flag after upload attempt
    @Query("UPDATE medications SET syncStatus = :status, lastUpdatedLocal = :updatedAt WHERE medicationId = :medicationId")
    suspend fun updateSyncStatus(
        medicationId: String,
        status: SyncStatus,
        updatedAt: Long = System.currentTimeMillis()
    )

    // Updates remaining supply when a dose is taken or undone, and queues row for upload
    @Query("UPDATE medications SET quantityRemaining = :newQuantity, syncStatus = :syncStatus, lastUpdatedLocal = :updatedAt WHERE medicationId = :medicationId")
    suspend fun updateQuantityRemaining(
        medicationId: String,
        newQuantity: Double,
        syncStatus: SyncStatus = SyncStatus.PENDING_SYNC,
        updatedAt: Long = System.currentTimeMillis()
    )
}

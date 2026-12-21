package com.caresync.app.data

import android.content.Context
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.data.local.DoseLogEntity
import com.caresync.app.data.local.MedicationEntity
import com.caresync.app.data.local.ScheduleEntity
import com.caresync.app.data.local.SyncStatus
import com.caresync.app.data.model.DoseLog
import com.caresync.app.data.model.Medication
import com.caresync.app.data.model.Schedule
import com.caresync.app.services.SyncWorker
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Interface for scheduling background syncs and logging completion
interface SyncScheduler {
    fun enqueue()
    fun recordLastSynced()
}

// Coordinates offline-first Room writes/reads with background Firestore synchronization
class OfflineSyncRepository internal constructor(
    private val database: CareSyncDatabase,
    private val syncScheduler: SyncScheduler
) {
    private val medicationDao = database.medicationDao()
    private val scheduleDao = database.scheduleDao()
    private val doseLogDao = database.doseLogDao()

    // --- Reactive Room Streams for UI ---

    // Streams active medications from Room so the patient screen works offline
    fun observeActiveMedications(patientId: String): Flow<List<Medication>> =
        medicationDao.observeActiveForPatient(patientId).map { list -> list.map { it.toDomain() } }

    // Streams all schedules for a patient from Room
    fun observeSchedules(patientId: String): Flow<List<Schedule>> =
        scheduleDao.observeForPatient(patientId).map { list -> list.map { it.toDomain() } }

    // Streams dose logs within a date range (e.g., today or 7-day adherence streak) from Room
    fun observeDoseLogsInRange(
        patientId: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<List<DoseLog>> =
        doseLogDao.observeForPatientInRange(patientId, startMillis, endMillis)
            .map { list -> list.map { it.toDomain() } }

    // --- Startup / Sign-in Catch-up ---

    // Checks Room for any leftover PENDING_SYNC records and queues a catch-up sync
    suspend fun enqueuePendingSyncIfNeeded(): Boolean{
        val hasPending = medicationDao.getPendingSync().isNotEmpty() ||
                scheduleDao.getPendingSync().isNotEmpty() ||
                doseLogDao.getPendingSync().isNotEmpty()

        if (hasPending){
            syncScheduler.enqueue()
        }
        return hasPending
    }

    // --- Local-First Writes (Save to Room -> Queue WorkManager) ---

    // Saves a medication locally as PENDING_SYNC and queues background upload
    suspend fun saveMedicationOfflineFirst(medication: Medication) {
        medicationDao.upsert(MedicationEntity.fromDomain(medication, SyncStatus.PENDING_SYNC))
        syncScheduler.enqueue()
    }

    // Saves a schedule locally as PENDING_SYNC and queues background upload
    suspend fun saveScheduleOfflineFirst(schedule: Schedule) {
        scheduleDao.upsert(ScheduleEntity.fromDomain(schedule, SyncStatus.PENDING_SYNC))
        syncScheduler.enqueue()
    }

    // Records a dose (TAKE or SKIP) locally first, adjusts supply if taken, and queues upload
    suspend fun recordDoseOfflineFirst(
        doseLog: DoseLog,
        isOnline: Boolean
    ) {
        val existing = doseLogDao.getById(doseLog.logId)
        val updatedLog = doseLog.copy(
            reportedAt = doseLog.reportedAt ?: Timestamp.now(),
            undoneAt = null,
            recordedOffline = !isOnline
        )
        doseLogDao.upsert(DoseLogEntity.fromDomain(updatedLog, SyncStatus.PENDING_SYNC))

        // Decrement medication supply once when transitioning into patient_reported
        if (updatedLog.status == "patient_reported" && existing?.status != "patient_reported") {
            val med = medicationDao.getById(updatedLog.medicationId)
            if (med != null) {
                val updatedQty = (med.quantityRemaining - updatedLog.doseAmount).coerceAtLeast(0.0)
                medicationDao.updateQuantityRemaining(med.medicationId, updatedQty)
            }
        }

        syncScheduler.enqueue()
    }

    // Reverts a taken or skipped dose back to scheduled if within the 15-minute undo window
    suspend fun undoDoseWithinWindow(logId: String): Boolean {
        val existing = doseLogDao.getById(logId) ?: return false
        val reportedMillis = existing.reportedAtMillis ?: return false
        val fifteenMinutesMillis = 15L * 60L * 1000L

        if (System.currentTimeMillis() - reportedMillis > fifteenMinutesMillis) {
            return false
        }

        val reverted = existing.copy(
            status = "scheduled",
            reportedAtMillis = null,
            undoneAtMillis = System.currentTimeMillis(),
            syncStatus = SyncStatus.PENDING_SYNC,
            lastUpdatedLocal = System.currentTimeMillis()
        )
        doseLogDao.upsert(reverted)

        // Restore pill/liquid supply if the undone dose had been marked patient_reported
        if (existing.status == "patient_reported") {
            val med = medicationDao.getById(existing.medicationId)
            if (med != null) {
                medicationDao.updateQuantityRemaining(
                    med.medicationId,
                    med.quantityRemaining + existing.doseAmount
                )
            }
        }

        syncScheduler.enqueue()
        return true
    }

    // --- Cloud-to-Local Snapshot Merging ---

    // Merges incoming Firestore medications into Room without overwriting pending local edits
    suspend fun cacheRemoteMedications(remoteList: List<Medication>) {
        val pendingIds = medicationDao.getPendingSync().map { it.medicationId }.toSet()
        val safeToCache = remoteList
            .filterNot { it.medicationId in pendingIds }
            .map { MedicationEntity.fromDomain(it, SyncStatus.SYNCED) }
        if (safeToCache.isNotEmpty()) {
            medicationDao.upsertAll(safeToCache)
        }
        syncScheduler.recordLastSynced()
    }

    // Merges incoming Firestore schedules into Room without overwriting pending local edits
    suspend fun cacheRemoteSchedules(remoteList: List<Schedule>) {
        val pendingIds = scheduleDao.getPendingSync().map { it.scheduleId }.toSet()
        val safeToCache = remoteList
            .filterNot { it.scheduleId in pendingIds }
            .map { ScheduleEntity.fromDomain(it, SyncStatus.SYNCED) }
        if (safeToCache.isNotEmpty()) {
            scheduleDao.upsertAll(safeToCache)
        }
        syncScheduler.recordLastSynced()
    }

    // Merges incoming Firestore dose logs into Room without overwriting pending local edits
    suspend fun cacheRemoteDoseLogs(remoteList: List<DoseLog>) {
        val pendingIds = doseLogDao.getPendingSync().map { it.logId }.toSet()
        val safeToCache = remoteList
            .filterNot { it.logId in pendingIds }
            .map { DoseLogEntity.fromDomain(it, SyncStatus.SYNCED) }
        if (safeToCache.isNotEmpty()) {
            doseLogDao.upsertAll(safeToCache)
        }
        syncScheduler.recordLastSynced()
    }

    companion object {
        @Volatile
        private var INSTANCE: OfflineSyncRepository? = null

        // Returns the singleton repository instance wired to Room and SyncWorker
        fun getInstance(context: Context): OfflineSyncRepository {
            val appContext = context.applicationContext
            return INSTANCE ?: synchronized(this) {
                // Default scheduler that delegates to SyncWorker
                val realScheduler = object : SyncScheduler {
                    override fun enqueue() {
                        SyncWorker.enqueue(appContext)
                    }

                    override fun recordLastSynced() {
                        SyncWorker.recordLastSynced(appContext)
                    }
                }
                INSTANCE ?: OfflineSyncRepository(
                    database = CareSyncDatabase.getInstance(appContext),
                    syncScheduler = realScheduler
                ).also { INSTANCE = it }
            }
        }
    }
}

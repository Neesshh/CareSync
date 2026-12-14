package com.caresync.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.data.local.SyncStatus
import com.caresync.app.data.model.DoseLog
import com.caresync.app.data.model.Medication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

// Verifies Room caching, offline dose check-ins, undo supply math, and conflict protection on device
@RunWith(AndroidJUnit4::class)
class OfflineSyncInstrumentedTest {

    private lateinit var context: Context
    private lateinit var database: CareSyncDatabase
    private lateinit var repository: OfflineSyncRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = CareSyncDatabase.getInstance(context)
        database.clearAllTables()
        repository = OfflineSyncRepository.getInstance(context)
    }

    // Verifies offline dose check-in queues PENDING_SYNC, decrements supply, and resists stale snapshots
    @Test
    fun offlineDoseCheckIn_updatesRoomAndProtectsPendingRows() = runBlocking {
        val med = Medication(
            medicationId = "med_test_001",
            patientId = "sample_patient_uid_001",
            name = "Lisinopril",
            strength = "10 mg",
            instructions = "Once daily",
            quantityRemaining = 30.0,
            quantityUnit = "tablets",
            prescriber = "Dr. Smith",
            status = "active"
        )
        repository.saveMedicationOfflineFirst(med)

        val log = DoseLog(
            logId = "sched_001_2026-12-11_08:00",
            patientId = "sample_patient_uid_001",
            medicationId = "med_test_001",
            scheduleId = "sched_001",
            status = "patient_reported",
            doseAmount = 1.0,
            doseUnit = "tablet"
        )
        repository.recordDoseOfflineFirst(log, isOnline = false)

        // Verify local supply decremented and row is flagged PENDING_SYNC
        val cachedMed = database.medicationDao().getById("med_test_001")!!
        val cachedLog = database.doseLogDao().getById(log.logId)!!
        assertEquals(29.0, cachedMed.quantityRemaining, 0.001)
        assertEquals(SyncStatus.PENDING_SYNC, cachedLog.syncStatus)
        assertTrue(cachedLog.recordedOffline)

        // Simulate stale cloud snapshot arriving before SyncWorker finishes uploading
        repository.cacheRemoteDoseLogs(listOf(log.copy(status = "scheduled", recordedOffline = false)))
        val protectedLog = database.doseLogDao().getById(log.logId)!!
        assertEquals("patient_reported", protectedLog.status)
        assertEquals(SyncStatus.PENDING_SYNC, protectedLog.syncStatus)

        // Verify 15-minute undo restores supply back to 30.0
        val undone = repository.undoDoseWithinWindow(log.logId)
        assertTrue(undone)
        assertEquals(30.0, database.medicationDao().getById("med_test_001")!!.quantityRemaining, 0.001)
    }

    // Verifies active medications stream immediately from local SQLite
    @Test
    fun observeActiveMedications_readsFromLocalCache() = runBlocking {
        val med = Medication(
            medicationId = "med_test_002",
            patientId = "sample_patient_uid_001",
            name = "Metformin",
            strength = "500 mg",
            status = "active"
        )
        repository.saveMedicationOfflineFirst(med)

        val activeList = repository.observeActiveMedications("sample_patient_uid_001").first()
        assertEquals(1, activeList.size)
        assertEquals("Metformin", activeList.first().name)
    }
}

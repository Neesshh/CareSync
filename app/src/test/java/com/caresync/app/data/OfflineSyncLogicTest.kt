package com.caresync.app.data

import com.caresync.app.data.local.CareSyncTypeConverters
import com.caresync.app.data.local.DoseLogEntity
import com.caresync.app.data.local.MedicationEntity
import com.caresync.app.data.local.ScheduleEntity
import com.caresync.app.data.local.SyncStatus
import com.caresync.app.data.local.toEpochMillis
import com.caresync.app.data.local.toFirebaseTimestamp
import com.caresync.app.data.model.DoseLog
import com.caresync.app.data.model.Medication
import com.caresync.app.data.model.Schedule
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date

// Verifies Room entity mapping, type converters, and timestamp round-trips
class OfflineSyncLogicTest {

    private val converters = CareSyncTypeConverters()

    // Verifies List<String> serializes to JSON and restores cleanly for schedules
    @Test
    fun stringListConverter_roundTripsValues() {
        val original = listOf("08:00", "20:00")
        val serialized = converters.fromStringList(original)
        val restored = converters.toStringList(serialized)

        assertEquals(original, restored)
    }

    // Verifies invalid or unknown SyncStatus strings default safely to PENDING_SYNC
    @Test
    fun syncStatusConverter_defaultsSafelyOnUnknownValue() {
        assertEquals(SyncStatus.SYNCED, converters.toSyncStatus("SYNCED"))
        assertEquals(SyncStatus.PENDING_SYNC, converters.toSyncStatus("CORRUPTED_VALUE"))
    }

    // Verifies Firebase Timestamp <-> epoch millis conversion preserves exact milliseconds
    @Test
    fun timestampExtensions_roundTripMillis() {
        val nowMillis = 1_765_480_000_000L
        val timestamp = Timestamp(Date(nowMillis))

        assertEquals(nowMillis, timestamp.toEpochMillis())
        assertEquals(nowMillis, nowMillis.toFirebaseTimestamp()?.toEpochMillis())
        assertNull((null as Timestamp?).toEpochMillis())
    }

    // Verifies Medication domain <-> entity mapping preserves all fields and sync metadata
    @Test
    fun medicationEntity_mapsToAndFromDomain() {
        val med = Medication(
            medicationId = "med_001",
            patientId = "patient_001",
            name = "Lisinopril",
            strength = "10 mg",
            instructions = "Take once daily",
            quantityRemaining = 30.0,
            quantityUnit = "tablets",
            prescriber = "Dr. Smith",
            status = "active"
        )

        val entity = MedicationEntity.fromDomain(med, SyncStatus.PENDING_SYNC)
        assertEquals(SyncStatus.PENDING_SYNC, entity.syncStatus)
        assertEquals(med, entity.toDomain())
    }

    // Verifies Schedule domain <-> entity mapping preserves times and daysOfWeek
    @Test
    fun scheduleEntity_mapsToAndFromDomain() {
        val schedule = Schedule(
            scheduleId = "sched_001",
            medicationId = "med_001",
            patientId = "patient_001",
            doseAmount = 1.0,
            doseUnit = "tablet",
            times = listOf("08:00"),
            daysOfWeek = listOf("Mon", "Wed", "Fri")
        )

        val entity = ScheduleEntity.fromDomain(schedule)
        assertEquals(schedule, entity.toDomain())
    }

    // Verifies DoseLog domain <-> entity mapping preserves offline and alert flags
    @Test
    fun doseLogEntity_mapsToAndFromDomain() {
        val log = DoseLog(
            logId = "sched_001_2026-12-11_08:00",
            patientId = "patient_001",
            medicationId = "med_001",
            scheduleId = "sched_001",
            status = "patient_reported",
            doseAmount = 1.0,
            doseUnit = "tablet",
            recordedOffline = true,
            missedAlertSent = false
        )

        val entity = DoseLogEntity.fromDomain(log, SyncStatus.PENDING_SYNC)
        assertEquals(true, entity.recordedOffline)
        assertEquals(SyncStatus.PENDING_SYNC, entity.syncStatus)
        assertEquals(log, entity.toDomain())
    }
}

package com.caresync.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.caresync.app.data.model.Schedule

// Local SQLite table mirroring Firestore collection (caches dose times offline for AlarmManager/BootManager)
@Entity(
    tableName = "schedules",
    indices = [
        Index(value = ["medicationId"]),
        Index(value = ["patientId"]),
        Index(value = ["syncStatus"])
    ]
)
data class ScheduleEntity(
    @PrimaryKey
    val scheduleId: String,
    val medicationId: String,
    val patientId: String,
    val doseAmount: Double,
    val doseUnit: String,
    val times: List<String>,
    val daysOfWeek: List<String>,
    // Start date of schedule in epoch time
    val effectiveFromMillis: Long?,
    // End date in epoch time
    val effectiveUntilMillis: Long?,
    // Local-only flag indicating row's sync status
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    // Timestamp of last local write
    val lastUpdatedLocal: Long = System.currentTimeMillis()
) {
    // Converts local Room row to cloud equivalent
    fun toDomain(): Schedule = Schedule(
        scheduleId = scheduleId,
        medicationId = medicationId,
        patientId = patientId,
        doseAmount = doseAmount,
        doseUnit = doseUnit,
        times = times,
        daysOfWeek = daysOfWeek,
        effectiveFrom = effectiveFromMillis.toFirebaseTimestamp(),
        effectiveUntil = effectiveUntilMillis.toFirebaseTimestamp()
    )

    companion object {
        // Formats cloud object for local room storage
        fun fromDomain(
            schedule: Schedule,
            syncStatus: SyncStatus = SyncStatus.SYNCED,
            lastUpdatedLocal: Long = System.currentTimeMillis()
        ): ScheduleEntity = ScheduleEntity(
            scheduleId = schedule.scheduleId,
            medicationId = schedule.medicationId,
            patientId = schedule.patientId,
            doseAmount = schedule.doseAmount,
            doseUnit = schedule.doseUnit,
            times = schedule.times,
            daysOfWeek = schedule.daysOfWeek,
            effectiveFromMillis = schedule.effectiveFrom.toEpochMillis(),
            effectiveUntilMillis = schedule.effectiveUntil.toEpochMillis(),
            syncStatus = syncStatus,
            lastUpdatedLocal = lastUpdatedLocal
        )
    }
}

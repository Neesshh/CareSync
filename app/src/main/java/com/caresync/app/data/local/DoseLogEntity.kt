package com.caresync.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.caresync.app.data.model.DoseLog

// Local SQLite table mirroring Firestore collection
@Entity(
    tableName = "dose_logs",
    indices = [
        Index(value = ["patientId", "scheduledAtMillis"]),
        Index(value = ["medicationId"]),
        Index(value = ["scheduleId"]),
        Index(value = ["syncStatus"])
    ]
)
data class DoseLogEntity(
    @PrimaryKey
    val logId: String,
    val patientId: String,
    val medicationId: String,
    val scheduleId: String,
    // Dose timestamp in epoch milliseconds
    val scheduledAtMillis: Long?,
    // Client-side statuses ("missed" is server-side only)
    val status: String,
    // Timestamp of patient "taken"
    val reportedAtMillis: Long?,
    // Timestamp if undone within 15-minute window
    val undoneAtMillis: Long?,
    val doseAmount: Double,
    val doseUnit: String,
    // True if dose logged while offline
    val recordedOffline: Boolean,
    // Server-side flag set by Cloud Functions when 30-minute alert trigger for missed dose
    val missedAlertSent: Boolean,
    // Local-only flag indicating row's sync status
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    // Timestamp of last local write
    val lastUpdatedLocal: Long = System.currentTimeMillis()
) {
    // Converts local Room row to cloud equivalent
    fun toDomain(): DoseLog = DoseLog(
        logId = logId,
        patientId = patientId,
        medicationId = medicationId,
        scheduleId = scheduleId,
        scheduledAt = scheduledAtMillis.toFirebaseTimestamp(),
        status = status,
        reportedAt = reportedAtMillis.toFirebaseTimestamp(),
        undoneAt = undoneAtMillis.toFirebaseTimestamp(),
        doseAmount = doseAmount,
        doseUnit = doseUnit,
        recordedOffline = recordedOffline,
        missedAlertSent = missedAlertSent
    )

    companion object {
        // Formats cloud object for local room storage
        fun fromDomain(
            doseLog: DoseLog,
            syncStatus: SyncStatus = SyncStatus.SYNCED,
            lastUpdatedLocal: Long = System.currentTimeMillis()
        ): DoseLogEntity = DoseLogEntity(
            logId = doseLog.logId,
            patientId = doseLog.patientId,
            medicationId = doseLog.medicationId,
            scheduleId = doseLog.scheduleId,
            scheduledAtMillis = doseLog.scheduledAt.toEpochMillis(),
            status = doseLog.status,
            reportedAtMillis = doseLog.reportedAt.toEpochMillis(),
            undoneAtMillis = doseLog.undoneAt.toEpochMillis(),
            doseAmount = doseLog.doseAmount,
            doseUnit = doseLog.doseUnit,
            recordedOffline = doseLog.recordedOffline,
            missedAlertSent = doseLog.missedAlertSent,
            syncStatus = syncStatus,
            lastUpdatedLocal = lastUpdatedLocal
        )
    }
}

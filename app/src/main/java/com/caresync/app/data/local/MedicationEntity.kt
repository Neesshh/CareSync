package com.caresync.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.caresync.app.data.model.Medication

// Local SQLite table mirroring Firestore collection
@Entity(
    tableName = "medications",
    indices = [
        Index(value = ["patientId"]),
        Index(value = ["status"]),
        Index(value = ["syncStatus"])
    ]
)
data class MedicationEntity(
    @PrimaryKey
    val medicationId: String,
    val patientId: String,
    val name: String,
    val strength: String,
    val instructions: String,
    val quantityRemaining: Double,
    val quantityUnit: String,
    val prescriber: String,
    // Expiration date stored as epoch milliseconds
    val discardAfterMillis: Long?,
    val pillDescription: String,
    val status: String,
    // Timestamp stored in epoch time
    val discontinuedAtMillis: Long?,
    // Local-only flag indicating row's sync status
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    // Timestamp of last local write
    val lastUpdatedLocal: Long = System.currentTimeMillis()
) {
    // Converts local Room row to cloud equivalent
    fun toDomain(): Medication = Medication(
        medicationId = medicationId,
        patientId = patientId,
        name = name,
        strength = strength,
        instructions = instructions,
        quantityRemaining = quantityRemaining,
        quantityUnit = quantityUnit,
        prescriber = prescriber,
        discardAfter = discardAfterMillis.toFirebaseTimestamp(),
        pillDescription = pillDescription,
        status = status,
        discontinuedAt = discontinuedAtMillis.toFirebaseTimestamp()
    )

    companion object {
        // Formats cloud object for local room storage
        fun fromDomain(
            medication: Medication,
            syncStatus: SyncStatus = SyncStatus.SYNCED,
            lastUpdatedLocal: Long = System.currentTimeMillis()
        ): MedicationEntity = MedicationEntity(
            medicationId = medication.medicationId,
            patientId = medication.patientId,
            name = medication.name,
            strength = medication.strength,
            instructions = medication.instructions,
            quantityRemaining = medication.quantityRemaining,
            quantityUnit = medication.quantityUnit,
            prescriber = medication.prescriber,
            discardAfterMillis = medication.discardAfter.toEpochMillis(),
            pillDescription = medication.pillDescription,
            status = medication.status,
            discontinuedAtMillis = medication.discontinuedAt.toEpochMillis(),
            syncStatus = syncStatus,
            lastUpdatedLocal = lastUpdatedLocal
        )
    }
}

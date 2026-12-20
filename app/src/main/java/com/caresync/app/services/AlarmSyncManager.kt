package com.caresync.app.services

import android.content.Context
import android.util.Log
import com.caresync.app.data.OfflineSyncRepository
import com.caresync.app.data.model.Medication
import com.caresync.app.data.model.Schedule
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.caresync.app.data.local.CareSyncDatabase

/**
 * Summary of an [AlarmSyncManager.syncForCurrentUser] run for logging and verification.
 */
data class AlarmSyncResult(
    val scheduledCount: Int = 0,
    val canceledCount: Int = 0,
    val skippedReason: String? = null
)

/**
 * Synchronizes the signed in patient's Firestore medications and schedules into:
 * 1) the local Room offline cache (so AlarmReceiver can reschedule recurring doses offline)
 * 2) Android AlarmManager via [AlarmScheduler] (canceling any alarms that are no longer active).
 */
class AlarmSyncManager(
    context: Context,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val alarmScheduler: AlarmScheduler = AlarmScheduler(context.applicationContext),
    private val alarmStorage: AlarmStorage = AlarmStorage(context.applicationContext),
    private val offlineSyncRepository: OfflineSyncRepository =
        OfflineSyncRepository.getInstance(context.applicationContext),
    private val database: CareSyncDatabase =
        CareSyncDatabase.getInstance(context.applicationContext)
) {
    /**
     * Fetches the current patient's medications and schedules from Firestore, updates Room, registers all upcoming active
     * alarms, and cancels stale alarms from [AlarmStorage].
     *
     * Exits safely with a warning log (never crashes) when unauthenticated or when exact-alarm
     * permission is revoked.
     */
    suspend fun syncForCurrentUser(): AlarmSyncResult = withContext(Dispatchers.IO) {
        val patientId = auth.currentUser?.uid
        if (patientId.isNullOrBlank()) {
            Log.w(TAG, "No authenticated user; skipping medication alarm sync safely.")
            return@withContext AlarmSyncResult(skippedReason = "unauthenticated")
        }

        if (!alarmScheduler.canScheduleExactAlarms()) {
            Log.w(
                TAG,
                "Exact alarm permission not granted for uid=$patientId; skipping alarm sync safely."
            )
            return@withContext AlarmSyncResult(skippedReason = "exact_alarm_permission_revoked")
        }

        val medications: List<Medication>
        val schedules: List<Schedule>

        try {
            val medSnapshot = firestore.collection(COLLECTION_MEDICATIONS)
                .whereEqualTo(FIELD_PATIENT_ID, patientId)
                .get()
                .await()

            medications = medSnapshot.documents.mapNotNull { doc ->
                doc.toObject(Medication::class.java)?.let { med ->
                    if (med.medicationId.isBlank()) med.copy(medicationId = doc.id) else med
                }
            }

            val scheduleSnapshot = firestore.collection(COLLECTION_SCHEDULES)
                .whereEqualTo(FIELD_PATIENT_ID, patientId)
                .get()
                .await()

            schedules = scheduleSnapshot.documents.mapNotNull { doc ->
                doc.toObject(Schedule::class.java)?.let { schedule ->
                    if (schedule.scheduleId.isBlank()) schedule.copy(scheduleId = doc.id) else schedule
                }
            }
        } catch (e: Exception) {
            Log.w(
                TAG,
                "Failed to fetch Firestore schedules for uid=$patientId; keeping existing local alarms.",
                e
            )
            return@withContext AlarmSyncResult(skippedReason = "firestore_error")
        }
        // Keep Room offline cache in sync so AlarmReceiver can reschedule recurring doses offline.
        try {
            offlineSyncRepository.cacheRemoteMedications(medications)
            offlineSyncRepository.cacheRemoteSchedules(schedules)
        } catch (e: Exception) {
            Log.w(
                TAG,
                "Failed to update Room cache during alarm sync; continuing with scheduling.",
                e
            )
        }

        // Overlay local PENDING_SYNC Room rows so offline-created/edited schedules aren't canceled.
        val pendingMedications = try {
            database.medicationDao().getPendingSync()
                .filter { it.patientId == patientId }
                .map { it.toDomain() }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read pending local medications; using remote list.", e)
            emptyList()
        }

        val pendingSchedules = try {
            database.scheduleDao().getPendingSync()
                .filter { it.patientId == patientId }
                .map { it.toDomain() }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read pending local schedules; using remote list.", e)
            emptyList()
        }

        val medicationsById = medications.associateBy { it.medicationId }.toMutableMap()
        pendingMedications.forEach { medicationsById[it.medicationId] = it }

        val schedulesById = schedules.associateBy { it.scheduleId }.toMutableMap()
        pendingSchedules.forEach { schedulesById[it.scheduleId] = it }

        val nowMillis = System.currentTimeMillis()
        val activeScheduleIds = mutableSetOf<String>()
        var scheduledCount = 0

        for (schedule in schedulesById.values) {
            val medication = medicationsById[schedule.medicationId]
            if (medication == null) {
                Log.w(
                    TAG,
                    "Schedule ${schedule.scheduleId} references missing medicationId=${schedule.medicationId}; skipping."
                )
                continue
            }

            val alarmItem = ScheduleAlarmMapper.mapToNextAlarm(
                medication = medication,
                schedule = schedule,
                nowMillis = nowMillis
            )

            if (alarmItem != null) {
                val scheduled = alarmScheduler.schedule(alarmItem)
                if (scheduled) {
                    activeScheduleIds.add(alarmItem.scheduleId)
                    scheduledCount++
                    Log.i(
                        TAG,
                        "Synced alarm: scheduleId=${alarmItem.scheduleId}, " +
                                "medication=${alarmItem.medicationName}, " +
                                "dosage=${alarmItem.dosageText}, " +
                                "triggerAt=${alarmItem.triggerTimeMillis}"
                    )
                } else {
                    Log.w(
                        TAG,
                        "Failed to schedule synced alarm for scheduleId=${alarmItem.scheduleId}."
                    )
                }
            } else {
                Log.d(
                    TAG,
                    "Skipped inactive/expired/unschedulable scheduleId=${schedule.scheduleId} " +
                            "(medication=${medication.name}, status=${medication.status})."
                )
            }
        }

        // Cancel any previously stored alarms whose schedules are no longer active.
        var canceledCount = 0
        for (storedAlarm in alarmStorage.getAll()) {
            if (storedAlarm.scheduleId in activeScheduleIds) continue

            // CARE-99: Preserve active future one-shot snooze alarms unless their schedule
            // was explicitly synced as inactive/discontinued.
            if (AlarmSnoozeHelper.shouldPreserveSnoozeDuringSync(
                    storedScheduleId = storedAlarm.scheduleId,
                    triggerTimeMillis = storedAlarm.triggerTimeMillis,
                    nowMillis = nowMillis,
                    knownScheduleIds = schedulesById.keys,
                    activeScheduleIds = activeScheduleIds
                )
            ) {
                Log.d(
                    TAG,
                    "Preserving active one-shot snooze alarm: scheduleId=${storedAlarm.scheduleId}, " +
                            "triggerAt=${storedAlarm.triggerTimeMillis}"
                )
                continue
            }

            alarmScheduler.cancel(storedAlarm.scheduleId)
            canceledCount++
            Log.i(
                TAG,
                "Canceled stale/inactive alarm: scheduleId=${storedAlarm.scheduleId}, " +
                        "medication=${storedAlarm.medicationName}"
            )
        }

        Log.i(
            TAG,
            "Alarm sync complete for uid=$patientId: scheduled=$scheduledCount, canceled=$canceledCount"
        )

        AlarmSyncResult(
            scheduledCount = scheduledCount,
            canceledCount = canceledCount
        )
    }

    /**
     * Cancels all locally scheduled alarms (useful when a user signs out on a shared device).
     */
    fun cancelAllLocalAlarms(): Int {
        var canceledCount = 0
        for (storedAlarm in alarmStorage.getAll()) {
            alarmScheduler.cancel(storedAlarm.scheduleId)
            canceledCount++
        }
        Log.i(TAG, "Canceled all local alarms: count=$canceledCount")
        return canceledCount
    }

    companion object {
        private const val TAG = "AlarmSyncManager"
        private const val COLLECTION_MEDICATIONS = "medications"
        private const val COLLECTION_SCHEDULES = "schedules"
        private const val FIELD_PATIENT_ID = "patientId"
    }
}
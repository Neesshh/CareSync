package com.caresync.app.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.caresync.app.data.local.CareSyncDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver triggered by Android AlarmManager when a scheduled medication alarm fires.
 * Displays the reminder immediately and reschedules the next recurring dose offline using the
 * local Room cache without requiring Firebase or a network connection.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID) ?: DEFAULT_SCHEDULE_ID
        val medicationName = intent.getStringExtra(EXTRA_MEDICATION_NAME) ?: "Medication"
        val dosageText =
            intent.getStringExtra(EXTRA_DOSAGE_TEXT) ?: "Time to take your scheduled dose."
        val firedTriggerMillis = intent.getLongExtra(EXTRA_TRIGGER_TIME_MILLIS, 0L)

        Log.i(TAG, "Alarm received for scheduleId=$scheduleId, medication=$medicationName")

        // Remove fired one shot alarm from local persistence.
        val appContext = context.applicationContext
        AlarmStorage(appContext).remove(scheduleId)

        val effectiveScheduledMillis =
            if (firedTriggerMillis > 0L) firedTriggerMillis else System.currentTimeMillis()

        // Show notification right away so the patient is alerted without waiting for DB I/O.
        AlarmNotificationHelper.showReminderNotification(
            context = appContext,
            scheduleId = scheduleId,
            medicationName = medicationName,
            dosageText = dosageText,
            scheduledTimeMillis = effectiveScheduledMillis
        )

        // Reschedule the next occurrence offline from Room using goAsync().
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rescheduleNextRecurringDose(
                    context = appContext,
                    scheduleId = scheduleId,
                    firedTriggerMillis = firedTriggerMillis
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error rescheduling recurring alarm for scheduleId=$scheduleId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun rescheduleNextRecurringDose(
        context: Context,
        scheduleId: String,
        firedTriggerMillis: Long
    ) {
        val scheduler = AlarmScheduler(context)
        if (!scheduler.canScheduleExactAlarms()) {
            Log.w(
                TAG,
                "Exact alarm permission revoked; cannot reschedule next dose for scheduleId=$scheduleId."
            )
            return
        }

        val database = CareSyncDatabase.getInstance(context)
        val scheduleEntity = database.scheduleDao().getById(scheduleId)
        if (scheduleEntity == null) {
            Log.d(
                TAG,
                "No Room schedule found for scheduleId=$scheduleId; treating as one-shot alarm."
            )
            return
        }

        val medicationEntity = database.medicationDao().getById(scheduleEntity.medicationId)
        if (medicationEntity == null) {
            Log.w(
                TAG,
                "No Room medication found for medicationId=${scheduleEntity.medicationId}; skipping reschedule."
            )
            return
        }

        // Use maxOf so an alarm delivered a few ms early still advances to the next dose.
        val referenceNowMillis = maxOf(System.currentTimeMillis(), firedTriggerMillis)
        val nextAlarm = ScheduleAlarmMapper.mapToNextAlarm(
            medication = medicationEntity,
            schedule = scheduleEntity,
            nowMillis = referenceNowMillis
        )

        if (nextAlarm == null) {
            Log.i(
                TAG,
                "No further recurring doses to schedule for scheduleId=$scheduleId " +
                        "(medication=${medicationEntity.name}, status=${medicationEntity.status})."
            )
            return
        }

        val rescheduled = scheduler.schedule(nextAlarm)
        if (rescheduled) {
            Log.i(
                TAG,
                "Rescheduled next recurring alarm offline: scheduleId=${nextAlarm.scheduleId}, " +
                        "medication=${nextAlarm.medicationName}, nextTriggerAt=${nextAlarm.triggerTimeMillis}"
            )
        } else {
            Log.w(
                TAG,
                "Failed to reschedule next recurring alarm for scheduleId=${nextAlarm.scheduleId}."
            )
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        private const val DEFAULT_SCHEDULE_ID = "caresync_default_alarm"

        const val EXTRA_SCHEDULE_ID = "com.caresync.app.EXTRA_SCHEDULE_ID"
        const val EXTRA_MEDICATION_NAME = "com.caresync.app.EXTRA_MEDICATION_NAME"
        const val EXTRA_DOSAGE_TEXT = "com.caresync.app.EXTRA_DOSAGE_TEXT"
        const val EXTRA_TRIGGER_TIME_MILLIS = "com.caresync.app.EXTRA_TRIGGER_TIME_MILLIS"
    }
}
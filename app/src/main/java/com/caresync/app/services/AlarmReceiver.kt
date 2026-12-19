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
        val rawScheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID) ?: DEFAULT_SCHEDULE_ID
        val isSnooze = AlarmSnoozeHelper.isSnoozeKey(rawScheduleId)
        val originalScheduleId = AlarmSnoozeHelper.extractOriginalScheduleId(rawScheduleId)
        val medicationName = intent.getStringExtra(EXTRA_MEDICATION_NAME) ?: "Medication"
        val dosageText =
            intent.getStringExtra(EXTRA_DOSAGE_TEXT) ?: "Time to take your scheduled dose."
        val firedTriggerMillis = intent.getLongExtra(EXTRA_TRIGGER_TIME_MILLIS, 0L)
        val originalScheduledMillis = intent.getLongExtra(EXTRA_ORIGINAL_SCHEDULED_TIME_MILLIS, 0L)

        Log.i(
            TAG,
            "Alarm received for key=$rawScheduleId (originalScheduleId=$originalScheduleId, " +
                    "isSnooze=$isSnooze), medication=$medicationName"
        )

        // Remove the fired entry from AlarmStorage (only removes "<id>_snooze" for snoozed alarms,
        // preserving the underlying recurring "<id>" entry).
        val appContext = context.applicationContext
        AlarmStorage(appContext).remove(rawScheduleId)

        val effectiveScheduledMillis = AlarmSnoozeHelper.resolveEffectiveScheduledTimeMillis(
            isSnooze = isSnooze,
            originalScheduledTimeMillis = originalScheduledMillis.takeIf { it > 0L },
            firedTriggerMillis = firedTriggerMillis,
            fallbackNowMillis = System.currentTimeMillis()
        )

        // CARE-99: One-shot snooze alarms must not trigger a duplicate recurring reschedule from Room.
        if (isSnooze) {
            Log.i(
                TAG,
                "Cleared one-shot snooze alarm key=$rawScheduleId; skipping recurring Room reschedule."
            )
            return
        }

        // Reschedule the next occurrence offline from Room using goAsync().
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rescheduleNextRecurringDose(
                    context = appContext,
                    scheduleId = originalScheduleId,
                    firedTriggerMillis = firedTriggerMillis
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error rescheduling recurring alarm for scheduleId=$originalScheduleId", e)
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

        const val EXTRA_ORIGINAL_SCHEDULED_TIME_MILLIS =
            "com.caresync.app.EXTRA_ORIGINAL_SCHEDULED_TIME_MILLIS"
    }
}
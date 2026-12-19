package com.caresync.app.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.caresync.app.MainActivity

/**
 * Manages the CareSync medication reminder notification channel and builds/displays
 * local reminder notifications when an alarm fires.
 */
object AlarmNotificationHelper{
    private const val TAG = "AlarmNotificationHelper"
    const val CHANNEL_ID = "caresync_medication_reminders"
    private const val CHANNEL_NAME = "Medication Reminders"
    private const val CHANNEL_DESCRIPTION = "High-priority local alerts for scheduled CareSync medications."

    const val ACTION_OPEN_REMINDER_ALERT = "com.caresync.app.ACTION_OPEN_REMINDER_ALERT"
    const val EXTRA_OPEN_REMINDER_ALERT = "com.caresync.app.EXTRA_OPEN_REMINDER_ALERT"
    const val EXTRA_SCHEDULE_ID = "com.caresync.app.EXTRA_NOTIFICATION_SCHEDULE_ID"
    const val EXTRA_MEDICATION_NAME = "com.caresync.app.EXTRA_NOTIFICATION_MEDICATION_NAME"
    const val EXTRA_DOSAGE_TEXT = "com.caresync.app.EXTRA_NOTIFICATION_DOSAGE_TEXT"
    const val EXTRA_SCHEDULED_TIME_MILLIS = "com.caresync.app.EXTRA_NOTIFICATION_SCHEDULED_TIME_MILLIS"

    /**
     * Ensures the high-importance notification channel exists on Android 8.0+ (API 26+).
     * safe to call repeatedly. Android ignores creation if the channel already exists.
     */
    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
                enableVibration(true)
            }

            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    /**
     * Posts a visible medication reminder notification with sound, vibration, and deep-link extras
     * to open ReminderAlertScreen across both cold starts and warm starts.
     */
    fun showReminderNotification(
        context: Context,
        scheduleId: String,
        medicationName: String,
        dosageText: String,
        scheduledTimeMillis: Long = System.currentTimeMillis()
    ) {
        ensureNotificationChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasPermission) {
                Log.w(TAG, "POST_NOTIFICATIONS not granted; cannot display alarm for $medicationName.")
                return
            }
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_REMINDER_ALERT
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_REMINDER_ALERT, true)
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_MEDICATION_NAME, medicationName)
            putExtra(EXTRA_DOSAGE_TEXT, dosageText)
            putExtra(EXTRA_SCHEDULED_TIME_MILLIS, scheduledTimeMillis)
        }

        val tapPendingIntent = PendingIntent.getActivity(
            context,
            scheduleId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Time to Take $medicationName")
            .setContentText(dosageText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(dosageText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(scheduleId.hashCode(), notification)
    }

    /** Dismisses an active reminder notification for the given schedule once handled. */
    fun cancelReminderNotification(context: Context, scheduleId: String) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(scheduleId.hashCode())
    }
}
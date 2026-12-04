package com.caresync.app.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * BroadcastReceiver triggered by Android after a device finishes booting.
 * Prunes expired alarm records and re-registers all upcoming medication reminders in AlarmManager
 * so patients do not miss doses after a restart.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }

        Log.i(TAG, "ACTION_BOOT_COMPLETED received. Checking persisted CareSync alarms.")

        val scheduler = AlarmScheduler(context)
        if (!scheduler.canScheduleExactAlarms()) {
            Log.w(
                TAG,
                "Exact alarm permission is not granted on boot; skipping alarm restoration safely."
            )
            return
        }

        val storage = AlarmStorage(context)
        val savedAlarms = storage.getAll()

        if (savedAlarms.isEmpty()) {
            Log.d(TAG, "No persisted alarms found to restore on boot.")
            return
        }

        val now = System.currentTimeMillis()
        var restoredCount = 0
        var prunedCount = 0

        for (item in savedAlarms) {
            if (item.triggerTimeMillis <= now) {
                storage.remove(item.scheduleId)
                prunedCount++
                Log.d(
                    TAG,
                    "Pruned expired alarm on boot: scheduleId=${item.scheduleId}, medication=${item.medicationName}"
                )
            } else {
                val restored = scheduler.schedule(item)
                if (restored) {
                    restoredCount++
                    Log.i(
                        TAG,
                        "Restored alarm on boot: scheduleId=${item.scheduleId}, medication=${item.medicationName}, triggerAt=${item.triggerTimeMillis}"
                    )
                } else {
                    Log.w(
                        TAG,
                        "Failed to restore alarm on boot: scheduleId=${item.scheduleId}, medication=${item.medicationName}"
                    )
                }
            }
        }
        Log.i(TAG, "Boot recovery finished: restored=$restoredCount, pruned=$prunedCount")
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
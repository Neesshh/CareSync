package com.caresync.app.data

import android.content.Context
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.services.AlarmSyncManager
import com.caresync.app.services.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Signs the user out AND wipes everything CareSync saved on this phone (CARE-91),
 * so the next person who signs in on a shared device can't see the last person's data.
 *
 * ORDER MATTERS:
 * 1. Stop background sync first, so it can't upload or write while we wipe
 * 2. Cancel all medication alarms (reads AlarmStorage, so do it before anything is cleared)
 * 3. Clear any reminders still showing in the notification tray (CARE-102, from the CARE-83 review)
 * 4. Wipe the Room offline cache (medications, schedules, dose logs)
 * 5. Forget the "last synced" time
 * 6. Firebase sign out (ALWAYS runs, even if a cleanup step fails)
 *
 * Not wiped on purpose: caregiver patient labels (saved per caregiver ID, see CARE-88).
 */
object SignOutManager {
    private const val TAG = "SignOutManager"

    suspend fun signOut(context: Context) {
        val appContext = context.applicationContext

        // Room can't be cleared on the main (UI) thread, so do the cleanup on a background thread
        withContext(Dispatchers.IO) {
            runStep("cancel sync") { SyncWorker.cancel(appContext) }
            runStep("cancel alarms") { AlarmSyncManager(appContext).cancelAllLocalAlarms() }
            runStep("clear notifications") { NotificationManagerCompat.from(appContext).cancelAll() }
            runStep("clear Room cache") { CareSyncDatabase.getInstance(appContext).clearAllTables() }
            runStep("clear last synced") { SyncWorker.clearLastSynced(appContext) }
        }

        AuthRepository.signOut()
    }

    // Runs one cleanup step. If it fails, log it and keep going, so sign-out is never blocked.
    private inline fun runStep(name: String, step: () -> Unit) {
        try {
            step()
        } catch (e: Exception) {
            Log.w(TAG, "Sign-out cleanup step failed: $name", e)
        }
    }
}
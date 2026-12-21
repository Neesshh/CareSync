package com.caresync.app.services

import android.content.Context
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.data.local.SyncStatus
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

// Classifies upload failures so each type maps cleanly
internal enum class SyncErrorKind {
    TRANSIENT,
    AUTH_BLOCKED,
    PERMANENT
}

// Helper to verify Firestore error codes directly
internal fun classifyFirestoreCode(codeName: String): SyncErrorKind {
    return when (codeName) {
        "UNAVAILABLE",
        "DEADLINE_EXCEEDED",
        "RESOURCE_EXHAUSTED",
        "ABORTED",
        "INTERNAL" -> SyncErrorKind.TRANSIENT

        "UNAUTHENTICATED" -> SyncErrorKind.AUTH_BLOCKED

        "PERMISSION_DENIED",
        "INVALID_ARGUMENT" -> SyncErrorKind.PERMANENT

        else -> SyncErrorKind.PERMANENT
    }
}

// Helper so unit tests can verify error classes without Firestore
internal fun classifySyncError(e: Exception): SyncErrorKind {
    if (e !is FirebaseFirestoreException) {
        return SyncErrorKind.TRANSIENT
    }
    return classifyFirestoreCode(e.code.name)
}

// Background worker that pushes unsynced local Room rows to Firestore once internet returns
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val database = CareSyncDatabase.getInstance(appContext)
    private val firestore = FirebaseFirestore.getInstance()

    // Uploads pending medications, schedules, and dose logs in order
    // Retries only on transient errors up to MAX_RETRY_ATTEMPTS
    override suspend fun doWork(): Result {
        // Signed-out state leaves all local rows as PENDING_SYNC and stops without retrying
        if (FirebaseAuth.getInstance().currentUser == null) {
            return Result.failure()
        }

        var hasTransientFailure = false
        var hasAuthFailure = false
        var hasPermanentFailure = false

        // 1. Push pending medications
        for (entity in database.medicationDao().getPendingSync()) {
            try {
                firestore.collection("medications")
                    .document(entity.medicationId)
                    .set(entity.toDomain(), SetOptions.merge())
                    .await()
                database.medicationDao().updateSyncStatus(entity.medicationId, SyncStatus.SYNCED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                when (classifySyncError(e)) {
                    SyncErrorKind.TRANSIENT -> {
                        database.medicationDao()
                            .updateSyncStatus(entity.medicationId, SyncStatus.PENDING_SYNC)
                        hasTransientFailure = true
                    }

                    SyncErrorKind.AUTH_BLOCKED -> {
                        database.medicationDao()
                            .updateSyncStatus(entity.medicationId, SyncStatus.PENDING_SYNC)
                        hasAuthFailure = true
                    }

                    SyncErrorKind.PERMANENT -> {
                        database.medicationDao()
                            .updateSyncStatus(entity.medicationId, SyncStatus.SYNC_FAILED)
                        hasPermanentFailure = true
                    }
                }
            }
        }

        // 2. Push pending schedules
        for (entity in database.scheduleDao().getPendingSync()) {
            try {
                firestore.collection("schedules")
                    .document(entity.scheduleId)
                    .set(entity.toDomain(), SetOptions.merge())
                    .await()
                database.scheduleDao().updateSyncStatus(entity.scheduleId, SyncStatus.SYNCED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                when (classifySyncError(e)) {
                    SyncErrorKind.TRANSIENT -> {
                        database.scheduleDao()
                            .updateSyncStatus(entity.scheduleId, SyncStatus.PENDING_SYNC)
                        hasTransientFailure = true
                    }

                    SyncErrorKind.AUTH_BLOCKED -> {
                        database.scheduleDao()
                            .updateSyncStatus(entity.scheduleId, SyncStatus.PENDING_SYNC)
                        hasAuthFailure = true
                    }

                    SyncErrorKind.PERMANENT -> {
                        database.scheduleDao()
                            .updateSyncStatus(entity.scheduleId, SyncStatus.SYNC_FAILED)
                        hasPermanentFailure = true
                    }
                }
            }
        }

        // 3. Push pending dose logs
        for (entity in database.doseLogDao().getPendingSync()) {
            try {
                firestore.collection("doseLogs")
                    .document(entity.logId)
                    .set(entity.toDomain(), SetOptions.merge())
                    .await()
                database.doseLogDao().updateSyncStatus(entity.logId, SyncStatus.SYNCED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                when (classifySyncError(e)) {
                    SyncErrorKind.TRANSIENT -> {
                        database.doseLogDao()
                            .updateSyncStatus(entity.logId, SyncStatus.PENDING_SYNC)
                        hasTransientFailure = true
                    }

                    SyncErrorKind.AUTH_BLOCKED -> {
                        database.doseLogDao()
                            .updateSyncStatus(entity.logId, SyncStatus.PENDING_SYNC)
                        hasAuthFailure = true
                    }

                    SyncErrorKind.PERMANENT -> {
                        database.doseLogDao()
                            .updateSyncStatus(entity.logId, SyncStatus.SYNC_FAILED)
                        hasPermanentFailure = true
                    }
                }
            }
        }

        return when {
            hasAuthFailure -> Result.failure()
            hasTransientFailure && runAttemptCount < MAX_RETRY_ATTEMPTS -> Result.retry()
            hasTransientFailure || hasPermanentFailure -> Result.failure()
            else -> {
                recordLastSynced(applicationContext)
                Result.success()
            }
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "caresync_pending_upload"
        private const val PREFS_NAME = "caresync_sync_prefs"
        private const val KEY_LAST_SYNCED_MILLIS = "last_synced_millis"
        private const val MAX_RETRY_ATTEMPTS = 5

        // Queues an immediate upload job that runs as soon as a network connection is available
        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        // Stores the timestamp of the last completed cloud sync for the caregiver dashboard
        fun recordLastSynced(context: Context, timestampMillis: Long = System.currentTimeMillis()) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit {
                    putLong(KEY_LAST_SYNCED_MILLIS, timestampMillis)
                }
        }

        // Returns epoch milliseconds of the last successful sync, or null if never synced
        fun getLastSyncedMillis(context: Context): Long? {
            val stored = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_SYNCED_MILLIS, -1L)
            return if (stored > 0L) stored else null
        }


        // Stops any queued or running upload job (used on sign-out, CARE-91)
        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        // Forgets the last sync time so the next user doesn't see it (used on sign-out, CARE-91)
        fun clearLastSynced(context: Context) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit { remove(KEY_LAST_SYNCED_MILLIS) }
        }
    }
}

package com.caresync.app.data.local
// Tracks whether a local Room db row has been pushed to Firestore.
enum class SyncStatus {
    // Local record matches Firestore, no upload
    SYNCED,

    // Created or updated offline data queued for WorkManager
    PENDING_SYNC,

    // Last upload attempt failed, WorkManager will retry.
    SYNC_FAILED
}

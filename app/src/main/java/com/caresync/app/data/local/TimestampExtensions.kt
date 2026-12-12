package com.caresync.app.data.local

import com.google.firebase.Timestamp
import java.util.Date

// Converts a Firebase timestamp into epoch milliseconds for storage by SQLite
fun Timestamp?.toEpochMillis(): Long? = this?.toDate()?.time

// Converts epoch time to Firebase timestamp when mapping local row to cloud model
fun Long?.toFirebaseTimestamp(): Timestamp? = this?.let { Timestamp(Date(it)) }

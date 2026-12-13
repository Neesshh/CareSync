package com.caresync.app.data.local

import androidx.room.TypeConverter

// Room type converters for string lists and SyncStatus enums
class CareSyncTypeConverters {

    companion object{
        // ASCII unit separator to avoid collisions with commas
        private const val DELIMITER = "\u001f"
    }
    // Converts a list of strings such as ["00:00", "12:00"] into a delimited string for SQLite
    @TypeConverter
    fun fromStringList(values: List<String>?): String {
        if (values.isNullOrEmpty()) {
            return ""
        }
        return values.joinToString(DELIMITER)
    }

    // Restores a stored delimited string back into List<String>
    @TypeConverter
    fun toStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) {
            return emptyList()
        }
        return raw.split(DELIMITER)
    }

    // Stores SyncStatus by enum name so rows are easy to inspect in Database Inspector
    @TypeConverter
    fun fromSyncStatus(status: SyncStatus?): String {
        if (status == null) {
            return SyncStatus.PENDING_SYNC.name
        }
        return status.name
    }

    // Parses a stored status string back into a SyncStatus enum (Defaults to PENDING_SYNC)
    @TypeConverter
    fun toSyncStatus(raw: String?): SyncStatus {
        if (raw.isNullOrBlank()){
            return SyncStatus.PENDING_SYNC
        }
        return try{
            SyncStatus.valueOf(raw)
        } catch (exception: IllegalArgumentException) {
            SyncStatus.PENDING_SYNC
        }
    }
}

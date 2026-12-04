package com.caresync.app.services

import android.content.Context
import android.util.Log
import org.json.JSONException
import org.json.JSONObject

/**
 * Lightweight offline storage for active AlarmItem records using SharedPreferences.
 * Allows BootReceiver to restore upcoming medication alarms after a device reset without
 * needing Firebase or a network connection.
 */

class AlarmStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    // Saves or updates an active [AlarmItem] keyed by its scheduleID
    fun save(item: AlarmItem) {
        val json = JSONObject().apply {
            put(KEY_SCHEDULE_ID, item.scheduleId)
            put(KEY_MEDICATION_NAME, item.medicationName)
            put(KEY_DOSAGE_TEXT, item.dosageText)
            put(KEY_TRIGGER_TIME_MILLIS, item.triggerTimeMillis)
        }.toString()

        prefs.edit().putString(item.scheduleId, json).apply()
        Log.d(
            TAG,
            "Persisted alarm: scheduleId=${item.scheduleId}, triggerAt=${item.triggerTimeMillis}"
        )
    }

    // Removes a stored alarm matching [scheduleId] when canceld, fired or pruned on boot.
    fun remove(scheduleId: String) {
        if (prefs.contains(scheduleId)) {
            prefs.edit().remove(scheduleId).apply()
            Log.d(TAG, "Removed persisted alarm: scheduleId=$scheduleId")
        }
    }

    // Returns all currently perissted AlarmItem records. Skips and cleans up any malformed enrires rather than crashing.

    fun getAll(): List<AlarmItem> {
        val items = mutableListOf<AlarmItem>()

        for ((key, value) in prefs.all) {
            val rawJson = value as? String ?: continue
            try {
                val json = JSONObject(rawJson)
                items.add(
                    AlarmItem(
                        scheduleId = json.getString(KEY_SCHEDULE_ID),
                        medicationName = json.getString(KEY_MEDICATION_NAME),
                        dosageText = json.getString(KEY_DOSAGE_TEXT),
                        triggerTimeMillis = json.getLong(KEY_TRIGGER_TIME_MILLIS)
                    )
                )
            } catch (e: JSONException) {
                Log.w(TAG, "Corrupt alarm entry for key=$key; removing from storage.", e)
                prefs.edit().remove(key).apply()
            }
        }

        return items
    }

    companion object {
        private const val TAG = "AlarmStorage"
        private const val PREFS_NAME = "caresync_scheduled_alarms"
        private const val KEY_SCHEDULE_ID = "scheduleId"
        private const val KEY_MEDICATION_NAME = "medicationName"
        private const val KEY_DOSAGE_TEXT = "dosageText"
        private const val KEY_TRIGGER_TIME_MILLIS = "triggerTimeMillis"
    }
}
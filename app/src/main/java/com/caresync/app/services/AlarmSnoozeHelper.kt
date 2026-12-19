package com.caresync.app.services

/**
 * Pure Kotlin helper for 15 minute medication reminder snooze calculations and keys (CARE-99).
 * Keeps snooze alarms isolated from recurring schedule keys in AlarmStorage while resolving cleanly back
 * to the original scheduleId when the snoozed notification is tapped.
 */
object AlarmSnoozeHelper {
    const val SNOOZE_DURATION_MILLIS: Long = 15L * 60L * 1000L
    const val SNOOZE_KEY_SUFFIX: String = "_snooze"

    /** Returns the trigger timestamp for a snoozed alarm (defaults to now + 15 minutes). */
    fun computeSnoozeTriggerMillis(
        nowMillis: Long,
        snoozeDurationMillis: Long = SNOOZE_DURATION_MILLIS
    ): Long {
        require(snoozeDurationMillis > 0L) { "Snooze duration must be positive." }
        return nowMillis + snoozeDurationMillis
    }

    /**
     * Returns true if a stored snooze alarm should be kept during AlarmSyncManager cleanup:
     * it must be a future snooze whose underlying schedule was not synced as inactive/discontinued.
     */
    fun shouldPreserveSnoozeDuringSync(
        storedScheduleId: String,
        triggerTimeMillis: Long,
        nowMillis: Long,
        knownScheduleIds: Set<String>,
        activeScheduleIds: Set<String>
    ): Boolean {
        if (!isSnoozeKey(storedScheduleId)) return false
        if (triggerTimeMillis <= nowMillis) return false
        val originalId = extractOriginalScheduleId(storedScheduleId)
        val isExplicitlyInactive =
            originalId in knownScheduleIds && originalId !in activeScheduleIds
        return !isExplicitlyInactive
    }

    /**
     * Resolves the scheduled timestamp to display and record on DoseLog.
     * Snoozed alarms preserve the original dose's scheduled time so missed-dose checks and
     * deterministic DoseLog IDs match the real dose rather than the snooze trigger time.
     */
    fun resolveEffectiveScheduledTimeMillis(
        isSnooze: Boolean,
        originalScheduledTimeMillis: Long?,
        firedTriggerMillis: Long,
        fallbackNowMillis: Long
    ): Long = when {
        isSnooze && originalScheduledTimeMillis != null && originalScheduledTimeMillis > 0L ->
            originalScheduledTimeMillis
        firedTriggerMillis > 0L -> firedTriggerMillis
        else -> fallbackNowMillis
    }

    /**
     * Builds a distinct AlarmStorage key ("<scheduleId>_snooze") so scheduling a one-shot
     * snooze does not overwrite the medication's underlying recurring schedule entry.
     */
    fun buildSnoozeKey(scheduleId: String): String {
        val baseId = extractOriginalScheduleId(scheduleId)
        require(baseId.isNotBlank()) { "Schedule ID must not be blank." }
        return "$baseId$SNOOZE_KEY_SUFFIX"
    }

    /** Returns true if the given AlarmStorage/intent key represents a one-shot snooze alarm. */
    fun isSnoozeKey(alarmKey: String): Boolean {
        val trimmed = alarmKey.trim()
        return trimmed.endsWith(SNOOZE_KEY_SUFFIX) && trimmed.length > SNOOZE_KEY_SUFFIX.length
    }

    /** Strips the "_snooze" suffix (if present) to recover the original Firestore/Room scheduleId. */
    fun extractOriginalScheduleId(alarmKey: String): String {
        var current = alarmKey.trim()
        while (current.endsWith(SNOOZE_KEY_SUFFIX) && current.length > SNOOZE_KEY_SUFFIX.length) {
            current = current.removeSuffix(SNOOZE_KEY_SUFFIX)
        }
        return current
    }
}
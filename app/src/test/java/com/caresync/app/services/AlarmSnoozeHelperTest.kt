package com.caresync.app.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSnoozeHelperTest {

    @Test
    fun computeSnoozeTriggerMillis_addsFifteenMinutesByDefault() {
        val now = 1_700_000_000_000L
        val expected = now + 15L * 60L * 1000L

        assertEquals(expected, AlarmSnoozeHelper.computeSnoozeTriggerMillis(now))
    }

    @Test
    fun computeSnoozeTriggerMillis_supportsCustomDuration() {
        val now = 1_700_000_000_000L
        val fiveMinutes = 5L * 60L * 1000L

        assertEquals(
            now + fiveMinutes,
            AlarmSnoozeHelper.computeSnoozeTriggerMillis(now, fiveMinutes)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun computeSnoozeTriggerMillis_rejectsNonPositiveDuration() {
        AlarmSnoozeHelper.computeSnoozeTriggerMillis(1_700_000_000_000L, 0L)
    }

    @Test
    fun buildSnoozeKey_appendsSnoozeSuffix() {
        assertEquals(
            "test_sched_aspirin_snooze",
            AlarmSnoozeHelper.buildSnoozeKey("test_sched_aspirin")
        )
    }

    @Test
    fun buildSnoozeKey_doesNotDoubleAppendWhenAlreadySnoozed() {
        assertEquals(
            "test_sched_aspirin_snooze",
            AlarmSnoozeHelper.buildSnoozeKey("test_sched_aspirin_snooze")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildSnoozeKey_rejectsBlankScheduleId() {
        AlarmSnoozeHelper.buildSnoozeKey("   ")
    }

    @Test
    fun isSnoozeKey_identifiesSnoozeAndRegularKeys() {
        assertTrue(AlarmSnoozeHelper.isSnoozeKey("sched_123_snooze"))
        assertFalse(AlarmSnoozeHelper.isSnoozeKey("sched_123"))
        assertFalse(AlarmSnoozeHelper.isSnoozeKey(""))
        assertFalse(AlarmSnoozeHelper.isSnoozeKey("_snooze"))
    }

    @Test
    fun extractOriginalScheduleId_stripsSnoozeSuffix() {
        assertEquals(
            "test_sched_aspirin",
            AlarmSnoozeHelper.extractOriginalScheduleId("test_sched_aspirin_snooze")
        )
    }

    @Test
    fun extractOriginalScheduleId_returnsUnchangedWhenNotSnoozed() {
        assertEquals(
            "test_sched_aspirin",
            AlarmSnoozeHelper.extractOriginalScheduleId("test_sched_aspirin")
        )
    }

    @Test
    fun extractOriginalScheduleId_handlesRepeatedSnoozeSuffixes() {
        assertEquals(
            "test_sched_aspirin",
            AlarmSnoozeHelper.extractOriginalScheduleId("test_sched_aspirin_snooze_snooze")
        )
    }

    @Test
    fun shouldPreserveSnoozeDuringSync_preservesFutureSnoozeForActiveSchedule() {
        val now = 1_700_000_000_000L
        assertTrue(
            AlarmSnoozeHelper.shouldPreserveSnoozeDuringSync(
                storedScheduleId = "sched_1_snooze",
                triggerTimeMillis = now + 60_000L,
                nowMillis = now,
                knownScheduleIds = setOf("sched_1"),
                activeScheduleIds = setOf("sched_1")
            )
        )
    }

    @Test
    fun shouldPreserveSnoozeDuringSync_cancelsSnoozeForDiscontinuedSchedule() {
        val now = 1_700_000_000_000L
        assertFalse(
            AlarmSnoozeHelper.shouldPreserveSnoozeDuringSync(
                storedScheduleId = "sched_1_snooze",
                triggerTimeMillis = now + 60_000L,
                nowMillis = now,
                knownScheduleIds = setOf("sched_1"),
                activeScheduleIds = emptySet()
            )
        )
    }

    @Test
    fun shouldPreserveSnoozeDuringSync_cancelsExpiredOrNonSnoozeAlarms() {
        val now = 1_700_000_000_000L
        assertFalse(
            AlarmSnoozeHelper.shouldPreserveSnoozeDuringSync(
                storedScheduleId = "sched_1_snooze",
                triggerTimeMillis = now - 1_000L,
                nowMillis = now,
                knownScheduleIds = setOf("sched_1"),
                activeScheduleIds = setOf("sched_1")
            )
        )
        assertFalse(
            AlarmSnoozeHelper.shouldPreserveSnoozeDuringSync(
                storedScheduleId = "sched_1",
                triggerTimeMillis = now + 60_000L,
                nowMillis = now,
                knownScheduleIds = setOf("sched_1"),
                activeScheduleIds = emptySet()
            )
        )
    }

    @Test
    fun resolveEffectiveScheduledTimeMillis_preservesOriginalTimeForSnooze() {
        val originalScheduled = 1_700_000_000_000L
        val snoozeTrigger = originalScheduled + AlarmSnoozeHelper.SNOOZE_DURATION_MILLIS
        val now = snoozeTrigger + 500L

        assertEquals(
            originalScheduled,
            AlarmSnoozeHelper.resolveEffectiveScheduledTimeMillis(
                isSnooze = true,
                originalScheduledTimeMillis = originalScheduled,
                firedTriggerMillis = snoozeTrigger,
                fallbackNowMillis = now
            )
        )
    }

    @Test
    fun resolveEffectiveScheduledTimeMillis_usesFiredTriggerForNonSnoozeOrMissingOriginal() {
        val originalScheduled = 1_700_000_000_000L
        val firedTrigger = originalScheduled + AlarmSnoozeHelper.SNOOZE_DURATION_MILLIS
        val now = firedTrigger + 500L

        assertEquals(
            firedTrigger,
            AlarmSnoozeHelper.resolveEffectiveScheduledTimeMillis(
                isSnooze = false,
                originalScheduledTimeMillis = originalScheduled,
                firedTriggerMillis = firedTrigger,
                fallbackNowMillis = now
            )
        )
        assertEquals(
            firedTrigger,
            AlarmSnoozeHelper.resolveEffectiveScheduledTimeMillis(
                isSnooze = true,
                originalScheduledTimeMillis = null,
                firedTriggerMillis = firedTrigger,
                fallbackNowMillis = now
            )
        )
    }
}


package com.caresync.app.services

import com.caresync.app.data.model.Medication
import com.caresync.app.data.model.Schedule
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import com.caresync.app.data.local.MedicationEntity
import com.caresync.app.data.local.ScheduleEntity

class ScheduleAlarmMapperTest {

    private val testZone: ZoneId = ZoneId.of("America/New_York")

    private fun epochMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0
    ): Long {
        return ZonedDateTime.of(year, month, day, hour, minute, second, 0, testZone)
            .toInstant()
            .toEpochMilli()
    }

    private fun timestampAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int
    ): Timestamp {
        val instant = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, testZone).toInstant()
        return Timestamp(instant.epochSecond, instant.nano)
    }

    private fun sampleMedication(
        status: String = "active",
        discontinuedAt: Timestamp? = null,
        strength: String = "81 mg",
        instructions: String = "Take one tablet by mouth"
    ): Medication {
        return Medication(
            medicationId = "med_aspirin",
            patientId = "patient_01",
            name = "Low Dose Aspirin",
            strength = strength,
            instructions = instructions,
            quantityRemaining = 30.0,
            quantityUnit = "tablet",
            status = status,
            discontinuedAt = discontinuedAt
        )
    }

    private fun sampleSchedule(
        times: List<String> = listOf("08:00"),
        daysOfWeek: List<String> = emptyList(),
        effectiveFrom: Timestamp? = null,
        effectiveUntil: Timestamp? = null
    ): Schedule {
        return Schedule(
            scheduleId = "sched_aspirin_daily",
            medicationId = "med_aspirin",
            patientId = "patient_01",
            doseAmount = 1.0,
            doseUnit = "tablet",
            times = times,
            daysOfWeek = daysOfWeek,
            effectiveFrom = effectiveFrom,
            effectiveUntil = effectiveUntil
        )
    }

    @Test
    fun mapToNextAlarm_upcomingSingleDoseToday_mapsFieldsAndTodayTrigger() {
        val now = epochMillis(2026, 12, 14, 7, 15) // Mon Dec 14, 7:15 AM
        val expected = epochMillis(2026, 12, 14, 8, 0) // Mon Dec 14, 8:00 AM

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("08:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals("sched_aspirin_daily", result!!.scheduleId)
        assertEquals("Low Dose Aspirin", result.medicationName)
        assertEquals("81 mg · Take one tablet by mouth", result.dosageText)
        assertEquals(expected, result.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_betweenTwoDailyDoses_picksSecondDoseEvenIfUnsorted() {
        val now = epochMillis(2026, 12, 14, 10, 30) // Mon Dec 14, 10:30 AM
        val expected = epochMillis(2026, 12, 14, 20, 0) // Mon Dec 14, 8:00 PM

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("20:00", "08:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals(expected, result!!.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_afterLastDoseOfDay_rollsOverToNextMorning() {
        val now = epochMillis(2026, 12, 14, 21, 0) // Mon Dec 14, 9:00 PM
        val expected = epochMillis(2026, 12, 15, 8, 0) // Tue Dec 15, 8:00 AM

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("08:00", "20:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals(expected, result!!.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_exactCurrentTimeMatch_advancesToNextUpcomingDose() {
        val now = epochMillis(2026, 12, 14, 8, 0, 0) // Exactly 8:00:00 AM
        val expected = epochMillis(2026, 12, 14, 20, 0) // Advances to 8:00 PM

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("08:00", "20:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals(expected, result!!.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_discontinuedOrInactiveMedication_returnsNull() {
        val now = epochMillis(2026, 12, 14, 7, 0)

        val discontinuedByStatus = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(status = "discontinued"),
            schedule = sampleSchedule(times = listOf("08:00")),
            nowMillis = now,
            zoneId = testZone
        )

        val discontinuedByTimestamp = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(
                status = "active",
                discontinuedAt = timestampAt(2026, 12, 10, 12, 0)
            ),
            schedule = sampleSchedule(times = listOf("08:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNull(discontinuedByStatus)
        assertNull(discontinuedByTimestamp)
    }

    @Test
    fun mapToNextAlarm_expiredScheduleEffectiveUntil_returnsNull() {
        val now = epochMillis(2026, 12, 14, 9, 0) // Past 8:00 AM today
        val endsTonight = timestampAt(2026, 12, 14, 23, 59) // Tomorrow 8:00 AM is past effectiveUntil

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(
                times = listOf("08:00"),
                effectiveUntil = endsTonight
            ),
            nowMillis = now,
            zoneId = testZone
        )

        assertNull(result)
    }

    @Test
    fun mapToNextAlarm_emptyOrMalformedTimes_handlesSafelyWithoutCrashing() {
        val now = epochMillis(2026, 12, 14, 7, 0)

        val emptyResult = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = emptyList()),
            nowMillis = now,
            zoneId = testZone
        )

        val malformedOnlyResult = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("", "25:99", "24:00", "morning")),
            nowMillis = now,
            zoneId = testZone
        )

        val mixedResult = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(times = listOf("invalid", "14:30")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNull(emptyResult)
        assertNull(malformedOnlyResult)
        assertNotNull(mixedResult)
        assertEquals(epochMillis(2026, 12, 14, 14, 30), mixedResult!!.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_specificDaysOfWeek_skipsNonScheduledDays() {
        val now = epochMillis(2026, 12, 14, 9, 0) // Mon Dec 14, 9:00 AM (missed Mon 8:00 AM)
        val expected = epochMillis(2026, 12, 16, 8, 0) // Wed Dec 16, 8:00 AM

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(),
            schedule = sampleSchedule(
                times = listOf("08:00"),
                daysOfWeek = listOf("MON", "WED", "FRI")
            ),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals(expected, result!!.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_blankInstructions_fallsBackToDoseAmountAndUnit() {
        val now = epochMillis(2026, 12, 14, 7, 0)

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = sampleMedication(strength = "10 mg", instructions = ""),
            schedule = sampleSchedule(times = listOf("08:00")),
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals("10 mg · Take 1 tablet", result!!.dosageText)
    }
    @Test
    fun mapToNextAlarm_roomEntities_mapsActivePairAndRollsOverToNextDose() {
        val now = epochMillis(2026, 12, 14, 8, 0, 0) // Right as 08:00 fires
        val expected = epochMillis(2026, 12, 14, 20, 0) // Advances to 20:00

        val medicationEntity = MedicationEntity(
            medicationId = "med_aspirin",
            patientId = "patient_01",
            name = "Low Dose Aspirin",
            strength = "81 mg",
            instructions = "Take one tablet by mouth",
            quantityRemaining = 30.0,
            quantityUnit = "tablet",
            prescriber = "Dr. Smith",
            discardAfterMillis = null,
            pillDescription = "Small round orange tablet",
            status = "active",
            discontinuedAtMillis = null
        )

        val scheduleEntity = ScheduleEntity(
            scheduleId = "sched_aspirin_daily",
            medicationId = "med_aspirin",
            patientId = "patient_01",
            doseAmount = 1.0,
            doseUnit = "tablet",
            times = listOf("08:00", "20:00"),
            daysOfWeek = emptyList(),
            effectiveFromMillis = null,
            effectiveUntilMillis = null
        )

        val result = ScheduleAlarmMapper.mapToNextAlarm(
            medication = medicationEntity,
            schedule = scheduleEntity,
            nowMillis = now,
            zoneId = testZone
        )

        assertNotNull(result)
        assertEquals("sched_aspirin_daily", result!!.scheduleId)
        assertEquals("Low Dose Aspirin", result.medicationName)
        assertEquals("81 mg · Take one tablet by mouth", result.dosageText)
        assertEquals(expected, result.triggerTimeMillis)
    }

    @Test
    fun mapToNextAlarm_roomEntitiesDiscontinuedOrExpired_returnsNull() {
        val now = epochMillis(2026, 12, 14, 9, 0)

        val discontinuedMed = MedicationEntity(
            medicationId = "med_aspirin",
            patientId = "patient_01",
            name = "Low Dose Aspirin",
            strength = "81 mg",
            instructions = "",
            quantityRemaining = 30.0,
            quantityUnit = "tablet",
            prescriber = "",
            discardAfterMillis = null,
            pillDescription = "",
            status = "discontinued",
            discontinuedAtMillis = epochMillis(2026, 12, 13, 12, 0)
        )

        val activeSchedule = ScheduleEntity(
            scheduleId = "sched_aspirin_daily",
            medicationId = "med_aspirin",
            patientId = "patient_01",
            doseAmount = 1.0,
            doseUnit = "tablet",
            times = listOf("08:00", "20:00"),
            daysOfWeek = emptyList(),
            effectiveFromMillis = null,
            effectiveUntilMillis = null
        )

        val expiredSchedule = activeSchedule.copy(
            effectiveUntilMillis = epochMillis(2026, 12, 14, 8, 30)
        )

        val activeMed = discontinuedMed.copy(
            status = "active",
            discontinuedAtMillis = null
        )

        assertNull(
            ScheduleAlarmMapper.mapToNextAlarm(discontinuedMed, activeSchedule, now, testZone)
        )
        assertNull(
            ScheduleAlarmMapper.mapToNextAlarm(activeMed, expiredSchedule, now, testZone)
        )
    }
}
package com.caresync.app.services

import com.caresync.app.data.model.Medication
import com.caresync.app.data.model.Schedule
import com.google.firebase.Timestamp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import com.caresync.app.data.local.MedicationEntity
import com.caresync.app.data.local.ScheduleEntity

/**
 * Pure Kotlin mapper and next-dose calculator that converts Firestore models or Room entities
 * into a local [AlarmItem].
 *
 * Kept free of Android framework/Log calls so JVM unit tests run fast and deterministically
 * across local machines and CI runners.
 */
object ScheduleAlarmMapper {

    private const val ACTIVE_STATUS = "active"
    private const val DEFAULT_DOSAGE_TEXT = "Time to take your scheduled dose."

    private val TIME_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT),
        DateTimeFormatter.ofPattern("H:mm:ss").withResolverStyle(ResolverStyle.STRICT)
    )

    /**
     * Maps an active Firestore [medication] and [schedule] pair to the next upcoming [AlarmItem].
     *
     * Returns null if the medication is discontinued/inactive, the schedule has expired,
     * required identifiers are blank, or no valid dose times exist.
     */
    fun mapToNextAlarm(
        medication: Medication,
        schedule: Schedule,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AlarmItem? {
        val cleanScheduleId = schedule.scheduleId.trim()
        val cleanMedName = medication.name.trim()

        if (cleanScheduleId.isEmpty() || cleanMedName.isEmpty()) {
            return null
        }

        // Guard against accidentally pairing a schedule with a different medication.
        if (
            medication.medicationId.isNotBlank() &&
            schedule.medicationId.isNotBlank() &&
            medication.medicationId != schedule.medicationId
        ) {
            return null
        }

        if (!isMedicationActive(medication.status, medication.discontinuedAt != null)) {
            return null
        }

        val nextTriggerMillis = calculateNextTriggerMillis(
            times = schedule.times,
            daysOfWeek = schedule.daysOfWeek,
            effectiveFrom = schedule.effectiveFrom,
            effectiveUntil = schedule.effectiveUntil,
            nowMillis = nowMillis,
            zoneId = zoneId
        ) ?: return null

        return AlarmItem(
            scheduleId = cleanScheduleId,
            medicationName = cleanMedName,
            dosageText = formatDosageText(medication, schedule),
            triggerTimeMillis = nextTriggerMillis
        )
    }

    /**
     * Room entity overload so [AlarmReceiver] can reschedule recurring doses directly from the
     * local SQLite cache offline without converting back to Firestore models.
     */
    fun mapToNextAlarm(
        medication: MedicationEntity,
        schedule: ScheduleEntity,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AlarmItem? {
        val cleanScheduleId = schedule.scheduleId.trim()
        val cleanMedName = medication.name.trim()

        if (cleanScheduleId.isEmpty() || cleanMedName.isEmpty()) {
            return null
        }

        if (
            medication.medicationId.isNotBlank() &&
            schedule.medicationId.isNotBlank() &&
            medication.medicationId != schedule.medicationId
        ) {
            return null
        }

        if (!isMedicationActive(medication.status, medication.discontinuedAtMillis != null)) {
            return null
        }

        val nextTriggerMillis = calculateNextTriggerMillisInternal(
            times = schedule.times,
            daysOfWeek = schedule.daysOfWeek,
            effectiveStart = schedule.effectiveFromMillis?.toZonedDateTime(zoneId),
            effectiveEnd = schedule.effectiveUntilMillis?.toZonedDateTime(zoneId),
            nowMillis = nowMillis,
            zoneId = zoneId
        ) ?: return null

        return AlarmItem(
            scheduleId = cleanScheduleId,
            medicationName = cleanMedName,
            dosageText = formatDosageText(medication, schedule),
            triggerTimeMillis = nextTriggerMillis
        )
    }

    // Calculates the next future trigger timestamp in epoch milliseconds for the given dose times.

    fun calculateNextTriggerMillis(
        times: List<String>,
        daysOfWeek: List<String> = emptyList(),
        effectiveFrom: Timestamp? = null,
        effectiveUntil: Timestamp? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        return calculateNextTriggerMillisInternal(
            times = times,
            daysOfWeek = daysOfWeek,
            effectiveStart = effectiveFrom?.toZonedDateTime(zoneId),
            effectiveEnd = effectiveUntil?.toZonedDateTime(zoneId),
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    fun formatDosageText(medication: Medication, schedule: Schedule): String {
        return formatDosageTextInternal(
            strength = medication.strength,
            instructions = medication.instructions,
            quantityUnit = medication.quantityUnit,
            doseAmount = schedule.doseAmount,
            doseUnit = schedule.doseUnit
        )
    }

    fun formatDosageText(medication: MedicationEntity, schedule: ScheduleEntity): String {
        return formatDosageTextInternal(
            strength = medication.strength,
            instructions = medication.instructions,
            quantityUnit = medication.quantityUnit,
            doseAmount = schedule.doseAmount,
            doseUnit = schedule.doseUnit
        )
    }

    private fun calculateNextTriggerMillisInternal(
        times: List<String>,
        daysOfWeek: List<String>,
        effectiveStart: ZonedDateTime?,
        effectiveEnd: ZonedDateTime?,
        nowMillis: Long,
        zoneId: ZoneId
    ): Long? {
        val validTimes = times
            .mapNotNull(::parseDoseTime)
            .distinct()
            .sorted()

        if (validTimes.isEmpty()) {
            return null
        }

        // Empty daysOfWeek means daily; non-empty with zero valid day names returns null safely.
        val allowedDays: Set<DayOfWeek>? = if (daysOfWeek.isEmpty()) {
            null
        } else {
            daysOfWeek.mapNotNull(::parseDayOfWeek).toSet().ifEmpty { return null }
        }

        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)

        if (effectiveEnd != null && !effectiveEnd.isAfter(now)) {
            return null
        }

        val startDate = if (effectiveStart != null && effectiveStart.toLocalDate().isAfter(now.toLocalDate())) {
            effectiveStart.toLocalDate()
        } else {
            now.toLocalDate()
        }

        // Scan up to 7 days ahead (0 through 7 covers today through the same weekday next week).
        for (dayOffset in 0L..7L) {
            val candidateDate = startDate.plusDays(dayOffset)
            if (allowedDays != null && candidateDate.dayOfWeek !in allowedDays) {
                continue
            }

            for (time in validTimes) {
                val candidate = ZonedDateTime.of(candidateDate, time, zoneId)

                // Must be strictly in the future and on or after effectiveFrom.
                if (!candidate.isAfter(now)) {
                    continue
                }
                if (effectiveStart != null && candidate.isBefore(effectiveStart)) {
                    continue
                }

                // Candidates are checked in chronological order; once past effectiveUntil, stop.
                if (effectiveEnd != null && candidate.isAfter(effectiveEnd)) {
                    return null
                }

                return candidate.toInstant().toEpochMilli()
            }
        }

        return null
    }

    /**
     * Formats user facing dosage text shown on the reminder notification.
     * Prefers medication strength + instructions (example: "81 mg · Take one tablet by mouth"),
     * falling back to schedule doseAmount + doseUnit when instructions are blank.
     */
    private fun formatDosageTextInternal(
        strength: String,
        instructions: String,
        quantityUnit: String,
        doseAmount: Double,
        doseUnit: String
    ): String {
        val cleanStrength = strength.trim()
        val cleanInstructions = instructions.trim()

        val detail = if (cleanInstructions.isNotEmpty()) {
            cleanInstructions
        } else {
            buildFallbackDoseInstruction(quantityUnit, doseAmount, doseUnit)
        }

        return when {
            cleanStrength.isNotEmpty() && detail.isNotEmpty() -> "$cleanStrength · $detail"
            detail.isNotEmpty() -> detail
            cleanStrength.isNotEmpty() -> cleanStrength
            else -> DEFAULT_DOSAGE_TEXT
        }
    }

    private fun isMedicationActive(status: String, hasDiscontinuedTimestamp: Boolean): Boolean {
        return status.trim().equals(ACTIVE_STATUS, ignoreCase = true) && !hasDiscontinuedTimestamp
    }

    private fun buildFallbackDoseInstruction(
        quantityUnit: String,
        doseAmount: Double,
        doseUnit: String
    ): String {
        val unit = doseUnit.trim().ifEmpty { quantityUnit.trim() }
        if (doseAmount <= 0.0) {
            return ""
        }
        val formattedAmount = formatDoseAmount(doseAmount)
        return if (unit.isNotEmpty()) {
            "Take $formattedAmount $unit"
        } else {
            "Take $formattedAmount"
        }
    }

    private fun formatDoseAmount(amount: Double): String {
        return if (amount == amount.toLong().toDouble()) {
            amount.toLong().toString()
        } else {
            amount.toBigDecimal().stripTrailingZeros().toPlainString()
        }
    }

    private fun parseDoseTime(raw: String): LocalTime? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        for (formatter in TIME_FORMATTERS) {
            try {
                return LocalTime.parse(trimmed, formatter)
            } catch (_: DateTimeParseException) {
                // Try the next supported time format.
            }
        }
        return null
    }

    private fun parseDayOfWeek(raw: String): DayOfWeek? {
        return when (raw.trim().uppercase(Locale.US)) {
            "MON", "MONDAY" -> DayOfWeek.MONDAY
            "TUE", "TUES", "TUESDAY" -> DayOfWeek.TUESDAY
            "WED", "WEDNESDAY" -> DayOfWeek.WEDNESDAY
            "THU", "THUR", "THURS", "THURSDAY" -> DayOfWeek.THURSDAY
            "FRI", "FRIDAY" -> DayOfWeek.FRIDAY
            "SAT", "SATURDAY" -> DayOfWeek.SATURDAY
            "SUN", "SUNDAY" -> DayOfWeek.SUNDAY
            else -> null
        }
    }

    private fun Timestamp.toZonedDateTime(zoneId: ZoneId): ZonedDateTime {
        return Instant.ofEpochSecond(seconds, nanoseconds.toLong()).atZone(zoneId)
    }

    private fun Long.toZonedDateTime(zoneId: ZoneId): ZonedDateTime {
        return Instant.ofEpochMilli(this).atZone(zoneId)
    }
}
package com.example.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Repeat cadence encoded in the exact 6-segment format:
 * 00:00:00:00:00:00 -> seconds : minutes : hours : days : months : years (SS:MM:HH:DD:MM:YY)
 */
data class RepeatInterval(
    val seconds: Int = 0,
    val minutes: Int = 0,
    val hours: Int = 0,
    val days: Int = 0,
    val months: Int = 0,
    val years: Int = 0
) {
    fun clamped(): RepeatInterval = copy(
        seconds = seconds.coerceIn(0, 99),
        minutes = minutes.coerceIn(0, 99),
        hours = hours.coerceIn(0, 99),
        days = days.coerceIn(0, 99),
        months = months.coerceIn(0, 99),
        years = years.coerceIn(0, 99)
    )

    fun isNonZero(): Boolean =
        seconds > 0 || minutes > 0 || hours > 0 || days > 0 || months > 0 || years > 0

    fun formatCode(): String = String.format(
        Locale.US,
        "%02d:%02d:%02d:%02d:%02d:%02d",
        seconds.coerceIn(0, 99),
        minutes.coerceIn(0, 99),
        hours.coerceIn(0, 99),
        days.coerceIn(0, 99),
        months.coerceIn(0, 99),
        years.coerceIn(0, 99)
    )

    fun humanSummary(): String {
        if (!isNonZero()) return "No repeat configured"
        val parts = buildList {
            if (years > 0) add("$years ${if (years == 1) "yr" else "yrs"}")
            if (months > 0) add("$months ${if (months == 1) "mo" else "mos"}")
            if (days > 0) add("$days ${if (days == 1) "day" else "days"}")
            if (hours > 0) add("$hours ${if (hours == 1) "hr" else "hrs"}")
            if (minutes > 0) add("$minutes ${if (minutes == 1) "min" else "mins"}")
            if (seconds > 0) add("$seconds ${if (seconds == 1) "sec" else "secs"}")
        }
        return "Every ${parts.joinToString(", ")}"
    }

    /**
     * Advances [fromEpochMillis] by one repeat interval using Calendar arithmetic (API 24+ safe).
     * If [ensureAfterMillis] is provided and the single step is still <= [ensureAfterMillis],
     * keeps stepping forward up to a safe cap, then anchors from [ensureAfterMillis] if needed.
     */
    fun computeNextOccurrence(
        fromEpochMillis: Long,
        ensureAfterMillis: Long? = null
    ): Long {
        if (!isNonZero()) return fromEpochMillis

        fun addStep(cal: Calendar) {
            if (years > 0) cal.add(Calendar.YEAR, years)
            if (months > 0) cal.add(Calendar.MONTH, months)
            if (days > 0) cal.add(Calendar.DAY_OF_MONTH, days)
            if (hours > 0) cal.add(Calendar.HOUR_OF_DAY, hours)
            if (minutes > 0) cal.add(Calendar.MINUTE, minutes)
            if (seconds > 0) cal.add(Calendar.SECOND, seconds)
        }

        val cal = Calendar.getInstance().apply { timeInMillis = fromEpochMillis }
        addStep(cal)

        if (ensureAfterMillis != null && cal.timeInMillis <= ensureAfterMillis) {
            var steps = 0
            while (cal.timeInMillis <= ensureAfterMillis && steps < 2500) {
                addStep(cal)
                steps++
            }
            if (cal.timeInMillis <= ensureAfterMillis) {
                cal.timeInMillis = ensureAfterMillis
                addStep(cal)
            }
        }
        return cal.timeInMillis
    }

    fun computeNextOccurrences(startMillis: Long, count: Int = 3): List<Long> {
        if (!isNonZero() || count <= 0) return emptyList()
        val result = ArrayList<Long>(count)
        var cursor = startMillis
        repeat(count) {
            cursor = computeNextOccurrence(cursor)
            result.add(cursor)
        }
        return result
    }

    companion object {
        fun parse(code: String): RepeatInterval? {
            val parts = code.trim().split(":")
            if (parts.size != 6) return null
            val nums = parts.map { it.toIntOrNull() ?: return null }
            return RepeatInterval(
                seconds = nums[0].coerceIn(0, 99),
                minutes = nums[1].coerceIn(0, 99),
                hours = nums[2].coerceIn(0, 99),
                days = nums[3].coerceIn(0, 99),
                months = nums[4].coerceIn(0, 99),
                years = nums[5].coerceIn(0, 99)
            )
        }
    }
}

data class ScheduleDateTimeParts(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..31
    val hour24: Int, // 0..23
    val minute: Int, // 0..59
    val second: Int  // 0..59
) {
    fun toEpochMillis(): Long {
        val maxDay = daysInMonth(year, month)
        val safeDay = day.coerceIn(1, maxDay)
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, safeDay)
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, second.coerceIn(0, 59))
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun clampedDay(): ScheduleDateTimeParts {
        val maxDay = daysInMonth(year, month)
        return if (day > maxDay) copy(day = maxDay) else this
    }

    companion object {
        fun fromEpochMillis(epochMillis: Long): ScheduleDateTimeParts {
            val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
            return ScheduleDateTimeParts(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH),
                hour24 = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                second = cal.get(Calendar.SECOND)
            )
        }

        fun daysInMonth(year: Int, month1To12: Int): Int {
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, (month1To12 - 1).coerceIn(0, 11))
                set(Calendar.DAY_OF_MONTH, 1)
            }
            return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
    }
}

object ScheduleTimeFormatter {
    fun formatFullDateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("EEE, MMM d, yyyy • h:mm:ss a", Locale.getDefault())
        return sdf.format(Date(epochMillis))
    }

    fun formatCompactDateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy • h:mm:ss a", Locale.getDefault())
        return sdf.format(Date(epochMillis))
    }

    fun formatCountdown(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = targetMillis - nowMillis
        if (diff <= 0L) return "Due now"

        val totalSeconds = diff / 1000L
        val days = totalSeconds / 86400L
        val hours = (totalSeconds % 86400L) / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return when {
            days > 0 -> String.format(Locale.US, "in %dd %02dh %02dm", days, hours, minutes)
            hours > 0 -> String.format(Locale.US, "in %02dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0 -> String.format(Locale.US, "in %02dm %02ds", minutes, seconds)
            else -> String.format(Locale.US, "in %02ds", seconds)
        }
    }
}

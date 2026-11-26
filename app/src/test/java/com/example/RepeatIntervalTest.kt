package com.example

import com.example.model.RepeatInterval
import com.example.model.ScheduleDateTimeParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RepeatIntervalTest {

    @Test
    fun formatAndParse_sixSegments_roundTripsAccurately() {
        val interval = RepeatInterval(
            seconds = 5,
            minutes = 15,
            hours = 2,
            days = 1,
            months = 3,
            years = 1
        )
        val formatted = interval.formatCode()
        assertEquals("05:15:02:01:03:01", formatted)

        val parsed = RepeatInterval.parse(formatted)
        assertNotNull(parsed)
        assertEquals(interval, parsed)
    }

    @Test
    fun parse_invalidFormat_returnsNull() {
        assertNull(RepeatInterval.parse("00:00:00:00"))
        assertNull(RepeatInterval.parse("aa:00:00:00:00:00"))
    }

    @Test
    fun zeroInterval_isNotNonZero() {
        assertFalse(RepeatInterval().isNonZero())
        assertTrue(RepeatInterval(seconds = 1).isNonZero())
    }

    @Test
    fun computeNextOccurrence_advancesAcrossAllSixUnits() {
        val base = ScheduleDateTimeParts(
            year = 2026,
            month = 11,
            day = 23,
            hour24 = 10,
            minute = 30,
            second = 15
        ).toEpochMillis()

        val interval = RepeatInterval(
            seconds = 30,
            minutes = 15,
            hours = 2,
            days = 1,
            months = 1,
            years = 1
        )
        val next = interval.computeNextOccurrence(base)
        val nextParts = ScheduleDateTimeParts.fromEpochMillis(next)

        assertEquals(2027, nextParts.year)
        assertEquals(12, nextParts.month)
        assertEquals(24, nextParts.day)
        assertEquals(12, nextParts.hour24)
        assertEquals(45, nextParts.minute)
        assertEquals(45, nextParts.second)
    }

    @Test
    fun scheduleDateTimeParts_clampsLeapYearFebruaryDays() {
        val nonLeap = ScheduleDateTimeParts(year = 2026, month = 2, day = 31, hour24 = 9, minute = 0, second = 0).clampedDay()
        assertEquals(28, nonLeap.day)

        val leap = ScheduleDateTimeParts(year = 2028, month = 2, day = 31, hour24 = 9, minute = 0, second = 0).clampedDay()
        assertEquals(29, leap.day)
    }
}

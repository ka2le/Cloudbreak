package dev.kalle.discgolfdrizzle

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class HourlyDayLabelTest {
    private val day = LocalDate.of(2026, 11, 25)
    private fun buckets(date: LocalDate, startHour: Int = 0) =
        date.atTime(startHour, 0).atZone(weatherZone).toEpochSecond().let {start ->
            hourlyBuckets(emptyList(), start, date.plusDays(2).atStartOfDay(weatherZone).toEpochSecond())
        }

    @Test fun partialFirstDayKeepsItsLabelWhenMidnightIsOutsideTheForecast() {
        val hours = buckets(day, 10)
        assertEquals(HourlyDayLabel(day, 0), hourlyDayLabel(hours, 0, 113))
        assertEquals(HourlyDayLabel(day, 0), hourlyDayLabel(hours, 8 * 113 + 56, 113))
    }

    @Test fun nextMidnightPushesTheOldLabelAndTakesOverInBothDirections() {
        val hours = buckets(day)
        assertEquals(HourlyDayLabel(day, 0), hourlyDayLabel(hours, 23 * 113, 113))
        assertEquals(HourlyDayLabel(day, -56), hourlyDayLabel(hours, 23 * 113 + 56, 113))
        assertEquals(HourlyDayLabel(day.plusDays(1), 0), hourlyDayLabel(hours, 24 * 113, 113))
        assertEquals(HourlyDayLabel(day.plusDays(1), 0), hourlyDayLabel(hours, 31 * 113, 113))
        assertEquals(HourlyDayLabel(day, 0), hourlyDayLabel(hours, 12 * 113, 113))
    }

    @Test fun handoffUsesActualLocalMidnightAcross23And25HourDays() {
        for ((date, length) in listOf(LocalDate.of(2026, 3, 29) to 23, LocalDate.of(2026, 10, 25) to 25)) {
            val hours = buckets(date)
            assertEquals(date, hourlyDayLabel(hours, (length - 1) * 113, 113)?.day)
            assertEquals(date.plusDays(1), hourlyDayLabel(hours, length * 113, 113)?.day)
        }
    }

    @Test fun yearBoundaryAndEndOfForecastRemainCorrect() {
        val date = LocalDate.of(2026, 12, 31)
        val hours = buckets(date, 23)
        assertEquals(date, hourlyDayLabel(hours, 0, 113)?.day)
        assertEquals(LocalDate.of(2027, 1, 1), hourlyDayLabel(hours, 113, 113)?.day)
        assertEquals(HourlyDayLabel(LocalDate.of(2027, 1, 1), 0), hourlyDayLabel(hours, hours.lastIndex * 113, 113))
        assertNull(hourlyDayLabel(emptyList(), 0, 113))
    }
}

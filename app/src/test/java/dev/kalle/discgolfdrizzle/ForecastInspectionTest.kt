package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ForecastInspectionTest {
    private val date = LocalDate.of(2026, 12, 23)
    private val start = date.atStartOfDay(weatherZone).toEpochSecond()
    private val hours = (0..24).map {
        Hour(start + it * 3600, 0.0, 80.0, 0.0, 0.0, 5.0, 3.0, 8.0, 0.0, 0, true)
    }

    @Test fun precipitationIsFromThisBarsCoveredIntervalsNotTheNoonIconOrNextDay() {
        val wet = hours.toMutableList()
        wet[0] = wet[0].copy(snowCm = 0.3, amount = 3.0) // previous day
        wet[1] = wet[1].copy(rain = 2.4, amount = 2.4)
        wet[12] = wet[12].copy(weatherCode = 71)
        wet[23] = wet[23].copy(amount = null, probability = null)
        wet[24] = wet[24].copy(snowCm = 0.2, amount = 2.0)
        val end = wet.last().end
        val day = dailyBuckets(wet, date, end).single()
        assertTrue(day.partial)
        assertEquals(23.0 / 24, day.amountCoverage, 1e-8)
        assertEquals(PrecipitationType.SNOW, day.weatherType.precipitation)
        assertEquals(PrecipitationType.RAIN, day.amountType(wet, end - 3600))
        assertEquals(PrecipitationType.MIXED, day.amountType(wet, end))
        val hourly = hourlyBuckets(wet, start, end)
        assertEquals(PrecipitationType.RAIN, hourly.first().amountType(wet, end))
        assertEquals(PrecipitationType.SNOW, hourly.last().amountType(wet, end))
        assertNull(hourly[22].amountType(wet, end))
        assertNull(hourly[22].amount)
    }

    @Test fun dateJumpKeepsLocalHourClampsPartialLastDayAndRespectsDst() {
        fun jump(target: LocalDate, hour: Int, limit: Int = 25): Long {
            val prior = target.minusDays(1).atTime(hour, 0).atZone(weatherZone).toEpochSecond()
            val through = target.atStartOfDay(weatherZone).toEpochSecond() + limit * 3600
            return hourOnDate(dailyBuckets(emptyList(), target, through).first(), prior, through)
        }
        assertEquals(start + 9 * 3600, jump(date, 9))
        assertEquals(start + 13 * 3600, jump(date, 17, 14))
        assertEquals("03:00", timeLabel(jump(LocalDate.of(2026, 3, 29), 2)))
        assertEquals("09:00", timeLabel(jump(LocalDate.of(2026, 10, 25), 9)))
    }

    @Test fun resizePreservesAnchorAndKeepsPreviouslyVisibleColumnOnScreen() {
        assertEquals(210, resizedOffset(2.1f, 100, 260, null))
        assertEquals(210, resizedOffset(2.1f, 100, 260, 3))
        assertEquals(340, resizedOffset(2.1f, 100, 260, 5))
        assertEquals(200, resizedOffset(2.1f, 100, 260, 2))
    }

    @Test fun aPartialColumnCannotShowOnlyTheDigitsAfterASignOrDecimalPoint() {
        // 120 px column, 63 px still visible at the left edge in the original failure.
        assertEquals(197f, labelCenter(180f, 120, 40f, 177, 624))
        assertNull(labelCenter(180f, 120, 80f, 177, 624))
        assertEquals(776f, labelCenter(780f, 120, 50f, 177, 624))
        assertNull(labelCenter(780f, 120, 90f, 177, 624))
        // 14:43 sunset aligned with the last column boundary, 24 px from the edge.
        assertEquals(594f, labelCenter(600f, 120, 60f, 0, 624))
        for (viewport in listOf(544, 624)) for (offset in 0..119) {
            for (index in 0..6) for (width in listOf(22f, 40f, 70f, 84f, 112f)) {
                val center = index * 120 + 60f
                val x = labelCenter(center, 120, width, offset, viewport)
                val start = maxOf(index * 120, offset)
                val end = minOf(index * 120 + 120, offset + viewport)
                if (end - start < width) assertNull(x) else {
                    assertTrue(x!! - width / 2 >= start && x + width / 2 <= end)
                    if (center - width / 2 >= start && center + width / 2 <= end) assertEquals(center, x)
                }
            }
        }
    }

    @Test fun tapRevealsOnlyTheClippedPartOfAColumn() {
        assertEquals(120, revealColumn(177, 120, 624, 1))
        assertEquals(177, revealColumn(177, 120, 624, 2))
        assertEquals(216, revealColumn(177, 120, 624, 6))
        assertEquals(0, revealColumn(0, 120, 624, 0))
    }

    @Test fun fractionalColdReadingsSurvivePartialRangeAndUnitlessCallout() {
        val data = hours.filterIndexed { i, _ -> i != 4 }.map {
            if (it.end == start + 16 * 3600) it.copy(temperature = -0.2) else it
        }
        val layout = DailyForecastSettings().notificationLayout()
        val item = layout.slots[2]!!
        val settings = DailyForecastSettings(layout = layout.set(2, item.copy(units=false, part=item.part.copy(weather=false))))
        val text = dailyForecastText(Forecast(start, data, "fixture"), settings, date, start)
        assertEquals("-0.2–5°C*", text.temperatureRange)
        assertEquals("-0.2", text.slotValues[2]?.compact)
        assertEquals("0", temperatureText(-0.0))
        assertEquals("<0", temperatureText(-0.01))
        assertEquals("-1", temperatureText(-0.5))
        assertEquals("—", temperatureText(null))
        try {
            AppLanguage.restore("sv")
            assertEquals("-0,2", temperatureText(-0.2))
        } finally { AppLanguage.restore("en") }
    }

    @Test fun sameNameHeaderUsesCountyOnlyUntilRenamed() {
        val book = LocationBook.initial()
            .add(PlaceResult(Point("Stockholm", 59.33, 18.06), "Stockholms län, Sverige"))
            .add(PlaceResult(Point("Stockholm", 56.11, 15.18), "Blekinge län, Sverige"))
        assertEquals("Blekinge län", book.headerDetail())
        assertEquals("Stockholms län", book.select(book.places[1].id).headerDetail())
        assertNull(book.rename(book.selectedId, "Station A13").headerDetail())
        assertNull(book.select("initial").headerDetail())
    }
}

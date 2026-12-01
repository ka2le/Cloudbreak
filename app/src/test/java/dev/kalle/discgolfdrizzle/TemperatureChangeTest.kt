package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import org.json.JSONObject

class TemperatureChangeTest {
    @Test fun actualProviderDstResponseNeedsExtraHistoryDay() {
        fun parse(name: String): Forecast {
            val body = javaClass.getResource("/fixtures/$name")!!.readText()
            val json = JSONObject(body)
            // Temperature-only live capture; parser permits absent unrelated fields but validates units.
            json.getJSONObject("hourly_units").put("precipitation", "mm").put("precipitation_probability", "%")
                .put("wind_speed_10m", "m/s").put("wind_gusts_10m", "m/s").put("snowfall", "cm")
            return ForecastParser.parse(json.toString(), 0)
        }
        val monday = LocalDate.of(2026, 10, 26)
        val short = parse("open-meteo-temperature-dst-one-day.json")
        val complete = parse("open-meteo-temperature-dst.json")
        assertTrue(dailyTemperatureChange(short, monday).isNotEmpty()) // Midnight no longer affects 08–16.
        val early = listOf(DayPart("First", 0, TemperatureMode.AT_TIME), DayPart("Last", 240, TemperatureMode.AT_TIME))
        assertEquals("", dailyTemperatureChange(short, monday, early))
        assertTrue(dailyTemperatureChange(complete, monday).isNotEmpty())
        val midnight = monday.minusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        assertFalse(short.hours.any { it.end == midnight })
        assertTrue(complete.hours.any { it.end == midnight && it.temperature != null })
    }
    private val day = LocalDate.of(2026, 10, 25)
    private fun hours(date: LocalDate, temperature: Double): List<Hour> {
        val start = date.atStartOfDay(weatherZone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        return generateSequence(start) { it + 3600 }.takeWhile { it < end }.map {
            Hour(it, null, null, null, null, temperature, null, null, null)
        }.toList()
    }
    private fun forecast(today: Double, yesterday: Double, date: LocalDate = day) =
        Forecast(0, hours(date, today) + hours(date.minusDays(1), yesterday), "fixture")

    @Test fun signsRoundingAndNoNegativeZero() {
        assertEquals("+3°C", dailyTemperatureChange(forecast(10.6, 8.0), day))
        assertEquals("−3°C", dailyTemperatureChange(forecast(8.0, 10.6), day))
        assertEquals("±0°C", dailyTemperatureChange(forecast(7.8, 8.0), day))
        assertEquals("±0°C", dailyTemperatureChange(forecast(8.0, 8.0), day))
        assertEquals("±0°C", dailyTemperatureChange(forecast(8.2, 8.0), day))
    }
    @Test fun incompleteDaysNeverProduceAComparison() {
        val full = forecast(10.0, 8.0)
        assertEquals("", dailyTemperatureChange(null, day))
        assertEquals("+2°C", dailyTemperatureChange(full.copy(hours = full.hours.dropLast(1)), day))
        assertEquals("+2°C", dailyTemperatureChange(full.copy(hours = full.hours.drop(1)), day))
        assertEquals("", dailyTemperatureChange(full.copy(hours = full.hours.mapIndexed { i, h ->
            if (i == 12) h.copy(temperature = null) else h
        }), day))
    }
    @Test fun calendarDayMeansHandleBothDstChangesAndExcludeNextMidnight() {
        for (date in listOf(day, LocalDate.of(2026, 3, 29))) {
            val full = forecast(9.0, 6.0, date)
            val boundary = hours(date.plusDays(1), 100.0).first()
            assertEquals("+3°C", dailyTemperatureChange(full.copy(hours = full.hours + boundary), date))
        }
    }
    @Test fun comparesMeansRatherThanHighsAndKeepsExistingText() {
        val full = forecast(10.0, 8.0)
        val changed = full.copy(hours = full.hours.mapIndexed { i, h -> if (i == 0) h.copy(temperature = 20.0) else h })
        val text = dailyForecastText(changed, DailyForecastSettings(), day, 0)
        assertEquals("+2°C", text.temperatureChange)
        assertEquals("— mm · —% · 10–20°C · +2°C", text.body)
        assertTrue(text.details.contains("not station observations"))
    }

    @Test fun followsEarliestAndLatestCalloutsRegardlessOfPosition() {
        val full = forecast(8.0, 8.0)
        val changed = full.copy(hours = full.hours.map { h ->
            val local = java.time.Instant.ofEpochSecond(h.end).atZone(weatherZone)
            if (local.toLocalDate() == day && local.hour !in 8..16) h.copy(temperature = 20.0) else h
        })
        assertEquals("±0°C", dailyTemperatureChange(changed, day))
        val periods = listOf(DayPart("Last", 1200, TemperatureMode.AT_TIME), DayPart("First", 360, TemperatureMode.AT_TIME), DayPart("Middle", 720, TemperatureMode.AT_TIME))
        assertEquals(dailyTemperatureChange(changed, day, periods), dailyTemperatureChange(changed, day, periods.reversed()))
        assertNotEquals("±0°C", dailyTemperatureChange(changed, day, periods))
    }

    @Test fun intermediateHoursCountAndFractionalBoundariesInterpolate() {
        val full = forecast(8.0, 8.0)
        val noon = forecastTimeOn(day, 720)
        val changed = full.copy(hours = full.hours.map { if (it.end == noon) it.copy(temperature = 24.0) else it })
        assertEquals("+2°C", dailyTemperatureChange(changed, day))
        val periods = listOf(DayPart("First", 510, TemperatureMode.AT_TIME), DayPart("Last", 930, TemperatureMode.AT_TIME))
        assertEquals("+2°C", dailyTemperatureChange(forecast(10.0, 8.0), day, periods))
    }

    @Test fun centreRangeRetainsOvernightLowOutsideComparisonSpan() {
        val full = forecast(8.0, 8.0)
        val cold = full.copy(hours = full.hours.map { if (it.end == forecastTimeOn(day, 0)) it.copy(temperature = -5.0) else it })
        val text = dailyForecastText(cold, DailyForecastSettings(), day, 0)
        assertEquals("±0°C", text.temperatureChange)
        assertEquals("-5–8°C", text.temperatureRange)
        assertTrue(text.details.contains("08:00–16:00"))
    }
}


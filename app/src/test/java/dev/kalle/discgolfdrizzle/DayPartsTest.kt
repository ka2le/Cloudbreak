package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DayPartsTest {
    private val day = LocalDate.of(2026, 10, 25)
    private fun forecast(date: LocalDate = day): Forecast {
        val start = date.atStartOfDay(weatherZone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        val hours = generateSequence(start) { it + 3600 }.takeWhile { it <= end }.map {
            val hour = java.time.Instant.ofEpochSecond(it).atZone(weatherZone).hour
            Hour(it, 0.0, 80.0, 0.0, 0.0, hour.toDouble(), 3.0, 8.0, 0.0, 0, true)
        }.toList()
        return Forecast(start, hours, "fixture")
    }
    private fun wetAt(forecast: Forecast, hour: Int, rain: Double? = 1.0, snow: Double? = 0.0, amount: Double? = 1.0) = forecast.copy(
        hours = forecast.hours.map { if (it.end == day.atTime(hour, 0).atZone(weatherZone).toEpochSecond())
            it.copy(amount = amount, rain = rain, snowCm = snow) else it })

    @Test fun defaultsGiveMorningLowNoonAverageAndAfternoonPointWithMmPercentBelow() {
        val text = dailyForecastText(forecast(), DailyForecastSettings(), day, 0)
        assertEquals(listOf("6°C ☀️", "12°C ☀️", "16°C ☀️"), text.titlePieces.single().cells)
        assertEquals("0.0 mm · 80% · 0–23°C · —", text.body)
        assertFalse(text.title.contains("08:00")); assertFalse(text.title.contains("12:00"))
        assertEquals(ForecastRow.TEXT, DailyForecastSettings().row(ForecastDatum.PRECIPITATION))
        assertEquals(ForecastRow.TEXT, DailyForecastSettings().row(ForecastDatum.RAIN_RISK))
    }
    @Test fun rainBetweenSelectedTimesMustAppearWithoutChangingTemperature() {
        val values = dayPartValues(wetAt(forecast(), 15), DailyForecastSettings(), day)
        assertEquals("16°C 🌧️", values[2].text)
        assertTrue(values[2].detail.contains("14:30"))
        assertEquals(1, values.count { it.text.contains("🌧️") })
    }
    @Test fun probabilityAloneNeverCreatesARainIcon() {
        assertTrue(dayPartValues(forecast(), DailyForecastSettings(), day).none { it.text.contains("🌧️") || it.text.contains("☂️") })
    }
    @Test fun rainGuaranteeUsesRemainingVisibleIconWhenNearestIconIsHidden() {
        val settings = DailyForecastSettings().let { it.copy(periods = it.periods.mapIndexed { i, p -> if (i == 2) p.copy(weather = false) else p }) }
        val values = dayPartValues(wetAt(forecast(), 15), settings, day)
        assertTrue(values[1].text.contains("🌧️")); assertEquals("16°C", values[2].text)
    }
    @Test fun snowAndUnknownPrecipitationPhaseAreNotSilentlyLiquidRain() {
        assertTrue(dayPartValues(wetAt(forecast(), 15, rain = 0.0, snow = 0.5), DailyForecastSettings(), day)[2].text.contains("🌨️"))
        assertTrue(dayPartValues(wetAt(forecast(), 15, rain = null, snow = null), DailyForecastSettings(), day)[2].text.contains("☂️"))
    }
    @Test fun missingAmountsAndTemperatureStayUnknownOrMarkedPartial() {
        val original = forecast()
        val missing = original.copy(hours = original.hours.map { h ->
            if (h.end == day.atTime(8, 0).atZone(weatherZone).toEpochSecond()) h.copy(temperature = null, amount = null) else h
        })
        val values = dayPartValues(missing, DailyForecastSettings(), day)
        assertTrue(values[0].text.contains('*'))
        val point = DailyForecastSettings().let { it.copy(periods = it.periods.map { p -> p.copy(mode = TemperatureMode.AT_TIME) }) }
        assertTrue(dayPartValues(missing, point, day)[0].text.startsWith("—°C"))
        assertTrue(dayPartValues(null, point, day).all { it.text.startsWith("—°C") && !it.text.contains("☀️") })
    }
    @Test fun halfHourPointInterpolatesOnlyAdjacentValidTemperatureSamples() {
        val settings = DailyForecastSettings().let { it.copy(periods = it.periods.map { p -> p.copy(minute = 8 * 60 + 30, mode = TemperatureMode.AT_TIME) }) }
        assertTrue(dayPartValues(forecast(), settings, day)[0].text.startsWith("9°C"))
        val missing = forecast().let { it.copy(hours = it.hours.filterNot { h -> h.end == day.atTime(9, 0).atZone(weatherZone).toEpochSecond() }) }
        assertTrue(dayPartValues(missing, settings, day)[0].text.startsWith("—°C"))
    }
    @Test fun coverageAndPointOnlyModeAreExplicitChoices() {
        val night = wetAt(forecast(), 23)
        assertTrue(dayPartValues(night, DailyForecastSettings(), day).none { it.text.contains("🌧️") })
        assertTrue(dayPartValues(night, DailyForecastSettings(rainStart = 0, rainEnd = 1440), day)[2].text.contains("🌧️"))
        assertTrue(dayPartValues(wetAt(forecast(), 15), DailyForecastSettings(catchRain = false), day).none { it.text.contains("🌧️") })
        assertTrue(dailyForecastText(forecast(), DailyForecastSettings(rainStart = 390, rainEnd = 1230), day, 0).details.contains("06:30–20:30"))
    }
    @Test fun rowsAndOrderingCanChangeWithoutLosingDailyAmountOrChance() {
        val settings = DailyForecastSettings().place(ForecastDatum.RAIN_RISK, ForecastRow.TITLE)
            .place(ForecastDatum.WIND, ForecastRow.TEXT).move(ForecastDatum.WIND, -1)
        val text = dailyForecastText(forecast(), settings, day, 0)
        assertTrue(text.title.contains("80%")); assertFalse(text.body.contains('%'))
        assertEquals("3.0 · gust 8.0 m/s · 0.0 mm · 0–23°C", text.body)
        val moved = settings.place(ForecastDatum.PERIODS, ForecastRow.TEXT)
        assertEquals(3, dailyForecastText(forecast(), moved, day, 0).bodyPieces.find { it.datum == ForecastDatum.PERIODS }!!.cells.size)
    }
    @Test fun allConfigurationRoundTripsAndOldOptInAndTimeArePreserved() {
        val custom = DailyForecastSettings(enabled = true, minuteOfDay = 375, rainStart = 0, rainEnd = 1440)
            .place(ForecastDatum.LOCATION, ForecastRow.TITLE).move(ForecastDatum.LOCATION, -1)
            .let { it.copy(periods = it.periods.reversed().map { p -> p.copy(mode = TemperatureMode.RANGE, radius = 180) }) }
        assertEquals(custom, DailyForecastSettings.decode(custom.encode()))
        val old = DailyForecastSettings.decode("""{"version":2,"enabled":true,"minute":375,"data":"TEMPERATURE,WEATHER,PRECIPITATION,RAIN_RISK"}""")
        assertTrue(old.enabled); assertEquals(375, old.minuteOfDay); assertTrue(ForecastDatum.PERIODS in old.data)
        assertTrue(ForecastDatum.PRECIPITATION in old.data && ForecastDatum.RAIN_RISK in old.data)
        val selected = custom.copy(data = setOf(ForecastDatum.WIND))
        assertEquals(selected, selected.place(ForecastDatum.WIND, null))
    }
    @Test fun reorderingColumnsKeepsEachOwnTimeAndCalculationAndRainEvidence() {
        val settings = DailyForecastSettings().let { it.copy(periods = it.periods.reversed()) }
        val text = dailyForecastText(wetAt(forecast(), 15), settings, day, 0)
        assertEquals(listOf("16°C 🌧️", "12°C ☀️", "6°C ☀️"), text.titlePieces.single().cells)
        val boundary = forecast().let { f -> f.copy(hours = f.hours.map { h ->
            if (h.end == day.atTime(10, 0).atZone(weatherZone).toEpochSecond()) h.copy(weatherCode = 61) else h
        }) }
        assertTrue(dayPartValues(boundary, DailyForecastSettings(), day)[0].text.contains("🌧️"))
        assertTrue(dayPartValues(boundary, settings, day)[2].text.contains("🌧️"))
    }
    @Test fun springAndAutumnWindowsUseRealHourlyInstants() {
        for (date in listOf(LocalDate.of(2026, 3, 29), day)) {
            val values = dayPartValues(forecast(date), DailyForecastSettings(rainStart = 0, rainEnd = 1440), date)
            assertEquals("6°C ☀️", values[0].text)
            assertFalse(values.any { it.text.contains('*') })
        }
    }
    @Test fun selectedTimesInsideDstGapAndOverlapUseOneRealTargetAndValidNeighbours() {
        val settings = DailyForecastSettings().let { it.copy(periods = it.periods.map { p -> p.copy(minute = 150, mode = TemperatureMode.AT_TIME) }) }
        val spring = LocalDate.of(2026, 3, 29)
        assertTrue(dayPartValues(forecast(spring), settings, spring)[0].text.startsWith("4°C"))
        assertTrue(dayPartValues(forecast(spring), settings, spring)[0].detail.contains("actual 03:30"))
        assertTrue(dayPartValues(forecast(), settings, day)[0].text.startsWith("2°C"))
    }
}


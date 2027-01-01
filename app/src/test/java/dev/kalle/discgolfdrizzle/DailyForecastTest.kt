package dev.kalle.discgolfdrizzle

import android.app.job.JobScheduler
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DailyForecastTest {
    private fun legacy() = DailyForecastSettings(data = setOf(ForecastDatum.TEMPERATURE, ForecastDatum.WEATHER, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK))
    private val day = LocalDate.of(2026, 10, 24)
    private fun at(text: String) = Instant.parse(text).epochSecond
    private fun series(date: LocalDate = day): List<Hour> {
        val start = date.atStartOfDay(weatherZone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        return generateSequence(start) { it + 3600 }.takeWhile { it <= end }.mapIndexed { i, t ->
            Hour(t, 0.5, if (i % 2 == 0) 70.0 else 30.0, 0.5, 0.0, i.toDouble(), 4.0, 8.0, 0.0, 3, true)
        }.toList()
    }
    @Test fun settingsRoundTripAndUnknownFieldsSurviveVersionChanges() {
        val settings = DailyForecastSettings(true, 1439, setOf(ForecastDatum.RAIN_RISK, ForecastDatum.WIND))
        assertEquals(settings, DailyForecastSettings.decode(settings.encode()))
        assertEquals(setOf(ForecastDatum.WIND), DailyForecastSettings.decode("""{"enabled":true,"minute":0,"data":"FUTURE,WIND"}""").data)
        for (body in listOf(null, "broken", """{"enabled":true,"minute":1600,"data":"WIND"}""", """{"enabled":true,"minute":10,"data":"FUTURE"}""")) {
            assertEquals(DailyForecastSettings(), DailyForecastSettings.decode(body))
        }
    }
    @Test fun keepAtLeastOneSelectedValue() {
        val settings = DailyForecastSettings(data = setOf(ForecastDatum.RAIN_RISK))
        assertEquals(settings, settings.toggle(ForecastDatum.RAIN_RISK))
        assertEquals(setOf(ForecastDatum.WIND), settings.toggle(ForecastDatum.WIND).toggle(ForecastDatum.RAIN_RISK).data)
    }
    @Test fun nextTimeIsStrictlyFutureAtMidnightAndExactBoundary() {
        assertEquals(at("2026-10-24T05:00:00Z"), nextForecastTime(at("2026-10-24T04:59:59Z"), 420))
        assertEquals(at("2026-10-25T06:00:00Z"), nextForecastTime(at("2026-10-24T05:00:00Z"), 420))
        assertEquals(at("2026-10-24T22:00:00Z"), nextForecastTime(at("2026-10-24T21:59:00Z"), 0))
    }
    @Test fun dailyClockFollowsBothDstTransitionsRatherThanAdding24Hours() {
        assertEquals(23 * 3600L, forecastTimeOn(LocalDate.of(2026, 3, 29), 420) - forecastTimeOn(LocalDate.of(2026, 3, 28), 420))
        assertEquals(25 * 3600L, forecastTimeOn(LocalDate.of(2026, 10, 25), 420) - forecastTimeOn(day, 420))
        assertEquals(at("2026-03-29T01:30:00Z"), forecastTimeOn(LocalDate.of(2026, 3, 29), 150))
        // An ambiguous 02:30 fires once, at its first occurrence, then tomorrow.
        assertEquals(at("2026-10-25T00:30:00Z"), forecastTimeOn(LocalDate.of(2026, 10, 25), 150))
        assertEquals(at("2026-10-26T01:30:00Z"), nextForecastTime(at("2026-10-25T01:00:00Z"), 150))
    }
    @Test fun missedDeliveryIsBoundedBySixHoursAndCalendarDate() {
        val due = at("2026-10-24T05:00:00Z")
        assertFalse(forecastDeliveryDue(due, due - 1))
        assertTrue(forecastDeliveryDue(due, due))
        assertTrue(forecastDeliveryDue(due, due + 6 * 3600))
        assertFalse(forecastDeliveryDue(due, due + 6 * 3600 + 1))
        val late = at("2026-10-24T21:30:00Z")
        assertFalse(forecastDeliveryDue(late, late + 1800))
    }

    @Test fun rejectedDailyJobRecoversOnceWhileNextAlarmIsAlreadyTomorrow() {
        val due = forecastTimeOn(day, 420)
        val tomorrow = nextForecastTime(due, 420)
        val attempts = mutableListOf<Pair<Long, Boolean>>()
        fun sync(alarm: Long, rejected: Long, now: Long, acceptRegular: Boolean): Long =
            rejectedForecastDue(alarm, rejected, now, { false }) { occurrence ->
                scheduleWithFallback(true) { expedited ->
                    attempts.add(occurrence to expedited)
                    if (acceptRegular && !expedited) JobScheduler.RESULT_SUCCESS else JobScheduler.RESULT_FAILURE
                } == JobScheduler.RESULT_SUCCESS
            }
        val first = sync(due, 0, due, false)
        assertEquals(due, first)
        val again = sync(tomorrow, first, due + 300, false)
        assertEquals(due, again)
        val accepted = sync(tomorrow, again, due + 600, true)
        assertEquals(0L, accepted)
        assertEquals(0L, sync(tomorrow, accepted, due + 900, true))
        assertEquals(List(3) { listOf(due to true, due to false) }.flatten(), attempts)
    }

    @Test fun expiredOrDeliveredRejectionsAreDiscardedWithoutBlockingNextDay() {
        val due = forecastTimeOn(day, 420)
        val tomorrow = nextForecastTime(due, 420)
        val noJob: (Long) -> Boolean = { error("Unexpected delivery") }
        assertEquals(0L, rejectedForecastDue(tomorrow, due, due + 6 * 3600 + 1, { false }, noJob))
        assertEquals(0L, rejectedForecastDue(tomorrow, due, due + 1, { it == due }, noJob))
        assertEquals(tomorrow, rejectedForecastDue(tomorrow, due, tomorrow, { false }, { false }))
    }
    @Test fun dailySummaryKeepsMaximumHourlyChanceAndAmountDistinct() {
        val text = dailyForecastText(Forecast(0, series(), "test"), legacy(), day, 0)
        assertEquals("0–23°C · ☁️ · 12.0 mm · 70% · —", text.summary)
        assertTrue(text.details.contains("highest hourly precipitation chance"))
        assertTrue(text.details.contains("Open-Meteo"))
        assertFalse(text.summary.contains('*'))
    }
    @Test fun missingDataNeverBecomesZeroOrDryAndPartialValuesAreMarked() {
        val settings = DailyForecastSettings(data = setOf(ForecastDatum.TEMPERATURE, ForecastDatum.PRECIPITATION, ForecastDatum.RAIN_RISK, ForecastDatum.WIND))
        val text = dailyForecastText(null, settings, day, 0)
        assertEquals("—°C · — mm · —% · — · gust — m/s · —", text.summary)
        assertTrue(text.details.contains("Forecast unavailable"))
        val partial = series().filterIndexed { i, _ -> i != 3 }
        val known = dailyForecastText(Forecast(0, partial, "test"), settings, day, 0)
        assertEquals("0–23°C* · 11.5 mm* · 70%* · 4.0* · gust 8.0* m/s · —", known.summary)
        assertTrue(known.details.contains("* Partial day"))
    }
    @Test fun deselectedDataIsAbsentAndWindGustUnitsRemainVisible() {
        val text = dailyForecastText(Forecast(0, series(), "test"), DailyForecastSettings(data = setOf(ForecastDatum.WIND)), day, 0)
        assertEquals("4.0 · gust 8.0 m/s · 0–23°C · —", text.summary)
        assertFalse(text.slotValues.filterNotNull().any { it.text.contains('%') })
        assertFalse(text.slotValues.filterNotNull().any { it.text.contains(" mm") })
    }
    @Test fun sourceAgeAndPhoneFixArePreservedWithoutClaimingLiveLocation() {
        val now = day.atTime(7, 0).atZone(weatherZone).toEpochSecond()
        val text = dailyForecastText(Forecast(now - 4 * 3600, series(), "test"), legacy(), day, now, now - 2 * 86400)
        assertTrue(text.summary.startsWith("Saved · "))
        assertTrue(text.details.contains("Phone fix · Thu 22 Oct"))
        assertTrue(text.details.contains("Open-Meteo · Sat 24 Oct 03:00"))
    }
    @Test fun dstDaysUseActual23And25PrecipitationIntervals() {
        for ((date, amount) in listOf(LocalDate.of(2026, 3, 29) to "11.5", LocalDate.of(2026, 10, 25) to "12.5")) {
            val text = dailyForecastText(Forecast(0, series(date), "test"), legacy(), date, 0)
            assertTrue(text.summary.contains("$amount mm"))
            assertFalse(text.summary.contains('*'))
        }
    }
    @Test fun locationAndDateAreOptionalAndDefaultsContainOnlyWeatherValues() {
        val forecast = Forecast(0, series(), "test")
        val defaults = dailyForecastText(forecast, legacy(), day, 0, pointName = "Uppsala")
        assertEquals("0–23°C · ☁️ · 12.0 mm · 70% · —", defaults.summary)
        assertFalse(defaults.summary.contains("Uppsala"))
        assertFalse(defaults.summary.contains("Oct"))
        val custom = dailyForecastText(forecast, DailyForecastSettings(data = setOf(ForecastDatum.LOCATION, ForecastDatum.DATE)),
            day, 0, pointName = "Uppsala")
        assertEquals("Uppsala · ${dateLabel(day.atStartOfDay(weatherZone).toEpochSecond())} · 0–23°C", custom.summary)
    }
    @Test fun titleUsesActualMiddaySymbolWhileBodyContainsOnlyAmountAndChance() {
        val start = day.atStartOfDay(weatherZone).toEpochSecond()
        val hours = series().map { it.copy(weatherCode = if (it.end == start + 12 * 3600) 61 else 0) }
        val text = dailyForecastText(Forecast(0, hours, "test"), legacy(), day, 0)
        assertEquals("0–23°C · 🌧️", text.title)
        assertEquals("12.0 mm · 70% · —", text.body)
        assertFalse(text.body.contains("max/h"))
        val missing = dailyForecastText(Forecast(0, hours.filter { it.end != start + 12 * 3600 }, "test"), legacy(), day, 0)
        assertTrue(missing.title.endsWith(" · —"))
        assertEquals("🌨️", forecastWeatherIcon(73))
        assertEquals("—", forecastWeatherIcon(null))
        assertEquals("—", forecastWeatherIcon(999))
    }
    @Test fun oldDefaultsAdoptIconButExplicitNewChoicesSurviveReopening() {
        val migrated = DailyForecastSettings.decode("""{"enabled":true,"minute":420,"data":"TEMPERATURE,PRECIPITATION,RAIN_RISK"}""")
        assertTrue(ForecastDatum.PERIODS in migrated.data)
        val withoutIcon = migrated.periods.let { migrated.copy(periods = it.map { part -> part.copy(weather = false) }) }
        assertEquals(withoutIcon, DailyForecastSettings.decode(withoutIcon.encode()))
    }
}


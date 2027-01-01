package dev.kalle.discgolfdrizzle

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ForecastDetailsTest {
    private val tuesday = LocalDate.of(2026, 12, 29).atStartOfDay(weatherZone).toEpochSecond()
    private val fetched = tuesday + 19 * 3600 + 16 * 60
    private val saved = ScreenState(
        forecast = Forecast(fetched, emptyList(), "fixture"),
        forecastSource = SourceInfo("Cached", fetched),
        clock = fetched + 32 * 60
    )

    @After fun resetLanguage() = AppLanguage.restore(null)

    @Test fun collectionIsOnlyShownDuringTheFirstRequest() {
        val loading = ScreenState(refreshing = true)
        assertEquals("Collecting the first forecast", firstForecastStatus(loading))
        assertEquals("No forecast saved", firstForecastStatus(loading.copy(refreshing = false)))
        // Radar can still be loading after the hourly request fails.
        assertEquals("No forecast saved", firstForecastStatus(loading.copy(
            forecastSource = SourceInfo("Unavailable", error = "HTTP 503"))))
        assertEquals("One forecast saved", firstForecastStatus(saved))
        assertEquals("One forecast saved", firstForecastStatus(saved.copy(refreshing = true)))
        AppLanguage.restore("sv")
        assertEquals("En prognos sparad", firstForecastStatus(saved.copy(
            forecastSource = saved.forecastSource.copy(error = "offline"))))
    }

    @Test fun cachedLookupErrorUsesCurrentLanguageAndRetainsCauseAndFetchTime() {
        val cause = "Unable to resolve host \"api.open-meteo.com\": No address associated with hostname"
        fun details(error: String?) = forecastSourceDetails(saved.copy(
            forecastSource = saved.forecastSource.copy(error = error)))
        assertEquals("Cached\nFetched Tue 29 Dec 19:16 · 32m ago", details(null))
        assertTrue(details("Sparad · $cause").endsWith("Couldn’t reach Open-Meteo\n$cause"))
        AppLanguage.restore("sv")
        val healthy = details(null)
        assertTrue(healthy.startsWith("Sparad\nHämtad "))
        assertTrue(healthy.endsWith("19:16 · för 32 min sedan"))
        for (prefix in listOf("", "Cached · ", "Sparad · ")) {
            assertEquals("$healthy\nKunde inte nå Open-Meteo\n$cause", details(prefix + cause))
        }
        assertEquals("$healthy\nHTTP 503", details("Cached · HTTP 503"))
        assertEquals(healthy, details(null))
    }

    @Test fun selectedHourUsesItsOwnLocalWeekdayAcrossMidnight() {
        val start = tuesday + 23 * 3600
        val midnight = start + 3600
        assertEquals("23:00–00:00", hourInterval(start, midnight, false))
        assertEquals("Tue 23:00–00:00", hourInterval(start, midnight, true))
        assertEquals("Wed 00:00–01:00", hourInterval(midnight, midnight + 3600, true))
        AppLanguage.restore("sv")
        assertTrue(hourInterval(start, midnight, true).startsWith("tis"))
        assertTrue(hourInterval(midnight, midnight + 3600, true).startsWith("ons"))
    }

    @Test fun radarTimeAndAgeReferToTheDisplayedFrameNeverTheDownload() {
        val now = tuesday + 19 * 3600 + 34 * 60
        val frames = listOf(44L, 9L).map { age ->
            RadarFrame(now - age * 60, now - 4 * 60, "fixture", 0, 0, "test")
        }
        val playback = RadarPlayback()
        assertNull(playback.observationLabel(emptyList(), now))
        val latest = "SMHI · Tue 29 Dec 19:25 · 9m ago"
        assertEquals(latest, playback.observationLabel(frames, now))
        playback.select(frames.first().time)
        assertEquals("SMHI · Tue 29 Dec 18:50 · 44m ago", playback.observationLabel(frames, now))
        playback.select(null)
        assertEquals(latest, playback.observationLabel(frames, now))
        AppLanguage.restore("sv")
        assertTrue(playback.observationLabel(frames, now)!!.endsWith("19:25 · för 9 min sedan"))
    }
}

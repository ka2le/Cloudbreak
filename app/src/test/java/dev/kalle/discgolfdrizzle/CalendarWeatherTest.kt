package dev.kalle.discgolfdrizzle

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CalendarWeatherTest {
    private val book = LocationBook.initial()
    private val forecast = ForecastParser.parse(javaClass.getResourceAsStream("/fixtures/open-meteo.json")!!
        .bufferedReader().use { it.readText() }, 1792620000L)
    private val start = 1792620000000L
    private val hour = 3600000L
    @get:Rule val folder = TemporaryFolder()

    @Test fun callerNeedsExactPackageUidAndCurrentPin() {
        val cert = "307ebd0409641e56b13faf114b47cd14b446071a0460fd54ca9e97b3bcba7bea"
        fun trusted(name: String? = "dev.kalle.calendars", uid: Int? = 111,
            owners: Array<String>? = arrayOf("dev.kalle.calendars"), pin: String? = cert) =
            trustedCalendar(name, 111, uid, owners, pin)
        assertTrue(trusted())
        assertFalse(trusted(name = null))
        assertFalse(trusted(name = "dev.kalle.calendar"))
        assertFalse(trusted(uid = 112))
        assertFalse(trusted(uid = null))
        assertFalse(trusted(owners = null))
        assertFalse(trusted(owners = arrayOf(CALENDAR_PACKAGE, "other")))
        assertFalse(trusted(pin = null))
        assertFalse(trusted(pin = "0".repeat(64)))
    }

    @Test fun realInstantaneousSamplesAndHalfOpenBounds() {
        fun rows(a: Long, b: Long) = calendarRows(book, forecast, a, b, weatherColumns)
        assertEquals(listOf("id","startMs","endMs","location","tempC","condition","zone","rainMm"), weatherColumns)
        assertEquals(listOf("initial:$start", start, start + hour, "Uppsala", 11.5, "unknown", "Europe/Stockholm", 0.0),
            rows(start, start + hour).single().toList())
        assertTrue(rows(start - hour, start).isEmpty())
        assertTrue(rows(start + 1, start + 1).isEmpty())
        assertTrue(rows(start + 2, start + 1).isEmpty())
        assertEquals(2, rows(start + hour - 1, start + hour + 1).size)
        assertEquals(start + hour, rows(start + hour, start + 2 * hour).single()[1])
        assertEquals(forecast.hours.size, rows(Long.MIN_VALUE, Long.MAX_VALUE).size)
    }

    @Test fun projectedRowsFollowRenamesAndDeletionWithoutMissingTemperatureAsZero() {
        val added = book.add(PlaceResult(Point("New", 58.0), ""))
        val renamed = added.rename(added.selectedId, "Home")
        fun row(locations: LocationBook) = calendarRows(locations, forecast, start, start + hour,
            listOf("location", "id")).single()
        assertEquals("Home", row(renamed)[0])
        assertEquals(row(added)[1], row(renamed)[1])
        assertNotEquals(row(added)[1], row(renamed.remove(added.selectedId))[1])
        val missing = forecast.copy(hours = listOf(forecast.hours.first().copy(temperature = null)))
        assertTrue(calendarRows(book, missing, start, start + hour, weatherColumns).isEmpty())
    }

    @Test fun rainBelongsToTheHourEndingAtTheNextTimestamp() {
        val samples = forecast.hours.take(2)
        val observations = forecast.copy(hours = listOf(samples[0].copy(rain = 7.0), samples[1].copy(rain = 1.25)))
        val rows = calendarRows(book, observations, start, start + 2 * hour, listOf("rainMm"))
        assertEquals(1.25, rows.first().single())
        assertNull(rows.last().single())
    }

    @Test fun conditionsAreStableAcrossLanguages() {
        assertEquals(listOf("clear","clear","partly","cloud","fog","rain","snow","storm","unknown","unknown"),
            listOf(0,1,2,3,48,61,85,96,null,777).map(::calendarCondition))
    }

    @Test fun optOutSkipsReadsAndInFlightRevocationDropsRowsAndMetadata() {
        var enabled = false
        var selected = book
        fun query(read: (Point) -> Forecast?) = calendarWeather(start, start + hour, weatherColumns,
            { enabled }, { selected }, read)
        assertFalse(query { error("Disabled") }.enabled)
        enabled = true
        assertTrue(query { null }.rows.isEmpty())
        val result = query { enabled = false; forecast }
        assertFalse(result.enabled)
        assertTrue(result.rows.isEmpty())
        assertNull(result.fetchedAtMs)
        enabled = true
        assertTrue(query { selected = book.rename(book.selectedId, "Renamed"); forecast }.rows.isEmpty())
        val fresh = query { forecast }
        assertTrue(fresh.enabled)
        assertEquals("Renamed", fresh.rows.single()[3])
        assertEquals(forecast.fetched * 1000L, fresh.fetchedAtMs)
    }

    @Test fun onlySuccessfulChangesSignalAndOlderFetchCannotRollBackWeather() = runBlocking {
        val saved = mutableListOf<Point>()
        val store = ForecastHistory(folder.root, { forecast.fetched + 100 }, { it.readText() },
            { file, bytes -> file.writeBytes(bytes) }, { saved.add(it) })
        val refreshed = forecast.copy(fetched = forecast.fetched + 50)
        store.history(book.point, forecast)
        store.history(book.point, forecast)
        store.history(book.point, refreshed)
        assertEquals(refreshed.fetched, store.history(book.point, forecast).first?.fetched)
        assertNull(store.history(Point(lat = 58.0)).first)
        assertEquals(listOf(book.point, book.point), saved)
    }
}

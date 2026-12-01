package dev.kalle.discgolfdrizzle

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs

class SolarEventTest {
    private fun fixture(name: String) = JSONObject(javaClass.classLoader!!
        .getResourceAsStream("fixtures/$name")!!.bufferedReader().use { it.readText() })
    private fun response(): JSONObject {
        val root=fixture("open-meteo.json")
        val solar=fixture("open-meteo-solar.json")
        return root.put("daily_units",solar.getJSONObject("daily_units")).put("daily",solar.getJSONObject("daily"))
    }

    @Test fun providerSolarInstantsAreSortedAndDisplayedInStockholmTime() {
        val events=ForecastParser.parse(response().toString(),123).solarEvents
        assertEquals(10,events.size)
        assertEquals(SolarEvent(1792734486,true),events[2])
        assertEquals("07:48",timeLabel(events[2].time))
        assertEquals("17:18",timeLabel(events[3].time))
        assertTrue(events.zipWithNext().all {(a,b) -> a.time<b.time})
    }

    @Test fun absentAndPolarEventsDoNotBecomeMidnightMarkers() {
        assertTrue(ForecastParser.parse(fixture("open-meteo.json").toString(),123).solarEvents.isEmpty())
        val root=response()
        root.getJSONObject("daily").put("sunrise",JSONArray(listOf(null,0,0,0,0)))
            .put("sunset",JSONArray(listOf(0,0,0,0,null)))
        assertTrue(ForecastParser.parse(root.toString(),123).solarEvents.isEmpty())
    }

    @Test fun fractionalPositionsFollowHoursAndTheActualDstDayLength() {
        val day=LocalDate.of(2026,10,25)
        val start=day.atStartOfDay(weatherZone).toEpochSecond()
        val end=day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        assertEquals(25*3600L,end-start)
        val daily=dailyBuckets(emptyList(),day,end)
        val event=day.atTime(12,30).atZone(weatherZone).toEpochSecond()
        assertEquals(13.5/25,solarChartPosition(event,daily)!!,1e-9)
        assertEquals(13.5,solarChartPosition(event,hourlyBuckets(emptyList(),start,end))!!,1e-9)
        assertNull(solarChartPosition(end,daily))
    }

    @Test fun civilDuskMatchesIndependentUsnoReference() {
        // Actual USNO API response, 2026-10-24, Uppsala, explicit UTC+2.
        // https://aa.usno.navy.mil/api/rstt/oneday?date=2026-10-24&coords=59.8586,17.6389&tz=2
        val data=fixture("usno-uppsala-2026-10-24.json").getJSONObject("properties").getJSONObject("data")
        val events=data.getJSONArray("sundata")
        val reference=(0 until events.length()).map {events.getJSONObject(it)}
            .single {it.getString("phen")=="End Civil Twilight"}.getString("time")
        val date=LocalDate.of(2026,10,24)
        val expected=date.atTime(LocalTime.parse(reference)).atZone(weatherZone).toEpochSecond()
        val actual=civilDusk(date,Point())!!
        assertTrue("Dusk must agree with independent ephemeris within two minutes",abs(actual-expected)<120)
    }

    @Test fun duskVariesWithLatitudeAndSeasonAndHasNoPolarFallback() {
        assertNotNull(civilDusk(LocalDate.of(2026,6,21),Point()))
        assertNull(civilDusk(LocalDate.of(2026,6,21),Point("Sundsvall",62.3908,17.3069)))
        assertNull(civilDusk(LocalDate.of(2026,6,21),Point("North pole",90.0,0.0)))
        assertNull(civilDusk(LocalDate.of(2026,12,21),Point("North pole",90.0,0.0)))
        val day=LocalDate.of(2026,10,24)
        assertNotEquals(civilDusk(day,Point()),civilDusk(day,Point("Equator",0.0,17.6389)))
        val autumn=civilDusk(day,Point())!!
        assertTrue(solarElevation(autumn-60,Point())> -6)
        assertTrue(solarElevation(autumn+60,Point())< -6)
    }

    @Test fun duskUsesTheActualDstDayAndUpdatesOldCachedForecastsWithoutDuplicates() {
        for(day in listOf(LocalDate.of(2026,3,29),LocalDate.of(2026,10,25))) {
            val start=day.atStartOfDay(weatherZone).toEpochSecond()
            val end=day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
            val forecast=Forecast(1,listOf(Hour(start,null,null,null,null,null,null,null,null)),"cached")
            val updated=forecast.withCivilDusk(Point())
            val dusk=updated.solarEvents.single()
            assertTrue(dusk.dusk); assertFalse(dusk.sunrise)
            assertTrue(dusk.time in start until end)
            assertEquals(updated,updated.withCivilDusk(Point()))
            assertNotNull(solarChartPosition(dusk.time,dailyBuckets(emptyList(),day,end)))
        }
    }
}

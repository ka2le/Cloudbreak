package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime

class WeatherTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.bufferedReader().use { it.readText() }
    private fun hour(end: Long,mm: Double?=1.0,p: Double?=70.0,wind: Double?=4.0) = Hour(end,mm,p,mm,0.0,10.0,wind,8.0,180.0)
    @Test fun partialHoursAreProratedButProbabilitiesAreNotCombined() {
        val result = summarize(listOf(hour(3600),hour(7200,2.0),hour(10800)),RoundWindow(1800,2))
        assertEquals(3.0,result.amount!!,1e-9); assertEquals(70.0,result.probability!!,0.0)
        assertEquals(1.0,result.covered,0.0); assertTrue(result.probabilityComplete)
    }
    @Test fun exactBoundariesDoNotIncludeNonOverlappingHours() {
        val result=summarize(listOf(hour(3600,4.0,100.0),hour(7200,0.0,0.0),hour(10800,5.0,90.0)),RoundWindow(3600,1))
        assertEquals(0.0,result.amount!!,0.0); assertEquals(0.0,result.probability!!,0.0)
    }
    @Test fun missingInteriorAmountsAndWindStayIncomplete() {
        val r=summarize(listOf(hour(3600),hour(7200,null,null,null),hour(10800)),RoundWindow(1800,2))
        assertEquals(1.0,r.amount!!,0.0); assertEquals(.5,r.covered,0.0); assertEquals(.5,r.windCovered,0.0); assertFalse(r.probabilityComplete)
    }
    @Test fun outOfHorizonIsUnknownNotDry() {
        val r=summarize(listOf(hour(3600)),RoundWindow(18000,2))
        assertNull(r.amount); assertNull(r.probability); assertNull(r.wind); assertEquals(0.0,r.covered,0.0)
    }
    @Test(expected=IllegalArgumentException::class) fun zeroDurationRejected() { RoundWindow(0,0) }
    @Test fun midnightUsesUtcOverlap() {
        val start=Instant.parse("2026-10-23T21:30:00Z").epochSecond
        val hours=(0..3).map { hour(start-start%3600+it*3600,2.0) }
        assertEquals(4.0,summarize(hours,RoundWindow(start,2)).amount!!,1e-9)
        assertEquals("23:30",timeLabel(start)); assertEquals("01:30",timeLabel(start+7200))
    }
    @Test fun repeatedAutumnHourRetainsTwoDistinctUtcIdentities() {
        val a=Instant.parse("2026-10-25T00:00:00Z").epochSecond
        val b=a+3600
        assertEquals("02:00",timeLabel(a)); assertEquals("02:00",timeLabel(b)); assertNotEquals(a,b)
        assertEquals(2.0,summarize(listOf(hour(a+3600),hour(b+3600)),RoundWindow(a,2)).amount!!,0.0)
    }
    @Test fun springClockSkipsHourWithoutAddingPrecipitation() {
        val a=Instant.parse("2026-03-29T00:00:00Z").epochSecond
        assertEquals("01:00",timeLabel(a)); assertEquals("03:00",timeLabel(a+3600))
        assertEquals(1.0,summarize(listOf(hour(a+3600)),RoundWindow(a,1)).amount!!,0.0)
    }
    @Test fun realForecastHasPrecedingIntervalsAndInstantaneousSamples() {
        val f=ForecastParser.parse(fixture("open-meteo.json"),123)
        assertEquals(120,f.hours.size); assertEquals(3600,f.hours[0].end-f.hours[0].start)
        assertEquals(123,f.fetched); assertNotNull(f.hours[0].temperature)
    }
    @Test fun weatherSymbolsRetainTheirInstantAndDayNightFlag() {
        val root=JSONObject(fixture("open-meteo.json"))
        val data=root.getJSONObject("hourly"); val count=data.getJSONArray("time").length()
        data.put("weather_code",org.json.JSONArray(List(count) { if(it==0) 2 else 63 }))
        data.put("is_day",org.json.JSONArray(List(count) { if(it==0) 0 else 1 }))
        val f=ForecastParser.parse(root.toString(),123)
        assertEquals(data.getJSONArray("time").getLong(0),f.hours[0].end)
        assertEquals(2,f.hours[0].weatherCode); assertEquals(false,f.hours[0].isDay)
        assertEquals(63,f.hours[1].weatherCode); assertEquals(true,f.hours[1].isDay)
    }
    @Test fun olderResponsesWithoutWeatherSymbolsRemainUsable() {
        val f=ForecastParser.parse(fixture("open-meteo.json"),123)
        assertNull(f.hours[0].weatherCode); assertNull(f.hours[0].isDay)
        assertNotNull(f.hours[0].amount)
    }
    @Test fun nullAndMissingForecastValuesAreGaps() {
        val root=JSONObject(fixture("open-meteo.json")); root.getJSONObject("hourly").getJSONArray("precipitation").put(3,JSONObject.NULL)
        root.getJSONObject("hourly").remove("wind_gusts_10m")
        val f=ForecastParser.parse(root.toString(),0)
        assertNull(f.hours[3].amount); assertNull(f.hours[0].gust)
    }
    @Test(expected=IllegalArgumentException::class) fun mismatchedArraysRejected() {
        val root=JSONObject(fixture("open-meteo.json")); root.getJSONObject("hourly").put("precipitation",org.json.JSONArray("[1]"))
        ForecastParser.parse(root.toString(),0)
    }
    @Test(expected=IllegalArgumentException::class) fun wrongUnitsRejected() {
        val root=JSONObject(fixture("open-meteo.json")); root.getJSONObject("hourly_units").put("wind_speed_10m","km/h")
        ForecastParser.parse(root.toString(),0)
    }
    @Test(expected=org.json.JSONException::class) fun malformedProviderBodyRejected() { ForecastParser.parse("<html>unavailable</html>",0) }
    @Test fun fetchedTimestampAndProcessingTimeDoNotProduceDistinctForecasts() {
        val a=ForecastParser.parse(fixture("open-meteo.json"),1)
        val b=ForecastParser.parse(JSONObject(fixture("open-meteo.json")).put("generationtime_ms",99999).toString(),9999)
        assertEquals(a.hash,b.hash); assertTrue(changes(a,b).isEmpty()); assertTrue(changes(null,a).isEmpty())
    }
    @Test fun forecastChangesJoinByUtcTimeNotArrayPosition() {
        val a=Forecast(1,listOf(hour(3600),hour(7200)),"a")
        val b=Forecast(2,listOf(hour(7200,2.0),hour(10800)),"b")
        val diff=changes(a,b); assertEquals(1,diff.size); assertEquals(7200,diff[0].end)
        assertNotEquals(Point().key,Point(lat=60.0).key)
    }
    @Test fun realNowcastContainsRatesWithProviderUpdateAndCoverage() {
        val n=NowcastParser.parse(fixture("met-nowcast.json"),123)
        assertEquals("ok",n.coverage); assertTrue(n.rates.size>10); assertNotNull(n.rates.first().rate); assertEquals(123,n.fetched)
    }
    @Test fun unknownCoverageSuppressesPrecipitationRates() {
        val root=JSONObject(fixture("met-nowcast.json")); root.getJSONObject("properties").getJSONObject("meta").put("radar_coverage","unexpected")
        assertTrue(NowcastParser.parse(root.toString(),1).rates.all { it.rate==null })
    }
    @Test fun ratesIntegrateActualDurationsAndRejectGaps() {
        assertEquals(.5,integrateRates(listOf(RateSample(0,6.0),RateSample(300,6.0)),0,300)!!,1e-9)
        assertEquals(.375,integrateRates(listOf(RateSample(0,0.0),RateSample(600,6.0)),300,600)!!,1e-9)
        assertNull(integrateRates(listOf(RateSample(0,1.0),RateSample(900,1.0)),0,900))
        assertNull(integrateRates(listOf(RateSample(0,null),RateSample(300,1.0)),0,300))
    }
    @Test fun radarListingUsesPublishedDistinctPngObservations() {
        val links=RadarParser.links(fixture("smhi-day.json"))
        assertTrue(links.size>50); assertTrue(links.all { it.url.endsWith(".png") && !it.url.contains("latest.png") }); assertEquals(links.size,links.map {it.time}.distinct().size)
    }
    @Test fun radarProductDoesNotAssignUnstableLatestUrlAnObservationIdentity() { assertTrue(RadarParser.links(fixture("smhi-product.json")).isEmpty()) }
    @Test fun projectionMatchesIndependentKnownReference() {
        // Independently transformed with PROJ 9 / pyproj 3.8.0 (always_xy=True), 23 October 2026.
        val p=Projection.project(59.330231,18.059196)
        assertEquals(674032.357326,p.east,.02); assertEquals(6580821.991120,p.north,.02)
        val u=Projection.project(59.8586,17.6389)
        assertEquals(647793.486127,u.east,.02); assertEquals(6638608.056369,u.north,.02)
        val origin=Projection.pixel(GridPoint(Projection.west,Projection.north))
        assertEquals(0.0,origin.first,1e-6); assertEquals(0.0,origin.second,1e-6)
        val uppsala=Projection.pixel(Projection.project(59.8586,17.6389))
        assertTrue(uppsala.first in 200.0..300.0); assertTrue(uppsala.second in 500.0..600.0)
    }
}

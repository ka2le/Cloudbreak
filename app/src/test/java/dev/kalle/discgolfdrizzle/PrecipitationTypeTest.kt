package dev.kalle.discgolfdrizzle

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PrecipitationTypeTest {
    private val now = Instant.parse("2026-11-23T14:55:00Z").epochSecond
    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.bufferedReader().use { it.readText() }
    private fun met(code: String, start: Long = now) = Nowcast(now - 180, now, "ok", emptyList(), listOf(NowcastSymbol(start, start + 3600, code)))
    private fun hour(time: Long, code: Int? = 61) = Hour(time, 0.4, 70.0, 0.4, 0.0, 0.5, 3.0, 5.0, 180.0, code, false)

    @Test fun agreementRetainsRainOrSnowAndDisagreementIsSymmetric() {
        for ((code, symbol, expected) in listOf(
            Triple(61,"rain",PrecipitationType.RAIN), Triple(73,"snow",PrecipitationType.SNOW),
            Triple(61,"snow",PrecipitationType.MIXED), Triple(73,"rain",PrecipitationType.MIXED),
            Triple(61,"lightsleet",PrecipitationType.MIXED), Triple(73,"heavysleet",PrecipitationType.MIXED))) {
            val result = weatherType(precipitationType(code),code,now,met(symbol),now)
            assertEquals(expected,result.precipitation)
            assertTrue(result.detail.contains(symbol))
        }
        assertTrue(weatherType(PrecipitationType.RAIN,61,now,met("snow"),now).detail.contains("sources disagree"))
    }

    @Test fun sourceConditionBelongsToOpenMeteoEvenWhenMetSuppliesTheIcon() {
        val wet = weatherType(null, 2, now, met("lightrain"), now)
        assertEquals(PrecipitationType.RAIN, wet.precipitation)
        assertTrue(wet.detail.startsWith("Open-Meteo: Partly cloudy (2)"))
        assertTrue(wet.detail.contains("MET Norway: lightrain"))
        assertTrue(wet.accessibleDescription(2).startsWith("Rain. Open-Meteo: Partly cloudy (2)"))
        val dry = weatherType(null, 2, now, null, now)
        assertEquals(dry.detail, dry.accessibleDescription(2))
        assertTrue(dry.detail.contains("Partly cloudy (2)"))
        assertTrue(weatherType(PrecipitationType.SNOW, 71, now, null, now).detail.contains("Snow (71)"))
        assertTrue(weatherType(null, 999, now, null, now).detail.contains("weather code 999"))
        assertTrue(weatherType(null, null, now, null, now).detail.contains("weather code unavailable"))
        assertTrue(weatherType(PrecipitationType.MIXED, 71, now, null, now).detail.contains("Mixed rain and snow"))
        try {
            AppLanguage.restore("sv")
            val sv = weatherType(null, 2, now, met("lightrain"), now)
            assertTrue(sv.detail.startsWith("Open-Meteo: Halvklart (2)"))
            assertTrue(sv.detail.contains("MET Norway: lightrain"))
            assertTrue(weatherType(null, null, now, null, now).detail.contains("väderkod saknas"))
        } finally { AppLanguage.restore("en") }
    }

    @Test fun symbolsParseRealPeriodBlocksWithoutExtendingIntoRateOnlySamples() {
        val parsed = NowcastParser.parse(fixture("met-nowcast.json"),now)
        val symbol = parsed.symbols.single()
        assertEquals("rain",symbol.code)
        assertEquals(3600L,symbol.end-symbol.start)
        assertEquals(parsed.rates.first().time,symbol.start)
        assertTrue(parsed.rates.size > parsed.symbols.size)
        // A real later response with no wet type remains usable, without inventing snow/rain.
        val later = NowcastParser.parse(fixture("met-nowcast-2026-11-23.json"),now)
        assertEquals("cloudy",later.symbols.first().code)
        assertNull(metPrecipitationType(later.symbols.first().code))
    }

    @Test fun metSleetSnowRainVariantsAndUnknownCodes() {
        for (name in listOf("lightsleet", "sleetshowers_day", "heavysleetandthunder", "lightssleetshowersandthunder_night"))
            assertEquals(PrecipitationType.MIXED,metPrecipitationType(name))
        assertEquals(PrecipitationType.SNOW,metPrecipitationType("lightssnowshowersandthunder_day"))
        assertEquals(PrecipitationType.RAIN,metPrecipitationType("heavyrainshowers_night"))
        for (name in listOf("cloudy", "fog", "unknownsnow", "", "null")) assertNull(metPrecipitationType(name))
    }

    @Test fun missingOrUnknownSymbolsDoNotCreateAgreementOrDryData() {
        for (secondary in listOf(null,met("unknown"),met("cloudy"),met("snow").copy(symbols=emptyList()))) {
            assertEquals(PrecipitationType.RAIN,weatherType(PrecipitationType.RAIN,61,now,secondary,now).precipitation)
            assertNull(weatherType(null,null,now,secondary,now).precipitation)
        }
        assertEquals(PrecipitationType.SNOW,weatherType(null,null,now,met("snow"),now).precipitation)
    }

    @Test fun staleFutureAndUnavailableMetDoNotAffectPrimary() {
        for (secondary in listOf(met("snow").copy(updated=now-901),met("snow").copy(fetched=now-901),
            met("snow").copy(updated=now+1),met("snow").copy(fetched=now+1),
            met("snow").copy(coverage="temporarily unavailable"),met("snow").copy(coverage="unknown"))) {
            assertEquals(PrecipitationType.RAIN,weatherType(PrecipitationType.RAIN,61,now,secondary,now).precipitation)
        }
        assertEquals(PrecipitationType.MIXED,weatherType(PrecipitationType.RAIN,61,now,met("snow").copy(updated=now-900),now).precipitation)
    }

    @Test fun validPeriodUsesInclusiveStartExclusiveEndAndNeverSpillsIntoOtherHours() {
        val secondary=met("snow")
        assertNull(secondary.usableSymbol(now-1,now))
        assertNotNull(secondary.usableSymbol(now,now))
        assertNotNull(secondary.usableSymbol(now+3599,now))
        assertNull(secondary.usableSymbol(now+3600,now))
        val first=now/3600*3600
        val raw=(0..4).map { hour(first+(it-1)*3600) }
        val before=raw.toList()
        val buckets=hourlyBuckets(raw,first-3600,first+3*3600,secondary,now)
        assertEquals(listOf(PrecipitationType.RAIN,PrecipitationType.MIXED,PrecipitationType.MIXED,PrecipitationType.RAIN),
            buckets.map { it.weatherType.precipitation })
        assertEquals(before,raw)
        assertEquals(0.4,buckets[1].amount!!,0.0)
        assertEquals(70.0,buckets[1].probability!!,0.0)
        // After freshness expires the interpretation returns to the primary source.
        assertTrue(hourlyBuckets(raw,first,first+3600,secondary,now+901).all { it.weatherType.precipitation==PrecipitationType.RAIN })
    }

    @Test fun noTemperatureCutoffOrChanceBasedPhaseIsIntroduced() {
        val first=now/3600*3600
        for (temperature in listOf(-5.0,0.0,0.5,2.0)) {
            val raw=listOf(hour(first).copy(temperature=temperature),hour(first+3600))
            assertEquals(PrecipitationType.RAIN,hourlyBuckets(raw,first,first+3600).single().weatherType.precipitation)
        }
        assertNull(hourlyBuckets(listOf(hour(first,0),hour(first+3600,0)),first,first+3600).single().weatherType.precipitation)
    }

    @Test fun bothComponentsWithinOneIntervalUseMixedWithoutMovingInstantaneousValues() {
        val first=now/3600*3600
        val sample=hour(first)
        val period=hour(first+3600).copy(rain=0.1,snowCm=0.14)
        val bucket=hourlyBuckets(listOf(sample,period),first,first+3600).single()
        assertEquals(PrecipitationType.MIXED,bucket.weatherType.precipitation)
        assertEquals(sample.weatherCode,bucket.weatherCode)
        assertEquals(sample.temperature,bucket.temperature)
        assertEquals(period.amount,bucket.amount)
    }

    @Test fun daySymbolOnlyComparesAtNoonNotAgainstAnUnrelatedEveningNowcast() {
        val day=LocalDate.of(2026,11,23)
        val noon=day.atTime(12,0).atZone(weatherZone).toEpochSecond()
        val series=listOf(hour(noon))
        val end=day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        assertEquals(PrecipitationType.RAIN,dailyBuckets(series,day,end,met("snow"),now).single().weatherType.precipitation)
        assertEquals(PrecipitationType.MIXED,dailyBuckets(series,day,end,met("snow",noon),now).single().weatherType.precipitation)
    }

    @Test fun notificationsKeepBothComponentsAndSourceDisagreementInMixedSymbol() {
        val day=Instant.ofEpochSecond(now).atZone(weatherZone).toLocalDate()
        val start=day.atStartOfDay(weatherZone).toEpochSecond()
        val series=(0..24).map { hour(start+it*3600).copy(amount=0.0,rain=0.0,weatherCode=0) }
        val forecast=Forecast(now,series,"test")
        val wetTime=day.atTime(16,0).atZone(weatherZone).toEpochSecond()
        val mixed=forecast.copy(hours=series.map { if(it.end==wetTime) it.copy(amount=1.0,rain=0.3,snowCm=0.49) else it })
        assertTrue(dayPartValues(mixed,DailyForecastSettings(),day)[2].text.contains("🌧️❄️"))
        val raining=forecast.copy(hours=series.map { it.copy(weatherCode=61) })
        val settings=DailyForecastSettings()
        val text=dailyForecastText(raining,settings,day,now,nowcast=met("snow"))
        assertTrue(text.slotValues.filterNotNull().any { it.text.contains("🌧️❄️") })
        assertTrue(text.details.contains("MET Norway: snow"))
        assertFalse(dailyForecastText(raining,settings,day,now+901,nowcast=met("snow")).slotValues.filterNotNull().any { it.text.contains("❄️") })
    }

    @Test fun pointOnlyNotificationUsesSameConsensusAsChart() {
        val day=Instant.ofEpochSecond(now).atZone(weatherZone).toLocalDate()
        val time=day.atTime(16,0).atZone(weatherZone).toEpochSecond()
        val forecast=Forecast(now,listOf(hour(time)),"test")
        val values=dayPartValues(forecast,DailyForecastSettings(catchRain=false),day,nowcast=met("snow"),now=now)
        assertTrue(values[2].text.contains("🌧️❄️"))
        assertTrue(values[2].detail.contains("sources disagree"))
    }

    @Test fun optionalMetPeriodSummaryCanBeMissingOrUnknownWithoutBreakingRates() {
        val root=JSONObject(fixture("met-nowcast.json"))
        root.getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0).getJSONObject("data").remove("next_1_hours")
        val parsed=NowcastParser.parse(root.toString(),now)
        assertTrue(parsed.symbols.isEmpty())
        assertNotNull(parsed.rates.first().rate)
    }
}

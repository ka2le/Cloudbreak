package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ForecastScaleTest {
    private fun hours(day: LocalDate): List<Hour> {
        val start=day.atStartOfDay(weatherZone).toEpochSecond()
        val end=day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        return generateSequence(start) { it+3600 }.takeWhile { it<=end }.map {
            Hour(it,1.0,70.0,1.0,0.0,(it-start)/3600.0,4.0,8.0,350.0,3,true)
        }.toList()
    }
    @Test fun dailyAmountSumsIntervalsWhileChanceStaysMaximumHourly() {
        val date=LocalDate.of(2026,10,23); val series=hours(date)
        val day=dailyBuckets(series,date,series.last().end).single()
        assertEquals(24.0,day.amount!!,0.0); assertEquals(70.0,day.probability!!,0.0)
        assertEquals(0.0,day.temperature!!,0.0); assertEquals(23.0,day.temperatureMax!!,0.0)
        assertEquals(1.0,day.amountCoverage,0.0); assertTrue(day.probabilityComplete)
    }
    @Test fun springDayHas23HoursAndAutumnDayHas25() {
        for((date,length) in listOf(LocalDate.of(2026,3,29) to 23,LocalDate.of(2026,10,25) to 25)) {
            val series=hours(date); val d=dailyBuckets(series,date,series.last().end).single()
            assertEquals(length.toDouble(),d.amount!!,0.0); assertEquals(length*3600L,d.end-d.start)
            assertEquals(1.0,d.amountCoverage,0.0); assertTrue(d.temperatureComplete)
        }
    }
    @Test fun missingValuesAndClippedHorizonArePartialRatherThanDry() {
        val date=LocalDate.of(2026,10,23); val series=hours(date).mapIndexed { i,h -> if(i==4) h.copy(amount=null,probability=null,wind=null) else h }
        val d=dailyBuckets(series,date,series.first().end+12*3600).single()
        assertEquals(11.0,d.amount!!,0.0); assertEquals(11.0/24,d.amountCoverage,1e-9)
        assertFalse(d.probabilityComplete); assertFalse(d.windComplete); assertFalse(d.temperatureComplete)
        val missing=dailyBuckets(emptyList(),date,series.last().end).single()
        assertNull(missing.amount); assertNull(missing.probability); assertNull(missing.temperature)
    }
    @Test fun instantSamplesAndPrecedingIntervalsStayAlignedInHourlyScale() {
        val date=LocalDate.of(2026,10,23); val hs=hours(date).mapIndexed { i,h -> h.copy(amount=i.toDouble(),gust=i.toDouble()) }
        val b=hourlyBuckets(hs,hs.first().end,hs.first().end+3600).single()
        assertEquals(0.0,b.temperature!!,0.0); assertEquals(1.0,b.amount!!,0.0); assertEquals(1.0,b.gust!!,0.0)
    }
    @Test fun daySymbolUsesActualLocalNoonAndWindWrapsAcrossNorth() {
        val date=LocalDate.of(2026,10,23)
        val series=hours(date).mapIndexed { i,h -> h.copy(direction=if(i%2==0) 350.0 else 10.0,weatherCode=if(i==12) 61 else 0) }
        val d=dailyBuckets(series,date,series.last().end).single()
        assertEquals(61,d.weatherCode); assertTrue(d.direction!!<1 || d.direction!!>359)
    }
}

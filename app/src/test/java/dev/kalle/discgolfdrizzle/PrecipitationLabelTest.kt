package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class PrecipitationLabelTest {
    private fun hour(end: Long, snow: Double? = null, rain: Double? = null) =
        Hour(end, null, null, rain, snow, -5.0, null, null, null)

    @Test fun rainDryAndUnknownTypeUseRainWithoutInventingAmounts() {
        val unknown=hour(3600)
        assertFalse(hasForecastSnow(listOf(unknown),0,3600))
        assertNull(unknown.amount)
        assertFalse(hasForecastSnow(listOf(hour(3600,0.0,1.0)),0,3600))
        assertFalse(hasForecastSnow(listOf(hour(3600,0.0,0.0)),0,3600))
        assertFalse(hasForecastSnow(emptyList(),0,3600))
    }

    @Test fun actualSnowfallIncludingMixedPrecipitationUsesSnow() {
        assertTrue(hasForecastSnow(listOf(hour(3600,0.4,0.0)),0,3600))
        assertTrue(hasForecastSnow(listOf(hour(3600,0.2,1.0)),0,3600))
    }

    @Test fun snowSymbolsAreInstantaneousRatherThanPrecedingHourSamples() {
        val hours=listOf(hour(3600).copy(weatherCode=71))
        assertFalse(hasForecastSnow(hours,0,3600))
        assertTrue(hasForecastSnow(hours,3600,7200))
        assertFalse(hasForecastSnow(hours,7200,10800))
    }

    @Test fun snowFollowsVisiblePrecedingHourIntervalsAndDisappearsOffscreen() {
        val hours=listOf(hour(3600,0.0,1.0),hour(7200,0.5),hour(10800,0.0,1.0))
        assertFalse(hasForecastSnow(hours,0,3600))
        assertTrue(hasForecastSnow(hours,3600,7200))
        assertTrue(hasForecastSnow(hours,7199,7201))
        assertFalse(hasForecastSnow(hours,7200,10800))
        assertTrue(hasForecastSnow(hours,0,10800))
    }
}

package dev.kalle.discgolfdrizzle

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherSymbolDescriptionTest {
    @Test fun fogRetainsItsReportedFreezingDistinction() {
        assertEquals("Fog", weatherSymbolDescription(45))
        assertEquals("Freezing fog", weatherSymbolDescription(48))
        assertEquals("🌫️", forecastWeatherIcon(45))
        assertEquals("🌫️❄️", forecastWeatherIcon(48))
    }

    @Test fun labelFollowsTheRenderedComparisonRatherThanTheOriginalCode() {
        assertEquals("Mixed rain and snow", weatherSymbolDescription(61, PrecipitationType.MIXED))
        assertEquals("Rain", weatherSymbolDescription(48, PrecipitationType.RAIN))
        assertEquals("Snow", weatherSymbolDescription(null, PrecipitationType.SNOW))
    }

    @Test fun matchingPhasePreservesFreezingAndThunderstormDescriptions() {
        assertEquals("Freezing drizzle", weatherSymbolDescription(56, PrecipitationType.RAIN))
        assertEquals("Freezing rain", weatherSymbolDescription(67, PrecipitationType.RAIN))
        assertEquals("Thunderstorms", weatherSymbolDescription(95))
        assertEquals("Thunderstorms with rain", weatherSymbolDescription(95, PrecipitationType.RAIN))
        assertEquals("Rain showers", weatherSymbolDescription(80, PrecipitationType.RAIN))
    }

    @Test fun missingOrUnknownCodesDoNotInventConditions() {
        assertEquals("Weather unavailable", weatherSymbolDescription(null))
        assertEquals("Weather unavailable", weatherSymbolDescription(999))
    }
}

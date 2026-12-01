package dev.kalle.discgolfdrizzle

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class NotificationObjectsTest {
    private val day = LocalDate.of(2026, 10, 26)
    private fun forecast(today: Double = 8.0, yesterday: Double = today, amount: Double = 0.0,
        probability: Double = 80.0, gust: Double = 6.0, snow: Boolean = false): Forecast {
        val start = day.minusDays(2).atStartOfDay(weatherZone).toEpochSecond()
        val end = day.plusDays(1).atStartOfDay(weatherZone).toEpochSecond()
        return Forecast(start, generateSequence(start) { it + 3600 }.takeWhile { it <= end }.map {
            val local = Instant.ofEpochSecond(it).atZone(weatherZone).toLocalDate()
            Hour(it, amount, probability, if (snow) 0.0 else amount, if (snow) .1 else 0.0,
                if (local == day) today else yesterday, 2.0, gust, 0.0, if (snow) 73 else 0, true)
        }.toList(), "fixture")
    }
    private fun text(settings: DailyForecastSettings, forecast: Forecast? = forecast()) =
        dailyForecastText(forecast, settings, day, 0, pointName = "Uppsala")
    private fun layout(type: NotificationObjectType, index: Int = 0) =
        DailyForecastSettings(layout = NotificationLayout(List(6) { i -> if (i == index) NotificationObject(type) else null }))

    @Test fun defaultsAreSixIndependentObjectsAndOptionalNarrativesStayUnplaced() {
        val settings = DailyForecastSettings()
        assertEquals(listOf(NotificationObjectType.DAY_PART, NotificationObjectType.DAY_PART, NotificationObjectType.DAY_PART,
            NotificationObjectType.RAIN, NotificationObjectType.RANGE, NotificationObjectType.CHANGE), settings.notificationLayout().slots.map { it?.type })
        assertTrue(settings.notificationLayout().expanded.isEmpty())
        assertEquals(listOf("8°C ☀️", "8°C ☀️", "8°C ☀️", "0.0 mm · 80%", "8–8°C", "±0°C"), text(settings).slotValues.map { it?.text })
    }

    @Test fun everyObjectCanOccupyEveryPositionWithoutFillingTheOtherPositions() {
        for (type in NotificationObjectType.entries) for (position in 0..5) {
            val value = text(layout(type, position))
            assertEquals(6, value.slotValues.size)
            assertTrue("$type at $position", value.slotValues[position]!!.text.isNotBlank())
            assertEquals(1, value.slotValues.count { it != null })
        }
    }

    @Test fun rainCanReplaceTitleCentreWhileTimedObjectMovesIntoText() {
        val original = NotificationLayout.defaults()
        val slots = original.slots.toMutableList()
        slots[1] = original.slots[3]; slots[3] = original.slots[1]
        val value = text(DailyForecastSettings(layout = NotificationLayout(slots)))
        assertEquals("0.0 mm · 80%", value.slotValues[1]!!.text)
        assertEquals("8°C ☀️", value.slotValues[3]!!.text)
        assertTrue(value.title.contains("80%"))
    }

    @Test fun settingsRoundTripAllOptionsAndCueThresholds() {
        val settings = DailyForecastSettings(enabled = true, minuteOfDay = 405,
            layout = NotificationLayout.defaults().set(1, NotificationObject(NotificationObjectType.RAIN, primary = false, units = false)).copy(
                expanded = listOf(NotificationObject(NotificationObjectType.EMOJI_VIBE, limit = 4), NotificationObject(NotificationObjectType.ADVICE, limit = 2))),
            cues = NotificationCueRules(12, 6, 7, 12, 4))
        assertEquals(settings, DailyForecastSettings.decode(settings.encode()))
    }

    @Test fun unknownFutureObjectDoesNotDiscardOtherSlotsOrOptIn() {
        val settings = DailyForecastSettings(enabled = true, minuteOfDay = 405, layout = NotificationLayout.defaults())
        val json = JSONObject(settings.encode())
        json.getJSONObject("layout").getJSONArray("slots").getJSONObject(1).put("type", "FUTURE_OBJECT")
        val restored = DailyForecastSettings.decode(json.toString())
        assertTrue(restored.enabled); assertEquals(405, restored.minuteOfDay)
        assertNull(restored.notificationLayout().slots[1])
        assertEquals(NotificationObjectType.RAIN, restored.notificationLayout().slots[3]!!.type)
    }

    @Test fun deliveryDetailsDescribePlacedTimesInsteadOfOldHiddenDefaults() {
        val part = DayPart("Custom", 615, TemperatureMode.AT_TIME)
        val settings = DailyForecastSettings(layout = NotificationLayout(List(6) { i -> if (i == 1) NotificationObject(NotificationObjectType.DAY_PART, part) else null }))
        val details = text(settings).details
        assertTrue(details.contains("10:15"))
        assertFalse(details.contains("Morning · 08:00"))
    }

    @Test fun legacyDefaultKeepsEditedTimesAndOptInButDoesNotOptIntoAdvice() {
        val old = DailyForecastSettings(enabled = true, minuteOfDay = 405).let { settings ->
            settings.copy(periods = settings.periods.map { it.copy(minute = it.minute + 30) })
        }
        val json = JSONObject(old.encode()).put("version", 3).apply { remove("layout"); remove("cues") }
        val migrated = DailyForecastSettings.decode(json.toString())
        assertTrue(migrated.enabled); assertEquals(405, migrated.minuteOfDay)
        assertEquals(listOf(510,750,990), migrated.notificationLayout().slots.take(3).map { it!!.part.minute })
        assertTrue(migrated.notificationLayout().objects.none { it.type in setOf(NotificationObjectType.ADVICE, NotificationObjectType.EMOJI_VIBE) })
    }

    @Test fun legacyOverflowIsRetainedInExpandedList() {
        val old = DailyForecastSettings(data = ForecastDatum.entries.toSet(), titleData = ForecastDatum.entries.toSet())
        val migrated = old.notificationLayout()
        assertTrue(migrated.expanded.isNotEmpty())
        assertTrue(migrated.objects.any { it.type == NotificationObjectType.LOCATION })
        assertTrue(migrated.objects.any { it.type == NotificationObjectType.WIND })
    }

    @Test fun duplicateObjectsRemainIndependentAndExpandedListPreservesOrder() {
        val rain = NotificationObject(NotificationObjectType.RAIN, primary = false)
        val settings = DailyForecastSettings(layout = NotificationLayout.defaults().set(0, rain).set(5, rain).copy(
            expanded = listOf(NotificationObject(NotificationObjectType.WIND), NotificationObject(NotificationObjectType.ADVICE))))
        val value = text(settings)
        assertEquals("80%", value.slotValues[0]!!.text)
        assertEquals(value.slotValues[0], value.slotValues[5])
        assertTrue(value.expandedValues[0].text.contains("m/s"))
        assertTrue(value.expandedValues[1].text.contains("gloves"))
    }

    @Test fun probabilityAloneProducesNoRainEmojiOrWaterproofAdvice() {
        val n = notificationNarrative(forecast(today = 12.0, probability = 100.0), DailyForecastSettings(), day)
        assertFalse(n.emojis.any { it.first == "☔" })
        assertFalse(n.advice.any { it.second == "Waterproofs" })
    }

    @Test fun coldSnowPrecipitationAndWindProduceDistinctBoundedCues() {
        val settings = DailyForecastSettings(layout = NotificationLayout.defaults().set(0, NotificationObject(NotificationObjectType.EMOJI_VIBE, limit = 4)))
        val value = text(settings, forecast(today = 4.0, amount = .25, gust = 12.0, snow = true)).slotValues[0]!!
        assertEquals("❄️☔🧥🌬️", value.text)
        assertTrue(value.description.contains("Snow"))
        val limited = settings.copy(layout = settings.notificationLayout().set(0, NotificationObject(NotificationObjectType.EMOJI_VIBE, limit = 1)))
        assertEquals("❄️", text(limited, forecast(today = 4.0, amount = .25, gust = 12.0, snow = true)).slotValues[0]!!.text)
    }

    @Test fun adviceUsesRealYesterdayDifferenceAndPersonalWetThreshold() {
        val settings = layout(NotificationObjectType.ADVICE)
        val value = text(settings, forecast(today = 4.0, yesterday = 9.0, amount = .25, gust = 12.0)).slotValues[0]!!
        assertEquals("Colder", value.compact)
        assertTrue(value.text.contains("Much colder than yesterday"))
        assertTrue(value.text.contains("pack waterproofs"))
        assertEquals("Much colder than yesterday · add a layer · Wet day · pack waterproofs · Windy · pack a windproof layer", value.text)
        assertFalse(value.text.contains("Cold morning"))
        assertFalse(value.text.contains("recently"))
    }

    @Test fun absentDataNeverInventsDryCalmOrClothingCues() {
        val n = notificationNarrative(null, DailyForecastSettings(), day)
        assertTrue(n.emojis.isEmpty()); assertTrue(n.advice.isEmpty())
        assertEquals("—", text(layout(NotificationObjectType.ADVICE), null).slotValues[0]!!.text)
        assertEquals("—", text(layout(NotificationObjectType.EMOJI_VIBE), null).slotValues[0]!!.text)
    }

    @Test fun partialColdTemperaturesDoNotInventACompleteColdWindow() {
        val f = forecast(today = 4.0).let { f -> f.copy(hours = f.hours.filter { it.end != forecastTimeOn(day, 720) }) }
        val n = notificationNarrative(f, DailyForecastSettings(), day)
        assertTrue(n.emojis.isEmpty()); assertTrue(n.advice.isEmpty())
    }

    @Test fun unitsCanBeHiddenWithoutDroppingNumericValues() {
        val settings = layout(NotificationObjectType.RANGE).let { it.copy(layout = it.notificationLayout().set(0, NotificationObject(NotificationObjectType.RANGE, units = false))) }
        assertEquals("8–8", text(settings).slotValues[0]!!.text)
    }

    @Test fun changingPlacedCalloutTimesChangesComparisonSpan() {
        val parts = listOf(DayPart("A", 600, TemperatureMode.AT_TIME), DayPart("B", 840, TemperatureMode.AT_TIME))
        val slots = List<NotificationObject?>(6) { null }.toMutableList()
        slots[0] = NotificationObject(NotificationObjectType.DAY_PART, parts[0]); slots[4] = NotificationObject(NotificationObjectType.DAY_PART, parts[1])
        slots[5] = NotificationObject(NotificationObjectType.CHANGE)
        val settings = DailyForecastSettings(layout = NotificationLayout(slots))
        assertEquals(parts, settings.calloutParts())
        assertEquals("+4°C", text(settings, forecast(today = 12.0, yesterday = 8.0)).slotValues[5]!!.text)
        assertTrue(text(settings).details.contains("10:00–14:00"))
    }
}

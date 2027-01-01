package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class NotificationEditingTest {
    private val rain = NotificationObject(NotificationObjectType.RAIN, secondary = false, units = false)
    private val time = NotificationObject(NotificationObjectType.DAY_PART,
        DayPart.defaults()[1].copy(minute = 17 * 60 + 25, radius = 180, mode = TemperatureMode.LOWEST))
    private fun layout() = NotificationLayout(listOf(rain, time, null, null, null, null), listOf(time, rain))

    @Test fun changingACopiedWindowQualifiesBothEntriesUntilTheirMethodsDiffer() {
        val low = time.copy(part = time.part.copy(minute = 7 * 60, radius = 120))
        val copied = NotificationLayout.defaults().set(0, low).transfer(0, 6, true)
        assertTrue(copied.distinctWindowLabels().isEmpty())

        val wide = low.copy(part = low.part.copy(radius = 240))
        val changed = copied.edit(6, wide)
        val expected = mapOf(low to "07:00 · Low ±2h", wide to "07:00 · Low ±4h")
        assertEquals(expected, changed.distinctWindowLabels())
        val before = NotificationContent.of(DailyForecastSettings(layout = changed))
        val different = changed.edit(6, wide.copy(part = wide.part.copy(mode = TemperatureMode.RANGE)))
        assertTrue(different.distinctWindowLabels().isEmpty())
        val restored = before.applyTo(DailyForecastSettings(layout = different))
        assertFalse(restored.enabled)
        assertEquals(expected, restored.notificationLayout().distinctWindowLabels())
        try {
            AppLanguage.restore("sv")
            assertEquals(mapOf(low to "07:00 · Lägst ±2h", wide to "07:00 · Lägst ±4h"),
                changed.distinctWindowLabels())
        } finally { AppLanguage.restore("en") }
    }

    @Test fun eachMethodAndTimeGetsItsOwnWindowComparisonAcrossFixedAndExpandedRows() {
        val halfHour = time.copy(part = time.part.copy(radius = 30))
        val average = time.copy(part = time.part.copy(mode = TemperatureMode.AVERAGE))
        val shortAverage = average.copy(part = average.part.copy(radius = 60))
        val later = time.copy(part = time.part.copy(minute = time.part.minute + 1))
        val layout = NotificationLayout(listOf(time, later, null, null, null, halfHour),
            listOf(average, shortAverage, average.copy()))
        assertEquals(mapOf(time to "17:25 · Low ±3h", halfHour to "17:25 · Low ±0.5h",
            average to "17:25 · Avg ±3h", shortAverage to "17:25 · Avg ±1h"), layout.distinctWindowLabels())
        assertTrue(layout.edit(5, null).edit(7, null).distinctWindowLabels().isEmpty())
    }

    @Test fun inactiveWindowsNeverQualifyAnArrangementLabel() {
        val icon = time.copy(part = time.part.copy(temperature = false, radius = 60))
        val instant = time.copy(part = time.part.copy(mode = TemperatureMode.AT_TIME))
        val layout = NotificationLayout(listOf(time, icon, icon.copy(part = icon.part.copy(radius = 30)),
            instant, instant.copy(part = instant.part.copy(radius = 60)), rain.copy(part = time.part.copy(radius = 30))))
        assertTrue(layout.distinctWindowLabels().isEmpty())
    }

    @Test fun hidingCoverageReservesOnlyLostScrollRange() {
        assertEquals(96, coverageSpace(96, 450, 450))
        assertEquals(26, coverageSpace(96, 450, 380))
        assertEquals(0, coverageSpace(96, 450, 354))
        assertEquals(0, coverageSpace(96, 450, 0))
        assertEquals(272, coverageSpace(272, 940, 940))
        // A short bottom sheet must retain its height too, even without any scroll.
        assertEquals(96, coverageSpace(96, 0, 0))
    }

    @Test fun undoIdentifiesAnotherOperationEvenInAnUneditedAddDialog() {
        val left = NotificationEdit.Item(0)
        val add = NotificationEdit.Item(8)
        assertEquals("Catch rain", NotificationEdit.Action.CATCH.labelUnlessLocal(left))
        assertEquals("Expanded reorder", NotificationEdit.Action.REORDER.labelUnlessLocal(add))
        assertEquals("Expanded 2", NotificationEdit.Item(7).labelUnlessLocal(add))
        assertEquals("Title · Left", left.labelUnlessLocal(NotificationEdit.Action.RULES))
        assertNull(left.labelUnlessLocal(NotificationEdit.Item(0)))
        assertNull(NotificationEdit.Action.RULES.labelUnlessLocal(NotificationEdit.Action.RULES))
        try {
            AppLanguage.restore("sv")
            assertEquals("Fånga regn", NotificationEdit.Action.CATCH.labelUnlessLocal(left))
            assertEquals("Rubrik · vänster", left.labelUnlessLocal(add))
        } finally { AppLanguage.restore("en") }
    }

    @Test fun moveIntoEmptySlotKeepsAllOptionsAndClearsOnlySource() {
        val before = layout()
        val after = before.transfer(0, 5, false)
        assertNull(after.slots[0]); assertEquals(rain, after.slots[5])
        assertEquals(before.expanded, after.expanded)
        assertEquals(before.objects.groupingBy { it }.eachCount(), after.objects.groupingBy { it }.eachCount())
    }
    @Test fun occupiedDestinationsSwapWithoutLosingEitherConfiguredObject() {
        val before = layout()
        val after = before.transfer(0, 6, false)
        assertEquals(time, after.slots[0]); assertEquals(rain, after.expanded[0])
        assertEquals(before, after.transfer(6, 0, false))
    }
    @Test fun expandedToEmptySlotRemovesOnlyThatOccurrence() {
        val after = layout().transfer(6, 4, false)
        assertEquals(time, after.slots[4]); assertEquals(listOf(rain), after.expanded)
        assertEquals(time, after.slots[1])
    }
    @Test fun slotToExpandedAppendsCompleteObject() {
        val after = layout().transfer(0, 8, false)
        assertNull(after.slots[0]); assertEquals(listOf(time, rain, rain), after.expanded)
    }
    @Test fun copiedOccurrencesCanBeEditedIndependentlyAndRoundTrip() {
        val copied = layout().transfer(0, 8, true).transfer(1, 4, true)
        val edited = copied.edit(8, rain.copy(units = true)).edit(4, time.copy(part = time.part.copy(minute = 100)))
        val restored = DailyForecastSettings.decode(DailyForecastSettings(layout = edited).encode()).notificationLayout()
        assertEquals(rain, restored.slots[0]); assertEquals(rain, restored.expanded[1])
        assertTrue(restored.expanded[2].units)
        assertEquals(time, restored.slots[1]); assertEquals(100, restored.slots[4]!!.part.minute)
        assertEquals(edited, restored)
    }
    @Test fun copyCannotSilentlyReplaceAnOccupiedPosition() {
        assertThrows(IllegalArgumentException::class.java) { layout().transfer(0, 1, true) }
    }
    @Test fun fullExpandedListStillAllowsReorderingAndRemoval() {
        val full = NotificationLayout(List(6) { null }, List(20) { if (it == 0) time else rain })
        val reordered = full.transfer(6, 26, false)
        assertEquals(time, reordered.expanded.last()); assertEquals(20, reordered.expanded.size)
        assertEquals(19, reordered.edit(6, null).expanded.size)
        assertThrows(IllegalArgumentException::class.java) { full.transfer(6, 26, true) }
    }
    @Test fun repeatedObjectsAreEditedAndRemovedByOccurrence() {
        val before = NotificationLayout(List(6) { rain }, listOf(rain, rain, rain))
        val edited = before.edit(7, time).edit(6, null)
        assertEquals(listOf(time, rain), edited.expanded)
        assertEquals(before.slots, edited.slots)
    }
    @Test fun undoContentKeepsLatestDeliverySettings() {
        val original = DailyForecastSettings(layout=layout())
        val snapshot = NotificationContent.of(original)
        val edited = original.copy(layout=layout().transfer(0, 5, true), enabled=true, minuteOfDay=510)
        val restored = snapshot.applyTo(edited)
        assertEquals(layout(), restored.notificationLayout())
        assertTrue(restored.enabled)
        assertEquals(510, restored.minuteOfDay)
    }
    @Test fun undoRestoresClearedResetAndChangedObjectsWithCompleteOptions() {
        val original = DailyForecastSettings(layout=layout(), cues=NotificationCueRules(wetMm=12), rainStart=420)
        val snapshot = NotificationContent.of(original)
        val cleared = original.copy(layout=layout().edit(0, null).edit(6, rain.copy(type=NotificationObjectType.WIND)))
        assertEquals(NotificationContent.of(original), NotificationContent.of(snapshot.applyTo(cleared)))
        val reset = original.copy(layout=NotificationLayout.defaults(), cues=NotificationCueRules(), rainStart=0)
        assertEquals(NotificationContent.of(original), NotificationContent.of(snapshot.applyTo(reset)))
    }
}

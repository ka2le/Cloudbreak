package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class NotificationEditingTest {
    private val rain = NotificationObject(NotificationObjectType.RAIN, secondary = false, units = false)
    private val time = NotificationObject(NotificationObjectType.DAY_PART,
        DayPart.defaults()[1].copy(minute = 17 * 60 + 25, radius = 180, mode = TemperatureMode.LOWEST))
    private fun layout() = NotificationLayout(listOf(rain, time, null, null, null, null), listOf(time, rain))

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

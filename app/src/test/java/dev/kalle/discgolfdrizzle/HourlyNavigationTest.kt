package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class HourlyNavigationTest {
    private val day=LocalDate.of(2026,10,23)
    private val midnight=day.atStartOfDay(weatherZone).toEpochSecond()

    @Test fun openingAfterHourChangesMovesCurrentHourToSecondColumn() {
        val first=midnight-3600
        val before=hourlyOpeningOffset(midnight+21*3600+26*60,first,113)
        val after=hourlyOpeningOffset(midnight+22*3600+5*60,first,113)
        assertEquals(21*113,before)
        assertEquals(before+113,after)
        val buckets=hourlyBuckets(emptyList(),first,midnight+72*3600)
        assertEquals(midnight+22*3600,buckets[after/113+1].start)
    }

    @Test fun midnightRetainsPreviousDayAsTheFirstColumn() {
        val first=midnight-3600
        val buckets=hourlyBuckets(emptyList(),first,midnight+72*3600)
        assertEquals(0,hourlyOpeningOffset(midnight+5*60,first,113))
        assertEquals(day.minusDays(1),java.time.Instant.ofEpochSecond(buckets[0].start).atZone(weatherZone).toLocalDate())
        assertEquals(midnight,buckets[1].start)
    }

    @Test fun repeatedAutumnHourUsesDifferentUtcColumns() {
        val date=LocalDate.of(2026,10,25)
        val first=date.atStartOfDay(weatherZone).toEpochSecond()-3600
        val repeated=date.atTime(2,30).atZone(weatherZone)
        val early=repeated.withEarlierOffsetAtOverlap().toEpochSecond()
        val late=repeated.withLaterOffsetAtOverlap().toEpochSecond()
        val earlyScroll=hourlyOpeningOffset(early,first,113)
        val lateScroll=hourlyOpeningOffset(late,first,113)
        assertEquals(113,lateScroll-earlyScroll)
        val buckets=hourlyBuckets(emptyList(),first,first+72*3600)
        assertEquals(late/3600*3600,buckets[lateScroll/113+1].start)
    }

    @Test fun unavailableEarlierContextNeverProducesNegativeScroll() {
        assertEquals(0,hourlyOpeningOffset(midnight,midnight,113))
    }
}

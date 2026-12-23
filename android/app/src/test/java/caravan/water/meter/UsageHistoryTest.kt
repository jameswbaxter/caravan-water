package caravan.water.meter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class UsageHistoryTest {
    private val zone = ZoneId.of("Australia/Melbourne")
    private val today = LocalDate.of(2026, 12, 23)

    private fun at(day: Int, hour: Int) =
        LocalDate.of(2026, 12, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun risesAreUsageOnTheLaterSamplesDay() {
        val samples = listOf(
            Sample(at(21, 8), 100),
            Sample(at(21, 20), 112),   // +12 on the 21st
            Sample(at(22, 9), 129),    // +17 on the 22nd
            Sample(at(23, 9), 150),    // +21 on the 23rd
        )
        val days = UsageHistory.daily(samples, today, days = 3, zone = zone)
        assertEquals(listOf(12L, 17L, 21L), days.map { it.litres })
        assertTrue(days.all { it.hasData })
    }

    @Test fun aResetCountsOnlyWhatWasUsedSinceIt() {
        val samples = listOf(
            Sample(at(23, 8), 129),
            Sample(at(23, 9), 0),      // reset: nothing used
            Sample(at(23, 12), 6),     // +6 since the reset
        )
        assertEquals(6L, UsageHistory.daily(samples, today, 1, zone).single().litres)
    }

    @Test fun aResetBetweenReadsCountsTheNewCounter() {
        // Refilled and reset at some point between the two reads, then used 9 L.
        val samples = listOf(Sample(at(22, 20), 180), Sample(at(23, 8), 9))
        assertEquals(9L, UsageHistory.daily(samples, today, 1, zone).single().litres)
    }

    @Test fun daysWithoutReadingsAreMarked() {
        val days = UsageHistory.daily(listOf(Sample(at(23, 8), 10)), today, days = 3, zone = zone)
        assertEquals(listOf(false, false, true), days.map { it.hasData })
        assertEquals(listOf(0L, 0L, 0L), days.map { it.litres })
    }

    @Test fun averageSkipsDaysWithoutReadings() {
        val days = listOf(
            DayUsage(today.minusDays(2), 0, false),
            DayUsage(today.minusDays(1), 20, true),
            DayUsage(today, 10, true),
        )
        assertEquals(15.0, UsageHistory.average(days)!!, 0.001)
        assertNull(UsageHistory.average(days.map { it.copy(hasData = false) }))
        assertFalse(days.first().hasData)
    }
}

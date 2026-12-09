package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowLength
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsDaySelectionTest {
    private val august = LocalDate.of(2026, 8, 14)
    private val december = LocalDate.of(2026, 12, 2)

    @Test
    fun refreshKeepsARepresentedQuietDateAndFallsBackWhenItLeavesTheSnapshot() {
        val quiet = AnalyticsDay(august, 0)
        val active = AnalyticsDay(august.plusDays(1), 25)
        assertEquals(quiet, analyticsDayToInspect(listOf(quiet, active), quiet.date))
        assertEquals(active, analyticsDayToInspect(listOf(active), quiet.date))
        assertEquals(quiet, analyticsDayToInspect(listOf(quiet), null))
        assertNull(analyticsDayToInspect(emptyList(), quiet.date))
    }

    @Test
    fun selectingAnOlderBucketUsesItsLatestActiveOrLatestQuietDate() {
        val bounds = AnalyticsWindowBounds(august, december)
        val days = bounds.dates().map { date ->
            AnalyticsDay(date, if (date in listOf(august, august.plusDays(3), december)) 20 else 0)
        }
        val buckets = analyticsTrendBuckets(days, AnalyticsWindowLength.ONE_YEAR)
        assertEquals(august, buckets.first().start)
        assertEquals(december, buckets.last().endInclusive)
        assertEquals(august.plusDays(3), buckets.first().dateToInspect(days, december))
        assertEquals(august.plusDays(2), buckets.first().dateToInspect(days, august.plusDays(2)))
        assertEquals(LocalDate.of(2026, 9, 30), buckets[1].dateToInspect(days, december))
        assertEquals(december, buckets.last().dateToInspect(days, august))
    }

    @Test
    fun axisContainsLeadingInteriorAndTrailingQuietDateIntervals() {
        val days = listOf(0, 0, 20, 0, 0, 40, 0).mapIndexed { index, minutes ->
            AnalyticsDay(august.plusDays(index.toLong()), minutes)
        }
        assertEquals(listOf(0..1, 3..4, 6..6), analyticsDateGaps(days))
        assertEquals(listOf(0..1), analyticsDateGaps(days.take(2)))
        assertEquals(emptyList<IntRange>(), analyticsDateGaps(days.filter { it.minutes > 0 }))
    }
}

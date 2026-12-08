package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowLength
import java.time.LocalDate

/** Grouped bars retain the represented portion of each calendar week or month. */
internal data class AnalyticsTrendBucket(
    val start: LocalDate,
    val endInclusive: LocalDate,
    val minutes: Int,
    val estimatedMinutes: Int,
) {
    operator fun contains(date: LocalDate): Boolean = date in start..endInclusive

    fun dateToInspect(days: List<AnalyticsDay>, inspected: LocalDate): LocalDate =
        if (inspected in this) inspected
        else days.lastOrNull { it.date in this && it.minutes > 0 }?.date ?: endInclusive
}

internal fun AnalyticsWindowLength.hasGroupedTrend(): Boolean =
    this == AnalyticsWindowLength.NINETY_DAYS || this == AnalyticsWindowLength.ONE_YEAR

internal fun analyticsTrendBuckets(
    days: List<AnalyticsDay>,
    length: AnalyticsWindowLength,
): List<AnalyticsTrendBucket> {
    val buckets = if (length.hasGroupedTrend()) {
        days.groupBy { day ->
            if (length == AnalyticsWindowLength.ONE_YEAR) day.date.withDayOfMonth(1)
            else day.date.minusDays((day.date.dayOfWeek.value - 1).toLong())
        }.values
    } else {
        days.map { listOf(it) }
    }
    return buckets.map { group ->
        AnalyticsTrendBucket(
            start = group.first().date,
            endInclusive = group.last().date,
            minutes = group.sumOf { it.minutes },
            estimatedMinutes = group.sumOf { it.estimatedMinutes },
        )
    }
}

internal fun analyticsDayToInspect(days: List<AnalyticsDay>, inspected: LocalDate?): AnalyticsDay? =
    days.firstOrNull { it.date == inspected } ?: days.lastOrNull { it.minutes > 0 } ?: days.lastOrNull()

/** Indices on the daily axis, including omitted intervals at either end. */
internal fun analyticsDateGaps(days: List<AnalyticsDay>): List<IntRange> = buildList {
    var start = -1
    days.forEachIndexed { index, day ->
        if (day.minutes == 0 && start == -1) start = index
        if (day.minutes > 0 && start != -1) {
            add(start until index)
            start = -1
        }
    }
    if (start != -1) add(start..days.lastIndex)
}

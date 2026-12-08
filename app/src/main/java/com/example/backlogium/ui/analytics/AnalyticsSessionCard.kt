package com.example.backlogium.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.Clock
import compose.icons.tablericons.GridDots
import compose.icons.tablericons.LayoutGrid
import compose.icons.tablericons.LayoutList
import compose.icons.tablericons.Moon
import compose.icons.tablericons.Sun
import compose.icons.tablericons.BrightnessDown
import compose.icons.tablericons.Sunset
import compose.icons.tablericons.TrendingUp
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun AnalyticsSessionCard(state: AnalyticsUiState) {
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    val sessions = state.sessionInsights
    val matrix = state.clockMatrix
    AnalyticsPanel {
        AnalyticsCardTitle(stringResource(R.string.analytics_session_insights), TablerIcons.Clock)
        if (sessions.sessionCount == 0 && matrix.cells.isEmpty()) {
            AnalyticsDetailNote(stringResource(
                if (state.timeOfDayUnavailable) R.string.analytics_time_of_day_unavailable else R.string.analytics_no_finalized_sessions,
            ))
            return@AnalyticsPanel
        }
        if (sessions.sessionCount == 0) {
            AnalyticsDetailNote(stringResource(if (state.finalizedSessionStatsUnavailable) R.string.analytics_session_timing_unavailable
                else R.string.analytics_no_finalized_sessions))
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AnalyticsMetric(
                    stringResource(R.string.analytics_finished_sessions), UiFormat.count(sessions.sessionCount),
                    TablerIcons.Check, Modifier.weight(1f).fillMaxHeight(), compact = true,
                )
                AnalyticsMetric(
                    stringResource(R.string.analytics_average_session), UiFormat.minutes(sessions.averageMinutes),
                    TablerIcons.Clock, Modifier.weight(1f).fillMaxHeight(), compact = true,
                )
                AnalyticsMetric(
                    stringResource(R.string.analytics_record_session), UiFormat.minutes(sessions.longestMinutes),
                    TablerIcons.TrendingUp, Modifier.weight(1f).fillMaxHeight(), compact = true,
                )
            }
            ProvenanceDisclosure(ProvenanceFigure.SESSIONS, stringResource(R.string.analytics_session_insights))
        }

        if (matrix.cells.isEmpty()) {
            AnalyticsDetailNote(stringResource(if (state.timeOfDayUnavailable) R.string.analytics_time_of_day_unavailable else R.string.analytics_clock_empty))
        } else {
            SessionClockMatrix(state)
        }

        if (sessions.sessionCount > 0) {
            AnalyticsDisclosure(expanded, R.string.analytics_show_session_details, R.string.analytics_hide_session_details) {
                expanded = !expanded
            }
            if (expanded) SessionLengthChart(sessions)
        }
    }
}

@Composable
private fun SessionLengthChart(sessions: SessionInsights) {
    AnalyticsDetailSection(stringResource(R.string.analytics_session_lengths)) {
        sessions.medianMinutes?.let { median ->
            val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
            AnalyticsDetailRow(
                stringResource(R.string.analytics_median_duration),
                stringResource(R.string.analytics_axis_minutes, number.format(median)),
            )
        }
        val labels = listOf(
            R.string.analytics_session_under_30, R.string.analytics_session_30_59,
            R.string.analytics_session_60_119, R.string.analytics_session_120_plus,
        )
        val max = sessions.durationBuckets.maxOrNull()?.coerceAtLeast(1) ?: 1
        labels.zip(sessions.durationBuckets).forEach { (label, count) ->
            AnalyticsDetailRow(stringResource(label), UiFormat.count(count))
            AnalyticsMeter(count.toFloat() / max)
        }
        ProvenanceDisclosure(ProvenanceFigure.SESSIONS, stringResource(R.string.analytics_session_lengths))
    }
}

@Composable
private fun SessionClockMatrix(state: AnalyticsUiState) {
    val matrix = state.clockMatrix
    val cells = matrix.cells.associateBy { it.weekday to it.bucket }
    val max = matrix.cells.maxOf { it.minutes }.toFloat().coerceAtLeast(1f)
    val locale = Locale.getDefault()
    val buckets = TimeOfDayBucket.entries
    val labels = buckets.map { clockLabel(it) }
    val colors = MaterialTheme.colorScheme
    var textValues by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    HorizontalDivider(color = colors.surfaceVariant)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AnalyticsCardTitle(stringResource(R.string.analytics_clock_title), TablerIcons.GridDots, Modifier.weight(1f))
        IconButton(onClick = { textValues = !textValues }) {
            Icon(
                if (textValues) TablerIcons.LayoutGrid else TablerIcons.LayoutList,
                stringResource(if (textValues) R.string.analytics_hide_clock_values else R.string.analytics_show_clock_values),
            )
        }
    }
    ProvenanceDisclosure(ProvenanceFigure.TIME_OF_DAY, stringResource(R.string.analytics_clock_title)) {
        AnalyticsDetailNote(stringResource(R.string.analytics_session_start_attribution))
    }
    if (textValues) {
        AnalyticsDetailNote(stringResource(R.string.analytics_clock_basis, state.insightsZone.id))
        val ranges = listOf(R.string.analytics_clock_morning_hours, R.string.analytics_clock_afternoon_hours,
            R.string.analytics_clock_evening_hours, R.string.analytics_clock_night_hours)
        labels.zip(ranges).forEach { (label, range) -> AnalyticsDetailRow(label, stringResource(range)) }
        DayOfWeek.entries.forEach { day ->
            AnalyticsDetailSection(day.getDisplayName(TextStyle.FULL, locale)) {
                buckets.forEachIndexed { index, bucket ->
                    AnalyticsDetailRow(
                        labels[index],
                        stringResource(R.string.analytics_axis_minutes, UiFormat.count(cells[day to bucket]?.minutes ?: 0)),
                        Modifier.testTag("analytics-clock-${day.name}-${bucket.name}"),
                    )
                }
            }
        }
        matrix.dominant?.let { dominant ->
            AnalyticsDetailNote(stringResource(R.string.analytics_clock_dominant,
                dominant.weekday.getDisplayName(TextStyle.FULL, locale), labels[dominant.bucket.ordinal]))
        }
        return
    }

    val headers = listOf(R.string.analytics_morning_short, R.string.analytics_afternoon_short, R.string.analytics_evening_short, R.string.analytics_night)
    val icons = listOf(TablerIcons.BrightnessDown, TablerIcons.Sun, TablerIcons.Sunset, TablerIcons.Moon)
    val peak = state.timeOfDayPattern.peakBucket
    val weekdayStyle = MaterialTheme.typography.labelMedium
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().testTag("analytics-clock-headers"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f))
            buckets.forEachIndexed { index, bucket ->
                val label = labels[index]
                val tint = if (bucket == peak) colors.primary else colors.onSurfaceVariant
                Column(
                    Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = label
                        heading()
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(icons[index], contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
                    Text(stringResource(headers[index]), style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center, color = tint)
                }
            }
        }
        DayOfWeek.entries.forEach { day ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dayLabel = day.getDisplayName(TextStyle.FULL, locale)
                Text(day.getDisplayName(TextStyle.SHORT, locale), Modifier.weight(1f),
                    style = weekdayStyle, color = colors.onSurfaceVariant)
                buckets.forEachIndexed { index, bucket ->
                    val cell = cells[day to bucket]
                    val minutes = cell?.minutes ?: 0
                    val description = stringResource(R.string.analytics_clock_cell, dayLabel, labels[index], UiFormat.count(minutes))
                    val shape = RoundedCornerShape(5.dp)
                    val fill = if (minutes > 0) lerp(colors.surfaceVariant, colors.primary, 0.20f + 0.80f * minutes / max)
                    else colors.surfaceVariant
                    Box(
                        Modifier.weight(1f).height(21.dp).clip(shape).background(fill)
                            .border(1.dp, if (cell != null && cell == matrix.dominant) colors.onSurface else Color.Transparent, shape)
                            .clearAndSetSemantics { contentDescription = description },
                    )
                }
            }
        }
    }
    peak?.let {
        Text(stringResource(R.string.analytics_peak_time, clockLabel(it)),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
    AnalyticsDetailNote(pluralStringResource(R.plurals.analytics_clock_coverage, matrix.activeDates,
        UiFormat.count(matrix.cells.sumOf { it.minutes }), UiFormat.count(matrix.activeDates)))
}

@Composable
private fun clockLabel(bucket: TimeOfDayBucket): String = stringResource(when (bucket) {
    TimeOfDayBucket.MORNING -> R.string.analytics_morning
    TimeOfDayBucket.AFTERNOON -> R.string.analytics_afternoon
    TimeOfDayBucket.EVENING -> R.string.analytics_evening
    TimeOfDayBucket.NIGHT -> R.string.analytics_night
})

package com.example.backlogium.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun AnalyticsSessionCard(state: AnalyticsUiState, scope: String) {
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.analytics_session_insights),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(scope, Modifier.testTag("analytics-advanced-clock-scope"), style = MaterialTheme.typography.bodySmall)

            val sessions = state.sessionInsights
            if (sessions.sessionCount == 0) {
                Text(stringResource(if (state.finalizedSessionStatsUnavailable) R.string.analytics_session_timing_unavailable
                    else R.string.analytics_no_finalized_sessions))
            } else {
                Text(
                    pluralStringResource(R.plurals.analytics_finalized_session_count, sessions.sessionCount, UiFormat.count(sessions.sessionCount)),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(stringResource(R.string.analytics_average_session_value, UiFormat.localizedMinutes(sessions.averageMinutes)))
                Text(stringResource(R.string.analytics_longest_session_value, UiFormat.localizedMinutes(sessions.longestMinutes)))
            }

            val matrix = state.clockMatrix
            if (matrix.cells.isEmpty()) {
                Text(stringResource(if (state.timeOfDayUnavailable) R.string.analytics_time_of_day_unavailable else R.string.analytics_clock_empty))
            } else {
                state.timeOfDayPattern.peakBucket?.let { peak ->
                    Text(stringResource(R.string.analytics_peak_time, clockLabel(peak)), fontWeight = FontWeight.SemiBold)
                }
                Text(
                    pluralStringResource(R.plurals.analytics_clock_coverage, matrix.activeDates,
                        UiFormat.count(matrix.cells.sumOf { it.minutes }), UiFormat.count(matrix.activeDates)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (sessions.sessionCount > 0 || matrix.cells.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.analytics_hide_session_details else R.string.analytics_show_session_details))
                }
            }
            if (expanded && sessions.sessionCount > 0) {
                AnalyticsDetailSection(stringResource(R.string.analytics_session_lengths)) {
                    sessions.medianMinutes?.let { median ->
                        val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                        AnalyticsDetailRow(
                            stringResource(R.string.analytics_median_duration),
                            stringResource(R.string.analytics_axis_minutes, number.format(median)),
                        )
                    }
                    val labels = listOf(R.string.analytics_session_under_30, R.string.analytics_session_30_59,
                        R.string.analytics_session_60_119, R.string.analytics_session_120_plus)
                    labels.zip(sessions.durationBuckets).forEach { (label, count) ->
                        AnalyticsDetailRow(stringResource(label),
                            pluralStringResource(R.plurals.analytics_finalized_session_count, count, UiFormat.count(count)))
                    }
                }
            }
            if (expanded && matrix.cells.isNotEmpty()) {
                AnalyticsDetailSection(stringResource(R.string.analytics_clock_title)) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_session_start_attribution))
                    SessionClockMatrix(state)
                }
            }
        }
    }
}

@Composable
private fun SessionClockMatrix(state: AnalyticsUiState) {
    val matrix = state.clockMatrix
    val cells = matrix.cells.associateBy { it.weekday to it.bucket }
    val max = matrix.cells.maxOf { it.minutes }.toFloat()
    val locale = Locale.getDefault()
    val buckets = TimeOfDayBucket.entries
    val labels = buckets.map { clockLabel(it) }
    var textValues by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    TextButton(onClick = { textValues = !textValues }) {
        Text(stringResource(if (textValues) R.string.analytics_hide_clock_values else R.string.analytics_show_clock_values))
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
        return
    }

    val headers = listOf(R.string.analytics_morning_short, R.string.analytics_afternoon_short, R.string.analytics_evening_short, R.string.analytics_night)
    val peak = state.timeOfDayPattern.peakBucket
    Row(Modifier.fillMaxWidth().testTag("analytics-clock-headers"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        buckets.forEachIndexed { index, bucket ->
            val minutes = matrix.cells.filter { it.bucket == bucket }.sumOf { it.minutes }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val label = labels[index]
                Text(
                    stringResource(headers[index]),
                    Modifier.clearAndSetSemantics { contentDescription = label
                        heading() },
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    UiFormat.count(minutes),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (bucket == peak) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    DayOfWeek.entries.forEach { day ->
        val dayLabel = day.getDisplayName(TextStyle.FULL, locale)
        Text(dayLabel, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            buckets.forEachIndexed { index, bucket ->
                val minutes = cells[day to bucket]?.minutes ?: 0
                val description = stringResource(R.string.analytics_clock_cell, dayLabel, labels[index], UiFormat.count(minutes))
                Box(
                    Modifier.weight(1f).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f + 0.42f * minutes / max))
                        .padding(vertical = 6.dp).semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(UiFormat.count(minutes), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
    matrix.dominant?.let { dominant ->
        Text(
            stringResource(R.string.analytics_clock_dominant, dominant.weekday.getDisplayName(TextStyle.FULL, locale),
                labels[dominant.bucket.ordinal]),
            style = MaterialTheme.typography.bodySmall,
        )
    }

}

@Composable
private fun clockLabel(bucket: TimeOfDayBucket): String = stringResource(when (bucket) {
    TimeOfDayBucket.MORNING -> R.string.analytics_morning
    TimeOfDayBucket.AFTERNOON -> R.string.analytics_afternoon
    TimeOfDayBucket.EVENING -> R.string.analytics_evening
    TimeOfDayBucket.NIGHT -> R.string.analytics_night
})

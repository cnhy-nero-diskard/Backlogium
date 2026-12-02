package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat

@Composable
internal fun CorePlayInsights(state: AnalyticsUiState, scope: String, snapshot: AnalyticsOverviewSnapshot) {
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    var showMethodology by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.analytics_core_insights), style = MaterialTheme.typography.titleMedium)
            Text(scope, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.analytics_distinct_games, state.variety.distinctGames))
            if (snapshot.activeDays > 0) {
                Text(stringResource(R.string.analytics_daily_average_value, UiFormat.localizedMinutes(snapshot.averageMinutes)))
            }
            val focus = state.focusShare
            Text(if (focus.visibleMinutes > 0) {
                stringResource(R.string.analytics_focus_share, UiFormat.count(focus.minutes), UiFormat.count(focus.visibleMinutes))
            } else stringResource(R.string.analytics_focus_unavailable))

            HorizontalDivider()
            Text(stringResource(R.string.analytics_window_quest_outcomes), style = MaterialTheme.typography.titleSmall)
            val available = state.questOutcomesAvailableDayCount
            val missing = state.questOutcomesUnavailableDayCount
            Text(if (available > 0) {
                stringResource(R.string.analytics_window_quest_count, UiFormat.count(state.questMetDaysCount), UiFormat.count(available))
            } else stringResource(R.string.analytics_window_quest_unavailable))
            if (missing > 0) {
                Text(pluralStringResource(R.plurals.analytics_quest_outcomes_unavailable, missing, UiFormat.count(missing)),
                    style = MaterialTheme.typography.bodySmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.hasData || state.comparison != null) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(stringResource(if (expanded) R.string.analytics_hide_play_details else R.string.analytics_show_play_details))
                    }
                }
                TextButton(onClick = { showMethodology = true }) {
                    Text(stringResource(R.string.analytics_measurement_title))
                }
            }
            if (expanded) {
                if (state.variety.firstRecorded.isNotEmpty()) {
                    AnalyticsDetailSection(stringResource(R.string.analytics_first_recorded)) {
                        state.variety.firstRecorded.forEach { Text(insightsGameName(state, it)) }
                    }
                }
                if (state.variety.returned.isNotEmpty()) {
                    AnalyticsDetailSection(stringResource(R.string.analytics_returned)) {
                        state.variety.returned.forEach { Text(insightsGameName(state, it)) }
                    }
                }

                val quest = state.activeQuestConsistency
                if (quest.availableDays > 0 || quest.unavailableDays > 0) {
                    AnalyticsDetailSection(stringResource(R.string.analytics_active_quest_days)) {
                        if (quest.availableDays > 0) {
                            AnalyticsDetailRow(
                                stringResource(R.string.analytics_active_quest_consistency),
                                stringResource(R.string.analytics_hits_of_attempts, UiFormat.count(quest.metDays), UiFormat.count(quest.availableDays)),
                            )
                        }
                        if (quest.unavailableDays > 0) {
                            AnalyticsDetailRow(stringResource(R.string.analytics_missing_quest_results), UiFormat.count(quest.unavailableDays))
                        }
                    }
                }
                if (snapshot.familySharedMinutes > 0) {
                    AnalyticsDetailRow(stringResource(R.string.analytics_family_shared_observed), UiFormat.localizedMinutes(snapshot.familySharedMinutes))
                }
                state.comparison?.let { ComparisonDetails(it) }
            }
        }
    }
    if (showMethodology) AlertDialog(
        onDismissRequest = { showMethodology = false },
        title = { Text(stringResource(R.string.analytics_measurement_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AnalyticsDetailSection(stringResource(R.string.analytics_measurement_playtime)) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_measurement_playtime_note))
                }
                AnalyticsDetailSection(stringResource(R.string.analytics_measurement_focus)) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_measurement_focus_note))
                }
                AnalyticsDetailSection(stringResource(R.string.analytics_window_quest_outcomes)) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_measurement_quest_note))
                    AnalyticsDetailNote(stringResource(R.string.analytics_measurement_active_note))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { showMethodology = false }) { Text(stringResource(android.R.string.ok)) }
        },
    )
}

@Composable
private fun ComparisonDetails(comparison: AnalyticsComparison) {
    AnalyticsDetailSection(stringResource(R.string.analytics_play_comparison)) {
        listOf(comparison.currentBounds to comparison.current, comparison.previousBounds to comparison.previous)
            .forEach { (bounds, facts) ->
                AnalyticsDetailRow(
                    UiFormat.dateRange(bounds.start, bounds.endInclusive),
                    UiFormat.localizedMinutes(facts.minutes),
                    caption = stringResource(R.string.analytics_play_comparison_days,
                        UiFormat.count(facts.activeDays), UiFormat.count(facts.distinctGames)),
                )
            }
        comparison.minutesChangePercent?.let { change ->
            val number = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 }
            AnalyticsDetailRow(stringResource(R.string.analytics_minutes_change), number.format(change / 100))
        }
    }
}

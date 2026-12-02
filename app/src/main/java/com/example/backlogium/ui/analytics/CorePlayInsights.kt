package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.Help
import compose.icons.tablericons.Target
import java.text.NumberFormat

@Composable
internal fun CorePlayInsights(state: AnalyticsUiState, scope: String, snapshot: AnalyticsOverviewSnapshot) {
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    var showMethodology by rememberSaveable(state.accountId) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.analytics_core_insights),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    AnalyticsDetailNote(scope)
                }
                IconButton(onClick = { showMethodology = true }) {
                    Icon(TablerIcons.Help, stringResource(R.string.analytics_measurement_title), Modifier.size(20.dp))
                }
            }
            AnalyticsDetailRow(
                stringResource(R.string.analytics_games_played),
                UiFormat.count(state.variety.distinctGames),
                icon = TablerIcons.DeviceGamepad,
            )
            if (snapshot.activeDays > 0) AnalyticsDetailRow(
                stringResource(R.string.analytics_daily_average),
                UiFormat.localizedMinutes(snapshot.averageMinutes),
                icon = TablerIcons.Clock,
            )
            val focus = state.focusShare
            AnalyticsDetailRow(
                stringResource(R.string.analytics_current_focus),
                if (focus.visibleMinutes > 0) {
                    stringResource(R.string.analytics_focus_share, UiFormat.count(focus.minutes), UiFormat.count(focus.visibleMinutes))
                } else stringResource(R.string.analytics_focus_unavailable),
                Modifier.testTag("analytics-focus-share"),
                icon = TablerIcons.Target,
            )

            HorizontalDivider()
            val available = state.questOutcomesAvailableDayCount
            val missing = state.questOutcomesUnavailableDayCount
            AnalyticsDetailRow(
                label = stringResource(if (available > 0) R.string.analytics_quests_met else R.string.analytics_window_quest_outcomes),
                value = if (available > 0) {
                    stringResource(R.string.analytics_hits_of_attempts, UiFormat.count(state.questMetDaysCount), UiFormat.count(available))
                } else stringResource(R.string.analytics_window_quest_unavailable),
                modifier = Modifier.testTag("analytics-quest-results"),
                caption = when {
                    available > 0 && missing > 0 -> stringResource(R.string.analytics_quest_result_coverage, UiFormat.count(missing))
                    available > 0 -> stringResource(R.string.analytics_quest_result_days)
                    missing > 0 -> pluralStringResource(R.plurals.analytics_quest_outcomes_unavailable, missing, UiFormat.count(missing))
                    else -> null
                },
                icon = TablerIcons.CircleCheck,
            )
            if (state.hasData || state.comparison != null) {
                AnalyticsDisclosure(
                    expanded, R.string.analytics_show_play_details, R.string.analytics_hide_play_details,
                ) { expanded = !expanded }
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
                                stringResource(R.string.analytics_quests_met),
                                stringResource(R.string.analytics_hits_of_attempts, UiFormat.count(quest.metDays), UiFormat.count(quest.availableDays)),
                                Modifier.testTag("analytics-active-quest-results"),
                                caption = stringResource(R.string.analytics_quest_result_days),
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
        title = { Text(stringResource(R.string.analytics_measurement_title), style = MaterialTheme.typography.titleLarge) },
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
                    UiFormat.minutes(facts.minutes),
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

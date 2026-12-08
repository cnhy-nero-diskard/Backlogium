package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.Help
import compose.icons.tablericons.ChartBar
import compose.icons.tablericons.Target
import java.text.NumberFormat

@Composable
internal fun CorePlayInsights(state: AnalyticsUiState, snapshot: AnalyticsOverviewSnapshot) {
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    var showMethodology by rememberSaveable(state.accountId) { mutableStateOf(false) }
    AnalyticsPanel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AnalyticsCardTitle(stringResource(R.string.analytics_core_insights), TablerIcons.ChartBar, Modifier.weight(1f))
            IconButton(onClick = { showMethodology = true }) {
                Icon(TablerIcons.Help, stringResource(R.string.analytics_measurement_title), Modifier.size(20.dp))
            }
        }
        if (snapshot.activeDays > 0 || state.variety.distinctGames > 0) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnalyticsMetric(
                    stringResource(R.string.analytics_games_played), UiFormat.count(state.variety.distinctGames),
                    TablerIcons.DeviceGamepad, Modifier.weight(1f).fillMaxHeight(),
                    provenance = ProvenanceFigure.ACTIVITY,
                )
                if (snapshot.activeDays > 0) AnalyticsMetric(
                    stringResource(R.string.analytics_daily_average), UiFormat.minutes(snapshot.averageMinutes),
                    TablerIcons.Clock, Modifier.weight(1f).fillMaxHeight().testTag("analytics-daily-average"),
                    provenance = ProvenanceFigure.ACTIVITY,
                ) {
                    if (snapshot.estimatedMinutes > 0) AnalyticsDetailNote(
                        stringResource(
                            R.string.analytics_period_estimate_caption,
                            UiFormat.localizedMinutes(snapshot.estimatedMinutes),
                        ),
                    )
                }
            }
        }
        FocusAndQuestMetrics(state)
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
                            provenance = ProvenanceFigure.QUEST,
                        )
                    }
                    if (quest.unavailableDays > 0) {
                        AnalyticsDetailRow(stringResource(R.string.analytics_missing_quest_results), UiFormat.count(quest.unavailableDays),
                            provenance = ProvenanceFigure.QUEST)
                    }
                }
            }
            if (snapshot.familySharedMinutes > 0) {
                AnalyticsDetailRow(
                    stringResource(R.string.analytics_family_shared_observed),
                    UiFormat.localizedMinutes(snapshot.familySharedMinutes),
                    provenance = ProvenanceFigure.SHARED_PLAYTIME,
                    evidence = state.familySharedProvenance,
                )
            }
            state.comparison?.let { ComparisonDetails(it) }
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
private fun FocusAndQuestMetrics(state: AnalyticsUiState) {
    val focus = state.focusShare
    val focusFraction = if (focus.visibleMinutes > 0) focus.minutes.toDouble() / focus.visibleMinutes else 0.0
    val available = state.questOutcomesAvailableDayCount
    val missing = state.questOutcomesUnavailableDayCount
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnalyticsMetric(
            stringResource(R.string.analytics_current_focus),
            if (focus.visibleMinutes > 0) UiFormat.percent(focusFraction)
            else stringResource(R.string.analytics_focus_unavailable),
            TablerIcons.Target,
            Modifier.weight(1f).fillMaxHeight().testTag("analytics-focus-share"),
            provenance = ProvenanceFigure.FOCUS_SHARE,
        ) {
            if (focus.visibleMinutes > 0) {
                AnalyticsMeter(focusFraction.toFloat(), trackColor = MaterialTheme.colorScheme.surface)
                AnalyticsDetailNote(stringResource(R.string.analytics_focus_share, UiFormat.count(focus.minutes), UiFormat.count(focus.visibleMinutes)))
                ProvenanceDisclosure(ProvenanceFigure.CURRENT_FOCUS, stringResource(R.string.analytics_current_focus),
                    value = UiFormat.localizedMinutes(focus.minutes))
            }
        }
        AnalyticsMetric(
            stringResource(if (available > 0) R.string.analytics_quests_met else R.string.analytics_window_quest_outcomes),
            if (available > 0) {
                stringResource(R.string.analytics_hits_of_attempts, UiFormat.count(state.questMetDaysCount), UiFormat.count(available))
            } else stringResource(R.string.analytics_window_quest_unavailable),
            TablerIcons.CircleCheck,
            Modifier.weight(1f).fillMaxHeight().testTag("analytics-quest-results"),
            provenance = ProvenanceFigure.QUEST,
        ) {
            if (available > 0) {
                AnalyticsMeter(state.questMetDaysCount.toFloat() / available, trackColor = MaterialTheme.colorScheme.surface)
            }
            val coverage = when {
                available > 0 && missing > 0 -> stringResource(R.string.analytics_quest_result_coverage, UiFormat.count(missing))
                available > 0 -> stringResource(R.string.analytics_quest_result_days)
                missing > 0 -> pluralStringResource(R.plurals.analytics_quest_outcomes_unavailable, missing, UiFormat.count(missing))
                else -> null
            }
            coverage?.let { AnalyticsDetailNote(it) }
        }
    }
}

@Composable
private fun ComparisonDetails(comparison: AnalyticsComparison) {
    AnalyticsDetailSection(stringResource(R.string.analytics_play_comparison)) {
        val includesEstimates = comparison.current.estimatedMinutes > 0 || comparison.previous.estimatedMinutes > 0
        val max = maxOf(comparison.current.minutes, comparison.previous.minutes, 1)
        listOf(comparison.currentBounds to comparison.current, comparison.previousBounds to comparison.previous)
            .forEach { (bounds, facts) ->
                val daysCaption = stringResource(
                    R.string.analytics_play_comparison_days,
                    UiFormat.count(facts.activeDays), UiFormat.count(facts.distinctGames),
                )
                val caption = if (facts.estimatedMinutes > 0) {
                    "$daysCaption · ${stringResource(
                        R.string.analytics_period_estimate_caption,
                        UiFormat.localizedMinutes(facts.estimatedMinutes),
                    )}"
                } else daysCaption
                AnalyticsDetailRow(
                    UiFormat.dateRange(bounds.start, bounds.endInclusive),
                    UiFormat.minutes(facts.minutes),
                    caption = caption,
                    provenance = ProvenanceFigure.PLAYTIME,
                    evidence = facts.provenance,
                )
                AnalyticsMeter(
                    facts.minutes.toFloat() / max,
                    estimated = facts.estimatedMinutes.toFloat() / max,
                )
            }
        comparison.minutesChangePercent?.let { change ->
            val number = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 }
            AnalyticsDetailRow(
                stringResource(R.string.analytics_minutes_change),
                number.format(change / 100),
                caption = if (includesEstimates) stringResource(R.string.analytics_comparison_estimate_note) else null,
                provenance = ProvenanceFigure.COMPARISON,
            )
        }
    }
}

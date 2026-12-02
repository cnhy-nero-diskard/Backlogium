package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.backlogium.R
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat

@Composable
internal fun CorePlayInsights(state: AnalyticsUiState) {
    val percent = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.analytics_core_insights), style = MaterialTheme.typography.titleSmall)
            state.comparison?.let { comparison ->
                var expanded by rememberSaveable(state.window) { mutableStateOf(false) }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.analytics_hide_comparison else R.string.analytics_show_comparison))
                }
                if (expanded) {
                    listOf(comparison.currentBounds to comparison.current, comparison.previousBounds to comparison.previous)
                        .forEach { (bounds, facts) ->
                            val dates = stringResource(R.string.analytics_represented_dates,
                                UiFormat.date(bounds.start), UiFormat.date(bounds.endInclusive))
                            Text(stringResource(R.string.analytics_period_facts, dates, UiFormat.count(facts.minutes),
                                facts.activeDays, facts.distinctGames))
                        }
                    comparison.minutesChangePercent?.let { change ->
                        Text(stringResource(R.string.analytics_minutes_change, percent.format(change)))
                    }
                }
            }
            Text(stringResource(R.string.analytics_distinct_games, state.variety.distinctGames))
            fun names(ids: List<Long>) = ids.joinToString { id ->
                state.gamesByDate.values.flatten().firstOrNull { it.appId == id }?.name
                    ?: state.topGames.firstOrNull { it.appId == id }?.name ?: "App $id"
            }
            if (state.variety.firstRecorded.isNotEmpty()) Text(stringResource(R.string.analytics_first_recorded, names(state.variety.firstRecorded)))
            if (state.variety.returned.isNotEmpty()) Text(stringResource(R.string.analytics_returned, names(state.variety.returned)))
            state.playMix.forEach { share ->
                val name = share.appId?.let { id -> state.topGames.firstOrNull { it.appId == id }?.name ?: "App $id" }
                    ?: stringResource(R.string.analytics_remaining_games)
                Text(stringResource(R.string.analytics_play_share, name, UiFormat.count(share.minutes), percent.format(share.percent)))
            }
            val focus = state.focusShare
            Text(stringResource(R.string.analytics_focus_share, UiFormat.count(focus.minutes), UiFormat.count(focus.visibleMinutes)))
            val quest = state.activeQuestConsistency
            Text(stringResource(R.string.analytics_active_quest_consistency, quest.metDays, quest.availableDays, quest.unavailableDays))
            state.sessionInsights.medianMinutes?.let { median ->
                Text(stringResource(R.string.analytics_median_duration, percent.format(median)))
                val labels = listOf(R.string.analytics_session_under_30, R.string.analytics_session_30_59,
                    R.string.analytics_session_60_119, R.string.analytics_session_120_plus)
                labels.zip(state.sessionInsights.durationBuckets).forEach { (label, count) ->
                    Text(stringResource(label, count))
                }
            }
        }
    }
}

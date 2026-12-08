package com.example.backlogium.ui.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Award
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Trophy
import java.text.NumberFormat
import java.time.Instant

@Composable
internal fun AdvancedPlayInsights(state: AnalyticsUiState, scope: String) {
    AnalyticsPanel {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.analytics_period_highlights),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(scope, Modifier.testTag("analytics-insights-scope"), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GenreInsights(state)
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        AchievementInsights(state, scope)
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        RecordInsights(state)
    }
}

@Composable
private fun AchievementInsights(state: AnalyticsUiState, scope: String) {
    val activity = state.achievementActivity
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    InsightHeader(
        title = stringResource(R.string.analytics_achievement_activity),
        icon = TablerIcons.Trophy,
        summary = pluralStringResource(R.plurals.analytics_period_unlocks, activity.unlocks.size, UiFormat.count(activity.unlocks.size)),
        expanded = expanded,
        action = stringResource(if (expanded) R.string.analytics_hide_achievements else R.string.analytics_show_achievements),
        modifier = Modifier.testTag("analytics-achievement-unlocks"),
        onClick = { expanded = !expanded },
    )
    ProvenanceDisclosure(ProvenanceFigure.UNLOCK_COUNTS, stringResource(R.string.analytics_achievement_activity),
        value = UiFormat.count(activity.unlocks.size))
    if (activity.unlocks.isNotEmpty()) {
        if (!expanded) AnalyticsDetailNote(stringResource(R.string.analytics_rarity_breakdown))
        AnalyticsRarityBar(activity.rarity, unknown = activity.missingRarity)
        ProvenanceDisclosure(ProvenanceFigure.RARITY_TIERS, stringResource(R.string.analytics_rarity_breakdown))
    }
    if (expanded) {
        AnalyticsDetailSection(stringResource(R.string.analytics_rarity_breakdown)) {
            if (activity.unlocks.isEmpty()) AnalyticsDetailNote(stringResource(R.string.analytics_no_dated_unlocks))
            RarityTier.entries.forEach { tier ->
                activity.rarity[tier]?.let {
                    AnalyticsDetailRow(analyticsRarityLabel(tier), UiFormat.count(it),
                        modifier = Modifier.testTag("analytics-unlocks-rarity-${tier.name}"),
                        dot = MaterialTheme.colorScheme.rarityHalo(tier))
                }
            }
            if (activity.missingRarity > 0) {
                AnalyticsDetailRow(stringResource(R.string.analytics_unlock_rarity_unavailable), UiFormat.count(activity.missingRarity))
            }
        }
        AnalyticsDetailSection(stringResource(R.string.analytics_dated_completions, UiFormat.count(activity.completions.size))) {
            ProvenanceDisclosure(ProvenanceFigure.COMPLETIONS,
                stringResource(R.string.analytics_dated_completions, UiFormat.count(activity.completions.size)))
            if (activity.completions.isNotEmpty()) {
                activity.completions.forEach {
                    AnalyticsDetailRow(insightsGameName(state, it.appId), caption = insightsDate(state, it.observedAt))
                }
                AnalyticsDetailNote(stringResource(R.string.analytics_achievement_scope_note))
            }
        }
        AnalyticsDetailSection(stringResource(R.string.analytics_unlock_change)) {
            val previous = state.comparison?.previousBounds
            when {
                previous == null -> AnalyticsDetailNote(stringResource(R.string.analytics_earlier_period_unavailable))
                activity.previousCount == null -> AnalyticsDetailNote(stringResource(R.string.analytics_unlock_comparison_missing))
                else -> {
                    AnalyticsDetailRow(scope, UiFormat.count(activity.unlocks.size))
                    AnalyticsDetailRow(UiFormat.dateRange(previous.start, previous.endInclusive), UiFormat.count(activity.previousCount))
                    ProvenanceDisclosure(ProvenanceFigure.UNLOCK_COUNTS, stringResource(R.string.analytics_unlock_change))
                }
            }
        }
        if (activity.unsupportedUnlocks > 0 || activity.unsupportedCompletions > 0) {
            AnalyticsDetailSection(stringResource(R.string.analytics_unlock_coverage)) {
                AnalyticsDetailRow(stringResource(R.string.analytics_unlock_coverage_count), UiFormat.count(activity.unsupportedUnlocks))
                AnalyticsDetailRow(stringResource(R.string.analytics_completion_coverage_count), UiFormat.count(activity.unsupportedCompletions))
            }
        }
    } else if (activity.missingRarity > 0) {
        AnalyticsDetailRow(stringResource(R.string.analytics_unlock_rarity_unavailable), UiFormat.count(activity.missingRarity))
    }
}

@Composable
private fun RecordInsights(state: AnalyticsUiState) {
    val records = state.records
    val busiestDay = records.busiestDay
    val estimatedMinutes = busiestDay?.let { record ->
        state.dailyMinutes.firstOrNull { it.date == record.date }?.estimatedMinutes?.toLong()
            ?.coerceIn(0, record.amount)
    } ?: 0L
    val estimateShares = busiestDay?.let { state.estimatedSharesByDate[it.date].orEmpty() }.orEmpty()
    val hasEstimateExplanation = estimatedMinutes > 0 && estimateShares.isNotEmpty()
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    InsightHeader(
        title = stringResource(R.string.analytics_records_title),
        icon = TablerIcons.Award,
        summary = busiestDay?.let {
            if (estimatedMinutes > 0) {
                stringResource(
                    R.string.analytics_record_busy_summary_estimated,
                    UiFormat.minutes(it.amount),
                    UiFormat.localizedMinutes(estimatedMinutes),
                )
            } else {
                stringResource(R.string.analytics_record_busy_summary, UiFormat.minutes(it.amount))
            }
        },
        expanded = expanded,
        action = stringResource(if (expanded) R.string.analytics_hide_records else R.string.analytics_show_records),
        onClick = { expanded = !expanded },
    )
    if (busiestDay != null && !expanded) {
        ProvenanceDisclosure(ProvenanceFigure.DAY_RECORD, stringResource(R.string.analytics_record_busy),
            value = UiFormat.localizedMinutes(busiestDay.amount))
    }
    if (!expanded && hasEstimateExplanation) {
        Row(Modifier.fillMaxWidth().testTag("analytics-record-busy-summary-help"), horizontalArrangement = Arrangement.End) {
            RecoveryExplanationControl(
                estimateShares,
                Modifier.testTag("analytics-record-busy-summary-estimate-help"),
                label = stringResource(R.string.analytics_estimate_explanation_short),
            )
        }
    }
    if (expanded) {
        AnalyticsDetailSection(stringResource(R.string.analytics_record_play)) {
            AnalyticsDetailNote(stringResource(R.string.analytics_record_credited_evidence_note))
            records.longestSession?.let {
                AnalyticsDetailRow(stringResource(R.string.analytics_record_session), UiFormat.localizedMinutes(it.minutes),
                    Modifier.testTag("analytics-record-session"),
                    caption = "${insightsGameName(state, it.appId)}\n${insightsDate(state, it.startAt)}",
                    provenance = ProvenanceFigure.SESSIONS)
            } ?: AnalyticsDetailNote(stringResource(R.string.analytics_record_session_missing))
            busiestDay?.let {
                Row(Modifier.fillMaxWidth().testTag("analytics-record-busy-row"), verticalAlignment = Alignment.CenterVertically) {
                    val amount = if (estimatedMinutes > 0) {
                        stringResource(
                            R.string.analytics_record_busy_amount_estimated,
                            UiFormat.localizedMinutes(it.amount),
                            UiFormat.localizedMinutes(estimatedMinutes),
                        )
                    } else {
                        UiFormat.localizedMinutes(it.amount)
                    }
                    AnalyticsDetailRow(
                        stringResource(R.string.analytics_record_busy), amount,
                        modifier = Modifier.weight(1f),
                        caption = UiFormat.date(it.date),
                        provenance = ProvenanceFigure.DAY_RECORD,
                    )
                    if (hasEstimateExplanation) {
                        RecoveryExplanationControl(
                            estimateShares,
                            Modifier.testTag("analytics-record-busy-row-estimate-help"),
                            label = stringResource(R.string.analytics_estimate_explanation_short),
                        )
                    }
                }
            }
            records.mostVariedDay?.let {
                AnalyticsDetailRow(stringResource(R.string.analytics_record_varied),
                    pluralStringResource(R.plurals.analytics_record_games, it.amount.toInt(), UiFormat.count(it.amount)),
                    caption = UiFormat.date(it.date), provenance = ProvenanceFigure.ACTIVITY)
            }
        }
        if (records.gameRuns.isNotEmpty()) {
            AnalyticsDetailSection(stringResource(R.string.analytics_record_run)) {
                records.gameRuns.forEach {
                    AnalyticsDetailRow(insightsGameName(state, it.appId),
                        pluralStringResource(R.plurals.analytics_days_count, it.days.toInt(), UiFormat.count(it.days)),
                        caption = UiFormat.dateRange(it.start, it.end), provenance = ProvenanceFigure.GAME_RUN)
                }
            }
        }
        records.longestReturn?.let {
            AnalyticsDetailSection(stringResource(R.string.analytics_record_return)) {
                AnalyticsDetailRow(
                    insightsGameName(state, it.appId),
                    pluralStringResource(R.plurals.analytics_days_count, it.quietDates.toInt(), UiFormat.count(it.quietDates)),
                    caption = stringResource(R.string.analytics_record_return_dates, UiFormat.date(it.previous), UiFormat.date(it.returned)),
                    provenance = ProvenanceFigure.RETURN_GAP,
                )
            }
        }
        AnalyticsDetailSection(stringResource(R.string.analytics_record_rarest)) {
            val unlock = records.rarestUnlock
            if (unlock == null) {
                AnalyticsDetailNote(stringResource(R.string.analytics_record_rarest_missing))
            } else {
                val percentage = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 2 }
                AnalyticsDetailRow(
                    unlock.name,
                    percentage.format(requireNotNull(unlock.rarityPercent) / 100),
                    caption = insightsGameName(state, unlock.appId),
                    provenance = ProvenanceFigure.EARNED_PERCENT,
                )
                val date = insightsDate(state, unlock.at)
                ProvenanceDisclosure(ProvenanceFigure.UNLOCK_DATE, stringResource(R.string.provenance_unlock_date), value = date) {
                    AnalyticsDetailNote(date)
                }
                ProvenanceDisclosure(ProvenanceFigure.RARITY_RANK, stringResource(R.string.analytics_record_rarest))
            }
        }
    }
}

@Composable
internal fun InsightHeader(
    title: String,
    icon: ImageVector,
    summary: String?,
    expanded: Boolean,
    action: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val expansion = stringResource(if (expanded) R.string.analytics_expanded else R.string.analytics_collapsed)
    val clickModifier = if (action == null) Modifier else Modifier
        .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
        .semantics { stateDescription = expansion }
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).then(clickModifier),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            summary?.let { AnalyticsDetailNote(it) }
        }
        if (action != null) {
            Icon(if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown, contentDescription = null)
        }
    }
}

internal fun insightsGameName(state: AnalyticsUiState, id: Long): String =
    state.gameNames[id] ?: state.topGames.firstOrNull { it.appId == id }?.name ?: "App $id"

private fun insightsDate(state: AnalyticsUiState, at: Long): String =
    UiFormat.date(Instant.ofEpochMilli(at).atZone(state.insightsZone).toLocalDate())

package com.example.backlogium.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat
import java.time.Instant

@Composable
internal fun AdvancedPlayInsights(state: AnalyticsUiState, scope: String) {
    GenreInsights(state, scope)
    AchievementInsights(state, scope)
    RecordInsights(state, scope)
}

@Composable
private fun GenreInsights(state: AnalyticsUiState, scope: String) {
    val mix = state.genreMix
    val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    val percent = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 }
    val unknown = stringResource(R.string.analytics_genre_unknown)
    AdvancedCard(
        title = stringResource(R.string.analytics_genre_title),
        scope = scope,
        scopeTag = "analytics-advanced-genre-scope",
    ) {
        if (mix.shares.isEmpty()) {
            AnalyticsDetailNote(stringResource(R.string.analytics_genre_empty))
            return@AdvancedCard
        }
        AnalyticsDetailNote(stringResource(R.string.analytics_genre_coverage, UiFormat.count(mix.knownMinutes), UiFormat.count(mix.totalMinutes)))
        var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
        AdvancedToggle(expanded, R.string.analytics_show_genres, R.string.analytics_hide_genres) { expanded = !expanded }
        if (expanded) {
            AnalyticsDetailSection(stringResource(R.string.analytics_genre_breakdown)) {
                val palette = MaterialTheme.colorScheme
                mix.shares.forEach { share ->
                    AnalyticsDetailRow(
                        label = share.genre?.label ?: unknown,
                        caption = stringResource(R.string.analytics_axis_minutes, number.format(share.minutes)),
                        value = percent.format(share.percent / 100),
                        modifier = Modifier.testTag("analytics-genre-${share.genre?.id ?: "unknown"}"),
                    )
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(palette.surfaceVariant)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((share.percent / 100).toFloat()).background(palette.primary))
                    }
                }
                AnalyticsDetailRow(stringResource(R.string.analytics_genre_titles), UiFormat.count(mix.coveredGames))
                AnalyticsDetailNote(stringResource(R.string.analytics_genre_basis))
            }
            AnalyticsDetailSection(stringResource(R.string.analytics_genre_change)) {
                val previous = state.comparison?.previousBounds
                if (previous == null) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_earlier_period_unavailable))
                } else if (state.genreDrift.isEmpty()) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_genre_drift_missing))
                } else {
                    AnalyticsDetailNote(stringResource(R.string.analytics_against_dates, UiFormat.dateRange(previous.start, previous.endInclusive)))
                    state.genreDrift.forEach { drift ->
                        val points = (if (drift.percentagePoints > 0) "+" else "") + number.format(drift.percentagePoints)
                        AnalyticsDetailRow(drift.genre?.label ?: unknown, stringResource(R.string.analytics_share_points, points))
                    }
                }
            }
        }
    }
}

@Composable
private fun AchievementInsights(state: AnalyticsUiState, scope: String) {
    val activity = state.achievementActivity
    AdvancedCard(
        title = stringResource(R.string.analytics_achievement_activity),
        scope = scope,
        scopeTag = "analytics-advanced-achievement-scope",
    ) {
        AnalyticsDetailRow(
            stringResource(R.string.analytics_dated_unlocks),
            UiFormat.count(activity.unlocks.size),
            Modifier.testTag("analytics-achievement-unlocks"),
        )

        var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
        AdvancedToggle(expanded, R.string.analytics_show_achievements, R.string.analytics_hide_achievements) { expanded = !expanded }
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
}

@Composable
private fun RecordInsights(state: AnalyticsUiState, scope: String) {
    val records = state.records
    AdvancedCard(
        title = stringResource(R.string.analytics_records_title),
        scope = scope,
        scopeTag = "analytics-advanced-records-scope",
    ) {
        var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
        AdvancedToggle(expanded, R.string.analytics_show_records, R.string.analytics_hide_records) { expanded = !expanded }
        if (expanded) {
            AnalyticsDetailSection(stringResource(R.string.analytics_record_play)) {
                records.longestSession?.let {
                    AnalyticsDetailRow(stringResource(R.string.analytics_record_session), UiFormat.localizedMinutes(it.minutes),
                        Modifier.testTag("analytics-record-session"),
                        caption = "${insightsGameName(state, it.appId)}\n${insightsDate(state, it.startAt)}")
                } ?: AnalyticsDetailNote(stringResource(R.string.analytics_record_session_missing))
                records.busiestDay?.let {
                    AnalyticsDetailRow(stringResource(R.string.analytics_record_busy), UiFormat.localizedMinutes(it.amount), caption = UiFormat.date(it.date))
                }
                records.mostVariedDay?.let {
                    AnalyticsDetailRow(stringResource(R.string.analytics_record_varied),
                        pluralStringResource(R.plurals.analytics_record_games, it.amount.toInt(), UiFormat.count(it.amount)),
                        caption = UiFormat.date(it.date))
                }
            }
            if (records.gameRuns.isNotEmpty()) {
                AnalyticsDetailSection(stringResource(R.string.analytics_record_run)) {
                    records.gameRuns.forEach {
                        AnalyticsDetailRow(insightsGameName(state, it.appId),
                            pluralStringResource(R.plurals.analytics_days_count, it.days.toInt(), UiFormat.count(it.days)),
                            caption = UiFormat.dateRange(it.start, it.end))
                    }
                }
            }
            records.longestReturn?.let {
                AnalyticsDetailSection(stringResource(R.string.analytics_record_return)) {
                    AnalyticsDetailRow(
                        insightsGameName(state, it.appId),
                        pluralStringResource(R.plurals.analytics_days_count, it.quietDates.toInt(), UiFormat.count(it.quietDates)),
                        caption = stringResource(R.string.analytics_record_return_dates, UiFormat.date(it.previous), UiFormat.date(it.returned)),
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
                        caption = "${insightsGameName(state, unlock.appId)}\n${insightsDate(state, unlock.at)}",
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedCard(title: String, scope: String, scopeTag: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            Text(scope, Modifier.testTag(scopeTag), style = MaterialTheme.typography.bodySmall)
            content()
        }
    }
}

@Composable
private fun AdvancedToggle(expanded: Boolean, show: Int, hide: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(if (expanded) hide else show)) }
}

internal fun insightsGameName(state: AnalyticsUiState, id: Long): String =
    state.gameNames[id] ?: state.topGames.firstOrNull { it.appId == id }?.name ?: "App $id"

private fun insightsDate(state: AnalyticsUiState, at: Long): String =
    UiFormat.date(Instant.ofEpochMilli(at).atZone(state.insightsZone).toLocalDate())

@Composable
private fun analyticsRarityLabel(tier: RarityTier): String = stringResource(when (tier) {
    RarityTier.COMMON -> R.string.analytics_rarity_common
    RarityTier.UNCOMMON -> R.string.analytics_rarity_uncommon
    RarityTier.RARE -> R.string.analytics_rarity_rare
    RarityTier.EPIC -> R.string.analytics_rarity_epic
    RarityTier.LEGENDARY -> R.string.analytics_rarity_legendary
})

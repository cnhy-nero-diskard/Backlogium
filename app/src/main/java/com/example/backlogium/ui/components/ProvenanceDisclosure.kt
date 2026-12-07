package com.example.backlogium.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Help

private enum class ProvenanceKind(@StringRes val label: Int) {
    OBSERVED(R.string.provenance_observed),
    TRACKED(R.string.provenance_tracked),
    INFERRED(R.string.provenance_inferred),
}

internal enum class ProvenanceFigure(
    private val kind: ProvenanceKind,
    @StringRes val explanation: Int,
    @StringRes val qualifier: Int? = null,
) {
    PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_playtime_detail),
    SHARED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_shared_detail),
    IMPORTED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_imported_detail),
    PLAY_MIX(ProvenanceKind.INFERRED, R.string.provenance_play_mix_detail),
    DAY_SHARE(ProvenanceKind.INFERRED, R.string.provenance_day_share_detail, R.string.provenance_day_share),
    ACTIVITY(ProvenanceKind.INFERRED, R.string.provenance_activity_detail),
    COMPARISON(ProvenanceKind.INFERRED, R.string.provenance_comparison_detail),
    CURRENT_FOCUS(ProvenanceKind.TRACKED, R.string.provenance_current_focus_detail),
    STORED_FOCUS(ProvenanceKind.TRACKED, R.string.provenance_stored_focus_detail),
    STORED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_stored_playtime_detail),
    FOCUS_SHARE(ProvenanceKind.INFERRED, R.string.provenance_focus_share_detail),
    QUEST(ProvenanceKind.INFERRED, R.string.provenance_quest_detail),
    STREAKS(ProvenanceKind.INFERRED, R.string.provenance_streak_detail),
    SESSIONS(ProvenanceKind.INFERRED, R.string.provenance_sessions_detail, R.string.provenance_estimated_starts),
    SESSION_START(ProvenanceKind.INFERRED, R.string.provenance_session_start_detail, R.string.provenance_estimated_start),
    TIME_OF_DAY(ProvenanceKind.INFERRED, R.string.provenance_time_of_day_detail, R.string.provenance_estimated_starts),
    GENRE_MIX(ProvenanceKind.INFERRED, R.string.provenance_genre_mix_detail),
    GENRE_DRIFT(ProvenanceKind.INFERRED, R.string.provenance_genre_drift_detail),
    UNLOCK_COUNTS(ProvenanceKind.INFERRED, R.string.provenance_unlock_counts_detail),
    COMPLETIONS(ProvenanceKind.INFERRED, R.string.provenance_completions_detail),
    RARITY_TIERS(ProvenanceKind.INFERRED, R.string.provenance_rarity_tier_detail),
    RARITY_RANK(ProvenanceKind.INFERRED, R.string.provenance_rarity_rank_detail),
    GLOBAL_PERCENT(ProvenanceKind.OBSERVED, R.string.provenance_global_percent_detail, R.string.provenance_steam),
    EARNED_PERCENT(ProvenanceKind.OBSERVED, R.string.provenance_earned_percent_detail, R.string.provenance_steam_snapshot),
    UNLOCK_DATE(ProvenanceKind.OBSERVED, R.string.provenance_unlock_date_detail, R.string.provenance_steam),
    DAY_RECORD(ProvenanceKind.INFERRED, R.string.provenance_day_record_detail),
    GAME_RUN(ProvenanceKind.INFERRED, R.string.provenance_game_run_detail),
    RETURN_GAP(ProvenanceKind.INFERRED, R.string.provenance_return_gap_detail),
    MOMENTUM(ProvenanceKind.INFERRED, R.string.provenance_momentum_detail),
    PENDING_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_pending_detail, R.string.provenance_date_pending),
    STEAM_LIFETIME(ProvenanceKind.OBSERVED, R.string.provenance_steam_lifetime_detail, R.string.provenance_steam),
    TRACKED_LIFETIME(ProvenanceKind.TRACKED, R.string.provenance_tracked_lifetime_detail),
    STEAM_LAST_PLAYED(ProvenanceKind.OBSERVED, R.string.provenance_steam_last_played_detail, R.string.provenance_steam),
    TRACKED_RECENCY(ProvenanceKind.INFERRED, R.string.provenance_tracked_recency_detail),
    PLAYER_COUNT(ProvenanceKind.OBSERVED, R.string.provenance_player_count_detail, R.string.provenance_steam),
    HLTB(ProvenanceKind.OBSERVED, R.string.provenance_hltb_detail, R.string.provenance_hltb_estimates),
    MANUAL_PLAYTIME(ProvenanceKind.INFERRED, R.string.provenance_manual_detail, R.string.provenance_your_estimate),
    SHARED_WITH_MANUAL(ProvenanceKind.INFERRED, R.string.provenance_shared_combined_detail),
    GAME_COMPLETION(ProvenanceKind.INFERRED, R.string.provenance_game_completion_detail),
    RARITY_STANDING(ProvenanceKind.INFERRED, R.string.provenance_rarity_standing_detail),
    XP(ProvenanceKind.INFERRED, R.string.provenance_xp_detail),
    ACHIEVEMENT_TIER_XP(ProvenanceKind.INFERRED, R.string.provenance_achievement_tier_xp_detail),
    PACE(ProvenanceKind.INFERRED, R.string.provenance_pace_detail),
    DEADLINE_PACE(ProvenanceKind.INFERRED, R.string.provenance_deadline_detail),
    DAILY_DIFFERENCE(ProvenanceKind.INFERRED, R.string.provenance_daily_difference_detail);

    @get:StringRes
    val label: Int get() = kind.label
}

/** The text and the reading order stay the same when animations are disabled. */
@Composable
internal fun ProvenanceDisclosure(
    figure: ProvenanceFigure,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
    details: List<String> = emptyList(),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val description = value?.let { stringResource(R.string.provenance_accessibility, title, it) } ?: title
    ProvenanceDisclosureLayout(figure, title, description, qualifier, evidence, details) { action, marker ->
        Column(modifier.then(action), verticalArrangement = Arrangement.Center) {
            content()
            marker?.invoke()
        }
    }
}

/** Attach the explanation to an existing figure while placing the visible label in its layout. */
@Composable
internal fun ProvenanceDisclosureLayout(
    figure: ProvenanceFigure?,
    title: String,
    description: String? = null,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
    details: List<String> = emptyList(),
    layout: @Composable (Modifier, (@Composable () -> Unit)?) -> Unit,
) {
    if (figure == null) {
        layout(Modifier.semantics(mergeDescendants = true) { }, null)
        return
    }
    val classification = stringResource(figure.label)
    val source = qualifier ?: figure.qualifier?.let { stringResource(it) }
    val estimate = evidence?.estimatedMinutes?.takeIf { it > 0 }?.let {
        stringResource(R.string.analytics_estimated_portion, UiFormat.localizedMinutes(it))
    }
    val marker = listOfNotNull(classification, source, estimate).reduce { first, next ->
        stringResource(R.string.provenance_marker, first, next)
    }
    val action = stringResource(R.string.provenance_action, title)
    var expanded by rememberSaveable(figure, title) { mutableStateOf(false) }
    layout(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = action) { expanded = true }
            .semantics {
                if (description != null) contentDescription = description
                stateDescription = marker
            },
    ) {
        Row(
            modifier = Modifier.clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TablerIcons.Help, contentDescription = null, modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary)
            Text(marker, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(title) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(marker, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(figure.explanation))
                    evidence?.let { playtimeEvidenceDetails(it) }.orEmpty().forEach { Text(it) }
                    details.forEach { Text(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.provenance_close)) }
            },
        )
    }
}

@Composable
private fun playtimeEvidenceDetails(evidence: PlaytimeProvenance): List<String> = buildList {
    if (evidence.steamMinutes > 0) add(stringResource(R.string.provenance_steam_credit,
        UiFormat.localizedMinutes(evidence.steamMinutes)))
    if (evidence.localTimedMinutes > 0) add(stringResource(R.string.provenance_local_timing,
        UiFormat.localizedMinutes(evidence.localTimedMinutes)))
    if (evidence.cloudTimedMinutes > 0) add(stringResource(R.string.provenance_cloud_timing,
        UiFormat.localizedMinutes(evidence.cloudTimedMinutes)))
    if (evidence.cloudAdjustedMinutes > 0) add(stringResource(R.string.provenance_cloud_adjusted,
        UiFormat.localizedMinutes(evidence.cloudAdjustedMinutes)))
    if (evidence.estimatedMinutes > 0) add(stringResource(R.string.provenance_estimate_timing,
        UiFormat.localizedMinutes(evidence.estimatedMinutes)))
    if (evidence.hasSharedCloudPlay) add(stringResource(R.string.provenance_shared_cloud))
    if (evidence.hasPartialCloudTiming) add(stringResource(R.string.provenance_partial_cloud))
    if (evidence.hasUnknownSource) add(stringResource(R.string.provenance_unknown_source))
}

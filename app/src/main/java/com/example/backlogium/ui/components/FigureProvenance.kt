package com.example.backlogium.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.util.UiFormat

internal enum class ProvenanceKind(@StringRes val label: Int) {
    OBSERVED(R.string.provenance_observed),
    TRACKED(R.string.provenance_tracked),
    INFERRED(R.string.provenance_inferred),
}

internal enum class ProvenanceMechanism(@StringRes val explanation: Int) {
    STEAM_COUNTER(R.string.provenance_steam_counter_mechanism),
    LOCAL_TIMING(R.string.provenance_local_timing_mechanism),
    CLOUD_TIMING(R.string.provenance_cloud_timing_mechanism),
    CLOUD_ADJUSTED(R.string.provenance_cloud_adjusted_mechanism),
    ESTIMATED_PLACEMENT(R.string.provenance_estimated_placement_mechanism),
    SHARED_CLOUD(R.string.provenance_shared_cloud),
    PARTIAL_CLOUD_TIMING(R.string.provenance_partial_cloud),
    UNKNOWN_SOURCE(R.string.provenance_unknown_source),
}

/**
 * The inventory of every figure that explains where it comes from. The classification is shown only
 * inside a screen's "About these numbers" panel; the qualifier, when present, is the one part that
 * changes what the figure means and so stays printed beside it. A bare source name ("Steam") is
 * attribution rather than meaning, so it lives in the explanation instead of beside every figure.
 */
internal enum class ProvenanceFigure(
    val kind: ProvenanceKind,
    @StringRes val title: Int,
    @StringRes val explanation: Int,
    @StringRes val qualifier: Int? = null,
) {
    PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_title_playtime, R.string.provenance_playtime_detail),
    SHARED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_title_shared, R.string.provenance_shared_detail),
    IMPORTED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_title_imported, R.string.provenance_imported_detail),
    PLAY_MIX(ProvenanceKind.INFERRED, R.string.provenance_title_play_mix, R.string.provenance_play_mix_detail),
    DAY_SHARE(ProvenanceKind.INFERRED, R.string.provenance_title_day_share, R.string.provenance_day_share_detail,
        R.string.provenance_day_share),
    ACTIVITY(ProvenanceKind.INFERRED, R.string.provenance_title_activity, R.string.provenance_activity_detail),
    COMPARISON(ProvenanceKind.INFERRED, R.string.provenance_title_comparison, R.string.provenance_comparison_detail),
    CURRENT_FOCUS(ProvenanceKind.TRACKED, R.string.provenance_title_current_focus,
        R.string.provenance_current_focus_detail),
    STORED_FOCUS(ProvenanceKind.TRACKED, R.string.provenance_title_stored_focus, R.string.provenance_stored_focus_detail),
    STORED_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_title_stored_playtime,
        R.string.provenance_stored_playtime_detail),
    FOCUS_SHARE(ProvenanceKind.INFERRED, R.string.provenance_title_focus_share, R.string.provenance_focus_share_detail),
    QUEST(ProvenanceKind.INFERRED, R.string.provenance_title_quest, R.string.provenance_quest_detail),
    STREAKS(ProvenanceKind.INFERRED, R.string.provenance_title_streaks, R.string.provenance_streak_detail),
    SESSIONS(ProvenanceKind.INFERRED, R.string.provenance_title_sessions, R.string.provenance_sessions_detail,
        R.string.provenance_estimated_starts),
    SESSION_START(ProvenanceKind.INFERRED, R.string.provenance_title_session_start,
        R.string.provenance_session_start_detail, R.string.provenance_estimated_start),
    TIME_OF_DAY(ProvenanceKind.INFERRED, R.string.provenance_title_time_of_day, R.string.provenance_time_of_day_detail,
        R.string.provenance_estimated_starts),
    GENRE_MIX(ProvenanceKind.INFERRED, R.string.provenance_title_genre_mix, R.string.provenance_genre_mix_detail),
    GENRE_DRIFT(ProvenanceKind.INFERRED, R.string.provenance_title_genre_drift, R.string.provenance_genre_drift_detail),
    TAG_COMPARISON(ProvenanceKind.INFERRED, R.string.provenance_title_tag_comparison,
        R.string.provenance_tag_comparison_detail),
    UNLOCK_COUNTS(ProvenanceKind.INFERRED, R.string.provenance_title_unlock_counts,
        R.string.provenance_unlock_counts_detail),
    COMPLETIONS(ProvenanceKind.INFERRED, R.string.provenance_title_completions, R.string.provenance_completions_detail),
    RARITY_TIERS(ProvenanceKind.INFERRED, R.string.provenance_title_rarity_tiers, R.string.provenance_rarity_tier_detail),
    RARITY_RANK(ProvenanceKind.INFERRED, R.string.provenance_title_rarity_rank, R.string.provenance_rarity_rank_detail),
    GLOBAL_PERCENT(ProvenanceKind.OBSERVED, R.string.provenance_title_global_percent,
        R.string.provenance_global_percent_detail),
    EARNED_PERCENT(ProvenanceKind.OBSERVED, R.string.provenance_title_earned_percent,
        R.string.provenance_earned_percent_detail, R.string.provenance_steam_snapshot),
    UNLOCK_DATE(ProvenanceKind.OBSERVED, R.string.provenance_title_unlock_date, R.string.provenance_unlock_date_detail),
    DAY_RECORD(ProvenanceKind.INFERRED, R.string.provenance_title_day_record, R.string.provenance_day_record_detail),
    GAME_RUN(ProvenanceKind.INFERRED, R.string.provenance_title_game_run, R.string.provenance_game_run_detail),
    RETURN_GAP(ProvenanceKind.INFERRED, R.string.provenance_title_return_gap, R.string.provenance_return_gap_detail),
    MOMENTUM(ProvenanceKind.INFERRED, R.string.provenance_title_momentum, R.string.provenance_momentum_detail),
    PENDING_PLAYTIME(ProvenanceKind.TRACKED, R.string.provenance_title_pending, R.string.provenance_pending_detail,
        R.string.provenance_date_pending),
    STEAM_LIFETIME(ProvenanceKind.OBSERVED, R.string.provenance_lifetime, R.string.provenance_steam_lifetime_detail),
    TRACKED_LIFETIME(ProvenanceKind.TRACKED, R.string.provenance_title_tracked_lifetime,
        R.string.provenance_tracked_lifetime_detail),
    STEAM_LAST_PLAYED(ProvenanceKind.OBSERVED, R.string.provenance_title_steam_last_played,
        R.string.provenance_steam_last_played_detail),
    TRACKED_RECENCY(ProvenanceKind.INFERRED, R.string.provenance_title_tracked_recency,
        R.string.provenance_tracked_recency_detail),
    PLAYER_COUNT(ProvenanceKind.OBSERVED, R.string.provenance_title_player_count, R.string.provenance_player_count_detail),
    STEAM_TAGS(ProvenanceKind.OBSERVED, R.string.provenance_title_steam_tags, R.string.provenance_steam_tags_detail),
    JEV_TAGS(ProvenanceKind.INFERRED, R.string.provenance_title_jev_tags, R.string.provenance_jev_tags_detail),
    HLTB(ProvenanceKind.OBSERVED, R.string.provenance_hltb_estimates, R.string.provenance_hltb_detail,
        R.string.provenance_hltb_estimates),
    MANUAL_PLAYTIME(ProvenanceKind.INFERRED, R.string.provenance_your_estimate, R.string.provenance_manual_detail,
        R.string.provenance_your_estimate),
    SHARED_WITH_MANUAL(ProvenanceKind.INFERRED, R.string.provenance_title_shared_with_manual,
        R.string.provenance_shared_combined_detail),
    GAME_COMPLETION(ProvenanceKind.INFERRED, R.string.provenance_title_game_completion,
        R.string.provenance_game_completion_detail),
    RARITY_STANDING(ProvenanceKind.INFERRED, R.string.provenance_rarity_standing,
        R.string.provenance_rarity_standing_detail),
    XP(ProvenanceKind.INFERRED, R.string.provenance_title_xp, R.string.provenance_xp_detail),
    ACHIEVEMENT_TIER_XP(ProvenanceKind.INFERRED, R.string.provenance_title_achievement_tier_xp,
        R.string.provenance_achievement_tier_xp_detail),
    PACE(ProvenanceKind.INFERRED, R.string.provenance_personal_pace, R.string.provenance_pace_detail),
    DEADLINE_PACE(ProvenanceKind.INFERRED, R.string.provenance_deadline_forecast, R.string.provenance_deadline_detail),
    DAILY_DIFFERENCE(ProvenanceKind.INFERRED, R.string.provenance_title_daily_difference,
        R.string.provenance_daily_difference_detail);

    @get:StringRes
    val label: Int get() = kind.label
}

/** One figure's explanation in a screen's panel, with any screen-wide facts that belong to it. */
@Immutable
internal data class ProvenanceEntry(
    val figure: ProvenanceFigure,
    val evidence: PlaytimeProvenance? = null,
    val details: List<String> = emptyList(),
    val mechanisms: List<ProvenanceMechanism> = emptyList(),
)

/** A panel section that mirrors one section of the screen. */
@Immutable
internal data class ProvenanceSection(
    @StringRes val heading: Int,
    val entries: List<ProvenanceEntry>,
)

/**
 * Sections ready to render: empty sections are dropped, and figures repeated within a section are
 * explained once, keeping every distinct detail and the combined evidence.
 */
internal fun List<ProvenanceSection>.consolidated(): List<ProvenanceSection> = mapNotNull { section ->
    val entries = section.entries.groupBy { it.figure }.map { (figure, repeats) ->
        val evidence = repeats.mapNotNull { it.evidence }.takeIf { it.isNotEmpty() }?.reduce(PlaytimeProvenance::plus)
        ProvenanceEntry(
            figure,
            evidence,
            repeats.flatMap { it.details }.distinct(),
            repeats.flatMap { it.mechanisms }.distinct(),
        )
    }
    section.copy(entries = entries).takeIf { entries.isNotEmpty() }
}

/**
 * The words beside a figure that change what it means — an approximate start, a Steam snapshot, an
 * estimated portion — or null when the figure needs none. Never the classification itself.
 */
@Composable
internal fun figureQualifierText(
    figure: ProvenanceFigure,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
): String? {
    val source = qualifier ?: figure.qualifier?.let { stringResource(it) }
    val estimate = evidence?.estimatedMinutes?.takeIf { it > 0 }?.let {
        stringResource(R.string.analytics_estimated_portion, UiFormat.localizedMinutes(it))
    }
    val parts = listOfNotNull(source, estimate)
    if (parts.isEmpty()) return null
    return parts.reduce { first, next -> stringResource(R.string.provenance_marker, first, next) }
}

/** Plain qualifier text; renders nothing when the figure needs no qualifier. */
@Composable
internal fun FigureQualifier(
    figure: ProvenanceFigure,
    modifier: Modifier = Modifier,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
) {
    val text = figureQualifierText(figure, qualifier, evidence) ?: return
    Text(
        text,
        modifier.testTag("figure-qualifier"),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A one-line figure with its qualifier appended in a quieter colour ("Earned rarity 3% · Steam
 * snapshot"). One text node, so the qualifier is always read with the figure.
 */
@Composable
internal fun QualifiedText(
    figure: ProvenanceFigure,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
) {
    val extra = figureQualifierText(figure, qualifier, evidence)
    if (extra == null) {
        Text(text, modifier, style = style, color = color)
        return
    }
    val full = stringResource(R.string.provenance_marker, text, extra)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val annotated = buildAnnotatedString {
        append(full)
        addStyle(SpanStyle(color = quiet), full.length - extra.length, full.length)
    }
    Text(annotated, modifier, style = style, color = color)
}

/**
 * A figure followed by its qualifier, read as one element: the description (title and value) is
 * announced with the qualifier as its state, so the meaning-changing words are never skipped.
 */
@Composable
internal fun QualifiedFigure(
    figure: ProvenanceFigure,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val text = figureQualifierText(figure, qualifier, evidence)
    val description = value?.let { stringResource(R.string.provenance_accessibility, title, it) }
    Column(
        modifier.semantics(mergeDescendants = true) {
            if (description != null) contentDescription = description
            if (text != null) stateDescription = text
        },
    ) {
        content()
        if (text != null) {
            Text(
                text,
                Modifier.testTag("figure-qualifier").clearAndSetSemantics { },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The one place a screen explains where its numbers come from. Opening it is reading, not
 * committing anything, so it is silent and triggers no refresh or write.
 */
@Composable
internal fun AboutTheseNumbers(
    sections: List<ProvenanceSection>,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.provenance_about),
) {
    val shown = sections.consolidated()
    if (shown.isEmpty()) return
    AboutPanelAction(label, modifier) { ProvenanceSections(shown) }
}

/**
 * The shared action and panel chrome behind every screen's explanation, including the profile's
 * "About stats", whose sections are written for the profile rather than drawn from the inventory.
 */
@Composable
internal fun AboutPanelAction(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { open = true },
        modifier = modifier.testTag("about-these-numbers"),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Text(label)
    }
    if (open) {
        AboutPanel(label, onDismiss = { open = false }, content = content)
    }
}

@Composable
internal fun AboutPanel(
    label: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("about-these-numbers-panel"),
        title = { Text(label) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.provenance_close)) }
        },
    )
}

/** The panel body, also embedded where a screen already has a details dialog of its own. */
@Composable
internal fun ProvenanceSections(sections: List<ProvenanceSection>) {
    sections.consolidated().forEach { section ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(section.heading),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            section.entries.forEach { ProvenanceEntryText(it) }
        }
    }
}

@Composable
private fun ProvenanceEntryText(entry: ProvenanceEntry) {
    val figure = entry.figure
    val classification = stringResource(figure.label)
    val source = figure.qualifier?.let { stringResource(it) }?.takeIf { figure.qualifier != figure.title }
    val marker = source?.let { stringResource(R.string.provenance_marker, classification, it) } ?: classification
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(figure.title), style = MaterialTheme.typography.labelLarge)
        Text(marker, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(figure.explanation), style = MaterialTheme.typography.bodyMedium)
        entry.evidence?.let { playtimeEvidenceDetails(it) }.orEmpty().forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        entry.details.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        entry.mechanisms.forEach { Text(stringResource(it.explanation), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
internal fun playtimeEvidenceDetails(evidence: PlaytimeProvenance): List<String> = buildList {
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

package com.example.backlogium.ui.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.library.LibraryControlSheet
import com.example.backlogium.ui.library.LibrarySearchField
import com.example.backlogium.ui.library.SheetPadding
import com.example.backlogium.ui.library.tagsFromText
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Hash
import java.math.RoundingMode
import java.text.NumberFormat

/** Differences that the section lists before the player asks for every tag. */
private const val LEADING_TAGS = 5

/** Games that the detail of one tag lists. */
private const val TAG_GAMES = 5

/** Tags overlap, so their shares have no whole that a chart could show. Every figure is text. */
@Composable
internal fun TagInsights(state: AnalyticsUiState, comparison: AnalyticsTagComparison) {
    var expanded by rememberSaveable(state.window, state.accountId, comparison.source) { mutableStateOf(false) }
    var showAll by rememberSaveable(state.window, state.accountId, comparison.source) { mutableStateOf(false) }
    var openTagId by rememberSaveable(state.window, state.accountId, comparison.source) { mutableStateOf<String?>(null) }
    val figures = remember { TagFigures() }

    InsightHeader(
        title = stringResource(R.string.analytics_tags_title),
        icon = TablerIcons.Hash,
        summary = when {
            comparison.gap != null -> gapText(comparison, comparison.gap)
            expanded -> null
            else -> leadingText(state, comparison, figures)
        },
        expanded = expanded,
        action = stringResource(if (expanded) R.string.analytics_tags_hide else R.string.analytics_tags_show)
            .takeIf { comparison.gap == null },
        modifier = Modifier.testTag("analytics-tags"),
        // Expanded, the section says it in a sentence of its own.
        origin = tagsFromText(comparison.source).takeIf { !expanded && comparison.gap == null },
        onClick = { expanded = !expanded },
    )
    if (comparison.gap != null) return
    if (expanded) {
        AnalyticsDetailNote(
            stringResource(
                if (comparison.source == TagSource.JEV) {
                    R.string.analytics_tags_by_jev
                } else {
                    R.string.analytics_tags_by_steam
                },
            ),
        )
        val leading = comparison.leading.take(LEADING_TAGS)
        AnalyticsDetailNote(
            stringResource(if (leading.isEmpty()) R.string.analytics_tags_even else R.string.analytics_tags_largest),
        )
        Column {
            leading.forEach { share -> TagShareRow(state, share, figures) { openTagId = share.tag.id } }
        }
        TextButton(onClick = { showAll = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(stringResource(R.string.analytics_tags_all_count, comparison.tags.size))
        }
        TagComparisonBasis(state, comparison)
    }
    if (showAll) {
        AllTagsSheet(state, comparison, figures, onOpen = { openTagId = it }, onDismiss = { showAll = false })
    }
    comparison.tags.firstOrNull { it.tag.id == openTagId }?.let { share ->
        TagShareDetails(state, comparison, share, figures, onDismiss = { openTagId = null })
    }
}

/** What the shares are out of and what they leave out. */
@Composable
private fun TagComparisonBasis(state: AnalyticsUiState, comparison: AnalyticsTagComparison) {
    AnalyticsDetailNote(
        stringResource(
            R.string.analytics_tags_basis,
            ownedGamesText(comparison.knownGames), UiFormat.localizedMinutes(comparison.knownMinutes),
        ),
    )
    if (comparison.unknownGames > 0) {
        AnalyticsDetailNote(
            stringResource(
                R.string.analytics_tags_unknown,
                ownedGamesText(comparison.unknownGames), UiFormat.localizedMinutes(comparison.unknownMinutes),
            ),
        )
    }
    if (comparison.sharedMinutes > 0) {
        AnalyticsDetailNote(
            stringResource(R.string.analytics_tags_shared, UiFormat.localizedMinutes(comparison.sharedMinutes)),
        )
    }
    if (!state.isCurrentWindow) AnalyticsDetailNote(stringResource(R.string.analytics_tags_library_now))
    AnalyticsDetailNote(stringResource(R.string.analytics_tags_overlap))
}

@Composable
private fun TagShareRow(state: AnalyticsUiState, share: AnalyticsTagShare, figures: TagFigures, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.analytics_tags_open), onClick = onOpen)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(share.tag.label, style = MaterialTheme.typography.bodyMedium)
            AnalyticsDetailNote(sharesText(share, figures))
            share.drivenBy?.let {
                AnalyticsDetailNote(stringResource(R.string.analytics_tags_mostly, insightsGameName(state, it)))
            }
        }
        val points = figures.points(share.difference)
        val description = stringResource(R.string.analytics_share_points, points)
        Text(
            stringResource(R.string.analytics_genre_points_short, points),
            Modifier.semantics { contentDescription = description },
            style = MaterialTheme.typography.labelLarge,
            color = if (share.difference < 0) colors.tertiary else colors.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AllTagsSheet(
    state: AnalyticsUiState,
    comparison: AnalyticsTagComparison,
    figures: TagFigures,
    onOpen: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(comparison.tags, query) {
        comparison.tags.filter { it.tag.label.contains(query.trim(), ignoreCase = true) }
    }
    LibraryControlSheet(R.string.analytics_tags_all, onDismiss) {
        LazyColumn(
            // Always full height, so the search field stays in place while the results shrink.
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SheetPadding, end = SheetPadding, bottom = 20.dp),
        ) {
            item(key = "search") {
                LibrarySearchField(
                    query = query,
                    onQueryChange = { query = it },
                    onClear = { query = "" },
                    modifier = Modifier.padding(bottom = 8.dp),
                    hint = stringResource(R.string.library_tags_search),
                    clearLabel = stringResource(R.string.library_tags_clear_search),
                )
            }
            if (visible.isEmpty()) {
                item(key = "empty") { AnalyticsDetailNote(stringResource(R.string.library_tags_no_match)) }
            }
            items(visible, key = { "tag-${it.tag.id}" }) { share ->
                TagShareRow(state, share, figures) { onOpen(share.tag.id) }
            }
        }
    }
}

@Composable
private fun TagShareDetails(
    state: AnalyticsUiState,
    comparison: AnalyticsTagComparison,
    share: AnalyticsTagShare,
    figures: TagFigures,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(share.tag.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsDetailRow(
                    stringResource(R.string.analytics_tags_play_share), figures.percent(share.playPercent),
                    caption = stringResource(
                        R.string.analytics_tags_play_share_basis,
                        UiFormat.localizedMinutes(share.minutes), UiFormat.localizedMinutes(comparison.knownMinutes),
                    ),
                )
                AnalyticsDetailRow(
                    stringResource(R.string.analytics_tags_library_share), figures.percent(share.libraryPercent),
                    caption = stringResource(
                        R.string.analytics_tags_library_share_basis,
                        UiFormat.count(share.games), ownedGamesText(comparison.knownGames),
                    ),
                )
                AnalyticsDetailRow(
                    stringResource(R.string.analytics_tags_difference),
                    stringResource(R.string.analytics_genre_points_short, figures.points(share.difference)),
                )
                val previous = state.comparison?.previousBounds
                if (share.change != null && previous != null) {
                    AnalyticsDetailRow(
                        stringResource(R.string.analytics_tags_change),
                        stringResource(R.string.analytics_genre_points_short, figures.points(share.change)),
                        caption = stringResource(
                            R.string.analytics_vs_period, UiFormat.dateRange(previous.start, previous.endInclusive),
                        ),
                    )
                } else {
                    AnalyticsDetailNote(stringResource(R.string.analytics_tags_change_withheld))
                }
                AnalyticsDetailSection(stringResource(R.string.analytics_tags_games)) {
                    if (share.played.isEmpty()) AnalyticsDetailNote(stringResource(R.string.analytics_tags_games_none))
                    share.played.take(TAG_GAMES).forEach { game ->
                        AnalyticsDetailRow(insightsGameName(state, game.appId), UiFormat.localizedMinutes(game.minutes))
                    }
                    share.drivenBy?.let {
                        AnalyticsDetailNote(
                            stringResource(R.string.analytics_tags_driven, insightsGameName(state, it)),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

@Composable
private fun leadingText(state: AnalyticsUiState, comparison: AnalyticsTagComparison, figures: TagFigures): String {
    val share = comparison.leading.firstOrNull() ?: return stringResource(R.string.analytics_tags_even)
    val difference = stringResource(R.string.analytics_tags_leading, share.tag.label, sharesText(share, figures))
    val game = share.drivenBy ?: return difference
    return difference + "\n" + stringResource(R.string.analytics_tags_mostly, insightsGameName(state, game))
}

@Composable
private fun gapText(comparison: AnalyticsTagComparison, gap: AnalyticsTagGap): String {
    val reason = stringResource(
        when (gap) {
            AnalyticsTagGap.FEW_GAMES_WITH_TAGS -> R.string.analytics_tags_gap_library
            AnalyticsTagGap.FEW_GAMES_PLAYED -> R.string.analytics_tags_gap_played
            AnalyticsTagGap.LITTLE_TIME_WITH_TAGS -> R.string.analytics_tags_gap_time
            AnalyticsTagGap.NO_COMMON_TAG -> R.string.analytics_tags_gap_common
        },
    )
    val coverage = stringResource(
        R.string.analytics_tags_coverage,
        UiFormat.count(comparison.knownGames), UiFormat.count(comparison.ownedGames),
    )
    return "$reason $coverage"
}

@Composable
private fun sharesText(share: AnalyticsTagShare, figures: TagFigures): String = stringResource(
    R.string.analytics_tags_shares, figures.percent(share.playPercent), figures.percent(share.libraryPercent),
)

@Composable
private fun ownedGamesText(games: Int): String =
    pluralStringResource(R.plurals.analytics_tags_owned_games, games, UiFormat.count(games))

private class TagFigures {
    private val percent = NumberFormat.getPercentInstance().apply {
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }
    private val points = NumberFormat.getNumberInstance().apply {
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }

    fun percent(value: Double): String = percent.format(value / 100)
    fun points(value: Double): String = signedPoints(value, points)
}

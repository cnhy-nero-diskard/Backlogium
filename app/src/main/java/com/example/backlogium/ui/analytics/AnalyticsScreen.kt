package com.example.backlogium.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import com.example.backlogium.R
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.components.EmptyState
import com.example.backlogium.ui.components.GameHeroCapsule
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.components.RecoveryWindowShare
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Bolt
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Flame
import compose.icons.tablericons.Trophy
import java.text.NumberFormat

internal data class AnalyticsActions(
    val onLengthSelected: (AnalyticsWindowLength) -> Unit = {},
    val onStepEarlier: () -> Unit = {},
    val onStepLater: () -> Unit = {},
    val onReturnToCurrent: () -> Unit = {},
)

internal const val TAG_ANALYTICS_EARLIER = "analytics-earlier"
internal const val TAG_ANALYTICS_LATER = "analytics-later"
internal const val TAG_ANALYTICS_CURRENT = "analytics-current"
internal const val TAG_ANALYTICS_WINDOW_OPTIONS = "analytics-window-options"
internal const val TAG_ANALYTICS_ESTIMATE_HELP = "analytics-estimate-help"
internal const val TAG_ANALYTICS_PENDING_RECOVERY = "analytics-pending-recovery"

@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel = hiltViewModel(),
    momentumViewModel: PersonalMomentumViewModel = hiltViewModel(), onOpenGame: (Long) -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val momentum by momentumViewModel.uiState.collectAsStateWithLifecycle()
    AnalyticsContent(
        state = state,
        actions = AnalyticsActions(
            onLengthSelected = viewModel::selectWindowLength,
            onStepEarlier = viewModel::stepAnchorEarlier,
            onStepLater = viewModel::stepAnchorLater,
            onReturnToCurrent = viewModel::returnToCurrentWindow,
        ),
        momentum = momentum,
        onOpenMomentumGame = { momentumViewModel.openGame(it, onOpenGame) },
    )
}

@Composable
internal fun AnalyticsContent(
    state: AnalyticsUiState,
    actions: AnalyticsActions = AnalyticsActions(),
    momentum: MomentumUiState? = null,
    onOpenMomentumGame: (Long) -> Unit = {},
) {
    var omitZeroDays by rememberSaveable { mutableStateOf(true) }

    if (!state.configured) {
        EmptyState(
            title = stringResource(R.string.analytics_steam_not_configured),
            message = stringResource(R.string.analytics_steam_not_configured_message),
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalNavigationClearance.current)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.analytics_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        if (state.loading) {
            Text(
                text = stringResource(R.string.analytics_updating_window),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            return@Column
        }

        val snapshot = analyticsOverviewSnapshot(state)
        AnalyticsPeriodHeader(state, snapshot, actions)
        AnalyticsOverviewCard(snapshot, state.comparison)

        if (state.hasRepresentedEvidence && state.dailyMinutes.isNotEmpty()) {
            key(state.accountId) {
                AnalyticsTrendInspector(state, omitZeroDays, onOmitZeroDaysChange = { omitZeroDays = it })
            }
        }

        momentum?.let { PersonalMomentumCard(it, onOpenMomentumGame) }

        if (state.pendingDateUnknownMinutes > 0) {
            PendingRecoveryRow(pendingMinutes = state.pendingDateUnknownMinutes)
        }

        CorePlayInsights(state)
        AdvancedPlayInsights(state)
        StreakSummaryCard(
            currentStreak = state.currentStreak,
            longestStreak = state.longestStreak,
            questMetDaysCount = state.questMetDaysCount,
            questOutcomesAvailableDayCount = state.questOutcomesAvailableDayCount,
            questOutcomesUnavailableDayCount = state.questOutcomesUnavailableDayCount,
        )

        if (state.hasData) {
            SessionInsightsCard(
                sessionCount = state.sessionInsights.sessionCount,
                averageMinutes = state.sessionInsights.averageMinutes,
                longestMinutes = state.sessionInsights.longestMinutes,
                statisticsUnavailable = state.finalizedSessionStatsUnavailable,
            )

            TimeOfDayCard(
                pattern = state.timeOfDayPattern,
                periodLabel = windowPeriodLabel(state.window, state.windowBounds),
                timeOfDayUnavailable = state.timeOfDayUnavailable,
            )
        }
        RarityBreakdownCard(
            breakdown = state.rarityBreakdown,
            achievements = state.rarestAchievements,
        )
        if (state.hasData) {
            MostPlayedGamesCard(
                games = state.topGames,
                periodLabel = windowPeriodLabel(state.window, state.windowBounds),
                estimatedShares = state.estimatedShares,
            )
        }
    }
}

@Composable
private fun AnalyticsPeriodHeader(
    state: AnalyticsUiState,
    snapshot: AnalyticsOverviewSnapshot,
    actions: AnalyticsActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.analytics_selected_period),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    representedPeriodLabel(snapshot),
                    modifier = Modifier.testTag("analytics-overview-dates"),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            AnalyticsWindowOptions(state.window.length, !state.updating, actions.onLengthSelected)
        }

        if (state.canStepEarlier || state.canStepLater || !state.isCurrentWindow) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    enabled = state.canStepEarlier && !state.updating,
                    onClick = actions.onStepEarlier,
                    modifier = Modifier.testTag(TAG_ANALYTICS_EARLIER),
                ) { Text(stringResource(R.string.analytics_earlier)) }
                TextButton(
                    enabled = state.canStepLater && !state.updating,
                    onClick = actions.onStepLater,
                    modifier = Modifier.testTag(TAG_ANALYTICS_LATER),
                ) { Text(stringResource(R.string.analytics_later)) }
                TextButton(
                    enabled = !state.isCurrentWindow && !state.updating,
                    onClick = actions.onReturnToCurrent,
                    modifier = Modifier.testTag(TAG_ANALYTICS_CURRENT),
                ) { Text(stringResource(R.string.analytics_current)) }
            }
        }

        if (state.updating) {
            Text(
                stringResource(R.string.analytics_updating_snapshot),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun AnalyticsWindowOptions(
    selected: AnalyticsWindowLength,
    enabled: Boolean,
    onLengthSelected: (AnalyticsWindowLength) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = windowLengthLabel(selected)
    val kind = stringResource(
        if (selected.kind == AnalyticsWindowKind.ROLLING) R.string.analytics_rolling_durations
        else R.string.analytics_calendar_periods,
    )
    val changePeriod = stringResource(R.string.analytics_change_period)
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.testTag(TAG_ANALYTICS_WINDOW_OPTIONS).semantics {
                contentDescription = changePeriod
                stateDescription = "$label · $kind"
            },
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text(label)
            Spacer(Modifier.width(4.dp))
            Icon(TablerIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            listOf(
                AnalyticsWindowKind.ROLLING to R.string.analytics_rolling_durations,
                AnalyticsWindowKind.CALENDAR to R.string.analytics_calendar_periods,
            ).forEach { (kind, heading) ->
                Text(
                    stringResource(heading),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnalyticsWindowLength.entries.filter { it.kind == kind }.forEach { length ->
                    DropdownMenuItem(
                        text = { Text(windowLengthLabel(length)) },
                        onClick = {
                            expanded = false
                            onLengthSelected(length)
                        },
                        modifier = Modifier.testTag("$TAG_ANALYTICS_WINDOW_OPTIONS-$length")
                            .semantics { this.selected = length == selected },
                        trailingIcon = if (length == selected) {
                            { Icon(TablerIcons.Check, contentDescription = null) }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun windowLengthLabel(length: AnalyticsWindowLength): String = stringResource(
    when (length) {
        AnalyticsWindowLength.TWO_WEEKS -> R.string.analytics_length_two_weeks
        AnalyticsWindowLength.THIRTY_DAYS -> R.string.analytics_length_thirty_days
        AnalyticsWindowLength.ONE_MONTH -> R.string.analytics_length_one_month
        AnalyticsWindowLength.NINETY_DAYS -> R.string.analytics_length_ninety_days
        AnalyticsWindowLength.ONE_YEAR -> R.string.analytics_length_one_year
    },
)

@Composable
private fun representedPeriodLabel(snapshot: AnalyticsOverviewSnapshot): String {
    val dates = stringResource(
        R.string.analytics_represented_dates,
        UiFormat.date(snapshot.representedStart),
        UiFormat.date(snapshot.representedEnd),
    )
    return if (snapshot.elapsedToDate) stringResource(R.string.analytics_elapsed_dates, dates) else dates
}

private fun windowPeriodLabel(window: AnalyticsWindow, bounds: AnalyticsWindowBounds): String {
    return formatAnalyticsWindowPeriod(window, bounds)
}

@Composable
private fun AnalyticsOverviewCard(snapshot: AnalyticsOverviewSnapshot, comparison: AnalyticsComparison?) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("analytics-overview"),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (snapshot.headline == AnalyticsHeadline.NoData) {
                Text(
                    stringResource(R.string.analytics_headline_no_data),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.analytics_empty_message), style = MaterialTheme.typography.bodySmall)
                return@Column
            }

            Text(
                UiFormat.localizedMinutes(snapshot.totalMinutes),
                modifier = Modifier.testTag("analytics-period-total"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.analytics_all_games_scope),
                modifier = Modifier.testTag("analytics-all-games-scope"),
                style = MaterialTheme.typography.labelLarge,
            )

            val headline = snapshot.headline
            if (headline is AnalyticsHeadline.Compared) {
                val change = when {
                    headline.changeMinutes > 0 -> R.string.analytics_headline_up
                    headline.changeMinutes < 0 -> R.string.analytics_headline_down
                    else -> R.string.analytics_headline_unchanged
                }
                Text(
                    stringResource(change, UiFormat.localizedMinutes(headline.previousMinutes)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                comparison?.previousBounds?.let { previous ->
                    Text(
                        stringResource(R.string.analytics_represented_dates,
                            UiFormat.date(previous.start), UiFormat.date(previous.endInclusive)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (headline is AnalyticsHeadline.ActiveDays) {
                Text(
                    stringResource(R.string.analytics_headline_active_days, headline.activeDays, headline.totalDays),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (snapshot.activeDays > 0) {
                Text(
                    stringResource(R.string.analytics_daily_average_value, UiFormat.localizedMinutes(snapshot.averageMinutes)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (snapshot.familySharedMinutes > 0) {
                Text(
                    stringResource(R.string.analytics_family_shared_observed, UiFormat.localizedMinutes(snapshot.familySharedMinutes)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            snapshot.featuredGame?.let { game ->
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                val role = stringResource(R.string.analytics_featured_role)
                val amount = stringResource(R.string.analytics_featured_minutes, UiFormat.localizedMinutes(game.minutes))
                val scope = representedPeriodLabel(snapshot)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("analytics-featured-game")
                        .semantics(mergeDescendants = true) {
                            contentDescription = "$role. ${game.name}. $amount. $scope"
                        },
                ) {
                    if (game.heroCapsuleUrl.isNotBlank()) {
                        GameHeroCapsule(
                            heroCapsuleUrl = game.heroCapsuleUrl,
                            fallbackUrls = SteamIconMapper.gridArtworkFallbackUrls(game.appId) +
                                listOf(game.iconUrl).filter { it.isNotBlank() },
                            modifier = Modifier.size(width = 36.dp, height = 48.dp),
                            shape = RoundedCornerShape(6.dp),
                        )
                    } else {
                        GameIcon(iconUrl = game.iconUrl, iconSize = 36.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(role, style = MaterialTheme.typography.labelMedium)
                        Text(game.name, style = MaterialTheme.typography.titleSmall)
                        Text(amount, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakSummaryCard(
    currentStreak: Int,
    longestStreak: Int,
    questMetDaysCount: Int,
    questOutcomesAvailableDayCount: Int,
    questOutcomesUnavailableDayCount: Int,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Flame,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.analytics_streak_summary), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.analytics_lifetime_streaks),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStat(
                    label = stringResource(R.string.analytics_current_streak),
                    value = UiFormat.count(currentStreak),
                    modifier = Modifier.weight(1f),
                )
                SummaryStat(
                    label = stringResource(R.string.analytics_longest_streak),
                    value = UiFormat.count(longestStreak),
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                text = stringResource(R.string.analytics_window_quest_outcomes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryStat(
                    label = stringResource(R.string.analytics_quest_met),
                    value = stringResource(
                        R.string.analytics_quest_met_count,
                        UiFormat.count(questMetDaysCount),
                        UiFormat.count(questOutcomesAvailableDayCount),
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.analytics_streak_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (questOutcomesUnavailableDayCount > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.analytics_quest_outcomes_unavailable,
                        questOutcomesUnavailableDayCount,
                        UiFormat.count(questOutcomesUnavailableDayCount),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    // Weighted by callers on narrow phones so each cell keeps an equal share instead of
    // sizing itself. Values never ellipsize: a three-column phone row is too narrow for
    // durations such as "87 hrs 42 mins", so the value wraps to a second centered line
    // rather than truncating an exact KPI to "87 hrs 42...". Labels may ellipsize after
    // two lines since they repeat the card title context.
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 2,
            softWrap = true,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * Pending date-unknown recovery, disclosed separately from the dated chart: authoritatively
 * credited minutes that could not be assigned a date yet (for example an inverted clock window).
 */
@Composable
private fun PendingRecoveryRow(pendingMinutes: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.analytics_pending_recovery, UiFormat.localizedMinutes(pendingMinutes)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag(TAG_ANALYTICS_PENDING_RECOVERY),
        )
    }
}

@Composable
private fun MostPlayedGamesCard(
    games: List<AnalyticsGame>,
    periodLabel: String,
    estimatedShares: List<RecoveryWindowShare> = emptyList(),
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.analytics_most_played), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            if (games.isEmpty()) {
                Text(
                    text = stringResource(R.string.analytics_no_tracked_playtime, periodLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                games.forEach { game ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GameIcon(iconUrl = game.iconUrl, iconSize = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = game.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // Named on the row rather than only in the card's footnote: this is
                            // where a reader compares one game's minutes against another's, and
                            // the two figures do not mean quite the same thing.
                            if (game.isFamilyShared) {
                                Text(
                                    text = stringResource(R.string.analytics_family_sharing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = UiFormat.localizedMinutes(game.minutes),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (games.any { it.estimatedMinutes > 0 }) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.analytics_includes_estimates),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        RecoveryExplanationControl(
                            shares = estimatedShares,
                            modifier = Modifier.testTag(TAG_ANALYTICS_ESTIMATE_HELP),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Session shape over the window — how many sessions were tracked, the average length, and the
 * longest single session. Complements the daily bar chart: same underlying sessions, but the
 * rhythm of a single sitting rather than a whole day.
 */
@Composable
private fun SessionInsightsCard(
    sessionCount: Int,
    averageMinutes: Int,
    longestMinutes: Int,
    statisticsUnavailable: Boolean = false,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.analytics_session_insights), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            if (statisticsUnavailable) {
                // Played minutes exist, but none of them came from timestamped sessions: a
                // "0 sessions" row would suggest measurement, so the honest answer is that
                // session timing is unavailable for this period.
                Text(
                    text = stringResource(R.string.analytics_session_timing_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SummaryStat(
                        label = stringResource(R.string.analytics_sessions),
                        value = UiFormat.count(sessionCount),
                    )
                    SummaryStat(
                        label = stringResource(R.string.analytics_average_session),
                        value = UiFormat.localizedMinutes(averageMinutes),
                    )
                    SummaryStat(
                        label = stringResource(R.string.analytics_longest_session),
                        value = UiFormat.localizedMinutes(longestMinutes),
                    )
                }
            }
        }
    }
}

/**
 * When the player's tracked minutes tend to land, bucketed into four parts of the day. The peak
 * bucket is highlighted so "I'm a night owl" reads at a glance.
 */
@Composable
private fun TimeOfDayCard(
    pattern: TimeOfDayPattern,
    periodLabel: String,
    timeOfDayUnavailable: Boolean = false,
) {
    val peak = pattern.peakBucket
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Clock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.analytics_session_start_attribution), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = stringResource(R.string.analytics_session_start_attribution_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (timeOfDayUnavailable) {
                Text(
                    text = stringResource(R.string.analytics_time_of_day_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val buckets = listOf(
                    TimeOfDayBucket.MORNING to pattern.morningMinutes,
                    TimeOfDayBucket.AFTERNOON to pattern.afternoonMinutes,
                    TimeOfDayBucket.EVENING to pattern.eveningMinutes,
                    TimeOfDayBucket.NIGHT to pattern.nightMinutes,
                )
                val maxMinutes = maxOf(1, buckets.maxOf { it.second })
                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEach { (label, minutes) ->
                        TimeOfDayBar(
                            label = label,
                            minutes = minutes,
                            fraction = minutes.toFloat() / maxMinutes,
                            highlighted = label == peak,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = peak?.let {
                        stringResource(R.string.analytics_peak_time, timeOfDayLabel(it))
                    } ?: stringResource(R.string.analytics_no_tracked_play_period, periodLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TimeOfDayBar(
    label: TimeOfDayBucket,
    minutes: Int,
    fraction: Float,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.secondary
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = UiFormat.localizedMinutes(minutes),
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(64.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction.coerceIn(0f, 1f))
                    .background(if (highlighted) barColor else mutedColor.copy(alpha = 0.55f)),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = timeOfDayLabel(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun timeOfDayLabel(bucket: TimeOfDayBucket): String = stringResource(
    when (bucket) {
        TimeOfDayBucket.MORNING -> R.string.analytics_morning
        TimeOfDayBucket.AFTERNOON -> R.string.analytics_afternoon
        TimeOfDayBucket.EVENING -> R.string.analytics_evening
        TimeOfDayBucket.NIGHT -> R.string.analytics_night
    },
)

/**
 * The player's achievement-rarity profile — how many unlocked achievements fall in each of Steam's
 * rarity tiers. A single stacked bar with segment widths proportional to each tier's count, plus a
 * per-tier legend. Tier colors reuse the game-detail halo palette so "rare" means the same color
 * everywhere in the app.
 */
@Composable
private fun RarityBreakdownCard(
    breakdown: RarityBreakdown,
    achievements: List<AnalyticsRarityAchievement>,
) {
    val tiers = listOf(
        RarityTier.COMMON to breakdown.common,
        RarityTier.UNCOMMON to breakdown.uncommon,
        RarityTier.RARE to breakdown.rare,
        RarityTier.EPIC to breakdown.epic,
        RarityTier.LEGENDARY to breakdown.legendary,
    )
    var expanded by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Trophy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.analytics_achievement_rarity), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                // A glyph rather than a word, for the same reason the display-density control is
                // one: what is left of this row after the title and a four-digit count is about
                // fifty dp, and any label yields to it. "Show rarest" ellipsized to "Sh…", and
                // shortening it to "Rarest" only bought "Ra…" — a truncated word says nothing,
                // while a chevron at a fixed size cannot be truncated at all. The count is the
                // child that must survive intact, so the control is the one that gives way, and
                // giving way now costs it nothing.
                if (achievements.isNotEmpty()) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (expanded) {
                                TablerIcons.ChevronUp
                            } else {
                                TablerIcons.ChevronDown
                            },
                            contentDescription = if (expanded) {
                                stringResource(R.string.analytics_hide_rarest)
                            } else {
                                stringResource(R.string.analytics_show_rarest)
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    // A lifetime total a player might screenshot: pinned to one line and left
                    // unabbreviated, since rounding it to fix a layout bug would smuggle a
                    // presentation change in as a fix.
                    text = stringResource(
                        R.string.analytics_unlocked_count,
                        UiFormat.count(breakdown.total),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = stringResource(R.string.analytics_all_time_profile),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (breakdown.total == 0) {
                Text(
                    text = stringResource(R.string.analytics_no_unlocked_achievements),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    tiers.forEach { (tier, count) ->
                        if (count > 0) {
                            Box(
                                Modifier
                                    .weight(count.toFloat())
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.rarityHalo(tier)),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                tiers.forEach { (tier, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.rarityHalo(tier)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = rarityTierLabel(tier),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = pluralStringResource(
                                R.plurals.analytics_achievements_count,
                                count,
                                UiFormat.count(count),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (expanded && achievements.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.analytics_rarest_unlocked),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    achievements.forEach { achievement ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.rarityHalo(achievement.tier)),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = achievement.achievementName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = achievement.gameName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.analytics_rarity_detail,
                                    formatRarityPercent(achievement.rarityPercent),
                                    rarityTierLabel(achievement.tier),
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rarityTierLabel(tier: RarityTier): String = stringResource(
    when (tier) {
        RarityTier.COMMON -> R.string.analytics_rarity_common
        RarityTier.UNCOMMON -> R.string.analytics_rarity_uncommon
        RarityTier.RARE -> R.string.analytics_rarity_rare
        RarityTier.EPIC -> R.string.analytics_rarity_epic
        RarityTier.LEGENDARY -> R.string.analytics_rarity_legendary
    },
)

private fun formatRarityPercent(percent: Double): String =
    NumberFormat.getPercentInstance().apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(percent / 100.0)

package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.AnalyticsWindowKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import com.example.backlogium.R
import com.example.backlogium.ui.components.AboutTheseNumbers
import com.example.backlogium.ui.components.FigureQualifier
import com.example.backlogium.ui.components.QualifiedFigure
import com.example.backlogium.ui.components.QualifiedText
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.components.CachedLibrarySummary
import com.example.backlogium.ui.components.EmptyState
import com.example.backlogium.ui.components.GameHeroCapsule
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Award
import compose.icons.tablericons.Calendar
import compose.icons.tablericons.ChartBar
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Flame
import compose.icons.tablericons.History
import compose.icons.tablericons.Minus
import compose.icons.tablericons.TrendingDown
import compose.icons.tablericons.TrendingUp
import compose.icons.tablericons.Trophy
import java.text.NumberFormat
import kotlin.math.abs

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
        if (state.loading) {
            AnalyticsTitle()
            Text(
                text = stringResource(R.string.analytics_updating_window),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            return@Column
        }

        val snapshot = analyticsOverviewSnapshot(state)
        val scope = UiFormat.dateRange(snapshot.representedStart, snapshot.representedEnd)
        AnalyticsPeriodHeader(state, scope, actions)
        AnalyticsPanel(Modifier.testTag("analytics-overview"), highlight = true) {
            AnalyticsOverview(state, snapshot) {
                AboutTheseNumbers(analyticsProvenanceSections(state, snapshot, momentum?.read?.result != null))
            }
            if (state.hasRepresentedEvidence && state.dailyMinutes.isNotEmpty()) {
                key(state.accountId) {
                    AnalyticsTrendInspector(state, omitZeroDays, onOmitZeroDaysChange = { omitZeroDays = it })
                }
            }
            snapshot.featuredGame?.let { game ->
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                AnalyticsFeaturedGame(game, scope)
            }
        }

        if (state.pendingDateUnknownMinutes > 0) {
            PendingRecoveryRow(pendingMinutes = state.pendingDateUnknownMinutes)
        }

        if (state.playMix.isNotEmpty()) MostPlayedGamesCard(state)
        CorePlayInsights(state, snapshot)
        AnalyticsSessionCard(state)
        AdvancedPlayInsights(state, scope)
        momentum?.let { PersonalMomentumCard(it, onOpenMomentumGame) }

        Text(
            stringResource(R.string.analytics_lifetime),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        AnalyticsPanel {
            state.cachedLibraryCounts?.let { counts ->
                CachedLibrarySummary(counts)
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
            LifetimeStreaks(state.currentStreak, state.longestStreak)
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            RarityBreakdown(state.rarityBreakdown, state.rarestAchievements)
        }
    }
}

@Composable
private fun AnalyticsTitle() {
    Text(
        stringResource(R.string.analytics_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalyticsPeriodHeader(
    state: AnalyticsUiState,
    scope: String,
    actions: AnalyticsActions,
) {
    Column {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.align(Alignment.CenterVertically)) { AnalyticsTitle() }
            Box(Modifier.align(Alignment.CenterVertically)) {
                AnalyticsWindowOptions(state.window.length, !state.updating, actions.onLengthSelected)
            }
        }

        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnalyticsStepButton(
                true, stringResource(R.string.analytics_earlier), state.canStepEarlier && !state.updating,
                Modifier.testTag(TAG_ANALYTICS_EARLIER), actions.onStepEarlier,
            )
            Text(
                scope,
                modifier = Modifier.weight(1f).testTag("analytics-overview-dates"),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            AnalyticsStepButton(
                false, stringResource(R.string.analytics_later), state.canStepLater && !state.updating,
                Modifier.testTag(TAG_ANALYTICS_LATER), actions.onStepLater,
            )
            if (!state.isCurrentWindow) {
                IconButton(
                    onClick = actions.onReturnToCurrent, enabled = !state.updating,
                    modifier = Modifier.size(48.dp).testTag(TAG_ANALYTICS_CURRENT),
                ) {
                    Icon(TablerIcons.History, stringResource(R.string.analytics_current))
                }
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
            Icon(TablerIcons.Calendar, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalyticsOverview(
    state: AnalyticsUiState,
    snapshot: AnalyticsOverviewSnapshot,
    about: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val headline = snapshot.headline
    if (headline == AnalyticsHeadline.NoData) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Per-item alignment: the release classpath's FlowRow predates itemVerticalAlignment.
            Box(Modifier.align(Alignment.CenterVertically)) {
                AnalyticsCardTitle(stringResource(R.string.analytics_headline_no_data), TablerIcons.ChartBar)
            }
            Box(Modifier.align(Alignment.CenterVertically)) { about() }
        }
        if (state.earliestTrackedDate == null) {
            AnalyticsDetailNote(stringResource(R.string.analytics_empty_message))
        }
        return
    }

    val title = stringResource(R.string.analytics_all_games_scope)
    val total = UiFormat.localizedMinutes(snapshot.totalMinutes)
    // The panel action shares the scope line so the period total keeps the card's full width, and
    // wraps below the scope rather than squeezing it at large text sizes.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            modifier = Modifier.align(Alignment.CenterVertically).testTag("analytics-all-games-scope"),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
        )
        Box(Modifier.align(Alignment.CenterVertically)) { about() }
    }
    QualifiedFigure(
        ProvenanceFigure.PLAYTIME,
        title,
        modifier = Modifier.testTag("analytics-period-total"),
        value = total,
        evidence = state.playtimeProvenance,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                total,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            if (state.estimatedShares.isNotEmpty()) {
                RecoveryExplanationControl(state.estimatedShares, Modifier.testTag(TAG_ANALYTICS_ESTIMATE_HELP))
            }
        }
    }

    if (headline is AnalyticsHeadline.Compared) {
        val previous = state.comparison?.previousBounds?.let { UiFormat.dateRange(it.start, it.endInclusive) }
            ?: stringResource(R.string.analytics_previous_period)
        val comparisonFacts = state.comparison
        val previousMinutes = comparisonFacts?.previous?.estimatedMinutes?.takeIf { it > 0 }?.let {
            stringResource(
                R.string.analytics_total_with_estimated_portion,
                UiFormat.localizedMinutes(headline.previousMinutes),
                UiFormat.localizedMinutes(it),
            )
        } ?: UiFormat.localizedMinutes(headline.previousMinutes)
        val estimateNote = if (comparisonFacts?.let {
                it.current.estimatedMinutes > 0 || it.previous.estimatedMinutes > 0
            } == true) stringResource(R.string.analytics_comparison_estimate_note) else null
        val change = headline.changeMinutes
        val signedDuration = when {
            change > 0 -> "+" + UiFormat.minutes(change)
            change < 0 -> "−" + UiFormat.minutes(abs(change))
            else -> UiFormat.minutes(0)
        }
        val comparison = when {
            change > 0 -> stringResource(R.string.analytics_headline_up, previousMinutes, previous)
            change < 0 -> stringResource(R.string.analytics_headline_down, previousMinutes, previous)
            else -> stringResource(R.string.analytics_headline_unchanged, previous)
        }
        FlowRow(
            modifier = Modifier.testTag("analytics-period-change").semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(comparison, estimateNote).joinToString(". ")
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(8.dp)).background(colors.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when {
                        change > 0 -> TablerIcons.TrendingUp
                        change < 0 -> TablerIcons.TrendingDown
                        else -> TablerIcons.Minus
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.onPrimaryContainer,
                )
                Text(signedDuration, style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
            }
            Box(Modifier.align(Alignment.CenterVertically)) {
                AnalyticsDetailNote(stringResource(R.string.analytics_vs_period, previous))
            }
            estimateNote?.let { AnalyticsDetailNote(it) }
        }
    } else if (headline is AnalyticsHeadline.ActiveDays) {
        val activeDays = stringResource(R.string.analytics_headline_active_days, headline.activeDays, headline.totalDays)
        AnalyticsDetailNote(activeDays)
    }
}

@Composable
private fun AnalyticsFeaturedGame(game: AnalyticsGame, scope: String) {
    val role = stringResource(R.string.analytics_featured_role)
    val tracked = UiFormat.localizedMinutes(game.minutes)
    val fullyEstimated = game.estimatedMinutes > 0 && game.estimatedMinutes == game.minutes
    val amount = if (fullyEstimated) stringResource(R.string.analytics_estimated_portion, tracked) else tracked
    Row(
        modifier = Modifier.fillMaxWidth().testTag("analytics-featured-game").semantics(mergeDescendants = true) {
            contentDescription = "$role. ${game.name}. $amount. $scope"
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (game.heroCapsuleUrl.isNotBlank()) {
            GameHeroCapsule(
                heroCapsuleUrl = game.heroCapsuleUrl,
                fallbackUrls = SteamIconMapper.gridArtworkFallbackUrls(game.appId) + listOf(game.iconUrl).filter { it.isNotBlank() },
                modifier = Modifier.size(width = 36.dp, height = 48.dp),
                shape = RoundedCornerShape(8.dp),
            )
        } else {
            GameIcon(iconUrl = game.iconUrl, iconSize = 36.dp)
        }
        Column(Modifier.weight(1f)) {
            QualifiedText(
                ProvenanceFigure.PLAY_MIX, role, qualifier = scope,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            )
            Text(game.name, style = MaterialTheme.typography.titleSmall)
            // A wholly estimated amount already says so; only a partial estimate needs the qualifier.
            QualifiedText(
                ProvenanceFigure.PLAYTIME, amount, evidence = game.provenance.takeUnless { fullyEstimated },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LifetimeStreaks(current: Int, longest: Int) {
    AnalyticsCardTitle(stringResource(R.string.analytics_lifetime_streaks), TablerIcons.Flame)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnalyticsMetric(
            stringResource(R.string.analytics_current_streak),
            pluralStringResource(R.plurals.analytics_days_count, current, UiFormat.count(current)),
            TablerIcons.Flame, Modifier.weight(1f),
        )
        AnalyticsMetric(
            stringResource(R.string.analytics_longest_streak),
            pluralStringResource(R.plurals.analytics_days_count, longest, UiFormat.count(longest)),
            TablerIcons.Award, Modifier.weight(1f),
        )
    }
}

@Composable
private fun PendingRecoveryRow(pendingMinutes: Int) {
    AnalyticsPanel {
        AnalyticsDetailRow(
            stringResource(R.string.analytics_pending_recovery, UiFormat.localizedMinutes(pendingMinutes)),
            modifier = Modifier.testTag(TAG_ANALYTICS_PENDING_RECOVERY),
            icon = TablerIcons.Clock,
            provenance = ProvenanceFigure.PENDING_PLAYTIME,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RarityBreakdown(
    breakdown: RarityBreakdown,
    achievements: List<AnalyticsRarityAchievement>,
) {
    AnalyticsCardTitle(stringResource(R.string.analytics_achievement_rarity), TablerIcons.Trophy)
    if (breakdown.total == 0) {
        AnalyticsDetailNote(stringResource(R.string.analytics_no_unlocked_achievements))
        return
    }

    val tiers = mapOf(
        RarityTier.COMMON to breakdown.common,
        RarityTier.UNCOMMON to breakdown.uncommon,
        RarityTier.RARE to breakdown.rare,
        RarityTier.EPIC to breakdown.epic,
        RarityTier.LEGENDARY to breakdown.legendary,
    )
    val unlocked = stringResource(R.string.analytics_unlocked_count, UiFormat.count(breakdown.total))
    AnalyticsDetailNote(unlocked)
    AnalyticsRarityBar(tiers)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tiers.forEach { (tier, count) ->
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.rarityHalo(tier)))
                Text(analyticsRarityLabel(tier), style = MaterialTheme.typography.labelMedium)
                Text(UiFormat.count(count), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (achievements.isNotEmpty()) {
        var expanded by rememberSaveable { mutableStateOf(false) }
        AnalyticsDisclosure(expanded, R.string.analytics_show_rarest, R.string.analytics_hide_rarest) { expanded = !expanded }
        if (expanded) {
            val percent = NumberFormat.getPercentInstance().apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
            AnalyticsDetailSection(stringResource(R.string.analytics_rarest_unlocked)) {
                achievements.forEach { achievement ->
                    val observed = percent.format(achievement.rarityPercent / 100.0)
                    val tier = analyticsRarityLabel(achievement.tier)
                    AnalyticsDetailRow(
                        label = achievement.achievementName,
                        value = observed,
                        caption = achievement.gameName,
                        dot = MaterialTheme.colorScheme.rarityHalo(achievement.tier),
                        provenance = ProvenanceFigure.EARNED_PERCENT,
                    )
                    AnalyticsDetailNote(tier)
                }
            }
        }
    }
}

package com.example.backlogium.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.backlogium.R
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.ui.analytics.analyticsRarityLabel
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Eye
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.Flame
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.User
import java.math.RoundingMode
import java.text.NumberFormat

private val HERO_AVATAR_SIZE = 64.dp

@Composable
fun PlayerProfileScreen(
    onBack: () -> Unit,
    onOpenGame: (Long) -> Unit,
    viewModel: PlayerProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PlayerProfileContent(state, onBack, viewModel::setIdentityVisible, onOpenGame)
}

/**
 * The profile, top to bottom in the order a screenshot crops it: the hero and the freshness line
 * fill the first viewport, and every card below states its own period, so a cropped card still
 * reads truthfully on its own.
 */
@Composable
internal fun PlayerProfileContent(
    state: PlayerProfileUiState,
    onBack: () -> Unit,
    onIdentityVisibleChange: (Boolean) -> Unit,
    onOpenGame: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        ProfileTopBar(
            identityVisible = (state as? PlayerProfileUiState.Ready)?.identityVisible,
            onBack = onBack,
            onIdentityVisibleChange = onIdentityVisibleChange,
        )
        when (state) {
            PlayerProfileUiState.Loading -> Unit
            PlayerProfileUiState.NotConnected -> Text(
                stringResource(R.string.profile_not_connected),
                Modifier.padding(16.dp).testTag("profile-not-connected"),
                style = MaterialTheme.typography.bodyLarge,
            )
            is PlayerProfileUiState.Ready -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProfileHeroSection(state.hero, state.freshness)
                QuestCard(state.quest)
                ActivityCard(state.activity)
                HighlightsCard(state.highlights, onOpenGame)
            }
        }
    }
}

/** Back, title, and — once there is a profile to show — the identity visibility toggle. */
@Composable
private fun ProfileTopBar(
    identityVisible: Boolean?,
    onBack: () -> Unit,
    onIdentityVisibleChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("profile-back")) {
            Icon(TablerIcons.ArrowLeft, stringResource(R.string.profile_back))
        }
        Text(
            stringResource(R.string.profile_title),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        if (identityVisible != null) {
            IconToggleButton(
                checked = identityVisible,
                onCheckedChange = onIdentityVisibleChange,
                modifier = Modifier.testTag("profile-identity-toggle"),
            ) {
                Icon(
                    if (identityVisible) TablerIcons.Eye else TablerIcons.EyeOff,
                    contentDescription = stringResource(R.string.profile_identity_toggle),
                )
            }
        }
    }
}

@Composable
private fun ProfileHeroSection(hero: ProfileHero, freshness: ProfileFreshness) {
    Column(Modifier.fillMaxWidth().testTag("profile-hero"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroAvatar(hero.avatarUrl)
            Spacer(Modifier.width(16.dp))
            Text(
                text = hero.personaName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_neutral_name),
                modifier = Modifier.weight(1f).testTag("profile-name"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        hero.progression?.let { progression ->
            LevelFigure(progression)
            StreakFigure(progression)
        }
        FreshnessLine(freshness)
    }
}

/** The same themed fallback as the shell header, so there is one neutral identity in the app. */
@Composable
private fun HeroAvatar(avatarUrl: String?) {
    val modifier = Modifier.size(HERO_AVATAR_SIZE).clip(CircleShape)
    if (avatarUrl.isNullOrBlank()) {
        Box(modifier) { HeroAvatarFallback() }
    } else {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = null,
            modifier = modifier,
            error = { HeroAvatarFallback() },
            loading = { HeroAvatarFallback() },
        )
    }
}

@Composable
private fun HeroAvatarFallback() {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            TablerIcons.User,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LevelFigure(progression: ProfileProgression) {
    val level = stringResource(R.string.profile_level, UiFormat.count(progression.level))
    val into = UiFormat.count(progression.xpIntoLevel)
    val next = UiFormat.count(progression.xpForNext)
    val total = UiFormat.count(progression.totalXp)
    ProvenanceDisclosure(
        figure = ProvenanceFigure.XP,
        title = level,
        value = stringResource(R.string.profile_xp_progress_spoken, into, next, total),
        qualifier = stringResource(
            if (progression.includesImportedHistory) R.string.profile_all_time_imported else R.string.profile_all_time,
        ),
        modifier = Modifier.fillMaxWidth().testTag("profile-level"),
    ) {
        Text(level, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        LinearProgressIndicator(
            progress = { progression.xpFraction },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics { },
        )
        Text(
            stringResource(R.string.profile_xp_progress, into, next, total),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/**
 * Home's streak wording: while today's quest is unmet the count reads as an intact "N-day streak"
 * that today has not extended yet, never as "N days" that would imply today already counts.
 */
@Composable
private fun StreakFigure(progression: ProfileProgression) {
    val current = if (progression.todayCounted) {
        pluralStringResource(R.plurals.home_streak_days, progression.currentStreak, UiFormat.count(progression.currentStreak))
    } else {
        stringResource(R.string.home_streak_pending, UiFormat.count(progression.currentStreak))
    }
    val longest = pluralStringResource(
        R.plurals.profile_longest_days, progression.longestStreak, UiFormat.count(progression.longestStreak),
    )
    ProvenanceDisclosure(
        figure = ProvenanceFigure.STREAKS,
        title = stringResource(R.string.profile_streak),
        value = stringResource(R.string.profile_streak_spoken, current, longest),
        qualifier = stringResource(R.string.profile_all_time),
        modifier = Modifier.fillMaxWidth().testTag("profile-streak"),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(TablerIcons.Flame, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(current, style = MaterialTheme.typography.titleMedium)
            }
            Text(longest, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun FreshnessLine(freshness: ProfileFreshness) {
    val (icon, text) = when (freshness) {
        ProfileFreshness.NeverSynced -> TablerIcons.Refresh to stringResource(R.string.profile_never_synced)
        is ProfileFreshness.Synced ->
            TablerIcons.Refresh to stringResource(R.string.profile_synced_at, UiFormat.dateTime(freshness.at))
        is ProfileFreshness.LastAttemptFailed ->
            TablerIcons.AlertTriangle to stringResource(R.string.profile_sync_failed, UiFormat.dateTime(freshness.lastSuccessAt))
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.testTag("profile-freshness"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileCard(title: String, tag: String, period: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            period?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun AwaitingFirstSync() {
    Text(stringResource(R.string.profile_after_first_sync), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun QuestCard(quest: ProfileQuest?) {
    val today = stringResource(R.string.profile_today)
    ProfileCard(stringResource(R.string.profile_todays_quest), "profile-quest") {
        if (quest == null) {
            AwaitingFirstSync()
            return@ProfileCard
        }
        val status = stringResource(
            when {
                quest.creditUnavailable -> R.string.activity_credit_unavailable
                quest.met -> R.string.home_complete
                else -> R.string.home_in_progress
            },
        )
        // The outcome applies the quest rules (Inferred); the minutes are credited play (Tracked).
        ProvenanceDisclosure(
            figure = ProvenanceFigure.QUEST,
            title = stringResource(R.string.profile_todays_quest),
            value = status,
            qualifier = today,
            modifier = Modifier.fillMaxWidth().testTag("profile-quest-status"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (quest.met) TablerIcons.CircleCheck else TablerIcons.Clock,
                    null,
                    Modifier.size(20.dp),
                    tint = if (quest.met) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(status, style = MaterialTheme.typography.bodyLarge)
            }
        }
        val focus = quest.mode == QuestMode.GOAL_ONLY
        val playedTitle = stringResource(if (focus) R.string.profile_focus_played_today else R.string.profile_played_today)
        val played = stringResource(
            R.string.profile_minutes_of_goal,
            UiFormat.localizedMinutes(quest.minutesPlayed),
            UiFormat.localizedMinutes(quest.goalMinutes),
        )
        ProvenanceDisclosure(
            figure = if (focus) ProvenanceFigure.CURRENT_FOCUS else ProvenanceFigure.PLAYTIME,
            title = playedTitle,
            value = played,
            qualifier = today,
            modifier = Modifier.fillMaxWidth().testTag("profile-quest-minutes"),
        ) {
            Text("$playedTitle · $played", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ActivityCard(activity: ProfileActivity?) {
    val title = stringResource(R.string.profile_last_30_days)
    val period = activity?.let { UiFormat.dateRange(it.start, it.endInclusive) }
    ProfileCard(title, "profile-activity", period) {
        if (activity == null) {
            AwaitingFirstSync()
            return@ProfileCard
        }
        if (activity.clipped) {
            Text(
                stringResource(R.string.profile_tracking_began, UiFormat.date(activity.start)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!activity.hasActivity) {
            Text(stringResource(R.string.profile_no_activity), Modifier.testTag("profile-no-activity"),
                style = MaterialTheme.typography.bodyMedium)
            return@ProfileCard
        }
        val window = stringResource(R.string.profile_last_30_days)
        val minutes = UiFormat.localizedMinutes(activity.trackedMinutes)
        ProvenanceDisclosure(
            figure = if (activity.includesSharedPlay) ProvenanceFigure.SHARED_PLAYTIME else ProvenanceFigure.PLAYTIME,
            title = stringResource(R.string.profile_tracked_play),
            value = minutes,
            qualifier = if (activity.includesSharedPlay) {
                stringResource(R.string.profile_last_30_days_shared)
            } else {
                window
            },
            evidence = activity.provenance,
            modifier = Modifier.fillMaxWidth().testTag("profile-tracked"),
        ) {
            Text(stringResource(R.string.profile_tracked_play), style = MaterialTheme.typography.labelLarge)
            Text(minutes, style = MaterialTheme.typography.headlineSmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayCountFigure(
                ProvenanceFigure.ACTIVITY, R.string.profile_active_days, activity.activeDays, window,
                Modifier.weight(1f).testTag("profile-active-days"),
            )
            DayCountFigure(
                ProvenanceFigure.QUEST, R.string.profile_quests_met, activity.questMetDays, window,
                Modifier.weight(1f).testTag("profile-quests-met"),
            )
        }
    }
}

@Composable
private fun DayCountFigure(figure: ProvenanceFigure, titleRes: Int, days: Int, period: String, modifier: Modifier) {
    val title = stringResource(titleRes)
    val value = pluralStringResource(R.plurals.profile_days, days, UiFormat.count(days))
    ProvenanceDisclosure(figure, title, modifier, value = value, qualifier = period) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HighlightsCard(highlights: ProfileHighlights?, onOpenGame: (Long) -> Unit) {
    ProfileCard(stringResource(R.string.profile_highlights), "profile-highlights") {
        when {
            highlights == null -> AwaitingFirstSync()
            highlights.isEmpty -> Text(
                stringResource(R.string.profile_no_unlocks), Modifier.testTag("profile-no-unlocks"),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                highlights.rarest?.let { rarest ->
                    Text(stringResource(R.string.profile_rarest), style = MaterialTheme.typography.labelLarge)
                    UnlockRow(rarest, detail = null, tag = "profile-rarest", onOpenGame = onOpenGame)
                    RarestQualifiers(rarest)
                }
                if (highlights.rarest != null && highlights.recent.isNotEmpty()) HorizontalDivider()
                if (highlights.recent.isNotEmpty()) {
                    // One disclosure for the list: every date here comes from the same Steam report.
                    ProvenanceDisclosure(
                        figure = ProvenanceFigure.UNLOCK_DATE,
                        title = stringResource(R.string.profile_recent),
                        qualifier = stringResource(R.string.profile_unlock_dates),
                    ) {
                        Text(stringResource(R.string.profile_recent), style = MaterialTheme.typography.labelLarge)
                    }
                    highlights.recent.forEachIndexed { index, unlock ->
                        UnlockRow(
                            unlock,
                            detail = unlock.unlockedAt?.let { UiFormat.date(it) },
                            tag = "profile-recent-$index",
                            onOpenGame = onOpenGame,
                        )
                    }
                }
            }
        }
    }
}

/** The whole row opens the game; the provenance markers sit outside it, as their own actions. */
@Composable
private fun UnlockRow(unlock: ProfileUnlock, detail: String?, tag: String, onOpenGame: (Long) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.profile_open_game, unlock.gameName),
            ) { onOpenGame(unlock.appId) }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(unlock.achievementName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                detail?.let { stringResource(R.string.profile_unlock_in_game, unlock.gameName, it) } ?: unlock.gameName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(TablerIcons.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The recorded percent is Steam's report at sync (Observed); the tier is Backlogium's (Inferred). */
@Composable
private fun RarestQualifiers(unlock: ProfileUnlock) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        unlock.recordedPercent?.let { percent ->
            val title = stringResource(R.string.profile_recorded_percent)
            val value = stringResource(R.string.profile_percent_of_players, formatRecordedPercent(percent))
            ProvenanceDisclosure(ProvenanceFigure.EARNED_PERCENT, title, Modifier.testTag("profile-rarest-percent"), value = value) {
                Text(value, style = MaterialTheme.typography.bodyMedium)
                Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        unlock.tier?.let { tier ->
            val title = stringResource(R.string.profile_rarity_tier)
            val value = analyticsRarityLabel(tier)
            ProvenanceDisclosure(ProvenanceFigure.RARITY_TIERS, title, Modifier.testTag("profile-rarest-tier"), value = value) {
                Text(value, style = MaterialTheme.typography.bodyMedium)
                Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** One decimal, as on Game detail: rarity's point is the difference between 0.8% and 8%. */
private fun formatRecordedPercent(percent: Double): String =
    NumberFormat.getPercentInstance().apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }.format(percent / 100.0)

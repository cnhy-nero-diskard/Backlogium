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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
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
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.ui.analytics.analyticsRarityLabel
import com.example.backlogium.ui.components.ProvenanceDisclosureLayout
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.BrandSteam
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
import kotlinx.coroutines.launch

private val HERO_AVATAR_SIZE = 64.dp

@Composable
fun PlayerProfileScreen(
    onBack: () -> Unit,
    onOpenGame: (Long) -> Unit,
    viewModel: PlayerProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    PlayerProfileContent(
        state, onBack, viewModel::setIdentityVisible, onOpenGame,
        onOpenSteamProfile = {
            // An https link, as Game detail's store link: Android hands it to the Steam app when
            // that app is installed and claims it, and to a browser otherwise.
            scope.launch { viewModel.steamProfileUrl()?.let { runCatching { uriHandler.openUri(it) } } }
        },
    )
}

/**
 * The profile, top to bottom in the order a screenshot crops it: the hero and the freshness line
 * fill the first viewport, and every section below names its own period in its heading, so a
 * cropped section still reads truthfully on its own.
 */
@Composable
internal fun PlayerProfileContent(
    state: PlayerProfileUiState,
    onBack: () -> Unit,
    onIdentityVisibleChange: (Boolean) -> Unit,
    onOpenGame: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSteamProfile: () -> Unit = {},
) {
    Column(modifier.fillMaxSize()) {
        val ready = state as? PlayerProfileUiState.Ready
        ProfileTopBar(
            identityVisible = ready?.identityVisible,
            onBack = onBack,
            onIdentityVisibleChange = onIdentityVisibleChange,
            onOpenSteamProfile = onOpenSteamProfile.takeIf { ready != null },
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

/** Back, title, and — once there is a profile to show — Steam and the identity toggle. */
@Composable
private fun ProfileTopBar(
    identityVisible: Boolean?,
    onBack: () -> Unit,
    onIdentityVisibleChange: (Boolean) -> Unit,
    onOpenSteamProfile: (() -> Unit)?,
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
        if (onOpenSteamProfile != null) {
            IconButton(onClick = onOpenSteamProfile, modifier = Modifier.testTag("profile-steam-link")) {
                Icon(TablerIcons.BrandSteam, stringResource(R.string.profile_steam_link))
            }
        }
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
    Column(Modifier.fillMaxWidth().testTag("profile-hero"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroAvatar(hero.avatarUrl)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = hero.personaName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_neutral_name),
                    modifier = Modifier.testTag("profile-name"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FreshnessLine(freshness)
            }
        }
        hero.progression?.let { ProgressionCard(it) }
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
private fun FreshnessLine(freshness: ProfileFreshness) {
    val (icon, text) = when (freshness) {
        ProfileFreshness.NeverSynced -> TablerIcons.Refresh to stringResource(R.string.profile_never_synced)
        is ProfileFreshness.Synced ->
            TablerIcons.Refresh to stringResource(R.string.profile_synced_at, UiFormat.dateTime(freshness.at))
        is ProfileFreshness.LastAttemptFailed ->
            TablerIcons.AlertTriangle to stringResource(R.string.profile_sync_failed, UiFormat.dateTime(freshness.lastSuccessAt))
    }
    Row(
        Modifier.semantics(mergeDescendants = true) { }.testTag("profile-freshness"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One figure: its headline with the provenance marker on the same line, then an optional caption.
 * The whole figure opens the explanation, and [spoken] carries value, unit, period, and any
 * meaning-changing qualifier together, since the period may be stated only by the section heading.
 * [inline] lays the figure out at its own width, for figures that sit side by side.
 */
@Composable
private fun ProfileFigure(
    figure: ProvenanceFigure,
    title: String,
    spoken: String,
    modifier: Modifier = Modifier,
    evidence: PlaytimeProvenance? = null,
    inline: Boolean = false,
    headline: @Composable () -> Unit,
    caption: @Composable ColumnScope.() -> Unit = {},
) {
    ProvenanceDisclosureLayout(figure, title, description = spoken, evidence = evidence) { action, marker ->
        Column(modifier.then(action), verticalArrangement = Arrangement.Center) {
            // A flow, not a row: when the value and its marker cannot share a line (narrow tiles,
            // large type), the marker drops beneath the value instead of squeezing it.
            FlowRow(
                if (inline) Modifier else Modifier.fillMaxWidth(),
                horizontalArrangement = if (inline) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
            ) {
                Box(Modifier.align(Alignment.CenterVertically).padding(end = 8.dp)) { headline() }
                marker?.let { Box(Modifier.align(Alignment.CenterVertically)) { it() } }
            }
            caption()
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun spoken(title: String, period: String, value: String) =
    stringResource(R.string.profile_spoken, title, period, value)

/** All-time Backlogium progression: the period is the card's heading, not each figure's marker. */
@Composable
private fun ProgressionCard(progression: ProfileProgression) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionLabel(stringResource(R.string.profile_all_time))
            val allTime = stringResource(R.string.profile_all_time_spoken)
            LevelFigure(progression, allTime)
            StreakFigure(progression, allTime)
        }
    }
}

@Composable
private fun LevelFigure(progression: ProfileProgression, period: String) {
    val level = stringResource(R.string.profile_level, UiFormat.count(progression.level))
    val into = UiFormat.count(progression.xpIntoLevel)
    val next = UiFormat.count(progression.xpForNext)
    val total = UiFormat.count(progression.totalXp)
    val imported = progression.includesImportedHistory
    val xp = stringResource(R.string.profile_xp_progress_spoken, into, next, total)
    val importedSpoken = stringResource(R.string.profile_imported_history_spoken)
    ProfileFigure(
        figure = ProvenanceFigure.XP,
        title = level,
        spoken = spoken(level, period, if (imported) stringResource(R.string.profile_spoken_qualified, xp, importedSpoken) else xp),
        modifier = Modifier.fillMaxWidth().testTag("profile-level"),
        headline = { Text(level, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
    ) {
        LinearProgressIndicator(
            progress = { progression.xpFraction },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics { },
        )
        Text(
            stringResource(R.string.profile_xp_progress, into, next, total),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (imported) {
            Text(stringResource(R.string.profile_imported_history), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * Home's streak wording: while today's quest is unmet the count reads as an intact "N-day streak"
 * that today has not extended yet, never as "N days" that would imply today already counts.
 */
@Composable
private fun StreakFigure(progression: ProfileProgression, period: String) {
    val current = if (progression.todayCounted) {
        pluralStringResource(R.plurals.home_streak_days, progression.currentStreak, UiFormat.count(progression.currentStreak))
    } else {
        stringResource(R.string.home_streak_pending, UiFormat.count(progression.currentStreak))
    }
    val longest = pluralStringResource(
        R.plurals.profile_longest_days, progression.longestStreak, UiFormat.count(progression.longestStreak),
    )
    val title = stringResource(R.string.profile_streak)
    ProfileFigure(
        figure = ProvenanceFigure.STREAKS,
        title = title,
        spoken = spoken(title, period, stringResource(R.string.profile_spoken_qualified, current, longest)),
        modifier = Modifier.fillMaxWidth().testTag("profile-streak"),
        headline = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(TablerIcons.Flame, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(current, style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        Text(longest, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A card whose heading names its period, with an optional trailing detail such as the dates. */
@Composable
private fun ProfileCard(title: String, tag: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        // Figures already reserve a 48dp touch target, so the gaps between them stay small.
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                detail?.let {
                    Text(it, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun AwaitingFirstSync() {
    Text(stringResource(R.string.profile_after_first_sync), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun QuestCard(quest: ProfileQuest?) {
    val heading = stringResource(R.string.profile_todays_quest)
    ProfileCard(heading, "profile-quest") {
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
        ProfileFigure(
            figure = ProvenanceFigure.QUEST,
            title = heading,
            spoken = stringResource(R.string.provenance_accessibility, heading, status),
            modifier = Modifier.fillMaxWidth().testTag("profile-quest-status"),
            headline = {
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
            },
        )
        val focus = quest.mode == QuestMode.GOAL_ONLY
        val played = stringResource(
            if (focus) R.string.profile_focus_of_goal else R.string.profile_played_of_goal,
            UiFormat.localizedMinutes(quest.minutesPlayed),
            UiFormat.localizedMinutes(quest.goalMinutes),
        )
        val playedTitle = stringResource(R.string.profile_played_today)
        ProfileFigure(
            figure = if (focus) ProvenanceFigure.CURRENT_FOCUS else ProvenanceFigure.PLAYTIME,
            title = playedTitle,
            spoken = stringResource(R.string.provenance_accessibility, playedTitle, played),
            modifier = Modifier.fillMaxWidth().testTag("profile-quest-minutes"),
            headline = { Text(played, style = MaterialTheme.typography.bodyMedium) },
        ) {
            LinearProgressIndicator(
                progress = {
                    if (quest.goalMinutes > 0) (quest.minutesPlayed.toFloat() / quest.goalMinutes).coerceIn(0f, 1f) else 0f
                },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { },
            )
        }
    }
}

@Composable
private fun ActivityCard(activity: ProfileActivity?) {
    ProfileCard(
        stringResource(R.string.profile_last_30_days),
        "profile-activity",
        detail = activity?.let { UiFormat.dateRange(it.start, it.endInclusive) },
    ) {
        if (activity == null) {
            AwaitingFirstSync()
            return@ProfileCard
        }
        if (activity.clipped) {
            Text(
                stringResource(R.string.profile_tracking_began, UiFormat.date(activity.start)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!activity.hasActivity) {
            Text(stringResource(R.string.profile_no_activity), Modifier.testTag("profile-no-activity"),
                style = MaterialTheme.typography.bodyMedium)
            return@ProfileCard
        }
        val period = stringResource(R.string.profile_last_30_days_spoken)
        val minutes = UiFormat.localizedMinutes(activity.trackedMinutes)
        val trackedTitle = stringResource(R.string.profile_tracked_play)
        val trackedValue = if (activity.includesSharedPlay) {
            stringResource(R.string.profile_spoken_qualified, minutes, stringResource(R.string.profile_includes_shared))
        } else {
            minutes
        }
        ProfileFigure(
            figure = if (activity.includesSharedPlay) ProvenanceFigure.SHARED_PLAYTIME else ProvenanceFigure.PLAYTIME,
            title = trackedTitle,
            spoken = spoken(trackedTitle, period, trackedValue),
            evidence = activity.provenance,
            modifier = Modifier.fillMaxWidth().testTag("profile-tracked"),
            headline = { Text(minutes, style = MaterialTheme.typography.titleLarge) },
        ) {
            Text(
                stringResource(if (activity.includesSharedPlay) R.string.profile_tracked_shared else R.string.profile_tracked_play),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayCountFigure(
                ProvenanceFigure.ACTIVITY, R.string.profile_active_days, activity.activeDays, period,
                Modifier.weight(1f).testTag("profile-active-days"),
            )
            DayCountFigure(
                ProvenanceFigure.QUEST, R.string.profile_quests_met, activity.questMetDays, period,
                Modifier.weight(1f).testTag("profile-quests-met"),
            )
        }
    }
}

/** A day count: the number as the headline and its label beneath, which carries the unit. */
@Composable
private fun DayCountFigure(figure: ProvenanceFigure, titleRes: Int, days: Int, period: String, modifier: Modifier) {
    val title = stringResource(titleRes)
    ProfileFigure(
        figure = figure,
        title = title,
        spoken = spoken(title, period, pluralStringResource(R.plurals.profile_days, days, UiFormat.count(days))),
        modifier = modifier,
        headline = { Text(UiFormat.count(days), style = MaterialTheme.typography.titleLarge) },
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    SectionLabel(stringResource(R.string.profile_rarest))
                    UnlockRow(rarest, detail = null, tag = "profile-rarest", onOpenGame = onOpenGame)
                    RarestFacts(rarest)
                }
                if (highlights.rarest != null && highlights.recent.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
                if (highlights.recent.isNotEmpty()) {
                    // One marker for the list: every date here comes from the same Steam report.
                    val title = stringResource(R.string.profile_recent)
                    ProvenanceDisclosureLayout(ProvenanceFigure.UNLOCK_DATE, title, description = title) { action, marker ->
                        Row(Modifier.fillMaxWidth().then(action), verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel(title, Modifier.weight(1f))
                            marker?.invoke()
                        }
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
private fun RarestFacts(unlock: ProfileUnlock) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        unlock.tier?.let { tier ->
            val title = stringResource(R.string.profile_rarity_tier)
            val value = analyticsRarityLabel(tier)
            ProfileFigure(
                ProvenanceFigure.RARITY_TIERS, title, stringResource(R.string.provenance_accessibility, title, value),
                Modifier.testTag("profile-rarest-tier"), inline = true,
                headline = {
                    Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.rarityHalo(tier))
                },
            )
        }
        unlock.recordedPercent?.let { percent ->
            val title = stringResource(R.string.profile_recorded_percent)
            val value = stringResource(R.string.profile_percent_of_players, formatRecordedPercent(percent))
            ProfileFigure(
                ProvenanceFigure.EARNED_PERCENT, title, stringResource(R.string.provenance_accessibility, title, value),
                Modifier.testTag("profile-rarest-percent"), inline = true,
                headline = { Text(value, style = MaterialTheme.typography.bodyMedium) },
            )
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

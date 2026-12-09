package com.example.backlogium.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.backlogium.R
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.ui.analytics.analyticsRarityLabel
import com.example.backlogium.ui.components.AchievementIcon
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.BrandSteam
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DotsVertical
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

@Composable
internal fun PlayerProfileContent(
    state: PlayerProfileUiState,
    onBack: () -> Unit,
    onIdentityVisibleChange: (Boolean) -> Unit,
    onOpenGame: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSteamProfile: () -> Unit = {},
) {
    val title = stringResource(R.string.profile_title)
    Column(modifier.fillMaxSize().semantics { paneTitle = title }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("profile-back")) {
                Icon(TablerIcons.ArrowLeft, stringResource(R.string.profile_back))
            }
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            if (state is PlayerProfileUiState.Ready) {
                if (state.freshness != ProfileFreshness.NeverSynced) {
                    ProfileStatsAction(state, Modifier.weight(1f, fill = false))
                }
                ProfileOverflowMenu(state.identityVisible, onIdentityVisibleChange)
            }
        }
        when (state) {
            PlayerProfileUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            PlayerProfileUiState.NotConnected -> Text(
                stringResource(R.string.profile_not_connected),
                Modifier.padding(16.dp).testTag("profile-not-connected"),
                style = MaterialTheme.typography.bodyLarge,
            )
            is PlayerProfileUiState.Ready -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProfileHeroSection(state, onOpenSteamProfile)
                if (state.freshness != ProfileFreshness.NeverSynced) {
                    state.quest?.let { QuestCard(it) }
                    ActivityCard(state.activity)
                    HighlightsCard(state.highlights, onOpenGame)
                }
            }
        }
    }
}

@Composable
private fun ProfileStatsAction(state: PlayerProfileUiState.Ready, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.profile_about_stats)
    TextButton(
        onClick = { open = true },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Text(title)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ProfileStatsSection(stringResource(R.string.profile_stats_progression)) {
                        Text(stringResource(R.string.profile_stats_progression_detail))
                        if (state.hero.progression?.includesImportedHistory == true) {
                            Text(stringResource(R.string.profile_imported_history))
                        }
                    }
                    ProfileStatsSection(stringResource(R.string.profile_stats_activity)) {
                        Text(stringResource(R.string.profile_stats_activity_detail))
                        val activity = state.activity
                        if (activity?.includesSharedPlay == true) {
                            Text(stringResource(R.string.profile_stats_shared))
                        }
                        activity?.provenance?.estimatedMinutes?.takeIf { it > 0 }?.let {
                            Text(stringResource(R.string.profile_stats_estimated, UiFormat.localizedMinutes(it)))
                        }
                    }
                    ProfileStatsSection(stringResource(R.string.profile_highlights)) {
                        Text(stringResource(R.string.profile_stats_achievements_detail))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.provenance_close)) }
            },
        )
    }
}

/**
 * The identity preference is set once and then left alone, so it lives behind the overflow rather
 * than in the hero, where it would be printed into every screenshot of the profile.
 */
@Composable
private fun ProfileOverflowMenu(identityVisible: Boolean, onIdentityVisibleChange: (Boolean) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("profile-overflow")) {
            Icon(TablerIcons.DotsVertical, stringResource(R.string.profile_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.profile_identity_setting)) },
                onClick = {
                    onIdentityVisibleChange(!identityVisible)
                    expanded = false
                },
                modifier = Modifier.testTag("profile-identity-toggle").semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(identityVisible)
                },
                trailingIcon = { Checkbox(checked = identityVisible, onCheckedChange = null) },
            )
        }
    }
}

@Composable
private fun ProfileStatsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun ProfileHeroSection(
    state: PlayerProfileUiState.Ready,
    onOpenSteamProfile: () -> Unit,
) {
    val hero = state.hero
    Column(
        Modifier.fillMaxWidth().testTag("profile-hero"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            HeroAvatar(hero.avatarUrl)
            Text(
                text = hero.personaName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.profile_neutral_name),
                modifier = Modifier.weight(1f).testTag("profile-name"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Tinted from the hero card's own gold rather than secondaryContainer, which this
            // theme leaves at Material's baseline lilac.
            val colors = MaterialTheme.colorScheme
            FilledTonalIconButton(
                onClick = onOpenSteamProfile,
                modifier = Modifier.testTag("profile-steam-link"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = lerp(colors.surface, colors.primary, 0.14f),
                    contentColor = colors.primary,
                ),
            ) {
                Icon(TablerIcons.BrandSteam, stringResource(R.string.profile_steam_link))
            }
        }
        FreshnessLine(state.freshness)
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
            contentScale = ContentScale.Crop,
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
        Icon(
            icon, null, Modifier.size(16.dp),
            tint = if (freshness is ProfileFreshness.LastAttemptFailed) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Announce the value with its period even when the heading is the only visible period label. */
@Composable
private fun ProfileFigure(
    spoken: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.clearAndSetSemantics { contentDescription = spoken }, content = content)
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun spoken(title: String, period: String, value: String) =
    stringResource(R.string.profile_spoken, title, period, value)

@Composable
private fun ProgressionCard(progression: ProfileProgression) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = lerp(colors.surface, colors.primary, 0.09f)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(stringResource(R.string.profile_all_time), Modifier.semantics { heading() })
            val allTime = stringResource(R.string.profile_all_time_spoken)
            LevelFigure(progression, allTime)
            HorizontalDivider(color = colors.outlineVariant)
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
    val xp = stringResource(R.string.profile_xp_progress_spoken, into, next, total)
    ProfileFigure(
        spoken = spoken(level, period, xp),
        modifier = Modifier.fillMaxWidth().testTag("profile-level"),
    ) {
        val typography = MaterialTheme.typography
        Text(
            displayNumeral(level, UiFormat.count(progression.level), typography.titleMedium),
            style = typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        ProfileProgressBar(progression.xpFraction)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.profile_xp_to_next, into, next),
                Modifier.padding(end = 12.dp),
                style = typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.profile_xp_total, total), style = typography.titleSmall)
        }
    }
}

/**
 * Sets a hero numeral in the display face that Home already uses for level and streak counts
 * (Orbitron, through the headline roles), with the words around it in [wordStyle]. It stays one
 * text node, so the localized sentence and what a screen reader hears are unchanged; if the numeral
 * cannot be found in a translation, the whole line keeps the caller's style.
 */
private fun displayNumeral(text: String, numeral: String, wordStyle: TextStyle): AnnotatedString {
    val start = text.lastIndexOf(numeral)
    if (start < 0) return AnnotatedString(text)
    val words = wordStyle.toSpanStyle().copy(fontWeight = FontWeight.Medium)
    return buildAnnotatedString {
        append(text)
        if (start > 0) addStyle(words, 0, start)
        if (start + numeral.length < text.length) addStyle(words, start + numeral.length, text.length)
    }
}

@Composable
private fun ProfileProgressBar(fraction: Float) {
    val colors = MaterialTheme.colorScheme
    // A gold-tinted track keeps the fill at 3.9:1 or more against it in both themes, and the stop
    // indicator marks the bar's full length in primary, which a surface-coloured track cannot show.
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(10.dp).clearAndSetSemantics { },
        trackColor = lerp(colors.surface, colors.primary, 0.3f),
    )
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
        spoken = spoken(title, period, stringResource(R.string.profile_spoken_qualified, current, longest)),
        modifier = Modifier.fillMaxWidth().testTag("profile-streak"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(TablerIcons.Flame, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            val line = if (progression.todayCounted) stringResource(R.string.profile_current_streak, current) else current
            Text(
                displayNumeral(line, UiFormat.count(progression.currentStreak), MaterialTheme.typography.titleMedium),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Text(longest, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A card whose heading names its period, with an optional trailing detail such as the dates. */
@Composable
private fun ProfileCard(title: String, tag: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        Modifier.fillMaxWidth().testTag(tag),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                detail?.let {
                    Text(it, Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun QuestCard(quest: ProfileQuest) {
    val heading = stringResource(R.string.profile_todays_quest)
    ProfileCard(heading, "profile-quest") {
        val status = stringResource(
            when {
                quest.creditUnavailable -> R.string.profile_quest_unavailable
                quest.met -> R.string.home_complete
                else -> R.string.home_in_progress
            },
        )
        val spokenStatus = stringResource(R.string.provenance_accessibility, heading, status)
        Row(
            Modifier.testTag("profile-quest-status").clearAndSetSemantics { contentDescription = spokenStatus },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when {
                    quest.creditUnavailable -> TablerIcons.AlertTriangle
                    quest.met -> TablerIcons.CircleCheck
                    else -> TablerIcons.Clock
                },
                null,
                Modifier.size(20.dp),
                tint = if (quest.met && !quest.creditUnavailable) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(status, style = MaterialTheme.typography.titleMedium)
        }
        val focus = quest.mode == QuestMode.GOAL_ONLY
        val played = stringResource(
            if (focus) R.string.profile_focus_of_goal else R.string.profile_played_of_goal,
            UiFormat.localizedMinutes(quest.minutesPlayed),
            UiFormat.localizedMinutes(quest.goalMinutes),
        )
        val playedTitle = stringResource(R.string.profile_played_today)
        ProfileFigure(
            spoken = stringResource(R.string.provenance_accessibility, playedTitle, played),
            modifier = Modifier.fillMaxWidth().testTag("profile-quest-minutes"),
        ) {
            Text(played, style = MaterialTheme.typography.bodyMedium)
            if (!quest.creditUnavailable && quest.goalMinutes > 0) {
                ProfileProgressBar((quest.minutesPlayed.toFloat() / quest.goalMinutes).coerceIn(0f, 1f))
            }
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
            Text(stringResource(R.string.profile_activity_unavailable), style = MaterialTheme.typography.bodyMedium)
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
        val playtime = stringResource(R.string.profile_playtime)
        ProfileFigure(
            spoken = spoken(playtime, period, minutes),
            modifier = Modifier.fillMaxWidth().testTag("profile-tracked"),
        ) {
            Text(minutes, style = MaterialTheme.typography.titleLarge)
            Text(playtime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DayCountFigure(
                R.string.profile_active_days, activity.activeDays, period,
                Modifier.weight(1f).testTag("profile-active-days"),
            )
            DayCountFigure(
                R.string.profile_quests_met, activity.questMetDays, period,
                Modifier.weight(1f).testTag("profile-quests-met"),
            )
        }
    }
}

/** A day count: the number as the headline and its label beneath, which carries the unit. */
@Composable
private fun DayCountFigure(titleRes: Int, days: Int, period: String, modifier: Modifier) {
    val title = stringResource(titleRes)
    ProfileFigure(
        spoken = spoken(title, period, pluralStringResource(R.plurals.profile_days, days, UiFormat.count(days))),
        modifier = modifier,
    ) {
        Text(UiFormat.count(days), style = MaterialTheme.typography.titleLarge)
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HighlightsCard(highlights: ProfileHighlights?, onOpenGame: (Long) -> Unit) {
    ProfileCard(stringResource(R.string.profile_highlights), "profile-highlights") {
        when {
            highlights == null -> Text(stringResource(R.string.profile_highlights_loading), style = MaterialTheme.typography.bodyMedium)
            highlights.isEmpty -> Text(
                stringResource(R.string.profile_no_unlocks), Modifier.testTag("profile-no-unlocks"),
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                highlights.rarest?.let { rarest ->
                    SectionLabel(stringResource(R.string.profile_rarest), Modifier.semantics { heading() })
                    UnlockRow(rarest, detail = null, tag = "profile-rarest", onOpenGame = onOpenGame, showRarity = true)
                }
                if (highlights.rarest != null && highlights.recent.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                }
                if (highlights.recent.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.profile_recent), Modifier.semantics { heading() })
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

@Composable
private fun UnlockRow(
    unlock: ProfileUnlock,
    detail: String?,
    tag: String,
    onOpenGame: (Long) -> Unit,
    showRarity: Boolean = false,
) {
    val auraLabel = unlock.tier?.takeUnless { showRarity }?.let { analyticsRarityLabel(it) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.profile_open_game, unlock.gameName),
            ) { onOpenGame(unlock.appId) }
            .semantics { if (auraLabel != null) stateDescription = auraLabel }
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AchievementIcon(unlock.achievementName, unlock.iconUrl, unlock.tier, cacheOnly = true)
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(unlock.achievementName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                detail?.let { stringResource(R.string.profile_unlock_in_game, unlock.gameName, it) } ?: unlock.gameName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showRarity) RarestFacts(unlock)
        }
        Icon(TablerIcons.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RarestFacts(unlock: ProfileUnlock) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        unlock.recordedPercent?.let { percent ->
            Text(
                stringResource(R.string.profile_percent_of_players, formatRecordedPercent(percent)),
                Modifier.testTag("profile-rarest-percent"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        unlock.tier?.let { tier ->
            val value = analyticsRarityLabel(tier)
            val spoken = stringResource(R.string.provenance_accessibility, stringResource(R.string.profile_rarity_tier), value)
            Text(
                value,
                Modifier.testTag("profile-rarest-tier").clearAndSetSemantics { contentDescription = spoken },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.rarityHalo(tier),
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

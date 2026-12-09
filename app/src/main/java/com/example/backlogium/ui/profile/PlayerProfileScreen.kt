package com.example.backlogium.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.backlogium.R
import com.example.backlogium.ui.analytics.analyticsRarityLabel
import com.example.backlogium.ui.components.AchievementIcon
import com.example.backlogium.ui.theme.achievementProgress
import com.example.backlogium.ui.theme.overrunExcess
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Activity
import compose.icons.tablericons.AlertTriangle
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.Award
import compose.icons.tablericons.BrandSteam
import compose.icons.tablericons.CalendarEvent
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.Flame
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Target
import compose.icons.tablericons.Trophy
import compose.icons.tablericons.User
import java.math.RoundingMode
import java.text.NumberFormat
import kotlinx.coroutines.launch

private val HERO_AVATAR_SIZE = 64.dp
private val LEVEL_EMBLEM_SIZE = 64.dp

/** How far the gold ramp's deep end leans toward the overrun red; keeps the level numeral at 5:1. */
private const val EMBER_MIX = 0.35f

/** Faded enough to read as a source note, still 4.5:1 or better on either card wash. */
private const val SOURCE_CAPTION_ALPHA = 0.8f

/** Card content width, in font-scaled dp, at which two lifetime figures sit side by side. */
private val TWO_FIGURE_MIN_WIDTH = 320.dp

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
                    // An even split with the title keeps both readable at large type. The action is
                    // right-aligned within its half, so the half's unused width falls between the title
                    // and the actions instead of after the overflow button.
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { ProfileStatsAction(state) }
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
                    state.lifetime?.let { LifetimeCard(it) }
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
                    ProfileStatsSection(stringResource(R.string.profile_lifetime)) {
                        Text(stringResource(R.string.profile_stats_lifetime_steam))
                        Text(stringResource(R.string.profile_stats_lifetime_achievements))
                        Text(stringResource(R.string.profile_stats_lifetime_tracked))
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
        val context = LocalContext.current
        val request = remember(avatarUrl, context) {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .networkCachePolicy(CachePolicy.DISABLED)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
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
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).testTag("profile-avatar-fallback"),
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
    // Gold where the level sits, cooling toward steel blue: the app's two hues, washed light enough
    // that every text role on the card keeps AA contrast against it in both themes.
    val wash = Brush.linearGradient(
        listOf(
            lerp(colors.surface, colors.primary, 0.22f),
            lerp(colors.surface, colors.primary, 0.07f),
            lerp(colors.surface, colors.secondary, 0.16f),
        ),
    )
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent, contentColor = colors.onSurface),
    ) {
        Column(Modifier.background(wash).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(stringResource(R.string.profile_all_time), Modifier.semantics { heading() })
            val allTime = stringResource(R.string.profile_all_time_spoken)
            LevelFigure(progression, allTime)
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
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
        val variant = MaterialTheme.colorScheme.onSurfaceVariant
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelEmblem(UiFormat.count(progression.level))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.profile_level_label), style = typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.profile_xp_total, total), style = typography.bodyMedium, color = variant)
            }
        }
        Spacer(Modifier.height(12.dp))
        ProfileProgressBar(progression.xpFraction)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.profile_xp_to_next, into, next), style = typography.bodySmall, color = variant)
    }
}

/**
 * The level numeral on its own gold plate. Set apart from the "Backlogium level" label, its display
 * size reads as a badge the player earned rather than one word of a sentence that grew. The plate
 * shares the XP bar's ember-to-gold ramp; the numeral keeps at least 5:1 against both ends.
 */
@Composable
private fun LevelEmblem(numeral: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .defaultMinSize(minWidth = LEVEL_EMBLEM_SIZE, minHeight = LEVEL_EMBLEM_SIZE)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(colors.primary, ember(colors))))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            numeral,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onPrimary,
            maxLines = 1,
        )
    }
}

/** The deeper end of the gold ramp: gold pulled toward the overrun's red. */
private fun ember(colors: ColorScheme) = lerp(colors.primary, colors.overrunExcess, EMBER_MIX)

/**
 * XP toward the next level. The fill runs ember to gold across its own length, so its leading edge
 * always lands on the primary gold however far it has filled; both ends keep 3:1 or more against
 * the gold-tinted track.
 */
@Composable
private fun ProfileProgressBar(fraction: Float) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(lerp(colors.surface, colors.primary, 0.3f))
            .clearAndSetSemantics { },
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(ember(colors), colors.primary))),
        )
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
        spoken = spoken(title, period, stringResource(R.string.profile_spoken_qualified, current, longest)),
        modifier = Modifier.fillMaxWidth().testTag("profile-streak"),
    ) {
        val colors = MaterialTheme.colorScheme
        val typography = MaterialTheme.typography
        Row(verticalAlignment = Alignment.CenterVertically) {
            FigureMark(TablerIcons.Flame, colors.primary, secondHue = colors.overrunExcess, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                val line = if (progression.todayCounted) stringResource(R.string.profile_current_streak, current) else current
                Text(
                    accentNumeral(line, UiFormat.count(progression.currentStreak), typography.headlineSmall, colors.primary),
                    style = typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(longest, style = typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * Marks the numeral in a line with the display face and the accent colour at the line's own size.
 * It stays one text node, so the localized sentence and what a screen reader hears are unchanged;
 * if the numeral cannot be found in a translation, the line is left plain.
 */
private fun accentNumeral(text: String, numeral: String, display: TextStyle, accent: Color): AnnotatedString {
    val start = text.lastIndexOf(numeral)
    if (start < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(fontFamily = display.fontFamily, color = accent, fontWeight = FontWeight.Bold), start, start + numeral.length)
    }
}

/**
 * A figure's icon on a tile washed in its source's hue. The hue is never the only cue: every
 * figure also carries its label, and each group its source caption.
 */
@Composable
private fun FigureMark(icon: ImageVector, hue: Color, secondHue: Color = hue, size: Dp = 36.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.linearGradient(listOf(hue.copy(alpha = 0.26f), secondHue.copy(alpha = 0.10f)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(size * 0.55f), tint = hue)
    }
}

/**
 * Where a group of figures comes from. Provenance, not a heading to read before the numbers, so it
 * sits smaller and fainter than the figures' own labels, with the source's mark beside it. The
 * faded colour still clears 4.5:1 on the card in both themes.
 */
@Composable
private fun SourceCaption(text: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SOURCE_CAPTION_ALPHA)
    Row(modifier.semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(12.dp), tint = color)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** A card whose heading names its period, with an optional trailing detail such as the dates. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileCard(
    title: String,
    tag: String,
    detail: String? = null,
    wash: Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        Modifier.fillMaxWidth().testTag(tag),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.surfaceVariant),
    ) {
        Column(
            Modifier.then(if (wash != null) Modifier.background(wash) else Modifier).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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

/**
 * The player as a whole: Steam's account figures, labelled as Steam's, then the days Backlogium
 * itself has tracked since it began. Each group names its own scope, so a cropped screenshot of
 * either still says where its numbers come from.
 */
@Composable
private fun LifetimeCard(lifetime: ProfileLifetime) {
    val colors = MaterialTheme.colorScheme
    val steamHue = colors.secondary
    val trackedHue = colors.primary
    // Steel blue behind Steam's figures at the top, gold behind Backlogium's own at the bottom.
    val wash = Brush.verticalGradient(
        listOf(lerp(colors.surface, steamHue, 0.14f), colors.surface, lerp(colors.surface, trackedHue, 0.10f)),
    )
    ProfileCard(stringResource(R.string.profile_lifetime), "profile-lifetime", wash = wash) {
        val steamPeriod = stringResource(R.string.profile_from_steam_spoken)
        val steamFigures = buildList {
            lifetime.steam?.let { steam ->
                add(
                    LifetimeFigureSpec(
                        UiFormat.localizedMinutes(steam.playtimeMinutes), R.string.profile_steam_playtime, "profile-steam-playtime",
                        UiFormat.localizedMinutes(steam.playtimeMinutes), TablerIcons.Clock, steamHue,
                    ),
                )
                add(
                    LifetimeFigureSpec(
                        UiFormat.count(steam.gamesOwned), R.string.profile_games_owned, "profile-games-owned",
                        pluralStringResource(R.plurals.profile_games, steam.gamesOwned, UiFormat.count(steam.gamesOwned)),
                        TablerIcons.DeviceGamepad, steamHue,
                    ),
                )
                steam.steamLevel?.let { level ->
                    add(
                        LifetimeFigureSpec(
                            UiFormat.count(level), R.string.profile_steam_level, "profile-steam-level", UiFormat.count(level),
                            TablerIcons.Award, steamHue,
                        ),
                    )
                }
            }
        }
        // A zero would read as a result; the highlights card already says why none are shown.
        val achievementsFigure = lifetime.achievementsUnlocked?.takeIf { it > 0 }?.let { unlocked ->
            LifetimeFigureSpec(
                UiFormat.count(unlocked), R.string.profile_achievements_unlocked, "profile-achievements-unlocked",
                pluralStringResource(R.plurals.profile_achievements, unlocked, UiFormat.count(unlocked)),
                // The trophy purple Library already uses for unlocked achievement progress.
                TablerIcons.Trophy, colors.achievementProgress,
            )
        }
        if (steamFigures.isNotEmpty()) {
            SourceCaption(stringResource(R.string.profile_from_steam), TablerIcons.BrandSteam)
            LifetimeFigureGrid(steamFigures, steamPeriod)
        }
        if (achievementsFigure != null) {
            if (steamFigures.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant.copy(alpha = 0.6f))
            }
            SectionLabel(stringResource(R.string.profile_all_time), Modifier.semantics { heading() })
            LifetimeFigureGrid(listOf(achievementsFigure), stringResource(R.string.profile_all_time_spoken))
        }
        when (val tracked = lifetime.tracked) {
            ProfileTracked.Loading -> Unit
            ProfileTracked.None -> Text(
                stringResource(R.string.profile_no_tracked_history),
                Modifier.testTag("profile-no-tracked-history"),
                style = MaterialTheme.typography.bodyMedium,
            )
            is ProfileTracked.Since -> {
                if (steamFigures.isNotEmpty() || achievementsFigure != null) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outlineVariant.copy(alpha = 0.6f))
                }
                val since = UiFormat.date(tracked.start)
                SourceCaption(stringResource(R.string.profile_tracked_since, since), TablerIcons.Activity)
                val period = stringResource(R.string.profile_tracked_since_spoken, since)
                LifetimeFigureGrid(
                    listOf(
                        LifetimeFigureSpec(
                            UiFormat.count(tracked.activeDays), R.string.profile_active_days, "profile-active-days",
                            pluralStringResource(R.plurals.profile_days, tracked.activeDays, UiFormat.count(tracked.activeDays)),
                            TablerIcons.CalendarEvent, trackedHue,
                        ),
                        LifetimeFigureSpec(
                            UiFormat.count(tracked.questMetDays), R.string.profile_quests_met, "profile-quests-met",
                            pluralStringResource(R.plurals.profile_days, tracked.questMetDays, UiFormat.count(tracked.questMetDays)),
                            TablerIcons.Target, trackedHue,
                        ),
                    ),
                    period,
                )
            }
        }
    }
}

/**
 * A lifetime figure: what is shown, its label, the value with its unit as a screen reader hears it,
 * and the icon and hue of its tile.
 */
private data class LifetimeFigureSpec(
    val value: String,
    val titleRes: Int,
    val tag: String,
    val spokenValue: String,
    val icon: ImageVector,
    val hue: Color,
)

/**
 * Two figures per row where a tile, a value such as "1 hr 35 mins", and a gutter fit side by side;
 * one per row on narrow screens and large type, measured in the font scale's own units.
 */
@Composable
private fun LifetimeFigureGrid(figures: List<LifetimeFigureSpec>, period: String) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = if (maxWidth / LocalDensity.current.fontScale >= TWO_FIGURE_MIN_WIDTH) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            figures.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { figure ->
                        val title = stringResource(figure.titleRes)
                        ProfileFigure(
                            spoken = spoken(title, period, figure.spokenValue),
                            modifier = Modifier.weight(1f).testTag(figure.tag),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FigureMark(figure.icon, figure.hue)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(figure.value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        title, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (row.size < perRow) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HighlightsCard(highlights: ProfileHighlights?, onOpenGame: (Long) -> Unit) {
    ProfileCard(
        stringResource(R.string.profile_highlights),
        "profile-highlights",
        detail = stringResource(R.string.profile_all_time),
    ) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RarestFacts(unlock: ProfileUnlock) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        unlock.recordedPercent?.let { percent ->
            val value = stringResource(R.string.profile_percent_of_players, formatRecordedPercent(percent))
            val spokenPercent = spoken(
                stringResource(R.string.profile_rarest),
                stringResource(R.string.profile_all_time_spoken),
                value,
            )
            Text(
                value,
                Modifier.testTag("profile-rarest-percent").clearAndSetSemantics {
                    contentDescription = spokenPercent
                },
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

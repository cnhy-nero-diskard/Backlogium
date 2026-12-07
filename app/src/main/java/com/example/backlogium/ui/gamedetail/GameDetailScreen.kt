package com.example.backlogium.ui.gamedetail

import androidx.compose.ui.semantics.stateDescription
import compose.icons.tablericons.InfoCircle
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import android.text.format.Formatter
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.domain.AchievementHydrationState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.AchievementRefreshOutcome
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.gamification.RarityStanding
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecencyBadge
import com.example.backlogium.ui.components.SteamArtworkWithFallback
import com.example.backlogium.ui.components.VisibilityChangeDialog
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.CircleMinus
import compose.icons.tablericons.Clock
import compose.icons.tablericons.ArrowsSort
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Trophy
import compose.icons.tablericons.User
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

private const val STEAM_STORE_URL_PREFIX = "https://store.steampowered.com/app/"

enum class GameDetailPresentation {
    FULL_DESTINATION,
    COLLECTION_OVERLAY,
}

/**
 * One game: its own summary — art, playtime, HowLongToBeat lengths, achievement completion, XP,
 * and its current Steam concurrent-player count when available (add-active-player-count) — above
 * its achievement list, which is sortable by date achieved or rarity and shows each achievement's
 * description and unlock rate (enhance-game-detail).
 *
 * The summary is a header section on this same scrolling list rather than a tab, so the achievement
 * list stays one glance away, and it renders even for a game with no achievement data at all —
 * a game screen showing nothing but an empty state was the gap this closed.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun GameDetailScreen(
    appId: Long? = null,
    presentation: GameDetailPresentation = GameDetailPresentation.FULL_DESTINATION,
    viewModel: GameDetailViewModel = hiltViewModel(),
    onAccentColorChanged: (Color?) -> Unit = {},
    onRemoved: () -> Unit = {},
    /**
     * Leave this surface. Raised when the game becomes hidden — from this screen's own hide
     * action, or from anywhere else while it happens to be open — so the player lands back where
     * they came from rather than on a detail screen for a game that is no longer in the library.
     */
    onDismiss: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val detailAppId = appId ?: viewModel.appId
    val desktopLaunch by remember(viewModel, detailAppId) { viewModel.desktopLaunch(detailAppId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle, state.dismissed) {
        if (!state.dismissed) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshDesktopWhileVisible()
        }
    }
    val visitToken = rememberSaveable(detailAppId) { java.util.UUID.randomUUID().toString() }
    val favoriteViewModel: GameFavoriteViewModel = hiltViewModel(key = "favorite-$detailAppId")
    val favoriteState by favoriteViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(detailAppId) { favoriteViewModel.show(detailAppId) }
    val artworkViewModel: GameArtworkViewModel = hiltViewModel(key = "artwork-$detailAppId")
    val artworkState by artworkViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(detailAppId) { artworkViewModel.show(detailAppId) }

    LaunchedEffect(viewModel, appId) {
        appId?.let(viewModel::setAppId)
        viewModel.beginVisit(visitToken)
        viewModel.startPolling()
        viewModel.startBrowsing()
    }
    LaunchedEffect(viewModel, onRemoved) {
        viewModel.removedSharedGameEvents.collect { onRemoved() }
    }
    LaunchedEffect(state.dismissed) {
        if (state.dismissed) onDismiss()
    }

    DisposableEffect(viewModel) {
        onDispose { viewModel.endPresentation() }
    }

    state.hideEffect?.let { effect ->
        VisibilityChangeDialog(
            effect = effect,
            onConfirm = viewModel::confirmHide,
            onDismiss = viewModel::dismissHide,
        )
    }

    GameDetailContent(state.copy(desktopLaunch = desktopLaunch.takeUnless { state.loading }),
        detailAppId, presentation, favoriteState, artworkState,
        GameDetailActions(
            onFavorite = favoriteViewModel::toggle, onArtwork = artworkViewModel::select,
            onRemoveSharedGame = viewModel::removeSharedGame, onSetManualPlaytime = viewModel::setManualPlaytime,
            onHide = viewModel::requestHide, onSort = viewModel::setSort, onReverseSort = viewModel::reverseSort, onFilter = viewModel::setFilter,
            onRefreshAchievements = viewModel::refreshAchievements,
            onRetryAchievementCatalogue = viewModel::retryAchievements,
            onRefreshPlayerCount = viewModel::refreshPlayerCount,
            onCheckDesktop = viewModel::checkDesktop,
            onLaunchOnDesktop = { pairingId -> viewModel.launchOnDesktop(detailAppId, pairingId) },
        ), onAccentColorChanged)
}

internal data class GameDetailActions(
    val onFavorite: () -> Unit = {},
    val onArtwork: (com.example.backlogium.domain.GameArtworkVariant?) -> Unit = {},
    val onRemoveSharedGame: () -> Unit = {},
    val onSetManualPlaytime: (Double) -> Unit = {},
    val onHide: () -> Unit = {},
    val onSort: (AchievementSort) -> Unit = {},
    val onReverseSort: () -> Unit = {},
    val onFilter: (AchievementFilter) -> Unit = {},
    val onRefreshAchievements: () -> Unit = {},
    val onRetryAchievementCatalogue: () -> Unit = {},
    val onRefreshPlayerCount: () -> Unit = {},
    val onCheckDesktop: (String) -> Unit = {},
    val onLaunchOnDesktop: (String) -> Unit = {},
)

/** Common production body for full destinations and collection overlays. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun GameDetailContent(
    state: GameDetailUiState,
    appId: Long,
    presentation: GameDetailPresentation = GameDetailPresentation.FULL_DESTINATION,
    favoriteState: FavoriteActionState = FavoriteActionState(),
    artworkState: ArtworkActionState = ArtworkActionState(),
    actions: GameDetailActions = GameDetailActions(),
    onAccentColorChanged: (Color?) -> Unit = {},
) {
    val overlay = presentation == GameDetailPresentation.COLLECTION_OVERLAY
    val urls = remember(appId, artworkState.preference?.variant) {
        SteamIconMapper.coverUrls(appId, artworkState.preference?.variant)
    }
    var accentColor by remember(urls) { mutableStateOf<Color?>(null) }
    var placeholder by remember(urls) { mutableStateOf(false) }
    val resolved: (Bitmap?, Boolean) -> Unit = { bitmap, exhausted ->
        placeholder = exhausted
        accentColor = bitmap?.let { averageColor(it).mutedForBackdrop() }
    }
    LaunchedEffect(presentation, accentColor) {
        if (!overlay) onAccentColorChanged(accentColor)
    }
    GameDetailPresentationLayout(
        presentation = presentation,
        accentColor = accentColor,
        isRefreshing = state.isRefreshingPlayerCount,
        onRefresh = actions.onRefreshPlayerCount,
    ) {
        GameDetailList(
            state.copy(summary = state.summary.copy(headerUrl = urls.first())),
            appId, urls.drop(1), favoriteState, artworkState, placeholder, actions, resolved,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GameDetailPresentationLayout(
    presentation: GameDetailPresentation,
    accentColor: Color?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit,
) {
    val overlay = presentation == GameDetailPresentation.COLLECTION_OVERLAY
    Box(
        modifier = Modifier.fillMaxSize().then(
            if (overlay) {
                Modifier.background(MaterialTheme.colorScheme.background).then(
                    accentColor?.let { Modifier.background(gameDetailWash(it)) } ?: Modifier,
                )
            } else Modifier,
        ),
    ) {
        if (overlay) {
            content()
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) { content() }
        }
    }
}

@Composable
private fun GameDetailList(
    state: GameDetailUiState,
    appId: Long,
    artworkFallbackUrls: List<String>,
    favoriteState: FavoriteActionState,
    artworkState: ArtworkActionState,
    placeholder: Boolean,
    actions: GameDetailActions,
    onCoverResolved: (Bitmap?, Boolean) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game-detail-list")
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            GameSummarySection(
                name = state.gameName,
                appId = appId,
                artworkFallbackUrls = artworkFallbackUrls,
                summary = state.summary,
                installation = state.installation,
                desktopLaunchControl = {
                    state.desktopLaunch?.let { launch ->
                        DesktopLaunchControl(
                            launch,
                            onCheck = { actions.onCheckDesktop(launch.pairingId) },
                            onLaunch = { actions.onLaunchOnDesktop(launch.pairingId) },
                        )
                    }
                },
                onRemoveSharedGame = actions.onRemoveSharedGame,
                onSetManualPlaytime = actions.onSetManualPlaytime,
                hidePending = state.hidePreviewing,
                onHide = actions.onHide,
                favoriteState = favoriteState,
                onFavorite = actions.onFavorite,
                onCoverResolved = onCoverResolved,
                artworkControls = { GameArtworkControls(appId, placeholder, artworkState, actions.onArtwork) },
            )
        }
        state.rarityStanding?.let { standing ->
            item { RarityStandingSection(standing) }
        }
        if (state.allUnlocked) {
            item { GameCompletedBanner() }
        }
        item { AchievementRefreshControl(state.achievementRefresh, actions.onRefreshAchievements) }
        item { AchievementAvailability(state, actions.onRetryAchievementCatalogue) }
        if (state.hasAchievementRows) {
            item {
                AchievementFilterControl(state.filter, actions.onFilter)
                AchievementSortControl(
                    selected = state.sort,
                    reversed = state.sortReversed,
                    onReverse = actions.onReverseSort,
                    onSelect = actions.onSort,
                )
            }
            if (state.achievements.isEmpty()) {
                item {
                    Text(
                        when {
                            state.filter == AchievementFilter.LOCKED && state.hasUnknownAchievementProgress ->
                                "No confirmed locked achievements."
                            state.filter == AchievementFilter.LOCKED -> "No locked achievements."
                            else -> "No unlocked achievements yet."
                        },
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(state.achievements, key = { it.apiName }) { achievement ->
                AchievementRow(achievement)
            }
        }
    }
}

private fun gameDetailWash(accentColor: Color): Brush = Brush.verticalGradient(
    colorStops = arrayOf(
        0f to accentColor.copy(alpha = 0.75f),
        0.45f to accentColor.copy(alpha = 0.32f),
        1f to Color.Transparent,
    ),
)

/**
 * The first successful artwork candidate's muted average color, re-derived whenever the art itself
 * changes. The decoded banner supplies its pixels directly without a second image request.
 */
/**
 * Downsamples to a handful of pixels and averages them — a dominant-color estimate good enough
 * for a background wash, without pulling in a palette library for one number.
 */
private fun averageColor(bitmap: Bitmap): Color {
    val sample = Bitmap.createScaledBitmap(bitmap, 12, 12, true)
    val pixels = IntArray(sample.width * sample.height)
    sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
    var r = 0L
    var g = 0L
    var b = 0L
    pixels.forEach { pixel ->
        r += android.graphics.Color.red(pixel)
        g += android.graphics.Color.green(pixel)
        b += android.graphics.Color.blue(pixel)
    }
    val n = pixels.size
    return Color(red = (r / n) / 255f, green = (g / n) / 255f, blue = (b / n) / 255f)
}

/**
 * Caps lightness so the backdrop always reads as a tint rather than a bright wash, but otherwise
 * leaves saturation mostly alone — a vivid box-art color should still read as that color, just
 * dimmed enough to sit behind the dark navy/gold theme the rest of the app commits to.
 */
private fun Color.mutedForBackdrop(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.45f)
    hsv[2] = hsv[2].coerceIn(0.22f, 0.48f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Identity, playtime provenance, cached metadata, estimates and progress in labeled groups.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameSummarySection(
    name: String,
    appId: Long,
    artworkFallbackUrls: List<String>,
    summary: GameSummaryUi,
    installation: DesktopInstallationUi?,
    desktopLaunchControl: @Composable () -> Unit,
    onRemoveSharedGame: () -> Unit = {},
    onSetManualPlaytime: (Double) -> Unit = {},
    hidePending: Boolean = false,
    onHide: () -> Unit = {},
    favoriteState: FavoriteActionState = FavoriteActionState(),
    onFavorite: () -> Unit = {},
    onCoverResolved: (Bitmap?, Boolean) -> Unit = { _, _ -> },
    artworkControls: @Composable () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    val linkLabel = name.takeIf { it.isNotBlank() }?.let { "Open $it on Steam" } ?: "Open game on Steam"
    val hideLabel = name.takeIf { it.isNotBlank() }?.let { "Hide $it" } ?: "Hide this game"

    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            if (summary.headerUrl.isNotBlank() || artworkFallbackUrls.isNotEmpty() || summary.activePlayers != null) {
                Box {
                    HeaderArt(
                        headerUrl = summary.headerUrl,
                        fallbackUrls = artworkFallbackUrls,
                        onCoverResolved = onCoverResolved,
                    )
                    summary.activePlayers?.let { count ->
                        val amount = UiFormat.count(count)
                        val label = stringResource(R.string.detail_steam_players, amount)
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            ProvenanceDisclosure(ProvenanceFigure.PLAYER_COUNT, label,
                                modifier = Modifier.padding(horizontal = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(amount, style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(TablerIcons.User, null, Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Unconditional: GameIcon's own themed placeholder covers a blank icon (e.g. a
                    // family-shared game, whose small icon hash Steam never reports for a game the
                    // player doesn't own) rather than the row silently losing its thumbnail
                    // (fix-shared-game-achievement-visibility follow-up).
                    GameIcon(summary.iconUrl)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name.ifBlank { "Game $appId" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (summary.isFamilyShared) FamilySharedBadge()
                        else Text("Steam library", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Beside the title rather than over the header art: art is absent for some
                    // games and 404s for others, and a badge that comes and goes with the artwork
                    // would read as a glitch rather than as a signal.
                    RecencyBadge(
                        state = summary.recencyState,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    GameFavoriteAction(favoriteState, onFavorite)
                }
                FavoriteFailure(favoriteState, onFavorite)
                artworkControls()
                DetailGroupLabel("Playtime")
                PlaytimeLine(summary)
                LastPlayedLine(summary)
                if (summary.isFamilyShared) {
                    ObservedCoverageNotice(summary)
                    SetManualPlaytimeAction(summary.manualMinutes, onSetManualPlaytime)
                    RemoveSharedGameAction(name, onRemoveSharedGame)
                }
                DetailGroupLabel("Game information")
                installation?.let { DesktopInstallationLine(it) }
                desktopLaunchControl()
                if (summary.genres.isEmpty()) Text("No genre metadata cached.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else GenreTiles(summary.genres)
                DetailGroupLabel("Completion estimates")
                if (summary.hasHltb) HltbLengths(summary)
                else Text("No completion estimates cached.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                DetailGroupLabel("Achievement progress")
                CompletionLine(summary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { uriHandler.openUri("$STEAM_STORE_URL_PREFIX$appId") },
                        modifier = Modifier
                            .semantics { contentDescription = linkLabel },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = TablerIcons.ExternalLink,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("View on Steam")
                    }
                    // Hiding is reachable from the game's own surface, which is where the player is
                    // when they decide a thing is not a game they want to see. The action is never
                    // offered for an already-hidden game, since that game is not reachable.
                    FilledTonalButton(
                        onClick = onHide,
                        enabled = !hidePending,
                        modifier = Modifier
                            .semantics { contentDescription = hideLabel },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = TablerIcons.CircleMinus,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (hidePending) "Checking effect…" else "Hide this game")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailGroupLabel(label: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 6.dp))
    Text(label, style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 4.dp))
}

/** Informational cached genres: surfaces intentionally have no click action or navigation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenreTiles(genres: List<com.example.backlogium.data.repo.GameGenre>) {
    if (genres.isEmpty()) return
    Spacer(Modifier.height(2.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        genres.forEach { genre ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = genre.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/** Store header art as a wide banner, advancing through the shared Steam fallback chain. */
@Composable
private fun HeaderArt(headerUrl: String, fallbackUrls: List<String>, onCoverResolved: (Bitmap?, Boolean) -> Unit) {
    SteamArtworkWithFallback(
        urls = listOf(headerUrl) + fallbackUrls,
        contentScale = ContentScale.Crop,
        alignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .testTag("game-detail-cover"),
        loading = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        },
        failure = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) },
        allowHardware = false,
        onImageResolved = { result -> onCoverResolved((result.drawable as? BitmapDrawable)?.bitmap, false) },
        onExhausted = { onCoverResolved(null, true) },
    )
}

@Composable
private fun DesktopInstallationLine(installation: DesktopInstallationUi) {
    val size = installation.sizeBytes
    val date = UiFormat.dateTime(installation.confirmedAt)
        .replace(" AM", "\u00a0AM")
        .replace(" PM", "\u00a0PM")
    val status = if (size == null) R.string.desktop_game_not_installed else R.string.desktop_game_installed
    Column(
        modifier = Modifier.padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(status, installation.machine), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (size == null) {
                stringResource(R.string.desktop_game_checked, date)
            } else {
                stringResource(
                    R.string.desktop_game_size_checked,
                    Formatter.formatShortFileSize(LocalContext.current, size),
                    date,
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Steam's lifetime playtime, plus the tracked-vs-imported split when history was imported. The
 * split is omitted otherwise, where it would only restate the total.
 *
 * A family-shared game has no Steam total at all, so it leads with what the app tracked and says
 * so on the line itself — the fuller disclosure sits in [ObservedCoverageNotice] below.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaytimeLine(summary: GameSummaryUi) {
    var splitExpanded by rememberSaveable { mutableStateOf(false) }
    val owned = !summary.isFamilyShared
    val amount = UiFormat.localizedMinutes(summary.headlineMinutes)
    val text = stringResource(when {
        owned -> R.string.provenance_lifetime_value
        summary.manualMinutes > 0 -> R.string.provenance_shared_lifetime_value
        else -> R.string.provenance_tracked_value
    }, amount)
    val figure = when {
        owned -> ProvenanceFigure.STEAM_LIFETIME
        summary.manualMinutes > 0 -> ProvenanceFigure.SHARED_WITH_MANUAL
        else -> ProvenanceFigure.TRACKED_LIFETIME
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProvenanceDisclosure(
            figure,
            stringResource(if (owned) R.string.provenance_lifetime else R.string.provenance_playtime),
            value = amount,
            modifier = Modifier.weight(1f, fill = false),
            details = listOfNotNull(summary.steamSyncedAt?.takeIf { owned }?.let {
                stringResource(R.string.provenance_steam_synced, UiFormat.dateTime(it))
            }),
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (summary.showPlaytimeSplit) {
            IconButton(onClick = { splitExpanded = !splitExpanded }) {
                Icon(TablerIcons.InfoCircle, stringResource(
                    if (splitExpanded) R.string.detail_hide_playtime else R.string.detail_show_playtime,
                ))
            }
        }
    }
    if (summary.isFamilyShared && summary.manualMinutes > 0 || summary.showPlaytimeSplit && splitExpanded) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tracked = stringResource(R.string.provenance_tracked_value, UiFormat.minutes(summary.trackedMinutes))
            ProvenanceDisclosure(ProvenanceFigure.TRACKED_LIFETIME, tracked) {
                Text(tracked, style = MaterialTheme.typography.bodySmall)
            }
            val other = if (summary.isFamilyShared) {
                stringResource(R.string.provenance_manual_value, UiFormat.minutes(summary.manualMinutes))
            } else stringResource(R.string.provenance_imported_value, UiFormat.minutes(summary.importedMinutes))
            ProvenanceDisclosure(
                if (summary.isFamilyShared) ProvenanceFigure.MANUAL_PLAYTIME else ProvenanceFigure.IMPORTED_PLAYTIME,
                other,
            ) { Text(other, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/**
 * A game played through Family Sharing, marked in words rather than by colour so the distinction
 * survives a colour-blind reader and a greyscale screenshot alike. Deliberately a small label under
 * the title: the artwork and the name remain the game's identity, and how the app came to track it
 * is secondary to what it is.
 */
@Composable
private fun FamilySharedBadge() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Text(
            text = "Family Sharing",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics { contentDescription = "Played through Family Sharing" },
        )
    }
}

/**
 * States what a shared game's tracked time actually is. Steam reports no lifetime playtime for a
 * borrowed game, so this total is what the app saw — and it can only see presence while it is in
 * the foreground, the background monitor, or a configured cloud reader. Presenting it as complete when it
 * structurally cannot be would be the app's first false claim about the player's own history.
 *
 * The notice names whichever observer is not configured: the remedy is actionable, so the
 * disclosure points at it rather than merely apologising.
 */
@Composable
private fun ObservedCoverageNotice(summary: GameSummaryUi) {
    val remedy = observedCoverageRemedy(
        liveMonitorEnabled = summary.liveMonitorEnabled,
        cloudPresenceConfigured = summary.cloudPresenceConfigured,
    )
    Text(
        text = "Tracked time is what Backlogium observed, not your total time in this game." + remedy,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp),
    )
}

internal fun observedCoverageRemedy(
    liveMonitorEnabled: Boolean,
    cloudPresenceConfigured: Boolean,
): String = when {
    liveMonitorEnabled && cloudPresenceConfigured -> ""
    liveMonitorEnabled ->
        " Configure cloud presence in Settings to recover play while Backlogium is closed."
    cloudPresenceConfigured ->
        " Turn on background presence monitoring in Settings to catch more live play."
    else ->
        " Turn on background monitoring or configure cloud presence in Settings to catch more of it."
}

/**
 * Lets the player supplement a family-shared game's observed playtime with their own estimate,
 * offered only for a family-shared game (add-shared-game-playtime-and-filter) — an owned game's
 * tracked total is already Steam's own figure, with nothing to estimate. Freely re-editable: the
 * dialog always opens pre-filled with the currently stored estimate, and re-confirming replaces
 * it rather than adding to it.
 */
@Composable
private fun SetManualPlaytimeAction(currentMinutes: Int, onSet: (Double) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var input by remember(editing) {
        mutableStateOf(if (currentMinutes > 0) formatHours(currentMinutes) else "")
    }

    TextButton(
        onClick = { editing = true },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = TablerIcons.Clock,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(if (currentMinutes > 0) "Edit hours played" else "Set hours played")
    }

    if (!editing) return
    // Validated with the same helper the ViewModel writes through, so pasted special values
    // (`NaN`/`Infinity`) and out-of-range totals disable Save instead of reaching `roundToInt()`.
    val minutes = parseManualHoursInput(input)
    AlertDialog(
        onDismissRequest = { editing = false },
        title = { Text("Hours played") },
        text = {
            Column {
                Text(
                    "Your own estimate, added on top of what Backlogium observed. " +
                        "Leave blank or enter 0 to clear it.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Hours") },
                    singleLine = true,
                    isError = input.isNotBlank() && minutes == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = minutes != null,
                onClick = {
                    editing = false
                    onSet(input.toDoubleOrNull() ?: 0.0)
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = { editing = false }) { Text("Cancel") }
        },
    )
}

/**
 * `Locale.ROOT` deliberately, not the device default: this string is re-parsed by
 * [String.toDoubleOrNull], which expects a `.` decimal separator regardless of locale, so
 * formatting with a comma-decimal locale would make the pre-filled value fail its own validation.
 */
private fun formatHours(minutes: Int): String {
    val hours = minutes / 60.0
    return if (hours == hours.toLong().toDouble()) {
        hours.toLong().toString()
    } else {
        String.format(java.util.Locale.ROOT, "%.1f", hours)
    }
}

/**
 * Removal, offered only for a family-shared game. An owned game has no equivalent: its presence in
 * the library is Steam's to decide, not the app's. Confirmed first, because removal takes the
 * game's tracked history with it and is not something to trigger by a mis-tap.
 */
@Composable
private fun RemoveSharedGameAction(name: String, onRemove: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }

    TextButton(
        onClick = { confirming = true },
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = TablerIcons.Trash,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Stop tracking this game")
    }

    if (!confirming) return
    AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text("Stop tracking ${name.ifBlank { "this game" }}?") },
        text = {
            Text(
                "Its tracked sessions are removed, and playing it again will not add it back. " +
                    "You can undo this from Settings.",
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    confirming = false
                    onRemove()
                },
            ) { Text("Stop tracking") }
        },
        dismissButton = {
            TextButton(onClick = { confirming = false }) { Text("Cancel") }
        },
    )
}

/**
 * Achievement completion and the game's XP contribution. The XP figure is the Library's own
 * derivation, so the two screens cannot disagree.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun CompletionLine(summary: GameSummaryUi) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (summary.achievementsTotal > 0) {
            val completion = stringResource(R.string.provenance_achievement_progress,
                UiFormat.count(summary.achievementsUnlocked), UiFormat.count(summary.achievementsTotal))
            ProvenanceDisclosure(ProvenanceFigure.GAME_COMPLETION, completion) {
                Text(completion, style = MaterialTheme.typography.bodySmall)
            }
        }
        val xp = stringResource(R.string.provenance_xp_value, UiFormat.count(summary.xpContributed))
        ProvenanceDisclosure(ProvenanceFigure.XP, xp) { Text(xp, style = MaterialTheme.typography.bodySmall) }
    }
}

/**
 * When the game was last played — the single most common question about a backlog, and one the
 * summary previously could not answer at all: it showed a total and a completion length but no date,
 * so forty hours gave no hint whether that was last week or four years ago.
 *
 * All three cases render, none of them as a blank or a dash. "Never played" and "date unknown" are
 * deliberately different sentences: conflating them would tell a player they had never played a
 * game they have hours in.
 */
@Composable
private fun LastPlayedLine(summary: GameSummaryUi) {
    val text = when (val lastPlayed = summary.lastPlayed) {
        LastPlayed.Never -> "Never played"
        LastPlayed.Unknown -> "Last played: unknown"
        // Formatted through UiFormat like every other date in the app, rather than introducing a
        // second date format on one row.
        is LastPlayed.At -> stringResource(R.string.provenance_last_played, UiFormat.dateTime(lastPlayed.epochMillis))
    }
    if (summary.lastPlayed is LastPlayed.At) {
        ProvenanceDisclosure(
            if (summary.isFamilyShared) ProvenanceFigure.TRACKED_RECENCY else ProvenanceFigure.STEAM_LAST_PLAYED, text,
        ) { Text(text, style = MaterialTheme.typography.bodySmall) }
    } else Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * The HowLongToBeat lengths that resolved. Each is omitted individually when unknown and the whole
 * block is gated on at least one being present, so nothing here ever renders as a zero or a dash.
 */
@Composable
private fun HltbLengths(summary: GameSummaryUi) {
    val lengths = listOfNotNull(
        summary.mainStoryMinutes?.let { R.string.provenance_main_story to it },
        summary.mainExtraMinutes?.let { R.string.provenance_main_extra to it },
        summary.completionistMinutes?.let { R.string.provenance_completionist to it },
        summary.allStylesMinutes?.let { R.string.provenance_all_styles to it },
    )
    ProvenanceDisclosure(
        ProvenanceFigure.HLTB, stringResource(R.string.provenance_hltb_estimates),
        details = listOfNotNull(summary.hltbSavedAt?.let {
            stringResource(R.string.provenance_hltb_saved, UiFormat.dateTime(it))
        }),
    ) {
        lengths.forEach { (label, minutes) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            ) {
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = UiFormat.minutes(minutes),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/**
 * Sort lens for the achievement list. Transient by design — a lens, not a preference — so it resets
 * to date-achieved on the next visit rather than costing a persisted key and a settings surface.
 */
@Composable
internal fun AchievementRefreshControl(state: AchievementRefreshActionState, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text("Achievements", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onRefresh, enabled = !state.pending) {
            Text(if (state.pending) "Refreshing achievements…" else if (state.outcome in listOf(
                AchievementRefreshOutcome.FAILED, AchievementRefreshOutcome.NO_USABLE_DATA,
            )) "Retry achievement refresh" else "Refresh achievements")
        }
        state.outcome?.let { outcome ->
            Text(when (outcome) {
                AchievementRefreshOutcome.UPDATED -> "Achievements updated."
                AchievementRefreshOutcome.NO_CHANGE -> "Achievements are up to date. No changes."
                AchievementRefreshOutcome.NO_USABLE_DATA -> "Steam returned no usable achievement data. Check your profile privacy or retry. Cached achievements are retained."
                AchievementRefreshOutcome.FAILED -> "Could not refresh achievements. Check your connection and retry. Cached achievements are retained."
                AchievementRefreshOutcome.NEEDS_CREDENTIALS -> "Configure Steam credentials in Settings to refresh achievements."
                AchievementRefreshOutcome.DISCARDED -> "Account or game changed. Reopen this game to refresh."
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AchievementFilterControl(selected: AchievementFilter, onSelect: (AchievementFilter) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AchievementFilter.entries.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) },
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AchievementSortControl(
    selected: AchievementSort,
    reversed: Boolean,
    onReverse: () -> Unit,
    onSelect: (AchievementSort) -> Unit,
) {
    val direction = when (selected) {
        AchievementSort.DATE_ACHIEVED -> if (reversed) R.string.sort_oldest_first else R.string.sort_newest_first
        AchievementSort.RARITY -> if (reversed) R.string.sort_common_first else R.string.sort_rarest_first
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val description = stringResource(direction)
        IconButton(
            onClick = onReverse,
            modifier = Modifier.align(Alignment.CenterVertically)
                .semantics { stateDescription = description },
        ) {
            Icon(TablerIcons.ArrowsSort, stringResource(R.string.reverse_sort), Modifier.size(20.dp))
        }
        AchievementSort.entries.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(option.label) },
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

private val AchievementSort.label: String
    get() = when (this) {
        AchievementSort.DATE_ACHIEVED -> "Date achieved"
        AchievementSort.RARITY -> "Current rarity"
    }

/**
 * Shown in place of the achievement list when a game has no stored achievements — the summary above
 * still stands, so the screen explains the absence rather than looking broken.
 */
@Composable
internal fun AchievementAvailability(state: GameDetailUiState, onRetry: () -> Unit) {
    val cached = state.hasAchievementRows
    val message = when {
        state.hydration is AchievementHydrationState.Loading ->
            if (cached) "Showing cached achievements. Refreshing…" else "Loading achievements…"
        state.hydration is AchievementHydrationState.Unavailable -> {
            val offline = state.hydration.offline
            if (cached) "Showing cached achievements. ${if (offline) "You’re offline." else "Fresh data is unavailable."}"
            else if (offline) "Achievements unavailable while offline." else "Achievements unavailable. Try again."
        }
        state.catalogue.confirmedEmpty -> "This game has no achievements."
        state.hasUnknownAchievementProgress -> "Cached objectives. Personal achievement progress is unavailable."
        cached && state.catalogue.fetchedAt != null -> "Achievements cached for offline browsing."
        !cached && !state.loading -> "Achievement data is unavailable."
        else -> null
    }
    if (message != null) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.hydration is AchievementHydrationState.Unavailable ||
                (!cached && !state.catalogue.confirmedEmpty && state.hydration !is AchievementHydrationState.Loading)) {
                TextButton(onClick = onRetry) { Text("Retry achievements") }
            }
        }
    }
}

/**
 * Shared by the full destination and the collection detail overlay because both render
 * [GameDetailList]. The footnote remains in the compact overlay: it explains what the bound does
 * and is part of the claim, not optional decoration.
 */
@Composable
private fun RarityStandingSection(standing: RarityStanding.Result) {
    val tier = rarityStandingTier(standing)
    val accent = tier?.let(MaterialTheme.colorScheme::rarityHalo)
        ?: MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor = tier?.let { accent.copy(alpha = 0.16f) }
        ?: MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (tier == null) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Trophy,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Rarity standing",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = labelColor,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = tier?.let { "✦ ${it.name}" } ?: "✦",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            rarityStandingHeadline(standing)?.let { headline ->
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RarityStandingStat(
                    icon = TablerIcons.CircleCheck,
                    value = "${standing.unlockedAchievements}/${standing.totalAchievements}",
                    label = "earned",
                    tint = accent,
                    labelColor = labelColor,
                )
                RarityStandingStat(
                    icon = TablerIcons.User,
                    value = formatAverageOwnerUnlockCount(standing.averageOwnerUnlockCount),
                    label = "avg",
                    tint = accent.copy(alpha = 0.78f),
                    labelColor = labelColor,
                )
            }
            Text(
                text = "Steam owners • includes unplayed copies",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor.copy(alpha = 0.78f),
                modifier = Modifier.padding(top = 8.dp),
            )
            ProvenanceDisclosure(ProvenanceFigure.RARITY_STANDING, stringResource(R.string.provenance_rarity_standing))
        }
    }
}

@Composable
private fun RarityStandingStat(
    icon: ImageVector,
    value: String,
    label: String,
    tint: Color,
    labelColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = tint,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
        )
    }
}

internal fun rarityStandingTier(standing: RarityStanding.Result): RarityTier? =
    standing.ceilingPercent?.let(Gamification::tierFor)

/** Null means the bound is absent or intentionally suppressed as uninformative. */
internal fun rarityStandingHeadline(standing: RarityStanding.Result): String? {
    val ceiling = standing.ceilingPercent ?: return null
    if (ceiling >= 50.0) return null
    val formatted = RarityStanding.formatCeiling(ceiling)
    return if (standing.totalAchievements > 0 &&
        standing.unlockedAchievements == standing.totalAchievements
    ) {
        "At most $formatted% completed"
    } else {
        "Top $formatted% or better"
    }
}

private fun formatAverageOwnerUnlockCount(count: Double): String =
    String.format(Locale.getDefault(), "%.1f", count)

/**
 * Striking, unmissable banner shown when every achievement for a game is unlocked (100%
 * completion) — the gold accent reserved elsewhere for level-up/streak moments, so it reads
 * as a comparable milestone.
 */
@Composable
private fun GameCompletedBanner() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TablerIcons.Trophy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "GAME COMPLETED",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    text = "Every achievement unlocked",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/**
 * One achievement: icon, name, description, and a status line carrying tier/XP plus how rare it is.
 *
 * Locked state is named explicitly; descriptions retain readable contrast.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AchievementRow(achievement: AchievementUi) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AchievementIcon(achievement.apiName, achievement.iconUrl, achievement.tier)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(achievement.displayName, style = MaterialTheme.typography.bodyLarge)
                AchievementDescription(achievement)
                val status = achievementStatusLabel(achievement, includeRates = false)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    achievement.unlockedAt?.let {
                        val unlocked = stringResource(R.string.provenance_unlock_value, UiFormat.date(it))
                        ProvenanceDisclosure(ProvenanceFigure.UNLOCK_DATE, unlocked) {
                            Text(unlocked, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (achievement.tier != null) {
                        ProvenanceDisclosure(ProvenanceFigure.ACHIEVEMENT_TIER_XP, status) {
                            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    } else Text(status, style = MaterialTheme.typography.bodySmall)
                    achievement.earnedPercent?.let {
                        val rate = stringResource(R.string.provenance_earned_rarity, formatPercent(it))
                        ProvenanceDisclosure(ProvenanceFigure.EARNED_PERCENT, rate) {
                            Text(rate, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    achievement.unlockPercent?.let {
                        val rate = stringResource(R.string.provenance_current_rarity, formatPercent(it))
                        ProvenanceDisclosure(ProvenanceFigure.GLOBAL_PERCENT, rate) {
                            Text(rate, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The achievement's description, or a "Hidden achievement" label when Steam withholds it — naming
 * that state explains the gap, where blank space reads as a bug. A row with neither (a pre-migration
 * row not yet re-fetched) simply shows nothing.
 */
@Composable
private fun AchievementDescription(achievement: AchievementUi) {
    val text = when {
        achievement.description != null -> achievement.description
        achievement.showHiddenLabel -> "Hidden achievement"
        else -> return
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Separately labels current rarity and the earned observation behind tier/XP. */
internal fun achievementStatusLabel(achievement: AchievementUi, includeRates: Boolean = true): String {
    val rate = achievement.unlockPercent?.takeIf { includeRates }?.let { "Current: ${formatPercent(it)}" }
    val earned = achievement.earnedPercent?.takeIf { includeRates }?.let { "Earned rarity: ${formatPercent(it)}" }
    if (!achievement.progressKnown) return listOfNotNull("Progress unavailable", rate).joinToString(" · ")
    if (!achievement.unlocked) {
        return listOfNotNull("Locked", rate).joinToString(" · ")
    }
    val tier = achievement.tier
        ?: return listOfNotNull("Unlocked", earned, rate).joinToString(" · ")
    val tierLabel = tier.name.lowercase().replaceFirstChar { it.uppercase() }
    return listOfNotNull("$tierLabel · +${achievement.xp} XP", earned, rate).joinToString(" · ")
}

/** One decimal: rarity's whole point is the difference between 0.8% and 8%. */
private fun formatPercent(percent: Double): String =
    NumberFormat.getPercentInstance().apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }.format(percent / 100.0)

/**
 * The achievement icon, haloed in its rarity tier's color when unlocked and tierable — Steam's own
 * "shiny" achievement treatment, reimagined per tier here rather than one fixed shine. No halo for
 * locked achievements: a halo signals an earned tier, and a locked row has none to show.
 *
 * Three layers, largest first: an unclipped ambient [HaloBleed] that spills past the icon into the
 * row itself (a halo *surrounds* something; a glow confined to the icon's own footprint doesn't), a
 * [RarityPlate] just past the icon's edge carrying the actual tier color plus the animated shimmer,
 * then the icon glyph on top. Earlier attempts put the color gradient's bright center directly
 * behind the icon — which hid it completely, since the icon is opaque — leaving only the gradient's
 * darkest, near-black outer stop visible as a dim ring indistinguishable between tiers. The fix is
 * ordering: put the vivid color in the ring that is actually visible, not the part the icon covers.
 */
@Composable
private fun AchievementIcon(apiName: String, iconUrl: String?, tier: RarityTier?) {
    Box(modifier = Modifier.size(HALO_BLEED_SIZE), contentAlignment = Alignment.Center) {
        if (tier != null) {
            val color = MaterialTheme.colorScheme.rarityHalo(tier)
            HaloBleed(color)
            Box(modifier = Modifier.size(RARITY_PLATE_SIZE), contentAlignment = Alignment.Center) {
                RarityPlate(color, phaseSeed = apiName.hashCode())
            }
        }
        AchievementIconGlyph(iconUrl)
    }
}

/**
 * Ambient glow that bleeds past the plate's own edge into the row around it — soft, low-alpha,
 * fading fully to transparent well before this box's own bounds so it needs no clip.
 */
@Composable
private fun BoxScope.HaloBleed(color: Color) {
    val brush = remember(color) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to color.copy(alpha = 0.55f),
                0.55f to color.copy(alpha = 0.25f),
                1f to color.copy(alpha = 0f),
            ),
        )
    }
    Box(modifier = Modifier.matchParentSize().drawBehind { drawRect(brush = brush) })
}

/**
 * The colored ring actually visible around the icon (the plate's center sits behind the opaque
 * icon and is never seen), plus a diagonal shine sweeping across it on a loop — the animation is
 * what actually reads as "shiny" the way Steam's own showcase does; a static ring alone is just a
 * colored border.
 *
 * [phaseSeed] staggers each row's shimmer against every other row's — without it, every achievement
 * on screen sweeps in perfect unison, which looks like a strobing wall rather than individual icons
 * catching the light.
 */
@Composable
private fun BoxScope.RarityPlate(color: Color, phaseSeed: Int) {
    val plateBrush = remember(color) { rarityPlateBrush(color) }
    val shimmerProgress by rememberInfiniteTransition(label = "achievementHalo").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SHIMMER_DURATION_MS, easing = LinearEasing),
            initialStartOffset = StartOffset(phaseSeed.mod(SHIMMER_DURATION_MS)),
        ),
        label = "shimmerProgress",
    )
    Box(
        modifier = Modifier
            .matchParentSize()
            .clip(RoundedCornerShape(12.dp))
            .drawBehind {
                drawRect(brush = plateBrush)
                drawShimmerSweep(shimmerProgress)
            },
    )
}

/**
 * Full tier color across the whole plate, lit by a brighter band partway to the edge — deliberately
 * never darkens toward black. Only the outer ~30% of this radius (past the icon's own edge) is ever
 * seen, so that ring has to *be* the tier color at full strength, not fade away from it.
 */
private fun rarityPlateBrush(base: Color): Brush {
    val bright = lerp(base, Color.White, 0.5f)
    return Brush.radialGradient(
        colorStops = arrayOf(
            0f to base,
            0.72f to base,
            0.88f to bright,
            1f to base,
        ),
    )
}

/** A diagonal light band traveling across the plate once per [progress] cycle (0f..1f). */
private fun DrawScope.drawShimmerSweep(progress: Float) {
    val band = size.maxDimension * 0.6f
    val travel = size.width + size.height + band * 2f
    val lead = -band + progress * travel
    drawRect(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0f to Color.Transparent,
                0.5f to Color.White.copy(alpha = 0.6f),
                1f to Color.Transparent,
            ),
            start = Offset(lead, 0f),
            end = Offset(lead + band, size.height),
        ),
    )
}

/** How long one shimmer sweep takes to cross the plate. */
private const val SHIMMER_DURATION_MS = 2400

/** The ring around the icon: bigger than the 40dp icon so its outer band is actually visible. */
private val RARITY_PLATE_SIZE = 54.dp

/** The outermost ambient glow, bigger again so it visibly spills past the ring into the row. */
private val HALO_BLEED_SIZE = 68.dp

@Composable
private fun AchievementIconGlyph(iconUrl: String?) {
    val shape = RoundedCornerShape(8.dp)
    if (iconUrl.isNullOrBlank()) {
        Box(
            Modifier
                .size(40.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TablerIcons.Trophy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        return
    }
    SubcomposeAsyncImage(
        model = iconUrl,
        contentDescription = null,
        modifier = Modifier
            .size(40.dp)
            .clip(shape),
        loading = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        },
        error = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TablerIcons.Trophy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
    )
}

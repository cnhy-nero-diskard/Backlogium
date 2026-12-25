package com.example.backlogium.ui.gamedetail

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.IconButton
import android.text.format.Formatter
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.example.backlogium.R
import com.example.backlogium.ui.components.AboutPanel
import com.example.backlogium.ui.components.AskJevAgainDialog
import com.example.backlogium.ui.components.CompletionBar
import com.example.backlogium.ui.components.isPastCompletion
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceSections
import com.example.backlogium.ui.components.QualifiedFigure
import com.example.backlogium.ui.components.QualifiedText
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.AchievementRefreshOutcome
import com.example.backlogium.domain.TagSource
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.gamification.RarityStanding
import com.example.backlogium.ui.components.AchievementIcon
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecencyBadge
import com.example.backlogium.ui.components.SteamArtworkWithFallback
import com.example.backlogium.ui.components.VisibilityChangeDialog
import com.example.backlogium.ui.library.CollectionPickerDialog
import com.example.backlogium.ui.library.CollectionPickerViewModel
import com.example.backlogium.ui.theme.SpaceGroteskFontFamily
import com.example.backlogium.ui.theme.achievementProgress
import com.example.backlogium.ui.theme.overrunExcess
import com.example.backlogium.ui.theme.rarityHalo
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Clock
import compose.icons.tablericons.ArrowsSort
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Search
import compose.icons.tablericons.Trash
import compose.icons.tablericons.TrendingUp
import compose.icons.tablericons.Trophy
import compose.icons.tablericons.User
import compose.icons.tablericons.Users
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
    onCreateCollection: () -> Unit,
    onOpenMatchCenter: (Long) -> Unit,
    onOpenGameTags: () -> Unit,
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
    val collectionPicker: CollectionPickerViewModel = hiltViewModel(key = "collection-picker-$detailAppId")
    val jevAgain: JevAgainViewModel = hiltViewModel(key = "jev-again-$detailAppId")
    val isJevStopped by jevAgain.isStopped.collectAsStateWithLifecycle()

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

    GameDetailCollectionPicker(collectionPicker, onCreateCollection)
    GameDetailContent(
        state.copy(desktopLaunch = desktopLaunch.takeUnless { state.loading }, isJevStopped = isJevStopped),
        detailAppId, presentation, favoriteState, artworkState,
        GameDetailActions(
            onFavorite = favoriteViewModel::toggle, onArtwork = artworkViewModel::select,
            onRemoveSharedGame = viewModel::removeSharedGame, onSetManualPlaytime = viewModel::setManualPlaytime,
            onHide = viewModel::requestHide, onConfirmHide = viewModel::confirmHide, onDismissHide = viewModel::dismissHide,
            onToggleFocus = viewModel::toggleFocus,
            onAddToCollection = { collectionPicker.open(detailAppId, state.gameName) },
            onFindCompletionTime = viewModel::findCompletionTime,
            onConsumeOpenMatchCenter = viewModel::consumeOpenMatchCenter,
            onOpenMatchCenter = onOpenMatchCenter,
            onSort = viewModel::setSort, onReverseSort = viewModel::reverseSort, onFilter = viewModel::setFilter,
            onRefreshAchievements = viewModel::refreshAchievements,
            onRetryAchievementCatalogue = viewModel::retryAchievements,
            onRefreshPlayerCount = viewModel::refreshPlayerCount,
            onCheckDesktop = viewModel::checkDesktop,
            onLaunchOnDesktop = { pairingId -> viewModel.launchOnDesktop(detailAppId, pairingId) },
            onAskJevAgain = { jevAgain.ask(detailAppId) }, onOpenGameTags = onOpenGameTags,
        ), onAccentColorChanged, visitToken)
}

@Composable
internal fun GameDetailCollectionPicker(picker: CollectionPickerViewModel, onCreateCollection: () -> Unit) {
    val state by picker.state.collectAsStateWithLifecycle()
    if (state.appId != null) {
        CollectionPickerDialog(
            state = state,
            onAdd = picker::add,
            onDismiss = picker::close,
            onCreate = {
                picker.close()
                onCreateCollection()
            },
        )
    }
}

internal data class GameDetailActions(
    val onFavorite: () -> Unit = {},
    val onArtwork: (com.example.backlogium.domain.GameArtworkVariant?) -> Unit = {},
    val onRemoveSharedGame: () -> Unit = {},
    val onSetManualPlaytime: (Double) -> Unit = {},
    val onHide: () -> Unit = {},
    val onConfirmHide: () -> Unit = {},
    val onDismissHide: () -> Unit = {},
    val onToggleFocus: () -> Unit = {},
    val onAddToCollection: () -> Unit = {},
    val onFindCompletionTime: () -> Unit = {},
    val onConsumeOpenMatchCenter: (Long) -> Unit = {},
    val onOpenMatchCenter: (Long) -> Unit = {},
    val onSort: (AchievementSort) -> Unit = {},
    val onReverseSort: () -> Unit = {},
    val onFilter: (AchievementFilter) -> Unit = {},
    val onRefreshAchievements: () -> Unit = {},
    val onRetryAchievementCatalogue: () -> Unit = {},
    val onRefreshPlayerCount: () -> Unit = {},
    val onCheckDesktop: (String) -> Unit = {},
    val onLaunchOnDesktop: (String) -> Unit = {},
    val onAskJevAgain: () -> Unit = {},
    val onOpenGameTags: () -> Unit = {},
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
    visitToken: String? = null,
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
    LaunchedEffect(
        state.completionTime.openMatchCenter,
        state.completionTime.visitToken,
        visitToken,
        state.dismissed,
    ) {
        if (!state.dismissed && state.completionTime.openMatchCenter == appId &&
            state.completionTime.visitToken == visitToken
        ) {
            actions.onConsumeOpenMatchCenter(appId)
            actions.onOpenMatchCenter(appId)
        }
    }
    state.hideEffect?.let { effect ->
        VisibilityChangeDialog(effect, onConfirm = actions.onConfirmHide, onDismiss = actions.onDismissHide)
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
    val uriHandler = LocalUriHandler.current
    val gameName = state.gameName.ifBlank { "Game $appId" }
    val compactSummary = LocalConfiguration.current.screenWidthDp <= 320 && LocalDensity.current.fontScale >= 1.5f
    var showArtworkChooser by rememberSaveable(appId) { mutableStateOf(false) }
    var showAboutNumbers by rememberSaveable(appId) { mutableStateOf(false) }
    var showAskJevAgain by rememberSaveable(appId) { mutableStateOf(false) }
    if (showArtworkChooser) {
        SteamArtworkChooser(
            appId = appId,
            selected = artworkState.preference?.variant,
            pending = artworkState.pending,
            onDismiss = { showArtworkChooser = false },
            onSelect = { variant ->
                actions.onArtwork(variant)
                showArtworkChooser = false
            },
        )
    }
    if (showAboutNumbers) {
        GameDetailAboutNumbers(state, onDismiss = { showAboutNumbers = false })
    }
    if (showAskJevAgain) {
        AskJevAgainDialog(
            title = stringResource(R.string.jev_again_title_game, gameName),
            games = 1,
            onConfirm = {
                showAskJevAgain = false
                actions.onAskJevAgain()
            },
            onDismiss = { showAskJevAgain = false },
        )
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game-detail-list")
            .padding(horizontal = if (compactSummary) 8.dp else 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            GameSummarySection(
                name = state.gameName,
                appId = appId,
                artworkFallbackUrls = artworkFallbackUrls,
                summary = state.summary,
                compact = compactSummary,
                desktopBlock = {
                    if (state.installation != null || state.desktopLaunch != null) {
                        Spacer(Modifier.height(if (compactSummary) 8.dp else 12.dp))
                    }
                    state.desktopLaunch?.let { launch ->
                        DesktopLaunchControl(
                            launch,
                            onCheck = { actions.onCheckDesktop(launch.pairingId) },
                            onLaunch = { actions.onLaunchOnDesktop(launch.pairingId) },
                        )
                    }
                    state.installation?.let { DesktopInstallationLine(it) }
                },
                onRemoveSharedGame = actions.onRemoveSharedGame,
                onSetManualPlaytime = actions.onSetManualPlaytime,
                focusChange = state.focusChange,
                onToggleFocus = actions.onToggleFocus,
                completionTimeLookup = state.completionTime.lookup,
                onFindCompletionTime = actions.onFindCompletionTime.takeUnless { state.loading || state.dismissed },
                favoriteState = favoriteState,
                onFavorite = actions.onFavorite,
                onCoverResolved = onCoverResolved,
                artworkControls = {
                    if (placeholder) GameArtworkControls(artworkState) { showArtworkChooser = true }
                    if (!state.loading && !state.dismissed) {
                        GameDetailMenu(
                            gameName = gameName,
                            savedCover = artworkState.preference?.variant != null,
                            isFocus = state.summary.isGoal,
                            hidePending = state.hidePreviewing,
                            coverPending = artworkState.pending,
                            onViewOnSteam = { uriHandler.openUri("$STEAM_STORE_URL_PREFIX$appId") },
                            onChangeCover = { showArtworkChooser = true },
                            onHide = actions.onHide,
                            onAddToCollection = actions.onAddToCollection,
                            onToggleFocus = actions.onToggleFocus.takeUnless { state.focusChange == FocusChange.PENDING },
                            onAboutNumbers = { showAboutNumbers = true },
                            jev = jevAgainOffer(state.summary.tags, state.isJevStopped),
                            onAskJevAgain = {
                                if (state.isJevStopped) actions.onOpenGameTags() else showAskJevAgain = true
                            },
                        )
                    }
                },
                artworkStatus = { GameArtworkFailure(artworkState) },
                rarityStanding = state.rarityStanding,
                completed = state.allUnlocked,
            )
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
 * One card in labeled groups, ordered by what the player came to ask: which game, how far along
 * (playtime, then achievements), then the reference material (installation, genres, estimates).
 * The two progress groups sit together under the title with no rules between them; dividers begin
 * where the reference material does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameSummarySection(
    name: String,
    appId: Long,
    artworkFallbackUrls: List<String>,
    summary: GameSummaryUi,
    compact: Boolean,
    desktopBlock: @Composable () -> Unit,
    onRemoveSharedGame: () -> Unit = {},
    onSetManualPlaytime: (Double) -> Unit = {},
    focusChange: FocusChange = FocusChange.IDLE,
    onToggleFocus: () -> Unit = {},
    completionTimeLookup: CompletionTimeLookup = CompletionTimeLookup.IDLE,
    onFindCompletionTime: (() -> Unit)? = null,
    favoriteState: FavoriteActionState = FavoriteActionState(),
    onFavorite: () -> Unit = {},
    onCoverResolved: (Bitmap?, Boolean) -> Unit = { _, _ -> },
    artworkControls: @Composable BoxScope.() -> Unit = {},
    artworkStatus: @Composable () -> Unit = {},
    rarityStanding: RarityStanding.Result? = null,
    completed: Boolean = false,
) {
    val progressSpacing = if (compact) 12.dp else 16.dp
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            if (summary.headerUrl.isNotBlank() || artworkFallbackUrls.isNotEmpty() || summary.activePlayers != null) {
                Box {
                    HeaderArt(
                        headerUrl = summary.headerUrl,
                        fallbackUrls = artworkFallbackUrls,
                        onCoverResolved = onCoverResolved,
                    )
                    artworkControls()
                    summary.activePlayers?.let { count ->
                        val amount = UiFormat.count(count)
                        val label = stringResource(R.string.detail_steam_players, amount)
                        Surface(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            QualifiedFigure(ProvenanceFigure.PLAYER_COUNT, label, value = amount,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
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
            Column(modifier = Modifier.padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 16.dp)) {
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
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (summary.isFamilyShared) {
                                Box(Modifier.align(Alignment.CenterVertically)) {
                                    TitleBadge("Family Sharing", "Played through Family Sharing")
                                }
                            }
                            if (summary.isGoal) {
                                Box(Modifier.align(Alignment.CenterVertically)) {
                                    TitleBadge(stringResource(R.string.detail_focus), stringResource(R.string.detail_focus_badge))
                                }
                            }
                        }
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
                if (focusChange == FocusChange.FAILED) {
                    Text(
                        text = stringResource(R.string.detail_focus_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    TextButton(onClick = onToggleFocus) { Text(stringResource(R.string.detail_focus_retry)) }
                }
                artworkStatus()
                Spacer(Modifier.height(progressSpacing))
                DetailGroupLabel("Playtime", divider = false)
                PlaytimeLine(summary)
                CompletionistProgress(summary)
                LastPlayedLine(summary)
                Spacer(Modifier.height(progressSpacing))
                DetailGroupLabel("Achievement progress", divider = false)
                AchievementProgress(summary, completed)
                rarityStanding?.let { OwnerComparison(it) }
                desktopBlock()
                if (summary.isFamilyShared) {
                    HorizontalDivider(Modifier.padding(top = 12.dp))
                    ObservedCoverageNotice(summary)
                    SetManualPlaytimeAction(summary.manualMinutes, onSetManualPlaytime)
                    RemoveSharedGameAction(name, onRemoveSharedGame)
                }
                if (summary.genres.isNotEmpty()) {
                    DetailGroupLabel(stringResource(R.string.detail_genres))
                    Spacer(Modifier.height(2.dp))
                    LabelTiles(summary.genres.map { it.label })
                }
                summary.tags?.let {
                    GameTagGroup(it)
                    JevAgainNote(it)
                }
                DetailGroupLabel(stringResource(R.string.provenance_section_time_to_beat))
                if (summary.hasHltb) HltbLengths(summary)
                else CompletionTimeAction(completionTimeLookup, onFindCompletionTime)
            }
        }
    }
}

/** The page's single explanation of where its figures come from, with the freshness of each source. */
@Composable
private fun GameDetailAboutNumbers(state: GameDetailUiState, onDismiss: () -> Unit) {
    val summary = state.summary
    val steamSynced = summary.steamSyncedAt?.takeIf { !summary.isFamilyShared }?.let {
        stringResource(R.string.provenance_steam_synced, UiFormat.dateTime(it))
    }
    val hltbSaved = summary.hltbSavedAt?.let { stringResource(R.string.provenance_hltb_saved, UiFormat.dateTime(it)) }
    val lastPlayedTime = (summary.lastPlayed as? LastPlayed.At)?.let {
        stringResource(R.string.provenance_last_played, UiFormat.dateTime(it.epochMillis))
    }
    val tagsChecked = summary.tags?.let {
        stringResource(
            if (it.source == TagSource.JEV) R.string.provenance_jev_tags_asked else R.string.provenance_steam_tags_checked,
            UiFormat.dateTime(it.checkedAt),
        )
    }
    AboutPanel(stringResource(R.string.provenance_about), onDismiss) {
        ProvenanceSections(gameDetailProvenanceSections(state, steamSynced, hltbSaved, lastPlayedTime, tagsChecked))
    }
}

@Composable
internal fun DetailGroupLabel(label: String, divider: Boolean = true) {
    if (divider) HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp))
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
    )
}

/** Informational genres or tags: surfaces intentionally have no click action or navigation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabelTiles(labels: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { label ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = label,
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
    val source = stringResource(when {
        owned -> R.string.detail_playtime_steam
        summary.manualMinutes > 0 -> R.string.detail_playtime_shared
        else -> R.string.detail_playtime_tracked
    })
    val figure = when {
        owned -> ProvenanceFigure.STEAM_LIFETIME
        summary.manualMinutes > 0 -> ProvenanceFigure.SHARED_WITH_MANUAL
        else -> ProvenanceFigure.TRACKED_LIFETIME
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProgressFigure(figure, amount, source, Modifier.weight(1f, fill = false))
        if (summary.showPlaytimeSplit) {
            // Takes the figure's height in layout while keeping its full touch target, so the bar
            // sits as close to this number as it does to the achievement count.
            Box(Modifier.height(32.dp).wrapContentHeight(unbounded = true)) {
                IconButton(onClick = { splitExpanded = !splitExpanded }) {
                    Icon(
                        if (splitExpanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                        contentDescription = stringResource(
                            if (splitExpanded) R.string.detail_hide_playtime else R.string.detail_show_playtime,
                        ),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (summary.isFamilyShared && summary.manualMinutes > 0 || summary.showPlaytimeSplit && splitExpanded) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tracked = stringResource(R.string.provenance_tracked_value, UiFormat.minutes(summary.trackedMinutes))
            QualifiedText(ProvenanceFigure.TRACKED_LIFETIME, tracked, style = MaterialTheme.typography.bodySmall)
            val other = if (summary.isFamilyShared) {
                stringResource(R.string.provenance_manual_value, UiFormat.minutes(summary.manualMinutes))
            } else stringResource(R.string.provenance_imported_value, UiFormat.minutes(summary.importedMinutes))
            Text(other, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TitleBadge(text: String, description: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics { contentDescription = description },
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
        text = stringResource(R.string.detail_shared_coverage) + remedy,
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

private val FigureNumber = Regex("""\p{Nd}+(?:[.,'\u00A0\u202F]\p{Nd}+)*""")

/**
 * Keeps a figure's numbers in the display face and sets everything else ("hrs", "of") quietly, so
 * "5 hrs" and "1 of 2" read number-first. A figure with a zero standing alone takes the body face
 * for its numbers: the display face draws zero as a struck-through square, which on its own reads
 * as a "no" symbol.
 */
@Composable
private fun figureText(value: String): AnnotatedString {
    // Regular weight and muted: the display face renders thin, and anything heavier outshouts it.
    val words = MaterialTheme.typography.bodyLarge.toSpanStyle()
        .copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val numbers = FigureNumber.findAll(value).toList()
    val plainNumbers = SpanStyle(fontFamily = SpaceGroteskFontFamily)
        .takeIf { numbers.any { it.value == "0" } }
    return buildAnnotatedString {
        append(value)
        var wordsStart = 0
        numbers.forEach { number ->
            val start = number.range.first
            val end = number.range.last + 1
            if (start > wordsStart) addStyle(words, wordsStart, start)
            plainNumbers?.let { addStyle(it, start, end) }
            wordsStart = end
        }
        if (wordsStart < value.length) addStyle(words, wordsStart, value.length)
    }
}

/** A progress figure: the number carries the weight, the words beside it say what it counts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressFigure(
    figure: ProvenanceFigure,
    value: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    QualifiedFigure(figure, caption, modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                figureText(value),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/**
 * Playtime against HowLongToBeat's Completionist length, drawn with the Library row's own bar. A
 * game with no such length renders nothing: no bar, no placeholder.
 */
@Composable
private fun CompletionistProgress(summary: GameSummaryUi) {
    val completionist = summary.completionistMinutes?.takeIf { it > 0 } ?: return
    val played = summary.headlineMinutes
    val percent = played.toLong() * 100 / completionist
    val spokenProgress = stringResource(
        R.string.detail_completionist_progress_description, percent, UiFormat.localizedMinutes(completionist),
    )
    CompletionBar(played, completionist, Modifier.padding(top = 8.dp), decorative = true)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
    ) {
        if (isPastCompletion(played, completionist)) {
            Icon(
                imageVector = TablerIcons.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.overrunExcess,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = stringResource(
                R.string.detail_completionist_progress, percent, UiFormat.minutes(completionist),
            ),
            modifier = Modifier.clearAndSetSemantics { contentDescription = spokenProgress },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Achievement completion and the game's XP contribution. A finished game swaps its bar for the
 * completion banner, since a full bar would only repeat the count, and the XP moves above it so
 * the banner closes the group instead of leaving a figure stranded underneath.
 */
@Composable
private fun AchievementProgress(summary: GameSummaryUi, completed: Boolean) {
    val total = summary.achievementsTotal
    val unlocked = summary.achievementsUnlocked
    if (total > 0) {
        ProgressFigure(
            ProvenanceFigure.GAME_COMPLETION,
            value = stringResource(R.string.detail_achievements_value, UiFormat.count(unlocked), UiFormat.count(total)),
            // Floored, so 100% is only ever printed for a game with nothing left.
            caption = stringResource(R.string.detail_achievements_percent, (unlocked * 100L / total).toInt()),
        )
    }
    if (completed) {
        XpContribution(summary.xpContributed)
        GameCompletedBanner()
    } else {
        if (total > 0) {
            LinearProgressIndicator(
                progress = { unlocked.toFloat() / total },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = MaterialTheme.colorScheme.achievementProgress,
            )
        }
        XpContribution(summary.xpContributed)
    }
}

/** The XP figure is the Library's own derivation, so the two screens cannot disagree. */
@Composable
private fun XpContribution(xp: Long) {
    QualifiedText(
        ProvenanceFigure.XP,
        stringResource(R.string.provenance_xp_value, UiFormat.count(xp)),
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun LastPlayedLine(summary: GameSummaryUi) {
    val text = when (val lastPlayed = summary.lastPlayed) {
        LastPlayed.Never -> stringResource(R.string.detail_never_played)
        LastPlayed.Unknown -> stringResource(R.string.detail_last_played_unknown)
        is LastPlayed.At -> stringResource(R.string.provenance_last_played, UiFormat.date(lastPlayed.epochMillis))
    }
    Text(
        text = text,
        modifier = Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CompletionTimeAction(lookup: CompletionTimeLookup, onFind: (() -> Unit)?) {
    val message = when (lookup) {
        CompletionTimeLookup.IDLE -> R.string.detail_completion_time_missing.takeIf { onFind == null }
        CompletionTimeLookup.IN_PROGRESS -> R.string.detail_completion_time_pending
        CompletionTimeLookup.FAILED -> R.string.detail_completion_time_failed
    }
    val failed = lookup == CompletionTimeLookup.FAILED
    val colors = MaterialTheme.colorScheme
    if (message != null) {
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodySmall,
            color = if (failed) colors.error else colors.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (onFind != null) {
        TextButton(
            onClick = onFind,
            modifier = Modifier.heightIn(min = 48.dp),
            enabled = lookup != CompletionTimeLookup.IN_PROGRESS,
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            Icon(if (failed) TablerIcons.Refresh else TablerIcons.Search, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(if (failed) R.string.detail_completion_time_retry else R.string.detail_completion_time_find))
        }
    }
}

/**
 * The HowLongToBeat lengths that resolved. Each is omitted individually when unknown and the whole
 * block is gated on at least one being present, so nothing here ever renders as a zero or a dash.
 */
@Composable
private fun HltbLengths(summary: GameSummaryUi) {
    val lengths = listOfNotNull(
        summary.mainStoryMinutes?.let { R.string.detail_time_story to it },
        summary.mainExtraMinutes?.let { R.string.detail_time_extras to it },
        summary.completionistMinutes?.let { R.string.detail_time_everything to it },
        summary.allStylesMinutes?.let { R.string.detail_time_all_styles to it },
    )
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.detail_hltb_source),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lengths.forEach { (label, minutes) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(label),
                        modifier = Modifier.weight(1f).alignByBaseline(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = UiFormat.minutes(minutes),
                        modifier = Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AchievementRefreshControl(state: AchievementRefreshActionState, onRefresh: () -> Unit) {
    val canRetry = state.outcome == AchievementRefreshOutcome.FAILED ||
        state.outcome == AchievementRefreshOutcome.NO_USABLE_DATA
    val label = stringResource(if (canRetry) R.string.detail_retry_achievement_refresh else R.string.detail_refresh_achievements)
    val feedback = if (state.pending) R.string.settings_refreshing else when (state.outcome) {
        AchievementRefreshOutcome.UPDATED -> R.string.detail_achievement_refresh_updated
        AchievementRefreshOutcome.NO_CHANGE -> R.string.detail_achievement_refresh_current
        AchievementRefreshOutcome.NO_USABLE_DATA -> R.string.detail_achievement_refresh_no_data
        AchievementRefreshOutcome.FAILED -> R.string.detail_achievement_refresh_failed
        AchievementRefreshOutcome.NEEDS_CREDENTIALS -> R.string.detail_achievement_refresh_credentials
        AchievementRefreshOutcome.DISCARDED -> R.string.detail_achievement_refresh_discarded
        null -> null
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.detail_achievements_heading),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                onClick = onRefresh,
                enabled = !state.pending,
                modifier = Modifier.size(48.dp).semantics { contentDescription = label },
            ) {
                if (state.pending) {
                    CircularProgressIndicator(Modifier.size(18.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
                } else {
                    Icon(TablerIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (feedback != null) {
            Text(
                stringResource(feedback),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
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
    val hasRows = state.hasAchievementRows
    val message = when {
        state.hydration is AchievementHydrationState.Loading ->
            if (hasRows) R.string.detail_achievement_updating else R.string.detail_achievement_loading
        state.hydration is AchievementHydrationState.Unavailable -> {
            val offline = state.hydration.offline
            when {
                hasRows && offline -> R.string.detail_achievement_saved_offline
                hasRows -> R.string.detail_achievement_saved_failed
                offline -> R.string.detail_achievement_load_offline
                else -> R.string.detail_achievement_load_failed
            }
        }
        state.catalogue.confirmedEmpty -> R.string.detail_achievement_none
        state.hasUnknownAchievementProgress -> R.string.detail_achievement_unknown_progress
        !hasRows && !state.loading -> R.string.detail_achievement_load_failed
        else -> null
    }
    if (message != null) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(stringResource(message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.hydration is AchievementHydrationState.Unavailable ||
                (!hasRows && !state.catalogue.confirmedEmpty && state.hydration !is AchievementHydrationState.Loading)) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.detail_retry_achievements)) }
            }
        }
    }
}

@Composable
private fun OwnerComparison(standing: RarityStanding.Result) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val headline = rarityStandingHeadline(standing)
    val accent = rarityStandingTier(standing)?.takeIf { headline != null }?.let(colors::rarityHalo)
        ?: colors.onSurfaceVariant
    val average = stringResource(
        R.string.detail_rarity_average,
        formatAverageOwnerUnlockCount(standing.averageOwnerUnlockCount),
        UiFormat.count(standing.totalAchievements),
    )

    Column(
        modifier = Modifier.padding(top = 12.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(TablerIcons.Trophy, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                Text(
                    stringResource(R.string.provenance_rarity_standing),
                    style = type.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(headline ?: average, style = type.titleMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (headline != null) {
                Text(average, style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(
                text = stringResource(R.string.detail_rarity_population),
                style = type.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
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
        "Up to $formatted% unlocked them all"
    } else {
        "You’re in the top $formatted%"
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
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TablerIcons.Trophy,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Game completed",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Every achievement unlocked",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun AchievementRow(achievement: AchievementUi) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val tier = achievement.tier
    val unlockDate = achievement.unlockedAt?.takeIf { achievement.progressKnown && achievement.unlocked }?.let {
        stringResource(R.string.provenance_unlock_value, UiFormat.date(it))
    }
    val result = when {
        !achievement.progressKnown -> stringResource(R.string.detail_achievement_unknown)
        !achievement.unlocked -> stringResource(R.string.detail_achievement_locked)
        tier != null -> stringResource(
            R.string.detail_achievement_reward,
            tier.name.lowercase().replaceFirstChar(Char::uppercase),
            UiFormat.count(achievement.xp),
        )
        else -> unlockDate ?: stringResource(R.string.detail_achievement_unlocked)
    }
    val earnedRate = achievement.earnedPercent?.let(::formatPercent)
    val currentRate = achievement.unlockPercent?.let(::formatPercent)
    val rates = when {
        earnedRate != null && currentRate != null ->
            stringResource(R.string.detail_achievement_rates, earnedRate, currentRate)
        earnedRate != null -> stringResource(R.string.detail_achievement_rate_saved, earnedRate)
        currentRate != null -> stringResource(R.string.detail_achievement_rate_current, currentRate)
        else -> null
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AchievementIcon(achievement.apiName, achievement.iconUrl, tier)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(achievement.displayName, style = type.titleMedium)
                    AchievementDescription(achievement)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(Modifier.align(Alignment.CenterVertically)) {
                            Text(result, style = type.labelLarge, color = if (tier != null) colors.primary else colors.onSurface)
                        }
                        if (tier != null) {
                            Box(Modifier.align(Alignment.CenterVertically)) {
                                Text(
                                    unlockDate ?: stringResource(R.string.detail_achievement_unlocked),
                                    style = type.labelSmall, color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            if (rates != null) {
                HorizontalDivider(Modifier.padding(top = 6.dp, bottom = 6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(TablerIcons.Users, contentDescription = null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Text(rates, style = type.labelSmall, color = colors.onSurfaceVariant)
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

/** One decimal: rarity's whole point is the difference between 0.8% and 8%. */
private fun formatPercent(percent: Double): String =
    NumberFormat.getPercentInstance().apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }.format(percent / 100.0)

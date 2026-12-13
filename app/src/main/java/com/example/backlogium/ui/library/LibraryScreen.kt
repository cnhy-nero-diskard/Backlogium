package com.example.backlogium.ui.library

import android.app.Activity
import androidx.activity.compose.BackHandler
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import com.example.backlogium.data.hltb.HltbCandidate
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.HltbRefreshOutcome
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.ui.components.AchievementProgressBadge
import com.example.backlogium.ui.components.AchievementProgressBar
import com.example.backlogium.ui.components.CompletionBar
import com.example.backlogium.ui.components.EmptyState
import com.example.backlogium.ui.components.GameHeaderBackdrop
import com.example.backlogium.ui.components.GameHeroCapsule
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.GameListDensityControl
import com.example.backlogium.ui.components.HltbCandidateRow
import com.example.backlogium.ui.collections.GenreFilterChoice
import com.example.backlogium.ui.collections.genreFilterCatalog
import com.example.backlogium.ui.theme.overrunExcess
import com.example.backlogium.ui.theme.onPlayingIndicator
import com.example.backlogium.ui.theme.playingIndicator
import com.example.backlogium.ui.components.RecencyBadge
import com.example.backlogium.ui.components.accessibilityLabelRes
import com.example.backlogium.ui.components.isPastCompletion
import com.example.backlogium.ui.util.HapticIntent
import com.example.backlogium.ui.util.UiFormat
import com.example.backlogium.ui.util.rememberHaptics
import com.example.backlogium.R
import compose.icons.TablerIcons
import compose.icons.tablericons.Adjustments
import compose.icons.tablericons.ArrowRight
import compose.icons.tablericons.ArrowsSort
import compose.icons.tablericons.Bolt
import compose.icons.tablericons.Check
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Checks
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.PlayerStop
import compose.icons.tablericons.Search
import compose.icons.tablericons.TrendingUp
import compose.icons.tablericons.Target
import compose.icons.tablericons.X

/**
 * Mutable dialog state: which game is being edited and whether it is already tracked. The
 * `isGoal` name matches the persisted flag; the user-facing wording is "Focus" throughout (see
 * the label/identifier mismatch noted in the enhance-library design).
 */
private data class GoalDialogTarget(
    val appId: Long,
    val name: String,
    val isGoal: Boolean,
)

/** What the selection bar shows, captured so it can still be drawn while it fades out. */
private data class SelectionHeader(
    val count: Int,
    val allSelected: Boolean,
    val games: List<LibraryBatchGame>,
    val refreshing: Boolean,
)

/** One duration for the two places Library swaps a whole surface: the header and the tab body. */
private const val HEADER_FADE_MS = 150

/** Room for the bar's 48dp actions when no tab row has set a height for it to match. */
private val SELECTION_BAR_MIN_HEIGHT = 48.dp

/** A text button that starts where the text above it does. */
private val FlushTextButtonPadding = PaddingValues(vertical = 8.dp)

/** Common display shape used by both Library sections and all three density renderers. */
internal data class LibraryDisplayGame(
    val appId: Long,
    val name: String,
    val iconUrl: String,
    val headerUrl: String,
    val heroCapsuleUrl: String,
    val playtimeForever: Int,
    val completionistMinutes: Int?,
    val hltbStatus: HltbMatchState,
    val fetchOp: HltbFetchOp?,
    val achievementUnlocked: Int?,
    val achievementTotal: Int?,
    val xpContributed: Long,
    val isCurrentlyPlaying: Boolean,
    /**
     * Played through Family Sharing rather than owned. Marked in words on the row rather than by
     * colour, and it changes what [playtimeForever] means: a shared game has no Steam total, so
     * the figure is what the app observed and the row says so.
     */
    val isFamilyShared: Boolean = false,
    val recencyState: GameRecencyState? = null,
    val isFocus: Boolean = false,
)

/** Keep the owned-library empty state from hiding the separately readable Wishlist tab. */
internal fun shouldShowFullScreenLibraryEmptyState(
    libraryState: LibraryUiState,
    wishlistState: WishlistUiState,
): Boolean = libraryState.libraryEmpty &&
    !wishlistState.configured &&
    libraryState.readyToPlayConfirmedAt == null &&
    !libraryState.filters.hasActiveFilters

/**
 * Whether Library's transient selection resets when the screen's
 * composition disposes. Disposal fires both on an actual navigation-away and on a
 * configuration/activity recreation (rotation, locale/theme change) where the Hilt ViewModel
 * survives, so only a navigation-away clears selection. Filters have a separate visit lifetime.
 */
internal fun shouldClearLibrarySelection(isChangingConfigurations: Boolean): Boolean =
    !isChangingConfigurations

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun LibraryEmptyNotice() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.library_no_games_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.library_no_games_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun LibraryScreen(
    onOpenReview: (appId: Long?) -> Unit = {},
    onOpenGameDetail: (Long) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
    wishlistViewModel: WishlistViewModel = hiltViewModel(),
    onCreateCollection: () -> Unit = {},
    collectionPickerViewModel: CollectionPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val visitFilters by viewModel.visit.filters.collectAsStateWithLifecycle()
    val generation by viewModel.visit.generation.collectAsStateWithLifecycle()
    val wishlistState by wishlistViewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val collectionPicker by collectionPickerViewModel.state.collectAsStateWithLifecycle()
    if (collectionPicker.appId != null) CollectionPickerDialog(
        collectionPicker, collectionPickerViewModel::add, collectionPickerViewModel::close,
        onCreate = { collectionPickerViewModel.close(); onCreateCollection() },
    )

    // A saved destination can emit its old state before the repository combine catches up.
    // Never present that state after expiry, or flash cold-start defaults during a retained visit.
    var presented by remember(generation) { mutableStateOf(false) }
    if (!presented && (state.loading || state.filters != visitFilters)) return
    SideEffect { presented = true }
    key(generation) {
        LibraryContent(
            state = state,
            wishlistState = wishlistState,
            visit = viewModel.visit,
            actions = LibraryContentActions(
                onOpenReview = onOpenReview,
                onOpenGameDetail = onOpenGameDetail,
                onConsumeNeedsAttention = viewModel::consumeNeedsAttention,
                onToggleSelection = viewModel::toggleSelection,
                onClearSelection = viewModel::clearSelection,
                onClearFilters = viewModel::clearFilters,
                onRefreshSelection = viewModel::refreshSelection,
                onSetQuery = viewModel::setQuery,
                onClearQuery = viewModel::clearQuery,
                onToggleGenreFilter = viewModel::toggleGenreFilter,
                onClearGenreFilter = viewModel::clearGenreFilter,
                onClearGenreFilters = viewModel::clearGenreFilters,
                onSetNotCoveredOnly = viewModel::setNotCoveredOnly,
                onSetFamilySharedOnly = viewModel::setFamilySharedOnly,
                onSetReadyToPlayOnly = viewModel::setReadyToPlayOnly,
                onSetFocusSort = viewModel::setFocusSort,
                onSetFocusSortDirection = viewModel::setFocusSortDirection,
                onSetLibrarySort = viewModel::setLibrarySort,
                onSetLibrarySortDirection = viewModel::setLibrarySortDirection,
                onSetDensity = viewModel::setDensity,
                onStopHltbRefresh = viewModel::stopHltbRefresh,
                onTagGoal = viewModel::tagGoal,
                onUntagGoal = viewModel::untagGoal,
                onRefreshGame = viewModel::refreshGame,
                onClearPicker = viewModel::clearPicker,
                onChangeMatch = viewModel::changeMatch,
                onResolveMatch = viewModel::resolveMatch,
                onUpdatePickerManualLinkInput = viewModel::updatePickerManualLinkInput,
                onPreviewPickerManualLink = viewModel::previewPickerManualLink,
                onDismissPickerManualLinkPreview = viewModel::dismissPickerManualLinkPreview,
                onConfirmPickerManualLink = viewModel::confirmPickerManualLink,
                onEnterSelectionMode = viewModel::enterSelectionMode,
                onSelectAll = viewModel::selectAll,
                onAddSelectionToFocus = { viewModel.addSelectionToFocus() },
                onConsumeBatchSummary = viewModel::consumeBatchSummary,
                onWishlistShown = wishlistViewModel::onWishlistShown,
                onToggleWishlistBundles = wishlistViewModel::toggleBundles,
                onSetWishlistSort = wishlistViewModel::setSortMode,
                onOpenStore = { uriHandler.openUri(it) },
                onAddToCollection = collectionPickerViewModel::open,
            ),
        )
    }
}

/** Callbacks raised by Library's state-driven presentation. */
internal data class LibraryContentActions(
    val onOpenReview: (Long?) -> Unit = {},
    val onOpenGameDetail: (Long) -> Unit = {},
    val onConsumeNeedsAttention: () -> Unit = {},
    val onToggleSelection: (Long) -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onRefreshSelection: (List<Pair<Long, String>>) -> Unit = {},
    val onSetQuery: (String) -> Unit = {},
    val onClearQuery: () -> Unit = {},
    val onToggleGenreFilter: (String) -> Unit = {},
    val onClearGenreFilter: (String) -> Unit = {},
    val onClearGenreFilters: () -> Unit = {},
    val onSetNotCoveredOnly: (Boolean) -> Unit = {},
    val onSetFamilySharedOnly: (Boolean) -> Unit = {},
    val onSetReadyToPlayOnly: (Boolean) -> Unit = {},
    val onSetFocusSort: (LibrarySortKey) -> Unit = {},
    val onSetFocusSortDirection: (LibrarySortDirection) -> Unit = {},
    val onSetLibrarySort: (LibrarySortKey) -> Unit = {},
    val onSetLibrarySortDirection: (LibrarySortDirection) -> Unit = {},
    val onSetDensity: (GameListDensity) -> Unit = {},
    val onStopHltbRefresh: () -> Unit = {},
    val onTagGoal: (Long) -> Unit = {},
    val onUntagGoal: (Long) -> Unit = {},
    val onRefreshGame: (Long, String) -> Unit = { _, _ -> },
    val onClearPicker: (Long) -> Unit = {},
    val onChangeMatch: (Long, String) -> Unit = { _, _ -> },
    val onResolveMatch: (Long, HltbCandidate) -> Unit = { _, _ -> },
    val onUpdatePickerManualLinkInput: (Long, String) -> Unit = { _, _ -> },
    val onPreviewPickerManualLink: (Long) -> Unit = {},
    val onDismissPickerManualLinkPreview: (Long) -> Unit = {},
    val onConfirmPickerManualLink: (Long) -> Unit = {},
    val onEnterSelectionMode: () -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onAddSelectionToFocus: () -> Unit = {},
    val onConsumeBatchSummary: () -> Unit = {},
    val onWishlistShown: () -> Unit = {},
    val onToggleWishlistBundles: (Long) -> Unit = {},
    val onSetWishlistSort: (WishlistSortMode) -> Unit = {},
    val onOpenStore: (String) -> Unit = {},
    val onAddToCollection: (Long, String) -> Unit = { _, _ -> },
)

/** Renders Library from presentation state without requiring ViewModels or Hilt. */
@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
internal fun LibraryContent(
    state: LibraryUiState,
    wishlistState: WishlistUiState = WishlistUiState(),
    actions: LibraryContentActions = LibraryContentActions(),
    visit: LibraryVisitState = remember { LibraryVisitState() },
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var dialogTarget by remember { mutableStateOf<GoalDialogTarget?>(null) }
    var pickerTarget by remember { mutableStateOf<GoalDialogTarget?>(null) }
    var timesTarget by remember { mutableStateOf<GoalDialogTarget?>(null) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var showToolsSheet by rememberSaveable { mutableStateOf(false) }
    var genreSearchQuery by rememberSaveable { mutableStateOf("") }
    var confirmForceRefresh by rememberSaveable { mutableStateOf(false) }
    var confirmAddToFocus by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val filters = state.filters
    val removeFilter: (LibraryFilterChip) -> Unit = { chip ->
        when (chip.kind) {
            LibraryFilterChipKind.QUERY -> actions.onClearQuery()
            LibraryFilterChipKind.GENRE -> chip.value?.let(actions.onClearGenreFilter)
            LibraryFilterChipKind.NOT_COVERED -> actions.onSetNotCoveredOnly(false)
            LibraryFilterChipKind.FAMILY_SHARED -> actions.onSetFamilySharedOnly(false)
            LibraryFilterChipKind.READY_TO_PLAY -> actions.onSetReadyToPlayOnly(false)
        }
    }
    val visibleWishlist = remember(state, wishlistState) { wishlistForLibrary(state, wishlistState) }
    val selectedGenreSet = filters.selectedGenreIds
    val genreCatalog = remember(state.availableGenres) {
        genreFilterCatalog(state.availableGenres)
    }
    val visibleGoalGames = state.goalGames
    val visibleBacklog = state.backlog
    val noVisibleMatches = state.noMatches
    val generation by visit.generation.collectAsStateWithLifecycle()
    val selectedTab by visit.selectedTab.collectAsStateWithLifecycle()
    // Without a Steam account there is no wishlist, so no tab row and no way onto that tab.
    val tab = if (wishlistState.configured) selectedTab else LibraryTab.YOUR_GAMES

    // Showing the tab is the one event allowed to read the wishlist from Steam. A visit resumed
    // directly onto it counts, because this runs on first composition too.
    LaunchedEffect(tab) {
        if (tab == LibraryTab.WISHLIST) actions.onWishlistShown()
    }

    // A finished per-game lookup can raise a one-shot "needs the match center" request as state:
    // its ViewModel job lives in `viewModelScope` and may outlive the dialog composition that
    // started it (dismissed, tab changed, recreated on configuration change). The currently
    // active screen therefore performs the navigation here — under lifecycle-aware collection —
    // and consumes the request so it fires exactly once. An ambiguous or no-match outcome needs
    // the match center to resolve, not the dialog's small inline picker: dismiss and land the
    // user there directly rather than requiring a separate trip through the clock icon.
    LaunchedEffect(state.needsAttentionAppId) {
        val appId = state.needsAttentionAppId ?: return@LaunchedEffect
        actions.onConsumeNeedsAttention()
        timesTarget = null
        actions.onOpenReview(appId)
    }

    fun toggleSelection(appId: Long) {
        val entering = !state.selectionMode
        val leaving = state.selectionMode && state.selection.size == 1 && appId in state.selection
        actions.onToggleSelection(appId)
        if (entering || leaving) {
            haptics.play(HapticIntent.Toggle(enabled = entering))
        }
    }

    fun exitSelectionMode(action: () -> Unit) {
        val wasInSelectionMode = state.selectionMode
        action()
        if (wasInSelectionMode) {
            haptics.play(HapticIntent.Toggle(enabled = false))
        }
    }

    // System Back leaves selection mode before it leaves Library; otherwise Back would navigate
    // away and the disposal below would discard the selection as a side effect.
    BackHandler(enabled = state.selectionMode) { exitSelectionMode(actions.onClearSelection) }

    // The progress panel disappears when a lookup ends; the summary is what remains of the run.
    // Consumed before showing, like needsAttention, so it surfaces exactly once.
    LaunchedEffect(state.batchSummary) {
        val summary = state.batchSummary ?: return@LaunchedEffect
        actions.onConsumeBatchSummary()
        val result = snackbarHostState.showSnackbar(
            message = context.batchSummaryMessage(summary),
            actionLabel = context.getString(R.string.library_hltb_summary_review)
                .takeIf { summary.needsReview > 0 },
            withDismissAction = summary.needsReview == 0,
            duration = if (summary.needsReview > 0) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) actions.onOpenReview(null)
    }

    // Selection and dialogs keep their screen lifetime. Discovery filters belong to the visit.
    DisposableEffect(Unit) {
        onDispose {
            val recreation = context.findActivity()?.isChangingConfigurations == true
            if (shouldClearLibrarySelection(recreation)) {
                actions.onClearSelection()
            }
            showFilterSheet = false
            showToolsSheet = false
            confirmForceRefresh = false
            confirmAddToFocus = false
            genreSearchQuery = ""
        }
    }

    if (!state.configured) {
        EmptyState(
            title = stringResource(R.string.library_steam_not_configured),
            message = stringResource(R.string.library_steam_not_configured_message),
        )
        return
    }

    // Keyed to the *unfiltered* library. If the filtered lists fed this, a query matching nothing
    // would unmount the search field along with everything else, leaving no way to clear the query
    // that caused it. A configured wishlist is the one independent surface that must remain
    // reachable even when this owned-library state is empty. Retained filters also keep this list
    // presentation alive so their chips remain available if data changes beneath the visit.
    if (shouldShowFullScreenLibraryEmptyState(state, wishlistState)) {
        EmptyState(
            title = stringResource(R.string.library_no_games_title),
            message = stringResource(R.string.library_no_games_message),
        )
        return
    }

    val listPadding = PaddingValues(
        start = 16.dp, end = 16.dp, top = 16.dp,
        bottom = 16.dp + LocalNavigationClearance.current,
    )
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The contextual bar owns the top while selecting; selection exists only on Your games,
            // so hiding the tabs means a switch can never strand a selection. It takes the tab row's
            // height, so entering selection doesn't push the list away from the finger.
            val headerDensity = LocalDensity.current
            var tabRowHeight by remember { mutableStateOf(0.dp) }
            // A snapshot, so the outgoing bar fades out with the count it had rather than "0 selected".
            val selectionHeader = if (state.selectionMode) {
                val selectedGames = state.allGames.filter { it.appId in state.selection }
                SelectionHeader(
                    count = state.selection.size,
                    allSelected = state.allGames.isNotEmpty() && state.selection.size >= state.allGames.size,
                    games = selectedGames,
                    refreshing = state.refreshing,
                )
            } else {
                null
            }
            // Compose scales the fade by the system animator setting, so "Remove animations" cuts.
            AnimatedContent(
                targetState = selectionHeader,
                contentKey = { it != null },
                transitionSpec = {
                    fadeIn(tween(HEADER_FADE_MS)) togetherWith fadeOut(tween(HEADER_FADE_MS))
                },
                label = "library-header",
            ) { selection ->
                if (selection != null) {
                    SelectionTopBar(
                        count = selection.count,
                        allSelected = selection.allSelected,
                        canAddToFocus = selection.games.any { !it.isGoal },
                        refreshing = selection.refreshing,
                        height = maxOf(tabRowHeight, SELECTION_BAR_MIN_HEIGHT),
                        onSelectAll = actions.onSelectAll,
                        onAddToFocus = { confirmAddToFocus = true },
                        onRefreshSelection = {
                            val games = selection.games.map { it.appId to it.name }
                            exitSelectionMode { actions.onRefreshSelection(games) }
                        },
                        onClose = { exitSelectionMode(actions.onClearSelection) },
                    )
                } else if (wishlistState.configured) {
                    LibraryTabRow(
                        selected = tab,
                        onSelect = visit::selectTab,
                        modifier = Modifier.onSizeChanged {
                            tabRowHeight = with(headerDensity) { it.height.toDp() }
                        },
                    )
                }
            }
            Crossfade(
                targetState = tab,
                animationSpec = tween(durationMillis = HEADER_FADE_MS),
                label = "library-tab",
            ) { shownTab ->
                if (shownTab == LibraryTab.WISHLIST) {
                    val listState = rememberLibraryScrollState(
                        visit, generation, state, LibraryTab.WISHLIST, wishlistState,
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                    ) {
                        // Owned-only filters stay set in the visit but are neither shown nor applied here.
                        item(key = "library-controls") {
                            SearchField(
                                query = state.query,
                                onQueryChange = actions.onSetQuery,
                                onClear = actions.onClearQuery,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        crossTabLink(LibraryTab.WISHLIST, state, wishlistState, visit::selectTab)
                        wishlistSection(
                            state = visibleWishlist,
                            density = state.density,
                            onSortChange = actions.onSetWishlistSort,
                            onOpenStore = { actions.onOpenStore(it.storeUrl) },
                            onToggleBundles = actions.onToggleWishlistBundles,
                            onOpenStoreUrl = actions.onOpenStore,
                            searching = filters.query.isNotBlank(),
                        )
                    }
                } else if (state.libraryEmpty && state.readyToPlayConfirmedAt == null) {
                    val listState = rememberLibraryScrollState(visit, generation, state, LibraryTab.YOUR_GAMES, wishlistState)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                    ) {
                        item(key = "library-controls") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SearchField(
                                    query = state.query,
                                    onQueryChange = actions.onSetQuery,
                                    onClear = actions.onClearQuery,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (filters.hasActiveFilters) {
                                    ActiveFilterChips(
                                        filters = filters,
                                        availableGenres = state.availableGenres,
                                        onRemove = removeFilter,
                                        onClearAll = actions.onClearFilters,
                                    )
                                }
                            }
                        }
                        crossTabLink(LibraryTab.YOUR_GAMES, state, wishlistState, visit::selectTab)
                        item(key = "library-empty") { LibraryEmptyNotice() }
                    }
                } else {
                    val listState = rememberLibraryScrollState(visit, generation, state, LibraryTab.YOUR_GAMES, wishlistState)
                    LazyColumn(
                        state = listState,
                        // Spacing scrolls with the content; the viewport itself reaches the shell's bar.
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = listPadding,
                    ) {
                        item(key = "library-controls") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LibrarySearchControls(
                                    search = { fieldModifier ->
                                        SearchField(
                                            query = state.query,
                                            onQueryChange = actions.onSetQuery,
                                            onClear = actions.onClearQuery,
                                            modifier = fieldModifier,
                                        )
                                    },
                                ) {
                                    GenreFilterButton(
                                        selectedCount = filters.activeFilterCount,
                                        enabled = true,
                                        onClick = { showFilterSheet = true },
                                    )
                                    // Density and HLTB enrichment are less frequent than finding a
                                    // game, so they take an icon's rank rather than a row of their own.
                                    LibraryToolsButton(onClick = { showToolsSheet = true })
                                }
                                if (filters.hasActiveFilters) {
                                    ActiveFilterChips(
                                        filters = filters,
                                        availableGenres = state.availableGenres,
                                        onRemove = removeFilter,
                                        onClearAll = actions.onClearFilters,
                                    )
                                }
                                if (filters.readyToPlayOnly) {
                                    state.readyToPlayConfirmedAt?.let {
                                        Text(
                                            stringResource(R.string.library_ready_to_play_confirmed, UiFormat.dateTime(it)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        crossTabLink(LibraryTab.YOUR_GAMES, state, wishlistState, visit::selectTab)

                        // Gated on the actionable match-center count: an unmatched-only queue leaves
                        // reviewCount at 0 while rescue entries still need a main-flow entry point.
                        if (state.matchCenterCount > 0) {
                            item(key = "library-attention") {
                                HltbAttentionRow(
                                    reviewCount = state.reviewCount,
                                    onOpenReview = { actions.onOpenReview(null) },
                                )
                            }
                        }

                        if (state.refreshing) {
                            item(key = "library-lookup") {
                                SelectionLookupPanel(
                                    progress = state.batchProgress,
                                    log = state.batchLog,
                                    onStop = actions.onStopHltbRefresh,
                                )
                            }
                        }

                        if (visibleGoalGames.isNotEmpty()) {
                            item(key = "library-focus") {
                                SectionHeader(
                                    text = stringResource(R.string.library_focus_section),
                                    count = visibleGoalGames.size,
                                    baselineCount = state.focusBaselineCount.takeIf { filters.hasActiveFilters },
                                    sort = state.focusSort,
                                    direction = state.focusSortDirection,
                                    onSortChange = actions.onSetFocusSort,
                                    onDirectionChange = actions.onSetFocusSortDirection,
                                )
                            }
                            libraryGameItems(
                                games = visibleGoalGames.map(GoalGameUi::toDisplayGame),
                                density = state.density,
                                selectedIds = state.selection,
                                selectionMode = state.selectionMode,
                                onClick = { game ->
                                    if (state.selectionMode) toggleSelection(game.appId)
                                    else actions.onOpenGameDetail(game.appId)
                                },
                                onLongClick = { game -> toggleSelection(game.appId) },
                                onAddCollection = { game -> actions.onAddToCollection(game.appId, game.name) },
                                onManageGoal = { game ->
                                    dialogTarget = GoalDialogTarget(
                                        appId = game.appId,
                                        name = game.name,
                                        isGoal = true,
                                    )
                                },
                                onCompletionTimes = { game ->
                                    timesTarget = GoalDialogTarget(
                                        appId = game.appId,
                                        name = game.name,
                                        isGoal = true,
                                    )
                                },
                            )
                        }

                        // Heading only for a section that has matches — with a filter active, an empty
                        // "Your games" heading would describe nothing.
                        if (visibleBacklog.isNotEmpty()) {
                            item(key = "library-backlog") {
                                SectionHeader(
                                    text = stringResource(R.string.library_your_games_section),
                                    count = visibleBacklog.size,
                                    baselineCount = state.libraryBaselineCount.takeIf { filters.hasActiveFilters },
                                    sort = state.librarySort,
                                    direction = state.librarySortDirection,
                                    onSortChange = actions.onSetLibrarySort,
                                    onDirectionChange = actions.onSetLibrarySortDirection,
                                )
                            }
                            libraryGameItems(
                                games = visibleBacklog.map(BacklogGameUi::toDisplayGame),
                                density = state.density,
                                selectedIds = state.selection,
                                selectionMode = state.selectionMode,
                                onClick = { game ->
                                    if (state.selectionMode) toggleSelection(game.appId)
                                    else actions.onOpenGameDetail(game.appId)
                                },
                                onLongClick = { game -> toggleSelection(game.appId) },
                                onAddCollection = { game -> actions.onAddToCollection(game.appId, game.name) },
                                onManageGoal = { game ->
                                    dialogTarget = GoalDialogTarget(
                                        appId = game.appId,
                                        name = game.name,
                                        isGoal = false,
                                    )
                                },
                                onCompletionTimes = { game ->
                                    timesTarget = GoalDialogTarget(
                                        appId = game.appId,
                                        name = game.name,
                                        isGoal = false,
                                    )
                                },
                            )
                        }

                        // Inside the column, beneath the search field: the query that produced no matches
                        // stays visible and clearable.
                        if (state.libraryEmpty && !noVisibleMatches) {
                            item(key = "library-empty") { LibraryEmptyNotice() }
                        }
                        if (noVisibleMatches) {
                            item(key = "library-no-matches") {
                                NoMatchesRow(
                                    filters = filters,
                                    reason = filters.emptyReason() ?: LibraryEmptyReason.COMBINED,
                                    onClearQuery = actions.onClearQuery,
                                    onClearGenres = actions.onClearGenreFilters,
                                    onClearCoverage = { actions.onSetNotCoveredOnly(false) },
                                    onClearFamilyShared = { actions.onSetFamilySharedOnly(false) },
                                    onClearReadyToPlay = { actions.onSetReadyToPlayOnly(false) },
                                )
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LocalNavigationClearance.current),
        )
    }

    if (confirmAddToFocus) {
        val adding = state.allGames.count { it.appId in state.selection && !it.isGoal }
        AlertDialog(
            onDismissRequest = { confirmAddToFocus = false },
            text = {
                Text(pluralStringResource(R.plurals.library_add_selection_to_focus_confirm, adding, adding))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmAddToFocus = false
                    exitSelectionMode(actions.onAddSelectionToFocus)
                }) { Text(stringResource(R.string.library_add_to_focus)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAddToFocus = false }) {
                    Text(stringResource(R.string.library_cancel))
                }
            },
        )
    }

    if (confirmForceRefresh) {
        val count = state.allGames.size
        AlertDialog(
            onDismissRequest = { confirmForceRefresh = false },
            title = { Text(stringResource(R.string.library_force_refresh_confirm_title)) },
            text = { Text(pluralStringResource(R.plurals.library_force_refresh_confirm_body, count, count)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForceRefresh = false
                    actions.onRefreshSelection(state.allGames.map { it.appId to it.name })
                }) { Text(stringResource(R.string.library_force_refresh_confirm_action)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmForceRefresh = false }) {
                    Text(stringResource(R.string.library_cancel))
                }
            },
        )
    }

    dialogTarget?.let { target ->
        FocusDialog(
            target = target,
            onDismiss = { dialogTarget = null },
            onTag = {
                actions.onTagGoal(target.appId)
                dialogTarget = null
            },
            onUntag = {
                actions.onUntagGoal(target.appId)
                dialogTarget = null
            },
        )
    }

    timesTarget?.let { target ->
        // Read live status/op so the dialog reflects a lookup started from within it.
        val liveGoal = state.goalGames.firstOrNull { it.appId == target.appId }
        val liveBacklog = state.backlog.firstOrNull { it.appId == target.appId }
        CompletionTimesDialog(
            gameName = target.name,
            hltbStatus = liveGoal?.hltbStatus
                ?: liveBacklog?.hltbStatus
                ?: HltbMatchState.NOT_COVERED,
            fetchOp = liveGoal?.fetchOp ?: liveBacklog?.fetchOp,
            onDismiss = { timesTarget = null },
            onRefresh = {
                // Any "needs the match center" outcome arrives later as one-shot state (see
                // the LaunchedEffect above): the lookup can outlive this dialog's composition,
                // so navigation is driven by the active screen, not a callback captured here.
                actions.onRefreshGame(target.appId, target.name)
            },
            onChooseMatch = {
                actions.onClearPicker(target.appId)
                timesTarget = null
                actions.onOpenReview(target.appId)
            },
            onChangeMatch = {
                pickerTarget = target
                timesTarget = null
                actions.onChangeMatch(target.appId, target.name)
            },
        )
    }

    pickerTarget?.let { target ->
        val retainedCandidates = state.hltbCandidatesByAppId[target.appId].orEmpty()
        val transient = state.pickerStates[target.appId]
        val manualState = state.pickerManualLinkStates[target.appId] ?: PickerManualLinkUiState()
        HltbPickerSheet(
            gameName = target.name,
            candidates = transient?.candidates ?: retainedCandidates,
            loading = transient?.loading == true,
            failed = transient?.failed == true,
            manualState = manualState,
            onDismiss = {
                actions.onClearPicker(target.appId)
                pickerTarget = null
            },
            onSelect = { candidate ->
                actions.onResolveMatch(target.appId, candidate)
                actions.onClearPicker(target.appId)
                pickerTarget = null
            },
            onManualInputChange = { actions.onUpdatePickerManualLinkInput(target.appId, it) },
            onManualPreview = { actions.onPreviewPickerManualLink(target.appId) },
            onManualDismissPreview = { actions.onDismissPickerManualLinkPreview(target.appId) },
            onManualConfirm = {
                actions.onConfirmPickerManualLink(target.appId)
                pickerTarget = null
            },
        )
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showFilterSheet = false
                genreSearchQuery = ""
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            val visibleGenres = genreCatalog.filter {
                genreSearchQuery.isBlank() || it.label.contains(genreSearchQuery.trim(), ignoreCase = true)
            }
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.library_filters),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = actions.onClearFilters,
                        enabled = filters.hasActiveFilters,
                    ) {
                        Text(stringResource(R.string.library_clear_all))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (selectedGenreSet.isEmpty()) {
                        stringResource(R.string.library_no_genres_selected)
                    } else {
                        pluralStringResource(
                            R.plurals.library_genres_selected,
                            selectedGenreSet.size,
                            selectedGenreSet.size,
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
                OutlinedTextField(
                    value = genreSearchQuery,
                    onValueChange = { genreSearchQuery = it },
                    placeholder = { Text(stringResource(R.string.library_search_genres)) },
                    shape = CircleShape,
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = TablerIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = {
                        if (genreSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { genreSearchQuery = "" }) {
                                Icon(
                                    imageVector = TablerIcons.X,
                                    contentDescription = stringResource(R.string.library_clear_genre_search),
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    items(visibleGenres, key = { it.id }) { genre ->
                        val selected = genre.id in selectedGenreSet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = selected,
                                    role = Role.Checkbox,
                                    onValueChange = { actions.onToggleGenreFilter(genre.id) },
                                ),
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = null,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = genre.label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 12.dp),
                            )
                        }
                    }
                }
                if (visibleGenres.isEmpty()) {
                    Text(
                        stringResource(R.string.library_no_genres_match),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                // A chip that doesn't fit moves down whole rather than wrapping its own label.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    SheetFilterChip(
                        selected = filters.notCoveredOnly,
                        onClick = { actions.onSetNotCoveredOnly(!filters.notCoveredOnly) },
                        label = stringResource(R.string.library_not_covered),
                    )
                    SheetFilterChip(
                        selected = filters.familySharedOnly,
                        onClick = { actions.onSetFamilySharedOnly(!filters.familySharedOnly) },
                        label = stringResource(R.string.library_family_shared),
                    )
                }
                Text(
                    stringResource(R.string.library_not_covered_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.readyToPlayConfirmedAt != null) {
                    SheetFilterChip(
                        selected = filters.readyToPlayOnly,
                        onClick = { actions.onSetReadyToPlayOnly(!filters.readyToPlayOnly) },
                        label = stringResource(R.string.library_ready_to_play),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showToolsSheet) {
        LibraryToolsSheet(
            density = state.density,
            allGames = state.allGames,
            refreshing = state.refreshing,
            reviewCount = state.reviewCount,
            matchCenterCount = state.matchCenterCount,
            onDensityChange = actions.onSetDensity,
            onSelectGames = {
                showToolsSheet = false
                // The visible bar remains the confirmation/action surface once selection mode
                // starts; the first game is not selected automatically.
                actions.onEnterSelectionMode()
            },
            onRefreshUncovered = {
                showToolsSheet = false
                actions.onRefreshSelection(
                    state.allGames
                        .filter { it.hltbStatus == HltbMatchState.NOT_COVERED }
                        .map { it.appId to it.name },
                )
            },
            // Replacing every game's times is long-running and overwrites existing data, so it is
            // confirmed with the count. "Refresh uncovered" stays one tap: it only fills gaps.
            onForceRefresh = {
                showToolsSheet = false
                confirmForceRefresh = true
            },
            onOpenReview = {
                showToolsSheet = false
                actions.onOpenReview(null)
            },
            onDismiss = { showToolsSheet = false },
        )
    }
}

/**
 * Inline picker — retains list presentation but shares manual-link footer with the match center.
 * The footer is always available as a last resort, with field-level validation and preview.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun HltbPickerSheet(
    gameName: String,
    candidates: List<HltbCandidate>,
    loading: Boolean,
    failed: Boolean,
    manualState: PickerManualLinkUiState,
    onDismiss: () -> Unit,
    onSelect: (HltbCandidate) -> Unit,
    onManualInputChange: (String) -> Unit,
    onManualPreview: () -> Unit,
    onManualDismissPreview: () -> Unit,
    onManualConfirm: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Text(stringResource(R.string.library_choose_hltb_match), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                text = gameName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))

            when {
                loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_hltb_lookup_candidates))
                    }
                    Spacer(Modifier.height(12.dp))
                }

                failed -> {
                    Text(
                        text = stringResource(R.string.library_hltb_lookup_failed_retry),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                candidates.isEmpty() -> {
                    Text(stringResource(R.string.library_no_candidate_matches))
                    Spacer(Modifier.height(12.dp))
                }

                else -> {
                    Text(
                        text = stringResource(R.string.library_choose_correct_hltb_entry),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    candidates.forEach { candidate ->
                        HltbCandidateRow(
                            candidate = candidate,
                            enabled = !loading,
                            onClick = { onSelect(candidate) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Last-resort manual HLTB link footer — always available, never auto-resolves
            androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.library_paste_hltb_link), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.library_paste_hltb_link_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = manualState.input,
                onValueChange = onManualInputChange,
                label = { Text(stringResource(R.string.library_hltb_game_link)) },
                placeholder = { Text(stringResource(R.string.library_hltb_game_link_placeholder)) },
                isError = manualState.validationError != null,
                supportingText = manualState.validationError?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (manualState.loading) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.library_loading_hltb_entry), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Button(onClick = onManualPreview, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(stringResource(R.string.library_preview_link))
                }
            }
            if (manualState.notFound) {
                Text(stringResource(R.string.library_hltb_page_not_found), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
            if (manualState.failed) {
                Text(
                    stringResource(
                        R.string.library_hltb_lookup_failed_detail,
                        manualState.failureClass?.name?.lowercase()
                            ?: stringResource(R.string.library_transport),
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            manualState.preview?.let { preview ->
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.library_hltb_preview_verify), style = MaterialTheme.typography.labelMedium)
                        Text(stringResource(R.string.library_steam_game_name, gameName), style = MaterialTheme.typography.bodySmall)
                        HltbCandidateRow(candidate = preview, onClick = {})
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(onClick = onManualConfirm, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.library_confirm_match)) }
                            OutlinedButton(onClick = onManualDismissPreview, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.library_dismiss)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Search, Filters and tools share one row while the field keeps room for most of its hint. When a
 * narrow screen or large text would cut the hint to "Sea…" or a bare ellipsis, the field takes a
 * row of its own and Filters and tools sit beneath it, end-aligned.
 */
@Composable
private fun LibrarySearchControls(
    search: @Composable (Modifier) -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val placeholder = stringResource(R.string.library_search_games_or_genres)
    val filtersLabel = stringResource(R.string.library_filters)
    val placeholderStyle = MaterialTheme.typography.bodyLarge
    val buttonStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val (placeholderWidth, filtersWidth) = remember(placeholder, filtersLabel, placeholderStyle, buttonStyle, density) {
        with(density) {
            measurer.measure(placeholder, placeholderStyle).size.width.toDp() to
                measurer.measure(filtersLabel, buttonStyle).size.width.toDp()
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val hintRoom = maxWidth - filtersWidth - FILTERS_BUTTON_CHROME - TOOLS_BUTTON_WIDTH -
            SEARCH_FIELD_CHROME - SEARCH_ROW_GAP
        if (hintRoom >= placeholderWidth * MIN_VISIBLE_SEARCH_HINT) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                search(Modifier.weight(1f))
                Spacer(Modifier.width(SEARCH_ROW_GAP))
                actions()
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                search(Modifier.fillMaxWidth())
                Row(modifier = Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    actions()
                }
            }
        }
    }
}

// What surrounds the measured text: the Filters button's padding and border, the tools icon's
// target, and the search field's leading icon, trailing clear button and inner padding. The clear
// button only shows with a query, but the layout mustn't change as one is typed, so it counts here.
private val FILTERS_BUTTON_CHROME = 26.dp
private val TOOLS_BUTTON_WIDTH = 48.dp
private val SEARCH_ROW_GAP = 8.dp
private val SEARCH_FIELD_CHROME = 104.dp

/** Below this share of the hint showing, a row of its own reads better than a truncated one. */
private const val MIN_VISIBLE_SEARCH_HINT = 0.6f

/** Name filter over the loaded library. Instant: nothing is re-queried per keystroke. */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth(),
        singleLine = true,
        // Fully rounded, like the Filters pill beside it.
        shape = CircleShape,
        placeholder = {
            Text(
                text = stringResource(R.string.library_search_games_or_genres),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = TablerIcons.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        // Only while there is something to clear: an empty slot here cost the hint 48dp.
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = TablerIcons.X,
                        contentDescription = stringResource(R.string.library_clear_search),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun GenreFilterButton(
    selectedCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    // Tight horizontal padding: this button shares the row with search and the tools icon, and
    // every dp it gives up is legible placeholder in the search field on a narrow phone.
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            if (selectedCount == 0) {
                stringResource(R.string.library_filters)
            } else {
                stringResource(R.string.library_filters_count, selectedCount)
            },
        )
    }
}

/** Icon entry to the tools sheet. */
@Composable
private fun LibraryToolsButton(onClick: () -> Unit) {
    val label = stringResource(R.string.library_tools)
    TooltipIconButton(label, onClick) {
        Icon(TablerIcons.Adjustments, contentDescription = label)
    }
}

/** An icon-only action whose name is shown as a tooltip on long press. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun TooltipIconButton(
    tooltip: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, enabled = enabled, content = icon)
    }
}

/** A filter toggle in the sheet: a tick as well as a fill says it is on. */
@Composable
private fun SheetFilterChip(selected: Boolean, onClick: () -> Unit, label: String) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    TablerIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        } else {
            null
        },
    )
}

/**
 * Fades whichever end of a horizontal scroller still has content past it, so a chip cut by the edge
 * reads as "more this way" rather than as a clipped one. Goes before `horizontalScroll`, so it
 * measures the viewport.
 */
private fun Modifier.horizontalScrollFade(state: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = SCROLL_FADE_WIDTH.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        val fadeLeft = if (rtl) state.canScrollForward else state.canScrollBackward
        val fadeRight = if (rtl) state.canScrollBackward else state.canScrollForward
        if (fadeLeft) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = fade),
                blendMode = BlendMode.DstIn,
            )
        }
        if (fadeRight) {
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.Black, Color.Transparent),
                    startX = size.width - fade,
                    endX = size.width,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

private val SCROLL_FADE_WIDTH = 32.dp

@Composable
private fun ActiveFilterChips(
    filters: LibraryFilters,
    availableGenres: List<com.example.backlogium.data.repo.GameGenre>,
    onRemove: (LibraryFilterChip) -> Unit,
    onClearAll: () -> Unit,
) {
    // No added gap: the button and the chips each carry their own 48dp touch height.
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.library_active_filters),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClearAll) { Text(stringResource(R.string.library_clear_all)) }
        }
        val chipScroll = rememberScrollState()
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScrollFade(chipScroll).horizontalScroll(chipScroll),
        ) {
            filters.activeChips(availableGenres).forEach { chip ->
                FilterChip(
                    selected = true,
                    onClick = { onRemove(chip) },
                    trailingIcon = {
                        Icon(
                            imageVector = TablerIcons.X,
                            contentDescription = stringResource(R.string.library_remove_filter),
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                    label = {
                        Text(
                            when (chip.kind) {
                                LibraryFilterChipKind.QUERY -> stringResource(
                                    R.string.library_search_filter_chip,
                                    chip.value.orEmpty(),
                                )
                                LibraryFilterChipKind.GENRE -> chip.label.orEmpty()
                                LibraryFilterChipKind.NOT_COVERED -> stringResource(R.string.library_filter_chip_not_covered)
                                LibraryFilterChipKind.FAMILY_SHARED -> stringResource(R.string.library_filter_chip_family_shared)
                                LibraryFilterChipKind.READY_TO_PLAY -> stringResource(R.string.library_ready_to_play)
                            },
                        )
                    },
                )
            }
        }
    }
}

// The attention row's 24dp icon plus its text's 8dp side padding; a text button's 12dp sides.
private val ATTENTION_ICON_AND_PADDING = 40.dp
private val TEXT_BUTTON_CHROME = 24.dp

@Composable
private fun HltbAttentionRow(reviewCount: Int, onOpenReview: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        // The count stays review-only per app-ui spec; an unmatched-only queue
        // (matchCenterCount > 0, reviewCount == 0) keeps the entry without a count.
        val message = if (reviewCount > 0) {
            pluralStringResource(R.plurals.library_hltb_review_count, reviewCount, reviewCount)
        } else {
            stringResource(R.string.library_hltb_match_center)
        }
        val reviewLabel = stringResource(R.string.library_review)
        val messageStyle = MaterialTheme.typography.bodyMedium
        val buttonStyle = MaterialTheme.typography.labelLarge
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val (longestWord, reviewWidth) = remember(message, reviewLabel, messageStyle, buttonStyle, density) {
            with(density) {
                message.split(' ').maxOf { measurer.measure(it, messageStyle).size.width }.toDp() to
                    measurer.measure(reviewLabel, buttonStyle).size.width.toDp()
            }
        }
        val icon = @Composable {
            Icon(
                imageVector = TablerIcons.Clock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
        val text = @Composable { modifier: Modifier ->
            Text(
                text = message,
                style = messageStyle,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = modifier.padding(horizontal = 8.dp),
            )
        }
        val review = @Composable { TextButton(onClick = onOpenReview) { Text(reviewLabel) } }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Beside the text, Review would leave too little room for the longest word at large
            // text sizes, and "HowLongToBeat" broke mid-word. Then it moves below instead.
            val textRoom = maxWidth - ATTENTION_ICON_AND_PADDING - reviewWidth - TEXT_BUTTON_CHROME
            if (textRoom >= longestWord) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    icon()
                    text(Modifier.weight(1f))
                    review()
                }
            } else {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        icon()
                        text(Modifier.weight(1f))
                    }
                    Box(Modifier.align(Alignment.End)) { review() }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryToolsSheet(
    density: GameListDensity,
    allGames: List<LibraryBatchGame>,
    refreshing: Boolean,
    reviewCount: Int,
    matchCenterCount: Int,
    onDensityChange: (GameListDensity) -> Unit,
    onSelectGames: () -> Unit,
    onRefreshUncovered: () -> Unit,
    onForceRefresh: () -> Unit,
    onOpenReview: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.library_tools), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.library_tools_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.library_display_density), modifier = Modifier.weight(1f))
                GameListDensityControl(
                    density = density,
                    onDensityChange = onDensityChange,
                )
            }
            OutlinedButton(
                onClick = onSelectGames,
                enabled = !refreshing && allGames.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.library_select_games))
            }
            OutlinedButton(
                onClick = onRefreshUncovered,
                enabled = !refreshing && allGames.any { it.hltbStatus == HltbMatchState.NOT_COVERED },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.library_refresh_uncovered_hltb))
            }
            OutlinedButton(
                onClick = onForceRefresh,
                enabled = !refreshing && allGames.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.library_force_refresh_hltb))
            }
            // Gated on the actionable match-center count, not the review-only badge:
            // an unmatched-only queue leaves reviewCount at 0 while rescue entries still need
            // a Library entry point. The count itself stays review-only per app-ui spec.
            if (matchCenterCount > 0) {
                TextButton(onClick = onOpenReview, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (reviewCount > 0) {
                            stringResource(R.string.library_open_hltb_review, reviewCount)
                        } else {
                            stringResource(R.string.library_hltb_match_center)
                        },
                    )
                }
            }
            LibrarySymbolLegend()
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Pure presentation filter: selected IDs live in the ViewModel and are intentionally untouched. */
internal fun <T> List<T>.filterByHltbCoverage(
    notCoveredOnly: Boolean,
    statusOf: (T) -> HltbMatchState,
): List<T> = if (notCoveredOnly) {
    filter { statusOf(it) == HltbMatchState.NOT_COVERED }
} else {
    this
}

/**
 * Isolates family-shared games (add-shared-game-playtime-and-filter). Same shape as
 * [filterByHltbCoverage] — a selector rather than a `LibraryRow`-bound field, since
 * `isFamilyShared` lives on the concrete row types, not the shared sorting interface.
 */
internal fun <T> List<T>.filterByFamilySharedOnly(
    familySharedOnly: Boolean,
    isFamilyShared: (T) -> Boolean,
): List<T> = if (familySharedOnly) filter { isFamilyShared(it) } else this

/**
 * Live state of a running explicit-selection lookup: how far it has got, and what each processed
 * game resolved to.
 *
 * A null [progress] is not a stalled run. It covers a lookup that has started but has not reported
 * its first game yet, and one whose selection turned out to be empty (the repository only reports
 * from inside its loop) — so it renders as indeterminate rather than as `0 / 0`.
 */
@Composable
private fun SelectionLookupPanel(
    progress: HltbSelectionProgress?,
    log: List<HltbLogEntry>,
    onStop: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (progress == null || progress.total <= 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.library_start_hltb_lookup),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    StopScanButton(onStop)
                }
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.library_hltb_progress, progress.done, progress.total),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    // Polite: TalkBack voices the count as it moves without cutting off other speech.
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                StopScanButton(onStop)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.done.toFloat() / progress.total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            if (log.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                // Newest first, in a fixed-height scroller: the log is a progress aid, not a
                // record, and it is never persisted across process death.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    log.asReversed().forEach { entry ->
                        Text(
                            text = stringResource(
                                R.string.library_hltb_progress_log,
                                entry.gameName,
                                outcomeLabel(entry.outcome),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Stops the running selection lookup where it stands. Every game already fetched keeps its data;
 * selecting the remaining games and running the lookup again is how it is continued.
 */
@Composable
private fun StopScanButton(onStop: () -> Unit) {
    TextButton(onClick = onStop) {
        Icon(
            imageVector = TablerIcons.PlayerStop,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.library_stop))
    }
}

/** One-line result of a selection lookup, listing only the outcomes that occurred. */
private fun Context.batchSummaryMessage(summary: HltbBatchSummary): String {
    val parts = buildList {
        if (summary.matched > 0) add(getString(R.string.library_hltb_summary_matched, summary.matched))
        if (summary.needsReview > 0) {
            add(resources.getQuantityString(
                R.plurals.library_hltb_summary_needs_review, summary.needsReview, summary.needsReview,
            ))
        }
        if (summary.noMatch > 0) add(getString(R.string.library_hltb_summary_no_match, summary.noMatch))
        if (summary.failed > 0) add(getString(R.string.library_hltb_summary_failed, summary.failed))
    }.joinToString(getString(R.string.library_hltb_summary_separator))
    return if (summary.stopped) {
        getString(R.string.library_hltb_summary_stopped, summary.processed, summary.total, parts)
    } else {
        getString(R.string.library_hltb_summary_finished, parts)
    }
}

/** The rolling log distinguishes a failed lookup from a successful no-match. */
@Composable
private fun outcomeLabel(outcome: HltbRefreshOutcome): String = when (outcome) {
    is HltbRefreshOutcome.Refreshed -> when (outcome.state) {
        HltbMatchState.NOT_COVERED -> stringResource(R.string.library_hltb_outcome_not_covered)
        HltbMatchState.RESOLVED -> stringResource(R.string.library_hltb_outcome_matched)
        HltbMatchState.NEEDS_REVIEW -> stringResource(R.string.library_hltb_outcome_needs_review)
        HltbMatchState.UNMATCHED -> stringResource(R.string.library_hltb_outcome_no_match)
    }
    HltbRefreshOutcome.NoMatch -> stringResource(R.string.library_hltb_outcome_no_match)
    is HltbRefreshOutcome.Failed -> stringResource(
        R.string.library_hltb_outcome_failed,
        outcome.failureClass.name.lowercase(),
    )
}

/**
 * While searching, one row says how many results the other tab holds and switches there with the
 * query kept — the wishlist stays discoverable from a search without mixing into owned results.
 */
private fun LazyListScope.crossTabLink(
    tab: LibraryTab,
    state: LibraryUiState,
    wishlist: WishlistUiState,
    onSelectTab: (LibraryTab) -> Unit,
) {
    val count = crossTabMatchCount(tab, state, wishlist)
    if (count == 0) return
    item(key = "library-cross-tab") {
        val other = if (tab == LibraryTab.YOUR_GAMES) LibraryTab.WISHLIST else LibraryTab.YOUR_GAMES
        TextButton(onClick = { onSelectTab(other) }, contentPadding = FlushTextButtonPadding) {
            Text(
                pluralStringResource(
                    if (other == LibraryTab.WISHLIST) R.plurals.library_cross_tab_wishlist_matches
                    else R.plurals.library_cross_tab_owned_matches,
                    count,
                    count,
                ),
            )
            Spacer(Modifier.width(4.dp))
            Icon(TablerIcons.ArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Library's two peer views. Pinned above the lists so the wishlist stays one tap away at any
 * scroll depth in Your games, which is what lets it live outside the owned sections entirely.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun LibraryTabRow(
    selected: LibraryTab,
    onSelect: (LibraryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal, modifier = modifier) {
        LibraryTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                // Tab defaults the unselected colour to the selected one; mute it so the current
                // place reads at a glance, with the indicator carrying it without colour too.
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Text(
                        stringResource(
                            when (tab) {
                                LibraryTab.YOUR_GAMES -> R.string.library_tab_your_games
                                LibraryTab.WISHLIST -> R.string.library_tab_wishlist
                            },
                        ),
                    )
                },
            )
        }
    }
}

/**
 * Contextual top bar for the transient multi-select. The count includes games the active filter
 * hides, so a selection is never silently narrowed by typing in the search field. Actions only
 * reuse existing per-game paths; collection membership stays per game because its picker reports
 * membership for one game at a time.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SelectionTopBar(
    count: Int,
    allSelected: Boolean,
    canAddToFocus: Boolean,
    refreshing: Boolean,
    height: Dp,
    onSelectAll: () -> Unit,
    onAddToFocus: () -> Unit,
    onRefreshSelection: () -> Unit,
    onClose: () -> Unit,
) {
    val countLabel = pluralStringResource(R.plurals.library_selection_count, count, count)
    val measurer = rememberTextMeasurer()
    TopAppBar(
        title = {
            // With three actions beside it, large text cut the title to "2 ga…". The bare count is
            // what matters there, so it falls back to that; TalkBack always hears the sentence.
            BoxWithConstraints {
                val style = LocalTextStyle.current
                val fits = remember(countLabel, style, maxWidth) {
                    measurer.measure(countLabel, style, maxLines = 1, softWrap = false).size.width <=
                        constraints.maxWidth
                }
                Text(
                    text = if (fits) countLabel else count.toString(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        contentDescription = countLabel
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
        },
        expandedHeight = height,
        navigationIcon = {
            val label = stringResource(R.string.library_clear_selection)
            TooltipIconButton(label, onClose) { Icon(TablerIcons.X, contentDescription = label) }
        },
        actions = {
            val selectAll = stringResource(R.string.library_select_all)
            TooltipIconButton(selectAll, onSelectAll, enabled = !allSelected) {
                Icon(TablerIcons.Checks, contentDescription = selectAll)
            }
            val focus = stringResource(R.string.library_add_to_focus)
            TooltipIconButton(focus, onAddToFocus, enabled = canAddToFocus) {
                Icon(TablerIcons.Target, contentDescription = focus)
            }
            // The visible label says HLTB; the spoken one spells it out (the Library naming rule).
            val spokenLookup = stringResource(R.string.library_hltb_lookup_selected, count)
            TooltipIconButton(
                stringResource(R.string.library_hltb_lookup_selected_label, count),
                onRefreshSelection,
                enabled = !refreshing && count > 0,
            ) {
                Icon(TablerIcons.Clock, contentDescription = spokenLookup)
            }
        },
        // The shell already owns the status-bar inset; this bar sits inside its content area.
        windowInsets = WindowInsets(0, 0, 0, 0),
        // The same gold that marks the selected rows and tiles: one colour for "selected".
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

/** Section heading plus that list's own sort control; the two lists sort independently. */
@Composable
private fun SectionHeader(
    text: String,
    count: Int,
    baselineCount: Int?,
    sort: LibrarySortKey,
    direction: LibrarySortDirection,
    onSortChange: (LibrarySortKey) -> Unit,
    onDirectionChange: (LibrarySortDirection) -> Unit,
) {
    Row(
        // Same height with or without a sort control, and more room above the heading than below.
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = if (baselineCount == null) {
                    pluralStringResource(R.plurals.library_section_count, count, count)
                } else {
                    stringResource(R.string.library_section_match_count, count, baselineCount)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Ordering one game is not a choice; the saved preference still applies once there are two.
        if (count >= 2) {
            SortControl(
                sort = sort,
                direction = direction,
                onSortChange = onSortChange,
                onDirectionChange = onDirectionChange,
            )
        }
    }
}

/**
 * Compact menu showing the active key by name — the sort labels name what they order by — plus a
 * separate toggle for which end comes first.
 *
 * The two are distinct controls rather than one menu of eight options: the menu answers "by what",
 * the arrow answers "which end first". Folding the second into the first would make "Name" and
 * "Name (Z→A)" peers in a list where they are not, and would cost two taps to do what one does.
 */
@Composable
private fun SortControl(
    sort: LibrarySortKey,
    direction: LibrarySortDirection,
    onSortChange: (LibrarySortKey) -> Unit,
    onDirectionChange: (LibrarySortDirection) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            TextButton(onClick = { expanded = true }) {
                Icon(
                    imageVector = TablerIcons.ArrowsSort,
                    contentDescription = stringResource(R.string.library_change_sort_order),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(librarySortLabelText(sort), style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                LibrarySortKey.entries.forEach { key ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(librarySortLabelText(key))
                                if (key == LibrarySortKey.ADDED_RECENTLY) {
                                    Text(
                                        stringResource(R.string.library_sort_added_explanation),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        onClick = {
                            onSortChange(key)
                            expanded = false
                        },
                        trailingIcon = {
                            if (key == sort) {
                                Icon(
                                    imageVector = TablerIcons.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
        // Tapping flips without opening the menu: reversing a list is one gesture, not a
        // trip through a picker.
        IconButton(
            onClick = { onDirectionChange(direction.flipped()) },
        ) {
            Icon(
                imageVector = when (direction) {
                    LibrarySortDirection.ASCENDING -> TablerIcons.ArrowUp
                    LibrarySortDirection.DESCENDING -> TablerIcons.ArrowDown
                },
                // Names where the list stands *and* what the tap will do — a bare arrow on its
                // own says only the first.
                contentDescription = stringResource(
                    R.string.library_sorted_direction,
                    librarySortDirectionText(sort, direction),
                    librarySortDirectionText(sort, direction.flipped()),
                ),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Filter matched nothing. Rendered in-list so the search field above it stays reachable. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun NoMatchesRow(
    filters: LibraryFilters,
    reason: LibraryEmptyReason,
    onClearQuery: () -> Unit,
    onClearGenres: () -> Unit,
    onClearCoverage: () -> Unit,
    onClearFamilyShared: () -> Unit,
    onClearReadyToPlay: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
        Text(
            text = when (reason) {
                LibraryEmptyReason.QUERY -> stringResource(
                    R.string.library_no_matches_query,
                    filters.query.trim(),
                )
                LibraryEmptyReason.GENRES -> stringResource(R.string.library_no_matches_genres)
                LibraryEmptyReason.NOT_COVERED -> stringResource(R.string.library_no_matches_not_covered)
                LibraryEmptyReason.FAMILY_SHARED -> stringResource(R.string.library_no_matches_family_shared)
                LibraryEmptyReason.READY_TO_PLAY -> stringResource(R.string.library_no_matches_ready_to_play)
                LibraryEmptyReason.COMBINED -> stringResource(R.string.library_no_matches_combined)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        // Clear all lives once, in the active-filter row above. The per-filter resets wrap rather
        // than scroll, so none of them hides past the edge on a narrow screen.
        FlowRow(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (filters.query.isNotBlank()) {
                TextButton(onClick = onClearQuery, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(R.string.library_clear_search_action))
                }
            }
            if (filters.selectedGenreIds.isNotEmpty()) {
                TextButton(onClick = onClearGenres, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(R.string.library_clear_genres_action))
                }
            }
            if (filters.notCoveredOnly) {
                TextButton(onClick = onClearCoverage, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(R.string.library_show_all_coverage))
                }
            }
            if (filters.familySharedOnly) {
                TextButton(onClick = onClearFamilyShared, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(R.string.library_show_all_games))
                }
            }
            if (filters.readyToPlayOnly) {
                TextButton(onClick = onClearReadyToPlay, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(R.string.library_clear_ready_to_play))
                }
            }
        }
    }
}

@Composable
private fun librarySortLabelText(key: LibrarySortKey): String = when (key) {
    LibrarySortKey.PLAYTIME -> stringResource(R.string.library_sort_playtime)
    LibrarySortKey.NAME -> stringResource(R.string.library_sort_name)
    LibrarySortKey.RECENT_ACTIVITY -> stringResource(R.string.library_sort_recently_played)
    LibrarySortKey.XP_CONTRIBUTED -> stringResource(R.string.library_sort_xp_contributed)
    LibrarySortKey.ADDED_RECENTLY -> stringResource(R.string.library_sort_added_recently)
}

@Composable
private fun librarySortDirectionText(
    key: LibrarySortKey,
    direction: LibrarySortDirection,
): String = when (key) {
    LibrarySortKey.NAME -> when (direction) {
        LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_a_to_z)
        LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_z_to_a)
    }

    LibrarySortKey.ADDED_RECENTLY -> when (direction) {
        LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_oldest_first)
        LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_newest_first)
    }

    LibrarySortKey.PLAYTIME, LibrarySortKey.RECENT_ACTIVITY, LibrarySortKey.XP_CONTRIBUTED ->
        when (direction) {
            LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_lowest_first)
            LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_highest_first)
        }
}

private fun GoalGameUi.toDisplayGame() = LibraryDisplayGame(
    appId = appId,
    name = name,
    iconUrl = iconUrl,
    headerUrl = headerUrl,
    heroCapsuleUrl = heroCapsuleUrl,
    playtimeForever = playtimeForever,
    completionistMinutes = completionistMinutes,
    hltbStatus = hltbStatus,
    fetchOp = fetchOp,
    achievementUnlocked = achievementUnlocked,
    achievementTotal = achievementTotal,
    xpContributed = xpContributed,
    isCurrentlyPlaying = isCurrentlyPlaying,
    isFamilyShared = isFamilyShared,
    recencyState = recencyState,
    isFocus = true,
)

private fun BacklogGameUi.toDisplayGame() = LibraryDisplayGame(
    appId = appId,
    name = name,
    iconUrl = iconUrl,
    headerUrl = headerUrl,
    heroCapsuleUrl = heroCapsuleUrl,
    playtimeForever = playtimeForever,
    completionistMinutes = completionistMinutes,
    hltbStatus = hltbStatus,
    fetchOp = fetchOp,
    achievementUnlocked = achievementUnlocked,
    achievementTotal = achievementTotal,
    xpContributed = xpContributed,
    isCurrentlyPlaying = isCurrentlyPlaying,
    isFamilyShared = isFamilyShared,
    recencyState = recencyState,
)

/** Emit one lazy item per row in list mode, or one lazy item per grid row in grid modes. */
@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.libraryGameItems(
    games: List<LibraryDisplayGame>,
    density: GameListDensity,
    selectedIds: Set<Long>,
    selectionMode: Boolean,
    onClick: (LibraryDisplayGame) -> Unit,
    onLongClick: (LibraryDisplayGame) -> Unit,
    onManageGoal: (LibraryDisplayGame) -> Unit,
    onCompletionTimes: (LibraryDisplayGame) -> Unit,
    onAddCollection: (LibraryDisplayGame) -> Unit,
) {
    if (!density.isGrid) {
        games.forEach { game ->
            item(key = libraryGameItemKey(listOf(game.appId), density, 0)) {
                LibraryGameRow(
                    game = game,
                    density = density,
                    selected = game.appId in selectedIds,
                    selectionMode = selectionMode,
                    onClick = { onClick(game) },
                    onLongClick = { onLongClick(game) },
                    onManageGoal = { onManageGoal(game) },
                    onAddCollection = { onAddCollection(game) },
                    onCompletionTimes = { onCompletionTimes(game) },
                )
            }
        }
        return
    }

    games.chunked(density.columns).forEachIndexed { rowIndex, row ->
        item(key = libraryGameItemKey(row.map { it.appId }, density, rowIndex)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { game ->
                    LibraryGameCell(
                        game = game,
                        density = density,
                        selected = game.appId in selectedIds,
                        selectionMode = selectionMode,
                        onClick = { onClick(game) },
                        onLongClick = { onLongClick(game) },
                        onManageGoal = { onManageGoal(game) },
                        onAddCollection = { onAddCollection(game) },
                        onCompletionTimes = { onCompletionTimes(game) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(density.columns - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The single full-detail renderer used by both Library sections. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryGameRow(
    game: LibraryDisplayGame,
    density: GameListDensity,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onManageGoal: () -> Unit,
    onAddCollection: () -> Unit = {},
    onCompletionTimes: () -> Unit = {},
) {
    GameCard(
        gameName = game.name,
        headerUrl = game.headerUrl,
        fallbackUrls = SteamIconMapper.coverUrls(game.appId),
        selected = selected,
        selectionMode = selectionMode,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        GameIconWithHltbBadge(
            iconUrl = game.iconUrl,
            status = game.hltbStatus,
            op = game.fetchOp,
            isCurrentlyPlaying = game.isCurrentlyPlaying,
            // The HLTB match badge is part of the completion picture rather than a score badge,
            // so it rides the same rung as the progress bar below the name.
            showHltbStatus = density.showsCompletionProgress,
            recencyState = game.recencyState,
            // The corner badges are voiced after the metrics (see TrailingStatusSemantics), so
            // TalkBack starts a row with its title rather than with "Added recently, …".
            modifier = Modifier.clearAndSetSemantics {},
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (game.isCurrentlyPlaying) {
                    MaterialTheme.colorScheme.playingIndicator
                } else {
                    Color.Unspecified
                },
                modifier = Modifier.semantics { contentDescription = game.name },
            )
            if (game.isCurrentlyPlaying) PlayingNowLabel(Modifier.padding(vertical = 2.dp))
            if (game.isFamilyShared) FamilySharedLabel()
            if (density.showsPlaytime) {
                PlaytimeLabel(game.playtimeForever, observed = game.isFamilyShared)
            }
            if (density.showsCompletionProgress) {
                CompletionProgress(
                    playtimeMinutes = game.playtimeForever,
                    completionistMinutes = game.completionistMinutes,
                )
            }
            if (density.showsAchievementCount || density.showsXpContribution) {
                GameBadges(
                    unlocked = game.achievementUnlocked,
                    total = game.achievementTotal,
                    xpContributed = game.xpContributed,
                    showAchievementCount = density.showsAchievementCount,
                    showXpContribution = density.showsXpContribution,
                )
            }
            TrailingStatusSemantics(
                hltbDescription = if (density.showsCompletionProgress) {
                    hltbStatusDescription(game.hltbStatus, game.fetchOp)
                } else {
                    null
                },
                recencyState = game.recencyState,
            )
        }
        RowTrailing(
            selected = selected,
            selectionMode = selectionMode,
            onManageGoal = onManageGoal,
            name = game.name,
            isFocus = game.isFocus,
            onCompletionTimes = onCompletionTimes,
            onAddCollection = onAddCollection,
        )
    }
}

private val TILE_BUTTON_INSET = 4.dp

/** Two 48dp tile buttons side by side, inset from both edges and not touching. */
private val TWO_BUTTON_TILE_WIDTH = 108.dp

/**
 * Grid cell renderer. The two grid densities share a deliberate tile shell and portrait Steam hero
 * capsule stage while changing only the amount of information in the body. A separate completion
 * times button opens the same per-game dialog the game menu does.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryGameCell(
    game: LibraryDisplayGame,
    density: GameListDensity,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onManageGoal: () -> Unit = {},
    onAddCollection: () -> Unit = {},
    onCompletionTimes: () -> Unit = {},
) {
    val compact = density == GameListDensity.COMPACT_GRID
    val tileShape = RoundedCornerShape(18.dp)
    val heroShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    val longClickLabel = if (selectionMode) {
        stringResource(R.string.library_toggle_game_selection, game.name)
    } else {
        stringResource(R.string.library_select_game, game.name)
    }
    val toggleSelectionLabel = stringResource(R.string.library_toggle_selection)
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        game.isCurrentlyPlaying -> MaterialTheme.colorScheme.playingIndicator
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    }
    Card(
        modifier = modifier
            .padding(vertical = 4.dp)
            // GRID is slightly taller than it was: its body gained the achievement-count line, and
            // the hero capsule holds the remaining weight — so the tile grows rather than the
            // artwork shrinking or the name truncating.
            .aspectRatio(if (compact) 0.62f else 0.56f)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
            )
            .semantics {
                this.selected = selected
                customActions = listOf(
                    CustomAccessibilityAction(toggleSelectionLabel) {
                        onLongClick()
                        true
                    },
                )
            },
        shape = tileShape,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (compact) 1.dp else 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(heroShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                // Two 48dp circles and their insets need this much; a narrower tile would stack one
                // on the other. Compose still gives the smaller buttons their minimum touch bounds.
                val buttonSize = if (maxWidth < TWO_BUTTON_TILE_WIDTH) 40.dp else 48.dp
                GameHeroCapsule(
                    heroCapsuleUrl = game.heroCapsuleUrl,
                    fallbackUrls = SteamIconMapper.coverUrls(game.appId, portrait = true),
                    modifier = Modifier.matchParentSize(),
                    shape = heroShape,
                )

                // The card's own selected state speaks for the check, so it stays silent here.
                if (selectionMode) {
                    TileSelectionIndicator(
                        selected = selected,
                        modifier = Modifier.align(Alignment.TopStart).clearAndSetSemantics {},
                    )
                }
                RecencyBadge(
                    state = game.recencyState,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clearAndSetSemantics {},
                )
                if (!selectionMode) {
                    LibraryGameMenu(game.name, game.isFocus, onManageGoal, onCompletionTimes,
                        onAddCollection,
                        modifier = Modifier.align(Alignment.BottomStart).padding(TILE_BUTTON_INSET)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), CircleShape),
                        buttonModifier = Modifier.size(buttonSize))
                    IconButton(
                        onClick = onCompletionTimes,
                        enabled = game.fetchOp != HltbFetchOp.IN_PROGRESS,
                        // Background before size, or it paints the 48dp minimum instead of the button.
                        modifier = Modifier.align(Alignment.BottomEnd).padding(TILE_BUTTON_INSET)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), CircleShape)
                            .size(buttonSize),
                    ) {
                        Icon(
                            TablerIcons.Clock,
                            contentDescription = stringResource(R.string.library_completion_times_for_game, game.name),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = 9.dp),
                horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                val titleStyle = if (compact) {
                    MaterialTheme.typography.labelLarge
                } else {
                    MaterialTheme.typography.titleSmall
                }
                // Two title lines are always reserved, so every hero in a grid row is the same
                // height. A playing game spends the second on "Playing now" instead.
                val titleLines = if (game.isCurrentlyPlaying) 1 else 2
                Text(
                    text = game.name,
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = if (game.isCurrentlyPlaying) {
                        MaterialTheme.colorScheme.playingIndicator
                    } else {
                        Color.Unspecified
                    },
                    textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                    // One line cut most real titles to "The Elder Scr…".
                    minLines = titleLines,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = game.name },
                )
                if (game.isCurrentlyPlaying) {
                    val lineHeight = with(LocalDensity.current) { titleStyle.lineHeight.toDp() }
                    Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = lineHeight),
                        contentAlignment = if (compact) Alignment.Center else Alignment.CenterStart,
                    ) {
                        PlayingNowLabel()
                    }
                }
                if (game.isFamilyShared) {
                    FamilySharedLabel(modifier = Modifier.padding(top = 4.dp))
                }
                if (density.showsPlaytime) {
                    PlaytimeLabel(
                        minutes = game.playtimeForever,
                        observed = game.isFamilyShared,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
                if (density.showsCompletionProgress) {
                    CompletionProgress(
                        playtimeMinutes = game.playtimeForever,
                        completionistMinutes = game.completionistMinutes,
                    )
                }
                if (density.showsAchievementCount) {
                    AchievementProgressBar(
                        unlocked = game.achievementUnlocked,
                        total = game.achievementTotal,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    AchievementProgressBadge(
                        unlocked = game.achievementUnlocked,
                        total = game.achievementTotal,
                        modifier = Modifier.padding(top = 2.dp),
                        showInlineTrack = false,
                    )
                }
                TrailingStatusSemantics(hltbDescription = null, recencyState = game.recencyState)
            }
        }
    }
}

@Composable
private fun TileSelectionIndicator(selected: Boolean, modifier: Modifier = Modifier) {
    val fill = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    }
    val description = stringResource(
        if (selected) R.string.library_selected else R.string.library_not_selected,
    )
    Box(
        modifier = modifier
            .padding(8.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = 2.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                shape = CircleShape,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = TablerIcons.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** A play icon plus the raw duration — "played" is implied by the row it sits in. */
@Composable
private fun PlaytimeLabel(
    minutes: Int,
    observed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val localizedMinutes = UiFormat.localizedMinutes(minutes)
    val description = if (observed) {
        stringResource(R.string.library_played_family_shared, localizedMinutes)
    } else {
        stringResource(R.string.library_played, localizedMinutes)
    }
    // Steam reports no lifetime playtime for a family-shared game, so what is shown for one is what
    // the app observed. The word travels with the number rather than living in a legend elsewhere:
    // a total presented as complete when it structurally cannot be is the one thing this must not do.
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = TablerIcons.PlayerPlay,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (observed) {
                stringResource(R.string.library_observed_playtime, localizedMinutes)
            } else {
                localizedMinutes
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                contentDescription = description
            },
        )
    }
}

/**
 * "Playing now" as a filled badge in the currently-playing green, like Steam's in-game marker:
 * the game Backlogium has observed running should be found at a glance, not read for. The words
 * carry the state without colour, and sitting on their own fill they keep their contrast over any
 * header art, which the green title alone does not.
 */
@Composable
private fun PlayingNowLabel(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.library_playing_now)
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelWidth = remember(label, style, density) {
        measurer.measure(label, style, maxLines = 1, softWrap = false).size.width
    }
    BoxWithConstraints(modifier) {
        // The words are the state and the glyph is decoration, so a narrow tile or large text drops
        // the glyph, then wraps, rather than cutting the words to "Playing n…".
        val showGlyph = labelWidth + with(density) { PLAYING_GLYPH_CHROME.roundToPx() } <=
            constraints.maxWidth
        Row(
            // Not a merge boundary of its own: the words belong to the row's single reading.
            modifier = Modifier
                // Half the one-line height: a pill on one line, a rounded block on two.
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.playingIndicator)
                .padding(horizontal = if (showGlyph) 6.dp else 3.dp, vertical = 1.dp)
                .clearAndSetSemantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showGlyph) {
                Icon(
                    imageVector = TablerIcons.PlayerPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPlayingIndicator,
                    modifier = Modifier.size(10.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                style = style,
                color = MaterialTheme.colorScheme.onPlayingIndicator,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The play glyph, its gap and the badge's side padding. */
private val PLAYING_GLYPH_CHROME = 25.dp

/**
 * Voices the corner badges (HowLongToBeat status, recency) after a game's metrics. Their glyphs
 * sit before the title in layout order, which made TalkBack open each row with them. Draws nothing.
 */
@Composable
private fun TrailingStatusSemantics(hltbDescription: String?, recencyState: GameRecencyState?) {
    val recency = recencyState?.let { stringResource(it.accessibilityLabelRes) }
    val description = listOfNotNull(hltbDescription, recency)
        .joinToString(", ")
    if (description.isEmpty()) return
    Box(Modifier.semantics { contentDescription = description })
}

/**
 * The row's source marking. Text, not a colour or a bare dot: the Library must make the
 * distinction perceptible without depending on colour alone, and a shared game is a normal game
 * in every other respect — so this stays a quiet label rather than a competing badge.
 */
@Composable
private fun FamilySharedLabel(modifier: Modifier = Modifier) {
    val accessibilityLabel = stringResource(R.string.library_played_through_family_shared)
    Text(
        text = stringResource(R.string.library_family_sharing),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics {
            contentDescription = accessibilityLabel
        },
    )
}

/**
 * The shared row shell. Material 3's `Card(onClick = …)` has no long-press, so the card is
 * non-clickable and carries [combinedClickable] instead — long-press enters selection mode while
 * tap keeps its existing meaning.
 *
 * A completed game is marked by its gold trophy "100%" pill only. The row used to also take a
 * gold outline, which read as loud rather than celebratory once several completed games sat next
 * to each other in the list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameCard(
    gameName: String,
    headerUrl: String,
    fallbackUrls: List<String> = emptyList(),
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val longClickLabel = if (selectionMode) {
        stringResource(R.string.library_toggle_game_selection, gameName)
    } else {
        stringResource(R.string.library_select_game, gameName)
    }
    val toggleSelectionLabel = stringResource(R.string.library_toggle_selection)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = longClickLabel,
            )
            .semantics {
                this.selected = selected
                customActions = listOf(
                    CustomAccessibilityAction(toggleSelectionLabel) {
                        onLongClick()
                        true
                    },
                )
            },
        border = selectionBorder(selected),
        colors = if (selected) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            GameHeaderBackdrop(
                headerUrl = headerUrl,
                fallbackUrls = fallbackUrls,
                // Art dims while selected, or it would cover the selected fill.
                modifier = Modifier.matchParentSize()
                    .alpha(if (selected) SELECTED_ART_ALPHA else 1f),
            )
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                content()
            }
        }
    }
}

private const val SELECTED_ART_ALPHA = 0.35f

/** While selecting, the 3-dot menu gives way to the row's selected state. */
@Composable
private fun RowTrailing(selected: Boolean, selectionMode: Boolean, onManageGoal: () -> Unit,
    name: String, isFocus: Boolean, onCompletionTimes: () -> Unit, onAddCollection: () -> Unit) {
    if (selectionMode) {
        val description = stringResource(
            if (selected) R.string.library_selected else R.string.library_not_selected,
        )
        // The menu's footprint, so entering selection doesn't reflow the row.
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Checkbox(
                checked = selected,
                onCheckedChange = null,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
        return
    }
    LibraryGameMenu(name, isFocus, onManageGoal, onCompletionTimes, onAddCollection)
}

/**
 * Progress toward the HowLongToBeat Completionist length, for **any** game that has one — the
 * batch refresh fetches a length for the whole library, so this is not a tracked-games privilege.
 * A game with no length yet renders nothing at all: no bar, no placeholder.
 */
@Composable
private fun CompletionProgress(playtimeMinutes: Int, completionistMinutes: Int?) {
    val completionist = completionistMinutes ?: return
    val overrun = isPastCompletion(playtimeMinutes, completionist)
    Spacer(Modifier.height(6.dp))
    CompletionBar(playtimeMinutes, completionist, decorative = true)
    Spacer(Modifier.height(2.dp))
    val percent = (playtimeMinutes.toLong() * 100 / completionist).toInt()
    val completionText = UiFormat.localizedMinutes(completionist)
    val playtimeText = UiFormat.localizedMinutes(playtimeMinutes)
    val fullDescription = if (overrun) {
        stringResource(R.string.library_completion_overrun, completionText, percent)
    } else {
        stringResource(R.string.library_completion_progress, playtimeText, completionText)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = fullDescription },
    ) {
        if (overrun) {
            Icon(
                imageVector = TablerIcons.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.overrunExcess,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = stringResource(R.string.library_percent_value, percent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Compact, live HLTB state for a game: in-flight, failed, or the persisted match status. */
@Composable
private fun HltbStatusLabel(
    status: HltbMatchState,
    op: HltbFetchOp?,
    modifier: Modifier = Modifier,
) {
    when {
        op == HltbFetchOp.IN_PROGRESS -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.5.dp,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.library_hltb_lookup_in_progress),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        op == HltbFetchOp.FAILED -> Text(
            text = stringResource(R.string.library_hltb_lookup_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = modifier,
        )

        status == HltbMatchState.NOT_COVERED -> Text(
            text = stringResource(R.string.library_hltb_not_covered_status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )

        status == HltbMatchState.RESOLVED -> Text(
            text = stringResource(R.string.library_hltb_matched_status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier,
        )

        status == HltbMatchState.NEEDS_REVIEW -> Text(
            text = stringResource(R.string.library_hltb_needs_review_status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = modifier,
        )

        status == HltbMatchState.UNMATCHED -> Text(
            text = stringResource(R.string.library_hltb_no_match_status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )

        else -> error("Unreachable HLTB state")
    }
}

/** The sentence a HowLongToBeat badge stands for, as TalkBack should hear it. */
@Composable
private fun hltbStatusDescription(status: HltbMatchState, op: HltbFetchOp?): String = stringResource(
    when {
        op == HltbFetchOp.IN_PROGRESS -> R.string.library_hltb_lookup_in_progress
        op == HltbFetchOp.FAILED -> R.string.library_hltb_lookup_failed
        status == HltbMatchState.NOT_COVERED -> R.string.library_hltb_not_covered_status
        status == HltbMatchState.RESOLVED -> R.string.library_hltb_matched_status
        status == HltbMatchState.NEEDS_REVIEW -> R.string.library_hltb_needs_review_accessibility
        status == HltbMatchState.UNMATCHED -> R.string.library_hltb_no_match_status
        else -> error("Unreachable HLTB state")
    },
)

/**
 * Each stored HowLongToBeat outcome has its own glyph shape from [HltbGlyphs] (clock, question,
 * dashed circle, cross, alert), so the states differ by more than tint. Row real estate is scarce, so the full sentence from
 * [HltbStatusLabel] also lives in the icon's content description and the completion-times dialog.
 */
@Composable
private fun HltbIndicator(
    status: HltbMatchState,
    op: HltbFetchOp?,
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
) {
    if (op == HltbFetchOp.IN_PROGRESS) {
        val description = stringResource(R.string.library_hltb_lookup_in_progress)
        CircularProgressIndicator(
            modifier = modifier
                .size(size)
                .semantics { contentDescription = description },
            strokeWidth = 1.5.dp,
        )
        return
    }
    val greyedOut = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val (icon, tint) = when {
        op == HltbFetchOp.FAILED -> HltbGlyphs.Failed to MaterialTheme.colorScheme.error
        status == HltbMatchState.NOT_COVERED -> HltbGlyphs.NotCovered to greyedOut
        status == HltbMatchState.RESOLVED -> HltbGlyphs.Matched to MaterialTheme.colorScheme.primary
        status == HltbMatchState.NEEDS_REVIEW -> HltbGlyphs.NeedsReview to MaterialTheme.colorScheme.tertiary
        status == HltbMatchState.UNMATCHED -> HltbGlyphs.NoMatch to greyedOut
        else -> error("Unreachable HLTB state")
    }
    val description = hltbStatusDescription(status, op)
    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * The row's leading game icon with a small HLTB status badge pinned to its corner — a persistent
 * per-game marker that doesn't compete with the title or badge line for width, since the old
 * inline text label squeezed the "100% COMPLETED" pill down to a truncated "100% C".
 *
 * A "currently playing" dot pins to the opposite (top-end) corner when Steam's live presence
 * reports this exact game as running — the bottom-end corner is already the HLTB badge's spot.
 */
@Composable
private fun GameIconWithHltbBadge(
    iconUrl: String,
    status: HltbMatchState,
    op: HltbFetchOp?,
    isCurrentlyPlaying: Boolean,
    iconSize: Dp = 40.dp,
    showHltbStatus: Boolean = true,
    recencyState: GameRecencyState? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        GameIcon(iconUrl, iconSize = iconSize)
        RecencyBadge(
            state = recencyState,
            size = 16.dp,
            modifier = Modifier.align(Alignment.TopStart),
        )
        if (showHltbStatus) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                HltbIndicator(status = status, op = op, size = 10.dp)
            }
        }
        if (isCurrentlyPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.playingIndicator),
                )
            }
        }
    }
}

/** The only row outline left: the selection one. */
@Composable
private fun selectionBorder(selected: Boolean): BorderStroke? =
    if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null

/** Keep the trophy fraction and contributed XP on the same line. */
@Composable
private fun GameBadges(
    unlocked: Int?,
    total: Int?,
    xpContributed: Long,
    showAchievementCount: Boolean = true,
    showXpContribution: Boolean = true,
) {
    if (showAchievementCount) {
        AchievementProgressBar(unlocked, total, modifier = Modifier.padding(top = 6.dp))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (showAchievementCount) {
            AchievementProgressBadge(
                unlocked = unlocked,
                total = total,
                modifier = Modifier.weight(1f, fill = false),
                showInlineTrack = false,
            )
        }
        if (showXpContribution) {
            XpContributionLabel(xpContributed)
        }
    }
}

/**
 * XP this game contributed to the player's total — tapered playtime XP over tracked (and
 * imported) minutes plus its achievements' rarity XP, so every row's badge adds up to the
 * player's real total.
 *
 * Deliberately *not* proportional to the "120h played" text above it: lifetime Steam playtime
 * includes pre-install hours that only earn XP if the player imported their history, and playtime
 * XP tapers toward zero past a game's completion length. `0 XP` on a long-owned game is correct.
 *
 * Shown as a bolt icon plus the bare number to keep the badge line to one row; the full
 * "N XP contributed" wording lives in the accessibility label, where length costs nothing.
 */
@Composable
private fun XpContributionLabel(xpContributed: Long) {
    val description = stringResource(R.string.library_xp_contributed, xpContributed)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
        },
    ) {
        Icon(
            imageVector = TablerIcons.Bolt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = stringResource(R.string.library_xp_value, xpContributed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Confirm adding a game to Focus or removing it. No target is typed. */
@Composable
private fun FocusDialog(
    target: GoalDialogTarget,
    onDismiss: () -> Unit,
    onTag: () -> Unit,
    onUntag: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (target.isGoal) R.string.library_remove_from_focus else R.string.library_add_to_focus,
                ),
            )
        },
        text = {
            Text(
                text = if (target.isGoal) {
                    stringResource(R.string.library_remove_from_focus_confirm, target.name)
                } else {
                    stringResource(R.string.library_add_to_focus_confirm, target.name)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            if (target.isGoal) {
                TextButton(onClick = onUntag) { Text(stringResource(R.string.library_remove)) }
            } else {
                TextButton(onClick = onTag) { Text(stringResource(R.string.library_add)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) }
        },
    )
}

/**
 * This game's HowLongToBeat state, with a fresh single-game lookup and, where there is a match
 * to choose or change, the way to do that. It never touches Focus.
 */
@Composable
private fun CompletionTimesDialog(
    gameName: String,
    hltbStatus: HltbMatchState,
    fetchOp: HltbFetchOp?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onChooseMatch: () -> Unit,
    onChangeMatch: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_completion_times)) },
        text = {
            Column {
                Text(gameName, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                HltbStatusLabel(status = hltbStatus, op = fetchOp)
                when (hltbStatus) {
                    HltbMatchState.NEEDS_REVIEW, HltbMatchState.UNMATCHED -> TextButton(
                        onClick = onChooseMatch,
                        enabled = fetchOp != HltbFetchOp.IN_PROGRESS,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) {
                        Text(stringResource(R.string.library_choose_match))
                    }

                    HltbMatchState.RESOLVED -> TextButton(
                        onClick = onChangeMatch,
                        enabled = fetchOp != HltbFetchOp.IN_PROGRESS,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) {
                        Text(stringResource(R.string.library_change_match))
                    }

                    else -> Unit
                }
                TextButton(
                    onClick = onRefresh,
                    enabled = fetchOp != HltbFetchOp.IN_PROGRESS,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Text(stringResource(R.string.library_refresh_hltb))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_done)) }
        },
    )
}

package com.example.backlogium.ui.library

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.data.repo.WishlistAvailability

internal data class LibraryScrollItem(val key: String, val gameIds: List<Long> = emptyList())

internal fun libraryGameItemKey(ids: List<Long>, density: GameListDensity, row: Int): String =
    if (density.isGrid) "library-grid-row-$row-${ids.first()}" else "library-game-${ids.first()}"

/** Mirrors the Your games lazy sections, including optional rows above the games. */
internal fun libraryScrollItems(
    state: LibraryUiState,
    wishlist: WishlistUiState = WishlistUiState(),
): List<LibraryScrollItem> =
    buildList {
        add(LibraryScrollItem("library-controls"))
        if (crossTabMatchCount(LibraryTab.YOUR_GAMES, state, wishlist) > 0) add(LibraryScrollItem("library-cross-tab"))
        if (!state.libraryEmpty) {
            if (state.matchCenterCount > 0) add(LibraryScrollItem("library-attention"))
            if (state.refreshing) add(LibraryScrollItem("library-lookup"))
        }
        if (state.libraryEmpty) add(LibraryScrollItem("library-empty"))
        else {
            fun games(section: String, ids: List<Long>) {
                if (ids.isEmpty()) return
                add(LibraryScrollItem(section))
                ids.chunked(state.density.columns).forEachIndexed { row, group ->
                    add(LibraryScrollItem(libraryGameItemKey(group, state.density, row), group))
                }
            }
            games("library-focus", state.goalGames.map { it.appId })
            games("library-backlog", state.backlog.map { it.appId })
            if (state.noMatches) add(LibraryScrollItem("library-no-matches"))
        }
    }

/** Mirrors the Wishlist tab's lazy rows; [wishlist] is the unsearched state. */
internal fun wishlistScrollItems(state: LibraryUiState, wishlist: WishlistUiState): List<LibraryScrollItem> =
    buildList {
        add(LibraryScrollItem("library-controls"))
        if (!wishlist.configured) return@buildList
        if (crossTabMatchCount(LibraryTab.WISHLIST, state, wishlist) > 0) add(LibraryScrollItem("library-cross-tab"))
        val visibleWishlist = wishlistForLibrary(state, wishlist)
        val searching = state.query.isNotBlank()
        add(LibraryScrollItem("wishlist-header"))
        if (visibleWishlist.staleNotice || (searching &&
                visibleWishlist.entries.isNotEmpty() &&
                visibleWishlist.availability == WishlistAvailability.UNKNOWN)) {
            add(LibraryScrollItem("wishlist-notice"))
        }
        if (visibleWishlist.entries.isEmpty()) add(LibraryScrollItem("wishlist-empty"))
        else wishlistRows(visibleWishlist, state.density, searching).forEach { row ->
            add(when (row) {
                is WishlistRow.GroupHeading -> LibraryScrollItem(row.key)
                is WishlistRow.Games -> LibraryScrollItem(row.key, row.entries.map { it.appId })
            })
        }
    }

internal fun libraryTabScrollItems(
    tab: LibraryTab,
    state: LibraryUiState,
    wishlist: WishlistUiState,
): List<LibraryScrollItem> = when (tab) {
    LibraryTab.YOUR_GAMES -> libraryScrollItems(state, wishlist)
    LibraryTab.WISHLIST -> wishlistScrollItems(state, wishlist)
}

internal fun resolveLibraryScroll(
    anchor: LibraryScrollAnchor?,
    items: List<LibraryScrollItem>,
    density: GameListDensity = anchor?.density ?: GameListDensity.LIST,
): Pair<Int, Int> {
    if (anchor == null || items.isEmpty()) return 0 to 0
    val matched = if (anchor.gameId != null) items.indexOfFirst { anchor.gameId in it.gameIds }
    else items.indexOfFirst { it.key == anchor.itemKey }
    // A pixel offset from a differently sized row could scroll past the game we just located.
    val offset = if (anchor.density == density) anchor.offset.coerceAtLeast(0) else 0
    return (if (matched >= 0) matched else anchor.index.coerceIn(items.indices)) to offset
}

/**
 * A saved row that is not present yet must not be replaced by its old index. Owned rows wait for
 * the library to load; wishlist rows also wait for WishlistViewModel's first combined state.
 */
internal fun shouldDeferLibraryScrollRestore(
    anchor: LibraryScrollAnchor?,
    tab: LibraryTab,
    state: LibraryUiState,
    wishlist: WishlistUiState,
): Boolean = anchor != null && (state.loading || (tab == LibraryTab.WISHLIST && !wishlist.configured))

@Composable
internal fun rememberLibraryScrollState(
    visit: LibraryVisitState,
    generation: Long,
    state: LibraryUiState,
    tab: LibraryTab = LibraryTab.YOUR_GAMES,
    wishlist: WishlistUiState = WishlistUiState(),
): LazyListState {
    val items = remember(state, wishlist, tab) { libraryTabScrollItems(tab, state, wishlist) }
    val deferRestore = shouldDeferLibraryScrollRestore(visit.scrollAnchor(tab), tab, state, wishlist)
    // No rememberSaveable: a newly launched process must never resurrect navigation's saved scroll.
    val listState = remember(visit, generation, state.density, tab) {
        if (deferRestore) LazyListState()
        else {
            val (index, offset) = resolveLibraryScroll(visit.scrollAnchor(tab), items, state.density)
            LazyListState(index, offset)
        }
    }
    val restorationComplete = remember(visit, generation, state.density, tab) {
        mutableStateOf(!deferRestore)
    }
    val currentItems = rememberUpdatedState(items)
    val currentDensity = rememberUpdatedState(state.density)
    val deferredCapture = rememberUpdatedState(deferRestore)
    fun capture() {
        if (deferredCapture.value || !restorationComplete.value) return
        if (listState.layoutInfo.totalItemsCount == 0) return
        val index = listState.firstVisibleItemIndex
        val item = currentItems.value.getOrNull(index) ?: return
        visit.captureScroll(LibraryScrollAnchor(
            gameId = item.gameIds.firstOrNull(), itemKey = item.key,
            index = index, offset = listState.firstVisibleItemScrollOffset,
            density = currentDensity.value,
        ), generation, tab)
    }
    LaunchedEffect(listState, items, generation, deferRestore) {
        if (deferRestore) {
            restorationComplete.value = false
            return@LaunchedEffect
        }
        if (!restorationComplete.value) {
            val (index, offset) = resolveLibraryScroll(visit.scrollAnchor(tab), items, state.density)
            listState.scrollToItem(index, offset)
            restorationComplete.value = true
        }
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { capture() }
    }
    DisposableEffect(listState, items, generation, deferRestore) {
        onDispose { capture() }
    }
    return listState
}

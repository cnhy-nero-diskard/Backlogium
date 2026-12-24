package com.example.backlogium.ui.library

import com.example.backlogium.ui.search.gameSearchMatchTier
import com.example.backlogium.ui.search.GameSearchMatchTier
import java.util.Locale

/** Search the cache only; changing a query never shows or refreshes the Wishlist tab. */
internal fun wishlistForLibrary(library: LibraryUiState, wishlist: WishlistUiState): WishlistUiState {
    val query = library.filters.query.trim()
    if (query.isEmpty()) return wishlist
    val ownedIds = buildSet {
        library.allGames.forEach { add(it.appId) }
        library.goalGames.forEach { add(it.appId) }
        library.backlog.forEach { add(it.appId) }
    }
    val matches = wishlist.entries
        .distinctBy { it.appId }
        .filterNot { it.appId in ownedIds }
        .mapNotNull { entry ->
            gameSearchMatchTier(query, entry.name, emptyList())?.let { entry to it }
        }
        .sortedWith(compareBy<Pair<WishlistEntryUi, GameSearchMatchTier>> {
            it.second.ordinal
        }.thenBy { it.first.name.lowercase(Locale.ROOT) }.thenBy { it.first.appId })
        .map { it.first }
    return wishlist.copy(entries = matches)
}

/** Owned-only predicates say nothing about wanted games, so no wishlist title can satisfy them. */
internal val LibraryFilters.restrictsToOwnedGames: Boolean
    get() = selectedGenreIds.isNotEmpty() || tagFilters.isNotEmpty() ||
        notCoveredOnly || familySharedOnly || readyToPlayOnly

/**
 * How many results the *other* tab holds for the active query, for the link that switches to it.
 * Your games counts cached wishlist-only titles (owned overlap already removed); Wishlist counts
 * the owned and Family Shared games the query and the visit's owned filters leave visible.
 * Zero hides the link, including when the wishlist has no source or no cache to search.
 */
internal fun crossTabMatchCount(tab: LibraryTab, library: LibraryUiState, wishlist: WishlistUiState): Int {
    if (library.filters.query.isBlank() || !wishlist.configured) return 0
    return when (tab) {
        LibraryTab.YOUR_GAMES ->
            if (library.filters.restrictsToOwnedGames) 0
            else wishlistForLibrary(library, wishlist).entries.size
        LibraryTab.WISHLIST -> library.goalGames.size + library.backlog.size
    }
}

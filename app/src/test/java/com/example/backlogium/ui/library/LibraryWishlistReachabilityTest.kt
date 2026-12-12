package com.example.backlogium.ui.library

import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.domain.GameListDensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wishlist is a peer tab: reachable even when the owned library has no rows, and never a
 * section of Your games, so Focus leads that tab whatever the wishlist holds.
 */
class LibraryWishlistReachabilityTest {
    private val wishlist = WishlistUiState(
        configured = true,
        entries = listOf(
            WishlistEntryUi(
                appId = 292030,
                name = "The Witcher 3",
                artworkUrl = "https://cdn/292030.jpg",
                price = WishlistPriceUi.NeverObserved,
                storeUrl = "https://store.steampowered.com/app/292030",
            ),
        ),
        availability = WishlistAvailability.AVAILABLE,
    )

    @Test
    fun yourGamesLeadsWithFocusAndCarriesNoWishlistRowsInAnyDensity() {
        for (density in GameListDensity.entries) {
            val library = LibraryUiState(
                loading = false,
                libraryEmpty = false,
                density = density,
                goalGames = listOf(GoalGameUi(1, "Focus game", "", playtimeForever = 0)),
                backlog = listOf(BacklogGameUi(2, "Owned game", "", playtimeForever = 0)),
            )
            val rows = libraryScrollItems(library).map { it.key }
            assertEquals(listOf("library-controls", "library-focus"), rows.take(2))
            assertTrue(rows.none { it.startsWith("wishlist-") })
        }
    }

    @Test
    fun emptyOwnedLibrary_withConfiguredWishlist_keepsWishlistTabReachable() {
        val library = LibraryUiState(libraryEmpty = true)

        assertFalse(shouldShowFullScreenLibraryEmptyState(library, wishlist))
        assertTrue(wishlistScrollItems(library, wishlist).any { 292030L in it.gameIds })
        assertTrue(libraryScrollItems(library).any { it.key == "library-empty" })
    }

    @Test
    fun emptyOwnedLibrary_withoutConfiguredWishlist_keepsExistingFullScreenState() {
        val library = LibraryUiState(libraryEmpty = true)
        val unconfigured = WishlistUiState(configured = false)

        assertTrue(shouldShowFullScreenLibraryEmptyState(library, unconfigured))
        assertEquals(listOf("library-controls"), wishlistScrollItems(library, unconfigured).map { it.key })
    }

    @Test
    fun emptyOwnedLibrary_withRetainedFilter_keepsFilterRecoveryControlsReachable() {
        val library = LibraryUiState(
            libraryEmpty = true,
            filters = LibraryFilters(familySharedOnly = true),
        )

        assertFalse(shouldShowFullScreenLibraryEmptyState(library, WishlistUiState(configured = false)))
    }

    @Test
    fun wishlistRestoreWaitsForWishlistStateButOwnedRestoreDoesNot() {
        val anchor = LibraryScrollAnchor(itemKey = "wishlist-292030")
        val loaded = LibraryUiState(loading = false)
        assertTrue(shouldDeferLibraryScrollRestore(anchor, LibraryTab.WISHLIST, loaded, WishlistUiState()))
        assertFalse(shouldDeferLibraryScrollRestore(anchor, LibraryTab.WISHLIST, loaded, wishlist))
        assertFalse(shouldDeferLibraryScrollRestore(anchor, LibraryTab.YOUR_GAMES, loaded, WishlistUiState()))
        assertTrue(shouldDeferLibraryScrollRestore(anchor, LibraryTab.YOUR_GAMES, LibraryUiState(loading = true), wishlist))
    }
}

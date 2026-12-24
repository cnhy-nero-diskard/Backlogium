package com.example.backlogium.ui.library

import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.ui.screenshot.screenshotBundleWishlistState
import org.junit.Assert.*
import org.junit.Test

class LibraryWishlistSearchTest {
    private fun entry(id: Long, name: String) = WishlistEntryUi(
        id, name, "", WishlistPriceUi.Retained("$5", null, 0, 1_000), "https://store.steampowered.com/app/$id",
    )
    private val wishlist = WishlistUiState(
        configured = true,
        entries = listOf(entry(1, "Portal"), entry(2, "Portal 2"), entry(3, "A Portal Story"), entry(4, "Hades")),
        availability = WishlistAvailability.AVAILABLE,
    )

    @Test fun titleMatchesUseTrimmedCaseInsensitiveRelevance() {
        val library = LibraryUiState(filters = LibraryFilters(query = "  pOrTaL  "))
        val result = wishlistForLibrary(library, wishlist)
        assertEquals(listOf(1L, 2L, 3L), result.entries.map { it.appId })
    }

    @Test fun ownedAndSharedIdsWinAndCacheDuplicatesAreRemoved() {
        val library = LibraryUiState(
            filters = LibraryFilters(query = "portal"),
            allGames = listOf(LibraryBatchGame(1, "Portal", HltbMatchState.NOT_COVERED)),
            backlog = listOf(BacklogGameUi(2, "Portal 2", "", playtimeForever = 0, isFamilyShared = true)),
        )
        val result = wishlistForLibrary(library, wishlist.copy(entries = wishlist.entries + entry(3, "A Portal Story")))
        assertEquals(listOf(3L), result.entries.map { it.appId })
        assertEquals(listOf(2L), library.backlog.map { it.appId })
    }

    @Test fun bundlesFollowTheirGameWithoutChangingSearchRelevance() {
        val bundle = screenshotBundleWishlistState(expanded = true).entries.first().bundles
        val tail = wishlist.entries[2].copy(bundles = bundle)
        val cache = wishlist.copy(entries = listOf(tail) + wishlist.entries.take(2), expandedBundleAppId = tail.appId)
        val results = wishlistForLibrary(LibraryUiState(filters = LibraryFilters(query = "portal")), cache)
        assertEquals(listOf(1L, 2L, tail.appId), results.entries.map { it.appId })
        assertEquals(tail.appId, results.expandedBundleAppId)
        assertSame(bundle, results.entries.last().bundles)
    }

    @Test fun ownedOnlyFiltersRetainedInTheVisitDoNotNarrowTheWishlistTab() {
        for (filters in listOf(
            LibraryFilters("portal", setOf("puzzle")),
            LibraryFilters("portal", notCoveredOnly = true),
            LibraryFilters("portal", familySharedOnly = true),
        )) {
            for (empty in listOf(false, true)) {
                val library = LibraryUiState(filters = filters, libraryEmpty = empty)
                assertEquals(listOf(1L, 2L, 3L), wishlistForLibrary(library, wishlist).entries.map { it.appId })
            }
        }
    }

    @Test fun failedReadsKeepMatchingEntriesAvailabilityAndRetainedPrices() {
        for (availability in listOf(WishlistAvailability.NOT_READABLE, WishlistAvailability.UNREACHABLE)) {
            val result = wishlistForLibrary(
                LibraryUiState(filters = LibraryFilters("portal")), wishlist.copy(availability = availability),
            )
            assertEquals(3, result.entries.size)
            assertEquals(availability, result.availability)
            assertTrue(result.staleNotice)
            assertSame(wishlist.entries.first().price, result.entries.first().price)
        }
    }

    @Test fun missingOrNonmatchingCacheAfterFailureNeverClaimsConfirmedEmpty() {
        for (availability in listOf(WishlistAvailability.NOT_READABLE, WishlistAvailability.UNREACHABLE, WishlistAvailability.UNKNOWN)) {
            for (entries in listOf(emptyList(), wishlist.entries)) {
                val result = wishlistForLibrary(
                    LibraryUiState(filters = LibraryFilters("missing")),
                    wishlist.copy(entries = entries, availability = availability),
                )
                assertTrue(result.entries.isEmpty())
                assertFalse(result.isEmpty)
                assertEquals(availability, result.availability)
            }
        }
    }

    @Test fun blankQueryRetainsOrdinaryWishlistState() {
        assertSame(wishlist, wishlistForLibrary(LibraryUiState(filters = LibraryFilters("  ")), wishlist))
    }

    @Test fun searchedWishlistRowsParticipateInScrollAnchorsInEveryDensity() {
        for (density in com.example.backlogium.domain.GameListDensity.entries) {
            val library = LibraryUiState(
                loading = false, libraryEmpty = false, filters = LibraryFilters("portal"), density = density,
            )
            val rows = wishlistScrollItems(library, wishlist)
            assertTrue(rows.any { it.key == "wishlist-header" })
            assertTrue(libraryScrollItems(library).none { it.key.startsWith("wishlist-") })
            assertEquals(listOf(1L, 2L, 3L), rows.filter { it.key.startsWith("wishlist-") }.flatMap { it.gameIds })
        }
    }

    @Test fun crossTabCountsUseOverlapSuppressionAndOwnedOnlyFilters() {
        val library = LibraryUiState(
            filters = LibraryFilters(query = "portal"),
            backlog = listOf(BacklogGameUi(1, "Portal", "", playtimeForever = 0)),
        )
        // Portal is owned, so only Portal 2 and A Portal Story count as wishlist matches.
        assertEquals(2, crossTabMatchCount(LibraryTab.YOUR_GAMES, library, wishlist))
        assertEquals(1, crossTabMatchCount(LibraryTab.WISHLIST, library, wishlist))
        assertTrue(libraryScrollItems(library, wishlist).any { it.key == "library-cross-tab" })
        assertTrue(wishlistScrollItems(library, wishlist).any { it.key == "library-cross-tab" })

        for (filters in listOf(
            LibraryFilters("portal", setOf("puzzle")),
            LibraryFilters("portal", notCoveredOnly = true),
            LibraryFilters("portal", familySharedOnly = true),
            LibraryFilters("portal", readyToPlayPairingId = "desk"),
            LibraryFilters("portal").toggleTag("1742", "Story Rich", excluded = false),
            LibraryFilters("portal").toggleTag("1742", "Story Rich", excluded = true),
        )) {
            assertEquals(0, crossTabMatchCount(LibraryTab.YOUR_GAMES, library.copy(filters = filters), wishlist))
        }
    }

    @Test fun noQueryOrNoSourceShowsNoCrossTabLink() {
        val library = LibraryUiState(backlog = listOf(BacklogGameUi(1, "Portal", "", playtimeForever = 0)))
        assertEquals(0, crossTabMatchCount(LibraryTab.YOUR_GAMES, library, wishlist))
        assertEquals(0, crossTabMatchCount(LibraryTab.WISHLIST, library, wishlist))
        val searching = library.copy(filters = LibraryFilters("portal"))
        assertEquals(0, crossTabMatchCount(LibraryTab.YOUR_GAMES, searching, WishlistUiState()))
        assertEquals(0, crossTabMatchCount(LibraryTab.YOUR_GAMES, searching.copy(filters = LibraryFilters("hades")), wishlist.copy(entries = emptyList())))
        assertTrue(libraryScrollItems(library, wishlist).none { it.key == "library-cross-tab" })
    }
}

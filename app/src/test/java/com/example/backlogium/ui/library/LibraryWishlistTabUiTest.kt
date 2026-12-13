package com.example.backlogium.ui.library

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class LibraryWishlistTabUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val library = mutableStateOf(
        LibraryUiState(
            loading = false,
            configured = true,
            libraryEmpty = false,
            goalGames = listOf(GoalGameUi(1, "Focus pick", "", playtimeForever = 30)),
            backlog = (2L..40L).map { BacklogGameUi(it, "Owned $it", "", playtimeForever = 0) },
        ),
    )
    private val wishlist = mutableStateOf(
        WishlistUiState(
            configured = true,
            entries = (100L..140L).map {
                WishlistEntryUi(it, "Wanted $it", "", WishlistPriceUi.NeverObserved, "https://store/$it")
            },
            availability = WishlistAvailability.AVAILABLE,
        ),
    )
    private val visit = LibraryVisitState()
    private var shown = 0
    private val reviews = mutableListOf<Long?>()

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun show() {
        compose.setContent {
            BacklogiumTheme {
                LibraryContent(
                    state = library.value,
                    wishlistState = wishlist.value,
                    visit = visit,
                    actions = LibraryContentActions(
                        onOpenReview = { reviews.add(it) },
                        onConsumeBatchSummary = { runId ->
                            if (library.value.batchSummary?.runId == runId) {
                                library.value = library.value.copy(batchSummary = null)
                            }
                        },
                        onWishlistShown = { shown++ },
                        onClearSelection = {
                            library.value = library.value.copy(selectionMode = false, selection = emptySet())
                        },
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun batchReviewRemainsActionableUntilAcknowledged() {
        show()
        for (stopped in listOf(false, true)) {
            val summary = HltbBatchSummary(1, if (stopped) 2 else 1, 0, 1, 0, 0, stopped)
            compose.runOnIdle { library.value = library.value.copy(batchSummary = summary) }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithText("Review").assertIsDisplayed().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Review").assertDoesNotExist()
            assertEquals(null, library.value.batchSummary)
            assertEquals(listOf<Long?>(null), reviews)
            reviews.clear()
        }
    }

    @Test fun tabsAppearOnlyWithAWishlistSourceAndExposeSelectedState() {
        show()
        tab("Your games").assertIsSelected()
        tab("Wishlist").assertIsNotSelected()
        compose.onNodeWithText("Focus pick").assertIsDisplayed()
        compose.onNodeWithText("Wanted 100").assertDoesNotExist()

        tab("Wishlist").performClick()
        tab("Wishlist").assertIsSelected()
        compose.onNodeWithText("Wanted 100").assertIsDisplayed()
        compose.onNodeWithText("Focus pick").assertDoesNotExist()
        assertEquals(1, shown)

        compose.runOnIdle { wishlist.value = WishlistUiState(configured = false) }
        tab("Wishlist").assertDoesNotExist()
        tab("Your games").assertDoesNotExist()
        compose.onNodeWithText("Focus pick").assertIsDisplayed()
    }

    @Test fun ownedOnlyControlsStayOnYourGamesAndTheirFiltersSurviveTheTrip() {
        library.value = library.value.copy(filters = LibraryFilters(familySharedOnly = true))
        show()
        compose.onNodeWithContentDescription("Library tools").assertIsDisplayed()

        tab("Wishlist").performClick()
        compose.onNodeWithContentDescription("Library tools").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filters (1)").assertDoesNotExist()
        compose.onNodeWithText("Family Shared").assertDoesNotExist()
        compose.onNodeWithText("Wanted 100").assertIsDisplayed()

        tab("Your games").performClick()
        compose.onNodeWithContentDescription("Filters (1)").assertIsDisplayed()
        assertTrue(library.value.filters.familySharedOnly)
    }

    @Test fun selectionReplacesTheTabsAndBackLeavesSelectionFirst() {
        library.value = library.value.copy(
            filters = LibraryFilters("Wanted 12"),
            goalGames = emptyList(),
            backlog = listOf(BacklogGameUi(2, "Wanted 12", "", playtimeForever = 0)),
        )
        show()
        val link = compose.onNodeWithText("10 wishlist matches")
        link.assertIsDisplayed()
        compose.runOnIdle {
            library.value = library.value.copy(selectionMode = true, selection = setOf(2L))
        }
        tab("Wishlist").assertDoesNotExist()
        link.assertIsNotEnabled().performClick()
        compose.waitForIdle()
        assertEquals(LibraryTab.YOUR_GAMES, visit.selectedTab.value)
        assertEquals(0, shown)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        tab("Wishlist").assertIsDisplayed()
        tab("Your games").assertIsSelected()
        link.performClick()
        tab("Wishlist").assertIsSelected()
    }

    @Test fun eachTabResumesAtItsOwnScrollPosition() {
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        compose.waitForIdle()
        val ownedAnchor = visit.scrollAnchor(LibraryTab.YOUR_GAMES)

        tab("Wishlist").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Wanted 100").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        compose.waitForIdle()
        val wishlistAnchor = visit.scrollAnchor(LibraryTab.WISHLIST)

        tab("Your games").performClick()
        compose.waitForIdle()
        assertEquals(ownedAnchor?.gameId, visit.scrollAnchor(LibraryTab.YOUR_GAMES)?.gameId)
        compose.onNodeWithText("Focus pick").assertDoesNotExist()
        tab("Wishlist").performClick()
        compose.waitForIdle()
        assertEquals(wishlistAnchor?.gameId, visit.scrollAnchor(LibraryTab.WISHLIST)?.gameId)
        compose.onNodeWithText("Wanted 100").assertDoesNotExist()
        assertTrue(ownedAnchor?.gameId != null && wishlistAnchor?.gameId != null)
    }

    @Test fun aVisitResumedOntoWishlistCountsAsShowingIt() {
        visit.selectTab(LibraryTab.WISHLIST)
        show()
        tab("Wishlist").assertIsSelected()
        assertEquals(1, shown)
    }

    @Test fun searchLinksSwitchTabsKeepTheQueryAndAppearOnlyWithMatchesInEveryDensity() {
        show()
        for (density in GameListDensity.entries) {
            compose.runOnIdle {
                visit.selectTab(LibraryTab.YOUR_GAMES)
                library.value = library.value.copy(
                    density = density,
                    filters = LibraryFilters("wanted 12"),
                    goalGames = emptyList(),
                    backlog = listOf(BacklogGameUi(11, "Owned 11", "", playtimeForever = 0)),
                )
            }
            // "wanted 12" matches Wanted 120–129: ten cached wishlist titles.
            compose.onNodeWithText("10 wishlist matches").assertIsDisplayed().performClick()
            tab("Wishlist").assertIsSelected()
            assertEquals("wanted 12", library.value.filters.query)
            compose.onNodeWithText("1 match in Your games").assertIsDisplayed().performClick()
            tab("Your games").assertIsSelected()

            compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters("zzz"), backlog = emptyList()) }
            compose.onNodeWithText("wishlist match", substring = true).assertDoesNotExist()
            tab("Wishlist").performClick()
            compose.onNodeWithText("in Your games", substring = true).assertDoesNotExist()
        }
    }
}

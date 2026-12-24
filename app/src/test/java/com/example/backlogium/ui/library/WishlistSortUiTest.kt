package com.example.backlogium.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.request.CachePolicy
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.data.remote.dto.WishlistItemDto
import com.example.backlogium.data.remote.dto.WishlistResponse
import com.example.backlogium.data.remote.dto.WishlistResult
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.FakeCredentials
import com.example.backlogium.data.repo.FakeWishlistApi
import com.example.backlogium.data.repo.SteamStorePriceDataSource
import com.example.backlogium.data.repo.SteamWishlistDataSource
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.data.repo.WishlistRefresh
import com.example.backlogium.data.repo.WishlistRepository
import com.example.backlogium.data.repo.storePriceFixtureApi
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistSaleDeadline
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class WishlistSortUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val library = mutableStateOf(
        LibraryUiState(
            loading = false,
            libraryEmpty = false,
            librarySort = LibrarySortKey.PLAYTIME,
            backlog = listOf(
                BacklogGameUi(10, "Zenith owned", "", playtimeForever = 80),
                BacklogGameUi(11, "Alpha owned", "", playtimeForever = 15),
            ),
        ),
    )
    private val names = listOf("Portal", "Portal 2", "A Portal Story", "Unseen game", "Unavailable game")
    private val priceRequests = AtomicInteger()
    private val priceResponse = AtomicReference("{}")
    private val fontScale = mutableStateOf(1f)
    private val wishlistApi = FakeWishlistApi(wishlist = {
        WishlistResponse(WishlistResult(names.indices.map { WishlistItemDto(it + 1L, it + 1) }))
    })
    private lateinit var db: BacklogiumDatabase
    private lateinit var repository: WishlistRepository
    private lateinit var subject: WishlistViewModel
    private lateinit var imageLoader: ImageLoader

    @Before fun setup() {
        val context = compose.activity.applicationContext
        db = Room.inMemoryDatabaseBuilder(context, BacklogiumDatabase::class.java)
            .allowMainThreadQueries().build()
        runBlocking {
            db.wishlistDao().upsertItems(names.mapIndexed { index, name ->
                WishlistItem(index + 1L, name, "", index + 1, 0, NOW)
            })
            db.wishlistDao().insertObservations(
                listOf(
                    price(1, 900, NOW),
                    price(2, 800, NOW).copy(discountPercent = 80, listFormatted = "USD 40.00"),
                    price(3, 500, RETAINED_AT, formatted = "1.234.567,89 US$"),
                    WishlistPriceObservation(appId = 5, observedAt = NOW, storefrontPolicy = "AUTO"),
                ),
            )
        }
        repository = WishlistRepository(
            wishlistDao = db.wishlistDao(),
            playerProfileDao = db.playerProfileDao(),
            credentials = FakeCredentials("test-steam-id"),
            wishlistSource = SteamWishlistDataSource(wishlistApi),
            priceSource = SteamStorePriceDataSource(storePriceFixtureApi {
                priceRequests.incrementAndGet()
                priceResponse.get()
            }),
            time = object : TimeProvider {
                override fun nowMillis() = NOW
                override fun zone(): ZoneId = ZoneId.of("UTC")
                override fun today(): LocalDate = LocalDate.of(2026, 1, 15)
            },
        )
        subject = newViewModel()
        imageLoader = ImageLoader.Builder(context).networkCachePolicy(CachePolicy.DISABLED).build()
    }

    @After fun tearDown() {
        subject.viewModelScope.cancel()
        imageLoader.shutdown()
        db.close()
    }

    @Test fun nothingIsReadFromSteamUntilTheWishlistTabIsShown() {
        showLibrary()
        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters("portal")) }
        compose.waitForIdle()
        compose.onNodeWithText("A Portal Story").assertDoesNotExist()
        assertEquals(0, priceRequests.get())
        assertEquals(0, wishlistApi.wishlistCalls)

        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters()) }
        openTab("Wishlist")
        waitForState { priceRequests.get() == 1 && !subject.uiState.value.refreshing }
        assertEquals(1, wishlistApi.wishlistCalls)
        // Re-showing the tab is gated by the repository's freshness window (WishlistRepositoryTest).
    }

    @Test fun selectionAndDatedGroupLabelsSurviveTabSwitchesAndEveryDensity() {
        showLibraryAndOpenWishlist()

        selectSort("Price low to high", previouslySelected = "Deals first")
        awaitWishlistOrder(2L, 1L, 3L, 4L, 5L)
        for (density in GameListDensity.entries) {
            compose.runOnIdle { library.value = library.value.copy(density = density) }
            assertSort("Price low to high")
            scrollTo("wishlist-price-current-USD")
            compose.onNodeWithText("Current prices — USD").assertIsDisplayed()
            scrollTo("wishlist-price-retained-USD")
            compose.onNodeWithText("Previously observed prices — USD").assertIsDisplayed()
            compose.onNodeWithText("Previous price · ${UiFormat.date(RETAINED_AT)}").assertIsDisplayed()
            scrollTo("wishlist-price-unranked")
            compose.onNodeWithText("Not comparable").assertIsDisplayed()
            compose.onNodeWithText("Price not checked yet").assertIsDisplayed()
            compose.onNodeWithText("No price available").assertIsDisplayed()
        }
        assertEquals(1, priceRequests.get())
        assertEquals(1, wishlistApi.wishlistCalls)

        openTab("Your games")
        compose.onNodeWithContentDescription("Sort wishlist").assertDoesNotExist()
        openTab("Wishlist")
        assertSort("Price low to high")
        selectSort("Price high to low", previouslySelected = "Price low to high")
        awaitWishlistOrder(1L, 2L, 3L, 4L, 5L)

        val recreated = newViewModel()
        try {
            compose.runOnIdle { recreated.viewModelScope.launch { recreated.uiState.collect() } }
            waitForState { recreated.uiState.value.entries.size == names.size }
            assertEquals(WishlistSortMode.DEALS_FIRST, recreated.uiState.value.sortMode)
            assertEquals(listOf(2L, 1L, 3L, 4L, 5L), recreated.uiState.value.entries.map { it.appId })
        } finally {
            recreated.viewModelScope.cancel()
        }
    }

    @Test fun wishlistSearchOwnedSortAndPartialRefreshUseTheirOwnOrdering() {
        showLibraryAndOpenWishlist()
        selectSort("Price low to high", previouslySelected = "Deals first")
        awaitWishlistOrder(2L, 1L, 3L, 4L, 5L)
        assertEquals(listOf(10L, 11L), ownedIds())

        openTab("Your games")
        scrollTo("library-backlog")
        compose.onNodeWithContentDescription("Change sort order").performClick()
        compose.onNodeWithText("Name").performClick()
        assertEquals(listOf(11L, 10L), ownedIds())
        openTab("Wishlist")
        // Returning is a fresh showing; this fixture's prices are stale, so it may re-request once.
        waitForState { !subject.uiState.value.refreshing }
        val requestsAfterReturn = priceRequests.get()
        assertSort("Price low to high")

        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters("portal")) }
        scrollTo("wishlist-header")
        compose.onNodeWithText("3 matches").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sort wishlist").assertDoesNotExist()
        val searchRows = rows().filter { it.key.startsWith("wishlist-") }
        assertEquals(listOf(1L, 2L, 3L), searchRows.flatMap { it.gameIds })
        assertEquals(emptyList<LibraryScrollItem>(), searchRows.filter { it.key.startsWith("wishlist-price-") })
        assertEquals(requestsAfterReturn, priceRequests.get())

        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters()) }
        assertSort("Price low to high")
        assertEquals(listOf(2L, 1L, 3L, 4L, 5L), wishlistIds())

        priceResponse.set(PARTIAL_PRICES)
        assertEquals(WishlistRefresh.REFRESHED, runBlocking { repository.refresh(force = true) })
        awaitWishlistOrder(2L, 3L, 1L, 4L, 5L)
        assertSort("Price low to high")
        scrollTo("wishlist-price-unranked")
        compose.onNodeWithText("Display only").assertIsDisplayed()
        assertEquals(listOf(11L, 10L), ownedIds())
        assertEquals(requestsAfterReturn + 1, priceRequests.get())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun saleEndLabelsRemainVisibleAndAccessibleInEveryDensity() {
        val endsAt = NOW + 36 * 3_600_000L + 30 * 60_000L
        runBlocking {
            db.wishlistDao().insertObservations(
                listOf(
                    price(1, 900, NOW).copy(
                        discountPercent = 50,
                        saleDeadline = WishlistSaleDeadline(endsAt, NOW, "fixture", "US", "sub/42"),
                    ),
                ),
            )
        }
        showLibraryAndOpenWishlist()

        for (density in GameListDensity.entries) {
            compose.runOnIdle {
                library.value = library.value.copy(density = density)
                fontScale.value = 1.5f
            }
            scrollTo(rows().first { 1L in it.gameIds }.key)
            compose.onNodeWithText("1d 12h left").assertIsDisplayed()
            compose.onNodeWithText("Wishlisted", ignoreCase = true).assertDoesNotExist()
            compose.onNodeWithText("Seen ${UiFormat.date(NOW)}").assertDoesNotExist()
            val layouts = mutableListOf<TextLayoutResult>()
            val endLabel = if (density == GameListDensity.COMPACT_GRID) {
                wishlistSaleEndDateTime(endsAt, compact = true)
            } else {
                "Ends ${wishlistSaleEndDateTime(endsAt)}"
            }
            compose.onNodeWithText(endLabel, useUnmergedTree = true)
                .assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertFalse("Sale date clips vertically in $density", layout.didOverflowHeight)
            assertEquals(endLabel.length, layout.getLineEnd(layout.lineCount - 1))
            scrollTo(rows().first { 2L in it.gameIds }.key)
            compose.onNodeWithText("Sale end unknown").assertIsDisplayed()
        }
    }

    @Test fun retainedDateSurvivesGridTilesWithLongLocalizedPricesAtLargeFontScale() {
        compose.runOnIdle { fontScale.value = 1.5f }
        showLibraryAndOpenWishlist()
        selectSort("Price low to high", previouslySelected = "Deals first")

        for (density in listOf(GameListDensity.GRID, GameListDensity.COMPACT_GRID)) {
            compose.runOnIdle { library.value = library.value.copy(density = density) }
            scrollTo("wishlist-price-retained-USD")
            compose.onNodeWithText("1.234.567,89 US$").assertIsDisplayed()
            compose.onNodeWithText("Previous price · ${UiFormat.date(RETAINED_AT)}").assertIsDisplayed()
        }
    }

    private fun newViewModel() = WishlistViewModel(
        repository,
        flowOf(CredentialsState.Configured("test-key", "test-steam-id")),
    )

    @Suppress("DEPRECATION")
    private fun showLibrary() {
        compose.setContent {
            val wishlist by subject.uiState.collectAsState()
            val systemDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalImageLoader provides imageLoader,
                LocalDensity provides Density(systemDensity.density, fontScale.value),
            ) {
                BacklogiumTheme {
                    LibraryContent(
                        state = library.value,
                        wishlistState = wishlist,
                        actions = LibraryContentActions(
                            onWishlistShown = subject::onWishlistShown,
                            onSetWishlistSort = subject::setSortMode,
                            onSetLibrarySort = { sort ->
                                val state = library.value
                                library.value = state.copy(
                                    librarySort = sort,
                                    librarySortDirection = sort.defaultDirection,
                                    backlog = state.backlog.sortedFor(sort, sort.defaultDirection, state.query),
                                )
                            },
                        ),
                    )
                }
            }
        }
        waitForState { subject.uiState.value.entries.size == names.size }
    }

    private fun showLibraryAndOpenWishlist() {
        showLibrary()
        openTab("Wishlist")
        waitForState {
            priceRequests.get() == 1 && !subject.uiState.value.refreshing &&
                subject.uiState.value.availability == WishlistAvailability.AVAILABLE
        }
    }

    private fun selectSort(label: String, previouslySelected: String) {
        assertSort(previouslySelected)
        compose.onNodeWithContentDescription("Sort wishlist").performClick()
        val inMenu = hasAnyAncestor(isPopup())
        compose.onNode(hasText(previouslySelected) and inMenu).assertIsSelected()
        compose.onNode(hasText(label) and inMenu).performClick()
        assertSort(label)
    }

    private fun openTab(label: String) {
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .performClick()
        compose.waitForIdle()
        onWishlist = label == "Wishlist"
    }

    private fun assertSort(label: String) {
        scrollTo("wishlist-header")
        compose.onNodeWithContentDescription("Sort wishlist")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label))
    }

    private var onWishlist = false

    private fun rows() = compose.runOnIdle {
        if (onWishlist) wishlistScrollItems(library.value, subject.uiState.value)
        else libraryScrollItems(library.value)
    }

    private fun scrollTo(key: String) {
        val index = rows().indexOfFirst { it.key == key }
        check(index >= 0) { "Missing lazy row $key" }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
    }

    private fun wishlistIds() = compose.runOnIdle {
        wishlistScrollItems(library.value, subject.uiState.value)
    }.filter { it.key.startsWith("wishlist-") }.flatMap { it.gameIds }

    private fun ownedIds() = compose.runOnIdle { libraryScrollItems(library.value) }
        .filter { it.key.startsWith("library-game-") }.flatMap { it.gameIds }

    private fun awaitWishlistOrder(vararg ids: Long) {
        waitForState { subject.uiState.value.entries.map { it.appId } == ids.toList() }
        assertEquals(ids.toList(), wishlistIds())
    }

    private fun waitForState(predicate: () -> Boolean) {
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            predicate()
        }
    }

    private fun price(
        appId: Long,
        amount: Long,
        at: Long,
        formatted: String = "USD ${amount / 100}.00",
    ) = WishlistPriceObservation(
        appId = appId,
        observedAt = at,
        currency = "USD",
        finalMinorUnits = amount,
        formatted = formatted,
        storefrontPolicy = "AUTO",
    )

    private companion object {
        const val NOW = 1_768_464_000_000L
        const val RETAINED_AT = NOW - 86_400_000L

        val PARTIAL_PRICES = """
            {
              "1":{"success":true,"data":{"price_overview":{"currency":"USD","final":[],"final_formatted":"Display only"}}},
              "2":{"success":true,"data":{"price_overview":{"currency":"USD","final":300,"final_formatted":"USD 3.00"}}},
              "4":{"success":true,"data":[]},
              "5":{"success":false}
            }
        """.trimIndent()
    }
}

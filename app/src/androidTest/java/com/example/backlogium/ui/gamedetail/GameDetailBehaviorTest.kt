package com.example.backlogium.ui.gamedetail

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.decode.DataSource
import coil.request.ErrorResult
import coil.request.SuccessResult
import coil.request.CachePolicy
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.repo.AccountDataWriteGuard
import com.example.backlogium.data.repo.CollectionMembershipRepository
import com.example.backlogium.data.repo.GamePreferenceRepository
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.*
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.ROUTE_HLTB_REVIEW
import com.example.backlogium.ui.collections.CollectionMemberUi
import com.example.backlogium.ui.collections.collectionMemberItems
import com.example.backlogium.ui.home.*
import com.example.backlogium.ui.hltbReviewRoute
import com.example.backlogium.ui.library.*
import com.example.backlogium.ui.review.HltbMatchCenterUiState
import com.example.backlogium.ui.review.HltbReviewContent
import com.example.backlogium.ui.review.MatchCenterGameUi
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Real production entry controls and detail body, Room preferences, Android Back and saved state.
 * Steam responses are deterministic local fixtures; no live credentials or network are used. */
@RunWith(AndroidJUnit4::class)
class GameDetailBehaviorTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()
    private lateinit var db: BacklogiumDatabase
    private lateinit var preferences: GamePreferenceRepository
    private lateinit var loader: ImageLoader
    private var artworkModel: GameArtworkViewModel? = null
    private var previousFontScale: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var availableUrl: String? = null
    private val requests = CopyOnWriteArrayList<String>()
    private val networkPolicies = CopyOnWriteArrayList<CachePolicy>()
    private val rows = listOf(
        AchievementUi("earned", "First steps", null, true, RarityTier.RARE, 120, 35.0,
            1_768_464_000_000, "Complete the first chapter.", false, 8.0),
        AchievementUi("locked", "The hidden route", null, false, null, 0, 1.5,
            null, null, true),
    )
    private val summary = GameSummaryUi(playtimeMinutes = 300, trackedMinutes = 60, importedMinutes = 240,
        mainStoryMinutes = 480, achievementsUnlocked = 1, achievementsTotal = 2, xpContributed = 120,
        lastPlayedAt = 1_768_464_000_000)

    @Before fun setup() = runBlocking {
        // A test that presses a key leaves the emulator out of touch mode for the tests after it. There, a
        // sheet scrolls again after restoring its position.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        previousFontScale = shell("settings get system font_scale").trim()
        shell("settings put system font_scale 1.6")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        db = Room.inMemoryDatabaseBuilder(compose.activity, BacklogiumDatabase::class.java).allowMainThreadQueries().build()
        db.playerProfileDao().upsert(PlayerProfile(steamId = "fixture"))
        db.gameDao().upsert(Game(10, "Portal", "", 300, 0, 1))
        preferences = GamePreferenceRepository(db, object : AccountDataWriteGuard {
            override suspend fun capture() = "fixture"
            override suspend fun check(steamId: String) { check(steamId == "fixture") }
        })
        loader = ImageLoader.Builder(compose.activity).components {
            add(coil.intercept.Interceptor { chain ->
                val url = chain.request.data.toString()
                requests.add(url)
                networkPolicies.add(chain.request.networkCachePolicy)
                if (url == availableUrl) {
                    val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(0xff386fa0.toInt()) }
                    SuccessResult(BitmapDrawable(compose.activity.resources, bitmap), chain.request, DataSource.MEMORY_CACHE)
                } else ErrorResult(null, chain.request, IllegalStateException("Unavailable fixture artwork"))
            })
        }.build()
    }
    @After fun close() {
        ScreenshotTestActivity.recreationContent = null
        try {
            artworkModel?.viewModelScope?.cancel()
            scope.cancel()
            if (::loader.isInitialized) loader.shutdown()
            if (::db.isInitialized) db.close()
        } finally {
            previousFontScale?.let { previous ->
                shell(if (previous == "null" || previous.isBlank()) "settings delete system font_scale"
                    else "settings put system font_scale $previous")
            }
        }
    }

    @Test fun libraryHomeAndCollectionEntryBackAndRecreationRetainVisitLenses() {
        for (origin in listOf("Library", "Home", "Collection")) {
            mount(origin)
            open(origin)
            scroll("Unlocked").performClick()
            val earned = scroll("First steps")
            try {
                compose.waitUntil(5_000) { runCatching { earned.assertIsDisplayed() }.isSuccess }
            } finally { capture("${origin.lowercase()}-unlocked") }
            earned.assertIsDisplayed()
            compose.onNodeWithText("The hidden route").assertDoesNotExist()
            scroll("Locked").performClick()
            scroll("Current rarity").performClick()
            compose.onNodeWithContentDescription("Reverse sort direction").performClick()
            scroll("The hidden route").assertIsDisplayed()
            compose.onNodeWithText("First steps").assertDoesNotExist()
            scroll("1 of 2").assertIsDisplayed()
            capture("${origin.lowercase()}-detail")
            if (origin == "Library") {
                compose.activityRule.scenario.recreate()
                val lockedFilter = hasText("Locked") and hasClickAction()
                compose.onNodeWithTag("game-detail-list").performScrollToNode(lockedFilter)
                compose.onNode(lockedFilter).assertIsSelected()
                compose.onNodeWithText("Current rarity").assertIsSelected()
                scroll("The hidden route").assertIsDisplayed()
            }
            androidx.test.espresso.Espresso.pressBack()
            compose.waitForIdle()
            open(origin)
            scroll("All").assertIsSelected()
            compose.onNodeWithText("Date achieved").assertIsSelected()
            androidx.test.espresso.Espresso.pressBack()
        }
    }

    @Test fun placeholderChooserSelectionResetAndFavoritePersistAtLargeFont() {
        val artwork = GameArtworkViewModel(preferences).also { artworkModel = it }
        val favorite = FavoriteActionController(scope, preferences::favorite, preferences::setFavorite)
        compose.runOnIdle { artwork.show(10); favorite.show(10) }
        compose.setContent {
            Frame(largeFont = true) {
                val art by artwork.state.collectAsState()
                val heart by favorite.state.collectAsState()
                GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal", summary = summary,
                    achievements = rows), 10, favoriteState = heart, artworkState = art,
                    actions = GameDetailActions(onArtwork = artwork::select, onFavorite = favorite::toggle))
            }
        }
        compose.waitUntil { artwork.state.value.preference != null && favorite.state.value.favorite != null }
        compose.waitUntil { requests.size >= 5 }
        compose.onNodeWithTag("game-detail-cover").assertHeightIsEqualTo(120.dp)
        compose.onNodeWithContentDescription("Add to favorites").performScrollTo().performClick()
        compose.waitUntil { favorite.state.value.favorite?.isFavorite == true }
        availableUrl = SteamIconMapper.artworkUrl(10, GameArtworkVariant.WIDE_CAPSULE)
        scroll("Choose cover").performClick()
        compose.onNodeWithTag("steam-cover-HEADER").assertIsNotEnabled()
        compose.onNodeWithTag("steam-cover-WIDE_CAPSULE").performScrollTo()
        compose.waitUntil { compose.onAllNodes(hasTestTag("steam-cover-WIDE_CAPSULE") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("steam-cover-WIDE_CAPSULE").performClick()
        compose.waitUntil { artwork.state.value.preference?.variant == GameArtworkVariant.WIDE_CAPSULE }
        openMenu()
        compose.onNodeWithText("Change cover").assertIsDisplayed()
        capture("cover-selected-large-font")
        compose.onNodeWithText("Change cover").performClick()
        compose.onNodeWithText("Reset cover").performClick()
        compose.waitUntil { artwork.state.value.preference?.variant == null && !artwork.state.value.pending }
        compose.onNodeWithContentDescription("Remove from favorites").performScrollTo().assertIsDisplayed()
        openMenu()
        compose.onNodeWithText("Change cover").assertDoesNotExist()
        runBlocking { assertEquals(null, db.gamePreferenceDao().get(10)?.artworkVariant); assertTrue(db.gamePreferenceDao().get(10)!!.isFavorite) }
    }

    @Test fun refreshPendingAndEveryOutcomeKeepCachedRowsAndPlayerRefreshSeparate() {
        val refresh = mutableStateOf(AchievementRefreshActionState())
        var requests = 0
        var players = 0
        compose.setContent { Frame {
            GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal", summary = summary,
                achievements = rows, achievementRefresh = refresh.value), 10,
                actions = GameDetailActions(onRefreshAchievements = { requests++; refresh.value = AchievementRefreshActionState(pending = true) },
                    onRefreshPlayerCount = { players++ }))
        } }
        scrollTo(hasContentDescription("Refresh achievements")).performClick()
        compose.onNodeWithContentDescription("Refresh achievements").assertIsNotEnabled()
        scroll("Refreshing…").assertIsDisplayed()
        assertEquals(1, requests); assertEquals(0, players)
        for (outcome in AchievementRefreshOutcome.entries) {
            compose.runOnIdle { refresh.value = AchievementRefreshActionState(outcome = outcome) }
            compose.onNodeWithTag("game-detail-list").performScrollToNode(hasText("First steps"))
            compose.onNodeWithText("First steps").assertIsDisplayed()
            compose.onNodeWithText("8.0% saved · 35.0% now").assertIsDisplayed()
            val expected = when (outcome) {
                AchievementRefreshOutcome.UPDATED -> "Achievements updated."
                AchievementRefreshOutcome.NO_CHANGE -> "You’re up to date."
                AchievementRefreshOutcome.NO_USABLE_DATA -> "Steam didn’t share achievements."
                AchievementRefreshOutcome.FAILED -> "Couldn’t refresh."
                AchievementRefreshOutcome.NEEDS_CREDENTIALS -> "Set up your Steam account"
                AchievementRefreshOutcome.DISCARDED -> "Account or game changed."
            }
            scroll(expected, substring = true).assertIsDisplayed()
            capture("refresh-${outcome.name.lowercase()}")
        }
        compose.runOnIdle { refresh.value = AchievementRefreshActionState(outcome = AchievementRefreshOutcome.FAILED) }
        scrollTo(hasContentDescription("Retry achievement refresh")).performClick()
        assertEquals(2, requests); assertEquals(0, players)
    }

    @Test fun filteredEmptyStateKeepsCompletionTotals() {
        compose.setContent { Frame(largeFont = true) {
            GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal",
                summary = summary.copy(achievementsUnlocked = 2), filter = AchievementFilter.LOCKED), 10)
        } }
        scroll("No locked achievements.").assertIsDisplayed()
        scroll("Every achievement unlocked").assertIsDisplayed()
        scroll("2 of 2").assertIsDisplayed()
        capture("completed-filter-large-font")
    }

    @Test fun actualFallbackImagePublishesAccentAndOverlayKeepsItLocal() {
        availableUrl = SteamIconMapper.artworkUrl(10, GameArtworkVariant.LIBRARY_HERO)
        var accent: Color? = null
        val overlay = mutableStateOf(false)
        var publications = 0
        compose.setContent { Frame {
            GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal", summary = summary), 10,
                presentation = if (overlay.value) GameDetailPresentation.COLLECTION_OVERLAY else GameDetailPresentation.FULL_DESTINATION,
                onAccentColorChanged = { accent = it; publications++ })
        } }
        compose.waitUntil { accent != null }
        assertEquals(SteamIconMapper.artworkUrl(10, GameArtworkVariant.HEADER), requests.first())
        assertTrue(accent!!.blue > accent!!.red)
        compose.onNodeWithTag("game-detail-cover").assertHeightIsEqualTo(120.dp)
        val prior = publications
        compose.runOnIdle { overlay.value = true }
        compose.waitForIdle()
        assertEquals(prior, publications)
    }

    @Test fun offlineChooserOffersCachedVariantAndUnavailableSelectionReset() {
        val wifi = shell("settings get global wifi_on")
        val mobile = shell("settings get global mobile_data")
        try {
            shell("svc wifi disable"); shell("svc data disable")
            val connectivity = compose.activity.getSystemService(ConnectivityManager::class.java)
            compose.waitUntil(10_000) { connectivity.getNetworkCapabilities(connectivity.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true }
            availableUrl = SteamIconMapper.artworkUrl(10, GameArtworkVariant.WIDE_CAPSULE)
            var selected: GameArtworkVariant? = GameArtworkVariant.HEADER
            var reset = false
            compose.setContent { Frame(largeFont = true) {
                SteamArtworkChooser(10, GameArtworkVariant.HEADER, false, {}, { selected = it; reset = it == null })
            } }
            compose.onNodeWithText("Offline: only cached covers are available.").assertIsDisplayed()
            compose.onNodeWithTag("steam-cover-HEADER").assertIsNotEnabled()
            compose.onNodeWithTag("steam-cover-WIDE_CAPSULE").performScrollTo()
            compose.waitUntil { compose.onAllNodes(hasTestTag("steam-cover-WIDE_CAPSULE") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("steam-cover-WIDE_CAPSULE").performClick()
            assertEquals(GameArtworkVariant.WIDE_CAPSULE, selected)
            assertTrue(networkPolicies.isNotEmpty()); assertTrue(networkPolicies.all { it == CachePolicy.DISABLED })
            capture("cover-offline-large-font")
            compose.onNodeWithText("Reset cover").performClick()
            assertTrue(reset)
        } finally {
            if (wifi == "1") shell("svc wifi enable")
            if (mobile == "1") shell("svc data enable")
        }
    }

    @Test fun zeroSteamPlayersAndImportedPlayRemainInspectableWithMissingArtwork() {
        val count = mutableStateOf<Int?>(0)
        compose.setContent { Frame(largeFont = true) {
            GameDetailContent(GameDetailUiState(loading = false, gameName = "Long title – Édition intégrale",
                summary = summary.copy(activePlayers = count.value)), 10)
        } }
        compose.onNodeWithContentDescription("0 playing now on Steam", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Show playtime breakdown").performScrollTo().performClick()
        scroll("1h tracked").assertIsDisplayed()
        scroll("4h imported").assertIsDisplayed()
        compose.runOnIdle { count.value = null }
        compose.onNodeWithContentDescription("0 playing now on Steam", substring = true).assertDoesNotExist()
    }

    @Test fun sharedAndMissingDataExplainSourcesWithoutInventedValues() {
        val shared = mutableStateOf(true)
        compose.setContent { Frame {
            GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal", summary = if (shared.value)
                GameSummaryUi(isFamilyShared = true, trackedMinutes = 60, manualMinutes = 120) else GameSummaryUi()), 10)
        } }
        scroll("1h tracked").assertIsDisplayed()
        scroll("2h you added").assertIsDisplayed()
        capture("shared-provenance")
        scroll("Tracked hours only cover play Backlogium saw.", substring = true).assertIsDisplayed()
        // Figures carry no classification marker; the sources are explained once, in the page's panel.
        compose.onAllNodesWithText("Inferred", substring = true).assertCountEquals(0)
        compose.onNodeWithText("About these numbers").assertDoesNotExist()
        openMenu()
        compose.onNodeWithText("About these numbers").performClick()
        compose.onNodeWithText("The hours you added for earlier play.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        scroll("Edit hours played").performClick()
        compose.onNodeWithText("Your own estimate", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { shared.value = false }
        scroll("Find completion time").assertIsDisplayed()
        compose.onNodeWithText("Genres").assertDoesNotExist()
        scroll("Never played").assertIsDisplayed()
        capture("missing-data")
        scroll("Couldn’t load achievements.").assertIsDisplayed()
        scroll("Retry achievements").assertIsDisplayed()
        openMenu()
        compose.onNodeWithText("View on Steam").assertIsDisplayed()
    }

    @Test fun bannerMenuOpensSteamAndCancelsHideInBothPresentations() {
        val presentation = mutableStateOf(GameDetailPresentation.FULL_DESTINATION)
        val previewing = mutableStateOf(false)
        val effect = mutableStateOf<VisibilityChangeEffect?>(null)
        var openedUri: String? = null
        var hidden = false
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) { openedUri = uri }
        }
        compose.setContent { Frame(largeFont = true) {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                GameDetailContent(
                    state = GameDetailUiState(
                        loading = false,
                        gameName = "Portal",
                        summary = summary,
                        hidePreviewing = previewing.value,
                        hideEffect = effect.value,
                    ),
                    appId = 10,
                    presentation = presentation.value,
                    actions = GameDetailActions(
                        onHide = { previewing.value = true },
                        onConfirmHide = { hidden = true },
                        onDismissHide = { effect.value = null },
                    ),
                )
            }
        } }

        for (mode in GameDetailPresentation.entries) {
            compose.runOnIdle { presentation.value = mode; openedUri = null }
            compose.onNodeWithText("View on Steam").assertDoesNotExist()
            compose.onNodeWithText("Hide this game").assertDoesNotExist()
            openMenu()
            compose.onNodeWithText("View on Steam").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals("https://store.steampowered.com/app/10", openedUri) }

            openMenu()
            compose.onNodeWithText("Hide this game").performClick()
            compose.onNodeWithContentDescription("More actions for Portal")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Checking effect…"))
            openMenu()
            compose.onNodeWithText("Hide this game").assertIsNotEnabled()
            compose.onNodeWithText("View on Steam").assertIsEnabled().performClick()
            compose.runOnIdle {
                previewing.value = false
                effect.value = VisibilityChangeEffect(listOf(10), listOf("Portal"), true, 1_000, 500, 3, 2, listOf("Portal"))
            }
            compose.onNodeWithText("Hide Portal?").assertIsDisplayed()
            compose.onNodeWithText("XP: 1000 → 500").assertIsDisplayed()
            compose.onNodeWithText("Level drops: 3 → 2").assertIsDisplayed()
            compose.onNodeWithText("Portal stops being a Focus game. Unhiding does not restore that.").assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("Hide Portal?").assertDoesNotExist()
            compose.onNodeWithText("Portal").assertIsDisplayed()
            compose.runOnIdle { assertFalse(hidden) }
        }
    }

    @Test fun focusMenuShowsCommittedBadgeAndKeepsItOnFailure() {
        val isGoal = mutableStateOf(false)
        val change = mutableStateOf(FocusChange.IDLE)
        compose.setContent { Frame(largeFont = true) {
            GameDetailContent(
                GameDetailUiState(
                    loading = false,
                    gameName = "Portal",
                    summary = summary.copy(isGoal = isGoal.value),
                    focusChange = change.value,
                ),
                10,
                actions = GameDetailActions(onToggleFocus = { change.value = FocusChange.PENDING }),
            )
        } }

        openMenu()
        compose.onNodeWithText("Add to Focus").performClick()
        openMenu()
        compose.onNodeWithText("Add to Focus").assertIsNotEnabled()
        androidx.test.espresso.Espresso.pressBack()
        compose.runOnIdle { isGoal.value = true; change.value = FocusChange.IDLE }
        compose.onNodeWithContentDescription("Focus game").assertIsDisplayed()

        openMenu()
        compose.onNodeWithText("Remove from Focus").performClick()
        compose.runOnIdle { change.value = FocusChange.FAILED }
        compose.onNodeWithContentDescription("Focus game").assertIsDisplayed()
        compose.onNodeWithText("Couldn’t change Focus for this game.").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(FocusChange.PENDING, change.value) }
        compose.runOnIdle { isGoal.value = false; change.value = FocusChange.IDLE }
        compose.onNodeWithContentDescription("Focus game").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun collectionPickerAddsOnceAndKeepsTheScrolledVisitInBothPresentations() {
        val (existing, target) = runBlocking {
            val dao = db.collectionDao()
            val existing = dao.insert(Collection(name = "Weekend", mode = CollectionMode.BASIC, sort = CollectionSort.NAME, createdAt = 1))
            dao.addMember(existing, 10)
            existing to dao.insert(Collection(name = "After work", mode = CollectionMode.BASIC, sort = CollectionSort.NAME, createdAt = 2))
        }
        val picker = CollectionPickerViewModel(CollectionMembershipRepository(db, object : AccountDataWriteGuard {
            override suspend fun capture() = "fixture"
            override suspend fun check(steamId: String) { check(steamId == "fixture") }
        }, RoomDatabaseTransactionScope(db)))
        val openPicker = { picker.open(10, "Portal") }
        val visit = DetailVisitState(SavedStateHandle())
        val presentation = mutableStateOf(GameDetailPresentation.FULL_DESTINATION)
        val longList = rows + List(5) { index ->
            rows.first().copy(apiName = "earned-$index", displayName = "Chapter ${index + 2}", unlockPercent = 50.0)
        }
        var createRequests = 0
        try {
            compose.setContent { Frame {
                val lens by visit.lens.collectAsState()
                val detail: @Composable () -> Unit = {
                    GameDetailContent(
                        GameDetailUiState(
                            loading = false,
                            gameName = "Portal",
                            summary = GameSummaryUi(mainStoryMinutes = 60, achievementsUnlocked = 6, achievementsTotal = 7),
                            achievements = longList.visibleThrough(lens),
                            filter = lens.filter,
                            sort = lens.sort,
                            sortReversed = lens.reversed,
                        ),
                        appId = 10,
                        presentation = presentation.value,
                        actions = GameDetailActions(
                            onAddToCollection = openPicker,
                            onFilter = visit::setFilter,
                            onSort = visit::setSort,
                            onReverseSort = visit::reverseSort,
                        ),
                    )
                    GameDetailCollectionPicker(picker) { createRequests++ }
                }
                if (presentation.value == GameDetailPresentation.COLLECTION_OVERLAY) {
                    ModalBottomSheet(
                        onDismissRequest = {},
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    ) { detail() }
                } else detail()
            } }

            for (mode in GameDetailPresentation.entries) {
                compose.runOnIdle { presentation.value = mode }
                openMenu()
                compose.onNodeWithText("Add to collection").performClick()
                compose.onNodeWithText("Add Portal to collection").assertIsDisplayed()
                compose.waitUntil { picker.state.value.picker != null }
                compose.onNodeWithTag("collection-target-$existing").assertIsNotEnabled()
                compose.onNodeWithText("Weekend · Already in collection").assertIsDisplayed()
                if (mode == GameDetailPresentation.FULL_DESTINATION) {
                    compose.onNodeWithTag("collection-target-$target").assertIsEnabled().performClick()
                    compose.waitUntil {
                        picker.state.value.picker?.targets?.any { it.id == target && it.alreadyMember } == true
                    }
                }
                compose.onNodeWithTag("collection-target-$target").assertIsNotEnabled()
                compose.onNodeWithText("After work · Already in collection").assertIsDisplayed()
                compose.waitUntil { !picker.state.value.pending }
                compose.onNodeWithText("Done").performClick()

                scroll("Unlocked").performClick()
                scroll("Current rarity").performClick()
                val earned = scroll("First steps").assertIsDisplayed()
                val before = earned.getUnclippedBoundsInRoot()
                // Invoke the same picker action with the banner scrolled away.
                compose.runOnIdle(openPicker)
                compose.onNodeWithText("Add Portal to collection").assertIsDisplayed()
                compose.onNodeWithText("Done").performClick()
                assertEquals(before, earned.assertIsDisplayed().getUnclippedBoundsInRoot())
                compose.onNodeWithText("The hidden route").assertDoesNotExist()
                scroll("Unlocked").assertIsSelected()
                scroll("Current rarity").assertIsSelected()
            }
            openMenu()
            compose.onNodeWithText("Add to collection").performClick()
            compose.onNodeWithText("New collection").performClick()
            compose.runOnIdle { assertEquals(1, createRequests) }
            runBlocking {
                assertEquals(listOf(10L), db.collectionDao().getMembers(existing).map { it.appId })
                assertEquals(listOf(10L), db.collectionDao().getMembers(target).map { it.appId })
            }
        } finally {
            picker.viewModelScope.cancel()
        }
    }

    @Test fun completionLookupShowsProgressAndOffersRetryAfterFailure() {
        val lookup = mutableStateOf(CompletionTimeLookup.IDLE)
        var requests = 0
        compose.setContent { Frame {
            GameDetailContent(
                GameDetailUiState(
                    loading = false,
                    gameName = "Portal",
                    completionTime = CompletionTimeActionState(lookup.value),
                ),
                appId = 10,
                actions = GameDetailActions(onFindCompletionTime = {
                    requests++
                    lookup.value = CompletionTimeLookup.IN_PROGRESS
                }),
            )
        } }
        scroll("Find completion time").performClick()
        scroll("Looking up times…").assertIsDisplayed()
        compose.onNodeWithText("Find completion time").assertIsNotEnabled()
        compose.runOnIdle { lookup.value = CompletionTimeLookup.FAILED }
        scroll("Couldn’t check times").assertIsDisplayed()
        scroll("Try again").performClick()
        scroll("Looking up times…").assertIsDisplayed()
        compose.runOnIdle { assertEquals(2, requests) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun scopedMatchCenterBackRestoresTheDetailVisitInBothPresentations() {
        val presentation = mutableStateOf(GameDetailPresentation.FULL_DESTINATION)
        var openMatchCenter by mutableStateOf<Long?>(null)
        val visit = DetailVisitState(SavedStateHandle())
        val queue = listOf(
            MatchCenterGameUi(20, "Another game", matchStatus = HltbMatchState.UNMATCHED, candidates = emptyList()),
            MatchCenterGameUi(10, "Portal", matchStatus = HltbMatchState.UNMATCHED, candidates = emptyList()),
        )
        compose.setContent { Frame {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "detail") {
                composable("detail") {
                    val lens by visit.lens.collectAsState()
                    var overlayOpen by rememberSaveable { mutableStateOf(true) }
                    val detail: @Composable () -> Unit = {
                        val token = rememberSaveable { java.util.UUID.randomUUID().toString() }
                        LaunchedEffect(token) { visit.open(token) }
                        GameDetailContent(
                            GameDetailUiState(
                                loading = false,
                                gameName = "Portal",
                                summary = summary.copy(mainStoryMinutes = null),
                                completionTime = CompletionTimeActionState(openMatchCenter = openMatchCenter),
                                achievements = rows.visibleThrough(lens),
                                filter = lens.filter,
                                sort = lens.sort,
                                sortReversed = lens.reversed,
                            ),
                            appId = 10,
                            presentation = presentation.value,
                            actions = GameDetailActions(
                                onFilter = visit::setFilter,
                                onSort = visit::setSort,
                                onFindCompletionTime = { openMatchCenter = 10 },
                                onConsumeOpenMatchCenter = { id -> if (openMatchCenter == id) openMatchCenter = null },
                                onOpenMatchCenter = { id -> nav.navigate(hltbReviewRoute(id)) },
                            ),
                        )
                    }
                    if (presentation.value == GameDetailPresentation.COLLECTION_OVERLAY) {
                        if (overlayOpen) GameDetailOverlay(
                            appId = 10,
                            onDismiss = { overlayOpen = false },
                            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        ) { detail() }
                    } else detail()
                }
                composable(
                    ROUTE_HLTB_REVIEW,
                    arguments = listOf(navArgument("appId") { type = NavType.LongType; defaultValue = 0L }),
                ) { entry ->
                    val id = entry.arguments?.getLong("appId")
                    HltbReviewContent(
                        HltbMatchCenterUiState(
                            loading = false,
                            unmatched = queue,
                            selectedIndex = queue.indexOfFirst { it.appId == id },
                            scopedAppId = id,
                        ),
                        onDone = { nav.popBackStack() },
                    )
                }
            }
        } }

        for (mode in GameDetailPresentation.entries) {
            compose.runOnIdle { presentation.value = mode }
            scroll("Unlocked").performClick()
            scroll("Current rarity").performClick()
            scroll("Find completion time")
            val list = compose.onNodeWithTag("game-detail-list")
            val scrollPixels = 64f * compose.activity.resources.displayMetrics.density
            list.performSemanticsAction(SemanticsActions.ScrollBy) { assertTrue(it(0f, scrollPixels)) }
            val find = compose.onNodeWithText("Find completion time").assertIsDisplayed()
            val before = find.getUnclippedBoundsInRoot()
            val offset = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            assertTrue("Lookup is opened from a scrolled $mode", offset > 0f)
            find.performClick()
            compose.onNodeWithText("Portal").assertIsDisplayed()
            compose.onNodeWithText("Another game").assertDoesNotExist()
            compose.onNodeWithText("Find completion time").assertDoesNotExist()

            androidx.test.espresso.Espresso.pressBack()
            assertEquals("$mode restored the scroll offset", offset,
                list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
            assertEquals("$mode restored the completion section", before, find.assertIsDisplayed().getUnclippedBoundsInRoot())
            scroll("Unlocked").assertIsSelected()
            scroll("Current rarity").assertIsSelected()
        }
    }

    private fun openMenu() {
        compose.onNodeWithTag("game-detail-list").performScrollToIndex(0)
        compose.onNodeWithContentDescription("More actions for Portal").assertIsDisplayed().performClick()
    }

    @Suppress("DEPRECATION")
    @Composable private fun Frame(largeFont: Boolean = false, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalImageLoader provides loader,
            LocalDensity provides Density(density.density, if (largeFont) 1.6f else density.fontScale)) {
            BacklogiumTheme(darkTheme = true) { Surface(Modifier.fillMaxSize().safeDrawingPadding()) { content() } }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun mount(origin: String) {
        val content: @Composable () -> Unit = {
            val host = LocalContext.current as androidx.activity.ComponentActivity
            val model = ViewModelProvider(host, object : AbstractSavedStateViewModelFactory(host, null) {
                override fun <T : ViewModel> create(key: String, modelClass: Class<T>, handle: SavedStateHandle): T {
                    @Suppress("UNCHECKED_CAST") return VisitModel(handle) as T
                }
            })["detail-$origin", VisitModel::class.java]
            val lens by model.visit.lens.collectAsState()
            val open by model.open.collectAsState()
            val launch = { _: Long -> model.launch() }
            BackHandler(open && origin != "Collection", model::dismiss)
            Frame(largeFont = origin == "Collection") {
                val detail: @Composable () -> Unit = {
                    GameDetailContent(GameDetailUiState(loading = false, gameName = "Portal", summary = summary,
                        achievements = rows.visibleThrough(lens), sort = lens.sort, sortReversed = lens.reversed, filter = lens.filter), 10,
                        presentation = if (origin == "Collection") GameDetailPresentation.COLLECTION_OVERLAY else GameDetailPresentation.FULL_DESTINATION,
                        actions = GameDetailActions(onSort = model.visit::setSort, onReverseSort = model.visit::reverseSort, onFilter = model.visit::setFilter))
                }
                if (open && origin != "Collection") detail() else {
                    when (origin) {
                        "Library" -> LibraryContent(LibraryUiState(loading = false, libraryEmpty = false,
                            filters = LibraryFilters("Portal"), backlog = listOf(BacklogGameUi(10, "Portal", "", playtimeForever = 300))),
                            actions = LibraryContentActions(onOpenGameDetail = launch))
                        "Home" -> HomeContent(HomeUiState(loading = false, hasRenderableContent = true,
                            nextAction = HomeNextAction.ContinueFocus(HomeNextGame(10, "Portal"))), HomeContentActions(onOpenGame = launch))
                        else -> {
                            val accent = MaterialTheme.colorScheme.primary
                            LazyColumn(Modifier.fillMaxSize()) { collectionMemberItems(listOf(CollectionMemberUi(10, "Portal", "")),
                                GameListDensity.LIST, accent, false, launch) }
                        }
                    }
                    if (open) ModalBottomSheet(onDismissRequest = model::dismiss,
                        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { detail() }
                }
            }
        }
        ScreenshotTestActivity.recreationContent = content
        if (origin == "Library") compose.setContent(content) else {
            compose.activityRule.scenario.recreate()
        }
    }
    class VisitModel(private val handle: SavedStateHandle) : ViewModel() {
        internal val visit = DetailVisitState(handle)
        val open = handle.getStateFlow("fixture-detail-open", false)
        fun launch() { visit.open(java.util.UUID.randomUUID().toString()); handle["fixture-detail-open"] = true }
        fun dismiss() { handle["fixture-detail-open"] = false }
    }
    private fun open(origin: String) {
        if (origin == "Home") compose.onNodeWithTag(HOME_NEXT_ACTION_PRIMARY_TAG).performScrollTo().performClick()
        else if (origin == "Library") {
            val card = hasClickAction() and !hasSetTextAction() and
                SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(card)
            compose.onNode(card).performScrollTo().performClick()
        } else compose.onNodeWithContentDescription("Open Portal details").performScrollTo().performClick()
    }
    private fun scroll(text: String, substring: Boolean = false): SemanticsNodeInteraction =
        scrollTo(hasText(text, substring = substring))

    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        // Lazy prefetch can expose an unplaced node; scroll to a placed match before assertions.
        val placed = SemanticsMatcher("placed detail node") { it.layoutInfo.isPlaced }
        compose.onNodeWithTag("game-detail-list").performScrollToNode(matcher and placed)
        return compose.onNode(matcher).performScrollTo()
    }
    private fun shell(command: String): String =
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().readText().trim()
        }

    private fun capture(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(350)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val file = File(compose.activity.getExternalFilesDir(null), "game-detail/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}

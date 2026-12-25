package com.example.backlogium.ui.screenshot

import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.AnalyticsWindow
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.backlogium.ui.components.smartCollectionCaption
import com.example.backlogium.ui.components.DerivedCollectionCard
import com.example.backlogium.domain.DerivedCollectionArtwork
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.request.Options
import com.example.backlogium.data.agent.DesktopLaunchState
import com.example.backlogium.data.agent.LaunchAvailability
import com.example.backlogium.data.repo.CachedLibraryCounts
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.domain.DailyActivity
import com.example.backlogium.domain.DailyActivityGame
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.CollectionMemberSignals
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionSummary
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.WishlistSaleCountdown
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.SmartCollectionId
import com.example.backlogium.gamification.RarityStanding
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.analytics.AnalyticsComparison
import com.example.backlogium.ui.analytics.AnalyticsContent
import com.example.backlogium.ui.analytics.AnalyticsDay
import com.example.backlogium.ui.analytics.AnalyticsGame
import com.example.backlogium.ui.analytics.AnalyticsHeadline
import com.example.backlogium.ui.analytics.AnalyticsPeriodFacts
import com.example.backlogium.ui.analytics.AnalyticsRarityAchievement
import com.example.backlogium.ui.analytics.AnalyticsUiState
import com.example.backlogium.ui.analytics.derivePlayMix
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.ui.analytics.RarityBreakdown
import com.example.backlogium.ui.analytics.SessionInsights
import com.example.backlogium.ui.analytics.TimeOfDayPattern
import com.example.backlogium.ui.home.HomeCollectionCard
import com.example.backlogium.ui.home.HomeCollectionGame
import com.example.backlogium.ui.home.HomeContent
import com.example.backlogium.ui.home.HomeDailyXp
import com.example.backlogium.ui.home.HomeNextAction
import com.example.backlogium.ui.home.HomeNextGame
import com.example.backlogium.ui.home.HomeSmartCollectionCard
import com.example.backlogium.ui.home.HomeUiState
import com.example.backlogium.ui.gamedetail.*
import com.example.backlogium.domain.GameArtworkPreference
import com.example.backlogium.domain.GameArtworkVariant
import com.example.backlogium.domain.GameFavorite
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.history.HistoryAchievements
import com.example.backlogium.ui.history.HistoryAllocationMethod
import com.example.backlogium.ui.history.HistoryAllocationUi
import com.example.backlogium.ui.history.HistoryAllocationWindow
import com.example.backlogium.ui.history.HistoryContent
import com.example.backlogium.ui.history.HistoryDayGroup
import com.example.backlogium.ui.history.HistoryGameGroup
import com.example.backlogium.ui.history.HistoryGameThumbnails
import com.example.backlogium.ui.history.HistorySessionUi
import com.example.backlogium.ui.history.HistoryTimedShareUi
import com.example.backlogium.ui.history.HistoryUiState
import com.example.backlogium.ui.history.HistoryUnlockUi
import com.example.backlogium.ui.history.RecoveryStatusUi
import com.example.backlogium.ui.components.RecoveryExplanationKind
import com.example.backlogium.ui.components.RecoveryWindowShare
import com.example.backlogium.ui.library.BacklogGameUi
import com.example.backlogium.ui.library.GoalGameUi
import com.example.backlogium.ui.library.LibraryBatchGame
import com.example.backlogium.ui.library.LibraryContent
import com.example.backlogium.ui.library.LibraryFilters
import com.example.backlogium.ui.library.LibraryTab
import com.example.backlogium.ui.library.LibraryTagCatalog
import com.example.backlogium.ui.library.LibraryTagCount
import com.example.backlogium.ui.library.LibraryUiState
import com.example.backlogium.ui.library.LibraryVisitState
import com.example.backlogium.ui.library.WishlistEntryUi
import com.example.backlogium.ui.library.WishlistPriceGroup
import com.example.backlogium.ui.library.WishlistPriceUi
import com.example.backlogium.ui.library.WishlistSortMode
import com.example.backlogium.ui.library.WishlistUiState
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleDetails
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import com.example.backlogium.ui.settings.SettingsOverviewScreen
import com.example.backlogium.ui.settings.WishlistStoreCountryCard
import com.example.backlogium.ui.settings.SettingsUiState
import com.example.backlogium.work.GenreEnrichmentStatus
import java.time.Instant
import java.time.LocalDate
import com.example.backlogium.domain.UndatedXp
import com.example.backlogium.domain.XpAccounting
import kotlinx.coroutines.Dispatchers

internal val screenshotCachedLibraryCounts = CachedLibraryCounts(cached = 357, hidden = 12)

/** Tags are off by default, so only one detail fixture shows them. */
private val screenshotGameTags = GameTags(
    TagSource.STEAM,
    listOf("Puzzle", "First-Person", "Story Rich", "Sci-fi", "Female Protagonist", "Funny", "Physics", "Comedy")
        .map { GameTag(it, it) },
    checkedAt = FIXED_SCREEN_TIME_MILLIS,
)

/** Representative states used to cover the five primary destinations and high-risk alternatives. */
internal enum class MainFixtureKind {
    DETAIL_OWNED, DETAIL_SHARED, DETAIL_MISSING, DETAIL_INSTALLED, DETAIL_COMPLETED, DETAIL_FOCUS, DETAIL_TAGS,
    DERIVED_COLLECTIONS,
    HOME_POPULATED,
    HOME_NOW_PLAYING,
    HOME_FIRST_LOAD,
    LIBRARY_POPULATED,
    LIBRARY_NO_RESULTS,
    LIBRARY_READY_TO_PLAY,
    LIBRARY_TAGS,
    LIBRARY_SELECTION,
    LIBRARY_GRID,
    LIBRARY_COMPACT_GRID,
    LIBRARY_WISHLIST_PRICE_SORT,
    LIBRARY_WISHLIST_PRICE_SORT_COMPACT,
    LIBRARY_WISHLIST_BUNDLES_LIST,
    LIBRARY_WISHLIST_BUNDLES_LIST_EXPANDED,
    LIBRARY_WISHLIST_BUNDLES_GRID,
    LIBRARY_WISHLIST_BUNDLES_GRID_EXPANDED,
    LIBRARY_WISHLIST_BUNDLES_COMPACT,
    LIBRARY_WISHLIST_BUNDLES_COMPACT_EXPANDED,
    HISTORY_POPULATED,
    HISTORY_UNLOCK_EVIDENCE,
    HISTORY_EMPTY,
    HISTORY_ALLOCATION_SINGLE,
    HISTORY_ALLOCATION_MULTI,
    HISTORY_MIXED,
    HISTORY_UNAVAILABLE,
    ANALYTICS_POPULATED,
    ANALYTICS_SELECTED_DAY,
    ANALYTICS_EMPTY_WINDOW,
    ANALYTICS_ALLOCATIONS_ONLY,
    SETTINGS_OVERVIEW,
    SETTINGS_WISHLIST_STOREFRONT,
    SETTINGS_HEALTHY,
    SETTINGS_ATTENTION,
}

/** Coil's fixture loader resolves artwork locally without opening any network requests. */
@Suppress("DEPRECATION") // A composition-scoped loader keeps the fake isolated to screenshot captures.
@Composable
internal fun WithFixtureArtwork(unavailable: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val imageLoader = remember(context, unavailable) {
        ImageLoader.Builder(context)
            // Complete in-memory artwork loads inline so captures see the resolved images.
            .fetcherDispatcher(Dispatchers.Main.immediate)
            .components { add(FixtureArtworkFetcher.Factory(unavailable)) }
            .build()
    }
    DisposableEffect(imageLoader) {
        onDispose { imageLoader.shutdown() }
    }

    CompositionLocalProvider(LocalImageLoader provides imageLoader, content = content)
}

/** Render the actual stateless production content with local, deterministic presentation state. */
@Composable
internal fun MainScreenshotFixtureHost(fixture: MainScreenshotFixture) {
    WithFixtureArtwork(unavailable = fixture.kind == MainFixtureKind.DETAIL_MISSING) {
        when (fixture.kind) {
            MainFixtureKind.DETAIL_OWNED, MainFixtureKind.DETAIL_SHARED,
            MainFixtureKind.DETAIL_MISSING, MainFixtureKind.DETAIL_INSTALLED,
            MainFixtureKind.DETAIL_COMPLETED, MainFixtureKind.DETAIL_FOCUS, MainFixtureKind.DETAIL_TAGS -> {
                val missing = fixture.kind == MainFixtureKind.DETAIL_MISSING
                val shared = fixture.kind == MainFixtureKind.DETAIL_SHARED
                val completed = fixture.kind == MainFixtureKind.DETAIL_COMPLETED
                GameDetailContent(GameDetailUiState(loading = false,
                    gameName = if (missing) "A game without cached metadata" else "Portal: The Lost Chapter",
                    summary = if (missing) GameSummaryUi() else GameSummaryUi(playtimeMinutes = if (completed) 1_500 else 300,
                        trackedMinutes = 60, importedMinutes = if (shared) 0 else 240, manualMinutes = if (shared) 120 else 0,
                        mainStoryMinutes = 480, mainExtraMinutes = 720, completionistMinutes = 1_200,
                        achievementsUnlocked = if (completed) 2 else 1, achievementsTotal = 2,
                        xpContributed = 120, activePlayers = 1_234, isFamilyShared = shared,
                        isGoal = fixture.kind == MainFixtureKind.DETAIL_FOCUS,
                        genres = listOf(GameGenre("adventure", "Adventure")),
                        tags = screenshotGameTags.takeIf { fixture.kind == MainFixtureKind.DETAIL_TAGS },
                        lastPlayedAt = FIXED_SCREEN_TIME_MILLIS),
                    installation = if (fixture.kind == MainFixtureKind.DETAIL_INSTALLED) {
                        DesktopInstallationUi("Gaming PC", 18_000_000_000, FIXED_SCREEN_TIME_MILLIS)
                    } else null,
                    desktopLaunch = if (fixture.kind == MainFixtureKind.DETAIL_INSTALLED) {
                        DesktopLaunchState("fixture", LaunchAvailability.READY)
                    } else null,
                    rarityStanding = if (missing) null else {
                        RarityStanding.Result(2, if (completed) 2 else 1, 0.365, if (completed) 1.5 else 36.5)
                    },
                    achievements = if (missing) emptyList() else listOf(
                        AchievementUi("earned", "First steps", null, true, RarityTier.RARE, 120,
                            35.0, FIXED_SCREEN_TIME_MILLIS, "Complete the first chapter.", false, 8.0),
                        AchievementUi("locked", "The hidden route", null, completed,
                            if (completed) RarityTier.EPIC else null, if (completed) 240 else 0, 1.5,
                            if (completed) FIXED_SCREEN_TIME_MILLIS else null, null, true))), 10,
                    presentation = if (shared) GameDetailPresentation.COLLECTION_OVERLAY else GameDetailPresentation.FULL_DESTINATION,
                    favoriteState = FavoriteActionState(GameFavorite(10, shared, "fixture")),
                    artworkState = ArtworkActionState(GameArtworkPreference(10, if (missing) null else GameArtworkVariant.LIBRARY_HERO, "fixture")))
            }
            MainFixtureKind.DERIVED_COLLECTIONS -> Column(Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DerivedCollectionCard("Favorites", smartCollectionCaption(SmartCollectionId.FAVORITES), 5,
                    listOf(DerivedCollectionArtwork(220, fixtureArt("favorite-owned")),
                        DerivedCollectionArtwork(610, fixtureArt("favorite-shared")),
                        DerivedCollectionArtwork(440, fixtureArt("outer-wilds-action"))), {}, Modifier.fillMaxWidth())
                DerivedCollectionCard("Played recently", smartCollectionCaption(SmartCollectionId.PLAYED_RECENTLY), 1,
                    listOf(DerivedCollectionArtwork(610, fixtureArt("favorite-shared"))), {}, Modifier.fillMaxWidth())
            }
            MainFixtureKind.HOME_POPULATED -> HomeContent(populatedHomeState())
            MainFixtureKind.HOME_NOW_PLAYING -> HomeContent(
                state = nowPlayingHomeState(),
                nowMillis = { FIXED_SCREEN_TIME_MILLIS },
            )
            MainFixtureKind.HOME_FIRST_LOAD -> HomeContent(HomeUiState())
            MainFixtureKind.LIBRARY_POPULATED -> LibraryContent(
                state = populatedLibraryState(),
                wishlistState = screenshotWishlistState(),
            )
            MainFixtureKind.LIBRARY_READY_TO_PLAY -> LibraryContent(
                populatedLibraryState().let { state ->
                    state.copy(
                        filters = LibraryFilters(readyToPlayPairingId = "desktop-fixture"),
                        readyToPlayConfirmedAt = WISHLIST_FIXTURE_SALE_END,
                        goalGames = state.goalGames.take(1),
                        backlog = state.backlog.take(1),
                    )
                },
            )
            MainFixtureKind.LIBRARY_TAGS -> LibraryContent(
                populatedLibraryState().copy(
                    filters = LibraryFilters(matchAllTags = true)
                        .toggleTag("Story Rich", "Story Rich", excluded = false)
                        .toggleTag("Atmospheric", "Atmospheric", excluded = false)
                        .toggleTag("Horror", "Horror", excluded = true),
                    tagCatalog = LibraryTagCatalog(
                        listOf(
                            "Singleplayer" to 214, "Atmospheric" to 121, "Story Rich" to 96, "Female Protagonist" to 58,
                            "Horror" to 41, "Turn-Based" to 33, "Choices Matter" to 27, "Physics" to 12, "Chess" to 1,
                        ).map { (label, games) -> LibraryTagCount(label, label, games) },
                        gamesWithoutInformation = 14,
                        source = TagSource.STEAM,
                        notice = null,
                    ),
                ),
            )
            MainFixtureKind.LIBRARY_NO_RESULTS -> LibraryContent(
                state = noResultsLibraryState(),
                wishlistState = screenshotWishlistState(),
            )
            MainFixtureKind.LIBRARY_SELECTION -> LibraryContent(
                state = populatedLibraryState().copy(
                    selectionMode = true,
                    selection = setOf(220L, 610L),
                ),
                wishlistState = screenshotWishlistState(),
            )
            MainFixtureKind.LIBRARY_GRID, MainFixtureKind.LIBRARY_COMPACT_GRID -> LibraryContent(
                state = populatedLibraryState().copy(
                    density = if (fixture.kind == MainFixtureKind.LIBRARY_GRID) {
                        GameListDensity.GRID
                    } else {
                        GameListDensity.COMPACT_GRID
                    },
                ),
                wishlistState = screenshotWishlistState(),
            )
            MainFixtureKind.LIBRARY_WISHLIST_PRICE_SORT,
            MainFixtureKind.LIBRARY_WISHLIST_PRICE_SORT_COMPACT -> LibraryContent(
                state = populatedLibraryState().copy(
                    matchCenterCount = 0,
                    density = if (fixture.kind == MainFixtureKind.LIBRARY_WISHLIST_PRICE_SORT_COMPACT) {
                        GameListDensity.COMPACT_GRID
                    } else GameListDensity.LIST,
                ),
                wishlistState = screenshotPriceSortedWishlistState(),
                visit = wishlistTabVisit(),
            )
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST,
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST_EXPANDED,
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID,
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID_EXPANDED,
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT,
            MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT_EXPANDED -> {
                val density = when (fixture.kind) {
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID,
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID_EXPANDED -> GameListDensity.GRID
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT,
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT_EXPANDED -> GameListDensity.COMPACT_GRID
                    else -> GameListDensity.LIST
                }
                val expanded = fixture.kind in setOf(
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST_EXPANDED,
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID_EXPANDED,
                    MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT_EXPANDED,
                )
                LibraryContent(
                    state = populatedLibraryState().copy(matchCenterCount = 0, density = density),
                    wishlistState = screenshotBundleWishlistState(expanded),
                    visit = wishlistTabVisit(),
                )
            }
            MainFixtureKind.HISTORY_POPULATED -> HistoryContent(populatedHistoryState())
            MainFixtureKind.HISTORY_UNLOCK_EVIDENCE -> HistoryContent(unlockEvidenceHistoryState())
            MainFixtureKind.HISTORY_EMPTY -> HistoryContent(
                HistoryUiState(
                    loading = false,
                    configured = true,
                    today = FIXED_TODAY.toString(),
                    cloudReaderConfigured = true,
                ),
            )
            MainFixtureKind.HISTORY_ALLOCATION_SINGLE -> HistoryContent(allocationSingleHistoryState())
            MainFixtureKind.HISTORY_ALLOCATION_MULTI -> HistoryContent(allocationMultiHistoryState())
            MainFixtureKind.HISTORY_MIXED -> HistoryContent(mixedHistoryState())
            MainFixtureKind.HISTORY_UNAVAILABLE -> HistoryContent(unavailableHistoryState())
            MainFixtureKind.ANALYTICS_POPULATED -> AnalyticsContent(analyticsState())
            MainFixtureKind.ANALYTICS_SELECTED_DAY -> AnalyticsContent(analyticsState(selectedDay = true))
            MainFixtureKind.ANALYTICS_EMPTY_WINDOW -> AnalyticsContent(analyticsState(empty = true))
            MainFixtureKind.ANALYTICS_ALLOCATIONS_ONLY -> AnalyticsContent(analyticsAllocationsOnlyState())
            MainFixtureKind.SETTINGS_OVERVIEW -> SettingsOverviewScreen(
                state = settingsState(),
                onOpenGroup = {},
            )
            MainFixtureKind.SETTINGS_WISHLIST_STOREFRONT -> Column(Modifier.padding(16.dp)) {
                WishlistStoreCountryCard(country = null, onChange = {})
            }
            MainFixtureKind.SETTINGS_HEALTHY -> SettingsOverviewScreen(
                state = settingsState(healthy = true),
                onOpenGroup = {},
            )
            MainFixtureKind.SETTINGS_ATTENTION -> SettingsOverviewScreen(
                state = settingsState(attention = true),
                onOpenGroup = {},
            )
        }
    }
}

private val FIXED_TODAY: LocalDate = LocalDate.of(2026, 1, 15)

private fun fixtureArt(label: String): String = "fixture://art/$label"

private val fixtureXpAccounting = XpAccounting(UndatedXp(playtimeXp = 120, achievementXp = 5), updating = false)
private const val FIXTURE_TODAY_XP = 38L

private fun populatedHomeState(): HomeUiState {
    val collectionMembers = listOf(
        CollectionMemberSignals(
            appId = 220L,
            name = "Outer Wilds",
            playtimeMinutes = 540,
            completionistMinutes = 1_200,
            achievementsUnlocked = 12,
            achievementsTotal = 31,
        ),
        CollectionMemberSignals(
            appId = 610L,
            name = "Celeste",
            playtimeMinutes = 360,
            completionistMinutes = 900,
            achievementsUnlocked = 15,
            achievementsTotal = 30,
        ),
    )
    val collection = HomeCollectionCard(
        collectionId = 41L,
        name = "Evening rotation",
        mode = CollectionMode.BASIC,
        accent = CollectionAccent.VIOLET,
        banner = CollectionSummary.derive(
            mode = CollectionMode.BASIC,
            sort = CollectionSort.NAME,
            targetDate = null,
            members = collectionMembers,
            today = FIXED_TODAY,
        ),
        games = listOf(
            HomeCollectionGame(220L, "Outer Wilds", fixtureArt("outer-wilds-icon")),
            HomeCollectionGame(610L, "Celeste", fixtureArt("celeste-icon")),
        ),
    )

    return HomeUiState(
        loading = false,
        hasRenderableContent = true,
        configured = true,
        level = 12,
        xpIntoLevel = 370,
        xpForNext = 500,
        totalXp = 6_370,
        todayXp = HomeDailyXp(FIXTURE_TODAY_XP, fixtureXpAccounting),
        questMet = false,
        todayMinutes = 24,
        questThreshold = 45,
        currentStreak = 4,
        longestStreak = 9,
        nextAction = HomeNextAction.ContinueFocus(
            HomeNextGame(220L, "Outer Wilds", fixtureArt("outer-wilds-action")),
        ),
        collections = listOf(collection),
        smartCollections = listOf(
            HomeSmartCollectionCard(SmartCollectionId.QUICK_WINS, memberCount = 3),
            HomeSmartCollectionCard(SmartCollectionId.NEVER_STARTED, memberCount = 5),
        ),
    )
}

private fun nowPlayingHomeState(): HomeUiState = populatedHomeState().copy(
    isInGame = true,
    nowPlayingName = "Hades II",
    nowPlayingIconUrl = fixtureArt("hades-icon"),
    nowPlayingHeaderUrl = fixtureArt("hades-header"),
    nowPlayingSessionStartedAt = FIXED_SCREEN_TIME_MILLIS - 26 * 60_000L,
    nowPlayingRecencyState = GameRecencyState.RETURNED,
)

private fun populatedLibraryState(): LibraryUiState = LibraryUiState(
    loading = false,
    configured = true,
    goalGames = listOf(
        GoalGameUi(
            appId = 440L,
            name = "Hades II",
            iconUrl = fixtureArt("hades-icon"),
            headerUrl = fixtureArt("hades-header"),
            heroCapsuleUrl = fixtureArt("hades-hero"),
            playtimeForever = 3_240,
            playtime2Weeks = 480,
            xpContributed = 1_160L,
            completionistMinutes = 5_040,
            hltbStatus = HltbMatchState.RESOLVED,
            achievementUnlocked = 18,
            achievementTotal = 49,
            isCurrentlyPlaying = true,
            recencyState = GameRecencyState.NEWLY_PLAYED,
        ),
    ),
    backlog = listOf(
        BacklogGameUi(
            appId = 220L,
            name = "Outer Wilds",
            iconUrl = fixtureArt("outer-wilds-icon"),
            headerUrl = fixtureArt("outer-wilds-header"),
            heroCapsuleUrl = fixtureArt("outer-wilds-hero"),
            playtimeForever = 1_875,
            playtime2Weeks = 0,
            xpContributed = 640L,
            completionistMinutes = 1_200,
            hltbStatus = HltbMatchState.RESOLVED,
            achievementUnlocked = 22,
            achievementTotal = 31,
        ),
        BacklogGameUi(
            appId = 610L,
            name = "Celeste",
            iconUrl = fixtureArt("celeste-icon"),
            headerUrl = fixtureArt("celeste-header"),
            heroCapsuleUrl = fixtureArt("celeste-hero"),
            playtimeForever = 845,
            playtime2Weeks = 0,
            xpContributed = 290L,
            completionistMinutes = 900,
            hltbStatus = HltbMatchState.RESOLVED,
            achievementUnlocked = 17,
            achievementTotal = 30,
        ),
        BacklogGameUi(
            appId = 730L,
            name = "Balatro",
            iconUrl = fixtureArt("balatro-icon"),
            headerUrl = fixtureArt("balatro-header"),
            heroCapsuleUrl = fixtureArt("balatro-hero"),
            playtimeForever = 490,
            playtime2Weeks = 90,
            xpContributed = 165L,
            hltbStatus = HltbMatchState.NOT_COVERED,
        ),
    ),
    allGames = listOf(
        LibraryBatchGame(440L, "Hades II", HltbMatchState.RESOLVED),
        LibraryBatchGame(220L, "Outer Wilds", HltbMatchState.RESOLVED),
        LibraryBatchGame(610L, "Celeste", HltbMatchState.RESOLVED),
        LibraryBatchGame(730L, "Balatro", HltbMatchState.NOT_COVERED),
    ),
    reviewCount = 1,
    matchCenterCount = 1,
    filters = LibraryFilters(),
    focusSort = LibrarySortKey.NAME,
    librarySort = LibrarySortKey.PLAYTIME,
    focusSortDirection = LibrarySortDirection.ASCENDING,
    librarySortDirection = LibrarySortDirection.DESCENDING,
    density = GameListDensity.LIST,
    availableGenres = listOf(GameGenre("strategy", "Strategy"), GameGenre("indie", "Indie")),
    libraryEmpty = false,
)

private fun noResultsLibraryState(): LibraryUiState = populatedLibraryState().copy(
    goalGames = emptyList(),
    backlog = emptyList(),
    filters = LibraryFilters(
        query = "unreleased",
        selectedGenreIds = setOf("strategy"),
        notCoveredOnly = true,
        familySharedOnly = true,
    ),
)

/** The wishlist is its own Library tab; fixtures that capture it open the visit there. */
private fun wishlistTabVisit() = LibraryVisitState().apply { selectTab(LibraryTab.WISHLIST) }

private fun screenshotWishlistState(): WishlistUiState = WishlistUiState(
    configured = true,
    entries = listOf(
        WishlistEntryUi(
            appId = 999L,
            name = "Silksong",
            artworkUrl = fixtureArt("wishlist-silksong"),
            price = WishlistPriceUi.Current(
                formatted = "$19.99",
                listFormatted = "$24.99",
                discountPercent = 20,
            ),
            storeUrl = "https://store.steampowered.com/app/999/",
        ),
    ),
    availability = WishlistAvailability.AVAILABLE,
)

internal const val WISHLIST_FIXTURE_SALE_END = FIXED_SCREEN_TIME_MILLIS + 23 * 3_600_000L

private fun screenshotPriceSortedWishlistState(): WishlistUiState {
    val wishlist = screenshotWishlistState()
    val currentUsd = WishlistPriceGroup("USD", current = true)
    val retainedUsd = WishlistPriceGroup("USD", current = false)
    return wishlist.copy(
        sortMode = WishlistSortMode.PRICE_LOW_TO_HIGH,
        entries = listOf(
            wishlist.entries.single().let { entry ->
                entry.copy(
                    price = (entry.price as WishlistPriceUi.Current).copy(
                        saleCountdown = WishlistSaleCountdown(
                            WISHLIST_FIXTURE_SALE_END,
                            minutesLeft = 23 * 60,
                            urgency = WishlistSaleCountdown.Urgency.IMMINENT,
                        ),
                    ),
                    priceGroup = currentUsd,
                )
            },
            WishlistEntryUi(
                appId = 553420L,
                name = "Tunic",
                artworkUrl = fixtureArt("wishlist-tunic"),
                price = WishlistPriceUi.Current(
                    "$29.99", "$39.99", 25,
                    WishlistSaleCountdown(
                        FIXED_SCREEN_TIME_MILLIS + 36 * 3_600_000L,
                        minutesLeft = 36 * 60,
                        urgency = WishlistSaleCountdown.Urgency.SOON,
                    ),
                ),
                storeUrl = "https://store.steampowered.com/app/553420/",
                priceGroup = currentUsd,
            ),
            WishlistEntryUi(
                appId = 1577120L,
                name = "The Quarry",
                artworkUrl = fixtureArt("wishlist-the-quarry"),
                price = WishlistPriceUi.Current("$34.99", "$69.99", 50),
                storeUrl = "https://store.steampowered.com/app/1577120/",
                priceGroup = currentUsd,
            ),
            WishlistEntryUi(
                appId = 367520L,
                name = "Hollow Knight",
                artworkUrl = fixtureArt("wishlist-hollow-knight"),
                price = WishlistPriceUi.Retained("$7.49", "$14.99", 50, FIXED_SCREEN_TIME_MILLIS - 86_400_000L),
                storeUrl = "https://store.steampowered.com/app/367520/",
                priceGroup = retainedUsd,
            ),
            WishlistEntryUi(
                appId = 440L,
                name = "Team Fortress 2",
                artworkUrl = fixtureArt("wishlist-team-fortress"),
                price = WishlistPriceUi.Unavailable,
                storeUrl = "https://store.steampowered.com/app/440/",
            ),
        ),
    )
}

internal const val BUNDLE_FIXTURE_GAME = "Celeste"
internal const val BUNDLE_FIXTURE_LONG_NAME = "Celeste and Tunic · Mountain and Woodland Adventures Edition"
internal const val BUNDLE_FIXTURE_RETAINED_NAME = "Celeste · Soundtrack Set"

internal fun screenshotBundleWishlistState(expanded: Boolean): WishlistUiState {
    val base = screenshotPriceSortedWishlistState()
    val celeste = base.entries.first().copy(name = BUNDLE_FIXTURE_GAME)
    val tunic = base.entries[1]
    val game = WishlistBundleContent(celeste.appId, celeste.name, WishlistBundleContent.Type.GAME)
    val other = WishlistBundleContent(tunic.appId, tunic.name, WishlistBundleContent.Type.GAME)
    val owned = WishlistBundleContent(3003, "A Short Hike", WishlistBundleContent.Type.GAME)
    val dlc = WishlistBundleContent(3001, "Mountain art book", WishlistBundleContent.Type.DLC, game.appId)
    val music = WishlistBundleContent(3002, "Celeste soundtrack", WishlistBundleContent.Type.SOUNDTRACK, game.appId)
    val regional = WishlistBundleOffer(
        bundleId = 90001,
        name = BUNDLE_FIXTURE_LONG_NAME,
        country = "US",
        currency = "USD",
        observedAt = FIXED_SCREEN_TIME_MILLIS,
        current = true,
        details = WishlistBundleDetails(
            WishlistBundleType.MUST_PURCHASE_TOGETHER, listOf(game, other, owned, dlc),
            WishlistBundlePrice("$23.99", 2399, 10, WishlistBundlePrice.Reference(
                "$29.99", 20, WishlistBundlePrice.Reference.Basis.COMBINED,
            )),
            componentPriceChangeAt = null,
        ),
        wishlistedAppIds = setOf(game.appId, other.appId),
        ownedAppIds = setOf(owned.appId, dlc.appId),
        comparison = WishlistBundleComparison(400, 3),
    )
    val retained = WishlistBundleOffer(
        bundleId = 90002,
        name = BUNDLE_FIXTURE_RETAINED_NAME,
        country = "PH",
        currency = null,
        observedAt = FIXED_SCREEN_TIME_MILLIS - 86_400_000L,
        current = false,
        details = WishlistBundleDetails(
            WishlistBundleType.COMPLETE_THE_SET, listOf(game, music), price = null, componentPriceChangeAt = null,
        ),
        wishlistedAppIds = setOf(game.appId),
    )
    return base.copy(
        entries = listOf(celeste.copy(bundles = listOf(regional, retained))) + base.entries.drop(1),
        sortMode = WishlistSortMode.DEALS_FIRST,
        expandedBundleAppId = celeste.appId.takeIf { expanded },
    )
}

private fun populatedHistoryState(): HistoryUiState {
    val todayGame = HistoryGameGroup(
        appId = 440L,
        name = "Hades II",
        iconUrl = fixtureArt("hades-icon"),
        minutesPlayed = 76,
        sessions = listOf(
            HistorySessionUi(
                id = 1L,
                startAt = Instant.parse("2026-01-15T18:20:00Z").toEpochMilli(),
                minutes = 42,
                open = false,
            ),
            HistorySessionUi(
                id = 2L,
                startAt = Instant.parse("2026-01-15T20:10:00Z").toEpochMilli(),
                minutes = 34,
                open = false,
            ),
        ),
    )
    val earlierGames = listOf(
        HistoryGameGroup(
            appId = 220L,
            name = "Outer Wilds",
            iconUrl = fixtureArt("outer-wilds-icon"),
            minutesPlayed = 85,
            sessions = listOf(
                HistorySessionUi(
                    id = 3L,
                    startAt = Instant.parse("2026-01-14T17:10:00Z").toEpochMilli(),
                    minutes = 85,
                    open = false,
                ),
            ),
        ),
        HistoryGameGroup(
            appId = 610L,
            name = "Celeste",
            iconUrl = fixtureArt("celeste-icon"),
            minutesPlayed = 37,
            sessions = listOf(
                HistorySessionUi(
                    id = 4L,
                    startAt = Instant.parse("2026-01-14T21:05:00Z").toEpochMilli(),
                    minutes = 37,
                    open = false,
                ),
            ),
        ),
    )
    val todayGroup = HistoryDayGroup(
        date = FIXED_TODAY.toString(),
        minutesPlayed = 76,
        attributedXp = FIXTURE_TODAY_XP,
        goalMinutesPlayed = 42,
        questMet = true,
        games = listOf(todayGame),
        activity = DailyActivity(
            date = FIXED_TODAY,
            accountId = "screenshot-fixture",
            games = listOf(DailyActivityGame(todayGame.appId, todayGame.name, 76, true)),
            storedMinutes = 85,
            questMet = true,
            storedFocusMinutes = 42,
        ),
        gameThumbnails = HistoryGameThumbnails(games = listOf(todayGame)),
        achievements = HistoryAchievements(
            iconUrls = listOf(fixtureArt("achievement-1")),
            overflowCount = 0,
        ),
    )
    val earlierGroup = HistoryDayGroup(
        date = "2026-01-14",
        minutesPlayed = 122,
        attributedXp = 74,
        goalMinutesPlayed = 85,
        questMet = true,
        games = earlierGames,
        gameThumbnails = HistoryGameThumbnails(games = earlierGames),
        achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
    )
    return HistoryUiState(
        loading = false,
        configured = true,
        days = listOf(todayGroup, earlierGroup),
        today = FIXED_TODAY.toString(),
        cloudReaderConfigured = true,
        xpAccounting = fixtureXpAccounting,
    )
}

private fun unlockEvidenceHistoryState(): HistoryUiState {
    val previousDay = FIXED_TODAY.minusDays(1)
    return HistoryUiState(
        loading = false,
        today = FIXED_TODAY.toString(),
        hasOlderHistory = true,
        xpAccounting = fixtureXpAccounting.copy(updating = true),
        days = listOf(
            HistoryDayGroup(
                date = FIXED_TODAY.toString(), minutesPlayed = null, goalMinutesPlayed = null,
                questMet = null, games = emptyList(), attributedXp = 40,
                achievements = HistoryAchievements(
                    listOf(fixtureArt("achievement-1")), 0, listOf(HistoryUnlockUi(9999, "First steps", null)),
                ),
            ),
            HistoryDayGroup(
                date = previousDay.toString(), minutesPlayed = 0, goalMinutesPlayed = 0,
                questMet = false, games = emptyList(), attributedXp = 0,
                achievements = HistoryAchievements(emptyList(), 0),
                activity = DailyActivity(previousDay, "screenshot-fixture", emptyList(), 0, false, storedFocusMinutes = 0),
            ),
        ),
    )
}

/** Single-day fallback: 70 recovered minutes all on one date, no clock boundary, honest `!`. */
private fun allocationSingleHistoryState(): HistoryUiState {
    val today = FIXED_TODAY.toString()
    val allocation = HistoryAllocationUi(
        placementId = "single|610|1",
        appId = 610L,
        date = FIXED_TODAY,
        minutes = 70,
        method = HistoryAllocationMethod.SINGLE_DAY_ESTIMATE,
        window = HistoryAllocationWindow(
            windowStartDate = FIXED_TODAY,
            windowEndDate = FIXED_TODAY,
            zone = "UTC",
            totalMinutes = 70,
        ),
    )
    val game = HistoryGameGroup(
        appId = 610L,
        name = "Celeste",
        iconUrl = fixtureArt("celeste-icon"),
        minutesPlayed = 70,
        sessions = emptyList(),
        allocations = listOf(allocation),
    )
    val day = HistoryDayGroup(
        date = today,
        minutesPlayed = 70,
        goalMinutesPlayed = 0,
        questMet = true,
        games = listOf(game),
        gameThumbnails = HistoryGameThumbnails(games = listOf(game)),
        achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
        estimatedMinutes = 70,
    )
    return HistoryUiState(
        loading = false,
        configured = true,
        days = listOf(day),
        today = today,
        cloudReaderConfigured = true,
    )
}

/** Multi-day window: 27/26/26/26 over four frozen dates from a 105-minute residual. */
private fun allocationMultiHistoryState(): HistoryUiState {
    val shares = intArrayOf(27, 26, 26, 26)
    val days = (0..3).map { offset ->
        val date = FIXED_TODAY.minusDays(offset.toLong())
        val allocation = HistoryAllocationUi(
            placementId = "multi|440|1|$date",
            appId = 440L,
            date = date,
            minutes = shares[offset],
            method = HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
            window = HistoryAllocationWindow(
                windowStartDate = FIXED_TODAY.minusDays(3),
                windowEndDate = FIXED_TODAY,
                zone = "UTC",
                totalMinutes = 105,
            ),
        )
        val game = HistoryGameGroup(
            appId = 440L,
            name = "Hades II",
            iconUrl = fixtureArt("hades-icon"),
            minutesPlayed = shares[offset],
            sessions = emptyList(),
            allocations = listOf(allocation),
        )
        HistoryDayGroup(
            date = date.toString(),
            minutesPlayed = shares[offset],
            goalMinutesPlayed = 0,
            questMet = false,
            games = listOf(game),
            gameThumbnails = HistoryGameThumbnails(games = listOf(game)),
            achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
            estimatedMinutes = shares[offset],
        )
    }
    return HistoryUiState(
        loading = false,
        configured = true,
        days = days,
        today = FIXED_TODAY.toString(),
        cloudReaderConfigured = true,
    )
}

/** Mixed day: a session remainder, a funded timed share, and an estimate sharing the same game. */
private fun mixedHistoryState(): HistoryUiState {
    val today = FIXED_TODAY.toString()
    val session = HistorySessionUi(
        id = 1L,
        startAt = Instant.parse("2026-01-15T18:20:00Z").toEpochMilli(),
        minutes = 52,
        open = false,
        creditedMinutes = 42,
    )
    val fullyFundedSession = HistorySessionUi(
        id = 2L,
        startAt = Instant.parse("2026-01-15T19:10:00Z").toEpochMilli(),
        minutes = 20,
        open = false,
        creditedMinutes = 0,
    )
    val allocation = HistoryAllocationUi(
        placementId = "mixed|440|1",
        appId = 440L,
        date = FIXED_TODAY,
        minutes = 35,
        method = HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
        window = HistoryAllocationWindow(
            windowStartDate = FIXED_TODAY.minusDays(1),
            windowEndDate = FIXED_TODAY,
            zone = "UTC",
            totalMinutes = 70,
        ),
    )
    val game = HistoryGameGroup(
        appId = 440L,
        name = "Hades II",
        iconUrl = fixtureArt("hades-icon"),
        minutesPlayed = 107,
        sessions = listOf(session, fullyFundedSession),
        allocations = listOf(allocation),
        timedShares = listOf(
            HistoryTimedShareUi(sessionId = session.id, minutes = 10, goalMinutes = 0),
            HistoryTimedShareUi(sessionId = fullyFundedSession.id, minutes = 20, goalMinutes = 0),
        ),
    )
    val day = HistoryDayGroup(
        date = today,
        minutesPlayed = 107,
        goalMinutesPlayed = 42,
        questMet = true,
        games = listOf(game),
        gameThumbnails = HistoryGameThumbnails(games = listOf(game)),
        achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
        estimatedMinutes = 35,
    )
    return HistoryUiState(
        loading = false,
        configured = true,
        days = listOf(day),
        today = today,
        cloudReaderConfigured = true,
    )
}

/** Steam unavailable: last-good figures remain on screen with an honest status disclosure. */
private fun unavailableHistoryState(): HistoryUiState =
    populatedHistoryState().copy(
        recoveryStatus = RecoveryStatusUi.REMOTE_UNAVAILABLE,
    )

private fun analyticsState(
    selectedDay: Boolean = false,
    empty: Boolean = false,
): AnalyticsUiState {
    val window = AnalyticsWindow(FIXED_TODAY, AnalyticsWindowLength.ONE_MONTH)
    val dates = (9L..15L).map { FIXED_TODAY.withDayOfMonth(it.toInt()) }
    val minutes = when {
        empty -> listOf(0, 0, 0, 0, 0, 0, 0)
        selectedDay -> listOf(0, 25, 40, 0, 0, 95, 0)
        else -> listOf(25, 45, 0, 75, 120, 95, 35)
    }
    val outcomes = listOf(false, false, false, null, true, true, false)
    val days = dates.indices.map { index ->
        AnalyticsDay(dates[index], minutes[index], questMet = outcomes[index])
    }
    val games = listOf(
        AnalyticsGame(
            appId = 440L,
            name = "Hades II",
            iconUrl = fixtureArt("hades-icon"),
            minutes = 165,
            headerUrl = fixtureArt("hades-header"),
            heroCapsuleUrl = fixtureArt("hades-hero"),
        ),
        AnalyticsGame(
            appId = 220L,
            name = "Outer Wilds",
            iconUrl = fixtureArt("outer-wilds-icon"),
            minutes = 120,
            headerUrl = fixtureArt("outer-wilds-header"),
            heroCapsuleUrl = fixtureArt("outer-wilds-hero"),
        ),
        AnalyticsGame(
            appId = 610L,
            name = "Celeste",
            iconUrl = fixtureArt("celeste-icon"),
            minutes = 70,
        ),
    ).takeUnless { empty }.orEmpty()
    val gamesByDate = days.filter { it.minutes > 0 }.mapIndexed { index, day ->
        val played = if (day.date == FIXED_TODAY.minusDays(1)) {
            listOf(games[0].copy(minutes = 60), games[1].copy(minutes = day.minutes - 60))
        } else listOf(games[index % games.size].copy(minutes = day.minutes))
        day.date to played
    }.toMap()
    val playMix = derivePlayMix(gamesByDate.map { (date, played) ->
        DatedCreditedTotal(date, played.sumOf { it.minutes.toLong() }, played.associate { it.appId to it.minutes.toLong() })
    })
    val ranked = playMix.map { share -> games.first { it.appId == share.appId }.copy(minutes = share.minutes.toInt()) }
    return AnalyticsUiState(
        loading = false,
        configured = true,
        window = window,
        windowBounds = window.resolve(),
        earliestTrackedDate = FIXED_TODAY.minusDays(20),
        cachedLibraryCounts = screenshotCachedLibraryCounts,
        canStepEarlier = true,
        canStepLater = false,
        isCurrentWindow = true,
        headline = when {
            empty -> AnalyticsHeadline.NoData
            selectedDay -> AnalyticsHeadline.LeadingGame(ranked.first())
            else -> AnalyticsHeadline.Compared(currentMinutes = minutes.sum(), previousMinutes = 320)
        },
        comparison = if (empty || selectedDay) null else AnalyticsComparison(
            currentBounds = AnalyticsWindowBounds(dates.first(), dates.last()),
            previousBounds = AnalyticsWindowBounds(dates.first().minusMonths(1), dates.last().minusMonths(1)),
            current = AnalyticsPeriodFacts(minutes.sum().toLong(), days.count { it.minutes > 0 }, ranked.size),
            previous = AnalyticsPeriodFacts(320, 5, 3),
        ),
        dailyMinutes = days,
        questThreshold = 45,
        currentStreak = 4,
        longestStreak = 9,
        questMetDaysCount = days.count { it.questMet == true },
        questOutcomesAvailableDayCount = days.count { it.questMet != null },
        questOutcomesUnavailableDayCount = days.count { it.questMet == null },
        topGames = ranked,
        playMix = playMix,
        rarityBreakdown = if (empty) {
            RarityBreakdown()
        } else {
            RarityBreakdown(common = 87, uncommon = 24, rare = 8, epic = 3, legendary = 1)
        },
        rarestAchievements = if (empty) {
            emptyList()
        } else {
            listOf(
                AnalyticsRarityAchievement(
                    appId = 440L,
                    gameName = "Hades II",
                    achievementName = "A rare escape",
                    rarityPercent = 0.4,
                    tier = RarityTier.LEGENDARY,
                ),
                AnalyticsRarityAchievement(
                    appId = 220L,
                    gameName = "Outer Wilds",
                    achievementName = "The final loop",
                    rarityPercent = 1.8,
                    tier = RarityTier.EPIC,
                ),
            )
        },
        sessionInsights = if (empty) SessionInsights() else SessionInsights(8, 48, 112),
        timeOfDayPattern = if (empty) {
            TimeOfDayPattern()
        } else {
            TimeOfDayPattern(morningMinutes = 25, afternoonMinutes = 75, eveningMinutes = 180, nightMinutes = 115)
        },
        gamesByDate = gamesByDate,
        familySharedMinutes = if (empty) 0 else 35,
    )
}

/** Allocations-only insights: played minutes and games are real, session/time-of-day say why not. */
private fun analyticsAllocationsOnlyState(): AnalyticsUiState {
    val window = AnalyticsWindow(FIXED_TODAY, AnalyticsWindowLength.ONE_MONTH)
    val shares = listOf(27, 26, 26, 26)
    val dates = (3 downTo 0).map { FIXED_TODAY.minusDays(it.toLong()) }
    val game = AnalyticsGame(
        appId = 440L,
        name = "Hades II",
        iconUrl = fixtureArt("hades-icon"),
        minutes = 105,
        headerUrl = fixtureArt("hades-header"),
        heroCapsuleUrl = fixtureArt("hades-hero"),
        estimatedMinutes = 105,
    )
    val shareFor = { date: LocalDate, minutes: Int ->
        RecoveryWindowShare(
            kind = RecoveryExplanationKind.MULTI_DAY_ESTIMATE,
            creditedDate = null,
            windowStart = FIXED_TODAY.minusDays(3),
            windowEnd = FIXED_TODAY,
            zone = "UTC",
            windowTotalMinutes = 105,
            shareMinutes = minutes,
        )
    }
    val days = dates.mapIndexed { index, date ->
        AnalyticsDay(date = date, minutes = shares[index], estimatedMinutes = shares[index])
    }
    return AnalyticsUiState(
        loading = false,
        configured = true,
        window = window,
        windowBounds = window.resolve(),
        earliestTrackedDate = FIXED_TODAY.minusDays(3),
        canStepEarlier = true,
        canStepLater = false,
        isCurrentWindow = true,
        headline = AnalyticsHeadline.LeadingGame(game),
        dailyMinutes = days,
        questThreshold = 45,
        currentStreak = 0,
        longestStreak = 0,
        questMetDaysCount = 0,
        questOutcomesAvailableDayCount = 0,
        questOutcomesUnavailableDayCount = days.size,
        topGames = listOf(game),
        playMix = listOf(com.example.backlogium.ui.analytics.AnalyticsPlayShare(game.appId, 105, 100.0)),
        sessionInsights = SessionInsights(),
        timeOfDayPattern = TimeOfDayPattern(),
        gamesByDate = dates.mapIndexed { index, date ->
            date to listOf(game.copy(minutes = shares[index], estimatedMinutes = shares[index]))
        }.toMap(),
        finalizedSessionStatsUnavailable = true,
        timeOfDayUnavailable = true,
        estimatedSharesByDate = dates.mapIndexed { index, date ->
            date to listOf(shareFor(date, shares[index]))
        }.toMap(),
        estimatedShares = listOf(shareFor(FIXED_TODAY, 105)),
    )
}

private fun settingsState(
    healthy: Boolean = false,
    attention: Boolean = false,
): SettingsUiState = SettingsUiState(
    loading = false,
    configured = true,
    steamId = "76561198000000000",
    apiKeyMasked = "••••••••••••••••",
    lastSyncAt = FIXED_SCREEN_TIME_MILLIS - 47 * 60_000L,
    lastSyncError = if (attention) "Sync failed" else null,
    isSyncing = attention,
    isReconciling = attention,
    cloudHealthy = if (healthy) true else if (attention) false else null,
    genreEnrichmentStatus = when {
        attention -> GenreEnrichmentStatus.RETRYING
        healthy -> GenreEnrichmentStatus.IDLE
        else -> GenreEnrichmentStatus.QUEUED
    },
    storedSteamAssetCount = 328,
    storedSteamAssetBytes = 48_200_000L,
    hasSteamAssetInventory = true,
)

/** The fake owns every art request in this host, so screenshot composition never reaches the web. */
private class FixtureArtworkFetcher(private val uri: Uri, private val unavailable: Boolean) : Fetcher {
    override suspend fun fetch(): DrawableResult {
        if (unavailable) throw IllegalStateException("Missing fixture cover")
        return DrawableResult(
        drawable = ColorDrawable(fixtureArtworkColor(uri)),
        isSampled = false,
        dataSource = DataSource.MEMORY,
        )
    }

    class Factory(private val unavailable: Boolean = false) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher =
            FixtureArtworkFetcher(data, unavailable)
    }
}

private fun fixtureArtworkColor(uri: Uri): Int {
    val hash = uri.toString().hashCode()
    val red = 56 + (hash and 0x7f)
    val green = 56 + ((hash ushr 8) and 0x7f)
    val blue = 56 + ((hash ushr 16) and 0x7f)
    return AndroidColor.rgb(red, green, blue)
}

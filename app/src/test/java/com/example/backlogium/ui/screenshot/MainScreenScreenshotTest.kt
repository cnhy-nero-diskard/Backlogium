package com.example.backlogium.ui.screenshot

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.example.backlogium.ui.library.wishlistSaleEndDateTime
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.LooperMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun MainScreenshotTestBase.scrollToBundleControl(description: String) {
    composeRule.mainClock.autoAdvance = true
    try {
        composeRule.onNodeWithContentDescription(description).performScrollTo().assertIsDisplayed()
    } finally {
        composeRule.mainClock.autoAdvance = false
    }
}

private fun MainScreenshotTestBase.expandSingleHistoryAllocation() {
    composeRule.onNodeWithContentDescription("Celeste, 1 hr 10 mins played").performClick()
    composeRule.onNodeWithText("1 hr 10 mins estimated · exact session times unavailable").assertIsDisplayed()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = NARROW_SCREEN_QUALIFIERS)
internal class MainScreenScreenshotNarrowTest : MainScreenshotTestBase() {
    @Test
    fun libraryToolsNarrowBaseline() {
        showFixture(MainFixtureKind.LIBRARY_POPULATED, darkTheme = true)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("Library tools").performClick()
        composeRule.onNodeWithText("Compact grid").assertIsDisplayed()
        composeRule.onNodeWithText("What the symbols mean").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage("alternatives/library/tools/dark/narrow.png")
    }

    @Test
    fun libraryFiltersNarrowBaseline() {
        showFixture(MainFixtureKind.LIBRARY_READY_TO_PLAY, darkTheme = false, fontScale = 1.3f)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("Filters (1)").performClick()
        composeRule.onNodeWithText("The completion-times dataset has no entry", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Search genres").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage("alternatives/library/filters/light/narrow.png")
    }

    @Test
    fun libraryTagsNarrowBaseline() {
        showFixture(MainFixtureKind.LIBRARY_TAGS, darkTheme = true, fontScale = 1.3f)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("Filters (4)").performClick()
        composeRule.onNodeWithText("Choose tags").performClick()
        composeRule.onNodeWithText("Included · 96 games").assertIsDisplayed()
        composeRule.onNode(isDialog() and hasAnyDescendant(hasText("Search tags")))
            .captureRoboImage("alternatives/library/tags/dark/narrow.png")
    }

    @Test
    fun libraryWishlistBundlesCompactCollapsed() = captureFixture(
        "alternatives/library/wishlist-bundles-compact/dark/narrow.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT,
        darkTheme = true,
    )

    @Test
    fun libraryWishlistBundlesCompactExpanded() = captureFixture(
        "alternatives/library/wishlist-bundles-compact-expanded/dark/narrow.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_COMPACT_EXPANDED,
        darkTheme = true,
    ) { scrollToBundleControl("Contents of $BUNDLE_FIXTURE_LONG_NAME") }

    @Test
    fun derivedCollectionsNarrowBaseline() {
        captureFixture("alternatives/collections/derived/dark/narrow.png", MainFixtureKind.DERIVED_COLLECTIONS, darkTheme = true)
    }
    @Test
    fun homePopulatedLightBaseline() {
        captureFixture("main/home/populated/light/narrow.png", MainFixtureKind.HOME_POPULATED, darkTheme = false)
    }

    @Test
    fun homePopulatedDarkBaseline() {
        captureFixture("main/home/populated/dark/narrow.png", MainFixtureKind.HOME_POPULATED, darkTheme = true) {
            composeRule.onNodeWithText("XP attributed today · 38").assertIsDisplayed()
        }
    }

    @Test
    fun libraryPopulatedLightBaseline() {
        captureFixture("main/library/populated/light/narrow.png", MainFixtureKind.LIBRARY_POPULATED, darkTheme = false)
    }

    @Test
    fun libraryPopulatedDarkBaseline() {
        captureFixture("main/library/populated/dark/narrow.png", MainFixtureKind.LIBRARY_POPULATED, darkTheme = true) {
            // A configured wishlist adds only its tab: Your games leads with Focus and no wanted rows.
            composeRule.onNodeWithText("Wishlist").assertIsDisplayed()
            composeRule.onNodeWithText("Focus").assertIsDisplayed()
            composeRule.onNodeWithText("Silksong").assertDoesNotExist()
        }
    }

    // Large text: rows keep every metric line, the tab row and search/tools row hold, and the
    // selection bar keeps its actions. Narrow is the width where these break first.
    @Test
    fun libraryLargeFontBaseline() = captureFixture(
        "alternatives/library/large-font/dark/narrow.png",
        MainFixtureKind.LIBRARY_POPULATED,
        darkTheme = true,
        fontScale = 2f,
    )

    @Test
    fun libraryGridLargeFontBaseline() = captureFixture(
        "alternatives/library/grid-large-font/light/narrow.png",
        MainFixtureKind.LIBRARY_GRID,
        darkTheme = false,
        fontScale = 1.3f,
    )

    @Test
    fun librarySelectionLargeFontBaseline() = captureFixture(
        "alternatives/library/selection-large-font/dark/narrow.png",
        MainFixtureKind.LIBRARY_SELECTION,
        darkTheme = true,
        fontScale = 2f,
    ) {
        // "2 games selected" cannot fit beside three actions at 2x text, so the bar shows the count.
        composeRule.onNodeWithText("2").assertIsDisplayed()
    }

    @Test
    fun libraryReadyToPlayNarrowBaseline() {
        captureFixture(
            "alternatives/library/ready-to-play/dark/narrow.png",
            MainFixtureKind.LIBRARY_READY_TO_PLAY,
            darkTheme = true,
        ) {
            composeRule.onNodeWithText("Ready to play").assertIsDisplayed()
            composeRule.onNodeWithText("Desktop checked", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun libraryWishlistPriceSortNarrowBaseline() {
        captureFixture(
            "alternatives/library/wishlist-prices/dark/narrow.png",
            MainFixtureKind.LIBRARY_WISHLIST_PRICE_SORT_COMPACT,
            darkTheme = true,
        ) {
            composeRule.onNodeWithContentDescription("Sort wishlist").assertIsDisplayed()
            composeRule.onNodeWithText("Current prices — USD").assertIsDisplayed()
            composeRule.onNodeWithText("Previously observed prices — USD").assertIsDisplayed()
            composeRule.onNodeWithText("Not comparable").assertIsDisplayed()
            composeRule.onNodeWithText("23h left").assertIsDisplayed()
            composeRule.onNodeWithText("1d 12h left").assertIsDisplayed()
            composeRule.onNodeWithText("Sale end unknown").assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(wishlistSaleEndDateTime(WISHLIST_FIXTURE_SALE_END, compact = true), useUnmergedTree = true)
                .assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val deadline = layouts.single()
            assertFalse("Sale deadline overflows ${deadline.size} in ${deadline.lineCount} lines", deadline.hasVisualOverflow)
            layouts.clear()
            composeRule.onNodeWithText("Previous price · Jan 14, 2026", useUnmergedTree = true)
                .assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(layouts.single().hasVisualOverflow)
        }
    }

    @Test
    fun historyPopulatedLightBaseline() {
        captureFixture("main/history/populated/light/narrow.png", MainFixtureKind.HISTORY_POPULATED, darkTheme = false)
    }

    @Test
    fun historyPopulatedDarkBaseline() {
        captureFixture("main/history/populated/dark/narrow.png", MainFixtureKind.HISTORY_POPULATED, darkTheme = true) {
            composeRule.onNodeWithText("38 XP attributed · current rules").assertIsDisplayed()
        }
    }

    @Test
    fun historyUnlockEvidenceDarkNarrowBaseline() = captureFixture(
        "alternatives/history/unlock-evidence/dark/narrow.png", MainFixtureKind.HISTORY_UNLOCK_EVIDENCE, darkTheme = true,
    ) {
        composeRule.onNodeWithText("Playtime unknown").assertIsDisplayed()
        composeRule.onNodeWithText("40 XP attributed · current rules").assertIsDisplayed()
        composeRule.onNodeWithText("App 9,999").assertIsDisplayed()
        composeRule.onNodeWithText("Saved XP is updating").assertIsDisplayed()
    }

    @Test
    fun historyAllocationsSingleLightBaseline() {
        captureFixture("main/history/allocations-single/light/narrow.png", MainFixtureKind.HISTORY_ALLOCATION_SINGLE, darkTheme = false) {
            expandSingleHistoryAllocation()
        }
    }

    @Test
    fun historyAllocationsSingleDarkBaseline() {
        captureFixture("main/history/allocations-single/dark/narrow.png", MainFixtureKind.HISTORY_ALLOCATION_SINGLE, darkTheme = true) {
            expandSingleHistoryAllocation()
        }
    }

    @Test
    fun historyAllocationsMultiLightBaseline() {
        captureFixture("main/history/allocations-multi/light/narrow.png", MainFixtureKind.HISTORY_ALLOCATION_MULTI, darkTheme = false)
    }

    @Test
    fun historyAllocationsMultiDarkBaseline() {
        captureFixture("main/history/allocations-multi/dark/narrow.png", MainFixtureKind.HISTORY_ALLOCATION_MULTI, darkTheme = true)
    }

    @Test
    fun historyMixedLightBaseline() {
        captureFixture("main/history/mixed/light/narrow.png", MainFixtureKind.HISTORY_MIXED, darkTheme = false)
    }

    @Test
    fun historyMixedDarkBaseline() {
        captureFixture("main/history/mixed/dark/narrow.png", MainFixtureKind.HISTORY_MIXED, darkTheme = true)
    }

    @Test
    fun historyUnavailableLightNarrowBaseline() {
        captureFixture("main/history/unavailable/light/narrow.png", MainFixtureKind.HISTORY_UNAVAILABLE, darkTheme = false)
    }

    @Test
    fun historyUnavailableDarkNarrowBaseline() {
        captureFixture("main/history/unavailable/dark/narrow.png", MainFixtureKind.HISTORY_UNAVAILABLE, darkTheme = true)
    }

    @Test
    fun analyticsPopulatedLightBaseline() {
        captureFixture("main/analytics/populated/light/narrow.png", MainFixtureKind.ANALYTICS_POPULATED, darkTheme = false)
    }

    @Test
    fun analyticsPopulatedDarkBaseline() {
        captureFixture("main/analytics/populated/dark/narrow.png", MainFixtureKind.ANALYTICS_POPULATED, darkTheme = true)
    }

    @Test
    fun analyticsCachedLibraryIsInLifetime() {
        captureFixture(
            "alternatives/analytics/cached-library/dark/narrow.png",
            MainFixtureKind.ANALYTICS_POPULATED,
            darkTheme = true,
        ) {
            composeRule.mainClock.autoAdvance = true
            try {
                composeRule.onNodeWithText("Wishlist has its own count.", substring = true)
                    .performScrollTo().assertIsDisplayed()
                composeRule.onNodeWithText("Lifetime").assertIsDisplayed()
                composeRule.onNodeWithText("Cached library · All time").assertIsDisplayed()
                composeRule.onNodeWithText("357 cached entries").assertIsDisplayed()
                composeRule.onNodeWithText("345 visible · 12 hidden").assertIsDisplayed()
            } finally {
                composeRule.mainClock.autoAdvance = false
            }
        }
    }

    @Test
    fun analyticsAllocationsOnlyLightBaseline() {
        captureFixture("main/analytics/allocations-only/light/narrow.png", MainFixtureKind.ANALYTICS_ALLOCATIONS_ONLY, darkTheme = false)
    }

    @Test
    fun analyticsAllocationsOnlyDarkBaseline() {
        captureFixture("main/analytics/allocations-only/dark/narrow.png", MainFixtureKind.ANALYTICS_ALLOCATIONS_ONLY, darkTheme = true)
    }

    @Test
    fun settingsOverviewLightBaseline() {
        captureFixture("main/settings/overview/light/narrow.png", MainFixtureKind.SETTINGS_OVERVIEW, darkTheme = false)
    }

    @Test
    fun settingsOverviewDarkBaseline() {
        captureFixture("main/settings/overview/dark/narrow.png", MainFixtureKind.SETTINGS_OVERVIEW, darkTheme = true)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class MainScreenScreenshotStandardTest : MainScreenshotTestBase() {
    @Test
    fun libraryLegendStandardBaseline() {
        showFixture(MainFixtureKind.LIBRARY_POPULATED, darkTheme = true)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("Library tools").performClick()
        composeRule.onNodeWithText("What the symbols mean").performClick()
        composeRule.onNodeWithText("Returned to play").performScrollTo().assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage("alternatives/library/symbols/dark/standard.png")
    }

    @Test
    fun librarySortStandardBaseline() {
        showFixture(MainFixtureKind.LIBRARY_POPULATED, darkTheme = false)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("Change sort order").performClick()
        composeRule.onNodeWithText("Added recently").assertIsDisplayed()
        composeRule.onNode(isPopup()).captureLibraryGradientScreenshot("alternatives/library/sort/light/standard.png")
    }

    // Densest grid at default text: two-line titles and the playing tile's "Playing now" line.
    @Test
    fun libraryCompactGridBaseline() = captureFixture(
        "alternatives/library/compact-grid/dark/standard.png",
        MainFixtureKind.LIBRARY_COMPACT_GRID,
        darkTheme = true,
    )

    @Test
    fun libraryWishlistBundlesListCollapsed() = captureFixture(
        "alternatives/library/wishlist-bundles-list/dark/standard.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST,
        darkTheme = true,
    )

    @Test
    fun libraryWishlistBundlesListExpanded() = captureFixture(
        "alternatives/library/wishlist-bundles-list-expanded/dark/standard.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST_EXPANDED,
        darkTheme = true,
    )

    @Test
    fun libraryWishlistBundleContentsLight() = captureFixture(
        "alternatives/library/wishlist-bundle-contents/light/standard.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_LIST_EXPANDED,
        darkTheme = false,
    ) {
        composeRule.mainClock.autoAdvance = true
        try {
            composeRule.onNodeWithContentDescription("Contents of $BUNDLE_FIXTURE_LONG_NAME")
                .performScrollTo().performClick()
            composeRule.onNodeWithContentDescription("Open Mountain art book on Steam").assertIsDisplayed()
            composeRule.onNodeWithText("DLC for Celeste").assertIsDisplayed()
        } finally {
            composeRule.mainClock.autoAdvance = false
        }
    }

    @Test
    fun libraryWishlistBundlesGridCollapsed() = captureFixture(
        "alternatives/library/wishlist-bundles-grid/dark/standard.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID,
        darkTheme = true,
    )

    @Test
    fun libraryWishlistBundlesGridExpanded() = captureFixture(
        "alternatives/library/wishlist-bundles-grid-expanded/dark/standard.png",
        MainFixtureKind.LIBRARY_WISHLIST_BUNDLES_GRID_EXPANDED,
        darkTheme = true,
    ) { scrollToBundleControl("Open $BUNDLE_FIXTURE_RETAINED_NAME on Steam") }

    @Test
    fun derivedCollectionsStandardBaseline() {
        captureFixture("alternatives/collections/derived/dark/standard.png", MainFixtureKind.DERIVED_COLLECTIONS, darkTheme = true)
    }
    @Test
    fun homePopulatedLightBaseline() {
        captureFixture("main/home/populated/light/standard.png", MainFixtureKind.HOME_POPULATED, darkTheme = false)
    }

    @Test
    fun homePopulatedDarkBaseline() {
        captureFixture("main/home/populated/dark/standard.png", MainFixtureKind.HOME_POPULATED, darkTheme = true)
    }

    @Test
    fun libraryPopulatedLightBaseline() {
        captureFixture("main/library/populated/light/standard.png", MainFixtureKind.LIBRARY_POPULATED, darkTheme = false)
    }

    @Test
    fun libraryPopulatedDarkBaseline() {
        captureFixture("main/library/populated/dark/standard.png", MainFixtureKind.LIBRARY_POPULATED, darkTheme = true)
    }

    @Test
    fun libraryWishlistPriceSortStandardBaseline() {
        captureFixture(
            "alternatives/library/wishlist-prices/dark/standard.png",
            MainFixtureKind.LIBRARY_WISHLIST_PRICE_SORT,
            darkTheme = true,
        ) {
            composeRule.onNodeWithContentDescription("Sort wishlist").assertIsDisplayed()
            composeRule.onNodeWithText("Current prices — USD").assertIsDisplayed()
            composeRule.onNodeWithText("Previously observed prices — USD").assertIsDisplayed()
            composeRule.onNodeWithText("Not comparable").assertIsDisplayed()
            composeRule.onNodeWithText("Ends ${wishlistSaleEndDateTime(WISHLIST_FIXTURE_SALE_END)}").assertIsDisplayed()
            composeRule.onNodeWithText("23h left").assertIsDisplayed()
            composeRule.onNodeWithText("1d 12h left").assertIsDisplayed()
            composeRule.onNodeWithText("Sale end unknown").assertIsDisplayed()
        }
    }

    @Test
    fun historyPopulatedLightBaseline() {
        captureFixture("main/history/populated/light/standard.png", MainFixtureKind.HISTORY_POPULATED, darkTheme = false)
    }

    @Test
    fun historyPopulatedDarkBaseline() {
        captureFixture("main/history/populated/dark/standard.png", MainFixtureKind.HISTORY_POPULATED, darkTheme = true)
    }

    @Test
    fun historyAllocationsSingleLightBaseline() {
        captureFixture("main/history/allocations-single/light/standard.png", MainFixtureKind.HISTORY_ALLOCATION_SINGLE, darkTheme = false) {
            expandSingleHistoryAllocation()
        }
    }

    @Test
    fun historyAllocationsSingleDarkBaseline() {
        captureFixture("main/history/allocations-single/dark/standard.png", MainFixtureKind.HISTORY_ALLOCATION_SINGLE, darkTheme = true) {
            expandSingleHistoryAllocation()
        }
    }

    @Test
    fun historyAllocationsMultiLightBaseline() {
        captureFixture("main/history/allocations-multi/light/standard.png", MainFixtureKind.HISTORY_ALLOCATION_MULTI, darkTheme = false)
    }

    @Test
    fun historyAllocationsMultiDarkBaseline() {
        captureFixture("main/history/allocations-multi/dark/standard.png", MainFixtureKind.HISTORY_ALLOCATION_MULTI, darkTheme = true)
    }

    @Test
    fun historyMixedLightBaseline() {
        captureFixture("main/history/mixed/light/standard.png", MainFixtureKind.HISTORY_MIXED, darkTheme = false)
    }

    @Test
    fun historyMixedDarkBaseline() {
        captureFixture("main/history/mixed/dark/standard.png", MainFixtureKind.HISTORY_MIXED, darkTheme = true)
    }

    @Test
    fun analyticsPopulatedLightBaseline() {
        captureFixture("main/analytics/populated/light/standard.png", MainFixtureKind.ANALYTICS_POPULATED, darkTheme = false)
    }

    @Test
    fun analyticsPopulatedDarkBaseline() {
        captureFixture("main/analytics/populated/dark/standard.png", MainFixtureKind.ANALYTICS_POPULATED, darkTheme = true)
    }

    @Test
    fun analyticsAllocationsOnlyLightBaseline() {
        captureFixture("main/analytics/allocations-only/light/standard.png", MainFixtureKind.ANALYTICS_ALLOCATIONS_ONLY, darkTheme = false)
    }

    @Test
    fun analyticsAllocationsOnlyDarkBaseline() {
        captureFixture("main/analytics/allocations-only/dark/standard.png", MainFixtureKind.ANALYTICS_ALLOCATIONS_ONLY, darkTheme = true)
    }

    @Test
    fun settingsOverviewLightBaseline() {
        captureFixture("main/settings/overview/light/standard.png", MainFixtureKind.SETTINGS_OVERVIEW, darkTheme = false)
    }

    @Test
    fun wishlistStorefrontAutoBaseline() {
        captureFixture(
            "alternatives/settings/wishlist-storefront/dark/standard.png",
            MainFixtureKind.SETTINGS_WISHLIST_STOREFRONT,
            darkTheme = true,
        ) {
            composeRule.onNodeWithText("Wishlist storefront").assertIsDisplayed()
            composeRule.onNodeWithText("Auto").assertIsDisplayed()
        }
    }

    @Test
    fun settingsOverviewDarkBaseline() {
        captureFixture("main/settings/overview/dark/standard.png", MainFixtureKind.SETTINGS_OVERVIEW, darkTheme = true)
    }

    @Test
    fun historyUnavailableLightStandardBaseline() {
        captureFixture("main/history/unavailable/light/standard.png", MainFixtureKind.HISTORY_UNAVAILABLE, darkTheme = false)
    }

    @Test
    fun historyUnavailableDarkStandardBaseline() {
        captureFixture("main/history/unavailable/dark/standard.png", MainFixtureKind.HISTORY_UNAVAILABLE, darkTheme = true)
    }

    @Test
    fun homeNowPlayingDarkStandardBaseline() {
        captureFixture("alternatives/home/now-playing/dark/standard.png", MainFixtureKind.HOME_NOW_PLAYING, darkTheme = true)
    }

    @Test
    fun homeFirstLoadDarkStandardBaseline() {
        captureFixture("alternatives/home/first-load/dark/standard.png", MainFixtureKind.HOME_FIRST_LOAD, darkTheme = true)
    }

    @Test
    fun libraryCombinedFilterNoResultsDarkStandardBaseline() {
        captureFixture("alternatives/library/combined-filter-no-results/dark/standard.png", MainFixtureKind.LIBRARY_NO_RESULTS, darkTheme = true)
    }

    @Test
    fun librarySelectionDarkStandardBaseline() {
        captureFixture("alternatives/library/selection/dark/standard.png", MainFixtureKind.LIBRARY_SELECTION, darkTheme = true)
    }

    @Test
    fun historyEmptyDarkStandardBaseline() {
        captureFixture("alternatives/history/empty/dark/standard.png", MainFixtureKind.HISTORY_EMPTY, darkTheme = true)
        composeRule.onNodeWithText("Cloud activity").assertIsDisplayed()
    }

    @Test
    fun analyticsSelectedDayDarkStandardBaseline() {
        captureFixture("alternatives/analytics/selected-day/dark/standard.png", MainFixtureKind.ANALYTICS_SELECTED_DAY, darkTheme = true)
    }

    @Test
    fun analyticsEmptyWindowDarkStandardBaseline() {
        captureFixture("alternatives/analytics/empty-window/dark/standard.png", MainFixtureKind.ANALYTICS_EMPTY_WINDOW, darkTheme = true)
    }

    @Test
    fun settingsHealthyDarkStandardBaseline() {
        captureFixture("alternatives/settings/healthy/dark/standard.png", MainFixtureKind.SETTINGS_HEALTHY, darkTheme = true)
    }

    @Test
    fun settingsAttentionDarkStandardBaseline() {
        captureFixture("alternatives/settings/attention/dark/standard.png", MainFixtureKind.SETTINGS_ATTENTION, darkTheme = true)
    }
}

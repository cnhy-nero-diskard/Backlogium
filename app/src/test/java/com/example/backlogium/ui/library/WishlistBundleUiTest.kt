package com.example.backlogium.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.screenshot.BUNDLE_FIXTURE_GAME
import com.example.backlogium.ui.screenshot.BUNDLE_FIXTURE_LONG_NAME
import com.example.backlogium.ui.screenshot.BUNDLE_FIXTURE_RETAINED_NAME
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.screenshot.screenshotBundleWishlistState
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w320dp-h720dp-mdpi")
class WishlistBundleUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val wishlist = mutableStateOf(screenshotBundleWishlistState(expanded = false))
    private val wishlistTab = LibraryVisitState().apply { selectTab(LibraryTab.WISHLIST) }
    private val library = mutableStateOf(LibraryUiState(loading = false, libraryEmpty = true))
    private val fontScale = mutableStateOf(1f)
    private val opened = mutableListOf<String>()

    @Test fun allDensitiesProvideSeparateGameBundleAndDisclosureActions() {
        renderLibrary()
        val description = "2 bundles for $BUNDLE_FIXTURE_GAME"
        for (density in GameListDensity.entries) {
            compose.runOnIdle { library.value = library.value.copy(density = density) }
            val disclosure = compose.onNodeWithContentDescription(description)
            val game = compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_GAME on Steam")
            disclosure.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            val cardBounds = game.getUnclippedBoundsInRoot()
            val buttonBounds = disclosure.getUnclippedBoundsInRoot()
            assertTrue(
                "Bundle control must sit below the game link across the $density card",
                buttonBounds.top >= cardBounds.bottom &&
                    buttonBounds.left == cardBounds.left && buttonBounds.right == cardBounds.right,
            )
            assertTrue(
                "Bundle control needs a 48 dp touch target",
                buttonBounds.bottom - buttonBounds.top >= 48.dp &&
                    buttonBounds.right - buttonBounds.left >= 48.dp,
            )
            disclosure.performTouchInput { click() }
            disclosure.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("more vs. game · +3 items", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNode(hasText("−20% total") and hasText("$23.99")).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("3 games · 1 DLC").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("2 wishlisted").assertDoesNotExist()
            compose.onNodeWithText("Public ·", substring = true).assertDoesNotExist()
            val pricingTerms = compose.onNodeWithText("Must Purchase Together", substring = true)
            pricingTerms.assertDoesNotExist()
            val pricing = compose.onNodeWithContentDescription("Price details for $BUNDLE_FIXTURE_LONG_NAME").performScrollTo()
            val pricingBounds = pricing.getUnclippedBoundsInRoot()
            assertTrue("Price details needs a 48 dp touch target", pricingBounds.bottom - pricingBounds.top >= 48.dp)
            pricing.performTouchInput { click() }
            compose.onNodeWithText("Public set price · US · USD").assertIsDisplayed()
            compose.onNodeWithText("20% off", substring = true).assertIsDisplayed()
            compose.onNodeWithText("10% bundle discount").assertIsDisplayed()
            pricingTerms.assertIsDisplayed()
            compose.onNodeWithText("Close").performClick()
            val dlc = compose.onNodeWithContentDescription("Open Mountain art book on Steam")
            dlc.assertDoesNotExist()
            val contents = compose.onNodeWithContentDescription("Contents of $BUNDLE_FIXTURE_LONG_NAME")
            contents.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
                .performClick()
            dlc.performScrollTo().assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Owned"))
            compose.onNodeWithContentDescription("Open A Short Hike on Steam").performScrollTo().assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Owned"))
            compose.onNodeWithText("DLC for Celeste").performScrollTo().assertIsDisplayed()
            for (name in listOf(BUNDLE_FIXTURE_GAME, "Tunic")) {
                compose.onNode(hasContentDescription("Open $name on Steam") and hasContentDescription("Game"))
                    .performScrollTo()
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Wishlisted"))
                    .performTouchInput { click() }
            }
            dlc.performScrollTo().performTouchInput { click() }
            contents.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
                .performClick()
            dlc.assertDoesNotExist()
            compose.onNodeWithText("Previously no price", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("PH").assertDoesNotExist()
            compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_LONG_NAME on Steam").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_RETAINED_NAME on Steam").performScrollTo().performClick()
            game.performScrollTo().performTouchInput { click() }
            disclosure.performScrollTo().performClick()
            disclosure.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME).assertDoesNotExist()
        }
        val expected = listOf(
            wishlist.value.entries.first().storeUrl.trimEnd('/'),
            "https://store.steampowered.com/app/553420",
            "https://store.steampowered.com/app/3001",
            "https://store.steampowered.com/bundle/90001/",
            "https://store.steampowered.com/bundle/90002/",
            wishlist.value.entries.first().storeUrl,
        )
        assertEquals(List(GameListDensity.entries.size) { expected }.flatten(), opened)
    }

    @Test fun bundlePanelsAnimateOpenCloseAndSwitchWithinAGridRow() {
        val fixture = wishlist.value
        val (first, second) = fixture.entries
        val otherBundle = first.bundles.first().copy(bundleId = 90003, name = "Tunic Collection", comparison = null)
        wishlist.value = fixture.copy(entries = listOf(first, second.copy(bundles = listOf(otherBundle))) + fixture.entries.drop(2))
        library.value = library.value.copy(density = GameListDensity.GRID)
        renderLibrary()

        val firstButton = compose.onNodeWithContentDescription("2 bundles for $BUNDLE_FIXTURE_GAME").performScrollTo()
        val secondButton = compose.onNodeWithContentDescription("1 bundle for Tunic")
        val firstPanel = compose.onNodeWithTag("wishlist-bundles-${first.appId}")
        val secondPanel = compose.onNodeWithTag("wishlist-bundles-${second.appId}")
        fun advanceIntoAnimation() {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(96)
        }
        firstPanel.assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            firstButton.performClick()
            advanceIntoAnimation()
            val partiallyOpen = firstPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            compose.mainClock.advanceTimeBy(300)
            val firstHeight = firstPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            assertTrue("The first panel should grow into place", partiallyOpen > 0.dp && partiallyOpen < firstHeight)

            secondButton.performClick()
            advanceIntoAnimation()
            val outgoingHeight = firstPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            val incomingHeight = secondPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            assertTrue("The old panel should shrink during the handoff", outgoingHeight > 0.dp && outgoingHeight < firstHeight)
            compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_LONG_NAME on Steam").assertIsNotEnabled()
            compose.mainClock.advanceTimeBy(300)
            firstPanel.assertDoesNotExist()
            val secondHeight = secondPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            assertTrue("The new panel should grow during the handoff", incomingHeight > 0.dp && incomingHeight < secondHeight)
            firstButton.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            secondButton.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))

            secondButton.performClick()
            advanceIntoAnimation()
            val partiallyClosed = secondPanel.getUnclippedBoundsInRoot().let { it.bottom - it.top }
            assertTrue("The second panel should shrink before disappearing", partiallyClosed > 0.dp && partiallyClosed < secondHeight)
            compose.mainClock.advanceTimeBy(300)
            secondPanel.assertDoesNotExist()

            firstButton.performClick()
            advanceIntoAnimation()
            secondButton.performClick()
            advanceIntoAnimation()
            compose.mainClock.advanceTimeBy(300)
            firstPanel.assertDoesNotExist()
            secondButton.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun cachedSearchKeepsTheExpandedIdWhileTitlesWrapAtLargeFontSizes() {
        renderLibrary()
        compose.runOnIdle {
            fontScale.value = 1.6f
            wishlist.value = screenshotBundleWishlistState(expanded = true)
            library.value = library.value.copy(
                density = GameListDensity.COMPACT_GRID,
                filters = LibraryFilters(query = "Celeste"),
            )
        }

        compose.onNodeWithText("1 match").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME, useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val headline = layouts.single()
        assertFalse(
            "Bundle heading overflowed ${headline.layoutInput.constraints} in ${headline.lineCount} lines " +
                "(${headline.size}, text ${headline.multiParagraph.width} × ${headline.multiParagraph.height}, " +
                "width overflow ${headline.didOverflowWidth}, height overflow ${headline.didOverflowHeight})",
            headline.hasVisualOverflow,
        )
        compose.onNodeWithText("−20% total").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("3 games · 1 DLC").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters(query = "Tunic")) }
        compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME).assertDoesNotExist()
        compose.onNodeWithContentDescription("for Tunic", substring = true).assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
    }

    @Test fun retainedOnlyBundlesStayLabeledInCompactGrid() {
        val fixture = wishlist.value
        val game = fixture.entries.first()
        wishlist.value = fixture.copy(entries = listOf(game.copy(bundles = game.bundles.filterNot { it.current })))
        library.value = library.value.copy(density = GameListDensity.COMPACT_GRID)
        fontScale.value = 1.6f
        renderLibrary()

        compose.onNodeWithContentDescription("1 past bundle for $BUNDLE_FIXTURE_GAME").performScrollTo().performClick()
        compose.onNodeWithText("Previously no price", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("vs. game", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_RETAINED_NAME on Steam")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Contents of $BUNDLE_FIXTURE_RETAINED_NAME").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Open Celeste soundtrack on Steam").performScrollTo().performClick()
        assertEquals(listOf("https://store.steampowered.com/app/3002"), opened)
    }

    private fun renderLibrary() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.value)) {
                BacklogiumTheme {
                    LibraryContent(
                        state = library.value,
                        wishlistState = wishlist.value,
                        visit = wishlistTab,
                        actions = LibraryContentActions(
                            onToggleWishlistBundles = { id ->
                                wishlist.value = wishlist.value.copy(
                                    expandedBundleAppId = id.takeUnless { it == wishlist.value.expandedBundleAppId },
                                )
                            },
                            onOpenStore = { opened += it },
                        ),
                    )
                }
            }
        }
    }
}

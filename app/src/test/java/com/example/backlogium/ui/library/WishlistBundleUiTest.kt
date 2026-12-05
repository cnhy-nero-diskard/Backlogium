package com.example.backlogium.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
    private val library = mutableStateOf(LibraryUiState(loading = false, libraryEmpty = true))
    private val fontScale = mutableStateOf(1f)
    private val opened = mutableListOf<String>()

    @Test fun allDensitiesProvideSeparateGameBundleAndDisclosureActions() {
        renderLibrary()
        val description = "1 bundle for $BUNDLE_FIXTURE_GAME"
        for (density in GameListDensity.entries) {
            compose.runOnIdle { library.value = library.value.copy(density = density) }
            val disclosure = compose.onNodeWithContentDescription(description)
            val game = compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_GAME on Steam")
            disclosure.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            val cardBounds = game.getUnclippedBoundsInRoot()
            val buttonBounds = disclosure.getUnclippedBoundsInRoot()
            assertTrue(
                "Bundle control must be inside the $density card",
                buttonBounds.top >= cardBounds.top && buttonBounds.bottom <= cardBounds.bottom &&
                    buttonBounds.left >= cardBounds.left && buttonBounds.right <= cardBounds.right,
            )
            assertTrue(
                "Bundle control needs a 48 dp touch target",
                buttonBounds.bottom - buttonBounds.top >= 48.dp &&
                    buttonBounds.right - buttonBounds.left >= 48.dp,
            )
            disclosure.performTouchInput { click() }
            disclosure.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
            compose.onNodeWithText("2 wishlisted").performScrollTo().assertIsDisplayed()
            val dlc = compose.onNodeWithText("Mountain art book · DLC for Celeste")
            dlc.assertDoesNotExist()
            val contents = compose.onNodeWithContentDescription("Contents of $BUNDLE_FIXTURE_LONG_NAME")
            contents.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
                .performClick()
            dlc.performScrollTo().assertIsDisplayed()
            contents.performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
                .performClick()
            dlc.assertDoesNotExist()
            compose.onNodeWithText("Price unavailable").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Seen ", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_LONG_NAME on Steam").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Open $BUNDLE_FIXTURE_RETAINED_NAME on Steam").performScrollTo().performClick()
            game.performScrollTo().performTouchInput { click() }
            disclosure.performScrollTo().performClick()
            disclosure.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
            compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME).assertDoesNotExist()
        }
        val expected = listOf(
            "https://store.steampowered.com/bundle/90001/",
            "https://store.steampowered.com/bundle/90002/",
            wishlist.value.entries.first().storeUrl,
        )
        assertEquals(List(GameListDensity.entries.size) { expected }.flatten(), opened)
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

        compose.onNodeWithText("Wishlist results").assertIsDisplayed()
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
        compose.onNodeWithText("2 wishlisted").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { library.value = library.value.copy(filters = LibraryFilters(query = "Tunic")) }
        compose.onNodeWithText(BUNDLE_FIXTURE_LONG_NAME).assertDoesNotExist()
        compose.onNodeWithContentDescription("1 bundle for Tunic").assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
    }

    private fun renderLibrary() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.value)) {
                BacklogiumTheme {
                    LibraryContent(
                        state = library.value,
                        wishlistState = wishlist.value,
                        actions = LibraryContentActions(
                            onToggleWishlistBundles = { id ->
                                wishlist.value = wishlist.value.copy(
                                    expandedBundleAppId = id.takeUnless { it == wishlist.value.expandedBundleAppId },
                                )
                            },
                            onSetWishlistExpanded = { error("showing cached results did not open the wishlist") },
                            onOpenStore = { opened += it },
                        ),
                    )
                }
            }
        }
    }
}

package com.example.backlogium.ui.screenshot

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = NARROW_SCREEN_QUALIFIERS)
internal class GameDetailScreenshotNarrowTest : MainScreenshotTestBase() {
    @Test fun owned() = captureFixture("detail/owned/dark/narrow.png", MainFixtureKind.DETAIL_OWNED, true) {
        composeRule.onNodeWithText("Play on Desktop").assertDoesNotExist()
        composeRule.onNodeWithText("Check desktop again").assertDoesNotExist()
    }
    @Test fun installed() = captureFixture("detail/installed/dark/narrow.png", MainFixtureKind.DETAIL_INSTALLED, true) {
        composeRule.onNodeWithText("Installed on Gaming PC").assertIsDisplayed()
        composeRule.onNodeWithText("on disk · checked", substring = true).assertIsDisplayed()
        val launch = composeRule.onNodeWithText("Play on Desktop").assertIsDisplayed().assertIsEnabled()
        assertTrue(launch.getUnclippedBoundsInRoot().bottom <= 720.dp)
    }
    @Test fun completed() = captureFixture("detail/completed/dark/narrow.png", MainFixtureKind.DETAIL_COMPLETED, true) {
        composeRule.onNodeWithText("Every achievement unlocked").assertIsDisplayed()
    }
    @Test fun focus() = captureFixture("detail/focus/dark/narrow.png", MainFixtureKind.DETAIL_FOCUS, true, fontScale = 1.5f) {
        composeRule.onNodeWithContentDescription("Focus game").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("25% of an estimated 20 hrs to do it all").assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Portal: The Lost Chapter")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }
    @Test fun achievementsAtLargeText() = captureFixture(
        "detail/achievements-large/light/narrow.png", MainFixtureKind.DETAIL_OWNED, false, fontScale = 1.5f,
    ) {
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithTag("game-detail-list").performScrollToNode(hasText("The hidden route"))
        composeRule.onNode(hasText("First steps") and hasText("8.0% saved · 35.0% now")).assertIsDisplayed()
        composeRule.onNode(hasText("The hidden route") and hasText("Locked") and hasText("1.5% unlocked now"))
            .assertIsDisplayed()
        composeRule.mainClock.autoAdvance = false
        composeRule.waitForIdle()
    }
    @Test fun missing() = captureFixture("detail/missing/light/narrow.png", MainFixtureKind.DETAIL_MISSING, false) {
        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("Choose cover").fetchSemanticsNodes().isNotEmpty() }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("Time to beat").assertIsDisplayed()
        composeRule.onNodeWithText("Genres").assertDoesNotExist()
        composeRule.onNodeWithText("Find completion time").assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("About these numbers").assertDoesNotExist()
    }

    @Test fun aboutNumbersIsInTheBannerMenuAtLargeText() {
        showFixture(MainFixtureKind.DETAIL_MISSING, darkTheme = true, fontScale = 1.5f)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithText("About these numbers").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("More actions for A game without cached metadata").performClick()
        composeRule.onNodeWithText("About these numbers").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("about-these-numbers-panel").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText("About these numbers").assertDoesNotExist()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class GameDetailScreenshotStandardTest : MainScreenshotTestBase() {
    @Test fun owned() = captureFixture("detail/owned/light/standard.png", MainFixtureKind.DETAIL_OWNED, false) {
        composeRule.onNodeWithText("Last played Jan 15, 2026").assertIsDisplayed()
        composeRule.onNodeWithText("You’re in the top 37%").assertIsDisplayed()
        composeRule.onNode(hasText("From HowLongToBeat") and hasText("Main story") and hasText("8h")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Refresh achievements").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("About these numbers").assertDoesNotExist()
    }
    @Test fun missing() = captureFixture("detail/missing/light/standard.png", MainFixtureKind.DETAIL_MISSING, false) {
        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("Choose cover").fetchSemanticsNodes().isNotEmpty() }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("Find completion time").assertIsDisplayed().assertIsEnabled()
    }
    @Test fun shared() = captureFixture("detail/shared/dark/standard.png", MainFixtureKind.DETAIL_SHARED, true)
    @Test fun tags() = captureFixture("detail/tags/dark/standard.png", MainFixtureKind.DETAIL_TAGS, true) {
        composeRule.onNodeWithText("Chosen by Steam's players").assertIsDisplayed()
        composeRule.onNodeWithText("Show 2 more tags").assertIsDisplayed()
    }
    @OptIn(ExperimentalRoborazziApi::class)
    @Test fun menu() {
        showFixture(MainFixtureKind.DETAIL_OWNED, darkTheme = true)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("More actions for Portal: The Lost Chapter").performClick()
        composeRule.onNodeWithText("View on Steam").assertIsDisplayed()
        composeRule.onNodeWithText("Change cover").assertIsDisplayed()
        composeRule.onNodeWithText("About these numbers").assertIsDisplayed()
        composeRule.onNodeWithText("Hide this game").assertIsDisplayed()
        composeRule.waitForIdle()
        captureScreenRoboImage("detail/menu/dark/standard.png")
    }

    @Test fun achievements() {
        captureFixture("detail/achievements/dark/standard.png", MainFixtureKind.DETAIL_OWNED, true) {
            composeRule.mainClock.autoAdvance = true
            composeRule.onNodeWithTag("game-detail-list").performScrollToNode(hasText("First steps"))
            composeRule.onNode(
                hasText("First steps") and hasText("Rare · +120 XP") and
                    hasText("8.0% saved · 35.0% now"),
            ).assertIsDisplayed()
            composeRule.mainClock.autoAdvance = false
            composeRule.waitForIdle()
        }
    }
}

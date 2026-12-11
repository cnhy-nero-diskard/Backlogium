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
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("Portal: The Lost Chapter")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
    }
    @Test fun missing() = captureFixture("detail/missing/light/narrow.png", MainFixtureKind.DETAIL_MISSING, false) {
        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("Choose cover").fetchSemanticsNodes().isNotEmpty() }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("No completion estimate yet").assertIsDisplayed()
        composeRule.onNodeWithText("Find completion time").assertIsDisplayed().assertIsEnabled()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = STANDARD_SCREEN_QUALIFIERS)
internal class GameDetailScreenshotStandardTest : MainScreenshotTestBase() {
    @Test fun owned() = captureFixture("detail/owned/light/standard.png", MainFixtureKind.DETAIL_OWNED, false)
    @Test fun shared() = captureFixture("detail/shared/dark/standard.png", MainFixtureKind.DETAIL_SHARED, true)
    @OptIn(ExperimentalRoborazziApi::class)
    @Test fun menu() {
        showFixture(MainFixtureKind.DETAIL_OWNED, darkTheme = true)
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithContentDescription("More actions for Portal: The Lost Chapter").performClick()
        composeRule.onNodeWithText("View on Steam").assertIsDisplayed()
        composeRule.onNodeWithText("Change cover").assertIsDisplayed()
        composeRule.onNodeWithText("Hide this game").assertIsDisplayed()
        composeRule.waitForIdle()
        captureScreenRoboImage("detail/menu/dark/standard.png")
    }

    @Test fun achievements() {
        captureFixture("detail/achievements/dark/standard.png", MainFixtureKind.DETAIL_OWNED, true) {
            composeRule.mainClock.autoAdvance = true
            composeRule.onNodeWithTag("game-detail-list").performScrollToNode(hasText("First steps"))
            composeRule.mainClock.autoAdvance = false
            composeRule.waitForIdle()
        }
    }
}

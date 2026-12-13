package com.example.backlogium.ui.library

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Each control says what it does, and leads to the thing it says. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h800dp-mdpi")
class LibraryClarifiedControlsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private var library = LibraryUiState(
        loading = false,
        configured = true,
        libraryEmpty = false,
        goalGames = listOf(GoalGameUi(1, "Portal", "", playtimeForever = 30)),
    )
    private var clearedGenre: String? = null
    private var tagged = 0

    private fun show() {
        compose.setContent {
            BacklogiumTheme {
                LibraryContent(
                    state = library,
                    actions = LibraryContentActions(
                        onClearGenreFilter = { clearedGenre = it },
                        onUntagGoal = { tagged++ },
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun activeFilterChipsSayTheyRemove() {
        library = library.copy(filters = LibraryFilters(selectedGenreIds = setOf("strategy"), notCoveredOnly = true))
        show()
        compose.onAllNodesWithContentDescription("Remove filter").assertCountEquals(2)
        compose.onNodeWithText("strategy").performClick()
        assertEquals("strategy", clearedGenre)
    }

    @Test fun focusAndCompletionTimesAreSeparate() {
        show()
        compose.onNodeWithContentDescription("Actions for Portal").performClick()
        compose.onNodeWithText("Remove from Focus").performClick()
        compose.onNodeWithText("Remove \"Portal\" from Focus?").assertExists()
        compose.onNodeWithText("Refresh HLTB data").assertDoesNotExist()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithContentDescription("Actions for Portal").performClick()
        compose.onNodeWithText("Completion times").performClick()
        compose.onNodeWithText("Refresh HLTB data").assertExists()
        compose.onNodeWithText("Remove").assertDoesNotExist()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Refresh HLTB data").assertDoesNotExist()
        assertEquals(0, tagged)
    }

    @Test fun gridClockOpensCompletionTimes() {
        library = library.copy(density = GameListDensity.GRID)
        show()
        compose.onNodeWithContentDescription("Completion times for Portal").performClick()
        compose.onNodeWithText("Completion times").assertExists()
        compose.onNodeWithText("Refresh HLTB data").assertExists()
    }

    @Test fun toolsExplainTheSymbolsOnRequest() {
        show()
        compose.onNodeWithContentDescription("Library tools").performClick()
        compose.onNodeWithText("XP this game has earned you").assertDoesNotExist()
        compose.onNodeWithText("What the symbols mean").performScrollTo().performClick()
        compose.onNodeWithText("XP this game has earned you").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Returned to play").performScrollTo().assertIsDisplayed()
    }
}

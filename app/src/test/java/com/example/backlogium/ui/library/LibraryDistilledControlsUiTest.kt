package com.example.backlogium.ui.library

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The control area keeps one path to each action, ranked by how often it is needed. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h800dp-mdpi")
class LibraryDistilledControlsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val library = mutableStateOf(
        LibraryUiState(
            loading = false,
            configured = true,
            libraryEmpty = false,
            goalGames = listOf(GoalGameUi(1, "Only focus", "", playtimeForever = 30)),
            backlog = listOf(
                BacklogGameUi(2, "Owned two", "", playtimeForever = 0),
                BacklogGameUi(3, "Owned three", "", playtimeForever = 0),
            ),
        ),
    )
    private var cleared = 0

    private fun show() {
        compose.setContent {
            BacklogiumTheme {
                LibraryContent(
                    state = library.value,
                    actions = LibraryContentActions(
                        onClearFilters = { cleared++ },
                        onSetDensity = { library.value = library.value.copy(density = it) },
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    @Test fun toolsAreALabeledIconThatOpensTheSameSheet() {
        show()
        compose.onNodeWithText("Library tools").assertDoesNotExist()
        compose.onNodeWithContentDescription("Library tools").assertIsDisplayed().performClick()
        compose.onNodeWithText("Display density").assertIsDisplayed()
        compose.onNodeWithText("List").assertIsSelected()
        compose.onNodeWithText("Grid").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithText("Compact grid").assertIsDisplayed().performClick().assertIsSelected()
    }

    @Test fun sortIsOfferedOnlyForSectionsWithTwoOrMoreGames() {
        show()
        // Focus has one game, Your games has two: exactly one section offers sorting.
        compose.onAllNodesWithContentDescription("Change sort order").assertCountEquals(1)
        compose.onNodeWithText("1 game").assertIsDisplayed()

        compose.runOnIdle {
            library.value = library.value.copy(backlog = library.value.backlog.take(1))
        }
        compose.onAllNodesWithContentDescription("Change sort order").assertCountEquals(0)
    }

    @Test fun noMatchesKeepsEveryResetOnScreenAndOneClearAll() {
        library.value = library.value.copy(
            goalGames = emptyList(),
            backlog = emptyList(),
            filters = LibraryFilters(
                query = "unreleased",
                selectedGenreIds = setOf("strategy"),
                notCoveredOnly = true,
                familySharedOnly = true,
            ).toggleTag("1742", "Story Rich", excluded = false),
        )
        show()
        compose.onAllNodesWithText("Clear all", substring = true).assertCountEquals(1)
        for (reset in listOf("Clear search", "Clear genres", "Clear tags", "Show all coverage", "Show all games")) {
            compose.onNodeWithText(reset).assertIsDisplayed()
        }
        compose.onNodeWithText("Clear all").performClick()
        assertEquals(1, cleared)
    }
}

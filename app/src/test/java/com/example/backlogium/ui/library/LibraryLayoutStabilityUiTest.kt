package com.example.backlogium.ui.library

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Changing mode must not move what is under the finger, and tile targets must stay apart. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w320dp-h720dp-mdpi")
class LibraryLayoutStabilityUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val library = mutableStateOf(
        LibraryUiState(
            loading = false,
            configured = true,
            libraryEmpty = false,
            backlog = listOf(
                BacklogGameUi(2, "Owned two", "", playtimeForever = 0),
                BacklogGameUi(3, "Owned three", "", playtimeForever = 0),
                BacklogGameUi(4, "Owned four", "", playtimeForever = 0),
            ),
        ),
    )

    private fun show() {
        compose.setContent {
            BacklogiumTheme {
                LibraryContent(state = library.value, wishlistState = WishlistUiState(configured = true))
            }
        }
        compose.waitForIdle()
    }

    @Test fun enteringSelectionKeepsTheListWhereItWas() {
        show()
        val before = compose.onNodeWithText("3 games").getUnclippedBoundsInRoot()

        compose.runOnIdle {
            library.value = library.value.copy(selectionMode = true, selection = setOf(2L))
        }
        compose.waitForIdle()

        val after = compose.onNodeWithText("3 games").getUnclippedBoundsInRoot()
        assertEquals(before.top.value, after.top.value, 0.5f)
    }

    @Test fun narrowCompactTileButtonsDoNotOverlap() {
        library.value = library.value.copy(density = GameListDensity.COMPACT_GRID)
        show()

        val menu = compose.onNodeWithContentDescription("Actions for Owned two").getUnclippedBoundsInRoot()
        val times = compose.onNodeWithContentDescription("Completion times for Owned two")
            .getUnclippedBoundsInRoot()

        assertTrue("menu ends ${menu.right}, times starts ${times.left}", menu.right <= times.left)
    }
}

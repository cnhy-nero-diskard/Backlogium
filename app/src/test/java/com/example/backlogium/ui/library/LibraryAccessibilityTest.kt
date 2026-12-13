package com.example.backlogium.ui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.ui.components.accessibilityLabelRes
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Library's TalkBack reading order and touch targets. A row's card is one merged node, so the
 * order of its content descriptions is the order TalkBack speaks them. Completion, trophies and XP
 * stay their own labelled stops after it (app-ui: achievement bars keep separate semantics).
 */
@RunWith(RobolectricTestRunner::class)
// Native graphics: the selection-title check depends on real text measurement.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class LibraryAccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    @Test
    fun rowReadsTitleFirstAndCornerBadgesAfterTheMetrics() {
        compose.setContent {
            BacklogiumTheme {
                LibraryGameRow(
                    game = LibraryDisplayGame(
                        appId = 1L,
                        name = "Hades II",
                        iconUrl = "",
                        headerUrl = "",
                        heroCapsuleUrl = "",
                        playtimeForever = 600,
                        completionistMinutes = null,
                        hltbStatus = HltbMatchState.RESOLVED,
                        fetchOp = null,
                        achievementUnlocked = 3,
                        achievementTotal = 10,
                        xpContributed = 42L,
                        isCurrentlyPlaying = true,
                        recencyState = GameRecencyState.NEWLY_ADDED,
                    ),
                    density = GameListDensity.LIST,
                    selected = false,
                    selectionMode = false,
                    onClick = {},
                    onLongClick = {},
                    onManageGoal = {},
                )
            }
        }

        val row = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
            .fetchSemanticsNode()
        val spoken = row.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

        assertEquals("Hades II", spoken.first())
        assertEquals(string(R.string.library_playing_now), spoken[1])
        assertEquals(
            "${string(R.string.library_hltb_matched_status)}, ${string(GameRecencyState.NEWLY_ADDED.accessibilityLabelRes)}",
            spoken.last(),
        )
    }

    @Test
    fun sortDirectionToggleKeepsA48dpTarget() {
        compose.setContent {
            BacklogiumTheme {
                LibraryContent(state = twoGameLibrary())
            }
        }

        compose.onNodeWithContentDescription(
            string(R.string.library_sorted_direction, "highest first", "lowest first"),
        )
            // The Material container, not the 32dp the toggle was once clamped to…
            .assertWidthIsAtLeast(40.dp)
            // …inside a full 48dp touch target.
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun selectionTitleFallsBackToTheCountButStillSpeaksTheSentence() {
        compose.setContent {
            BacklogiumTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f),
                ) {
                    LibraryContent(state = twoGameLibrary().copy(selectionMode = true, selection = setOf(1L, 2L)))
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("2").assertExists()
        compose.onNodeWithContentDescription(
            compose.activity.resources.getQuantityString(R.plurals.library_selection_count, 2, 2),
        ).assertExists()
    }

    private fun twoGameLibrary() = LibraryUiState(
        loading = false,
        libraryEmpty = false,
        librarySort = LibrarySortKey.PLAYTIME,
        backlog = listOf(
            BacklogGameUi(1L, "Celeste", "", playtimeForever = 80),
            BacklogGameUi(2L, "Balatro", "", playtimeForever = 15),
        ),
    )
}

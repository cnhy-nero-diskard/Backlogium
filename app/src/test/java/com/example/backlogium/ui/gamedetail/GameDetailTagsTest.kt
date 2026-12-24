package com.example.backlogium.ui.gamedetail

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.ui.screenshot.WithFixtureArtwork
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class GameDetailTagsTest {
    @get:Rule val compose = createComposeRule()

    private val ranked = listOf(
        "Turn-Based Tactics", "Fantasy", "Story Rich", "Character Customization", "Co-op", "Dungeons & Dragons",
        "Choices Matter", "Multiplayer", "Isometric",
    )

    @Test fun manyTags_showTheStrongestFirstAndRevealTheRestInPlace() {
        showGroup(tags(ranked))

        compose.onNodeWithText("Chosen by Steam's players").assertIsDisplayed()
        for (label in ranked.take(6)) compose.onNodeWithText(label).assertIsDisplayed().assertHasNoClickAction()
        for (label in ranked.drop(6)) compose.onNodeWithText(label).assertDoesNotExist()

        compose.onNodeWithText("Show 3 more tags").assert(hasState("Collapsed")).performClick()
        for (label in ranked) compose.onNodeWithText(label).assertIsDisplayed()

        compose.onNodeWithText("Show fewer tags").assert(hasState("Expanded")).performClick()
        compose.onNodeWithText("Show 3 more tags").assertIsDisplayed()
        compose.onNodeWithText("Isometric").assertDoesNotExist()
    }

    @Test fun tagsFromJevAreAttributedToTheAi() {
        showGroup(GameTags(TagSource.JEV, listOf(GameTag("horror", "Horror")), checkedAt = 0))

        compose.onNodeWithText("Chosen by Jev, an AI model").assertIsDisplayed()
        compose.onNodeWithText("Chosen by Steam's players").assertDoesNotExist()
        compose.onNodeWithText("Horror").assertIsDisplayed()
    }

    @Test fun aboutTheseNumbersNamesWhoChoseTheTags() {
        fun horrorFrom(source: TagSource) = GameTags(source, listOf(GameTag("horror", "Horror")), checkedAt = ASKED_AT)
        var tags by mutableStateOf(horrorFrom(TagSource.JEV))
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                WithFixtureArtwork {
                    GameDetailContent(
                        GameDetailUiState(loading = false, gameName = "Celeste", summary = GameSummaryUi(tags = tags)),
                        appId = 1,
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("More actions for Celeste").performClick()
        compose.onNodeWithText("About these numbers").performClick()
        val date = UiFormat.dateTime(ASKED_AT)
        compose.onNodeWithText("Tags from Jev", substring = true).assertExists()
        compose.onNodeWithText("Jev, an AI model from TypeSafe, judged these tags", substring = true).assertExists()
        compose.onNodeWithText("They can be wrong.", substring = true).assertExists()
        compose.onNodeWithText("Asked on $date", substring = true).assertExists()

        compose.runOnIdle { tags = horrorFrom(TagSource.STEAM) }
        compose.onNodeWithText("Tags from Steam's players", substring = true).assertExists()
        compose.onNodeWithText("Last checked $date", substring = true).assertExists()
        compose.onNodeWithText("Jev", substring = true).assertDoesNotExist()
    }

    @Test fun fewTags_needNoAction() {
        // Six fit, and a seventh takes less room than an action that reveals it.
        showGroup(tags(ranked.take(7)))

        for (label in ranked.take(7)) compose.onNodeWithText(label).assertIsDisplayed()
        compose.onNodeWithText("more tags", substring = true).assertDoesNotExist()
    }

    @Test fun onlyReportedTagsAreListed() {
        showGroup(
            GameTags(
                TagSource.STEAM, reported = listOf(GameTag("14139", "Turn-Based Tactics")),
                implied = listOf(GameTag("1677", "Turn-Based")), checkedAt = 0,
            ),
        )
        compose.onNodeWithText("Turn-Based Tactics").assertIsDisplayed()
        compose.onNodeWithText("Turn-Based").assertDoesNotExist()
    }

    @Test fun enlargedText_wrapsWithoutCuttingATagOff() {
        showGroup(tags(ranked), fontScale = 2f, width = 280)

        for (label in ranked.take(6)) {
            val layouts = mutableListOf<TextLayoutResult>()
            val tag = compose.onNodeWithText(label).assertIsDisplayed()
            tag.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val text = layouts.single()
            assertFalse(label, text.didOverflowHeight)
            assertTrue(label, (0 until text.lineCount).all { text.getLineRight(it) <= text.size.width })
            assertTrue(label, tag.getUnclippedBoundsInRoot().right <= 280.dp)
        }
        compose.onNodeWithText("Show 3 more tags").assertIsDisplayed()
    }

    @Test fun thePageShowsTagsBelowGenres_andNothingWithoutTags() {
        var tags by mutableStateOf<GameTags?>(tags(ranked))
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                WithFixtureArtwork {
                    GameDetailContent(
                        GameDetailUiState(
                            loading = false, gameName = "Baldur's Gate 3",
                            summary = GameSummaryUi(
                                playtimeMinutes = 60, genres = listOf(GameGenre("3", "RPG")), tags = tags,
                            ),
                        ),
                        appId = 1,
                    )
                }
            }
        }
        compose.onNodeWithTag("game-detail-list").performScrollToNode(hasText("Time to beat"))
        compose.onNodeWithText("Tags").assert(isHeading())
        val tops = listOf("Genres", "Tags", "Time to beat")
            .map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top.value }
        assertEquals(tops.sorted(), tops)

        // Turned off or unknown, and known to have none.
        for (without in listOf(null, tags(emptyList()))) {
            compose.runOnIdle { tags = without }
            compose.onNodeWithText("Tags").assertDoesNotExist()
            compose.onNodeWithText("Chosen by Steam's players").assertDoesNotExist()
            compose.onNodeWithText("Genres").assertExists()
        }
    }

    @Test fun theSummaryKeepsUnknownTagsApartFromNone() {
        fun summary(tags: GameTags?) = Content(
            game = LibraryGame(appId = 1, name = "Portal", iconUrl = "", playtimeForever = 1, tags = tags),
            achievements = emptyList(), trackedMinutes = 0, config = RuleConfig(),
        ).toSummary(rows = emptyList(), activePlayers = null)

        assertNull(summary(null).tags)
        assertTrue(summary(tags(emptyList())).tags?.reported?.isEmpty() == true)
        assertEquals(ranked, summary(tags(ranked)).tags?.reported?.map { it.label })
    }

    private fun tags(labels: List<String>) =
        GameTags(TagSource.STEAM, labels.mapIndexed { id, label -> GameTag("$id", label) }, checkedAt = 0)

    private fun showGroup(tags: GameTags, fontScale: Float = 1f, width: Int = 380) = compose.setContent {
        BacklogiumTheme(darkTheme = true) {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                Column(Modifier.width(width.dp)) { GameTagGroup(tags) }
            }
        }
    }

    private companion object {
        const val ASKED_AT = 1_800_000_000_000L
    }

    private fun hasState(state: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state)
}

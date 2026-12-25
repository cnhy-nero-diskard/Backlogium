package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.AnalyticsWindow
import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceKind
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h900dp-mdpi")
class AnalyticsTagInsightsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()
    private lateinit var previousLocale: Locale
    private val state = mutableStateOf(AnalyticsUiState())

    @Before fun useEnglishNumbers() {
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After fun restoreLocale() = Locale.setDefault(previousLocale)

    @Test fun collapsedItStatesTheLeadingDifferenceWithBothShares() {
        show(broad)

        header().assert(hasText("Fantasy: 80% of playtime, 30% of owned games")).assertHasClickAction()
            .assert(stateIs("Collapsed")).assert(hasText("Tags from Steam's players"))
        compose.onNodeWithText("Mostly from", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Largest differences", substring = true).assertDoesNotExist()
        compose.onNodeWithText("chosen by Steam", substring = true).assertDoesNotExist()
    }

    @Test fun expandedItNamesTheSourceTheLeadingDifferencesAndWhatIsLeftOut() {
        show(broad)
        header().performClick().assert(stateIs("Expanded"))

        compose.onNodeWithText("The tags are chosen by Steam's players.").performScrollTo().assertIsDisplayed()
        // Both shares and the difference are text, also for a screen reader.
        compose.onNode(
            hasText("Story Rich") and hasText("75% of playtime, 30% of owned games") and
                hasText("+45 pp") and hasContentDescription("+45 percentage points"),
        ).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Racing") and hasText("0% of playtime, 40% of owned games") and hasText("-40 pp"))
            .performScrollTo().assertIsDisplayed()
        // Six tags differ. The section lists five, and the smallest difference is left to the full list.
        assertEquals(6, broad.leading.size)
        compose.onNode(hasText("Space") and hasClickAction()).assertDoesNotExist()
        assertEquals(5, compose.onAllNodes(hasText("of playtime, ", substring = true) and hasClickAction()).fetchSemanticsNodes().size)

        for (note in listOf(
            "Out of 10 owned games and 3 hrs 20 mins played in them.",
            "Left out: 1 owned game without tag information (10 mins played).",
            "Left out: 1 hr of Family Shared play.",
            "A game counts toward every tag it has, so the shares do not add up to 100%.",
        )) compose.onNodeWithText(note).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("your library as it is now", substring = true).assertDoesNotExist()
    }

    @Test fun tagsFromJevAreAttributedToTheAi() {
        show(broad.copy(source = TagSource.JEV))
        header().assert(hasText("Tags from Jev, an AI model")).performClick()
        compose.onNodeWithText("Tags from Jev", substring = true).assertDoesNotExist()

        compose.onNodeWithText("The tags are chosen by Jev, an AI model.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("chosen by Steam", substring = true).assertDoesNotExist()
    }

    @Test fun anEarlierPeriodSaysThatTheLibraryIsTodays() {
        show(broad, isCurrent = false)
        header().performClick()
        compose.onNodeWithText("The share of owned games describes your library as it is now.")
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun everySupportedTagCanBeSearchedAndOpened() {
        show(broad)
        header().performClick()
        compose.onNodeWithText("All tags (6)").performScrollTo().performClick()

        compose.onNodeWithText("Search tags").performTextInput("puz")
        compose.onNode(inDialog(hasText("Story Rich"))).assertDoesNotExist()
        compose.onNode(inDialog(hasText("Puzzle"))).assertIsDisplayed().performClick()

        compose.onNode(inDialog(hasText("Share of owned games") and hasText("30%"))).assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("No tags match your search.").assertDoesNotExist()
        compose.onNodeWithText("puz").performTextInput("zzz")
        compose.onNodeWithText("No tags match your search.").assertIsDisplayed()
    }

    @Test fun oneTagShowsItsGamesBothSharesAndTheChange() {
        show(broad)
        header().performClick()
        compose.onNode(hasText("Story Rich") and hasClickAction()).performScrollTo().performClick()

        val details = listOf(
            hasText("Share of playtime") and hasText("75%") and hasText("2 hrs 30 mins of 3 hrs 20 mins, in games with this tag"),
            hasText("Share of owned games") and hasText("30%") and hasText("3 of 10 owned games"),
            hasText("Difference") and hasText("+45 pp"),
            hasText("Change in share of playtime") and hasText("+35 pp"),
            hasText("Game 1") and hasText("1 hr"),
            hasText("Game 2") and hasText("50 mins"),
            hasText("Game 3") and hasText("40 mins"),
        )
        for (row in details) compose.onNode(inDialog(row)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("More than half of this time", substring = true).assertDoesNotExist()
    }

    @Test fun withoutAComparablePeriodTheSharesStayAndTheChangeIsWithheld() {
        show(compare(BROAD_PLAY, previous = null))
        header().performClick()
        compose.onNode(hasText("Racing") and hasClickAction()).performScrollTo().performClick()

        compose.onNode(inDialog(hasText("Share of playtime") and hasText("0%"))).assertIsDisplayed()
        compose.onNodeWithText("No change is shown", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("None of these games were played in this period.").performScrollTo().assertIsDisplayed()
    }

    @Test fun whenOneGameDrivesEveryDifferenceTheSummaryNamesIt() {
        val oneGame = compare(mapOf(1L to 900L, 3L to 5L, 5L to 4L), tags = TAGS.mapValues { it.value - RACING })
        assertTrue(oneGame.leading.all { it.drivenBy != null })
        show(oneGame)

        header().assert(hasText("Story Rich: 99.6% of playtime, 30% of owned games\nMostly from Game 1"))
        header().performClick()
        compose.onNode(hasText("Story Rich") and hasText("Mostly from Game 1") and hasClickAction())
            .performScrollTo().performClick()
        compose.onNodeWithText("More than half of this time comes from Game 1.").performScrollTo().assertIsDisplayed()
    }

    @Test fun aWithheldComparisonSaysWhyAndStatesNoDifference() {
        for ((play, owned, reason) in listOf(
            Triple(BROAD_PLAY, 1L..21L, "Needs tags for at least half of your owned games. Owned games with tags: 10 of 21."),
            Triple(emptyMap(), 1L..10L, "Needs at least three played games with tags in this period. Owned games with tags: 10 of 10."),
            Triple(BROAD_PLAY + (11L to 999L), 1L..11L, "Needs tags for at least half of your time in owned games. Owned games with tags: 10 of 11."),
        )) {
            show(compare(play, owned = owned))
            compose.onNodeWithText(reason).performScrollTo().assertIsDisplayed()
            header().assertHasNoClickAction()
            compose.onNodeWithText("Tags from", substring = true).assertDoesNotExist()
            compose.onNodeWithText(" pp", substring = true).assertDoesNotExist()
            compose.onNodeWithText("of playtime, ", substring = true).assertDoesNotExist()
        }
        show(compare(BROAD_PLAY, tags = (1L..10L).associateWith { emptyList() }))
        compose.onNodeWithText("Needs a tag that at least three of your owned games share.", substring = true)
            .assertIsDisplayed()
    }

    @Test fun evenSharesAreNotPresentedAsADifference() {
        show(compare(mapOf(1L to 10L, 2L to 10L, 3L to 10L), owned = 1L..3L, tags = (1L..3L).associateWith { listOf(STORY_RICH) }))
        header().assert(hasText("You play your tags about as much as you own them.")).performClick()
        compose.onNodeWithText("All tags (1)").performScrollTo().performClick()
        compose.onNode(inDialog(hasText("Story Rich") and hasText("0 pp"))).assertIsDisplayed()
    }

    @Test fun whileTagsAreOffThereIsNoSection() {
        show(null)
        compose.onNodeWithText("Genres").assertIsDisplayed()
        compose.onNodeWithTag("analytics-tags").assertDoesNotExist()
        compose.onNodeWithText("Tags owned and played").assertDoesNotExist()
    }

    @Test fun aboutTheseNumbersExplainsOnlyAComparisonThatIsShown() {
        fun explains(comparison: AnalyticsTagComparison?): Boolean {
            val state = analytics(comparison)
            return analyticsProvenanceSections(state, analyticsOverviewSnapshot(state)).flatMap { it.entries }
                .any { it.figure == ProvenanceFigure.TAG_COMPARISON }
        }
        assertEquals(ProvenanceKind.INFERRED, ProvenanceFigure.TAG_COMPARISON.kind)
        assertTrue(explains(broad))
        assertTrue(!explains(null))
        assertTrue(!explains(compare(emptyMap())))
    }

    private fun header() = compose.onNodeWithTag("analytics-tags")

    private fun stateIs(description: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)

    private fun inDialog(matcher: SemanticsMatcher) = matcher and hasAnyAncestor(isDialog())

    private var shown = false

    private fun show(comparison: AnalyticsTagComparison?, isCurrent: Boolean = true) {
        state.value = analytics(comparison).copy(isCurrentWindow = isCurrent)
        if (!shown) compose.setContent {
            BacklogiumTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AdvancedPlayInsights(state.value, scope = "This period")
                }
            }
        }
        shown = true
        compose.waitForIdle()
    }

    private fun analytics(comparison: AnalyticsTagComparison?): AnalyticsUiState {
        val window = AnalyticsWindow(DAY, AnalyticsWindowLength.THIRTY_DAYS)
        val bounds = window.resolve()
        val before = AnalyticsWindowBounds(bounds.start.minusDays(30), bounds.start.minusDays(1))
        val facts = AnalyticsPeriodFacts(100, 1, 30)
        return AnalyticsUiState(
            loading = false, window = window, windowBounds = bounds, tagComparison = comparison,
            comparison = AnalyticsComparison(bounds, before, facts, facts),
            gameNames = (1L..21L).associateWith { "Game $it" },
        )
    }

    private val broad = compare(BROAD_PLAY + (11L to 10L) + (99L to 60L), previous = PREVIOUS_PLAY, owned = 1L..11L)

    private fun compare(
        play: Map<Long, Long>,
        previous: Map<Long, Long>? = PREVIOUS_PLAY,
        owned: LongRange = 1L..10L,
        tags: Map<Long, List<GameTag>> = TAGS,
    ) = deriveTagComparison(
        TagSource.STEAM,
        owned.map { LibraryGame(it, "Game $it", "", playtimeForever = 0) } +
            LibraryGame(99, "Shared", "", playtimeForever = 0, source = GameSource.FAMILY_SHARED),
        tags.mapValues { (_, reported) -> GameTags(TagSource.STEAM, reported, checkedAt = 1) },
        listOf(DatedCreditedTotal(DAY, play.values.sum(), play)),
        previous?.let { listOf(DatedCreditedTotal(DAY.minusDays(30), it.values.sum(), it)) },
    )

    private companion object {
        val DAY: LocalDate = LocalDate.of(2026, 11, 27)
        val STORY_RICH = GameTag("1742", "Story Rich")
        val FANTASY = GameTag("1684", "Fantasy")
        val PUZZLE = GameTag("1664", "Puzzle")
        val RACING = GameTag("701", "Racing")
        val HORROR = GameTag("1667", "Horror")
        val SPACE = GameTag("1755", "Space")

        /** Known tags for ten games, of which the first four are played. */
        val TAGS: Map<Long, List<GameTag>> = mapOf(
            1L to listOf(STORY_RICH, FANTASY), 2L to listOf(STORY_RICH, FANTASY, HORROR),
            3L to listOf(STORY_RICH, SPACE, HORROR), 4L to listOf(FANTASY, SPACE),
            5L to listOf(PUZZLE, SPACE), 6L to listOf(PUZZLE, HORROR), 7L to listOf(PUZZLE, RACING),
            8L to listOf(RACING), 9L to listOf(RACING), 10L to listOf(RACING),
        )
        val BROAD_PLAY = mapOf(1L to 60L, 2L to 50L, 3L to 40L, 4L to 50L)
        val PREVIOUS_PLAY = mapOf(1L to 40L, 4L to 30L, 5L to 30L)
    }
}

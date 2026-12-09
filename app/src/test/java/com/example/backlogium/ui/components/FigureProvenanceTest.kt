package com.example.backlogium.ui.components

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Figures carry only meaning-changing words; the explanations live in one panel per screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class FigureProvenanceTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    @Test fun aFigureWithoutQualifierPrintsNothingBesideIt() {
        compose.setContent {
            BacklogiumTheme { QualifiedFigure(ProvenanceFigure.PLAYTIME, "Playtime") { Text("3h") } }
        }
        compose.onAllNodesWithTag("figure-qualifier").assertCountEquals(0)
        compose.onAllNodesWithText("Tracked").assertCountEquals(0)
    }

    @Test fun anEstimatedPortionIsPrintedAndAnnouncedWithTheFigure() {
        var minutes = ""
        compose.setContent {
            minutes = UiFormat.localizedMinutes(20L)
            BacklogiumTheme {
                QualifiedFigure(
                    ProvenanceFigure.PLAYTIME, "Playtime", value = "3h",
                    evidence = PlaytimeProvenance(steamMinutes = 160, estimatedMinutes = 20),
                ) { Text("3h") }
            }
        }
        val qualifier = compose.onNodeWithTag("figure-qualifier", useUnmergedTree = true).fetchSemanticsNode()
        val printed = qualifier.config.getOrNull(SemanticsProperties.Text)
        // The printed words are hidden from the tree on their own and announced as the figure's state.
        assertNull(printed)
        val figure = compose.onNodeWithText("3h", useUnmergedTree = false).fetchSemanticsNode()
        val state = figure.config[SemanticsProperties.StateDescription]
        assertEquals(compose.activity.getString(R.string.analytics_estimated_portion, minutes), state)
        assertEquals(listOf("Playtime. 3h"), figure.config[SemanticsProperties.ContentDescription])
    }

    @Test fun aSourceQualifierIsPlainTextWithoutTheClassification() {
        compose.setContent { BacklogiumTheme { FigureQualifier(ProvenanceFigure.EARNED_PERCENT) } }
        compose.onNodeWithText("Steam snapshot").assertExists()
        compose.onAllNodesWithText("Observed", substring = true).assertCountEquals(0)
    }

    @Test fun repeatedFiguresInOneSectionAreExplainedOnceWithCombinedEvidence() {
        val sections = listOf(
            ProvenanceSection(
                R.string.provenance_section_playtime,
                listOf(
                    ProvenanceEntry(ProvenanceFigure.PLAYTIME, PlaytimeProvenance(steamMinutes = 10)),
                    ProvenanceEntry(ProvenanceFigure.PLAYTIME, PlaytimeProvenance(steamMinutes = 5), listOf("a")),
                    ProvenanceEntry(ProvenanceFigure.SESSIONS),
                ),
            ),
            ProvenanceSection(R.string.provenance_section_sessions, emptyList()),
        ).consolidated()

        assertEquals(1, sections.size)
        assertEquals(listOf(ProvenanceFigure.PLAYTIME, ProvenanceFigure.SESSIONS), sections[0].entries.map { it.figure })
        assertEquals(15L, sections[0].entries[0].evidence?.steamMinutes)
        assertEquals(listOf("a"), sections[0].entries[0].details)
    }

    @Test fun thePanelOpensFromOneActionAndCloses() {
        compose.setContent {
            BacklogiumTheme {
                AboutTheseNumbers(
                    listOf(
                        ProvenanceSection(
                            R.string.provenance_section_sessions,
                            listOf(ProvenanceEntry(ProvenanceFigure.SESSIONS), ProvenanceEntry(ProvenanceFigure.SESSIONS)),
                        ),
                    ),
                )
            }
        }
        compose.onNodeWithText("About these numbers").performClick()
        compose.onNodeWithTag("about-these-numbers-panel").assertExists()
        compose.onAllNodesWithText(compose.activity.getString(R.string.provenance_sessions_detail))
            .assertCountEquals(1)
        compose.onNodeWithText("Inferred · Approximate local starts").assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onAllNodesWithTag("about-these-numbers-panel").assertCountEquals(0)
    }

    @Test fun aScreenWithNothingToExplainOffersNoAction() {
        compose.setContent { BacklogiumTheme { AboutTheseNumbers(emptyList()) } }
        compose.onAllNodesWithTag("about-these-numbers").assertCountEquals(0)
    }
}

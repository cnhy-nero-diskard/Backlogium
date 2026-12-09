package com.example.backlogium.ui.history

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceSections
import com.example.backlogium.ui.components.consolidated
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** History's measurement help explains each kind of figure the timeline shows, once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class HistoryProvenanceTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private fun day(
        minutes: Int?,
        quest: Boolean?,
        xp: Long? = null,
        games: List<HistoryGameGroup> = emptyList(),
    ) = HistoryDayGroup(
        date = "2026-12-01",
        minutesPlayed = minutes,
        goalMinutesPlayed = null,
        questMet = quest,
        games = games,
        achievements = HistoryAchievements(emptyList(), 0),
        attributedXp = xp,
    )

    @Test fun emptyTimelineExplainsNothing() {
        assertTrue(historyProvenanceSections(emptyList()).consolidated().isEmpty())
    }

    @Test fun manyDaysProduceOneEntryPerKindOfFigure() {
        val sections = historyProvenanceSections(
            listOf(day(30, true, xp = 10), day(45, false), day(null, null)),
        ).consolidated()

        assertEquals(
            listOf(R.string.provenance_section_playtime, R.string.provenance_section_progression),
            sections.map { it.heading },
        )
        assertEquals(listOf(ProvenanceFigure.PLAYTIME), sections[0].entries.map { it.figure })
        assertEquals(listOf(ProvenanceFigure.XP, ProvenanceFigure.QUEST), sections[1].entries.map { it.figure })
    }

    @Test fun mixedHistoryHelpRendersEvidenceMechanismsWithoutCrossPeriodTotals() {
        fun game(
            appId: Long,
            sessions: List<HistorySessionUi> = emptyList(),
            timedShares: List<HistoryTimedShareUi> = emptyList(),
            allocations: List<HistoryAllocationUi> = emptyList(),
        ) = HistoryGameGroup(
            appId = appId, name = "Game $appId", iconUrl = "", minutesPlayed = 10,
            sessions = sessions, timedShares = timedShares, allocations = allocations,
        )
        fun session(
            id: Long,
            provenance: PlaytimeProvenance,
            creditedProvenance: PlaytimeProvenance = provenance,
        ) = HistorySessionUi(
            id = id, startAt = id, minutes = 10, open = false,
            creditedProvenance = creditedProvenance, provenance = provenance,
        )
        fun allocation(appId: Long, method: HistoryAllocationMethod, provenance: PlaytimeProvenance) =
            HistoryAllocationUi(
                placementId = "placement-$appId", appId = appId, date = LocalDate.parse("2026-12-01"),
                minutes = 10, method = method, provenance = provenance,
            )

        val days = listOf(day(60, true, games = listOf(
            game(1, sessions = listOf(session(1, PlaytimeProvenance(10, 10)))),
            game(
                2,
                sessions = listOf(session(
                    2,
                    PlaytimeProvenance(steamMinutes = 10, cloudTimedMinutes = 10),
                    creditedProvenance = PlaytimeProvenance(),
                )),
                timedShares = listOf(HistoryTimedShareUi(
                    sessionId = 2, minutes = 10, goalMinutes = 0,
                    provenance = PlaytimeProvenance(steamMinutes = 10, cloudTimedMinutes = 10),
                )),
            ),
            game(3, allocations = listOf(allocation(
                3, HistoryAllocationMethod.EVIDENCE_INFORMED,
                PlaytimeProvenance(steamMinutes = 10, cloudAdjustedMinutes = 10),
            ))),
            game(4, allocations = listOf(allocation(
                4, HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
                PlaytimeProvenance(steamMinutes = 10, estimatedMinutes = 10),
            ))),
            game(5, sessions = listOf(session(
                5, PlaytimeProvenance(hasPartialCloudTiming = true, hasUnknownSource = true),
            ))),
            game(6, sessions = listOf(session(6, PlaytimeProvenance(hasSharedCloudPlay = true)))),
        )))

        compose.setContent {
            BacklogiumTheme { ProvenanceSections(historyProvenanceSections(days)) }
        }

        listOf(
            R.string.provenance_playtime_detail,
            R.string.provenance_steam_counter_mechanism,
            R.string.provenance_local_timing_mechanism,
            R.string.provenance_cloud_timing_mechanism,
            R.string.provenance_cloud_adjusted_mechanism,
            R.string.provenance_estimated_placement_mechanism,
            R.string.provenance_shared_cloud,
            R.string.provenance_partial_cloud,
            R.string.provenance_unknown_source,
        ).forEach { resource -> compose.onNodeWithText(compose.activity.getString(resource)).assertExists() }
        compose.onNodeWithText("10", substring = true).assertDoesNotExist()
        compose.onNodeWithText("60", substring = true).assertDoesNotExist()
    }
}

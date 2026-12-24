package com.example.backlogium.ui.gamedetail

import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.consolidated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The panel explains exactly the figures the page renders, with the page's freshness facts. */
class GameDetailProvenanceTest {
    private fun achievement(unlockedAt: Long? = null, earned: Double? = null) = AchievementUi(
        apiName = "a", displayName = "A", iconUrl = null, unlocked = unlockedAt != null, tier = null, xp = 0,
        unlockPercent = 12.0, unlockedAt = unlockedAt, description = null, hidden = false, earnedPercent = earned,
    )

    @Test fun ownedGameExplainsSteamLifetimeWithItsSyncTime() {
        val sections = gameDetailProvenanceSections(
            GameDetailUiState(summary = GameSummaryUi(steamSyncedAt = 1L)),
            steamSynced = "Steam synced today",
        ).consolidated()

        val playtime = sections.first { it.heading == R.string.provenance_section_playtime }
        assertEquals(ProvenanceFigure.STEAM_LIFETIME, playtime.entries.first().figure)
        assertEquals(listOf("Steam synced today"), playtime.entries.first().details)
        assertFalse(sections.any { it.heading == R.string.provenance_section_time_to_beat })
    }

    @Test fun sharedGameWithEstimateExplainsTheEstimateNotSteam() {
        val figures = gameDetailProvenanceSections(
            GameDetailUiState(summary = GameSummaryUi(isFamilyShared = true, manualMinutes = 60)),
        ).consolidated().flatMap { it.entries }.map { it.figure }

        assertTrue(ProvenanceFigure.SHARED_WITH_MANUAL in figures)
        assertTrue(ProvenanceFigure.MANUAL_PLAYTIME in figures)
        assertFalse(ProvenanceFigure.STEAM_LIFETIME in figures)
    }

    @Test fun lastPlayedExplanationRetainsTheFullTimestamp() {
        val timestamp = "Last played Jan 15, 2026, 8:00 AM"
        val playtime = gameDetailProvenanceSections(
            GameDetailUiState(summary = GameSummaryUi(playtimeMinutes = 60, lastPlayedAt = 1L)),
            lastPlayedTime = timestamp,
        ).first { it.heading == R.string.provenance_section_playtime }
        assertEquals(listOf(timestamp), playtime.entries.single { it.figure == ProvenanceFigure.STEAM_LAST_PLAYED }.details)
    }

    @Test fun achievementFiguresAppearOnlyWhenARowShowsThem() {
        val none = gameDetailProvenanceSections(GameDetailUiState()).consolidated().flatMap { it.entries }
            .map { it.figure }
        assertFalse(ProvenanceFigure.EARNED_PERCENT in none)

        val some = gameDetailProvenanceSections(
            GameDetailUiState(achievements = listOf(achievement(unlockedAt = 5L, earned = 3.0), achievement())),
        ).consolidated().first { it.heading == R.string.provenance_section_achievements }.entries.map { it.figure }
        assertEquals(
            listOf(ProvenanceFigure.UNLOCK_DATE, ProvenanceFigure.EARNED_PERCENT, ProvenanceFigure.GLOBAL_PERCENT),
            some,
        )
    }
}

package com.example.backlogium.ui.analytics

import com.example.backlogium.R
import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.ui.components.ProvenanceFigure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsProvenanceTest {
    private fun sections(state: AnalyticsUiState) =
        analyticsProvenanceSections(state, analyticsOverviewSnapshot(state))

    @Test fun periodRarestUnlockExplainsRankingWithoutLifetimeRarityData() {
        val state = AnalyticsUiState(
            loading = false,
            records = AnalyticsRecords(
                rarestUnlock = DatedAchievementEvidence(1, "rare", "Rare achievement", 1_000, 0.1),
            ),
        )
        assertTrue(state.rarestAchievements.isEmpty())

        val sections = sections(state)
        val period = sections.single { it.heading == R.string.analytics_period_highlights }
        assertEquals(
            listOf(ProvenanceFigure.RARITY_RANK, ProvenanceFigure.EARNED_PERCENT, ProvenanceFigure.UNLOCK_DATE),
            period.entries.map { it.figure }.takeLast(3),
        )
        val lifetime = sections.single { it.heading == R.string.analytics_lifetime }
        assertFalse(lifetime.entries.any { it.figure == ProvenanceFigure.RARITY_RANK })
    }

    @Test fun focusNumeratorRetainsTrackedProvenanceOnlyWhenDisplayed() {
        val shown = sections(AnalyticsUiState(
            loading = false,
            focusShare = AnalyticsFocusShare(minutes = 0, visibleMinutes = 20),
        )).single { it.heading == R.string.analytics_core_insights }
        assertTrue(shown.entries.any { it.figure == ProvenanceFigure.CURRENT_FOCUS })

        val unavailable = sections(AnalyticsUiState(loading = false))
            .single { it.heading == R.string.analytics_core_insights }
        assertFalse(unavailable.entries.any { it.figure == ProvenanceFigure.CURRENT_FOCUS })
    }
}

package com.example.backlogium.ui.history

import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.consolidated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** History's measurement help explains each kind of figure the timeline shows, once. */
class HistoryProvenanceTest {
    private fun day(minutes: Int?, quest: Boolean?, xp: Long? = null) = HistoryDayGroup(
        date = "2026-12-01", minutesPlayed = minutes, goalMinutesPlayed = null, questMet = quest,
        games = emptyList(), achievements = HistoryAchievements(emptyList(), 0), attributedXp = xp,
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
}

package com.example.backlogium.ui.history

import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceEntry
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceMechanism
import com.example.backlogium.ui.components.ProvenanceSection

/**
 * History's provenance explanation, hosted by its existing measurement help. History spans many
 * periods, so it explains mechanisms only; per-session cloud badges remain the per-row evidence.
 */
internal fun historyProvenanceSections(days: List<HistoryDayGroup>): List<ProvenanceSection> {
    val games = days.flatMap { it.games }
    // Session provenance includes funded shares; inspect evidence presence only, never sum it with leaves.
    val evidence = games.flatMap { game ->
        game.sessions.map { it.provenance } +
            game.timedShares.map { it.provenance } + game.allocations.map { it.provenance }
    }
    val mechanisms = buildList {
        if (evidence.any { it.steamMinutes > 0 }) add(ProvenanceMechanism.STEAM_COUNTER)
        if (evidence.any { it.localTimedMinutes > 0 }) add(ProvenanceMechanism.LOCAL_TIMING)
        if (evidence.any { it.cloudTimedMinutes > 0 }) add(ProvenanceMechanism.CLOUD_TIMING)
        if (evidence.any { it.cloudAdjustedMinutes > 0 }) add(ProvenanceMechanism.CLOUD_ADJUSTED)
        if (evidence.any { it.estimatedMinutes > 0 }) add(ProvenanceMechanism.ESTIMATED_PLACEMENT)
        if (evidence.any { it.hasSharedCloudPlay }) add(ProvenanceMechanism.SHARED_CLOUD)
        if (evidence.any { it.hasPartialCloudTiming }) add(ProvenanceMechanism.PARTIAL_CLOUD_TIMING)
        if (evidence.any { it.hasUnknownSource }) add(ProvenanceMechanism.UNKNOWN_SOURCE)
    }
    val playtime = buildList {
        if (days.any { !it.evidenceOnly }) {
            add(ProvenanceEntry(ProvenanceFigure.PLAYTIME, mechanisms = mechanisms))
        }
        if (days.any { it.activity?.storedFocusMinutes != null }) add(ProvenanceEntry(ProvenanceFigure.STORED_FOCUS))
        if (games.any { it.recordedMinutes > 0 }) add(ProvenanceEntry(ProvenanceFigure.DAY_SHARE))
    }
    val sessions = if (games.any { it.sessions.isNotEmpty() }) {
        listOf(ProvenanceEntry(ProvenanceFigure.SESSION_START))
    } else emptyList()
    val progression = buildList {
        if (days.any { it.attributedXp != null }) add(ProvenanceEntry(ProvenanceFigure.XP))
        if (days.any { (it.activity?.questMet ?: it.questMet) != null }) add(ProvenanceEntry(ProvenanceFigure.QUEST))
    }
    val unlocks = if (days.any { it.achievements.iconUrls.isNotEmpty() || it.achievements.unlocks.isNotEmpty() }) {
        listOf(ProvenanceEntry(ProvenanceFigure.UNLOCK_DATE))
    } else emptyList()
    return listOf(
        ProvenanceSection(R.string.provenance_section_playtime, playtime),
        ProvenanceSection(R.string.provenance_section_sessions, sessions),
        ProvenanceSection(R.string.provenance_section_progression, progression),
        ProvenanceSection(R.string.provenance_section_achievements, unlocks),
    )
}

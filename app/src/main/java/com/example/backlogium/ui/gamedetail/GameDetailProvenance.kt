package com.example.backlogium.ui.gamedetail

import com.example.backlogium.R
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.components.ProvenanceEntry
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceSection

/**
 * The game detail's "About these numbers" panel: one entry per figure the page is currently
 * rendering, under the page's own groups. Kept beside the screen's render conditions so the panel
 * never explains a figure the player cannot see. Freshness and exact times are formatted by the
 * caller.
 */
internal fun gameDetailProvenanceSections(
    state: GameDetailUiState,
    steamSynced: String? = null,
    hltbSaved: String? = null,
    lastPlayedTime: String? = null,
    tagsChecked: String? = null,
): List<ProvenanceSection> {
    val summary = state.summary
    val owned = !summary.isFamilyShared
    val playtime = buildList {
        add(
            when {
                owned -> ProvenanceEntry(ProvenanceFigure.STEAM_LIFETIME, details = listOfNotNull(steamSynced))
                summary.manualMinutes > 0 -> ProvenanceEntry(ProvenanceFigure.SHARED_WITH_MANUAL)
                else -> ProvenanceEntry(ProvenanceFigure.TRACKED_LIFETIME)
            },
        )
        if (summary.isFamilyShared && summary.manualMinutes > 0 || summary.showPlaytimeSplit) {
            add(ProvenanceEntry(ProvenanceFigure.TRACKED_LIFETIME))
            add(
                ProvenanceEntry(
                    if (summary.isFamilyShared) ProvenanceFigure.MANUAL_PLAYTIME else ProvenanceFigure.IMPORTED_PLAYTIME,
                ),
            )
        }
        if (summary.lastPlayed is LastPlayed.At) {
            add(
                ProvenanceEntry(
                    if (summary.isFamilyShared) ProvenanceFigure.TRACKED_RECENCY else ProvenanceFigure.STEAM_LAST_PLAYED,
                    details = listOfNotNull(lastPlayedTime),
                ),
            )
        }
        if (summary.activePlayers != null) add(ProvenanceEntry(ProvenanceFigure.PLAYER_COUNT))
    }
    val estimates = if (summary.hasHltb) {
        listOf(ProvenanceEntry(ProvenanceFigure.HLTB, details = listOfNotNull(hltbSaved)))
    } else emptyList()
    val tags = if (summary.tags?.reported.isNullOrEmpty()) emptyList() else {
        val judge = if (summary.tags?.source == TagSource.JEV) ProvenanceFigure.JEV_TAGS else ProvenanceFigure.STEAM_TAGS
        listOf(ProvenanceEntry(judge, details = listOfNotNull(tagsChecked)))
    }
    val achievements = buildList {
        if (summary.achievementsTotal > 0) add(ProvenanceEntry(ProvenanceFigure.GAME_COMPLETION))
        if (state.rarityStanding != null) add(ProvenanceEntry(ProvenanceFigure.RARITY_STANDING))
        if (state.achievements.any { it.unlockedAt != null }) add(ProvenanceEntry(ProvenanceFigure.UNLOCK_DATE))
        if (state.achievements.any { it.tier != null }) add(ProvenanceEntry(ProvenanceFigure.ACHIEVEMENT_TIER_XP))
        if (state.achievements.any { it.earnedPercent != null }) add(ProvenanceEntry(ProvenanceFigure.EARNED_PERCENT))
        if (state.achievements.any { it.unlockPercent != null }) add(ProvenanceEntry(ProvenanceFigure.GLOBAL_PERCENT))
    }
    return listOf(
        ProvenanceSection(R.string.provenance_section_playtime, playtime),
        ProvenanceSection(R.string.detail_tags, tags),
        ProvenanceSection(R.string.provenance_section_time_to_beat, estimates),
        ProvenanceSection(R.string.provenance_section_achievements, achievements),
        ProvenanceSection(R.string.detail_rewards, listOf(ProvenanceEntry(ProvenanceFigure.XP))),
    )
}

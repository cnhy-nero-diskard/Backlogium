package com.example.backlogium.ui.analytics

import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceEntry
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.ProvenanceSection

/**
 * Analytics' "About these numbers" panel: one section per card on screen, naming the figures that
 * card can show. The period total carries the period's stored evidence mix, so the panel says how
 * this period's minutes were credited and placed without a breakdown on every row.
 */
internal fun analyticsProvenanceSections(
    state: AnalyticsUiState,
    snapshot: AnalyticsOverviewSnapshot,
    hasMomentum: Boolean = false,
): List<ProvenanceSection> {
    val headline = snapshot.headline
    val overview = buildList {
        if (headline != AnalyticsHeadline.NoData) {
            add(ProvenanceEntry(ProvenanceFigure.PLAYTIME, state.playtimeProvenance))
            when (headline) {
                is AnalyticsHeadline.Compared -> add(ProvenanceEntry(ProvenanceFigure.COMPARISON))
                is AnalyticsHeadline.ActiveDays -> add(ProvenanceEntry(ProvenanceFigure.ACTIVITY))
                else -> Unit
            }
            if (snapshot.featuredGame != null) add(ProvenanceEntry(ProvenanceFigure.PLAY_MIX))
            if (state.hasRepresentedEvidence && state.dailyMinutes.isNotEmpty()) {
                add(ProvenanceEntry(ProvenanceFigure.QUEST))
            }
        }
        if (state.pendingDateUnknownMinutes > 0) add(ProvenanceEntry(ProvenanceFigure.PENDING_PLAYTIME))
    }
    val mostPlayed = if (state.playMix.isNotEmpty()) {
        listOf(ProvenanceEntry(ProvenanceFigure.PLAY_MIX), ProvenanceEntry(ProvenanceFigure.PLAYTIME))
    } else emptyList()
    val core = buildList {
        if (snapshot.activeDays > 0 || state.variety.distinctGames > 0) add(ProvenanceEntry(ProvenanceFigure.ACTIVITY))
        if (state.focusShare.visibleMinutes > 0) add(ProvenanceEntry(ProvenanceFigure.CURRENT_FOCUS))
        add(ProvenanceEntry(ProvenanceFigure.FOCUS_SHARE))
        add(ProvenanceEntry(ProvenanceFigure.QUEST))
        if (snapshot.familySharedMinutes > 0) {
            add(ProvenanceEntry(ProvenanceFigure.SHARED_PLAYTIME, state.familySharedProvenance))
        }
        if (state.comparison != null) add(ProvenanceEntry(ProvenanceFigure.COMPARISON))
    }
    val sessions = if (state.sessionInsights.sessionCount > 0 || state.clockMatrix.cells.isNotEmpty()) {
        listOf(ProvenanceEntry(ProvenanceFigure.SESSIONS), ProvenanceEntry(ProvenanceFigure.TIME_OF_DAY))
    } else emptyList()
    val records = state.records
    val highlights = buildList {
        if (state.genreMix.shares.isNotEmpty()) add(ProvenanceEntry(ProvenanceFigure.GENRE_MIX))
        if (state.genreDrift.isNotEmpty()) add(ProvenanceEntry(ProvenanceFigure.GENRE_DRIFT))
        if (state.tagComparison?.tags.orEmpty().isNotEmpty()) add(ProvenanceEntry(ProvenanceFigure.TAG_COMPARISON))
        add(ProvenanceEntry(ProvenanceFigure.UNLOCK_COUNTS))
        if (state.achievementActivity.unlocks.isNotEmpty()) add(ProvenanceEntry(ProvenanceFigure.RARITY_TIERS))
        add(ProvenanceEntry(ProvenanceFigure.COMPLETIONS))
        if (records.longestSession != null) add(ProvenanceEntry(ProvenanceFigure.SESSIONS))
        if (records.busiestDay != null) add(ProvenanceEntry(ProvenanceFigure.DAY_RECORD))
        if (records.mostVariedDay != null) add(ProvenanceEntry(ProvenanceFigure.ACTIVITY))
        if (records.gameRuns.isNotEmpty()) add(ProvenanceEntry(ProvenanceFigure.GAME_RUN))
        if (records.longestReturn != null) add(ProvenanceEntry(ProvenanceFigure.RETURN_GAP))
        if (records.rarestUnlock != null) {
            add(ProvenanceEntry(ProvenanceFigure.RARITY_RANK))
            add(ProvenanceEntry(ProvenanceFigure.EARNED_PERCENT))
            add(ProvenanceEntry(ProvenanceFigure.UNLOCK_DATE))
        }
    }
    val momentum = if (hasMomentum) listOf(ProvenanceEntry(ProvenanceFigure.MOMENTUM)) else emptyList()
    val lifetime = buildList {
        add(ProvenanceEntry(ProvenanceFigure.STREAKS))
        if (state.rarityBreakdown.total > 0) add(ProvenanceEntry(ProvenanceFigure.RARITY_TIERS))
        if (state.rarestAchievements.isNotEmpty()) {
            add(ProvenanceEntry(ProvenanceFigure.RARITY_RANK))
            add(ProvenanceEntry(ProvenanceFigure.EARNED_PERCENT))
        }
    }
    return listOf(
        ProvenanceSection(R.string.provenance_section_playtime, overview),
        ProvenanceSection(R.string.analytics_most_played, mostPlayed),
        ProvenanceSection(R.string.analytics_core_insights, core),
        ProvenanceSection(R.string.analytics_session_insights, sessions),
        ProvenanceSection(R.string.analytics_period_highlights, highlights),
        ProvenanceSection(R.string.momentum_title, momentum),
        ProvenanceSection(R.string.analytics_lifetime, lifetime),
    )
}

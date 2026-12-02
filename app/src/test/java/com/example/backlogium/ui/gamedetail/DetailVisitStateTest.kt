package com.example.backlogium.ui.gamedetail

import androidx.lifecycle.SavedStateHandle
import com.example.backlogium.data.repo.GameAchievement
import com.example.backlogium.gamification.RuleConfig
import org.junit.Assert.*
import org.junit.Test

class DetailVisitStateTest {
    @Test fun recreationRetainsLensAndNewVisitResetsBoth() {
        val saved = SavedStateHandle()
        val visit = DetailVisitState(saved)
        visit.open("first")
        visit.setSort(AchievementSort.RARITY)
        visit.reverseSort()
        visit.setFilter(AchievementFilter.LOCKED)
        val recreated = DetailVisitState(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
        recreated.open("first")
        assertEquals(AchievementLens(AchievementSort.RARITY, AchievementFilter.LOCKED, reversed = true), recreated.lens.value)
        recreated.open("second")
        assertEquals(AchievementLens(), recreated.lens.value)
    }

    @Test fun filteringPreservesSortAndDoesNotAlterFullSummaryOrCompletion() {
        val rows = listOf(
            GameAchievement("earned", "Earned", null, true, 0.8, 20.0),
            GameAchievement("locked", "Locked", null, false, null, 1.0),
        ).map { it.toUi(RuleConfig()) }
        assertEquals(listOf("locked", "earned"), rows.visibleThrough(AchievementLens(AchievementSort.RARITY)).map { it.apiName })
        assertEquals(listOf("earned"), rows.visibleThrough(AchievementLens(AchievementSort.RARITY, AchievementFilter.UNLOCKED)).map { it.apiName })
        val state = GameDetailUiState(summary = GameSummaryUi(achievementsUnlocked = 1, achievementsTotal = 2),
            achievements = rows.visibleThrough(AchievementLens(filter = AchievementFilter.UNLOCKED)))
        assertFalse(state.allUnlocked)
        assertEquals(2, state.summary.achievementsTotal)
        val complete = state.copy(summary = GameSummaryUi(achievementsUnlocked = 2, achievementsTotal = 2),
            achievements = emptyList(), filter = AchievementFilter.LOCKED)
        assertTrue(complete.allUnlocked)
    }
    @Test fun reversingChangesOnlyKnownValuesAndChangingKeyRestoresDefault() {
        val first = GameAchievement("a", "Tie", null, true, null, 10.0).toUi(RuleConfig()).copy(unlockedAt = 1)
        val rows = listOf(first.copy(apiName = "unknown", unlockPercent = null, unlockedAt = null),
            first.copy(apiName = "b"), first.copy(apiName = "later", unlockPercent = 20.0, unlockedAt = 2), first)
        val visit = DetailVisitState(SavedStateHandle())
        fun order() = rows.visibleThrough(visit.lens.value).map { it.apiName }
        val asc = listOf("a", "b", "later", "unknown")
        val desc = listOf("later", "a", "b", "unknown")
        assertEquals(desc, order())
        visit.reverseSort()
        assertEquals(asc, order())
        visit.setSort(AchievementSort.RARITY)
        assertFalse(visit.lens.value.reversed)
        assertEquals(asc, order())
        visit.reverseSort()
        assertEquals(desc, order())
    }

    @Test fun catalogueOnlyObjectiveAppearsOnlyInAll() {
        val objective = GameAchievement("objective", "Objective", null, false, null, 1.0, progressKnown = false)
            .toUi(RuleConfig())
        val rows = listOf(objective)
        assertEquals(rows, rows.visibleThrough(AchievementLens()))
        assertEquals(emptyList<AchievementUi>(), rows.visibleThrough(AchievementLens(filter = AchievementFilter.LOCKED)))
        assertEquals(emptyList<AchievementUi>(), rows.visibleThrough(AchievementLens(filter = AchievementFilter.UNLOCKED)))
    }

}

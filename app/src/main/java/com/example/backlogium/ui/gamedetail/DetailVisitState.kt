package com.example.backlogium.ui.gamedetail

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow

enum class AchievementFilter { ALL, UNLOCKED, LOCKED }

data class AchievementLens(
    val sort: AchievementSort = AchievementSort.DATE_ACHIEVED,
    val filter: AchievementFilter = AchievementFilter.ALL,
    val reversed: Boolean = false,
)

/** Saved with the presentation's visit token, rather than a persistent game preference. */
internal class DetailVisitState(private val saved: SavedStateHandle) {
    val lens = MutableStateFlow(AchievementLens(
        sort = AchievementSort.entries.firstOrNull { it.name == saved.get<String>("achievementSort") }
            ?: AchievementSort.DATE_ACHIEVED,
        reversed = saved.get<Boolean>("achievementReversed") ?: false,
        filter = AchievementFilter.entries.firstOrNull { it.name == saved.get<String>("achievementFilter") }
            ?: AchievementFilter.ALL,
    ))

    fun open(token: String): Boolean {
        if (saved.get<String>("detailVisit") == token) return false
        saved["detailVisit"] = token
        update(AchievementLens())
        return true
    }

    fun setSort(value: AchievementSort) {
        if (value != lens.value.sort) update(lens.value.copy(sort = value, reversed = false))
    }
    fun reverseSort() = update(lens.value.copy(reversed = !lens.value.reversed))
    fun setFilter(value: AchievementFilter) = update(lens.value.copy(filter = value))

    private fun update(value: AchievementLens) {
        saved["achievementReversed"] = value.reversed
        saved["achievementSort"] = value.sort.name
        saved["achievementFilter"] = value.filter.name
        lens.value = value
    }
}

internal fun List<AchievementUi>.visibleThrough(lens: AchievementLens): List<AchievementUi> =
    filter { row -> when (lens.filter) {
        AchievementFilter.ALL -> true
        AchievementFilter.UNLOCKED -> row.progressKnown && row.unlocked
        AchievementFilter.LOCKED -> row.progressKnown && !row.unlocked
    } }.sortedWith(lens.sort.comparator(lens.reversed))

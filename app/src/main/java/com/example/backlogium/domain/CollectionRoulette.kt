package com.example.backlogium.domain

internal data class CollectionRouletteMember(val appId: Long, val visibleName: String?, val done: Boolean)

internal data class CollectionRouletteGame(val appId: Long, val name: String)

internal data class CollectionRoulettePick(
    val game: CollectionRouletteGame,
    val sampledCount: Int,
    val unavailableCount: Int,
    val doneCount: Int,
    val previousExcluded: Boolean,
)

internal data class CollectionRoulettePool(
    val mode: CollectionMode,
    val eligible: List<CollectionRouletteGame>,
    val unavailableCount: Int,
    val doneCount: Int,
) {
    val canSpin: Boolean get() = eligible.size >= 2

    fun spin(previousAppId: Long?, nextIndex: (Int) -> Int): CollectionRoulettePick? {
        val candidates = if (canSpin) eligible.filterNot { it.appId == previousAppId } else eligible
        if (candidates.isEmpty()) return null
        return CollectionRoulettePick(
            game = candidates[nextIndex(candidates.size)],
            sampledCount = candidates.size,
            unavailableCount = unavailableCount,
            doneCount = doneCount,
            previousExcluded = candidates.size < eligible.size,
        )
    }

    companion object {
        fun from(mode: CollectionMode, members: List<CollectionRouletteMember>): CollectionRoulettePool {
            val distinct = members.distinctBy { it.appId }
            val visible = distinct.filter { it.visibleName != null }
            val eligible = if (mode == CollectionMode.ORDERED_QUEUE) visible.filterNot { it.done } else visible
            return CollectionRoulettePool(
                mode = mode,
                eligible = eligible.map { CollectionRouletteGame(it.appId, checkNotNull(it.visibleName)) },
                unavailableCount = distinct.size - visible.size,
                doneCount = visible.size - eligible.size,
            )
        }
    }
}

package com.example.backlogium.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionRouletteTest {
    @Test
    fun `eligibility only uses distinct membership visibility and manual queue marks`() {
        val members = listOf(
            CollectionRouletteMember(4, "Visible game", false),
            CollectionRouletteMember(2, null, true),
            CollectionRouletteMember(3, "Marked done", true),
            CollectionRouletteMember(4, "Visible game", false),
            CollectionRouletteMember(1, "Another visible game", false),
            CollectionRouletteMember(5, null, false),
        )
        val queue = CollectionRoulettePool.from(CollectionMode.ORDERED_QUEUE, members)
        assertEquals(listOf(4L, 1L), queue.eligible.map { it.appId })
        assertEquals(2, queue.unavailableCount)
        assertEquals(1, queue.doneCount)

        val basic = CollectionRoulettePool.from(CollectionMode.BASIC, members)
        assertEquals(listOf(4L, 3L, 1L), basic.eligible.map { it.appId })
        assertEquals(2, basic.unavailableCount)
        assertEquals(0, basic.doneCount)
    }

    @Test
    fun `every index selects the corresponding candidate from the actual pool`() {
        val pool = pool(1, 2, 3)
        assertEquals(listOf(1L, 2L, 3L), (0..2).map { index ->
            val pick = checkNotNull(pool.spin(null) { size ->
                assertEquals(3, size)
                index
            })
            assertEquals(3, pick.sampledCount)
            assertFalse(pick.previousExcluded)
            pick.game.appId
        })
        assertEquals(listOf(1L, 3L), (0..1).map { index ->
            val pick = checkNotNull(pool.spin(2) { size ->
                assertEquals(2, size)
                index
            })
            assertEquals(2, pick.sampledCount)
            assertTrue(pick.previousExcluded)
            pick.game.appId
        })
    }

    @Test
    fun `two candidates alternate and three can return after an intervening pick`() {
        val pair = pool(1, 2)
        val first = checkNotNull(pair.spin(null) { 0 })
        val second = checkNotNull(pair.spin(first.game.appId) { 0 })
        val third = checkNotNull(pair.spin(second.game.appId) { 0 })
        assertEquals(listOf(1L, 2L, 1L), listOf(first, second, third).map { it.game.appId })
        assertEquals(listOf(2, 1, 1), listOf(first, second, third).map { it.sampledCount })

        val trio = pool(1, 2, 3)
        val intervening = checkNotNull(trio.spin(first.game.appId) { 1 })
        assertEquals(3L, intervening.game.appId)
        assertEquals(first.game, trio.spin(intervening.game.appId) { 0 }?.game)
    }

    @Test
    fun `removed previous pick and pools without alternatives exclude nothing`() {
        val removed = checkNotNull(pool(1, 3).spin(2) { 1 })
        assertEquals(3L, removed.game.appId)
        assertEquals(2, removed.sampledCount)
        assertFalse(removed.previousExcluded)

        assertFalse(pool().canSpin)
        assertNull(pool().spin(null) { error("Cannot index an empty pool") })
        val one = pool(1)
        assertFalse(one.canSpin)
        assertEquals(CollectionRoulettePick(CollectionRouletteGame(1, "Game 1"), 1, 0, 0, false),
            one.spin(1) { 0 })
    }

    private fun pool(vararg ids: Long): CollectionRoulettePool = CollectionRoulettePool.from(
        CollectionMode.BASIC,
        ids.map { CollectionRouletteMember(it, "Game $it", false) },
    )
}

package com.example.backlogium.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class JevCostTest {
    @Test fun costsAreRoundedUpToACent() {
        val expected = mapOf(0 to 0, 1 to 1, 198 to 1, 199 to 2, 273 to 2, 1_000 to 6, 20_000 to 101)
        assertEquals(expected, expected.mapValues { (games, _) -> JevCost.cents(games) })
    }
}

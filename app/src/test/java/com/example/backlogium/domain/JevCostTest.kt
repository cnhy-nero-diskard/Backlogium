package com.example.backlogium.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class JevCostTest {
    @Test fun costsAreRoundedUpToACent() {
        val expected = mapOf(0 to 0, 1 to 1, 198 to 1, 199 to 2, 273 to 2, 1_000 to 6, 20_000 to 101)
        assertEquals(expected, expected.mapValues { (games, _) -> JevCost.cents(games) })
        val used = mapOf(0L to 0, 1_150L to 1, 238_095L to 1, 238_096L to 2, 403_650L to 2, 24_000_000L to 101)
        assertEquals(used, used.mapValues { (tokens, _) -> JevCost.centsForTokens(tokens) })
    }
}

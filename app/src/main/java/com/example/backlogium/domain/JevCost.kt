package com.example.backlogium.domain

/**
 * What asking Jev costs at the price known when this version was built. TypeSafe can change it, so
 * the app always calls the result an estimate.
 */
object JevCost {
    /** Name, description and questions for one game. About 1,150 were measured. */
    private const val TOKENS_PER_GAME = 1_200L

    /** TypeSafe's standard price from 2027 on: 0.042 US dollars per million tokens. */
    private const val CENTS_PER_BILLION_TOKENS = 4_200L
    private const val BILLION = 1_000_000_000L

    /** Rounded up. One cent means less than a cent. */
    fun cents(games: Int): Int =
        ((games * TOKENS_PER_GAME * CENTS_PER_BILLION_TOKENS + BILLION - 1) / BILLION).toInt()
}

/** The visible library from Jev's point of view. */
data class JevGames(
    /** A lookup would ask about these now. */
    val due: Int = 0,
    /** These have a saved answer. */
    val answered: Int = 0,
    /** Answered games for which the latest request brought no new answer. */
    val unchanged: Int = 0,
)

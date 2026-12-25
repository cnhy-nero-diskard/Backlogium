package com.example.backlogium.data.repo

import com.example.backlogium.domain.GameTag

/**
 * Which of the tags Steam reports the app uses. The rules run when saved tags are read, so changing
 * them needs no new lookup. They go by Steam's tag ids, because a name can change.
 */
internal object SteamTagRules {
    /**
     * Only this many of a game's strongest tags count. Players also add tags that hardly fit, and
     * those rank low. Twelve gave the best balance of wrong and missed tags in the check recorded
     * in issue270-gametags-1.
     */
    const val STRONGEST = 12

    /** Tags that repeat a broad Store genre. Genres already cover them. */
    val broadGenres: Set<Long> = setOf(
        19, // Action
        21, // Adventure
        597, // Casual
        493, // Early Access
        113, // Free to Play
        492, // Indie
        128, // Massively Multiplayer
        699, // Racing
        122, // RPG
        599, // Simulation
        701, // Sports
        9, // Strategy
    )

    /**
     * Tags that say how a game can be played. A co-op game played alone still has its Co-op tag, so
     * these stay out of comparisons with the player's own time.
     */
    val participation: Set<Long> = setOf(
        4182, // Singleplayer
        3859, // Multiplayer
        1685, // Co-op
        3843, // Online Co-Op
        3841, // Local Co-Op
        4508, // Co-op Campaign
        7368, // Local Multiplayer
        4840, // 4 Player Local
        10816, // Split Screen
        17770, // Asynchronous Multiplayer
        1775, // PvP
        6730, // PvE
        5711, // Team-Based
    )

    /** Players often add only a specific tag. The general one then counts as well. */
    val related: List<RelatedTags> = listOf(
        // Turn-Based Combat, Turn-Based Strategy, Turn-Based Tactics
        RelatedTags(1677, "Turn-Based", setOf(4325, 1741, 14139)),
        // Roguelite, Action Roguelike, Roguelike Deckbuilder, Traditional Roguelike
        RelatedTags(1716, "Roguelike", setOf(3959, 42804, 1091588, 454187)),
        // Online Co-Op, Local Co-Op, Co-op Campaign
        RelatedTags(1685, "Co-op", setOf(3843, 3841, 4508)),
        // 2D Platformer, 3D Platformer, Precision Platformer, Puzzle Platformer
        RelatedTags(1625, "Platformer", setOf(5379, 5395, 3877, 5537)),
        // FPS
        RelatedTags(3839, "First-Person", setOf(1663)),
        // Third-Person Shooter
        RelatedTags(1697, "Third Person", setOf(3814)),
    )

    /** The tags to show, strongest first. [ranked] is in Steam's order. */
    fun reported(ranked: List<SteamTag>): List<GameTag> = strongest(ranked).map { tag(it.id, it.name) }

    /** The general tags that count for matching although the game does not report them itself. */
    fun implied(ranked: List<SteamTag>): List<GameTag> {
        val ids = strongest(ranked).mapTo(mutableSetOf()) { it.id }
        return related.filter { it.generalId !in ids && it.specificIds.any(ids::contains) }
            .map { tag(it.generalId, it.generalLabel) }
    }

    /** The limit comes first: a dropped tag still takes its place among the strongest. */
    private fun strongest(ranked: List<SteamTag>): List<SteamTag> = ranked.take(STRONGEST)
        .filter { it.id !in broadGenres && it.name.isNotBlank() }
        .distinctBy { it.id }

    private fun tag(id: Long, label: String) = GameTag(id.toString(), label, id in participation)
}

/** A general tag, and the specific tags that imply it. */
internal data class RelatedTags(val generalId: Long, val generalLabel: String, val specificIds: Set<Long>)

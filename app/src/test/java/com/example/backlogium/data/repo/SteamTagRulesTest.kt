package com.example.backlogium.data.repo

import com.example.backlogium.domain.GameTag
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The names below are what the rules mean. Their ids are read out of Steam's captured tag list, so
 * a wrong id in the rules cannot pass.
 */
class SteamTagRulesTest {

    private val names = runBlocking { checkNotNull(SteamTagDataSource(FakeSteamTagApi()).tagNames()) }

    @Test fun ruleIdsAreTheTagsTheyAreMeantToBe() {
        assertEquals(
            setOf(
                "Action", "Adventure", "Casual", "Early Access", "Free to Play", "Indie",
                "Massively Multiplayer", "Racing", "RPG", "Simulation", "Sports", "Strategy",
            ),
            namesOf(SteamTagRules.broadGenres),
        )
        assertEquals(
            setOf(
                "Singleplayer", "Multiplayer", "Co-op", "Online Co-Op", "Local Co-Op", "Co-op Campaign",
                "Local Multiplayer", "4 Player Local", "Split Screen", "Asynchronous Multiplayer",
                "PvP", "PvE", "Team-Based",
            ),
            namesOf(SteamTagRules.participation),
        )
        assertEquals(RELATED, SteamTagRules.related.associate { names[it.generalId] to namesOf(it.specificIds) })
        assertTrue(SteamTagRules.related.all { names[it.generalId] == it.generalLabel })
    }

    @Test fun onlyTheTwelveStrongestTagsAreUsed() {
        val ranked = steamTags(
            "Atmospheric", "Difficult", "Fantasy", "Sci-fi", "War", "Horror", "Zombies", "Survival",
            "Crafting", "Mystery", "Comedy", "Space", "Open World",
        )

        val reported = SteamTagRules.reported(ranked)

        assertEquals(ranked.take(12).map { it.name }, reported.map { it.label })
        assertFalse(reported.any { it.label == "Open World" })
    }

    @Test fun aBroadGenreWordIsLeftOut_butKeepsItsPlace() {
        assertEquals(listOf("Story Rich"), labels(SteamTagRules.reported(steamTags("RPG", "Story Rich"))))

        // Eleven genre words and one tag fill the twelve places, so the last tag is too weak.
        val genres = SteamTagRules.broadGenres.take(11).map { names.getValue(it) }.toTypedArray()
        val ranked = steamTags(*genres, "Atmospheric", "Open World")
        assertEquals(listOf("Atmospheric"), labels(SteamTagRules.reported(ranked)))
    }

    @Test fun aGameWithOnlyGenreWordsHasNoTags() {
        val ranked = steamTags("Action", "Indie", "Casual")

        assertEquals(emptyList<GameTag>(), SteamTagRules.reported(ranked))
        assertEquals(emptyList<GameTag>(), SteamTagRules.implied(ranked))
    }

    @Test fun aSpecificTagAlsoCountsAsItsGeneralTag() {
        for ((general, specifics) in RELATED) {
            for (specific in specifics) {
                val ranked = steamTags(specific)
                assertEquals("$specific implies $general", listOf(general), labels(SteamTagRules.implied(ranked)))
                // Only the tag that Steam reported is listed.
                assertEquals(listOf(specific), labels(SteamTagRules.reported(ranked)))
            }
        }
    }

    @Test fun aGeneralTagDoesNotImplyASpecificOne() {
        for (general in RELATED.keys) {
            val ranked = steamTags(general)
            assertEquals(emptyList<GameTag>(), SteamTagRules.implied(ranked))
            assertEquals(listOf(general), labels(SteamTagRules.reported(ranked)))
        }
    }

    @Test fun aWeakSpecificTagImpliesNothing() {
        val ranked = steamTags(
            "Atmospheric", "Difficult", "Fantasy", "Sci-fi", "War", "Horror", "Zombies", "Survival",
            "Crafting", "Mystery", "Comedy", "Space", "Turn-Based Tactics",
        )
        assertEquals(emptyList<GameTag>(), SteamTagRules.implied(ranked))
    }

    @Test fun aRealGameWithOnlySpecificTurnBasedTagsCountsAsTurnBased() = runBlocking {
        val source = SteamTagDataSource(FakeSteamTagApi())
        val answer = checkNotNull(source.tagsFor(listOf(XCOM_2), names)).getValue(XCOM_2) as SteamTagAnswer.Tags

        // Steam ranks the plain tag 16th for this game.
        assertEquals(15, answer.tags.indexOfFirst { it.name == "Turn-Based" })
        assertEquals(listOf("Turn-Based"), labels(SteamTagRules.implied(answer.tags)))
        assertEquals(
            listOf(
                "Turn-Based Combat", "Tactical", "Character Customization", "Turn-Based Tactics",
                "Singleplayer", "Sci-fi", "War", "Military", "PvE", "Isometric",
            ),
            labels(SteamTagRules.reported(answer.tags)),
        )
    }

    @Test fun participationTagsAreMarked() {
        val tags = SteamTagRules.reported(steamTags("Online Co-Op", "Horror"))

        assertEquals(mapOf("Online Co-Op" to true, "Horror" to false), tags.associate { it.label to it.isParticipation })
        assertTrue(SteamTagRules.implied(steamTags("Online Co-Op")).single().isParticipation)
    }

    @Test fun aTagWithoutANameKeepsItsPlaceButIsNotShown() {
        val unnamed = SteamTag(id = 1, name = "", weight = 100)
        val ranked = listOf(unnamed) + steamTags(
            "Atmospheric", "Difficult", "Fantasy", "Sci-fi", "War", "Horror", "Zombies", "Survival",
            "Crafting", "Mystery", "Comedy", "Space",
        )

        val reported = labels(SteamTagRules.reported(ranked))

        assertEquals(11, reported.size)
        assertFalse("Space" in reported)
    }

    private fun namesOf(ids: Set<Long>) = ids.mapTo(mutableSetOf()) { names.getValue(it) }

    private fun labels(tags: List<GameTag>) = tags.map { it.label }

    private fun steamTags(vararg labels: String): List<SteamTag> = labels.mapIndexed { index, label ->
        SteamTag(names.entries.single { it.value == label }.key, label, weight = 1000 - index)
    }

    private companion object {
        const val XCOM_2 = 268500L

        val RELATED = mapOf(
            "Turn-Based" to setOf("Turn-Based Combat", "Turn-Based Strategy", "Turn-Based Tactics"),
            "Roguelike" to setOf(
                "Roguelite", "Action Roguelike", "Roguelike Deckbuilder", "Traditional Roguelike",
            ),
            "Co-op" to setOf("Online Co-Op", "Local Co-Op", "Co-op Campaign"),
            "Platformer" to setOf(
                "2D Platformer", "3D Platformer", "Precision Platformer", "Puzzle Platformer",
            ),
            "First-Person" to setOf("FPS"),
            "Third Person" to setOf("Third-Person Shooter"),
        )
    }
}

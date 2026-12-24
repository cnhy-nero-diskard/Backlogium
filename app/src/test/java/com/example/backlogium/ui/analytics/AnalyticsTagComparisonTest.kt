package com.example.backlogium.ui.analytics

import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnalyticsTagComparisonTest {
    private val openWorld = GameTag("1695", "Open World")
    private val storyRich = GameTag("1742", "Story Rich")
    private val fantasy = GameTag("1684", "Fantasy")
    private val turnBased = GameTag("1677", "Turn-Based")
    private val tactics = GameTag("14139", "Turn-Based Tactics")
    private val coop = GameTag("1685", "Co-op", isParticipation = true)

    /** Ten owned games. Each tag is on at least three of them, and every game's tags are known. */
    private val tags = mapOf(
        1L to listOf(openWorld, storyRich, fantasy),
        2L to listOf(openWorld), 3L to listOf(openWorld),
        4L to listOf(storyRich), 5L to listOf(storyRich),
        6L to listOf(fantasy), 7L to listOf(fantasy),
        8L to emptyList(), 9L to emptyList(), 10L to emptyList(),
    )
    private val broadPlay = mapOf(1L to 60L, 2L to 60L, 4L to 60L, 8L to 20L)

    @Test fun eachTagGetsAllOfAGamesMinutes() {
        val result = compare(play = broadPlay)

        assertEquals(200L, result.knownMinutes)
        val byTag = result.tags.associateBy { it.tag }
        assertEquals(120L, byTag.getValue(openWorld).minutes)
        assertEquals(120L, byTag.getValue(storyRich).minutes)
        assertEquals(60L, byTag.getValue(fantasy).minutes)
        with(byTag.getValue(openWorld)) {
            assertEquals(3, games)
            assertEquals(30.0, libraryPercent, EXACT)
            assertEquals(60.0, playPercent, EXACT)
            assertEquals(30.0, difference, EXACT)
            assertEquals(listOf(AnalyticsTagGame(1, 60), AnalyticsTagGame(2, 60)), played)
            assertNull(drivenBy)
        }
    }

    @Test fun unknownTagsAndSharedPlayAreLeftOutOfBothShares() {
        val result = compare(
            play = broadPlay + mapOf(11L to 50L, 21L to 500L),
            // Two owned games have unknown tags. Knowing a shared game's tags changes nothing.
            owned = 1L..12L, shared = listOf(21L, 22L), tags = tags + (21L to listOf(openWorld)),
        )

        assertEquals(12, result.ownedGames)
        assertEquals(10, result.knownGames)
        assertEquals(2, result.unknownGames)
        assertEquals(250L, result.ownedMinutes)
        assertEquals(50L, result.unknownMinutes)
        assertEquals(500L, result.sharedMinutes)
        assertEquals(compare(play = broadPlay).tags, result.tags)
    }

    @Test fun theComparisonNeedsHalfOfTheGamesHalfOfTheTimeAndThreePlayedGames() {
        assertNull(compare(broadPlay, owned = 1L..20L).gap)
        assertWithheld(AnalyticsTagGap.FEW_GAMES_WITH_TAGS, compare(broadPlay, owned = 1L..21L))

        assertNull(compare(mapOf(1L to 1L, 2L to 1L, 8L to 1L)).gap)
        assertWithheld(AnalyticsTagGap.FEW_GAMES_PLAYED, compare(mapOf(1L to 900L, 2L to 1L)))
        assertWithheld(AnalyticsTagGap.FEW_GAMES_PLAYED, compare(emptyMap()))
        // Neither a shared game nor one with unknown tags counts as a third.
        assertWithheld(
            AnalyticsTagGap.FEW_GAMES_PLAYED,
            compare(mapOf(1L to 9L, 2L to 9L, 11L to 9L, 21L to 9L), owned = 1L..11L, shared = listOf(21L)),
        )

        assertNull(compare(broadPlay + (11L to 200L), owned = 1L..11L).gap)
        assertWithheld(AnalyticsTagGap.LITTLE_TIME_WITH_TAGS, compare(broadPlay + (11L to 201L), owned = 1L..11L))
    }

    @Test fun aTagOnFewerThanThreeOwnedGamesIsLeftOut() {
        val rare = tags + (2L to listOf(openWorld, turnBased)) + (3L to listOf(openWorld, turnBased))
        assertTrue(compare(broadPlay, tags = rare).tags.none { it.tag == turnBased })
        assertEquals(3, compare(broadPlay, tags = rare).tags.size)

        val common = rare + (8L to listOf(turnBased))
        assertEquals(3, compare(broadPlay, tags = common).tags.first { it.tag == turnBased }.games)

        val scattered = mapOf(1L to listOf(openWorld), 2L to listOf(storyRich), 3L to listOf(fantasy))
        assertWithheld(
            AnalyticsTagGap.NO_COMMON_TAG,
            compare(mapOf(1L to 9L, 2L to 9L, 3L to 9L), owned = 1L..3L, tags = scattered),
        )
    }

    @Test fun participationTagsAreLeftOutAndGeneralTagsCount() {
        val library = (1L..10L).associateWith { listOf(coop) }
        assertWithheld(AnalyticsTagGap.NO_COMMON_TAG, compare(broadPlay, tags = library))

        val result = deriveTagComparison(
            TagSource.STEAM, games(1L..10L),
            tags.mapValues { (id, reported) ->
                if (id < 8) GameTags(TagSource.STEAM, reported + coop, checkedAt = 1)
                else GameTags(TagSource.STEAM, listOf(tactics, coop), implied = listOf(turnBased), checkedAt = 1)
            },
            totals(broadPlay), previous = null,
        )
        val byTag = result.tags.associateBy { it.tag }
        assertTrue(coop !in byTag)
        assertEquals(10.0, byTag.getValue(turnBased).playPercent, EXACT)
        assertEquals(byTag.getValue(tactics).minutes, byTag.getValue(turnBased).minutes)
    }

    @Test fun aDifferenceDrivenByOneGameNamesItAndComesLast() {
        // Open World: 300 of 320 minutes come from game 1. Story Rich and Fantasy are broader.
        val oneSided = tags + (1L to listOf(openWorld)) + (8L to listOf(storyRich)) + (9L to listOf(fantasy))
        val play = mapOf(1L to 300L, 2L to 20L, 4L to 20L, 5L to 20L, 6L to 20L, 7L to 20L)
        val result = compare(play, tags = oneSided)

        assertEquals(openWorld, result.tags.last().tag)
        assertEquals(1L, result.tags.last().drivenBy)
        assertTrue(result.tags.last().difference > 40)
        assertEquals(listOf(null, null), result.tags.dropLast(1).map { it.drivenBy })

        // Exactly half is not more than half.
        assertNull(compare(broadPlay).tags.first { it.tag == storyRich }.drivenBy)
        assertEquals(1L, compare(broadPlay + (1L to 61L)).tags.first { it.tag == storyRich }.drivenBy)
    }

    @Test fun whenEveryDifferenceIsDrivenByOneGameTheLeadingOneSaysSo() {
        val result = compare(mapOf(1L to 500L, 2L to 1L, 8L to 1L))

        assertTrue(result.leading.isNotEmpty())
        assertTrue(result.leading.all { it.drivenBy == 1L })
    }

    @Test fun aTagThatIsOwnedButNotPlayedIsABroadDifference() {
        val fantasyIsUnplayed = tags + (1L to listOf(openWorld, storyRich)) + (10L to listOf(fantasy))
        val share = compare(broadPlay, tags = fantasyIsUnplayed).tags.first { it.tag == fantasy }

        assertEquals(0L, share.minutes)
        assertEquals(-30.0, share.difference, EXACT)
        assertNull(share.drivenBy)
    }

    @Test fun aDifferenceThatRoundsToNothingIsNotALeadingOne() {
        val even = (1L..4L).associateWith { listOf(openWorld) }
        val result = compare(mapOf(1L to 10L, 2L to 10L, 3L to 10L), owned = 1L..4L, tags = even)

        assertEquals(0.0, result.tags.single().difference, EXACT)
        assertTrue(result.leading.isEmpty())
        assertNull(result.gap)
    }

    @Test fun theChangeUsesTodaysTagsForBothPeriodsAndNeedsCoverageInBoth() {
        val previous = mapOf(2L to 20L, 4L to 20L, 8L to 60L)
        val change = compare(broadPlay, previous).tags.associate { it.tag to it.change }
        assertEquals(40.0, change.getValue(openWorld)!!, EXACT)
        assertEquals(30.0, change.getValue(fantasy)!!, EXACT)
        // Without any change in play, tags alone never create one.
        assertTrue(compare(broadPlay, broadPlay).tags.all { it.change == 0.0 })

        val withheld = listOf(
            compare(broadPlay, previous = null),
            compare(broadPlay, previous = mapOf(1L to 60L, 2L to 60L)),
            compare(broadPlay, previous = previous + (11L to 101L), owned = 1L..11L),
        )
        for (result in withheld) {
            assertNull(result.gap)
            assertEquals(3, result.tags.size)
            assertTrue(result.tags.all { it.change == null })
        }
    }

    private fun assertWithheld(gap: AnalyticsTagGap, result: AnalyticsTagComparison) {
        assertEquals(gap, result.gap)
        assertTrue(result.tags.isEmpty())
        assertTrue(result.leading.isEmpty())
    }

    private fun compare(
        play: Map<Long, Long>,
        previous: Map<Long, Long>? = null,
        owned: LongRange = 1L..10L,
        shared: List<Long> = emptyList(),
        tags: Map<Long, List<GameTag>> = this.tags,
    ) = deriveTagComparison(
        TagSource.STEAM,
        games(owned) + shared.map { LibraryGame(it, "Shared $it", "", playtimeForever = 0, source = GameSource.FAMILY_SHARED) },
        tags.mapValues { (_, reported) -> GameTags(TagSource.STEAM, reported, checkedAt = 1) },
        totals(play),
        previous?.let(::totals),
    )

    private fun games(ids: LongRange) = ids.map { LibraryGame(it, "Game $it", "", playtimeForever = 0) }

    /** Splits each game's minutes over two days, which must not matter. */
    private fun totals(play: Map<Long, Long>): List<DatedCreditedTotal> {
        val first = play.mapValues { it.value / 2 }
        val second = play.mapValues { it.value - it.value / 2 }
        return listOf(first, second).mapIndexed { index, day ->
            DatedCreditedTotal(LocalDate.of(2026, 11, 27 + index), day.values.sum(), day)
        }
    }

    private companion object {
        const val EXACT = 1e-9
    }
}

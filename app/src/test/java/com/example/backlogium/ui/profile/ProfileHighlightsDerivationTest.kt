package com.example.backlogium.ui.profile

import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.ProfileHighlightEvidence
import com.example.backlogium.data.repo.UnlockedAchievementRarity
import com.example.backlogium.gamification.RarityTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The highlight rules, pinned on plain evidence so each rule is visible on its own. */
class ProfileHighlightsDerivationTest {

    private val owned = game(10, "Owned")
    private val other = game(20, "Other")

    private fun game(appId: Long, name: String) = LibraryGame(appId = appId, name = name, iconUrl = "", playtimeForever = 0, playtime2Weeks = 0)

    private fun rarity(appId: Long, api: String, percent: Double) =
        UnlockedAchievementRarity(appId, "game $appId", api, percent, api)

    private fun unlock(appId: Long, api: String, at: Long, percent: Double? = null) =
        DatedAchievementEvidence(appId, api, api, at, percent)

    @Test
    fun selectedRarestIsMappedWithItsRecordedDateAndTier() {
        val highlights = deriveProfileHighlights(
            ProfileHighlightEvidence(rarest = rarity(20, "b", 2.5), rarestUnlockedAt = 2_000),
            listOf(owned, other),
        )

        assertEquals("b", highlights.rarest?.achievementName)
        assertEquals("Other", highlights.rarest?.gameName)
        assertEquals(2.5, highlights.rarest?.recordedPercent)
        assertEquals(RarityTier.EPIC, highlights.rarest?.tier)
    }

    @Test
    fun recentListsTheThreeNewestDatedUnlocksNewestFirst() {
        val highlights = deriveProfileHighlights(
            ProfileHighlightEvidence(
                recent = listOf(
                    unlock(10, "one", 1_000), unlock(10, "four", 4_000),
                    unlock(20, "two", 2_000), unlock(20, "three", 3_000),
                ),
            ),
            listOf(owned, other),
        )

        assertEquals(listOf("four", "three", "two"), highlights.recent.map { it.achievementName })
    }

    @Test
    fun undatedUnlocksAreNeverRecentButCanStillBeTheRarest() {
        val highlights = deriveProfileHighlights(
            ProfileHighlightEvidence(
                rarest = rarity(10, "undated", 0.8),
                recent = listOf(unlock(10, "dated", 5_000)),
            ),
            listOf(owned),
        )

        assertEquals(listOf("dated"), highlights.recent.map { it.achievementName })
        assertEquals("undated", highlights.rarest?.achievementName)
        assertNull(highlights.rarest?.unlockedAt)
    }

    @Test
    fun aHiddenGameHoldingTheRarestAndNewestUnlockIsNotHighlighted() {
        // Hidden games are absent from the visible library, which is what excludes them here.
        val highlights = deriveProfileHighlights(
            ProfileHighlightEvidence(
                rarest = rarity(99, "hidden-rarest", 0.1),
                rarestUnlockedAt = 9_000,
                recent = listOf(unlock(99, "hidden-rarest", 9_000), unlock(10, "visible", 1_000)),
            ),
            listOf(owned),
        )

        assertNull(highlights.rarest)
        assertEquals(listOf("visible"), highlights.recent.map { it.achievementName })
    }

    @Test
    fun noConfirmedUnlocksInventNoHighlight() {
        val highlights = deriveProfileHighlights(ProfileHighlightEvidence(), listOf(owned))

        assertTrue(highlights.isEmpty)
    }
}

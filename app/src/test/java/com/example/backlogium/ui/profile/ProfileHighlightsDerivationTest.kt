package com.example.backlogium.ui.profile

import com.example.backlogium.data.repo.AchievementEvidenceSnapshot
import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.data.repo.LibraryGame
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
    fun rarestIsTheLowestRecordedPercentWithItsInferredTier() {
        val highlights = deriveProfileHighlights(
            AchievementEvidenceSnapshot(lifetimeRarity = listOf(rarity(10, "a", 30.0), rarity(20, "b", 2.5))),
            listOf(owned, other),
        )

        assertEquals("b", highlights.rarest?.achievementName)
        assertEquals("Other", highlights.rarest?.gameName)
        assertEquals(2.5, highlights.rarest?.recordedPercent)
        assertEquals(RarityTier.EPIC, highlights.rarest?.tier)
    }

    @Test
    fun aRarityTieGoesToTheMostRecentUnlockThenTheLowerAppId() {
        val tiedByDate = deriveProfileHighlights(
            AchievementEvidenceSnapshot(
                lifetimeRarity = listOf(rarity(10, "older", 4.0), rarity(20, "newer", 4.0)),
                unlocks = listOf(unlock(10, "older", 1_000), unlock(20, "newer", 2_000)),
            ),
            listOf(owned, other),
        )
        assertEquals("newer", tiedByDate.rarest?.achievementName)

        val tiedByApp = deriveProfileHighlights(
            AchievementEvidenceSnapshot(lifetimeRarity = listOf(rarity(20, "second", 4.0), rarity(10, "first", 4.0))),
            listOf(owned, other),
        )
        assertEquals("first", tiedByApp.rarest?.achievementName)
    }

    @Test
    fun recentListsTheThreeNewestDatedUnlocksNewestFirst() {
        val highlights = deriveProfileHighlights(
            AchievementEvidenceSnapshot(
                unlocks = listOf(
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
            AchievementEvidenceSnapshot(
                lifetimeRarity = listOf(rarity(10, "undated", 0.8)),
                unlocks = listOf(unlock(10, "undated", 0), unlock(10, "dated", 5_000)),
                unsupportedUnlocks = 1,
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
            AchievementEvidenceSnapshot(
                lifetimeRarity = listOf(rarity(99, "hidden-rarest", 0.1), rarity(10, "visible", 20.0)),
                unlocks = listOf(unlock(99, "hidden-rarest", 9_000), unlock(10, "visible", 1_000)),
            ),
            listOf(owned),
        )

        assertEquals("visible", highlights.rarest?.achievementName)
        assertEquals(listOf("visible"), highlights.recent.map { it.achievementName })
    }

    @Test
    fun noConfirmedUnlocksInventNoHighlight() {
        val highlights = deriveProfileHighlights(AchievementEvidenceSnapshot(unsupportedUnlocks = 3), listOf(owned))

        assertTrue(highlights.isEmpty)
    }
}

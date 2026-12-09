package com.example.backlogium.ui.profile

import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.screenshot.FIXED_SCREEN_TIME_MILLIS
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Profile states for the Compose and screenshot tests; dates sit at the screenshot clock (UTC). */
internal object PlayerProfileFixtures {
    val today: LocalDate = Instant.ofEpochMilli(FIXED_SCREEN_TIME_MILLIS).atZone(ZoneOffset.UTC).toLocalDate()
    private val syncedAt = FIXED_SCREEN_TIME_MILLIS - 2 * 3_600_000L

    /** A value that must never surface anywhere on the profile. */
    const val STEAM_ID = "76561198000000042"

    private fun daysAgo(days: Long) = today.minusDays(days).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    val progression = ProfileProgression(
        level = 14, xpIntoLevel = 620, xpForNext = 900, totalXp = 12_345,
        currentStreak = 12, longestStreak = 31, includesImportedHistory = false, todayCounted = true,
    )

    val activity = ProfileActivity(
        start = today.minusDays(29), endInclusive = today, clipped = false,
        trackedMinutes = 860, activeDays = 18, questMetDays = 9,
        provenance = PlaytimeProvenance(steamMinutes = 800, localTimedMinutes = 60),
        includesSharedPlay = false,
    )

    val highlights = ProfileHighlights(
        rarest = ProfileUnlock(620, "Outer Reaches", "Archaeologist", daysAgo(40), 2.1, RarityTier.EPIC,
            iconUrl = "fixture://art/achievement-archaeologist"),
        recent = listOf(
            ProfileUnlock(730, "Harbor Lights", "First Light", daysAgo(1), 54.0, RarityTier.COMMON,
                iconUrl = "fixture://art/achievement-first-light"),
            ProfileUnlock(620, "Outer Reaches", "Signal Found", daysAgo(3), 18.4, RarityTier.UNCOMMON,
                iconUrl = "fixture://art/achievement-signal-found"),
            ProfileUnlock(440, "Deep Orchard", "Root Cellar", daysAgo(6), 7.9, RarityTier.RARE),
        ),
    )

    fun populated(
        identityVisible: Boolean = true,
        personaName: String = "Fixture Player",
    ) = PlayerProfileUiState.Ready(
        identityVisible = identityVisible,
        hero = ProfileHero(
            personaName = personaName.takeIf { identityVisible },
            avatarUrl = null,
            progression = progression,
        ),
        freshness = ProfileFreshness.Synced(syncedAt),
        quest = ProfileQuest(60, 60, QuestMode.ANY, met = true, creditUnavailable = false),
        activity = activity,
        highlights = highlights,
    )

    /** Synced, but nothing played in the window and nothing unlocked; today's quest not yet met. */
    fun sparse() = populated().copy(
        hero = ProfileHero("Fixture Player", null, progression.copy(currentStreak = 3, todayCounted = false)),
        quest = ProfileQuest(0, 60, QuestMode.ANY, met = false, creditUnavailable = false),
        activity = activity.copy(
            start = today.minusDays(4), clipped = true, trackedMinutes = 0, activeDays = 0, questMetDays = 0,
            provenance = PlaytimeProvenance(),
        ),
        highlights = ProfileHighlights(rarest = null, recent = emptyList()),
    )

    fun neverSynced() = PlayerProfileUiState.Ready(
        identityVisible = true,
        hero = ProfileHero(null, null, null),
        freshness = ProfileFreshness.NeverSynced,
        quest = null,
        activity = null,
        highlights = null,
    )

    fun syncFailed() = populated().copy(freshness = ProfileFreshness.LastAttemptFailed(syncedAt - 86_400_000L))

    fun sharedAndImported() = populated().copy(
        hero = ProfileHero("Fixture Player", null, progression.copy(includesImportedHistory = true)),
        activity = activity.copy(
            includesSharedPlay = true,
            provenance = PlaytimeProvenance(steamMinutes = 700, cloudTimedMinutes = 160, hasSharedCloudPlay = true),
        ),
    )

    fun creditUnavailable() = populated().copy(
        quest = ProfileQuest(20, 60, QuestMode.ANY, met = false, creditUnavailable = true),
    )

    fun longName() = populated(personaName = "An Extraordinarily Long Steam Persona Name That Keeps Going Well Past Two Lines")
}

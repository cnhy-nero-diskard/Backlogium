package com.example.backlogium.ui.profile

import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.ProfileHighlightEvidence
import com.example.backlogium.gamification.Gamification

/** How many dated unlocks the profile lists as recent. */
internal const val PROFILE_RECENT_UNLOCKS = 3

/**
 * The profile's achievement highlights from confirmed, locally stored unlock evidence.
 *
 * - **Rarest:** the database-selected lowest percent recorded for an unlock, with deterministic
 *   recency and identity tie-breaks.
 * - **Recent:** the newest dated unlocks. An unlock without a supported date is never "recent":
 *   presenting it there would invent a time Steam never reported.
 *
 * [visibleGames] is the hidden-filtered library. The evidence read already excludes hidden games;
 * filtering again here keeps the rule visible at the place a highlight is chosen, and gives the
 * game its display name.
 */
internal fun deriveProfileHighlights(
    evidence: ProfileHighlightEvidence,
    visibleGames: List<LibraryGame>,
): ProfileHighlights {
    val names = visibleGames.associate { it.appId to it.name }
    val rarest = evidence.rarest
        ?.takeIf { it.appId in names }
        ?.let { row ->
            ProfileUnlock(
                appId = row.appId,
                gameName = names.getValue(row.appId),
                achievementName = row.achievementName,
                unlockedAt = evidence.rarestUnlockedAt,
                recordedPercent = row.rarityPercent,
                tier = Gamification.tierFor(row.rarityPercent),
                iconUrl = row.iconUrl,
            )
        }
    val recent = evidence.recent
        .filter { it.at > 0 && it.appId in names }
        .sortedWith(compareByDescending<DatedAchievementEvidence> { it.at }
            .thenBy { it.appId }
            .thenBy { it.name })
        .take(PROFILE_RECENT_UNLOCKS)
        .map { unlock ->
            ProfileUnlock(
                appId = unlock.appId,
                gameName = names.getValue(unlock.appId),
                achievementName = unlock.name,
                unlockedAt = unlock.at,
                recordedPercent = unlock.rarityPercent,
                tier = unlock.rarityPercent?.let(Gamification::tierFor),
                iconUrl = unlock.iconUrl,
            )
        }
    return ProfileHighlights(rarest = rarest, recent = recent)
}

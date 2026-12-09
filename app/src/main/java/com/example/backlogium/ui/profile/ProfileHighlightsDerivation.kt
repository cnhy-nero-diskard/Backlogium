package com.example.backlogium.ui.profile

import com.example.backlogium.data.repo.AchievementEvidenceSnapshot
import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.UnlockedAchievementRarity
import com.example.backlogium.gamification.Gamification

/** How many dated unlocks the profile lists as recent. */
internal const val PROFILE_RECENT_UNLOCKS = 3

/**
 * The profile's achievement highlights from confirmed, locally stored unlock evidence.
 *
 * - **Rarest:** the lowest percent recorded for an unlock. Ties go to the most recent unlock
 *   (an undated one counts as oldest), then the lower app ID, then the name, so the same evidence
 *   always highlights the same achievement.
 * - **Recent:** the newest dated unlocks. An unlock without a supported date is never "recent":
 *   presenting it there would invent a time Steam never reported.
 *
 * [visibleGames] is the hidden-filtered library. The evidence read already excludes hidden games;
 * filtering again here keeps the rule visible at the place a highlight is chosen, and gives the
 * game its display name.
 */
internal fun deriveProfileHighlights(
    evidence: AchievementEvidenceSnapshot,
    visibleGames: List<LibraryGame>,
): ProfileHighlights {
    val names = visibleGames.associate { it.appId to it.name }
    val datedUnlocks = evidence.unlocks.filter { it.at > 0 && it.appId in names }
    val unlockedAt = datedUnlocks.associate { (it.appId to it.apiName) to it.at }
    val rarest = evidence.lifetimeRarity
        .filter { it.appId in names }
        .sortedWith(
            compareBy<UnlockedAchievementRarity> { it.rarityPercent }
                .thenByDescending { unlockedAt[it.appId to it.apiName] ?: Long.MIN_VALUE }
                .thenBy { it.appId }
                .thenBy { it.achievementName },
        )
        .firstOrNull()
        ?.let { row ->
            ProfileUnlock(
                appId = row.appId,
                gameName = names.getValue(row.appId),
                achievementName = row.achievementName,
                unlockedAt = unlockedAt[row.appId to row.apiName],
                recordedPercent = row.rarityPercent,
                tier = Gamification.tierFor(row.rarityPercent),
                iconUrl = row.iconUrl,
            )
        }
    val recent = datedUnlocks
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

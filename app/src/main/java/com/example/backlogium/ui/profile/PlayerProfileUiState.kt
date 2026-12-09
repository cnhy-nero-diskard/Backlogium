package com.example.backlogium.ui.profile

import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.gamification.RarityTier
import java.time.LocalDate

/**
 * The player profile, built only from local data for the active account.
 *
 * Carries no SteamID, profile URL, or credential in any state: the screen cannot show what the
 * state does not hold, so leaving identifiers out here is the guarantee rather than a rendering
 * choice.
 */
sealed interface PlayerProfileUiState {
    data object Loading : PlayerProfileUiState

    /** Credentials are not configured; nothing from any previous account is retained. */
    data object NotConnected : PlayerProfileUiState

    data class Ready(
        /** The persisted "Show my Steam name and avatar" choice, for the top-bar toggle. */
        val identityVisible: Boolean,
        val hero: ProfileHero,
        val freshness: ProfileFreshness,
        /** Null until the first sync: the sections then say when they fill in instead. */
        val quest: ProfileQuest?,
        val activity: ProfileActivity?,
        val highlights: ProfileHighlights?,
    ) : PlayerProfileUiState
}

/**
 * Whose progress this is. [personaName] and [avatarUrl] are null when identity is hidden or not
 * synced yet, and the screen renders the one neutral identity for both.
 */
data class ProfileHero(
    val personaName: String?,
    val avatarUrl: String?,
    /** Null before the first sync. */
    val progression: ProfileProgression?,
)

/** All-time Backlogium progression; every figure here is Inferred by the engine. */
data class ProfileProgression(
    val level: Int,
    val xpIntoLevel: Long,
    val xpForNext: Long,
    val totalXp: Long,
    val currentStreak: Int,
    val longestStreak: Int,
    /** Imported Steam history contributes to XP, which changes what the level means. */
    val includesImportedHistory: Boolean,
    /** Today's quest is met, so the current streak already counts today (Home's wording rule). */
    val todayCounted: Boolean,
) {
    val xpFraction: Float
        get() = if (xpForNext > 0) (xpIntoLevel.toFloat() / xpForNext).coerceIn(0f, 1f) else 0f
}

sealed interface ProfileFreshness {
    data object NeverSynced : ProfileFreshness
    data class Synced(val at: Long) : ProfileFreshness

    /** The latest attempt failed; the figures come from the last successful sync at [lastSuccessAt]. */
    data class LastAttemptFailed(val lastSuccessAt: Long) : ProfileFreshness
}

/** Today's quest, exactly as Home resolves it. */
data class ProfileQuest(
    val minutesPlayed: Int,
    val goalMinutes: Int,
    val mode: QuestMode,
    val met: Boolean,
    val creditUnavailable: Boolean,
)

/** The fixed rolling 30 days ending today, as Analytics' THIRTY_DAYS window resolves them. */
data class ProfileActivity(
    /** First represented date: later than the window's first day when tracking began inside it. */
    val start: LocalDate,
    val endInclusive: LocalDate,
    /** True when [start] was moved forward to the first tracked date. */
    val clipped: Boolean,
    val trackedMinutes: Int,
    val activeDays: Int,
    val questMetDays: Int,
    val provenance: PlaytimeProvenance,
    /** The total mixes in shared-game presence activity, which its qualifier must say. */
    val includesSharedPlay: Boolean,
) {
    val hasActivity: Boolean get() = trackedMinutes > 0
}

data class ProfileHighlights(
    val rarest: ProfileUnlock?,
    /** Most recent dated unlocks, newest first; undated unlocks never appear. */
    val recent: List<ProfileUnlock>,
) {
    val isEmpty: Boolean get() = rarest == null && recent.isEmpty()
}

data class ProfileUnlock(
    val appId: Long,
    val gameName: String,
    val achievementName: String,
    /** Null for an unlock Steam reported without a usable date. */
    val unlockedAt: Long?,
    /** The percent recorded at sync for this unlock, or null when none was recorded. */
    val recordedPercent: Double?,
    val tier: RarityTier?,
    val iconUrl: String? = null,
)

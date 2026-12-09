package com.example.backlogium.ui.profile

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
        /** The persisted choice to show the Steam name and avatar on this profile. */
        val identityVisible: Boolean,
        val hero: ProfileHero,
        val freshness: ProfileFreshness,
        /** The player as a whole; null before the first sync. */
        val lifetime: ProfileLifetime?,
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

/**
 * The lifetime record: Steam's account figures beside what Backlogium itself has tracked. Daily and
 * windowed figures stay on Home and Analytics.
 */
data class ProfileLifetime(
    /** Null when no Steam figures are stored for this account yet. */
    val steam: ProfileSteamFigures?,
    /** Confirmed unlocks across the account, hidden games included; null while loading. */
    val achievementsUnlocked: Int?,
    val tracked: ProfileTracked,
)

/** Steam's own figures, the same values Settings ▸ Library & games shows, hidden games included. */
data class ProfileSteamFigures(
    /** Null when Steam has not provided a level. */
    val steamLevel: Int?,
    val gamesOwned: Int,
    val playtimeMinutes: Long,
)

sealed interface ProfileTracked {
    data object Loading : ProfileTracked

    /** Nothing tracked yet: the record says when these figures arrive rather than showing zeros. */
    data object None : ProfileTracked

    /** Active and quest-met days from the first tracked date through today. */
    data class Since(val start: LocalDate, val activeDays: Int, val questMetDays: Int) : ProfileTracked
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

package com.example.backlogium.data.repo

import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Confirmed player evidence only; catalogue entries never imply progress. */
data class DatedAchievementEvidence(
    val appId: Long,
    val apiName: String,
    val name: String,
    val at: Long,
    val rarityPercent: Double?,
    val iconUrl: String? = null,
)
data class DatedCompletionEvidence(val appId: Long, val observedAt: Long)
data class AchievementEvidenceSnapshot(
    val unlocks: List<DatedAchievementEvidence> = emptyList(),
    val completions: List<DatedCompletionEvidence> = emptyList(),
    val unsupportedUnlocks: Int = 0,
    val unsupportedCompletions: Int = 0,
    val lifetimeRarity: List<UnlockedAchievementRarity> = emptyList(),
)

/** The bounded evidence needed by the player profile's rarest and recent achievement highlights. */
data class ProfileHighlightEvidence(
    val rarest: UnlockedAchievementRarity? = null,
    val rarestUnlockedAt: Long? = null,
    val recent: List<DatedAchievementEvidence> = emptyList(),
)

@Singleton
class AchievementInsightsRepository @Inject constructor(private val database: BacklogiumDatabase) {
    /** One rarest unlock and the three newest dated unlocks, all fenced to the visible account. */
    fun profileHighlightEvidence(account: String): Flow<ProfileHighlightEvidence> =
        database.invalidationTracker.createFlow("achievements", "games", "hidden_games", "player_profile").map {
            database.withTransaction {
                val dao = database.achievementInsightsDao()
                val rarest = dao.rarestProfileUnlock(account)
                ProfileHighlightEvidence(
                    rarest = rarest?.let {
                        UnlockedAchievementRarity(
                            it.appId,
                            it.gameName,
                            it.displayName?.takeIf(String::isNotBlank) ?: it.apiName,
                            it.rarityPercent,
                            it.apiName,
                            it.iconUrl,
                        )
                    },
                    rarestUnlockedAt = rarest?.unlockedAt?.takeIf { it > 0 },
                    recent = dao.recentProfileUnlocks(account).map {
                        DatedAchievementEvidence(it.appId, it.apiName, it.name, it.unlockedAt, it.snapshotPercent, it.iconUrl)
                    },
                )
            }
        }.distinctUntilChanged()

    /** A bounded indexed read and coverage aggregates from one account-fenced Room snapshot. */
    fun between(account: String, start: Long, end: Long): Flow<AchievementEvidenceSnapshot> =
        database.invalidationTracker.createFlow("achievements", "game_achievement_sync", "hidden_games", "player_profile", "games").map {
            database.withTransaction {
                database.achievementInsightsDao().readSnapshot(account, start, end)
            }
        }

    /** Confirmed unlocks across the account, hidden games included; account-fenced in SQL. */
    fun lifetimeUnlockCount(account: String): Flow<Int> =
        database.invalidationTracker.createFlow("achievements", "player_profile").map {
            database.achievementInsightsDao().lifetimeUnlockCount(account)
        }.distinctUntilChanged()
}

internal suspend fun com.example.backlogium.data.local.dao.AchievementInsightsDao.readSnapshot(
    account: String,
    start: Long,
    end: Long,
): AchievementEvidenceSnapshot = AchievementEvidenceSnapshot(
    unlocks(account, start, end).map {
        DatedAchievementEvidence(it.appId, it.apiName, it.name, it.unlockedAt, it.snapshotPercent, it.iconUrl)
    },
    completions(account, start, end).map { DatedCompletionEvidence(it.appId, it.completedAt) },
    unsupportedUnlocks(account),
    unsupportedCompletions(account),
    lifetimeRarity(account).map {
        UnlockedAchievementRarity(
            it.appId, it.gameName, it.displayName?.takeIf(String::isNotBlank) ?: it.apiName, it.rarityPercent, it.apiName, it.iconUrl,
        )
    },
)

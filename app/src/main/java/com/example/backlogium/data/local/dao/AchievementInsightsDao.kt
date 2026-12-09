package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Query

@Dao
interface AchievementInsightsDao {
    @Query("SELECT a.appId, g.name AS gameName, a.apiName, a.displayName, a.snapshotPercent AS rarityPercent, a.iconUrl, a.unlockedAt " +
        "FROM achievements a JOIN games g ON g.appId = a.appId WHERE a.unlocked = 1 AND a.retired = 0 AND a.snapshotPercent IS NOT NULL " +
        "AND a.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account) " +
        "ORDER BY a.snapshotPercent ASC, CASE WHEN a.unlockedAt > 0 THEN a.unlockedAt END DESC, a.appId ASC, " +
        "COALESCE(NULLIF(TRIM(a.displayName), ''), a.apiName) ASC, a.apiName ASC LIMIT 1")
    suspend fun rarestProfileUnlock(account: String): RarestProfileUnlockRow?

    @Query("SELECT a.appId, a.apiName, COALESCE(a.displayName, a.apiName) AS name, a.unlockedAt, a.snapshotPercent, a.iconUrl " +
        "FROM achievements a JOIN games g ON g.appId = a.appId WHERE a.unlocked = 1 AND a.retired = 0 AND a.unlockedAt > 0 " +
        "AND a.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account) " +
        "ORDER BY a.unlockedAt DESC, a.appId ASC, COALESCE(a.displayName, a.apiName) ASC, a.apiName ASC LIMIT 3")
    suspend fun recentProfileUnlocks(account: String): List<DatedUnlockRow>

    @Query("SELECT a.appId, g.name AS gameName, a.apiName, a.displayName, a.snapshotPercent AS rarityPercent, a.iconUrl " +
        "FROM achievements a JOIN games g ON g.appId = a.appId WHERE a.unlocked = 1 AND a.retired = 0 AND a.snapshotPercent IS NOT NULL " +
        "AND a.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun lifetimeRarity(account: String): List<LifetimeRarityRow>

    @Query("SELECT a.appId, a.apiName, COALESCE(a.displayName, a.apiName) AS name, a.unlockedAt, a.snapshotPercent, a.iconUrl FROM achievements a " +
        "WHERE a.unlocked = 1 AND a.retired = 0 " +
        "AND a.unlockedAt > 0 AND a.unlockedAt >= :start AND a.unlockedAt < :end " +
        "AND a.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun unlocks(account: String, start: Long, end: Long): List<DatedUnlockRow>

    @Query("SELECT appId, completedAt FROM game_achievement_sync WHERE completedAt >= :start AND completedAt < :end " +
        "AND appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun completions(account: String, start: Long, end: Long): List<DatedCompletionRow>

    @Query("SELECT COUNT(*) FROM achievements a " +
        "WHERE a.unlocked = 1 AND a.retired = 0 AND (a.unlockedAt IS NULL OR a.unlockedAt <= 0) " +
        "AND a.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun unsupportedUnlocks(account: String): Int

    /**
     * Every confirmed unlock on the account, hidden games included: a count names no game, and it
     * describes the Steam account as the Steam figures beside it do.
     */
    @Query("SELECT COUNT(*) FROM achievements a WHERE a.unlocked = 1 AND a.retired = 0 " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun lifetimeUnlockCount(account: String): Int

    @Query("SELECT COUNT(*) FROM game_achievement_sync s WHERE s.completedAt IS NULL AND s.hasAchievements = 1 " +
        "AND EXISTS (SELECT 1 FROM achievements a WHERE a.appId = s.appId AND a.retired = 0) " +
        "AND NOT EXISTS (SELECT 1 FROM achievements a WHERE a.appId = s.appId AND a.retired = 0 AND a.unlocked = 0) " +
        "AND s.appId NOT IN (SELECT appId FROM hidden_games) " +
        "AND EXISTS (SELECT 1 FROM player_profile WHERE steamId = :account)")
    suspend fun unsupportedCompletions(account: String): Int
}

data class DatedUnlockRow(val appId: Long, val apiName: String, val name: String, val unlockedAt: Long, val snapshotPercent: Double?, val iconUrl: String?)
data class DatedCompletionRow(val appId: Long, val completedAt: Long)
data class RarestProfileUnlockRow(
    val appId: Long,
    val gameName: String,
    val apiName: String,
    val displayName: String?,
    val rarityPercent: Double,
    val iconUrl: String?,
    val unlockedAt: Long?,
)

data class LifetimeRarityRow(val appId: Long, val gameName: String, val apiName: String, val displayName: String?, val rarityPercent: Double, val iconUrl: String?)

package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.example.backlogium.domain.ContributionCredit
import kotlinx.coroutines.flow.Flow

/** Narrow reads for the daily XP ledger. Recovery placement reads share the canonical session DAO. */
@Dao
interface DailyXpDao {
    @Query(XP_PROFILE_QUERY)
    fun observeProfile(): Flow<DailyXpProfile?>

    @Query(XP_PROFILE_QUERY)
    suspend fun readProfile(): DailyXpProfile?

    @Query(
        "SELECT appId, backfillMinutes + manualSharedMinutes AS minutes FROM games " +
            "WHERE backfillMinutes + manualSharedMinutes != 0 AND $VISIBLE_XP_APP",
    )
    suspend fun readGameOffsets(): List<DailyXpGameOffset>

    @Query("SELECT id, appId, startAt, minutes, open, endAt FROM sessions WHERE $VISIBLE_XP_APP ORDER BY id")
    suspend fun readSessions(): List<DailyXpSession>

    @Query(
        "SELECT appId, authorizedMinutes FROM playtime_contributions " +
            "WHERE account = :accountId AND $VISIBLE_XP_APP ORDER BY contributionId",
    )
    suspend fun readContributions(accountId: String): List<ContributionCredit>

    @Query(
        "SELECT apiName, snapshotPercent, unlockedAt FROM achievements " +
            "WHERE unlocked = 1 AND retired = 0 AND $VISIBLE_XP_APP ORDER BY appId, apiName",
    )
    suspend fun readUnlocks(): List<DailyXpUnlock>

    /** Share the engine's cache precedence, including cached rows with unknown lengths. */
    @Query("SELECT appId, completionistMinutes FROM ($HLTB_DATA_WITH_DATASET_QUERY) WHERE appId IN (:appIds)")
    suspend fun readCompletionistMinutes(appIds: List<Long>): List<DailyXpCompletionistMinutes>
}

private const val XP_PROFILE_QUERY =
    "SELECT steamId, totalXp, gamificationConfigVersion, pendingImportRecompute, " +
        "pendingXpIntegrityCorrection, historyImportCaptured FROM player_profile WHERE id = 0"

private const val VISIBLE_XP_APP = "appId NOT IN (SELECT appId FROM hidden_games)"

data class DailyXpProfile(
    val steamId: String,
    val totalXp: Long,
    val gamificationConfigVersion: Long,
    val pendingImportRecompute: Boolean,
    val pendingXpIntegrityCorrection: Boolean,
    val historyImportCaptured: Boolean,
)

data class DailyXpGameOffset(val appId: Long, val minutes: Long)

data class DailyXpSession(
    val id: Long,
    val appId: Long,
    val startAt: Long,
    val minutes: Int,
    val open: Boolean,
    val endAt: Long?,
)

data class DailyXpUnlock(val apiName: String, val snapshotPercent: Double?, val unlockedAt: Long?)

data class DailyXpCompletionistMinutes(val appId: Long, val completionistMinutes: Int?)

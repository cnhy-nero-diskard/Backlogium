package com.example.backlogium.data.repo

import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.di.ApplicationScope
import com.example.backlogium.domain.DailyXpLedger
import com.example.backlogium.domain.DailyXpSeries
import com.example.backlogium.domain.DatedXpUnlock
import com.example.backlogium.domain.XpAccounting
import com.example.backlogium.domain.attributeDailyXp
import com.example.backlogium.gamification.AchievementInput
import com.example.backlogium.gamification.RuleConfig
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class DailyXpAttribution(
    val accountId: String,
    val zone: ZoneId,
    val series: DailyXpSeries,
    val updating: Boolean,
) {
    val accounting = XpAccounting(series.undated, updating)
}

/** Shared, read-only replay of the XP-bearing ledger for Home and History. */
@Singleton
class DailyXpRepository @Inject constructor(
    private val database: BacklogiumDatabase,
    private val settings: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private val snapshots = database.invalidationTracker.createFlow(
        "player_profile", "games", "hidden_games", "sessions", "achievements", "playtime_contributions",
        "recovery_timed_placements", "recovery_unknown_allocations", "recovery_allocation_recipes",
        "hltb_data", "hltb_dataset_mappings", "hltb_dataset_lengths", "hltb_dataset_state",
    ).conflate()
        .map { database.withTransaction { readSnapshot() } }
        .flowOn(Dispatchers.Default)
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    private val replayLock = Mutex()
    private var cachedReplay: Pair<ReplayKey, DailyXpSeries>? = null

    fun observe(accountId: String, zone: ZoneId): Flow<DailyXpAttribution?> =
        combine(snapshots, settings.ruleConfigWithVersion) { snapshot, rules ->
            val profile = snapshot?.profile?.takeIf { it.steamId == accountId } ?: return@combine null
            val key = ReplayKey(accountId, zone, rules.config, snapshot.ledger)
            val series = replayLock.withLock {
                cachedReplay?.takeIf { it.first == key }?.second
                    ?: attributeDailyXp(key.ledger, zone, rules.config).also { cachedReplay = key to it }
            }
            DailyXpAttribution(
                accountId = accountId,
                zone = zone,
                series = series,
                updating = profile.totalXp != series.totalXp ||
                    profile.gamificationConfigVersion != rules.version ||
                    profile.pendingImportRecompute || profile.pendingXpIntegrityCorrection || profile.historyImportCaptured,
            )
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

    private suspend fun readSnapshot(): Snapshot? {
        val profile = database.playerProfileDao().get()?.takeIf { it.steamId.isNotBlank() } ?: return null
        val dao = database.sessionDao()
        val hidden = dao.hiddenAppIdsSnapshot().toSet()
        val offsets = database.gameDao().getAll().asSequence()
            .filterNot { it.appId in hidden }
            .associate { it.appId to (it.backfillMinutes.toLong() + it.manualSharedMinutes) }
            .filterValues { it != 0L }
        val sessions = dao.getAll().filterNot { it.appId in hidden }.map { it.toCredit() }
        val contributions = dao.activeRecoveryContributionsSnapshot()
            .filterNot { it.appId in hidden }.map { it.toCredit() }
        val playingApps = buildSet {
            addAll(offsets.keys)
            sessions.forEach { add(it.appId) }
            contributions.forEach { add(it.appId) }
        }
        val completionistMinutes = database.hltbDataDao().getAllWithDataset().asSequence()
            .filter { it.appId in playingApps }.associate { it.appId to it.completionistMinutes }
        val unlocks = database.achievementDao().getAllUnlocked().filterNot { it.appId in hidden }.map {
            DatedXpUnlock(AchievementInput(it.apiName, it.unlocked, it.snapshotPercent), it.unlockedAt)
        }
        val ledger = DailyXpLedger(
            gameOffsets = offsets,
            completionistMinutes = completionistMinutes,
            sessions = sessions,
            contributions = contributions,
            timedShares = dao.activeRecoveryTimedPlacementsSnapshot()
                .filterNot { it.appId in hidden }.map { it.toCredit() },
            allocations = dao.activeRecoveryAllocationsSnapshot()
                .filterNot { it.appId in hidden }.map { it.toCredit() },
            recipes = dao.activeRecoveryRecipesSnapshot()
                .filterNot { it.appId in hidden }.map { it.toCredit() },
            unlocks = unlocks,
        )
        return Snapshot(profile, ledger)
    }

    private data class Snapshot(val profile: PlayerProfile, val ledger: DailyXpLedger)

    private data class ReplayKey(
        val accountId: String,
        val zone: ZoneId,
        val rules: RuleConfig,
        val ledger: DailyXpLedger,
    )
}

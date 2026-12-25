package com.example.backlogium.data.backup

import android.content.Context
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.PlaySessionEndPublisher
import com.example.backlogium.data.repo.PresenceObserver
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.work.SteamSyncCoordinator
import com.example.backlogium.work.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import java.lang.reflect.Proxy

/** The real import and export over [database]. Steam must not be reached from here. */
internal fun testBackupRepository(
    context: Context,
    database: BacklogiumDatabase,
    settings: SettingsDataStore,
    portable: PortableBackupStore,
    credentials: CredentialsProvider,
    time: TimeProvider,
    scope: CoroutineScope,
    json: Json,
): BackupRepository {
    val liveStatus = LiveStatusRepository(
        steamApi = unusedSteamApi(),
        gameDao = database.gameDao(),
        hiddenGameDao = database.hiddenGameDao(),
        profileDao = database.playerProfileDao(),
        credentials = credentials,
        settings = FakeSettingsRepository(),
        time = time,
        sessionEnds = PlaySessionEndPublisher(),
        presenceObserver = PresenceObserver { _, _, _ -> },
        diagnostics = null,
        scope = scope,
    )
    val exportMapper = BackupExportMapper(
        gameDao = database.gameDao(),
        gameAchievementSyncDao = database.gameAchievementSyncDao(),
        gamePreferenceDao = database.gamePreferenceDao(),
        achievementDao = database.achievementDao(),
        sessionDao = database.sessionDao(),
        dailyProgressDao = database.dailyProgressDao(),
        hltbDataDao = database.hltbDataDao(),
        playerProfileDao = database.playerProfileDao(),
        collectionDao = database.collectionDao(),
        hiddenGameDao = database.hiddenGameDao(),
        excludedSharedGameDao = database.excludedSharedGameDao(),
        recoveryStore = DaoRecoveryBackupStore(database.playtimeRecoveryDao(), database.sessionDao()),
        settings = settings,
        credentials = credentials,
        time = time,
        transaction = RoomDatabaseTransactionScope(database),
        gameTagCacheDao = database.gameTagCacheDao(),
    )
    return BackupRepository(
        context = context,
        json = json,
        exportMapper = exportMapper,
        mergeEngine = testMergeEngine(database, credentials, time),
        settings = settings,
        credentials = credentials,
        time = time,
        syncScheduler = SyncScheduler(context, scope),
        derivedStateWrites = DerivedStateWriteCoordinator(),
        liveStatusRepository = liveStatus,
        syncCoordinator = SteamSyncCoordinator(),
        portable = portable,
        applicationScope = scope,
    )
}

internal fun testMergeEngine(
    database: BacklogiumDatabase,
    credentials: CredentialsProvider,
    time: TimeProvider,
    profile: PlayerProfileDao = database.playerProfileDao(),
) = BackupMergeEngine(
    gameDao = database.gameDao(),
    gamePreferenceDao = database.gamePreferenceDao(),
    sessionDao = database.sessionDao(),
    dailyProgressDao = database.dailyProgressDao(),
    hltbDataDao = database.hltbDataDao(),
    achievementDao = database.achievementDao(),
    gameAchievementSyncDao = database.gameAchievementSyncDao(),
    playerProfileDao = profile,
    collectionDao = database.collectionDao(),
    excludedSharedGameDao = database.excludedSharedGameDao(),
    hiddenGameDao = database.hiddenGameDao(),
    gamificationUpdater = GamificationUpdater(
        database.sessionDao(),
        database.dailyProgressDao(),
        database.playerProfileDao(),
        database.hltbDataDao(),
        database.achievementDao(),
        database.gameDao(),
        database.hiddenGameDao(),
    ),
    time = time,
    derivedStateWrites = DerivedStateWriteCoordinator(),
    transaction = RoomDatabaseTransactionScope(database),
    recoveryStore = DaoRecoveryBackupStore(database.playtimeRecoveryDao(), database.sessionDao()),
    credentials = credentials,
    gameTagCacheDao = database.gameTagCacheDao(),
)

private fun unusedSteamApi(): SteamApi = Proxy.newProxyInstance(
    SteamApi::class.java.classLoader,
    arrayOf(SteamApi::class.java),
) { _, method, _ -> error("Unexpected Steam API call in a backup test: ${method.name}") } as SteamApi

package com.example.backlogium.data.backup

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameRecoveryState
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.PlaySessionEndPublisher
import com.example.backlogium.data.repo.PresenceObserver
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.work.SteamSyncCoordinator
import com.example.backlogium.work.SyncScheduler
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The real import entry point must reject an unusable observation epoch before it enters any
 * account, visibility, transaction, or derived-state boundary. The receiving database is seeded
 * so this checks preservation as well as the absence of imported rows.
 */
@RunWith(RobolectricTestRunner::class)
class BackupRepositoryRecoveryPreflightTest {

    private val context = RuntimeEnvironment.getApplication()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private lateinit var database: BacklogiumDatabase
    private lateinit var appScope: CoroutineScope
    private lateinit var repository: BackupRepository
    private lateinit var portable: PortableBackupStore
    private lateinit var snapshots: SnapshotStore

    @Before
    fun setUp() = runBlocking {
        context.contentResolver.acquireContentProviderClient("${context.packageName}.backup-share")?.close()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        database = Room.inMemoryDatabaseBuilder(context, BacklogiumDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        seedReceivingState()
        snapshots = SnapshotStore(context)
        portable = PortableBackupStore(context, json, snapshots)
        repository = realBackupRepository(context)
    }

    @After
    fun tearDown() {
        appScope.cancel()
        database.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test
    fun zeroEpochObservationOnlyBackup_isRejectedBeforeAnyReceivingStateChanges() = runBlocking {
        val before = snapshot()

        val failure = runCatching { repository.importBackup(invalidObservationOnlyBackup()) }.exceptionOrNull()

        assertTrue("the real import boundary must reject the file", failure is IllegalArgumentException)
        assertEquals("Invalid backup", failure?.message)
        assertEquals("no local raw, recovery, or progression state may change", before, snapshot())
    }

    @Test
    fun zeroEpochContributionBackup_isRejectedBeforeAnyReceivingStateChanges() = runBlocking {
        val before = snapshot()

        val failure = runCatching { repository.importBackup(invalidContributionBackup()) }.exceptionOrNull()

        assertTrue("the real import boundary must reject the file", failure is IllegalArgumentException)
        assertEquals("Invalid backup", failure?.message)
        assertEquals("no local raw, recovery, or progression state may change", before, snapshot())
    }

    @Test
    fun nonRepresentableObservationHighWater_isRejectedBeforeAnyReceivingStateChanges() = runBlocking {
        val before = snapshot()

        val failure = runCatching {
            repository.importBackup(observationBackup(highWater = Int.MAX_VALUE.toLong() + 1L))
        }.exceptionOrNull()

        assertTrue("the live detector cannot import this v3 high-water", failure is IllegalArgumentException)
        assertEquals("Invalid backup", failure?.message)
        assertEquals(before, snapshot())
    }

    @Test
    fun recoveryAccountDifferentFromBackupIdentity_isRejectedBeforeAnyReceivingStateChanges() = runBlocking {
        val before = snapshot()
        val mismatched = observationBackup(highWater = 60L).copy(
            identity = BackupIdentity(steamId64 = FOREIGN_ACCOUNT),
        )

        val failure = runCatching { repository.importBackup(mismatched) }.exceptionOrNull()

        assertTrue("inconsistent source account linkage must fail preflight", failure is IllegalArgumentException)
        assertEquals("Invalid backup", failure?.message)
        assertEquals(before, snapshot())
    }

    @Test
    fun confirmedForeignBackupWarnsBeforeConfirmationThenKeepsItsBaselineInactive() = runBlocking {
        val foreignFile = observationBackup(highWater = 605L).let { backup ->
            backup.copy(
                identity = BackupIdentity(steamId64 = FOREIGN_ACCOUNT),
                recovery = backup.recovery!!.copy(
                    observations = backup.recovery.observations!!.map { it.copy(account = FOREIGN_ACCOUNT) },
                ),
            )
        }
        val source = legacyBackup(foreignFile)
        val restored = (repository.parseStoredBackup(source.first) as ParsedBackup.Valid).file
        val before = snapshot()

        assertTrue(repository.isMismatched(restored))
        // SettingsViewModel holds this valid file for explicit confirmation; only the subsequent
        // onConfirmMismatchImport path invokes importBackup. No receiving write precedes consent.
        assertEquals(before, snapshot())

        val summary = repository.importBackup(restored)

        assertTrue(summary.recoveryWarnings.any {
            it.account == FOREIGN_ACCOUNT && it.detail.contains("kept inactive")
        })
        assertEquals(ACCOUNT, database.playerProfileDao().get()!!.steamId)
        assertNull(database.playtimeRecoveryDao().state(ACCOUNT, IMPORTED_APP))
        assertNull(database.playtimeRecoveryDao().state(FOREIGN_ACCOUNT, IMPORTED_APP))
        assertTrue(database.playtimeRecoveryDao().contributionsForGame(ACCOUNT, IMPORTED_APP).isEmpty())
        assertEquals("the permitted imported session remains preserved", 60,
            database.sessionDao().creditedMinutesByGame().single { it.appId == IMPORTED_APP }.minutes)
        assertEquals(60, database.dailyProgressDao().getByDate("2026-07-17")!!.minutesPlayed)
    }

    @Test
    fun storedRestoreUsesTheBoundedImportPreflightForPrivateAndSharedFiles() = runBlocking {
        val payload = observationBackup(highWater = 605L)
        val before = snapshot()
        val provider = BackupTestDocumentsProvider(context)
        authorize()
        val legacy = legacyBackup(payload)
        val shared = publish(payload, 2_000)

        for ((entry, stored) in listOf(legacy, shared to provider.file("backups/${shared.fileName}"))) {
            assertEquals(ParsedBackup.Valid(payload), repository.parseStoredBackup(entry))
            stored.writeText("{broken")
            assertEquals(ParsedBackup.InvalidFormat, repository.parseStoredBackup(entry))
            RandomAccessFile(stored, "rw").use { it.setLength(BackupRepository.MAX_IMPORT_BYTES + 1) }
            assertTrue(repository.parseStoredBackup(entry) is ParsedBackup.TooLarge)
            assertTrue(stored.delete())
            assertEquals(ParsedBackup.InvalidFormat, repository.parseStoredBackup(entry))
        }
        assertEquals(before, snapshot())
    }

    @Test
    fun sharesOlderAndLatestEntriesAndRejectsChangedMissingOrInvalidBytes() = runBlocking {
        val provider = BackupTestDocumentsProvider(context)
        authorize()
        val old = publish(backup(), 1_000)
        val latest = publish(backup().copy(exportedAt = "2026-12-06T02:00:00Z"), 2_000)
        assertEquals(listOf(latest, old), repository.backupStatus.value.entries)

        for ((entry, displayName) in listOf(
            old to "Backlogium-backup-1970-01-01_00-00-01_UTC.json",
            latest to "Backlogium-backup-1970-01-01_00-00-02_UTC.json",
        )) {
            val original = provider.file("backups/${entry.fileName}")
            val uri = checkNotNull(repository.prepareShare(entry))
            assertEquals(displayName, shareDisplayName(uri))
            val action = backupShareChooser(uri).getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
            assertEquals(Intent.ACTION_SEND, action.action)
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            assertArrayEquals(original.readBytes(), bytes)
            assertFalse(bytes.decodeToString().contains("fixture-key"))
            assertTrue(original.isFile)
        }
        val file = provider.file("backups/${old.fileName}")
        file.writeText(json.encodeToString(backup().copy(exportedAt = "2026-12-06T03:00:00Z")))
        assertNull(repository.prepareShare(old))
        assertTrue(file.delete())
        assertNull(repository.prepareShare(old))
        val (legacy, source) = legacyBackup(backup())
        source.writeText("Invalid JSON")
        assertNull(repository.prepareShare(legacy))
        assertEquals("Invalid JSON", source.readText())
    }

    @Test
    fun shareCacheUsesAnExactReadGrantAndKeepsDelayedReadersWorkingThroughCleanup() = runBlocking {
        val (entry, source) = legacyBackup(backup())
        val uri = checkNotNull(repository.prepareShare(entry))
        assertEquals("Backlogium-backup-1970-01-01_00-00-01_UTC.json", shareDisplayName(uri))
        val chooser = backupShareChooser(uri)
        val action = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/json", action.type)
        assertEquals(uri, action.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(uri, action.clipData!!.getItemAt(0).uri)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, action.flags)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, chooser.flags)

        val authority = "${context.packageName}.backup-share"
        assertTrue(runCatching { FileProvider.getUriForFile(context, authority, source) }.isFailure)
        val directory = File(context.cacheDir, "backup-share").listFiles()!!.single()
        val cache = BackupShareCache(context)
        val day = TimeUnit.DAYS.toMillis(1)
        val created = directory.lastModified()
        cache.cleanExpired(created + day - 1)
        context.contentResolver.openInputStream(uri)!!.use { delayedReader ->
            cache.cleanExpired(created + day)
            assertArrayEquals(source.readBytes(), delayedReader.readBytes())
        }
        assertFalse(directory.exists())
        assertTrue(source.isFile)
    }

    private fun shareDisplayName(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null)?.use {
            check(it.moveToFirst())
            it.getString(0)
        } ?: error("Missing share display name")

    private fun legacyBackup(file: BackupFile): Pair<BackupEntry, File> {
        val source = File(context.noBackupFilesDir, "backup_snapshots/1000.json")
        source.parentFile!!.mkdirs()
        writeBoundedBackup(json, file, source)
        return snapshots.snapshots().single { it.source == source }.entry to source
    }

    private suspend fun authorize() {
        assertEquals(
            BackupFolderAccess.Ready,
            portable.selectFolder(BackupTestDocumentsProvider.tree(), SafBackupDocuments.READ_WRITE),
        )
    }

    private suspend fun publish(file: BackupFile, at: Long): BackupEntry {
        portable.writeScheduled(true, at, 1_000, 7, { true }) { file }
        return repository.backupStatus.value.entries.first()
    }

    private suspend fun seedReceivingState() {
        database.gameDao().upsert(
            Game(
                appId = EXISTING_APP,
                name = "Existing local game",
                iconUrl = "",
                playtimeForever = 120,
                playtime2Weeks = 0,
                lastPlaytime = 120,
            ),
        )
        database.sessionDao().insert(
            Session(
                appId = EXISTING_APP,
                startAt = iso("2026-07-16T10:00:00Z"),
                endAt = iso("2026-07-16T11:00:00Z"),
                minutes = 60,
                open = false,
            ),
        )
        database.dailyProgressDao().upsert(
            DailyProgress(
                date = "2026-07-16",
                minutesPlayed = 60,
                goalMinutesPlayed = 15,
                questMet = true,
            ),
        )
        database.playerProfileDao().upsert(
            PlayerProfile(
                steamId = ACCOUNT,
                totalXp = 777L,
                level = 8,
                currentStreak = 3,
                longestStreak = 11,
                playtimeBackfilled = true,
            ),
        )
        database.playtimeRecoveryDao().upsertState(
            GameRecoveryState(
                account = ACCOUNT,
                appId = EXISTING_APP,
                baselineEpoch = 3,
                highWaterMinutes = 120,
                lastObservationAt = iso("2026-07-16T11:00:00Z"),
                lastObservationDate = "2026-07-16",
                lastObservationZone = "UTC",
                clockState = "VALID",
                updatedAt = iso("2026-07-16T11:00:00Z"),
            ),
        )
    }

    private suspend fun snapshot() = ReceivingSnapshot(
        games = database.gameDao().getAll(),
        sessions = database.sessionDao().getAll(),
        dailyProgress = database.dailyProgressDao().getAllOrdered(),
        profile = database.playerProfileDao().get(),
        recoveryStates = database.playtimeRecoveryDao().statesForAccount(ACCOUNT),
        recoveryContributions = database.playtimeRecoveryDao().contributionsForAccount(ACCOUNT),
    )

    private fun invalidObservationOnlyBackup() = BackupFile(
        formatVersion = 3,
        exportedAt = "2026-07-17T12:00:00Z",
        identity = BackupIdentity(steamId64 = ACCOUNT),
        ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 0, 5, 10, 20, 40, 80),
        games = listOf(BackupGame(appId = IMPORTED_APP, name = "Incoming game", isGoal = false, backfillMinutes = 0)),
        achievements = emptyList(),
        sessions = listOf(
            BackupSession(
                appId = IMPORTED_APP,
                startAt = "2026-07-17T10:00:00Z",
                endAt = "2026-07-17T11:00:00Z",
                minutes = 60,
                cloudContribution = BackupCloudContribution(
                    BackupContributionState.UNKNOWN,
                    BackupContributionState.UNKNOWN,
                ),
            ),
        ),
        dailyProgress = listOf(BackupDailyProgress("2026-07-17", 60, 15, true)),
        hltbData = emptyList(),
        librarySortPrefs = BackupLibrarySortPrefs(focus = "NAME", library = "PLAYTIME"),
        playerProfile = BackupPlayerProfile(
            totalXp = 99_999L,
            level = 99,
            currentStreak = 21,
            longestStreak = 99,
            playtimeBackfilled = false,
        ),
        computed = BackupComputed(emptyList(), emptyList()),
        recovery = BackupRecovery(
            observations = listOf(
                BackupRecoveryObservation(
                    account = ACCOUNT,
                    appId = IMPORTED_APP,
                    baselineEpoch = 0,
                    highWaterMinutes = 60,
                    lastObservationAt = "2026-07-17T12:00:00Z",
                    lastObservationDate = "2026-07-17",
                    lastObservationZone = "UTC",
                    clockState = "VALID",
                ),
            ),
            contributions = emptyList(),
            timedPlacements = emptyList(),
            unknownAllocations = emptyList(),
            recipes = emptyList(),
            replacements = emptyList(),
        ),
    )

    private fun observationBackup(highWater: Long): BackupFile {
        val backup = invalidObservationOnlyBackup()
        return backup.copy(
            recovery = backup.recovery!!.copy(
                observations = listOf(
                    backup.recovery.observations!!.single().copy(
                        baselineEpoch = 1L,
                        highWaterMinutes = highWater,
                    ),
                ),
            ),
        )
    }

    private fun invalidContributionBackup(): BackupFile {
        val backup = invalidObservationOnlyBackup()
        val observation = backup.recovery!!.observations!!.single().copy(baselineEpoch = 1L)
        return backup.copy(
            recovery = backup.recovery.copy(
                observations = listOf(observation),
                contributions = listOf(
                    BackupContribution(
                        contributionId = "zero-epoch-contribution",
                        account = ACCOUNT,
                        appId = IMPORTED_APP,
                        baselineEpoch = 0L,
                        fromMinutes = 0L,
                        toMinutes = 1L,
                        windowStartAt = "2026-07-17T10:00:00Z",
                        windowEndAt = "2026-07-17T12:00:00Z",
                        authorizedMinutes = 1L,
                        revision = 1L,
                        provenance = "RETROACTIVE_PLAY",
                        zone = "UTC",
                        observedZone = "UTC",
                    ),
                ),
                unknownAllocations = listOf(
                    BackupUnknownAllocation(
                        placementId = "zero-epoch-contribution:1:u:2026-07-17",
                        contributionId = "zero-epoch-contribution",
                        account = ACCOUNT,
                        appId = IMPORTED_APP,
                        revision = 1L,
                        date = "2026-07-17",
                        minutes = 1L,
                        method = "MULTI_DAY_ESTIMATE",
                        zone = "UTC",
                        windowStartAt = "2026-07-17T10:00:00Z",
                        windowEndAt = "2026-07-17T12:00:00Z",
                    ),
                ),
                replacements = emptyList(),
            ),
        )
    }

    private fun realBackupRepository(context: android.content.Context): BackupRepository {
        val settingsDataStore = SettingsDataStore(context)
        val credentialsProvider = ConfiguredCredentials
        val settingsRepository: SettingsRepository = FakeSettingsRepository()
        val liveStatus = LiveStatusRepository(
            steamApi = unusedSteamApi(),
            gameDao = database.gameDao(),
            hiddenGameDao = database.hiddenGameDao(),
            profileDao = database.playerProfileDao(),
            credentials = credentialsProvider,
            settings = settingsRepository,
            time = FixedTime,
            sessionEnds = PlaySessionEndPublisher(),
            presenceObserver = PresenceObserver { _, _, _ -> },
            diagnostics = null,
            scope = appScope,
        )
        val recoveryStore = DaoRecoveryBackupStore(database.playtimeRecoveryDao(), database.sessionDao())
        val transaction = RoomDatabaseTransactionScope(database)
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
            recoveryStore = recoveryStore,
            settings = settingsDataStore,
            credentials = credentialsProvider,
            time = FixedTime,
            transaction = transaction,
        )
        val updater = GamificationUpdater(
            database.sessionDao(),
            database.dailyProgressDao(),
            database.playerProfileDao(),
            database.hltbDataDao(),
            database.achievementDao(),
            database.gameDao(),
            database.hiddenGameDao(),
        )
        val mergeEngine = BackupMergeEngine(
            gameDao = database.gameDao(),
            gamePreferenceDao = database.gamePreferenceDao(),
            sessionDao = database.sessionDao(),
            dailyProgressDao = database.dailyProgressDao(),
            hltbDataDao = database.hltbDataDao(),
            achievementDao = database.achievementDao(),
            gameAchievementSyncDao = database.gameAchievementSyncDao(),
            playerProfileDao = database.playerProfileDao(),
            collectionDao = database.collectionDao(),
            excludedSharedGameDao = database.excludedSharedGameDao(),
            hiddenGameDao = database.hiddenGameDao(),
            gamificationUpdater = updater,
            time = FixedTime,
            derivedStateWrites = DerivedStateWriteCoordinator(),
            transaction = transaction,
            recoveryStore = recoveryStore,
            credentials = credentialsProvider,
        )
        return BackupRepository(
            context = context,
            json = json,
            exportMapper = exportMapper,
            mergeEngine = mergeEngine,
            settings = settingsDataStore,
            credentials = ConfiguredCredentials,
            time = FixedTime,
            syncScheduler = SyncScheduler(context, appScope),
            derivedStateWrites = DerivedStateWriteCoordinator(),
            liveStatusRepository = liveStatus,
            syncCoordinator = SteamSyncCoordinator(),
            portable = portable,
            applicationScope = appScope,
        )
    }

    private fun unusedSteamApi(): SteamApi = Proxy.newProxyInstance(
        SteamApi::class.java.classLoader,
        arrayOf(SteamApi::class.java),
    ) { _, method, _ -> error("Unexpected Steam API call in import-preflight test: ${method.name}") } as SteamApi

    private fun iso(text: String): Long = java.time.Instant.parse(text).toEpochMilli()

    private data class ReceivingSnapshot(
        val games: List<Game>,
        val sessions: List<Session>,
        val dailyProgress: List<DailyProgress>,
        val profile: PlayerProfile?,
        val recoveryStates: List<GameRecoveryState>,
        val recoveryContributions: List<com.example.backlogium.data.local.entity.PlaytimeContribution>,
    )

    private object ConfiguredCredentials : CredentialsProvider {
        override suspend fun currentCredentials() = CredentialsState.Configured(apiKey = "unused", steamId = ACCOUNT)
    }

    private object FixedTime : TimeProvider {
        override fun nowMillis(): Long = java.time.Instant.parse("2026-07-17T12:00:00Z").toEpochMilli()
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-07-17")
    }

    private companion object {
        const val ACCOUNT = "76561198000000000"
        const val FOREIGN_ACCOUNT = "76561198000000001"
        const val EXISTING_APP = 440L
        const val IMPORTED_APP = 730L
    }
}

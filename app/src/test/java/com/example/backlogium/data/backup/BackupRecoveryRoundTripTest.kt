package com.example.backlogium.data.backup

import androidx.room.Room
import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.GameRecoveryState
import com.example.backlogium.data.local.entity.PlaytimeContribution
import com.example.backlogium.data.local.entity.PlaytimeRecoveryJournal
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.RecoveryJournalStatus
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.TimedContributionPlacement
import com.example.backlogium.data.local.entity.UnknownTimeAllocation
import com.example.backlogium.data.local.entity.UnknownTimeAllocationRecipe
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.PlaytimeRecoveryCommitAdapter
import com.example.backlogium.data.repo.SessionActionWriter
import com.example.backlogium.domain.DerivedStateWriteCoordinator
import com.example.backlogium.domain.EarlierEstimatePlacementUseCase
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.domain.PlaytimeObservationCommitter
import com.example.backlogium.domain.SessionDiffer
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.gamification.RuleConfig
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * End-to-end version 3 recovery round trip (recover-missed-playtime tasks.md 8.1, 8.4, 8.5) through
 * the real export mapper, the real recovery store and the real merge engine, into a second database
 * that has never seen the recovery graph.
 */
@RunWith(RobolectricTestRunner::class)
class BackupRecoveryRoundTripTest {

    private lateinit var source: BacklogiumDatabase
    private lateinit var restored: BacklogiumDatabase
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Before fun setUp() {
        source = newDatabase()
        restored = newDatabase()
    }

    @After fun tearDown() {
        source.close()
        restored.close()
    }

    @Test
    fun recoveryRoundTrip_preservesExactQuantityDatesZonesAndUncertainty() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        source.sessionDao().insert(session(APP, minutes = 60))

        val file = exportMapper(source).buildExport()

        assertEquals(3, file.formatVersion)
        val recovery = file.recovery!!
        assertNotNull(recovery.unknownAllocations)
        assertEquals(4, recovery.unknownAllocations!!.size)
        assertEquals(105L, recovery.unknownAllocations!!.sumOf { it.minutes })
        assertEquals(
            setOf("2026-07-14", "2026-07-15", "2026-07-16", "2026-07-17"),
            recovery.unknownAllocations!!.map { it.date }.toSet(),
        )
        assertTrue(recovery.unknownAllocations!!.all { it.zone == "UTC" })
        assertEquals(1L, recovery.contributions!!.single().revision)
        assertEquals("RETROACTIVE_PLAY", recovery.contributions!!.single().provenance)
        assertEquals(605L, recovery.observations!!.single().highWaterMinutes)

        // No credentials, and a bucket carries no gameplay session boundary.
        val encoded = json.encodeToString(BackupFile.serializer(), file)
        assertFalse(encoded.contains("apiKey"))
        assertFalse(encoded.contains("secret"))
        val firstBucket = json.parseToJsonElement(encoded).jsonObject
            .getValue("recovery").jsonObject
            .getValue("unknownAllocations").jsonArray[0].jsonObject
        assertFalse(firstBucket.containsKey("startAt"))
        assertFalse(firstBucket.containsKey("endAt"))

        mergeEngine(restored).merge(file, RuleConfig())

        val restoredRecovery = recoveryStore(restored).read(ACCOUNT)
        assertEquals(4, restoredRecovery.unknownAllocations!!.size)
        assertEquals(105L, restoredRecovery.unknownAllocations!!.sumOf { it.minutes })
        assertEquals(
            recovery.unknownAllocations!!.map { it.date },
            restoredRecovery.unknownAllocations!!.map { it.date },
        )
        assertEquals(605L, restoredRecovery.observations!!.single().highWaterMinutes)
        assertEquals(1L, restoredRecovery.contributions!!.single().revision)
        // The independent session cloud facts survive alongside the recovery graph.
        assertEquals(1, restored.sessionDao().getAll().size)
        assertEquals(60, restored.sessionDao().getAll().single().minutes)
        // The restore recomputes derived state from the merged raw data.
        assertFalse(restored.playerProfileDao().get()!!.pendingImportRecompute)
        assertTrue(restored.playerProfileDao().get()!!.totalXp > 0)
    }

    @Test
    fun observationlessGraph_roundTripsAndFirstSteamReadDoesNotReplayHistory() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        assertNull(source.playtimeRecoveryDao().state(ACCOUNT, APP))
        assertTrue(source.playtimeRecoveryDao().validateGraph("c1"))

        val file = exportMapper(source).buildExport()
        val decoded = json.decodeFromString(
            BackupFile.serializer(), json.encodeToString(BackupFile.serializer(), file),
        )
        assertTrue(decoded.recovery!!.observations!!.isEmpty())
        assertEquals(105L, decoded.recovery!!.contributions!!.single().authorizedMinutes)
        val validation = BackupValidator.validate(decoded)
        assertTrue("observation-less exported history must be importable: $validation",
            validation is BackupValidationResult.Valid)

        // The receiving account already syncs other games; this imported game has never been read.
        restored.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT, lastSyncAt = FixedTime.nowMillis()))
        repeat(2) { mergeEngine(restored).merge(decoded, RuleConfig()) }

        val dao = restored.playtimeRecoveryDao()
        assertNull(dao.state(ACCOUNT, APP))
        assertEquals(decoded.recovery, recoveryStore(restored).read(ACCOUNT))
        assertEquals(105L, dao.conservedAllocatedMinutes("c1"))
        assertEquals(105, restored.sessionDao().creditedMinutesByGame().single().minutes)
        assertTrue(restored.sessionDao().getAll().isEmpty())
        val reexported = exportMapper(restored).buildExport()
        assertTrue(BackupValidator.validate(reexported) is BackupValidationResult.Valid)
        assertEquals(decoded.recovery, reexported.recovery)

        val committer = observationCommitter(restored)
        val firstReadAt = iso("2026-07-17T13:00:00Z")
        val firstRead = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 605)),
                observedPlayAt = firstReadAt,
                syncedAt = firstReadAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertFalse("the first live read must not re-credit restored history", firstRead.recordedPlay)
        assertEquals(0, firstRead.playedDeltaByAppId[APP] ?: 0)
        assertEquals(1, dao.contributionsForGame(ACCOUNT, APP).size)
        assertEquals(105L, dao.conservedAllocatedMinutes("c1"))
        assertEquals(605L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(605, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertTrue(restored.sessionDao().getAll().isEmpty())

        restored.playerProfileDao().updateSyncStatus(firstReadAt, null)
        val increasedAt = iso("2026-07-17T13:30:00Z")
        val increase = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 630)),
                observedPlayAt = increasedAt,
                syncedAt = increasedAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertEquals(25, increase.playedDeltaByAppId[APP])
        assertEquals(130L, dao.contributionsForGame(ACCOUNT, APP).sumOf { it.authorizedMinutes })
        dao.contributionsForGame(ACCOUNT, APP).forEach { assertTrue(dao.validateGraph(it.contributionId)) }
        repeat(2) { mergeEngine(restored).merge(decoded, RuleConfig()) }
        assertEquals(130L, dao.contributionsForGame(ACCOUNT, APP).sumOf { it.authorizedMinutes })
        assertEquals(630L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
    }

    @Test
    fun observationlessHistory_withLowerFirstSteamTotalKeepsAValidHistoricalEpoch() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        val file = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(file) is BackupValidationResult.Valid)
        mergeEngine(restored).merge(file, RuleConfig())

        val readAt = iso("2026-07-17T13:00:00Z")
        val result = restored.withTransaction {
            observationCommitter(restored).commit(
                observed = listOf(observed(APP, 50)),
                observedPlayAt = readAt,
                syncedAt = readAt,
                expectedAccount = ACCOUNT,
            )
        }

        assertFalse(result.recordedPlay)
        val dao = restored.playtimeRecoveryDao()
        assertEquals(2L, dao.state(ACCOUNT, APP)!!.baselineEpoch)
        assertEquals(50L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(1L, dao.contribution("c1")!!.baselineEpoch)
        assertEquals(105L, dao.conservedAllocatedMinutes("c1"))
        assertTrue(BackupValidator.validate(exportMapper(restored).buildExport()) is BackupValidationResult.Valid)
        repeat(2) { mergeEngine(restored).merge(file, RuleConfig()) }
        assertEquals(105L, dao.conservedAllocatedMinutes("c1"))
        assertEquals(2L, dao.state(ACCOUNT, APP)!!.baselineEpoch)
        assertTrue(BackupValidator.validate(exportMapper(restored).buildExport()) is BackupValidationResult.Valid)
    }

    @Test
    fun newerSameAccountBaseline_isNotRolledBackByAnOlderRestore() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val file = exportMapper(source).buildExport()

        // The receiving install already has a newer usable baseline for the same account.
        seedBaseline(restored, highWater = 700, date = "2026-07-18")

        mergeEngine(restored).merge(file, RuleConfig())

        val baseline = restored.playtimeRecoveryDao().state(ACCOUNT, APP)!!
        assertEquals(700L, baseline.highWaterMinutes)
        assertEquals("2026-07-18", baseline.lastObservationDate)
    }

    @Test
    fun interruptedImport_rollsRecoveryBackTogether() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val file = exportMapper(source).buildExport()

        // A collection member with no parent collection violates the foreign key *after* the
        // recovery graph has been written inside the same transaction.
        val broken = file.copy(
            collectionMembers = listOf(BackupCollectionMember(collectionId = 999L, appId = APP, orderIndex = 0)),
        )

        val failure = runCatching { mergeEngine(restored).merge(broken, RuleConfig()) }
        assertTrue("expected the FK violation to propagate", failure.isFailure)

        assertTrue(restored.playtimeRecoveryDao().statesForAccount(ACCOUNT).isEmpty())
        assertTrue(restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).isEmpty())
        assertTrue(restored.playtimeRecoveryDao().activeAllocations("c1").isEmpty())
        assertEquals(0, restored.sessionDao().getAll().size)
    }

    @Test
    fun timedShareAndLegacyRemainder_restoreLinkedNotDoubleCounted() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        val sessionId = source.sessionDao().insert(
            session(APP, minutes = 40, startAt = "2026-07-15T10:00:00Z", endAt = "2026-07-15T11:00:00Z"),
        )
        seedContribution(
            source,
            timed = listOf(
                TimedContributionPlacement(
                    placementId = "c1:1:t:ev:2026-07-15:$sessionId",
                    contributionId = "c1",
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1,
                    sessionId = sessionId,
                    minutes = 35,
                    creditedDate = "2026-07-15",
                    zone = "UTC",
                    evidenceIdentity = "ev",
                    evidenceQuality = "LOCAL",
                    createdAt = 0,
                ),
            ),
        )
        seedBaseline(source, highWater = 605, date = "2026-07-17")

        val file = exportMapper(source).buildExport()
        val exportedShare = file.recovery!!.timedPlacements!!.single()
        assertEquals("2026-07-15T10:00:00Z", exportedShare.sessionStartAt)
        assertEquals("2026-07-15T11:00:00Z", exportedShare.sessionEndAt)

        mergeEngine(restored).merge(file, RuleConfig())

        // The 40-minute session (35 funded + 5 legacy) is one row; the funded 35 is re-linked to it.
        val restoredSession = restored.sessionDao().getAll().single()
        assertEquals(40, restoredSession.minutes)
        val share = restored.playtimeRecoveryDao().activeTimedSharesForSession(restoredSession.id).single()
        assertEquals(35L, share.minutes)
        // Canonical credited minutes = session minutes + dated allocations = 40 + 70 = 110.
        // A double count would read 140 (70 allocations plus the 70-minute share counted again).
        val allocationMinutes = restored.playtimeRecoveryDao().sumActiveDatedMinutes(ACCOUNT, APP)
        assertEquals(110L, restoredSession.minutes.toLong() + allocationMinutes)
        assertEquals(105L, restored.playtimeRecoveryDao().conservedAllocatedMinutes("c1"))
    }

    @Test
    fun detachedTimedShare_roundTripsWithoutInventingASession() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(
            source,
            timed = listOf(
                TimedContributionPlacement(
                    placementId = "c1:1:t:detached:2026-07-15:-",
                    contributionId = "c1",
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1,
                    sessionId = null,
                    minutes = 35,
                    creditedDate = "2026-07-15",
                    zone = "UTC",
                    evidenceIdentity = "detached-evidence",
                    evidenceQuality = "LOCAL",
                    createdAt = 0,
                ),
            ),
        )
        seedBaseline(source, highWater = 605, date = "2026-07-17")

        val file = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(file) is BackupValidationResult.Valid)
        assertNull(file.recovery!!.timedPlacements!!.single().sessionStartAt)
        assertNull(file.recovery!!.timedPlacements!!.single().sessionEndAt)

        mergeEngine(restored).merge(file, RuleConfig())

        val restoredShare = recoveryStore(restored).read(ACCOUNT).timedPlacements!!.single()
        assertNull(restoredShare.sessionStartAt)
        assertNull(restoredShare.sessionEndAt)
        assertEquals(105L, restored.playtimeRecoveryDao().conservedAllocatedMinutes("c1"))
        assertTrue(restored.sessionDao().getAll().isEmpty())

        val secondExport = exportMapper(restored).buildExport()
        assertTrue(BackupValidator.validate(secondExport) is BackupValidationResult.Valid)
        assertNull(secondExport.recovery!!.timedPlacements!!.single().sessionStartAt)
        assertNull(secondExport.recovery!!.timedPlacements!!.single().sessionEndAt)
    }

    @Test
    fun foreignBackupBaseline_remainsInactiveForConfiguredAccount() = runBlocking {
        val foreignAccount = "76561198000000001"
        val file = BackupFile(
            formatVersion = 3,
            exportedAt = "2026-07-17T12:00:00Z",
            identity = BackupIdentity(steamId64 = foreignAccount),
            ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 0, 5, 10, 20, 40, 80),
            games = listOf(BackupGame(appId = APP, name = "Foreign game", isGoal = false, backfillMinutes = 0)),
            achievements = emptyList(),
            sessions = emptyList(),
            dailyProgress = emptyList(),
            hltbData = emptyList(),
            librarySortPrefs = BackupLibrarySortPrefs(focus = "NAME", library = "PLAYTIME"),
            playerProfile = BackupPlayerProfile(0, 1, 0, 0, false),
            computed = BackupComputed(emptyList(), emptyList()),
            recovery = BackupRecovery(
                observations = listOf(
                    BackupRecoveryObservation(
                        account = foreignAccount,
                        appId = APP,
                        baselineEpoch = 1,
                        highWaterMinutes = 605,
                        lastObservationAt = "2026-07-17T12:00:00Z",
                        lastObservationDate = "2026-07-17",
                        lastObservationZone = "UTC",
                        clockState = "VALID",
                    ),
                ),
                contributions = listOf(
                    BackupContribution(
                        contributionId = "foreign-contribution",
                        account = foreignAccount,
                        appId = APP,
                        baselineEpoch = 1,
                        fromMinutes = 500,
                        toMinutes = 605,
                        windowStartAt = "2026-07-13T12:00:00Z",
                        windowEndAt = "2026-07-17T12:00:00Z",
                        authorizedMinutes = 105,
                        revision = 1,
                        provenance = "RETROACTIVE_PLAY",
                        zone = "UTC",
                        observedZone = "UTC",
                    ),
                ),
                timedPlacements = emptyList(),
                unknownAllocations = listOf(27L, 26L, 26L, 26L).mapIndexed { index, minutes ->
                    BackupUnknownAllocation(
                        placementId = "foreign-contribution:p$index",
                        contributionId = "foreign-contribution",
                        account = foreignAccount,
                        appId = APP,
                        revision = 1,
                        date = listOf("2026-07-14", "2026-07-15", "2026-07-16", "2026-07-17")[index],
                        minutes = minutes,
                        method = "MULTI_DAY_ESTIMATE",
                        zone = "UTC",
                        windowStartAt = "2026-07-13T12:00:00Z",
                        windowEndAt = "2026-07-17T12:00:00Z",
                    )
                },
                recipes = emptyList(),
                replacements = emptyList(),
            ),
        )
        assertTrue(BackupValidator.validate(file) is BackupValidationResult.Valid)

        val summary = mergeEngine(restored).merge(file, RuleConfig())

        assertTrue(summary.warnings.any { it.detail.contains("foreign recovery baseline") && it.detail.contains("kept inactive") })
        assertNull(restored.playtimeRecoveryDao().state(foreignAccount, APP))
        assertNull(restored.playtimeRecoveryDao().state(ACCOUNT, APP))
        assertEquals(105L, restored.playtimeRecoveryDao().conservedAllocatedMinutes("foreign-contribution"))
        assertEquals(foreignAccount, restored.playtimeRecoveryDao().contribution("foreign-contribution")!!.account)
        assertEquals(ACCOUNT, restored.playerProfileDao().get()!!.steamId)
        assertTrue(restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).isEmpty())
        assertTrue(restored.sessionDao().getAll().isEmpty())
        assertTrue(restored.sessionDao().creditedMinutesByGame().isEmpty())

        // The first local Steam observation cannot diff against the foreign graph or turn the
        // imported lifetime total into new local recovery credit; it establishes account A's own
        // detector boundary without fabricating session or recency facts.
        val committer = observationCommitter(restored)
        val localBaselineAt = iso("2026-07-17T13:00:00Z")
        val firstLocalRead = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 605)),
                observedPlayAt = localBaselineAt,
                syncedAt = localBaselineAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertFalse(firstLocalRead.recordedPlay)
        assertEquals(0, firstLocalRead.playedDeltaByAppId[APP] ?: 0)
        assertEquals(0, firstLocalRead.recoveredContributions)
        assertEquals(605L, restored.playtimeRecoveryDao().state(ACCOUNT, APP)!!.highWaterMinutes)
        assertNull(restored.playtimeRecoveryDao().state(foreignAccount, APP))
        assertTrue(restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).isEmpty())
        assertTrue(restored.sessionDao().getAll().isEmpty())
        val skeleton = restored.gameDao().getById(APP)!!
        assertEquals(605, skeleton.lastPlaytime)
        assertNull(skeleton.firstSeenAt)
        assertNull(skeleton.lastPlayedAt)
        assertNull(skeleton.returnedToPlayAt)

        restored.playerProfileDao().updateSyncStatus(localBaselineAt, null)
        val localIncreaseAt = iso("2026-07-17T13:30:00Z")
        val localIncrease = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 625)),
                observedPlayAt = localIncreaseAt,
                syncedAt = localIncreaseAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertTrue(localIncrease.recordedPlay)
        assertEquals(20, localIncrease.playedDeltaByAppId[APP])
        assertEquals(20L, restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).single().authorizedMinutes)
        assertEquals(105L, restored.playtimeRecoveryDao().conservedAllocatedMinutes("foreign-contribution"))
        assertEquals(foreignAccount, restored.playtimeRecoveryDao().contribution("foreign-contribution")!!.account)
        assertTrue(restored.playtimeRecoveryDao().validateGraph("foreign-contribution"))
        assertEquals(625L, restored.playtimeRecoveryDao().state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(625, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertEquals(20, restored.sessionDao().getAll().sumOf { it.minutes })
    }

    @Test
    fun olderBackupAfterUpgrade_cannotResurrectRetiredSyntheticSession() = runBlocking {
        // The receiving install already retired the synthetic session via a replacement journal
        // whose portable tombstone names its natural key.
        seedLocalRecoveryWithSessionTombstone(restored)
        // The older (pre-upgrade) backup still carries the full synthetic session.
        val olderFile = olderFileWithSyntheticSession()

        mergeEngine(restored).merge(olderFile, RuleConfig())

        assertTrue(
            "a retired synthetic must not be recreated next to its upgraded placement",
            restored.sessionDao().getAll().none { it.startAt == SYNTH_START_MILLIS },
        )
        // Local funded recovery is retained, not erased, by the legacy-style import.
        assertFalse(restored.playtimeRecoveryDao().statesForAccount(ACCOUNT).isEmpty())
        assertFalse(restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).isEmpty())
    }

    @Test
    fun partialOverlap_mergesToTheExactUnionOnRoundTrip() = runBlocking {
        // restored already funds (535..605]; the imported file funds (500..570].
        restored.gameDao().upsert(game(APP, "Game"))
        seedContribution(restored, from = 535, to = 605, contributionId = "cI")
        seedBaseline(restored, highWater = 605, date = "2026-07-17")
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source, from = 500, to = 570, contributionId = "cL")
        seedBaseline(source, highWater = 570, date = "2026-07-16")

        val file = exportMapper(source).buildExport()
        mergeEngine(restored).merge(file, RuleConfig())

        val contributions = restored.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP)
        assertEquals(2, contributions.size)
        assertEquals(105L, contributions.sumOf { it.authorizedMinutes })
        assertEquals(
            listOf(500L, 605L),
            listOf(
                contributions.minOf { it.fromMinutes },
                contributions.maxOf { it.toMinutes },
            ),
        )
        // The newer local baseline (605 at 07-17) survives the import.
        assertEquals(605L, restored.playtimeRecoveryDao().state(ACCOUNT, APP)!!.highWaterMinutes)
    }

    @Test
    fun importedBaseline_setsTheDetectorPairSoNothingIsReCredited() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val file = exportMapper(source).buildExport()

        mergeEngine(restored).merge(file, RuleConfig())

        // A restore puts Game.lastPlaytime in step with the authoritative recovery high-water, so
        // a future Steam read at 605 diffs to zero instead of re-crediting the imported quantity.
        assertEquals(605, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertEquals(605L, restored.playtimeRecoveryDao().state(ACCOUNT, APP)!!.highWaterMinutes)
    }

    @Test
    fun differentlyPartitionedOverlappingRoomMergeKeepsUnionAndIgnoresAnOlderReplay() = runBlocking {
        restored.gameDao().upsert(game(APP, "Game").copy(playtimeForever = 605, lastPlaytime = 605))
        restored.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        seedBaseline(restored, highWater = 605, date = "2026-07-17")
        seedContribution(
            restored,
            from = 500L,
            to = 540L,
            contributionId = "local-left",
            zone = "UTC",
            provenance = "RETROACTIVE_PLAY",
        )
        seedContribution(
            restored,
            from = 540L,
            to = 605L,
            contributionId = "local-right",
            zone = "UTC",
            provenance = "RETROACTIVE_PLAY",
        )

        source.gameDao().upsert(game(APP, "Game").copy(playtimeForever = 630, lastPlaytime = 630))
        source.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        seedBaseline(source, highWater = 630, date = "2026-07-18")
        seedContribution(
            source,
            from = 500L,
            to = 530L,
            contributionId = "file-left",
            zone = "Asia/Tokyo",
            observedZone = "Europe/Paris",
            provenance = "SYNC",
        )
        seedContribution(
            source,
            from = 530L,
            to = 630L,
            contributionId = "file-right",
            zone = "Pacific/Auckland",
            observedZone = "America/Los_Angeles",
            provenance = "SYNC",
        )
        val olderBackup = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(olderBackup) is BackupValidationResult.Valid)

        val summary = mergeEngine(restored).merge(olderBackup, RuleConfig())
        assertTrue(
            "equal-precedence overlapping estimates are surfaced while deterministic local quantity wins",
            summary.conflicts.isNotEmpty(),
        )
        val dao = restored.playtimeRecoveryDao()
        val merged = dao.contributionsForGame(ACCOUNT, APP).sortedBy { it.fromMinutes }
        assertEquals("two retained local partitions and one uncovered imported tail", 3, merged.size)
        assertEquals(listOf(500L, 540L, 605L), merged.map { it.fromMinutes })
        assertEquals(listOf(540L, 605L, 630L), merged.map { it.toMinutes })
        assertEquals(130L, merged.sumOf { it.authorizedMinutes })
        merged.forEach { contribution ->
            assertTrue(dao.validateGraph(contribution.contributionId))
            assertEquals(contribution.authorizedMinutes, dao.conservedAllocatedMinutes(contribution.contributionId))
        }
        val importedTail = merged.single { it.fromMinutes == 605L }
        assertEquals("SYNC", importedTail.provenance)
        assertEquals("Pacific/Auckland", importedTail.zone)
        assertEquals("America/Los_Angeles", importedTail.observedZone)
        assertEquals(630L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(630, restored.gameDao().getById(APP)!!.lastPlaytime)
        val afterFirstMerge = recoveryStore(restored).read(ACCOUNT)
        val sessionsAfterFirstMerge = restored.sessionDao().getAll()
        val dailyAfterFirstMerge = restored.dailyProgressDao().getAllOrdered()
        val reexported = exportMapper(restored).buildExport()
        assertTrue(BackupValidator.validate(reexported) is BackupValidationResult.Valid)
        assertEquals(130L, reexported.recovery!!.contributions!!.sumOf { it.authorizedMinutes })

        // Make the incoming file older than the receiving detector, then replay it. Neither its
        // old baseline nor its differently partitioned graph may add quantity or rewrite rows.
        seedBaseline(restored, highWater = 700, date = "2026-07-19")
        restored.gameDao().upsert(restored.gameDao().getById(APP)!!.copy(
            playtimeForever = 700,
            lastPlaytime = 700,
        ))
        val beforeReplay = recoveryStore(restored).read(ACCOUNT)
        val sessionsBeforeReplay = restored.sessionDao().getAll()
        val dailyBeforeReplay = restored.dailyProgressDao().getAllOrdered()
        mergeEngine(restored).merge(olderBackup, RuleConfig())
        assertEquals(beforeReplay, recoveryStore(restored).read(ACCOUNT))
        assertEquals(sessionsBeforeReplay, restored.sessionDao().getAll())
        assertEquals(dailyBeforeReplay, restored.dailyProgressDao().getAllOrdered())
        assertEquals(700L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(700, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertEquals(130L, dao.contributionsForGame(ACCOUNT, APP).sumOf { it.authorizedMinutes })
        assertEquals(sessionsAfterFirstMerge, sessionsBeforeReplay)
        assertEquals(dailyAfterFirstMerge, dailyBeforeReplay)
    }

    @Test
    fun olderCloudPlacementCannotResurrectATombstoneOrLeaveTheExportInvalid() = runBlocking {
        val contributionId = "c-placement-alias"
        val from = 500L
        val to = 605L
        val start = iso("2026-07-13T12:00:00Z")
        val end = iso("2026-07-17T12:00:00Z")

        restored.gameDao().upsert(game(APP, "Game").copy(playtimeForever = 605, lastPlaytime = 605))
        restored.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        seedBaseline(restored, highWater = 605, date = "2026-07-17")
        val currentContribution = recoveryContribution(
            id = contributionId,
            from = from,
            to = to,
            revision = 2L,
            windowStartAt = start,
            windowEndAt = end,
        )
        restored.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = currentContribution,
            timed = emptyList(),
            allocations = listOf(
                allocation("2026-07-16", 105L, contributionId).copy(
                    revision = 2L,
                    placementId = "current-estimate",
                ),
            ),
        )
        restored.playtimeRecoveryDao().upsertJournal(
            PlaytimeRecoveryJournal(
                operationId = "replace-old-cloud-placement",
                contributionId = contributionId,
                account = ACCOUNT,
                appId = APP,
                priorRevision = 1L,
                currentRevision = 2L,
                affectedDatesCsv = "2026-07-15",
                replacedPlacementIdsCsv = "retired-cloud-placement",
                replacedRecipeJson = null,
                payloadJson = null,
                derivedStatus = RecoveryJournalStatus.FINALIZED,
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )

        source.gameDao().upsert(game(APP, "Game").copy(playtimeForever = 605, lastPlaytime = 605))
        source.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val olderCloudContribution = recoveryContribution(
            id = contributionId,
            from = from,
            to = to,
            revision = 1L,
            windowStartAt = start,
            windowEndAt = end,
            zone = "UTC",
            observedZone = "Europe/Paris",
        )
        source.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = olderCloudContribution,
            timed = listOf(
                TimedContributionPlacement(
                    placementId = "retired-cloud-placement",
                    contributionId = contributionId,
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1L,
                    sessionId = null,
                    minutes = 105L,
                    creditedDate = "2026-07-15",
                    zone = "Pacific/Auckland",
                    evidenceIdentity = "cloud:older-backup",
                    evidenceQuality = "CLOUD",
                    goalAtCredit = true,
                    createdAt = 0L,
                ),
            ),
            allocations = emptyList(),
        )
        val olderBackup = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(olderBackup) is BackupValidationResult.Valid)

        mergeEngine(restored).merge(olderBackup, RuleConfig())

        val dao = restored.playtimeRecoveryDao()
        val mergedContribution = dao.contribution(contributionId)!!
        assertEquals("the active local replacement revision stays authoritative", 2L, mergedContribution.revision)
        assertEquals(105L, dao.conservedAllocatedMinutes(contributionId))
        assertTrue(dao.validateGraph(contributionId))
        assertTrue(dao.activeTimedPlacements(contributionId).isEmpty())
        val alias = dao.activeAllocations(contributionId).single()
        assertEquals(105L, alias.minutes)
        assertEquals("current-estimate", alias.placementId)
        assertEquals("2026-07-16", alias.date)
        assertEquals("UTC", alias.zone)
        assertEquals(2L, dao.journalsForContribution(contributionId).single().currentRevision)
        assertTrue(
            "selected older evidence must not leave its carried replacement newer than the contribution",
            dao.journalsForContribution(contributionId).single().currentRevision <= mergedContribution.revision,
        )
        val exportedAfterAlias = exportMapper(restored).buildExport()
        assertTrue(
            "the complete merged state must remain a valid v3 export",
            BackupValidator.validate(exportedAfterAlias) is BackupValidationResult.Valid,
        )
        assertFalse(exportedAfterAlias.recovery!!.timedPlacements!!.any {
            it.placementId == "retired-cloud-placement"
        })
        assertTrue(exportedAfterAlias.recovery!!.replacements!!.any {
            it.replacedPlacementIdsCsv.orEmpty().contains("retired-cloud-placement")
        })

        val recoveryBeforeReplay = recoveryStore(restored).read(ACCOUNT)
        val replaySummary = mergeEngine(restored).merge(olderBackup, RuleConfig())
        assertTrue(replaySummary.conflicts.isEmpty())
        assertEquals(recoveryBeforeReplay, recoveryStore(restored).read(ACCOUNT))
        assertEquals(105L, dao.conservedAllocatedMinutes(contributionId))
        assertTrue(dao.validateGraph(contributionId))
    }

    @Test
    fun v3RoomRoundTripPreservesLinkedDetachedDatedPendingAndMaterializedRecipeGraphs() = runBlocking {
        source.gameDao().upsert(game(APP, "Graph game").copy(playtimeForever = 625, lastPlaytime = 625))
        source.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        seedBaseline(source, highWater = 625, date = "2026-07-17")
        val windowStart = iso("2026-07-13T12:00:00Z")
        val windowEnd = iso("2026-07-17T12:00:00Z")

        val linkedSessionId = source.sessionDao().insert(
            session(APP, minutes = 20, startAt = "2026-07-14T10:00:00Z", endAt = "2026-07-14T11:00:00Z"),
        )
        val linkedContribution = recoveryContribution(
            id = "c-linked",
            from = 500L,
            to = 535L,
            windowStartAt = windowStart,
            windowEndAt = windowEnd,
            zone = "Europe/Paris",
            observedZone = "America/Los_Angeles",
        )
        source.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = linkedContribution,
            timed = listOf(
                TimedContributionPlacement(
                    placementId = "c-linked:1:linked",
                    contributionId = linkedContribution.contributionId,
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1L,
                    sessionId = linkedSessionId,
                    minutes = 10L,
                    creditedDate = "2026-07-14",
                    zone = "Europe/Paris",
                    evidenceIdentity = "local|linked",
                    evidenceQuality = "LOCAL",
                    goalAtCredit = true,
                    createdAt = 1L,
                ),
                TimedContributionPlacement(
                    placementId = "c-linked:1:detached",
                    contributionId = linkedContribution.contributionId,
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1L,
                    sessionId = null,
                    minutes = 5L,
                    creditedDate = "2026-07-15",
                    zone = "Europe/Paris",
                    evidenceIdentity = "cloud|detached",
                    evidenceQuality = "CLOUD",
                    hiddenAtCredit = true,
                    createdAt = 2L,
                ),
            ),
            allocations = listOf(
                allocation("2026-07-16", 20L, linkedContribution.contributionId, "Europe/Paris")
                    .copy(goalAtCredit = true),
            ),
        )

        val recipeContribution = recoveryContribution(
            id = "c-recipe-prefix",
            from = 535L,
            to = 605L,
            windowStartAt = windowStart,
            windowEndAt = windowEnd,
            zone = "Pacific/Auckland",
            observedZone = "Europe/Paris",
        )
        val recipe = UnknownTimeAllocationRecipe(
            contributionId = recipeContribution.contributionId,
            account = ACCOUNT,
            appId = APP,
            revision = 1L,
            method = "MULTI_DAY_ESTIMATE",
            quotient = 17L,
            remainderCount = 2L,
            dateStart = "2026-07-14",
            dateEnd = "2026-07-17",
            eligibleCount = 4,
            zone = "Pacific/Auckland",
            windowStartAt = windowStart,
            windowEndAt = windowEnd,
            materializedMinutes = 18L,
            materializedThroughDate = "2026-07-14",
            goalAtCredit = true,
            updatedAt = 3L,
        )
        source.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = recipeContribution,
            timed = emptyList(),
            allocations = listOf(
                allocation("2026-07-14", 18L, recipeContribution.contributionId, "Pacific/Auckland")
                    .copy(goalAtCredit = true),
            ),
            recipe = recipe,
        )

        val pendingEnd = iso("2026-07-17T12:00:00Z")
        val pendingContribution = recoveryContribution(
            id = "c-pending",
            from = 605L,
            to = 625L,
            windowStartAt = null,
            windowEndAt = pendingEnd,
            zone = null,
            observedZone = null,
        )
        source.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = pendingContribution,
            timed = emptyList(),
            allocations = listOf(
                UnknownTimeAllocation(
                    placementId = "c-pending:1:pending",
                    contributionId = pendingContribution.contributionId,
                    account = ACCOUNT,
                    appId = APP,
                    revision = 1L,
                    date = null,
                    minutes = 20L,
                    method = "PENDING_DATE_UNKNOWN",
                    zone = null,
                    windowStartAt = null,
                    windowEndAt = pendingEnd,
                    pendingDate = true,
                    createdAt = 4L,
                ),
            ),
        )
        listOf("c-linked", "c-recipe-prefix", "c-pending").forEach { id ->
            assertTrue(source.playtimeRecoveryDao().validateGraph(id))
        }

        val file = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(file) is BackupValidationResult.Valid)
        assertEquals(3, file.recovery!!.contributions!!.size)
        assertEquals(2, file.recovery!!.timedPlacements!!.size)
        assertEquals(1, file.recovery!!.timedPlacements!!.count { it.sessionStartAt != null })
        assertEquals(1, file.recovery!!.timedPlacements!!.count { it.sessionStartAt == null })
        assertEquals(18L, file.recovery!!.recipes!!.single().materializedMinutes)
        assertTrue(file.recovery!!.unknownAllocations!!.any { it.date == null && it.pendingDate })

        val firstMerge = mergeEngine(restored).merge(file, RuleConfig())
        assertTrue(firstMerge.conflicts.isEmpty())
        val dao = restored.playtimeRecoveryDao()
        val contributions = dao.contributionsForGame(ACCOUNT, APP).sortedBy { it.fromMinutes }
        assertEquals(3, contributions.size)
        assertEquals(125L, contributions.sumOf { it.authorizedMinutes })
        contributions.forEach { contribution ->
            assertTrue(dao.validateGraph(contribution.contributionId))
            assertEquals(contribution.authorizedMinutes, dao.conservedAllocatedMinutes(contribution.contributionId))
        }
        val restoredSession = restored.sessionDao().getAll().single()
        assertEquals(20, restoredSession.minutes)
        val linkedShares = dao.activeTimedPlacements("c-linked")
        assertEquals(2, linkedShares.size)
        assertTrue(linkedShares.single { it.placementId == "c-linked:1:linked" }.sessionId == restoredSession.id)
        assertNull(linkedShares.single { it.placementId == "c-linked:1:detached" }.sessionId)
        assertEquals("Europe/Paris", dao.contribution("c-linked")!!.zone)
        assertEquals("America/Los_Angeles", dao.contribution("c-linked")!!.observedZone)
        assertEquals(20L, dao.activeAllocations("c-linked").single().minutes)
        val restoredRecipe = dao.recipe("c-recipe-prefix")!!
        assertEquals("Pacific/Auckland", restoredRecipe.zone)
        assertEquals(18L, restoredRecipe.materializedMinutes)
        assertEquals("2026-07-14", restoredRecipe.materializedThroughDate)
        assertEquals(18L, dao.activeAllocations("c-recipe-prefix").single().minutes)
        val restoredPending = dao.activeAllocations("c-pending").single()
        assertNull(restoredPending.date)
        assertTrue(restoredPending.pendingDate)
        assertNull(restoredPending.zone)
        // The linked row's unfunded remainder (20 - 10) remains visible exactly once.
        assertEquals(135, restored.sessionDao().creditedMinutesByGame().single().minutes)

        val recoveryAfterFirst = recoveryStore(restored).read(ACCOUNT)
        val sessionsAfterFirst = restored.sessionDao().getAll()
        val dailyAfterFirst = restored.dailyProgressDao().getAllOrdered()
        val reexported = exportMapper(restored).buildExport().recovery!!
        assertEquals(
            file.recovery!!.contributions!!.sortedBy { it.contributionId },
            reexported.contributions!!.sortedBy { it.contributionId },
        )
        assertEquals(file.recovery!!.timedPlacements!!.sortedBy { it.placementId },
            reexported.timedPlacements!!.sortedBy { it.placementId })
        assertEquals(file.recovery!!.unknownAllocations!!.sortedBy { it.placementId },
            reexported.unknownAllocations!!.sortedBy { it.placementId })
        assertEquals(file.recovery!!.recipes, reexported.recipes)

        mergeEngine(restored).merge(file, RuleConfig())

        assertEquals(recoveryAfterFirst, recoveryStore(restored).read(ACCOUNT))
        assertEquals(sessionsAfterFirst, restored.sessionDao().getAll())
        assertEquals(dailyAfterFirst, restored.dailyProgressDao().getAllOrdered())
        assertEquals(135, restored.sessionDao().creditedMinutesByGame().single().minutes)
    }

    @Test
    fun freshInstallRestore_firstHigherSteamReadCreditsOnlyTheNewRangeThroughReplay() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val backup = json.decodeFromString(
            BackupFile.serializer(),
            json.encodeToString(BackupFile.serializer(), exportMapper(source).buildExport()),
        )
        assertTrue(BackupValidator.validate(backup) is BackupValidationResult.Valid)
        mergeEngine(restored).merge(backup, RuleConfig())

        val dao = restored.playtimeRecoveryDao()
        assertEquals(0L, restored.playerProfileDao().get()!!.lastSyncAt)
        assertEquals(605L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(605, restored.gameDao().getById(APP)!!.lastPlaytime)
        val restoredBoundary = dao.state(ACCOUNT, APP)!!.lastObservationAt
        val firstReadAt = iso("2026-07-17T13:00:00Z")
        // Mix trusted restored state with both an imported skeleton and a newly discovered game.
        restored.gameDao().upsert(game(APP + 1L, "Unobserved"))
        val polls = listOf(observed(APP, 630), observed(APP + 1L, 900), observed(APP + 2L, 800))
        val firstRead = restored.withTransaction {
            observationCommitter(restored).commit(polls, firstReadAt, firstReadAt, expectedAccount = ACCOUNT)
        }

        assertEquals(mapOf(APP to 25), firstRead.playedDeltaByAppId)
        val newRange = dao.contributionsForGame(ACCOUNT, APP).single { it.fromMinutes == 605L }
        assertEquals(630L, newRange.toMinutes)
        assertEquals(25L, newRange.authorizedMinutes)
        assertEquals(restoredBoundary, newRange.windowStartAt)
        assertEquals(firstReadAt, newRange.windowEndAt)
        assertEquals(25L, dao.activeAllocations(newRange.contributionId).sumOf { it.minutes })
        assertTrue(restored.sessionDao().getAll().isEmpty())
        assertEquals(130, restored.sessionDao().creditedMinutesByGame().single().minutes)
        assertTrue(dao.contributionsForGame(ACCOUNT, APP + 1L).isEmpty())
        assertTrue(dao.contributionsForGame(ACCOUNT, APP + 2L).isEmpty())

        val recoveryAfterRead = recoveryStore(restored).read(ACCOUNT)
        val dailyAfterRead = restored.dailyProgressDao().getAllOrdered()
        repeat(2) {
            // Recreate the committer while the profile still has no account-wide sync timestamp.
            val replay = restored.withTransaction {
                observationCommitter(restored).commit(polls, firstReadAt, firstReadAt, expectedAccount = ACCOUNT)
            }
            assertFalse(replay.recordedPlay)
            mergeEngine(restored).merge(backup, RuleConfig())
            assertEquals(recoveryAfterRead, recoveryStore(restored).read(ACCOUNT))
            assertEquals(dailyAfterRead, restored.dailyProgressDao().getAllOrdered())
            assertEquals(130, restored.sessionDao().creditedMinutesByGame().single().minutes)
            assertEquals(630L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
            assertEquals(630, restored.gameDao().getById(APP)!!.lastPlaytime)
            dao.contributionsForGame(ACCOUNT, APP).forEach {
                assertTrue(dao.validateGraph(it.contributionId))
                assertEquals(it.authorizedMinutes, dao.conservedAllocatedMinutes(it.contributionId))
            }
            assertTrue(BackupValidator.validate(exportMapper(restored).buildExport()) is BackupValidationResult.Valid)
        }
    }

    @Test
    fun restoredPositiveEpoch_unchangedThenIncreasingSteamReadAndRepeatedImportStayConserved() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        seedContribution(source)
        seedBaseline(source, highWater = 605, date = "2026-07-17")
        val backup = exportMapper(source).buildExport()

        // A pre-existing successful local poll supplies the ordinary diff boundary. Restore must
        // adopt the recovery high-water into Game.lastPlaytime before the next Steam read.
        restored.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT, lastSyncAt = FixedTime.nowMillis()))
        mergeEngine(restored).merge(backup, RuleConfig())

        val dao = restored.playtimeRecoveryDao()
        val restoredBaseline = dao.state(ACCOUNT, APP)!!
        assertEquals(1L, restoredBaseline.baselineEpoch)
        assertEquals(605L, restoredBaseline.highWaterMinutes)
        assertEquals(605, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertEquals(105L, dao.conservedAllocatedMinutes("c1"))
        assertTrue(dao.validateGraph("c1"))

        val committer = observationCommitter(restored)
        val unchangedAt = iso("2026-07-17T13:00:00Z")
        val unchanged = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 605)),
                observedPlayAt = unchangedAt,
                syncedAt = unchangedAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertFalse(unchanged.recordedPlay)
        assertEquals(0, unchanged.playedDeltaByAppId[APP] ?: 0)
        assertEquals(0, unchanged.recoveredContributions)
        assertEquals(1, dao.contributionsForGame(ACCOUNT, APP).size)
        assertEquals(605L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(605, restored.gameDao().getById(APP)!!.lastPlaytime)
        assertTrue(restored.sessionDao().getAll().isEmpty())

        // The worker records the successful observation boundary after the raw commit. A later
        // authoritative increase must be measured from the restored high-water, not from zero.
        restored.playerProfileDao().updateSyncStatus(unchangedAt, null)
        val increasedAt = iso("2026-07-17T13:30:00Z")
        val increased = restored.withTransaction {
            committer.commit(
                observed = listOf(observed(APP, 630)),
                observedPlayAt = increasedAt,
                syncedAt = increasedAt,
                expectedAccount = ACCOUNT,
            )
        }
        assertTrue(increased.recordedPlay)
        assertEquals(25, increased.playedDeltaByAppId[APP])
        assertEquals(1, increased.recoveredContributions)

        val afterIncrease = dao.contributionsForGame(ACCOUNT, APP)
        assertEquals(2, afterIncrease.size)
        assertEquals(130L, afterIncrease.sumOf { it.authorizedMinutes })
        afterIncrease.forEach { contribution ->
            assertTrue(dao.validateGraph(contribution.contributionId))
            assertEquals(contribution.authorizedMinutes, dao.conservedAllocatedMinutes(contribution.contributionId))
        }
        assertEquals(130L, afterIncrease.sumOf { dao.conservedAllocatedMinutes(it.contributionId) })
        assertEquals(630L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
        assertEquals(630, restored.gameDao().getById(APP)!!.lastPlaytime)
        val sessionsAfterIncrease = restored.sessionDao().getAll()

        // Replaying the older, valid backup must neither re-fund its original range nor roll the
        // detector pair back over the newer local observation.
        repeat(2) {
            mergeEngine(restored).merge(backup, RuleConfig())
            val current = dao.contributionsForGame(ACCOUNT, APP)
            assertEquals(2, current.size)
            assertEquals(130L, current.sumOf { it.authorizedMinutes })
            assertEquals(130L, current.sumOf { dao.conservedAllocatedMinutes(it.contributionId) })
            assertEquals(630L, dao.state(ACCOUNT, APP)!!.highWaterMinutes)
            assertEquals(630, restored.gameDao().getById(APP)!!.lastPlaytime)
            assertEquals(sessionsAfterIncrease, restored.sessionDao().getAll())
        }
    }

    @Test
    fun legacyV1AndV2Restore_firstSteamReadBaselinesWithoutLifetimeCredit() = runBlocking {
        for ((version, database) in listOf(1 to source, 2 to restored)) {
            val backup = legacyBackup(version)
            assertTrue(BackupValidator.validate(backup) is BackupValidationResult.Valid)
            mergeEngine(database).merge(backup, RuleConfig())
            val legacySession = database.sessionDao().getAll().single()

            val committer = observationCommitter(database)
            val firstReadAt = iso("2026-07-17T13:00:00Z")
            val firstRead = database.withTransaction {
                committer.commit(
                    observed = listOf(observed(APP, 605)),
                    observedPlayAt = firstReadAt,
                    syncedAt = firstReadAt,
                    expectedAccount = ACCOUNT,
                )
            }
            assertFalse("legacy history must not become a new lifetime delta", firstRead.recordedPlay)
            assertEquals(0, firstRead.playedDeltaByAppId[APP] ?: 0)
            assertTrue(database.playtimeRecoveryDao().contributionsForGame(ACCOUNT, APP).isEmpty())
            assertEquals(605, database.gameDao().getById(APP)!!.lastPlaytime)
            assertEquals(legacySession, database.sessionDao().findByNaturalKey(APP, legacySession.startAt, legacySession.endAt))
            assertEquals(1, database.sessionDao().getAll().count { it.id == legacySession.id })

            database.playerProfileDao().updateSyncStatus(firstReadAt, null)
            val increaseAt = iso("2026-07-17T13:30:00Z")
            val increase = database.withTransaction {
                committer.commit(
                    observed = listOf(observed(APP, 625)),
                    observedPlayAt = increaseAt,
                    syncedAt = increaseAt,
                    expectedAccount = ACCOUNT,
                )
            }
            assertTrue("only play newer than the legacy baseline is eligible", increase.recordedPlay)
            assertEquals(20, increase.playedDeltaByAppId[APP])
            assertEquals(20L, database.playtimeRecoveryDao()
                .contributionsForGame(ACCOUNT, APP).sumOf { it.authorizedMinutes })
            assertEquals(625L, database.playtimeRecoveryDao().state(ACCOUNT, APP)!!.highWaterMinutes)
            assertEquals(625, database.gameDao().getById(APP)!!.lastPlaytime)
            assertEquals(1, database.sessionDao().getAll().count { it.id == legacySession.id })
        }
    }

    @Test
    fun tenYearCompactRecipe_exportsAndRestoresLosslessly() = runBlocking {
        source.gameDao().upsert(game(APP, "Game"))
        val width = 1_000_000L
        val eligibleCount = 3_652
        val quotient = width / eligibleCount
        val remainder = width % eligibleCount
        source.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = PlaytimeContribution(
                contributionId = "c-recipe",
                account = ACCOUNT,
                appId = APP,
                baselineEpoch = 1,
                fromMinutes = 0,
                toMinutes = width,
                windowEndAt = iso("2026-07-17T12:00:00Z"),
                authorizedMinutes = width,
                revision = 1,
                provenance = "RETROACTIVE_PLAY",
                zone = "UTC",
                createdAt = 0,
            ),
            timed = emptyList(),
            allocations = emptyList(),
            recipe = UnknownTimeAllocationRecipe(
                contributionId = "c-recipe",
                account = ACCOUNT,
                appId = APP,
                revision = 1,
                method = "MULTI_DAY_ESTIMATE",
                quotient = quotient,
                remainderCount = remainder,
                dateStart = "2026-01-01",
                dateEnd = "2035-12-31",
                eligibleCount = eligibleCount,
                zone = "UTC",
                pending = false,
                materializedMinutes = 0,
                updatedAt = 0,
            ),
        )

        val file = exportMapper(source).buildExport()
        val shipped = file.recovery!!.recipes!!.single()
        assertEquals(quotient, shipped.quotient)
        assertEquals(remainder, shipped.remainderCount)
        assertEquals(eligibleCount, shipped.eligibleCount)
        assertEquals(0L, shipped.materializedMinutes)

        mergeEngine(restored).merge(file, RuleConfig())

        val restoredRecipe = restored.playtimeRecoveryDao().recipe("c-recipe")!!
        assertEquals(quotient, restoredRecipe.quotient)
        assertEquals(remainder, restoredRecipe.remainderCount)
        assertEquals(eligibleCount, restoredRecipe.eligibleCount)
        assertEquals(width, restored.playtimeRecoveryDao().conservedAllocatedMinutes("c-recipe"))
    }

    @Test
    fun convertedSessionWithTwoSharesSurvivesExportAndRestore() = runBlocking {
        // An increase recorded under the rule: evidence and the step share one session.
        val start = iso("2026-07-15T09:45:00Z")
        val previous = iso("2026-07-15T10:00:00Z")
        val end = iso("2026-07-15T10:15:00Z")
        seedShortEstimate(source, estimate = 0, shares = { sessionId ->
            listOf(
                shortShare(sessionId, 15, "ESTIMATE", start, previous),
                shortShare(sessionId, 15, "LOCAL", previous, end),
            )
        }, sessionStart = "2026-07-15T09:45:00Z", sessionMinutes = 30)
        val file = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(file) is BackupValidationResult.Valid)

        repeat(2) { mergeEngine(restored).merge(file, RuleConfig()) }

        val session = restored.sessionDao().getAll().single()
        assertEquals(30, session.minutes)
        assertEquals(
            mapOf("ESTIMATE" to 15L, "LOCAL" to 15L),
            restored.playtimeRecoveryDao().activeTimedSharesForSession(session.id)
                .associate { it.evidenceQuality to it.minutes },
        )
        assertEquals(30, restored.sessionDao().creditedMinutesByGame().single().minutes)
        assertEquals(file.recovery, recoveryStore(restored).read(ACCOUNT))
    }

    @Test
    fun olderBackupOverConvertedDataKeepsTheConversion() = runBlocking {
        seedShortEstimate(source)
        val older = exportMapper(source).buildExport()
        seedShortEstimate(restored)
        assertEquals(1, earlierEstimates(restored).placeWhileLocked(ACCOUNT))
        val converted = restored.sessionDao().getAll()

        repeat(2) { mergeEngine(restored).merge(older, RuleConfig()) }

        assertConvertedOnce(restored)
        assertEquals(converted, restored.sessionDao().getAll())
        assertEquals("the conversion must not run again", 0, earlierEstimates(restored).placeWhileLocked(ACCOUNT))
        assertTrue(BackupValidator.validate(exportMapper(restored).buildExport()) is BackupValidationResult.Valid)
    }

    @Test
    fun newerBackupOverUnconvertedDataBringsTheConversionOnce() = runBlocking {
        seedShortEstimate(source)
        assertEquals(1, earlierEstimates(source).placeWhileLocked(ACCOUNT))
        val newer = exportMapper(source).buildExport()
        assertTrue(BackupValidator.validate(newer) is BackupValidationResult.Valid)
        seedShortEstimate(restored)

        repeat(2) { mergeEngine(restored).merge(newer, RuleConfig()) }

        assertConvertedOnce(restored)
        assertEquals(0, earlierEstimates(restored).placeWhileLocked(ACCOUNT))
        assertConvertedOnce(restored)
    }

    @Test
    fun restoredEstimatesConvertOnTheNextSync() = runBlocking {
        seedShortEstimate(source)
        mergeEngine(restored).merge(exportMapper(source).buildExport(), RuleConfig())
        assertEquals(15L, restored.playtimeRecoveryDao().activeAllocations("cS").single().minutes)

        assertEquals(1, earlierEstimates(restored).placeWhileLocked(ACCOUNT))

        assertConvertedOnce(restored)
    }

    private suspend fun assertConvertedOnce(db: BacklogiumDatabase) {
        assertEquals(
            listOf(
                Triple(iso("2026-07-15T09:45:00Z"), iso("2026-07-15T10:00:00Z"), 15),
                Triple(iso("2026-07-15T10:00:00Z"), iso("2026-07-15T10:15:00Z"), 15),
            ),
            db.sessionDao().getAll().sortedBy { it.startAt }.map { Triple(it.startAt, it.endAt, it.minutes) },
        )
        assertTrue(db.playtimeRecoveryDao().activeAllocations("cS").isEmpty())
        assertTrue(db.playtimeRecoveryDao().validateGraph("cS"))
        assertEquals(30, db.sessionDao().creditedMinutesByGame().single().minutes)
    }

    private fun earlierEstimates(db: BacklogiumDatabase) = EarlierEstimatePlacementUseCase(
        db.playtimeRecoveryDao(), db.sessionDao(), FixedTime, RoomDatabaseTransactionScope(db),
    )

    /** 30 minutes between checks at 10:00 and 10:15, stored the way it was before the rule. */
    private suspend fun seedShortEstimate(
        db: BacklogiumDatabase,
        estimate: Long = 15,
        sessionStart: String = "2026-07-15T10:00:00Z",
        sessionMinutes: Int = 15,
        shares: (Long) -> List<TimedContributionPlacement> = { sessionId ->
            listOf(
                shortShare(
                    sessionId, 15, "LOCAL", iso("2026-07-15T10:00:00Z"), iso("2026-07-15T10:15:00Z"),
                ),
            )
        },
    ) {
        db.playerProfileDao().upsert(PlayerProfile(steamId = ACCOUNT))
        db.gameDao().upsert(game(APP, "Game"))
        seedBaseline(db, highWater = 530, date = "2026-07-15")
        val sessionId = db.sessionDao().insert(
            session(APP, sessionMinutes, startAt = sessionStart, endAt = "2026-07-15T10:15:00Z"),
        )
        val windowStart = iso("2026-07-15T10:00:00Z")
        val windowEnd = iso("2026-07-15T10:15:00Z")
        db.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = recoveryContribution(
                "cS", 500, 530, windowStartAt = windowStart, windowEndAt = windowEnd,
            ),
            timed = shares(sessionId),
            allocations = if (estimate == 0L) emptyList() else listOf(
                allocation("2026-07-15", estimate, "cS").copy(
                    method = "SINGLE_DAY", windowStartAt = windowStart, windowEndAt = windowEnd,
                ),
            ),
            recipe = null,
        )
    }

    private fun shortShare(sessionId: Long, minutes: Long, quality: String, startAt: Long, endAt: Long) =
        TimedContributionPlacement(
            placementId = "cS:1:t:$startAt",
            contributionId = "cS",
            account = ACCOUNT,
            appId = APP,
            revision = 1,
            sessionId = sessionId,
            minutes = minutes,
            creditedDate = "2026-07-15",
            zone = "UTC",
            evidenceIdentity = "e|$startAt|$endAt",
            evidenceQuality = quality,
            createdAt = 0,
        )

    // ------------------------------------------------------------------ fixtures

    private suspend fun seedBaseline(
        db: BacklogiumDatabase,
        highWater: Long,
        date: String,
    ) {
        db.playtimeRecoveryDao().upsertState(
            GameRecoveryState(
                account = ACCOUNT,
                appId = APP,
                baselineEpoch = 1,
                highWaterMinutes = highWater,
                lastObservationAt = iso(date + "T12:00:00Z"),
                lastObservationDate = date,
                lastObservationZone = "UTC",
                clockState = "VALID",
                updatedAt = 0,
            ),
        )
    }

    private suspend fun seedContribution(
        db: BacklogiumDatabase,
        from: Long = 500,
        to: Long = 605,
        contributionId: String = "c1",
        timed: List<TimedContributionPlacement> = emptyList(),
        zone: String = "UTC",
        observedZone: String? = "UTC",
        provenance: String = "RETROACTIVE_PLAY",
    ) {
        val width = to - from
        val timedMinutes = timed.sumOf { it.minutes }
        require(timedMinutes <= width)
        db.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = PlaytimeContribution(
                contributionId = contributionId,
                account = ACCOUNT,
                appId = APP,
                baselineEpoch = 1,
                fromMinutes = from,
                toMinutes = to,
                windowStartAt = iso("2026-07-13T12:00:00Z"),
                windowEndAt = iso("2026-07-17T12:00:00Z"),
                authorizedMinutes = width,
                revision = 1,
                provenance = provenance,
                zone = zone,
                observedZone = observedZone,
                createdAt = 0,
            ),
            timed = timed,
            allocations = distributeDates(width - timedMinutes, contributionId, zone),
            recipe = null,
        )
    }

    /** Exact earliest-date-first shares over four dates, so a width always conserves. */
    private fun distributeDates(
        width: Long,
        contributionId: String,
        zone: String = "UTC",
    ): List<UnknownTimeAllocation> {
        val dates = listOf("2026-07-14", "2026-07-15", "2026-07-16", "2026-07-17")
        val q = width / dates.size
        val r = (width % dates.size).toInt()
        return dates.mapIndexedNotNull { index, date ->
            val minutes = if (index < r) q + 1 else q
            if (minutes <= 0L) null else allocation(date, minutes, contributionId, zone)
        }
    }

    private fun allocation(
        date: String,
        minutes: Long,
        contributionId: String = "c1",
        zone: String = "UTC",
    ) = UnknownTimeAllocation(
        placementId = "$contributionId:1:u:$date",
        contributionId = contributionId,
        account = ACCOUNT,
        appId = APP,
        revision = 1,
        date = date,
        minutes = minutes,
        method = "MULTI_DAY_ESTIMATE",
        zone = zone,
        windowStartAt = iso("2026-07-13T12:00:00Z"),
        windowEndAt = iso("2026-07-17T12:00:00Z"),
        pendingDate = false,
        createdAt = 0,
    )

    private suspend fun seedLocalRecoveryWithSessionTombstone(db: BacklogiumDatabase) {
        db.playtimeRecoveryDao().upsertState(
            GameRecoveryState(
                account = ACCOUNT,
                appId = APP,
                baselineEpoch = 1,
                highWaterMinutes = 605,
                lastObservationAt = iso("2026-07-17T12:00:00Z"),
                lastObservationDate = "2026-07-17",
                lastObservationZone = "UTC",
                clockState = "VALID",
                updatedAt = 0,
            ),
        )
        db.playtimeRecoveryDao().commitAllocatedGraph(
            contribution = PlaytimeContribution(
                contributionId = "cX",
                account = ACCOUNT,
                appId = APP,
                baselineEpoch = 1,
                fromMinutes = 0,
                toMinutes = 120,
                windowStartAt = iso("2026-07-09T12:00:00Z"),
                windowEndAt = iso("2026-07-10T12:00:00Z"),
                authorizedMinutes = 120,
                revision = 1,
                provenance = "RETROACTIVE_PLAY",
                zone = "UTC",
                createdAt = 0,
            ),
            timed = emptyList(),
            allocations = listOf(allocation("2026-07-10", 120, "cX")),
            recipe = null,
        )
        db.playtimeRecoveryDao().upsertJournal(
            PlaytimeRecoveryJournal(
                operationId = "retire-op",
                contributionId = "cX",
                account = ACCOUNT,
                appId = APP,
                currentRevision = 1,
                affectedDatesCsv = "2026-07-10",
                replacedPlacementIdsCsv = null,
                replacedRecipeJson = null,
                payloadJson = RecoveryBackupSessionTombstones.encode(
                    listOf(BackupSessionTombstone(APP, "2026-07-10T00:00:00Z", "2026-07-10T02:00:00Z")),
                ),
                derivedStatus = RecoveryJournalStatus.FINALIZED,
                createdAt = 0,
                updatedAt = 0,
            ),
        )
    }

    /** A pre-upgrade v3 backup that still carries the synthetic session the local install retired. */
    private fun olderFileWithSyntheticSession() = BackupFile(
        formatVersion = 3,
        exportedAt = "2026-07-09T12:00:00Z",
        identity = BackupIdentity(steamId64 = ACCOUNT),
        ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 0, 5, 10, 20, 40, 80),
        games = listOf(BackupGame(appId = APP, name = "Game", isGoal = false, backfillMinutes = 0)),
        achievements = emptyList(),
        sessions = listOf(
            BackupSession(
                appId = APP,
                startAt = "2026-07-10T00:00:00Z",
                endAt = "2026-07-10T02:00:00Z",
                minutes = 120,
                cloudContribution = BackupCloudContribution(
                    BackupContributionState.UNKNOWN,
                    BackupContributionState.UNKNOWN,
                ),
            ),
        ),
        dailyProgress = emptyList(),
        hltbData = emptyList(),
        librarySortPrefs = BackupLibrarySortPrefs(focus = "NAME", library = "PLAYTIME"),
        playerProfile = BackupPlayerProfile(totalXp = 0, level = 1, currentStreak = 0, longestStreak = 0, playtimeBackfilled = false),
        computed = BackupComputed(emptyList(), emptyList()),
        recovery = BackupRecovery(
            observations = emptyList(),
            contributions = emptyList(),
            timedPlacements = emptyList(),
            unknownAllocations = emptyList(),
            recipes = emptyList(),
            replacements = emptyList(),
        ),
    )

    private fun newDatabase() = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
    ).allowMainThreadQueries().build()

    private fun exportMapper(db: BacklogiumDatabase) = BackupExportMapper(
        gameDao = db.gameDao(),
        gameAchievementSyncDao = db.gameAchievementSyncDao(),
        gamePreferenceDao = db.gamePreferenceDao(),
        achievementDao = db.achievementDao(),
        sessionDao = db.sessionDao(),
        dailyProgressDao = db.dailyProgressDao(),
        hltbDataDao = db.hltbDataDao(),
        playerProfileDao = db.playerProfileDao(),
        collectionDao = db.collectionDao(),
        hiddenGameDao = db.hiddenGameDao(),
        excludedSharedGameDao = db.excludedSharedGameDao(),
        recoveryStore = recoveryStore(db),
        settings = SettingsDataStore(RuntimeEnvironment.getApplication()),
        credentials = ConfiguredCredentials,
        time = FixedTime,
    )

    private fun mergeEngine(db: BacklogiumDatabase) = BackupMergeEngine(
        gameDao = db.gameDao(),
        gamePreferenceDao = db.gamePreferenceDao(),
        sessionDao = db.sessionDao(),
        dailyProgressDao = db.dailyProgressDao(),
        hltbDataDao = db.hltbDataDao(),
        achievementDao = db.achievementDao(),
        gameAchievementSyncDao = db.gameAchievementSyncDao(),
        playerProfileDao = db.playerProfileDao(),
        collectionDao = db.collectionDao(),
        hiddenGameDao = db.hiddenGameDao(),
        excludedSharedGameDao = db.excludedSharedGameDao(),
        gamificationUpdater = GamificationUpdater(
            db.sessionDao(),
            db.dailyProgressDao(),
            db.playerProfileDao(),
            db.hltbDataDao(),
            db.achievementDao(),
            db.gameDao(),
            db.hiddenGameDao(),
        ),
        time = FixedTime,
        derivedStateWrites = DerivedStateWriteCoordinator(),
        transaction = RoomDatabaseTransactionScope(db),
        recoveryStore = recoveryStore(db),
        credentials = ConfiguredCredentials,
    )

    private fun recoveryStore(db: BacklogiumDatabase) =
        DaoRecoveryBackupStore(db.playtimeRecoveryDao(), db.sessionDao())

    private fun recoveryContribution(
        id: String,
        from: Long,
        to: Long,
        revision: Long = 1L,
        windowStartAt: Long? = iso("2026-07-13T12:00:00Z"),
        windowEndAt: Long = iso("2026-07-17T12:00:00Z"),
        provenance: String = "RETROACTIVE_PLAY",
        zone: String? = "UTC",
        observedZone: String? = zone,
    ) = PlaytimeContribution(
        contributionId = id,
        account = ACCOUNT,
        appId = APP,
        baselineEpoch = 1L,
        fromMinutes = from,
        toMinutes = to,
        windowStartAt = windowStartAt,
        windowEndAt = windowEndAt,
        authorizedMinutes = to - from,
        revision = revision,
        provenance = provenance,
        zone = zone,
        observedZone = observedZone,
        createdAt = 0L,
    )

    private fun observationCommitter(db: BacklogiumDatabase) = PlaytimeObservationCommitter(
        gameDao = db.gameDao(),
        sessionDao = db.sessionDao(),
        dailyProgressDao = db.dailyProgressDao(),
        profileDao = db.playerProfileDao(),
        hiddenGameDao = db.hiddenGameDao(),
        differ = SessionDiffer(),
        time = FixedTime,
        sessionActionWriter = SessionActionWriter(
            db.sessionDao(), db.dailyProgressDao(), db.hiddenGameDao(), FixedTime,
        ),
        recoveryAdapter = PlaytimeRecoveryCommitAdapter(db.playtimeRecoveryDao(), db.sessionDao()),
    )

    private fun observed(appId: Long, playtime: Int) =
        PlaytimeObservationCommitter.ObservedGame(appId, "Game", "", playtime, 0)

    private fun legacyBackup(version: Int) = BackupFile(
        formatVersion = version,
        exportedAt = "2026-07-17T12:00:00Z",
        identity = BackupIdentity(steamId64 = ACCOUNT),
        ruleConfig = BackupRuleConfig(1, 100, 30, "ANY_GAME", 0, 5, 10, 20, 40, 80),
        games = listOf(BackupGame(appId = APP, name = "Game", isGoal = false, backfillMinutes = 0)),
        achievements = emptyList(),
        sessions = listOf(
            BackupSession(
                appId = APP,
                startAt = "2026-07-16T10:00:00Z",
                endAt = "2026-07-16T11:00:00Z",
                minutes = 60,
                cloudContribution = if (version == 1) null else BackupCloudContribution(
                    BackupContributionState.UNKNOWN,
                    BackupContributionState.UNKNOWN,
                ),
            ),
        ),
        dailyProgress = emptyList(),
        hltbData = emptyList(),
        librarySortPrefs = BackupLibrarySortPrefs(focus = "NAME", library = "PLAYTIME"),
        playerProfile = BackupPlayerProfile(0, 1, 0, 0, false),
        computed = BackupComputed(emptyList(), emptyList()),
        recovery = null,
    )

    private fun game(appId: Long, name: String) = Game(
        appId = appId,
        name = name,
        iconUrl = "",
        playtimeForever = 0,
        playtime2Weeks = 0,
        lastPlaytime = 0,
    )

    private fun session(
        appId: Long,
        minutes: Int,
        startAt: String = "2026-07-17T10:00:00Z",
        endAt: String = "2026-07-17T11:00:00Z",
    ) = Session(
        appId = appId,
        startAt = iso(startAt),
        endAt = iso(endAt),
        minutes = minutes,
        open = false,
    )

    private fun iso(text: String): Long = java.time.Instant.parse(text).toEpochMilli()

    private object ConfiguredCredentials : CredentialsProvider {
        override suspend fun currentCredentials() =
            CredentialsState.Configured(apiKey = "key", steamId = ACCOUNT)
    }

    private object FixedTime : TimeProvider {
        override fun nowMillis(): Long = java.time.Instant.parse("2026-07-17T12:00:00Z").toEpochMilli()
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-07-17")
    }

    private companion object {
        const val ACCOUNT = "76561198000000000"
        const val APP = 440L
        val SYNTH_START_MILLIS: Long = java.time.Instant.parse("2026-07-10T00:00:00Z").toEpochMilli()
    }
}

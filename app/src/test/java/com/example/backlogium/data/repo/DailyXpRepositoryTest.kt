package com.example.backlogium.data.repo

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDatasetLength
import com.example.backlogium.data.local.entity.HltbDatasetMapping
import com.example.backlogium.data.local.entity.HltbDatasetState
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.local.entity.PlaytimeContribution
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GamificationUpdater
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RuleConfig
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DailyXpRepositoryTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 10, 5)
    private val account = "fixture-account"

    @Test fun snapshotMatchesTheUpdaterThroughLedgerAndRuleChanges() = withRepository { db, settings, repo ->
        val games = db.gameDao()
        val profileDao = db.playerProfileDao()
        val profile = PlayerProfile(steamId = account, currentStreak = 8, longestStreak = 15)
        profileDao.upsert(profile)
        games.upsertAll(listOf(
            game(1).copy(backfillMinutes = 160),
            game(2).copy(source = GameSource.FAMILY_SHARED, manualSharedMinutes = 90),
            game(3).copy(backfillMinutes = 1000),
        ))
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(3, 1)))
        val hltb = HltbData(1, completionistMinutes = 240, fetchedAt = 1, matchStatus = HltbMatchStatus.RESOLVED)
        db.hltbDataDao().upsert(hltb)
        val session = Session(appId = 1, startAt = at(today), minutes = 38, open = false)
        val sessionId = db.sessionDao().insert(session)
        db.sessionDao().insert(Session(appId = 2, startAt = at(today), minutes = 25, open = false))
        // Authorized recovery can outlive the Library row. With no dated placement it remains undated.
        db.playtimeRecoveryDao().insertContributionRow(PlaytimeContribution(
            "orphan", account, 99, 1, 0, 35, windowEndAt = at(today), authorizedMinutes = 35,
            provenance = "SYNC", createdAt = at(today),
        ))
        val toRepair = Achievement(1, "repair", unlocked = true, unlockedAt = at(today.minusDays(3)), fetchedAt = 1)
        db.achievementDao().upsertAll(listOf(
            toRepair,
            Achievement(1, "dated", unlocked = true, unlockedAt = at(today), snapshotPercent = 6.0,
                globalPercent = 70.0, fetchedAt = 1),
            Achievement(2, "undated", unlocked = true, unlockedAt = 0L, snapshotPercent = 60.0, fetchedAt = 1),
            Achievement(1, "retired", unlocked = true, unlockedAt = at(today), snapshotPercent = 0.0,
                retired = true, fetchedAt = 1),
            Achievement(3, "hidden", unlocked = true, unlockedAt = at(today), snapshotPercent = 0.0, fetchedAt = 1),
        ))
        val progress = DailyProgress(today.toString(), 999, questMet = true)
        db.dailyProgressDao().upsert(progress)
        val updater = GamificationUpdater(db.sessionDao(), db.dailyProgressDao(), profileDao,
            db.hltbDataDao(), db.achievementDao(), games, db.hiddenGameDao())

        suspend fun verify(): DailyXpAttribution {
            val expected = updater.compute(today = today, config = settings.stored).xpState.totalXp
            return withTimeout(8_000) {
                repo.observe(account, zone).first { it?.series?.totalXp == expected }!!
            }
        }

        val first = verify()
        val default = RuleConfig()
        assertTrue(first.updating)
        assertEquals(Gamification.gameXp(160, 240, default) + 90 + 35, first.series.undated.playtimeXp)
        assertEquals(default.commonAchievementXp.toLong(), first.series.undated.achievementXp)
        assertEquals(0L, first.series.byDate[today.minusDays(3)])
        assertEquals(profile, profileDao.get())
        assertEquals(progress, db.dailyProgressDao().getByDate(today.toString()))

        db.achievementDao().upsertAll(listOf(toRepair.copy(snapshotPercent = 0.0)))
        val repaired = verify()
        assertEquals(default.legendaryAchievementXp.toLong(), repaired.series.byDate[today.minusDays(3)])

        // Move already credited minutes from the imported base to a dated row in one transaction.
        db.withTransaction {
            games.setBackfillMinutes(1, 145)
            db.sessionDao().update(session.copy(id = sessionId, minutes = 53))
        }
        val refiled = withTimeout(8_000) {
            repo.observe(account, zone).first { it != null && it.series.undated.playtimeXp != repaired.series.undated.playtimeXp }!!
        }
        assertEquals(repaired.series.totalXp, refiled.series.totalXp)
        assertTrue(refiled.series.byDate.getValue(today) > repaired.series.byDate.getValue(today))

        games.setBackfillMinutes(1, 0)
        games.setManualSharedMinutes(2, 30)
        db.hltbDataDao().upsert(hltb.copy(completionistMinutes = 65))
        db.hiddenGameDao().delete(listOf(3))
        settings.setRuleConfig(default.copy(xpPerMinute = Int.MAX_VALUE))
        val updated = verify()
        assertNotSame(refiled.series, updated.series)
        assertTrue(updated.updating)

        profileDao.upsert(profile.copy(totalXp = updated.series.totalXp, gamificationConfigVersion = settings.version))
        val persisted = withTimeout(8_000) { repo.observe(account, zone).first { it != null && !it.updating }!! }
        assertSame(updated.series, persisted.series)
        assertFalse(persisted.updating)
        assertEquals(8, profileDao.get()?.currentStreak)
        assertEquals(progress, db.dailyProgressDao().getByDate(today.toString()))
        assertNull(repo.observe("different-account", zone).first())
    }

    @Test fun largeLedgerIsSharedAcrossReadersAndRetainsAllPriorMinutes() = withRepository { db, _, repo ->
        val completionist = 10_000
        db.withTransaction {
            db.playerProfileDao().upsert(PlayerProfile(steamId = account))
            db.gameDao().upsert(game(1))
            db.hltbDataDao().upsert(HltbData(1, completionistMinutes = completionist, fetchedAt = 1,
                matchStatus = HltbMatchStatus.RESOLVED))
            repeat(6_000) { index ->
                db.sessionDao().insert(Session(appId = 1, startAt = at(today.minusDays(index.toLong())),
                    minutes = 1, open = false))
            }
        }
        val series = withTimeout(8_000) { repo.observe(account, zone).first()!!.series }
        assertEquals(6_000, series.byDate.size)
        val firstVisibleDate = today.minusDays(29)
        val xpBeforeVisible = Gamification.gameXp(5_970, completionist)
        assertEquals(Gamification.gameXp(5_971, completionist) - xpBeforeVisible, series.byDate[firstVisibleDate])
        assertEquals(Gamification.gameXp(6_000, completionist), series.totalXp)
        assertSame(series, repo.observe(account, zone).first()!!.series)
    }

    @Test fun populatedDatasetReadsOnlyContributingAppsAndSkipsSyncStatusWrites() {
        val hltbBatches = CopyOnWriteArrayList<List<Long>>()
        val profileReads = AtomicInteger()
        val sessionReads = AtomicInteger()
        val callback = RoomDatabase.QueryCallback { sql, args ->
            if (sql.startsWith("SELECT")) {
                when {
                    "hltb_dataset_mappings" in sql -> hltbBatches.add(args.map { (it as Number).toLong() })
                    "FROM player_profile WHERE id = 0" in sql && "totalXp" in sql -> profileReads.incrementAndGet()
                    "FROM sessions" in sql -> sessionReads.incrementAndGet()
                }
            }
        }
        withRepository(callback) { db, _, repo ->
            val importedApps = 1L..901L
            val sessionOnlyApp = 1_000L
            val hiddenApp = 1_001L
            val unplayedApp = 1_002L
            val datasetApps = 1L..2_500L
            val datasetDao = db.hltbDatasetDao()
            db.withTransaction {
                db.playerProfileDao().upsert(PlayerProfile(steamId = account))
                db.gameDao().upsertAll(importedApps.map { game(it).copy(backfillMinutes = 100) } + listOf(
                    game(sessionOnlyApp), game(hiddenApp).copy(backfillMinutes = 100), game(unplayedApp),
                ))
                db.hiddenGameDao().upsertAll(listOf(HiddenGame(hiddenApp, 1)))
                db.sessionDao().insert(Session(appId = sessionOnlyApp, startAt = at(today), minutes = 100, open = false))
                datasetDao.upsert(HltbDatasetState(schemaVersion = 1, datasetVersion = 1, gatheredAt = 1))
                datasetDao.upsertMappings(datasetApps.map { HltbDatasetMapping(it, it) })
                datasetDao.upsertLengths(datasetApps.map { HltbDatasetLength(it, null, null, 70, null) })
                db.hltbDataDao().upsert(HltbData(1, completionistMinutes = null, fetchedAt = 1,
                    matchStatus = HltbMatchStatus.UNMATCHED))
            }

            val initial = withTimeout(8_000) { repo.observe(account, zone).first()!!.series }
            val defaultPlayXp = Gamification.gameXp(100, 70)
            assertEquals(100L + 900L * defaultPlayXp, initial.undated.playtimeXp)
            assertEquals(defaultPlayXp, initial.xpOn(today))
            val initialBatches = hltbBatches.toList()
            val contributingApps = importedApps.toList() + sessionOnlyApp
            assertTrue(initialBatches.size > 1)
            assertTrue(initialBatches.all { it.size <= 999 })
            assertEquals(contributingApps, initialBatches.flatten().sorted())
            val initialSessionReads = sessionReads.get()

            repeat(3) { index ->
                val readsBeforeWrite = profileReads.get()
                db.playerProfileDao().updateSyncStatus(index + 1L, null)
                withTimeout(8_000) {
                    while (profileReads.get() == readsBeforeWrite) delay(10)
                }
            }
            assertSame(initial, repo.observe(account, zone).first()!!.series)
            assertEquals(initialBatches, hltbBatches.toList())
            assertEquals(initialSessionReads, sessionReads.get())

            datasetDao.upsertLengths(listOf(HltbDatasetLength(sessionOnlyApp, null, null, 140, null)))
            val updatedXp = Gamification.gameXp(100, 140)
            val changed = withTimeout(8_000) {
                repo.observe(account, zone).first { it?.series?.xpOn(today) == updatedXp }!!
            }
            assertEquals(initial.undated.playtimeXp, changed.series.undated.playtimeXp)
            val refreshedBatches = hltbBatches.drop(initialBatches.size)
            assertTrue(refreshedBatches.all { it.size <= 999 })
            assertEquals(contributingApps, refreshedBatches.flatten().sorted())
        }
    }

    private fun withRepository(
        queryCallback: RoomDatabase.QueryCallback? = null,
        test: suspend (BacklogiumDatabase, FakeSettingsRepository, DailyXpRepository) -> Unit,
    ) = runBlocking {
        val builder = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java)
        queryCallback?.let { builder.setQueryCallback(it, Executor { runnable -> runnable.run() }) }
        val db = builder.build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val settings = FakeSettingsRepository()
        try {
            test(db, settings, DailyXpRepository(db, settings, scope))
        } finally {
            scope.cancel()
            db.close()
        }
    }

    private fun game(appId: Long) = Game(appId, "Game $appId", "", 3000, 0, 0)

    private fun at(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
}

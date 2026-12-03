package com.example.backlogium.ui.analytics

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.domain.SystemTimeProvider
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyticsVisibleRankingDeviceTest {
    @Test
    fun rankingUsesTheVisibleLedgerWithinTheSelectedDates(): Unit = runBlocking {
        val today = LocalDate.of(2026, 12, 2)
        val yesterday = today.minusDays(1)
        val durations = listOf(60, 60, 45, 35, 30, 10, 900, 1_000)
        val ids = (1L..durations.size.toLong()).toList()
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BacklogiumDatabase::class.java).build()
        try {
            db.gameDao().upsertAll(ids.map { id -> Game(id, "Game $id", "", 1_000, 0, 0) })
            ids.zip(durations).forEach { (id, minutes) ->
                val date = if (id == 7L) yesterday else today
                db.sessionDao().insert(Session(appId = id, startAt = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                    minutes = minutes, open = false))
            }
            db.hiddenGameDao().upsertAll(listOf(HiddenGame(8L, hiddenAt = 1L)))

            val clock = SystemTimeProvider()
            val hidden = HiddenGamesRepository(db.hiddenGameDao(), db.gameDao(), db.gameGenreCacheDao(), clock)
            val repository = SessionRepository(db.sessionDao(), hidden, clock, database = db)
            val current = repository.datedActivityLedgerSnapshot(ZoneOffset.UTC, today, today.plusDays(1), today).first()
            val ranking = derivePlayMix(current.selected)
            assertEquals(listOf(1L, 2L, 3L, 4L, 5L, null), ranking.map { it.appId })
            assertEquals(240L, ranking.sumOf { it.minutes })
            assertEquals(25.0, ranking.first().percent, 0.0001)
            assertEquals(10L, ranking.last().minutes)

            val earlier = repository.datedActivityLedgerSnapshot(ZoneOffset.UTC, yesterday, today, yesterday).first()
            assertEquals(listOf(AnalyticsPlayShare(7L, 900L, 100.0)), derivePlayMix(earlier.selected))
        } finally {
            db.close()
        }
    }
}

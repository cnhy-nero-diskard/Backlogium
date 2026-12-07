package com.example.backlogium.domain

import com.example.backlogium.gamification.AchievementInput
import com.example.backlogium.gamification.GamePlaytimeInput
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RuleConfig
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyXpAttributionTest {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val today = LocalDate.of(2026, 10, 5)
    private val emptyLedger = DailyXpLedger(
        emptyMap(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
    )

    @Test fun firstVisibleDateUsesPriorMinutesAndTheRoundedCumulativeTaper() {
        val older = today.minusDays(90)
        val rules = RuleConfig(xpPerMinute = 3)
        val completionist = 180
        val ledger = emptyLedger.copy(
            gameOffsets = mapOf(1L to 20L),
            completionistMinutes = mapOf(1L to completionist),
            sessions = listOf(
                SessionCredit(1, 1, at(older), 117, false),
                SessionCredit(2, 1, at(today), 48, false, endAt = at(today.plusDays(1))),
                SessionCredit(3, 1, at(today.plusDays(1)), 250, false),
            ),
        )
        val series = attributeDailyXp(ledger, zone, rules)
        fun xp(minutes: Int) = Gamification.gameXp(minutes, completionist, rules)
        assertEquals(xp(20), series.undated.playtimeXp)
        assertEquals(xp(137) - xp(20), series.byDate[older])
        assertEquals(xp(185) - xp(137), series.byDate[today])
        assertEquals(xp(435) - xp(185), series.byDate[today.plusDays(1)])
        assertEquals(xp(435), series.totalXp)
    }

    @Test fun wideTrackedInputAndOffsetsSaturateBeforeEachEngineCall() {
        val rules = RuleConfig(xpPerMinute = Int.MAX_VALUE)
        val ledger = emptyLedger.copy(
            gameOffsets = mapOf(1L to Int.MAX_VALUE.toLong() - 2),
            sessions = listOf(
                SessionCredit(1, 1, at(today), Int.MAX_VALUE, false),
                SessionCredit(2, 1, at(today.plusDays(1)), Int.MAX_VALUE, false),
                SessionCredit(3, 2, at(today), Int.MAX_VALUE, false),
                SessionCredit(4, 2, at(today.plusDays(1)), Int.MAX_VALUE, false),
            ),
        )
        val series = attributeDailyXp(ledger, zone, rules)
        val rate = RuleConfig.XP_PER_MINUTE_MAX.toLong()
        assertEquals(0L, series.byDate[today.plusDays(1)])
        assertEquals((Int.MAX_VALUE.toLong() + 2) * rate, series.byDate[today])
        assertEquals(Int.MAX_VALUE.toLong() * rate * 2, series.totalXp)
    }

    @Test fun mixedDatedAndUndatedLedgersReconcileToTheEngine() {
        val random = Random(74)
        repeat(100) {
            val rules = RuleConfig(xpPerMinute = random.nextInt(1, 20))
            val gameIds = 1L..7L
            val offsets = gameIds.associateWith { random.nextLong(1, 150) }.minus(7L)
            val lengths = gameIds.associateWith { if (random.nextBoolean()) random.nextInt(15, 300) else null }
            val sessions = gameIds.flatMap { appId ->
                (0L..4L).map { index ->
                    SessionCredit(appId * 10 + index, appId, at(today.minusDays(index * 24)), random.nextInt(10, 160), false)
                }
            }
            val contributions = gameIds.map { ContributionCredit(it, 50) }
            val shares = gameIds.map { appId ->
                TimedShareCredit("timed-$appId", "recovery-$appId", appId, appId * 10, 5, today.minusDays(2))
            }
            val allocations = gameIds.map { appId ->
                DatedAllocationCredit("estimated-$appId", "recovery-$appId", appId, today.minusDays(3),
                    6, PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE)
            }
            val recipes = gameIds.map { appId ->
                RecipeCredit("recovery-$appId", appId, PlaytimeAllocationMethod.MULTI_DAY_ESTIMATE,
                    today.minusDays(6), today.minusDays(4), 2, 0, 3, emptyList(), null)
            }
            val unlocks = (0..25).map { index ->
                DatedXpUnlock(
                    AchievementInput("$index", true, listOf(null, 0.0, 6.0, 60.0).random(random)),
                    listOf(null, 0L, at(today), at(today.minusDays(180))).random(random),
                )
            }
            val series = attributeDailyXp(
                DailyXpLedger(offsets, lengths, sessions, contributions, shares, allocations, recipes, unlocks),
                zone, rules,
            )
            val engineGames = gameIds.map { appId ->
                val rowMinutes = sessions.filter { it.appId == appId }.sumOf { it.minutes }
                GamePlaytimeInput(appId.toString(), rowMinutes + 45 + (offsets[appId]?.toInt() ?: 0), lengths[appId])
            }
            val expectedUndatedGames = gameIds.sumOf {
                // 50 authorized, with 5 timed, 6 allocated, and 6 from the recipe already dated.
                Gamification.gameXp(33 + (offsets[it]?.toInt() ?: 0), lengths[it], rules)
            }
            assertEquals(Gamification.xp(engineGames, unlocks.map { it.achievement }, rules).totalXp, series.totalXp)
            assertEquals(expectedUndatedGames, series.undated.playtimeXp)
            assertEquals(Gamification.achievementXp(unlocks.filter { (it.unlockedAt ?: 0) <= 0 }
                .map { it.achievement }, rules), series.undated.achievementXp)
            assertTrue(series.byDate.values.all { it >= 0 })
        }
    }

    private fun at(date: LocalDate) = date.atTime(23, 55).atZone(zone).toInstant().toEpochMilli()
}

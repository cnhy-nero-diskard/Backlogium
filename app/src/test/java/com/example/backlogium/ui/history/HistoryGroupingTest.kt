package com.example.backlogium.ui.history

import com.example.backlogium.data.repo.AchievementUnlockSummary
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.data.repo.ContributionState
import com.example.backlogium.data.repo.SessionCloudContribution
import com.example.backlogium.domain.PlaytimeActivity
import com.example.backlogium.domain.PlaytimeReadProjector
import com.example.backlogium.domain.SessionCredit
import com.example.backlogium.domain.SessionFundedShare
import com.example.backlogium.domain.TimedShareCredit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The day → game → session grouping (regroup-history tasks 2.8, 3.5): midnight attribution, day
 * totals that must equal their own contents rather than the stored [DayProgress] total, days with
 * progress but no sessions, unknown-game fallback, and the achievement thumbnail cap.
 *
 * A fixed UTC zone keeps every case deterministic regardless of the host machine's timezone.
 */
class HistoryGroupingTest {

    @Test
    fun sessionGroupingPreservesBothFactsWithoutMarkingUnknownOrKnownNone() {
        val dual = session(id = 1, appId = 10, startAt = atUtc(2026, 7, 25, 12, 0), minutes = 25)
            .copy(cloudContribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.PARTIAL,
                timingInformedSteamPlay = ContributionState.FULL,
            ))
        val legacy = dual.copy(id = 2, cloudContribution = SessionCloudContribution())
        val ordinary = dual.copy(id = 3, cloudContribution = SessionCloudContribution(
            ContributionState.NONE, ContributionState.NONE,
        ))
        val days = groupHistory(listOf(dual, legacy, ordinary), listOf(game(10, "Owned")),
            emptyList(), emptyList(), zone)
        val sessions = days.single().games.single().sessions
        assertEquals(dual.cloudContribution, sessions.first().cloudContribution)
        assertTrue(sessions.first().cloudContribution.hasRecordedContribution())
        assertTrue(sessions.drop(1).none { it.cloudContribution.hasRecordedContribution() })
    }

    @Test
    fun loadOlderShowsDatedCloudTimedPlayAndKeepsItDistinctFromDeviceRecordedPlay() {
        val today = LocalDate.of(2026, 8, 1)
        val ordinary = session(
            id = 30,
            appId = 10,
            startAt = atUtc(2026, 6, 15, 12, 0),
            minutes = 20,
        ).copy(cloudContribution = SessionCloudContribution(
            recoveredSharedPlay = ContributionState.NONE,
            timingInformedSteamPlay = ContributionState.NONE,
        ))
        val transferred = ordinary.copy(
            id = 31,
            startAt = atUtc(2026, 6, 15, 13, 0),
            minutes = 25,
            cloudContribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.FULL,
            ),
        )
        val sessions = listOf(ordinary, transferred)
        val initialCutoff = historyWindowCutoffMillis(30, today, zone)
        val olderWindowDays = nextHistoryWindowDays(30)
        val expandedCutoff = historyWindowCutoffMillis(olderWindowDays, today, zone)

        assertEquals(60, olderWindowDays)
        assertTrue(sessions.none { it.startAt >= initialCutoff })

        val visibleAfterLoadOlder = sessions.filter { it.startAt >= expandedCutoff }
        val days = groupHistory(
            sessions = visibleAfterLoadOlder,
            games = listOf(game(10, "Owned")),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
        )
        val day = days.single()
        assertEquals("2026-06-15", day.date)
        assertEquals(listOf(30L, 31L), day.games.single().sessions.map { it.id })
        assertEquals(
            ContributionState.FULL,
            day.games.single().sessions.last().cloudContribution.timingInformedSteamPlay,
        )

        val activity = historyCloudActivity(days, readerConfigured = true)
        assertTrue(activity.recovered.isEmpty())
        assertEquals(listOf(31L), activity.timed.map { it.session.id })
    }

    private val zone = ZoneId.of("UTC")

    @Test
    fun olderQuestRowsAppearWithTheirSessionsOnlyAfterLoadingTheirWindow() {
        val oldSession = session(1, appId = 10, startAt = atUtc(2026, 8, 24, 12, 0), minutes = 162)
        val recentSession = session(2, appId = 10, startAt = atUtc(2026, 9, 2, 12, 0), minutes = 182)
        val progress = listOf(
            DayProgress("2026-08-24", 162, 0, true),
            DayProgress("2026-09-02", 182, 0, true),
        )
        val initial = groupHistory(
            sessions = listOf(recentSession), games = listOf(game(10, "Game")),
            dailyProgress = progress, achievementUnlocks = emptyList(), zone = zone,
            windowStartDate = "2026-09-02", windowEndDate = "2026-10-01",
        )
        assertEquals(listOf("2026-09-02"), initial.map { it.date })
        assertEquals(182, initial.single().minutesPlayed)

        val older = groupHistory(
            sessions = listOf(oldSession, recentSession), games = listOf(game(10, "Game")),
            dailyProgress = progress, achievementUnlocks = emptyList(), zone = zone,
            windowStartDate = "2026-08-03", windowEndDate = "2026-10-01",
        )
        assertEquals(162, older.last().minutesPlayed)
        assertEquals(true, older.last().questMet)
    }

    @Test
    fun midnightCrossingSession_landsOnItsStartDay() {
        // Started 23:50 on the 25th, still open past midnight — must sit entirely on the 25th.
        val startAt = atUtc(2026, 7, 25, 23, 50)
        val session = session(id = 1, appId = 10, startAt = startAt, minutes = 37)

        val days = groupHistory(
            sessions = listOf(session),
            games = listOf(game(10, "Game X")),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
        )

        assertEquals(listOf("2026-07-25"), days.map { it.date })
        assertEquals(1, days.single().games.single().sessions.size)
    }

    @Test
    fun frozenFundedShareStaysOnItsCreditDateWhileMixedSessionRemainderFollowsDeviceZone() {
        val startAt = java.time.Instant.parse("2026-10-16T06:30:00Z").toEpochMilli()
        val frozenDate = LocalDate.of(2026, 10, 16)
        val session = session(81, appId = 10, startAt = startAt, minutes = 70)
        val activity = PlaytimeActivity.TimestampedSession(
            appId = 10,
            id = 81,
            startAt = startAt,
            endAt = startAt + 70 * 60_000L,
            minutes = 70,
            open = false,
            fundedShares = listOf(
                SessionFundedShare(
                    contributionId = "c1",
                    minutes = 20,
                    creditedDate = frozenDate,
                    frozenZone = "Asia/Tokyo",
                    goalAtCredit = true,
                ),
                SessionFundedShare(
                    contributionId = "c2",
                    minutes = 10,
                    creditedDate = frozenDate.plusDays(1),
                    frozenZone = "Asia/Tokyo",
                    goalAtCredit = true,
                ),
            ),
            fundedMinutes = 30,
            unlinkedMinutes = 40,
        )
        val games = listOf(game(10, "Game", isGoal = false))

        val losAngelesDays = groupHistory(
            sessions = listOf(session),
            sessionActivities = listOf(activity),
            games = games,
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = ZoneId.of("America/Los_Angeles"),
            windowStartDate = "2026-10-15",
            windowEndDate = "2026-10-17",
        )
        assertEquals(listOf("2026-10-17", "2026-10-16", "2026-10-15"), losAngelesDays.map { it.date })
        assertEquals(40, losAngelesDays.single { it.date == "2026-10-15" }.minutesPlayed)
        assertEquals(20, losAngelesDays.single { it.date == "2026-10-16" }.minutesPlayed)
        assertEquals(10, losAngelesDays.single { it.date == "2026-10-17" }.minutesPlayed)
        assertEquals(20, losAngelesDays.single { it.date == "2026-10-16" }.goalMinutesPlayed)
        val hostSession = losAngelesDays.single { it.date == "2026-10-15" }.games.single().sessions.single()
        assertEquals(70, hostSession.minutes)
        assertEquals(40, hostSession.creditedMinutes)
        losAngelesDays.forEach { day ->
            assertEquals(day.minutesPlayed, day.games.sumOf { game ->
                game.sessions.sumOf { it.creditedMinutes } + game.timedShares.sumOf { it.minutes } +
                    game.allocations.sumOf { it.minutes }
            })
        }

        val tokyoDays = groupHistory(
            sessions = listOf(session),
            sessionActivities = listOf(activity),
            games = games,
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = ZoneId.of("Asia/Tokyo"),
            windowStartDate = "2026-10-15",
            windowEndDate = "2026-10-17",
        )
        assertEquals(60, tokyoDays.single { it.date == "2026-10-16" }.minutesPlayed)
        assertEquals(20, tokyoDays.single { it.date == "2026-10-16" }.games.single().timedShares.sumOf { it.minutes })
    }

    @Test
    fun fullyFundedSessionsKeepClockLeavesWithoutDoubleCountingAndRemainInCloudActivity() {
        val hostDate = LocalDate.of(2026, 10, 15)
        val ordinaryStart = atUtc(2026, 10, 15, 10, 0)
        val cloudStart = atUtc(2026, 10, 15, 11, 0)
        val ordinary = session(81, appId = 10, startAt = ordinaryStart, minutes = 20)
            .copy(cloudContribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.NONE,
            ))
        val cloudTimed = session(82, appId = 20, startAt = cloudStart, minutes = 30)
            .copy(cloudContribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.FULL,
            ))
        val credits = listOf(ordinary, cloudTimed).map { session ->
            SessionCredit(
                id = session.id,
                appId = session.appId,
                startAt = session.startAt,
                minutes = session.minutes,
                open = session.open,
                endAt = session.endAt,
            )
        }
        val fundedShares = listOf(
            TimedShareCredit(
                placementId = "ordinary-funded",
                contributionId = "ordinary-funded",
                appId = ordinary.appId,
                sessionId = ordinary.id,
                minutes = 20,
                creditedDate = hostDate,
                frozenZone = "UTC",
            ),
            TimedShareCredit(
                placementId = "cloud-timed-funded",
                contributionId = "cloud-timed-funded",
                appId = cloudTimed.appId,
                sessionId = cloudTimed.id,
                minutes = 30,
                creditedDate = hostDate.plusDays(1),
                frozenZone = "UTC",
            ),
        )
        val activities = PlaytimeReadProjector.sessionActivities(
            sessions = credits,
            timedShares = fundedShares,
            zone = zone,
            startDateInclusive = hostDate,
            endDateExclusive = hostDate.plusDays(2),
        )
        assertEquals(listOf(0L, 0L), activities.map { it.unlinkedMinutes })

        val days = groupHistory(
            sessions = listOf(ordinary, cloudTimed),
            games = listOf(game(10, "Ordinary"), game(20, "Cloud-timed")),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
            sessionActivities = activities,
        )

        assertEquals(listOf("2026-10-16", "2026-10-15"), days.map { it.date })
        val hostDay = days.last()
        val creditedDay = days.first()
        assertEquals(20, hostDay.minutesPlayed)
        assertEquals(30, creditedDay.minutesPlayed)
        assertEquals(20, hostDay.games.sumOf { it.minutesPlayed })
        assertEquals(30, creditedDay.games.sumOf { it.minutesPlayed })

        val sessionLeaves = hostDay.games.flatMap { it.sessions }.associateBy { it.id }
        assertEquals(setOf(81L, 82L), sessionLeaves.keys)
        assertEquals(ordinaryStart, sessionLeaves.getValue(81).startAt)
        assertEquals(20, sessionLeaves.getValue(81).minutes)
        assertEquals(0, sessionLeaves.getValue(81).creditedMinutes)
        assertEquals(cloudStart, sessionLeaves.getValue(82).startAt)
        assertEquals(30, sessionLeaves.getValue(82).minutes)
        assertEquals(0, sessionLeaves.getValue(82).creditedMinutes)
        assertEquals(30, creditedDay.games.single().timedShares.single().minutes)
        assertTrue(creditedDay.games.single().sessions.isEmpty())

        val cloudActivity = historyCloudActivity(days, readerConfigured = true)
        assertTrue(cloudActivity.recovered.isEmpty())
        assertEquals(listOf(82L), cloudActivity.timed.map { it.session.id })
        assertEquals("2026-10-15", cloudActivity.timed.single().date)
    }

    @Test
    fun openSession_countsTowardItsDayAndGameTotals() {
        val open = session(
            id = 1,
            appId = 10,
            startAt = atUtc(2026, 7, 25, 15, 0),
            minutes = 42,
            open = true,
        )

        val result = groupHistory(
            sessions = listOf(open),
            games = listOf(game(10, "Game X")),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals(42, result.minutesPlayed)
        val gameGroup = result.games.single()
        assertEquals(42, gameGroup.minutesPlayed)
        assertTrue(gameGroup.sessions.single().open)
    }

    @Test
    fun dayTotal_equalsSumOfItsSessions_notTheStoredProgressTotal() {
        val day = "2026-07-25"
        val sessions = listOf(
            session(1, appId = 10, startAt = atUtc(2026, 7, 25, 15, 0), minutes = 30),
            session(2, appId = 20, startAt = atUtc(2026, 7, 25, 20, 0), minutes = 45),
        )
        // The stored totals (100 / 999) deliberately disagree with the sessions (75 / 45) — a
        // sync that lands just after local midnight can cause this; the header must reflect the
        // sessions shown, not the poll-time-bucketed DayProgress counters.
        val progress = DayProgress(date = day, minutesPlayed = 100, goalMinutesPlayed = 999, questMet = true)

        val result = groupHistory(
            sessions = sessions,
            games = listOf(game(10, "Game X"), game(20, "Game Y", isGoal = true)),
            dailyProgress = listOf(progress),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals(75, result.minutesPlayed)
        assertEquals(0, result.goalMinutesPlayed)
        assertEquals(999L, result.activity?.storedFocusMinutes)
        assertEquals(true, result.questMet)
    }

    @Test
    fun visibleFocusRequiresCreditTimeEvidenceAndDoesNotReplaceStoredFocus() {
        val day = "2026-07-29"
        val sessions = listOf(
            session(1, appId = 10, startAt = atUtc(2026, 7, 29, 10, 0), minutes = 153),
        )
        val progress = DayProgress(date = day, minutesPlayed = 153, goalMinutesPlayed = 255, questMet = true)

        val result = groupHistory(
            sessions = sessions,
            games = listOf(game(10, "Focus Game", isGoal = true)),
            dailyProgress = listOf(progress),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals(153, result.minutesPlayed)
        assertEquals(0, result.goalMinutesPlayed)
        assertEquals(255L, result.activity?.storedFocusMinutes)
    }

    @Test
    fun historicalFocusSubtotalDoesNotFollowLaterFocusFlagChanges() {
        val day = "2026-07-29"
        val session = session(1, appId = 10, startAt = atUtc(2026, 7, 29, 10, 0), minutes = 60)
        val progress = DayProgress(day, minutesPlayed = 60, goalMinutesPlayed = 0, questMet = false)

        fun grouped(isGoal: Boolean) = groupHistory(
            sessions = listOf(session),
            games = listOf(game(10, "Game", isGoal = isGoal)),
            dailyProgress = listOf(progress),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        val whenPlayed = grouped(isGoal = false)
        val afterMarkedFocus = grouped(isGoal = true)

        listOf(whenPlayed, afterMarkedFocus).forEach { historicalDay ->
            assertEquals(60, historicalDay.minutesPlayed)
            assertEquals(0, historicalDay.goalMinutesPlayed)
            assertEquals(60L, historicalDay.activity?.storedMinutes)
            assertEquals(0L, historicalDay.activity?.storedFocusMinutes)
        }
    }

    @Test
    fun dayWithProgressButNoSessions_stillAppears() {
        val progress = DayProgress(date = "2026-07-20", minutesPlayed = 0, goalMinutesPlayed = 0, questMet = false)

        val days = groupHistory(
            sessions = emptyList(),
            games = emptyList(),
            dailyProgress = listOf(progress),
            achievementUnlocks = emptyList(),
            zone = zone,
        )

        val result = days.single()
        assertEquals("2026-07-20", result.date)
        assertEquals(0, result.minutesPlayed)
        assertEquals(0, result.goalMinutesPlayed)
        assertEquals(false, result.questMet)
        assertTrue(!result.evidenceOnly)
        assertTrue(result.games.isEmpty())
        assertTrue(result.gameThumbnails.games.isEmpty())
    }

    @Test
    fun datedUnlocksWithoutPlayAppearBothBeforeAndBetweenSessionDates() {
        val days = groupHistory(
            sessions = listOf(
                session(1, 10, atUtcDate("2026-07-20"), 12),
                session(2, 10, atUtcDate("2026-07-25"), 15),
            ),
            games = listOf(game(10, "Known")),
            dailyProgress = emptyList(),
            achievementUnlocks = listOf(
                unlock(10, "old", "2020-03-12"),
                unlock(99, "middle", "2026-07-22"),
                AchievementUnlockSummary(10, null, 0),
            ),
            zone = zone,
        )

        assertEquals(listOf("2026-07-25", "2026-07-22", "2026-07-20", "2020-03-12"), days.map { it.date })
        val unlockDays = days.filter { it.evidenceOnly }
        assertEquals(listOf(99L, 10L), unlockDays.map { it.achievements.unlocks.single().appId })
        assertEquals(listOf(null, "Known"), unlockDays.map { it.achievements.unlocks.single().gameName })
        unlockDays.forEach {
            assertEquals(null, it.minutesPlayed)
            assertEquals(null, it.goalMinutesPlayed)
            assertEquals(null, it.questMet)
            assertTrue(it.games.isEmpty())
            assertTrue(it.expandable)
        }
        assertEquals(null, days.first().questMet)
    }

    @Test
    fun sessionForUnknownGame_fallsBackToAppIdLabel() {
        val session = session(1, appId = 999, startAt = atUtc(2026, 7, 25, 12, 0), minutes = 10)

        val result = groupHistory(
            sessions = listOf(session),
            games = emptyList(),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals("App 999", result.games.single().name)
    }

    @Test
    fun exactlyFiveUnlocks_showsFiveIconsAndNoOverflow() {
        val day = "2026-07-25"
        val unlocks = (1..5).map { unlock(appId = it.toLong(), icon = "icon$it", day = day) }

        val result = groupHistory(
            sessions = emptyList(),
            games = emptyList(),
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = unlocks,
            zone = zone,
        ).single()

        assertEquals(5, result.achievements.iconUrls.size)
        assertEquals(0, result.achievements.overflowCount)
    }

    @Test
    fun sixUnlocks_showsFiveIconsPlusCorrectOverflowCount() {
        val day = "2026-07-25"
        val unlocks = (1..6).map { unlock(appId = it.toLong(), icon = "icon$it", day = day) }

        val result = groupHistory(
            sessions = emptyList(),
            games = emptyList(),
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = unlocks,
            zone = zone,
        ).single()

        assertEquals(5, result.achievements.iconUrls.size)
        assertEquals(1, result.achievements.overflowCount)
    }

    @Test
    fun fivePlayedGames_showsFiveThumbnailsInExpandedGameOrder() {
        val day = "2026-07-25"
        val sessions = (1L..5L).map { appId ->
            session(
                id = appId,
                appId = appId,
                startAt = atUtc(2026, 7, 25, appId.toInt(), 0),
                minutes = appId.toInt() * 10,
            )
        }

        val result = groupHistory(
            sessions = sessions,
            games = (1L..5L).map { game(it, "Game $it") },
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), result.gameThumbnails.games.map { it.appId })
        assertEquals(0, result.gameThumbnails.overflowCount)
    }

    @Test
    fun sixPlayedGames_showsFiveThumbnailsAndCorrectOverflowCount() {
        val day = "2026-07-25"
        val sessions = (1L..6L).map { appId ->
            session(
                id = appId,
                appId = appId,
                startAt = atUtc(2026, 7, 25, appId.toInt(), 0),
                minutes = appId.toInt() * 10,
            )
        }

        val result = groupHistory(
            sessions = sessions,
            games = (1L..6L).map { game(it, "Game $it") },
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), result.gameThumbnails.games.map { it.appId })
        assertEquals(1, result.gameThumbnails.overflowCount)
    }

    @Test
    fun noUnlocks_producesEmptyThumbnailRow() {
        val day = "2026-07-25"

        val result = groupHistory(
            sessions = emptyList(),
            games = emptyList(),
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = emptyList(),
            zone = zone,
        ).single()

        assertTrue(result.achievements.iconUrls.isEmpty())
        assertEquals(0, result.achievements.overflowCount)
    }

    @Test
    fun unlockFromGameNotPlayedThatDay_stillAppearsInTheRow() {
        // The player finished nothing that day, but an achievement unlocked retroactively/idle.
        val day = "2026-07-25"
        val unlocks = listOf(unlock(appId = 42, icon = "icon42", day = day))

        val result = groupHistory(
            sessions = emptyList(),
            games = listOf(game(42, "Untouched Today")),
            dailyProgress = listOf(DayProgress(day, 0, 0, false)),
            achievementUnlocks = unlocks,
            zone = zone,
        ).single()

        assertTrue(result.games.isEmpty())
        assertEquals(listOf("icon42"), result.achievements.iconUrls)
    }

    @Test
    fun historyWindowCutoff_isTheLocalDayBoundary_notNowMinusNTimes24Hours() {
        val today = LocalDate.of(2026, 7, 30)

        val cutoff = historyWindowCutoffMillis(windowDays = 30, today = today, zone = zone)

        // 30-day window ending today includes the 29-days-ago boundary, i.e. starts on Jul 1.
        val expected = today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(expected, cutoff)
    }

    private fun atUtc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun session(
        id: Long,
        appId: Long,
        startAt: Long,
        minutes: Int,
        open: Boolean = false,
    ) = PlaySession(id = id, appId = appId, startAt = startAt, minutes = minutes, open = open)

    private fun game(appId: Long, name: String, isGoal: Boolean = false) =
        LibraryGame(appId = appId, name = name, iconUrl = "icon-$appId", playtimeForever = 0, isGoal = isGoal)

    private fun unlock(appId: Long, icon: String, day: String) =
        AchievementUnlockSummary(appId = appId, iconUrl = icon, unlockedAt = atUtcDate(day))

    private fun atUtcDate(isoDate: String): Long =
        LocalDate.parse(isoDate).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
}

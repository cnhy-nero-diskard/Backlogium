package com.example.backlogium.domain

import com.example.backlogium.gamification.AchievementInput
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RuleConfig
import java.time.LocalDate
import java.time.ZoneId

data class UndatedXp(val playtimeXp: Long, val achievementXp: Long) {
    val totalXp: Long get() = playtimeXp + achievementXp
}

data class XpAccounting(val undated: UndatedXp, val updating: Boolean)

/** Current-rule XP allocated to activity dates, with the no-date portion kept separate. */
data class DailyXpSeries(val byDate: Map<LocalDate, Long>, val undated: UndatedXp) {
    val totalXp: Long = byDate.values.sum() + undated.totalXp

    fun xpOn(date: LocalDate): Long = byDate[date] ?: 0L
}

internal data class DatedXpUnlock(val achievement: AchievementInput, val unlockedAt: Long?)

/** XP-bearing inputs only, captured together before replaying any dates. */
internal data class DailyXpLedger(
    val gameOffsets: Map<Long, Long>,
    val completionistMinutes: Map<Long, Int?>,
    val sessions: List<SessionCredit>,
    val contributions: List<ContributionCredit>,
    val timedShares: List<TimedShareCredit>,
    val allocations: List<DatedAllocationCredit>,
    val recipes: List<RecipeCredit>,
    val unlocks: List<DatedXpUnlock>,
)

internal fun attributeDailyXp(ledger: DailyXpLedger, zone: ZoneId, rules: RuleConfig): DailyXpSeries {
    val safeRules = rules.coercedToSafeCeilings()
    val trackedByGame = PlaytimeReadProjector.creditedMinutesByGame(
        ledger.contributions, ledger.sessions, ledger.timedShares,
    )
    val dated = PlaytimeReadProjector.datedCreditedTotals(
        ledger.sessions, ledger.timedShares, ledger.allocations, ledger.recipes,
        zone, LocalDate.MIN, LocalDate.MAX,
    )
    val datedMinutesByGame = mutableMapOf<Long, Long>()
    for (day in dated) {
        for ((appId, minutes) in day.minutesByGame) {
            datedMinutesByGame.merge(appId, minutes, Long::plus)
        }
    }
    // Canonical dated credit already includes each placed recovery minute once. What's left of
    // the authorized quantity has no date, regardless of what was stored for daily quests.
    for ((appId, minutes) in datedMinutesByGame) {
        check(minutes <= trackedByGame.getOrDefault(appId, 0)) { "Dated playtime exceeds credited minutes for app $appId" }
    }
    val runningTracked = trackedByGame.mapValues { (appId, minutes) ->
        minutes - datedMinutesByGame.getOrDefault(appId, 0)
    }.toMutableMap()

    fun cumulativeXp(appId: Long, trackedMinutes: Long): Long {
        // Match the updater's session input bound and its clamp after adding the game's offsets.
        val maximum = Int.MAX_VALUE.toLong()
        val minutes = (ledger.gameOffsets.getOrDefault(appId, 0) + trackedMinutes.coerceAtMost(maximum))
            .coerceIn(0, maximum).toInt()
        return Gamification.gameXp(minutes, ledger.completionistMinutes[appId], safeRules)
    }

    val runningXp = (trackedByGame.keys + ledger.gameOffsets.keys).associateWith { appId ->
        cumulativeXp(appId, runningTracked.getOrDefault(appId, 0))
    }.toMutableMap()
    val undatedPlaytimeXp = runningXp.values.sum()
    val xpByDate = mutableMapOf<LocalDate, Long>()
    for (day in dated) {
        xpByDate[day.date] = day.minutesByGame.entries.sumOf { (appId, minutes) ->
            val totalMinutes = runningTracked.getValue(appId) + minutes
            runningTracked[appId] = totalMinutes
            val totalXp = cumulativeXp(appId, totalMinutes)
            val previousXp = runningXp.getValue(appId)
            runningXp[appId] = totalXp
            totalXp - previousXp
        }
    }

    var undatedAchievementXp = 0L
    val unlocksByDate = ledger.unlocks.groupBy { unlock ->
        unlock.unlockedAt?.takeIf { it > 0 }?.let { PlaytimeReadProjector.sessionDate(it, zone) }
    }
    for ((date, unlocks) in unlocksByDate) {
        val xp = Gamification.achievementXp(unlocks.map { it.achievement }, safeRules)
        if (date == null) undatedAchievementXp = xp else xpByDate.merge(date, xp, Long::plus)
    }
    return DailyXpSeries(xpByDate, UndatedXp(undatedPlaytimeXp, undatedAchievementXp))
}

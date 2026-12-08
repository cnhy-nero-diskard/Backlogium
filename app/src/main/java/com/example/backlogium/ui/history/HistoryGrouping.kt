package com.example.backlogium.ui.history

import com.example.backlogium.data.repo.AchievementUnlockSummary
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.data.repo.SessionCloudContribution
import com.example.backlogium.data.repo.ContributionState
import com.example.backlogium.domain.DailyActivity
import com.example.backlogium.domain.DailyActivityGame
import com.example.backlogium.domain.PlaytimeActivity
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.domain.sumProvenance
import com.example.backlogium.ui.components.RecoveryExplanationKind
import com.example.backlogium.ui.components.RecoveryWindowShare
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Achievement thumbnails cap per day header before collapsing into a "+N" badge. */
const val HISTORY_ACHIEVEMENT_CAP = 5

/** Game thumbnails use the same compact five-item cap as the achievement row. */
const val HISTORY_GAME_THUMBNAIL_CAP = HISTORY_ACHIEVEMENT_CAP

/** One session as the History tree renders it — a leaf under a [HistoryGameGroup]. */
data class HistorySessionUi(
    val id: Long,
    val startAt: Long,
    /** Tracked session minutes shown beside its approximate clock time. */
    val minutes: Int,
    val open: Boolean,
    val cloudContribution: SessionCloudContribution = SessionCloudContribution(),
    /** Portion of [minutes] counted in this date's totals; funded shares use their own frozen dates. */
    val creditedMinutes: Int = minutes,
    val creditedProvenance: PlaytimeProvenance = PlaytimeProvenance.legacy(creditedMinutes.toLong(), cloudContribution),
    val provenance: PlaytimeProvenance = creditedProvenance,
)

/** A frozen-date share of a timestamped session, displayed separately from unknown-time activity. */
data class HistoryTimedShareUi(
    val sessionId: Long,
    val minutes: Int,
    /** The share's Focus credit under its frozen eligibility. */
    val goalMinutes: Int,
    val provenance: PlaytimeProvenance = PlaytimeProvenance(steamMinutes = minutes.toLong()),
)

internal fun SessionCloudContribution.hasRecordedContribution(): Boolean =
    recoveredSharedPlay == ContributionState.FULL || recoveredSharedPlay == ContributionState.PARTIAL ||
        timingInformedSteamPlay == ContributionState.FULL || timingInformedSteamPlay == ContributionState.PARTIAL

data class HistoryContribution(val date: String, val game: HistoryGameGroup, val session: HistorySessionUi)

data class HistoryCloudActivity(
    val recovered: List<HistoryContribution>,
    val timed: List<HistoryContribution>,
) {
    val hasContributions: Boolean get() = recovered.isNotEmpty() || timed.isNotEmpty()
}

/** A dual-fact session appears in both lists; only already visible games are included. */
fun historyCloudActivity(days: List<HistoryDayGroup>, readerConfigured: Boolean): HistoryCloudActivity {
    if (!readerConfigured) return HistoryCloudActivity(emptyList(), emptyList())
    val visible = days.flatMap { day -> day.games.flatMap { game ->
        game.sessions.map { session -> HistoryContribution(day.date, game, session) }
    } }
    return HistoryCloudActivity(
        recovered = visible.filter { it.session.cloudContribution.recoveredSharedPlay == ContributionState.FULL ||
            it.session.cloudContribution.recoveredSharedPlay == ContributionState.PARTIAL },
        timed = visible.filter { it.session.cloudContribution.timingInformedSteamPlay == ContributionState.FULL ||
            it.session.cloudContribution.timingInformedSteamPlay == ContributionState.PARTIAL },
    )
}

/** A game played on a given day, holding that day's sessions for that game. */
data class HistoryGameGroup(
    val appId: Long,
    val name: String,
    val iconUrl: String,
    val minutesPlayed: Int,
    val sessions: List<HistorySessionUi>,
    /** Dated unknown-time allocations for this game, with no fabricated clock boundaries. */
    val allocations: List<HistoryAllocationUi> = emptyList(),
    /** Funded timed shares credited to this date, separate from the host session's unlinked remainder. */
    val timedShares: List<HistoryTimedShareUi> = emptyList(),
    val recordedMinutes: Long = minutesPlayed.toLong(),
    val detailAvailable: Boolean = true,
) {
    val provenance: PlaytimeProvenance get() =
        (sessions.map { it.creditedProvenance } + timedShares.map { it.provenance } +
            allocations.map { it.provenance }).sumProvenance()
    val estimatedMinutes: Int get() = provenance.estimatedMinutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

/** A day header's achievement row: up to [HISTORY_ACHIEVEMENT_CAP] icons, plus any overflow count. */
data class HistoryAchievements(
    val iconUrls: List<String?>,
    val overflowCount: Int,
    val unlocks: List<HistoryUnlockUi> = emptyList(),
)

data class HistoryUnlockUi(val appId: Long, val name: String?, val gameName: String?)

/** A day header's game thumbnails, capped before collapsing into a "+N" badge. */
data class HistoryGameThumbnails(
    val games: List<HistoryGameGroup> = emptyList(),
    val overflowCount: Int = 0,
)

/**
 * How a dated unknown-time allocation was derived; drives its honest `!` copy. These leaves
 * deliberately have no start/end or open state — the allocation is a day fact, not a session.
 */
enum class HistoryAllocationMethod {
    SINGLE_DAY_ESTIMATE,
    MULTI_DAY_ESTIMATE,
    KNOWN_TARGETED_DATE,
    EVIDENCE_INFORMED,
}

/**
 * The frozen observation window a dated estimate's residual came from. Dates and zone are the
 * allocation's stored (frozen) facts, never re-derived from the device clock at render time.
 */
data class HistoryAllocationWindow(
    val windowStartDate: LocalDate,
    val windowEndDate: LocalDate,
    val zone: String? = null,
    /** The window's recovered residual total (the whole R distributed over the window). */
    val totalMinutes: Int,
)

/** One dated unknown-time allocation as the History tree renders it — a leaf under a game group. */
data class HistoryAllocationUi(
    val placementId: String,
    val appId: Long,
    val date: LocalDate,
    val minutes: Int,
    val method: HistoryAllocationMethod,
    val window: HistoryAllocationWindow = HistoryAllocationWindow(date, date, null, minutes),
    /** Focus eligibility at credit time; null remains unknown rather than using today's Focus set. */
    val goalAtCredit: Boolean? = null,
    val contributionId: String = placementId,
    val provenance: PlaytimeProvenance = PlaytimeProvenance(
        steamMinutes = minutes.toLong(),
        estimatedMinutes = when (method) {
            HistoryAllocationMethod.SINGLE_DAY_ESTIMATE, HistoryAllocationMethod.MULTI_DAY_ESTIMATE -> minutes.toLong()
            else -> 0L
        },
    ),
) {
    init {
        require(minutes > 0) { "allocation leaves only carry positive shares" }
    }
}

/** Only multi-day slices of the same recovery can span credited dates in one explanation. */
private data class RecoveryGroup(
    val contributionId: String,
    val window: HistoryAllocationWindow,
    val method: HistoryAllocationMethod,
    val creditedDate: LocalDate?,
)

fun recoveryShares(allocations: List<HistoryAllocationUi>): List<RecoveryWindowShare> =
    allocations.filter { it.method != HistoryAllocationMethod.EVIDENCE_INFORMED }.sortedWith(
        compareBy<HistoryAllocationUi> { it.window.windowStartDate }
            .thenBy { it.date }
            .thenBy { it.window.zone.orEmpty() }
            .thenBy { it.placementId },
    ).groupBy { allocation ->
        RecoveryGroup(
            allocation.contributionId,
            allocation.window,
            allocation.method,
            allocation.date.takeUnless { allocation.method == HistoryAllocationMethod.MULTI_DAY_ESTIMATE },
        )
    }.map { (share, slices) ->
        RecoveryWindowShare(
            kind = when (share.method) {
                HistoryAllocationMethod.SINGLE_DAY_ESTIMATE -> RecoveryExplanationKind.SINGLE_DAY_ESTIMATE
                HistoryAllocationMethod.MULTI_DAY_ESTIMATE -> RecoveryExplanationKind.MULTI_DAY_ESTIMATE
                HistoryAllocationMethod.KNOWN_TARGETED_DATE -> RecoveryExplanationKind.KNOWN_TARGETED_DATE
                HistoryAllocationMethod.EVIDENCE_INFORMED -> error("Timed evidence uses the placement explanation")
            },
            creditedDate = share.creditedDate,
            windowStart = share.window.windowStartDate,
            windowEnd = share.window.windowEndDate,
            zone = share.window.zone,
            windowTotalMinutes = share.window.totalMinutes,
            shareMinutes = slices.sumOf { it.minutes },
        )
    }

/** One day of history: its games (and their sessions), its totals, and its achievement row. */
data class HistoryDayGroup(
    val date: String,
    /** Null on an unlock-only date; recorded zero remains zero. */
    val minutesPlayed: Int?,
    /** Frozen Focus credit for listed play, or stored Focus minutes on a progress-only day. */
    val goalMinutesPlayed: Int?,
    val questMet: Boolean?,
    val games: List<HistoryGameGroup>,
    val gameThumbnails: HistoryGameThumbnails = HistoryGameThumbnails(),
    val achievements: HistoryAchievements,
    /** Minutes on this day that came from unknown-time allocations. */
    val estimatedMinutes: Int = 0,
    val activity: DailyActivity? = null,
    val attributedXp: Long? = null,
) {
    val evidenceOnly: Boolean get() = minutesPlayed == null
    val expandable: Boolean get() = games.isNotEmpty() || achievements.unlocks.isNotEmpty()
    val provenance: PlaytimeProvenance get() = games.map { it.provenance }.sumProvenance()
}

/** The two presentation groups used to frame the History timeline. */
data class HistorySections(
    val today: HistoryDayGroup?,
    val earlier: List<HistoryDayGroup>,
)

/**
 * Splits the already date-ordered timeline without changing its contents or order. A missing
 * current day is meaningful: the remaining rows are still explicitly framed as earlier history.
 */
fun historySections(days: List<HistoryDayGroup>, today: String): HistorySections = HistorySections(
    today = days.firstOrNull { it.date == today },
    earlier = days.filterNot { it.date == today },
)

/** Render an ISO local-date key without changing the date used for attribution or grouping. */
fun formatHistoryDate(date: String, locale: Locale = Locale.getDefault()): String = runCatching {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .format(LocalDate.parse(date))
}.getOrDefault(date)

/** Local-day epoch bounds shared by History and Analytics; the end is exclusive. */
data class HistoryWindowBounds(
    val startInclusiveMillis: Long,
    val endExclusiveMillis: Long,
)

/**
 * Joins sessions, the library, per-day progress, and achievement unlocks into the day → game →
 * session tree the History screen renders (regroup-history design).
 *
 * Pure and zone-parameterized so it is fully unit-testable without Android/Room: callers pass the
 * device zone in production and a fixed zone in tests.
 *
 * Key decisions this function encodes:
 * - A session's unlinked legacy remainder belongs to the **local date of its `startAt`** — a
 *   midnight-crossing session remainder sits entirely on the day it began. Funded timed shares are
 *   separate dated facts and follow their frozen credited dates instead.
 * - A dated unknown-time allocation belongs to its **frozen [HistoryAllocationUi.date]** — the
 *   canonical date key the sync credits it to; it is never re-attributed by the screen's zone.
 * - A day header's total is the **sum of the session remainders, frozen timed shares and
 *   allocations grouped beneath it**. Its visible Focus subtotal includes only frozen timed shares
 *   and allocations whose credit-time eligibility is true; unlinked/legacy session minutes are not
 *   assigned historical Focus membership from today's game flags. [DayProgress]'s stored Focus
 *   total remains a separate fact on [DailyActivity]. Timestamped session leaves retain full
 *   tracked minutes as metadata, but those minutes are not added again to the totals. Daily
 *   progress is credited to the same session-start/allocated date by the sync worker; recomputing
 *   totals from the grouped activity keeps them internally consistent with each other and with
 *   what the breakdown actually shows. [DayProgress] still supplies `questMet`, which remains
 *   authoritative for streaks.
 * - Days with [DayProgress] but no sessions or allocations still produce a (session-less) day
 *   group; days with allocations but neither sessions nor progress still appear and expand.
 * - Achievement unlocks are matched to a day by the local date of `unlockedAt`, across every game
 *   — not just the games played that day — since an achievement can unlock retroactively or from
 *   idle progress.
 */
fun groupHistory(
    sessions: List<PlaySession>,
    games: List<LibraryGame>,
    dailyProgress: List<DayProgress>,
    achievementUnlocks: List<AchievementUnlockSummary>,
    zone: ZoneId = ZoneId.systemDefault(),
    sessionActivities: List<PlaytimeActivity.TimestampedSession> = emptyList(),
    allocations: List<HistoryAllocationUi> = emptyList(),
    windowStartDate: String? = null,
    windowEndDate: String? = null,
    accountId: String = "",
): List<HistoryDayGroup> {
    val nameById = games.associate { it.appId to it.name }
    val iconById = games.associate { it.appId to it.iconUrl }
    val progressByDate = dailyProgress.associateBy { it.date }
    val projectedSessionIds = sessionActivities.mapTo(mutableSetOf()) { it.id }
    val sessionsByDate = mutableMapOf<String, MutableList<HistorySessionUi>>()
    val timedSharesByDate = mutableMapOf<String, MutableList<HistoryTimedShareUi>>()
    val rawSessionsById = sessions.associateBy { it.id }
    val sessionAppById = sessionActivities.associate { it.id to it.appId } +
        sessions.associate { it.id to it.appId }

    // Raw rows remain only as the metadata source for timestamped session leaves. Their full
    // minutes are never used for dated totals once a canonical session projection is available.
    sessions.filterNot { it.id in projectedSessionIds }.forEach { session ->
        sessionsByDate.getOrPut(localDate(session.startAt, zone), ::mutableListOf) += HistorySessionUi(
            id = session.id,
            startAt = session.startAt,
            minutes = session.minutes,
            open = session.open,
            cloudContribution = session.cloudContribution,
        )
    }
    sessionActivities.forEach { activity ->
        val hostDate = localDate(activity.startAt, zone)
        val hostIsInWindow = (windowStartDate == null || hostDate >= windowStartDate) &&
            (windowEndDate == null || hostDate <= windowEndDate)
        if (hostIsInWindow) {
            val cloudContribution = rawSessionsById[activity.id]?.cloudContribution
                ?: SessionCloudContribution()
            sessionsByDate.getOrPut(hostDate, ::mutableListOf) += HistorySessionUi(
                id = activity.id,
                startAt = activity.startAt,
                minutes = activity.minutes,
                open = activity.open,
                cloudContribution = cloudContribution,
                creditedMinutes = activity.unlinkedMinutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                creditedProvenance = activity.unlinkedProvenance,
                provenance = activity.provenance,
            )
        }
        activity.fundedShares.forEach shareLoop@{ share ->
            val date = requireNotNull(share.creditedDate) {
                "funded share ${share.contributionId} has no frozen credited date"
            }.toString()
            if ((windowStartDate != null && date < windowStartDate) ||
                (windowEndDate != null && date > windowEndDate)
            ) return@shareLoop
            timedSharesByDate.getOrPut(date, ::mutableListOf) += HistoryTimedShareUi(
                sessionId = activity.id,
                minutes = share.minutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                goalMinutes = if (share.goalAtCredit == true) {
                    share.minutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                } else {
                    0
                },
                provenance = share.provenance,
            )
        }
    }
    val allocationsByDate = allocations.groupBy { it.date.toString() }
    val achievementsByDate = achievementUnlocks.filter { it.unlockedAt > 0 }
        .groupBy { localDate(it.unlockedAt, zone) }

    val allDates = (sessionsByDate.keys + timedSharesByDate.keys + progressByDate.keys +
        allocationsByDate.keys + achievementsByDate.keys)
        .filter { date ->
            (windowStartDate == null || date >= windowStartDate) &&
                (windowEndDate == null || date <= windowEndDate)
        }.sortedDescending()

    return allDates.map { date ->
        val daySessions = sessionsByDate[date].orEmpty()
        val dayTimedShares = timedSharesByDate[date].orEmpty()
        val dayAllocations = allocationsByDate[date].orEmpty()
        val progress = progressByDate[date]
        val unlocksForDay = achievementsByDate[date].orEmpty().sortedBy { it.unlockedAt }

        val sessionsByGame = daySessions.groupBy { session ->
            sessionAppById[session.id] ?: error("missing app id for session ${session.id}")
        }
        val timedSharesByGame = dayTimedShares.groupBy { share ->
            sessionAppById[share.sessionId] ?: error("missing app id for session ${share.sessionId}")
        }
        val allocationsByGame = dayAllocations.groupBy { it.appId }
        val gameGroups = (sessionsByGame.keys + timedSharesByGame.keys + allocationsByGame.keys)
            .map { appId ->
                val sessionsForGame = sessionsByGame[appId].orEmpty()
                val timedSharesForGame = timedSharesByGame[appId].orEmpty()
                val allocationsForGame = allocationsByGame[appId].orEmpty()
                val recorded = sessionsForGame.sumOf { it.creditedMinutes.toLong() } +
                    timedSharesForGame.sumOf { it.minutes.toLong() } +
                    allocationsForGame.sumOf { it.minutes.toLong() }
                HistoryGameGroup(
                    appId = appId,
                    name = nameById[appId] ?: "App $appId",
                    iconUrl = iconById[appId] ?: "",
                    minutesPlayed = recorded.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    recordedMinutes = recorded,
                    detailAvailable = appId in nameById,
                    sessions = sessionsForGame.sortedBy { it.startAt },
                    timedShares = timedSharesForGame.sortedBy { it.sessionId },
                    allocations = allocationsForGame.sortedWith(
                        compareBy<HistoryAllocationUi> { it.window.windowStartDate }
                            .thenBy { it.window.windowEndDate }
                            .thenBy { it.placementId },
                    ),
                )
            }
            .sortedWith(
                compareByDescending<HistoryGameGroup> { it.recordedMinutes }
                    .thenBy { it.name }
                    .thenBy { it.appId },
            )
        val activity = DailyActivity(
            date = LocalDate.parse(date),
            accountId = accountId,
            games = gameGroups.map { game ->
                DailyActivityGame(game.appId, nameById[game.appId], game.recordedMinutes, game.detailAvailable)
            },
            storedMinutes = progress?.minutesPlayed?.toLong(),
            questMet = progress?.questMet,
            storedFocusMinutes = progress?.goalMinutesPlayed?.toLong(),
        )
        val visibleFocusMinutes = dayTimedShares.sumOf { it.goalMinutes.toLong() } +
            dayAllocations.filter { it.goalAtCredit == true }.sumOf { it.minutes.toLong() }

        HistoryDayGroup(
            date = date,
            minutesPlayed = if (gameGroups.isEmpty()) progress?.minutesPlayed
                else activity.recordedMinutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            goalMinutesPlayed = if (gameGroups.isEmpty()) progress?.goalMinutesPlayed
                else visibleFocusMinutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            activity = activity.takeUnless { gameGroups.isEmpty() && progress == null },
            questMet = progress?.questMet,
            games = gameGroups,
            gameThumbnails = HistoryGameThumbnails(
                games = gameGroups.take(HISTORY_GAME_THUMBNAIL_CAP),
                overflowCount = (gameGroups.size - HISTORY_GAME_THUMBNAIL_CAP).coerceAtLeast(0),
            ),
            achievements = HistoryAchievements(
                iconUrls = unlocksForDay.take(HISTORY_ACHIEVEMENT_CAP).map { it.iconUrl },
                overflowCount = (unlocksForDay.size - HISTORY_ACHIEVEMENT_CAP).coerceAtLeast(0),
                unlocks = if (gameGroups.isEmpty()) unlocksForDay.map {
                    HistoryUnlockUi(it.appId, it.name, nameById[it.appId])
                } else emptyList(),
            ),
            estimatedMinutes = gameGroups.sumOf { it.provenance.estimatedMinutes }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
    }
}

private fun localDate(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toString()

/**
 * Epoch millis for the start of the local day [windowDays] ago (inclusive) — the History screen's
 * session/achievement query cutoff.
 *
 * Computed at the local day boundary rather than `now - windowDays * 24h`: the latter anchors to
 * the current time-of-day, so the oldest day in the window would be partial (e.g. a 30-day window
 * opened at 3pm would only include play after 3pm on day 30). A day-boundary cutoff makes every day
 * in the window whole, including the oldest.
 */
fun historyWindowCutoffMillis(windowDays: Int, today: LocalDate, zone: ZoneId): Long {
    require(windowDays > 0) { "windowDays must be positive, was $windowDays" }
    return historyWindowBounds(
        start = today.minusDays((windowDays - 1).toLong()),
        endInclusive = today,
        zone = zone,
    ).startInclusiveMillis
}

/**
 * Epoch bounds for complete local days from [start] through [endInclusive]. The exclusive upper
 * bound keeps a session starting at the next local midnight out of the selected window.
 */
fun historyWindowBounds(
    start: LocalDate,
    endInclusive: LocalDate,
    zone: ZoneId,
): HistoryWindowBounds {
    require(!endInclusive.isBefore(start)) {
        "endInclusive must not be before start"
    }
    return HistoryWindowBounds(
        startInclusiveMillis = start.atStartOfDay(zone).toInstant().toEpochMilli(),
        endExclusiveMillis = endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
    )
}

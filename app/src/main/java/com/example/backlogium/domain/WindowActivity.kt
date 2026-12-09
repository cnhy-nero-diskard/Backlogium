package com.example.backlogium.domain

import com.example.backlogium.data.repo.AnalyticsEvidenceBounds
import com.example.backlogium.data.repo.DatedActivityLedgerSnapshot
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.SessionRepository
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** One represented day of a window: its credited minutes, their evidence, and the stored quest outcome. */
data class WindowActivityDay(
    val date: LocalDate,
    val minutes: Int,
    val provenance: PlaytimeProvenance,
    /** Stored daily quest outcome, or null when no outcome was recorded for this date. */
    val questMet: Boolean?,
)

/**
 * A window's play activity read from one ledger generation.
 *
 * The single derivation behind Analytics' window figures and the player profile's tracked record,
 * so the two cannot disagree on shared-game presence, recovery allocations, clipping, or undated credit.
 * Undated (pending date-unknown) credit never reaches [days]: it has no date to fall inside.
 */
data class WindowActivity(
    val window: AnalyticsWindow,
    /**
     * Represented dates: the window through today, clipped to the first tracked date so days before
     * tracking began are not presented as inactivity. Null when no supported date intersects it.
     */
    val bounds: AnalyticsWindowBounds?,
    val earliestTrackedDate: LocalDate?,
    /** One entry per represented day, including zero-minute days, oldest first. */
    val days: List<WindowActivityDay>,
    val ledger: DatedActivityLedgerSnapshot,
) {
    val trackedMinutes: Int get() = days.sumOf { it.minutes }
    val activeDays: Int get() = days.count { it.minutes > 0 }
    val questMetDays: Int get() = days.count { it.questMet == true }
    val provenance: PlaytimeProvenance get() = days.map { it.provenance }.sumProvenance()
}

/**
 * Summarise [ledger] over [window]'s represented dates. Pure, so both consumers and their tests
 * reach the same answer from the same snapshot.
 */
fun windowActivity(
    window: AnalyticsWindow,
    today: LocalDate,
    ledger: DatedActivityLedgerSnapshot,
    dailyProgress: List<DayProgress>,
): WindowActivity {
    val bounds = window.resolveActivityBounds(today, ledger.earliestCanonicalActivityDate)
    return WindowActivity(window, bounds, ledger.earliestCanonicalActivityDate, activityDays(bounds, ledger, dailyProgress), ledger)
}

/** One entry per date in [bounds], including zero-minute days, oldest first. */
private fun activityDays(
    bounds: AnalyticsWindowBounds?,
    ledger: DatedActivityLedgerSnapshot,
    dailyProgress: List<DayProgress>,
): List<WindowActivityDay> {
    val totalsByDate = ledger.selected.associateBy { it.date }
    val progressByDate = dailyProgress.mapNotNull { progress ->
        runCatching { LocalDate.parse(progress.date) }.getOrNull()?.let { date -> date to progress }
    }.toMap()
    return bounds?.dates().orEmpty().map { date ->
        WindowActivityDay(
            date = date,
            minutes = totalsByDate[date]?.minutes?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
            provenance = totalsByDate[date]?.provenanceByGame?.values.orEmpty().sumProvenance(),
            questMet = progressByDate[date]?.questMet,
        )
    }
}

/** Everything Backlogium has tracked: active and quest-met days from the first tracked date through today. */
data class TrackedRecord(
    val since: LocalDate,
    val activeDays: Int,
    val questMetDays: Int,
)

/**
 * Summarise [ledger] from its first tracked date through [today], with the same per-day rules as
 * every window. Null when nothing has been tracked yet, so no caller presents zero days as a result.
 */
fun trackedRecord(
    today: LocalDate,
    ledger: DatedActivityLedgerSnapshot,
    dailyProgress: List<DayProgress>,
): TrackedRecord? {
    val since = ledger.earliestCanonicalActivityDate?.takeUnless { it.isAfter(today) } ?: return null
    val days = activityDays(AnalyticsWindowBounds(since, today), ledger, dailyProgress)
    return TrackedRecord(since, days.count { it.minutes > 0 }, days.count { it.questMet == true })
}

/**
 * The earliest date a tracked-record read reaches back to: Steam's public launch. Nothing
 * Backlogium tracks can predate it, so the ledger's own coverage floor always lies inside.
 */
private val TRACKING_FLOOR: LocalDate = LocalDate.of(2003, 9, 12)

/**
 * Reads a window's ledger and stored quest outcomes and summarises them with [windowActivity].
 *
 * The query covers the window through today in full; the coherent ledger snapshot supplies the
 * canonical floor that clips the represented dates. [withInsights] adds what only Analytics shows —
 * the comparable previous period and bounded session/achievement evidence — to the same snapshot.
 */
class WindowActivityUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val profileRepository: ProfileRepository,
) {
    fun observe(
        account: String?,
        zone: ZoneId,
        today: LocalDate,
        window: AnalyticsWindow,
        withInsights: Boolean = false,
    ): Flow<WindowActivity> = combine(
        ledger(account, zone, today, window, withInsights),
        profileRepository.dailyProgress,
    ) { ledger, dailyProgress -> windowActivity(window, today, ledger, dailyProgress) }

    /** The player's whole tracked history through [today], from the same ledger as every window. */
    fun observeSinceTrackingBegan(zone: ZoneId, today: LocalDate): Flow<TrackedRecord?> = combine(
        ledger(account = null, zone, AnalyticsWindowBounds(TRACKING_FLOOR, today), comparisonBounds = null, withInsights = false),
        profileRepository.dailyProgress,
    ) { ledger, dailyProgress -> trackedRecord(today, ledger, dailyProgress) }

    private fun ledger(
        account: String?,
        zone: ZoneId,
        today: LocalDate,
        window: AnalyticsWindow,
        withInsights: Boolean,
    ): Flow<DatedActivityLedgerSnapshot> {
        val bounds = window.resolveActivityBounds(today)
            ?: return flowOf(DatedActivityLedgerSnapshot(emptyList(), emptyMap(), emptyList()))
        // A current calendar month/year is only elapsed-to-date, so compare the same elapsed
        // subrange in the prior period rather than a full month/year against a partial one.
        // When the elapsed day-count does not fit in the prior period, or tracking began inside
        // either range, omit the previous-period headline and fall back.
        val comparisonBounds = if (withInsights) window.comparablePreviousBounds(today) else null
        return ledger(account, zone, bounds, comparisonBounds, withInsights)
    }

    private fun ledger(
        account: String?,
        zone: ZoneId,
        bounds: AnalyticsWindowBounds,
        comparisonBounds: AnalyticsWindowBounds?,
        withInsights: Boolean,
    ): Flow<DatedActivityLedgerSnapshot> {
        val evidenceStart = minOf(bounds.start, comparisonBounds?.start ?: bounds.start)
        fun LocalDate.startMillis() = atStartOfDay(zone).toInstant().toEpochMilli()
        return sessionRepository.datedActivityLedgerSnapshot(
            zone = zone,
            startDateInclusive = bounds.start,
            endDateExclusive = bounds.endInclusive.plusDays(1),
            historyBefore = bounds.start,
            previousStartDateInclusive = comparisonBounds?.start,
            previousEndDateExclusive = comparisonBounds?.endInclusive?.plusDays(1),
            analyticsEvidenceBounds = if (!withInsights) null else AnalyticsEvidenceBounds(
                sessionStartInclusiveMillis = bounds.start.startMillis(),
                sessionEndExclusiveMillis = bounds.endInclusive.plusDays(1).startMillis(),
                achievementAccount = account,
                achievementStartInclusiveMillis = evidenceStart.startMillis(),
                achievementEndExclusiveMillis = bounds.endInclusive.plusDays(1).startMillis(),
            ),
        )
    }
}

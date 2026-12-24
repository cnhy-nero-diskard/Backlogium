package com.example.backlogium.domain

import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The pure placement half of missed-playtime recovery.
 *
 * [SessionDiffer] stays the sole quantity authority: it owns the high-water mark and the positive
 * per-game delta. This planner never reads Steam or a clock; the caller injects the authorized
 * delta, the observation window, the recovery zone, the evaluation date and whatever validated
 * timing evidence it has, and receives one plan describing where those already-authorized minutes
 * belong — as timestamped sessions, as dated unknown-time allocations, or as pending date-unknown
 * quantity.
 *
 * It has no Android, Room or network dependency so every branch is unit-testable, and it never
 * invents quantity: `creditedMinutes` always equals the injected authorized total. All sums and
 * ranges use wider checked arithmetic and reject unrepresentable values instead of wrapping.
 */

/** Which observer produced a piece of timing evidence. Local timing outranks cloud; estimates are never evidence. */
enum class PlaytimeEvidenceSource { LOCAL, CLOUD, ESTIMATE }

/** How a positive dated share was attributed, preserved so uncertainty survives restart and export. */
enum class PlaytimeAllocationMethod {
    /** Timed placement whose minutes stay with the persisted session's frozen start date. */
    EVIDENCE_INFORMED,

    /** A single eligible date between two same-or-consecutive-day observations. */
    SINGLE_DAY_ESTIMATE,

    /** An observation window spanning several recovery dates before evidence exclusions. */
    MULTI_DAY_ESTIMATE,

    /** A supplied targeted play instant established the activity date but no usable start. */
    KNOWN_TARGETED_DATE,

    /** Steam-authorized quantity retained without a valid calendar date yet. */
    PENDING_DATE_UNKNOWN,
}

/** Why authorized minutes could not be dated yet. */
enum class PlaytimePendingReason {
    /** The recovery window was inverted or otherwise had no valid calendar window. */
    INVERTED_WINDOW,
    /** No prior usable observation was available to normalize a baseline date. */
    NO_BASELINE_WINDOW,
}

/** Whether a placement is fresh earned credit or retroactive recovery. */
enum class PlaytimePlacementProvenance { SYNC, RETROACTIVE_PLAY }

enum class PlaytimeDiagnosticCode {
    WRONG_APP,
    WRONG_ACCOUNT,
    STALE_GENERATION,
    CLOUD_WITHOUT_ACTIVE_IDENTITY,
    ESTIMATE_NOT_VALID,
    INCOMPLETE_GAP,
    GAP_ABOVE_TOLERANCE,
    EMPTY_INTERVAL,
    OUTSIDE_WINDOW,
    UNBALANCED_FULL_COVERAGE,
    INVERTED_WINDOW,
    TARGET_OUTSIDE_WINDOW,
    REPLAN_PENDING,
}

val PlaytimeDiagnosticCode.isEvidenceRejection: Boolean
    get() = this == PlaytimeDiagnosticCode.WRONG_APP ||
        this == PlaytimeDiagnosticCode.WRONG_ACCOUNT ||
        this == PlaytimeDiagnosticCode.STALE_GENERATION ||
        this == PlaytimeDiagnosticCode.CLOUD_WITHOUT_ACTIVE_IDENTITY ||
        this == PlaytimeDiagnosticCode.ESTIMATE_NOT_VALID ||
        this == PlaytimeDiagnosticCode.INCOMPLETE_GAP ||
        this == PlaytimeDiagnosticCode.GAP_ABOVE_TOLERANCE ||
        this == PlaytimeDiagnosticCode.EMPTY_INTERVAL

data class PlaytimeDiagnostic(val code: PlaytimeDiagnosticCode, val detail: String = "")

/** A cumulative Steam range `(fromMinutes, toMinutes]`; the stable contribution identity derives from it. */
data class PlaytimeQuantityRange(val fromMinutes: Int, val toMinutes: Int) {
    init {
        require(fromMinutes >= 0) { "fromMinutes must not be negative" }
        require(fromMinutes <= toMinutes) { "toMinutes must not precede fromMinutes" }
        require(toMinutes <= Int.MAX_VALUE) { "cumulative range overflows Int" }
    }

    val authorizedMinutes: Int get() = toMinutes - fromMinutes
}

/**
 * Derived from account, app, baseline epoch and cumulative range — never from a poll timestamp or an
 * autoincrement row, so a contribution can be identified exactly once across retries and export.
 */
data class PlaytimeContributionId(
    val account: String,
    val appId: Long,
    val baselineEpoch: Long,
    val quantityRange: PlaytimeQuantityRange,
) {
    init { require(account.isNotBlank()) { "account must not be blank" } }

    val authorizedMinutes: Int get() = quantityRange.authorizedMinutes

    fun canonical(): String =
        "$account|$appId|$baselineEpoch|${quantityRange.fromMinutes}|${quantityRange.toMinutes}"
}

/**
 * One validated-candidate timing interval for a game. The planner still validates identity,
 * generation, ordering and gap tolerance; passing a value here is a candidate claim, not authority.
 * [account] is required on every validated candidate — a missing or foreign account is rejected.
 */
data class PlaytimeTimingEvidence(
    val evidenceId: String,
    val appId: Long,
    val account: String? = null,
    val readerIdentity: CloudReaderIdentity? = null,
    val source: PlaytimeEvidenceSource = PlaytimeEvidenceSource.LOCAL,
    val startAt: Long,
    val endAt: Long,
    /** An interior coverage gap, bridged only while within the request tolerance. */
    val gapFromAt: Long? = null,
    val gapRecoveredAt: Long? = null,
)

/** A span already funded by another cumulative contribution; subtracted before placement. */
data class ConsumedPlaytimeSpan(val startAt: Long, val endAt: Long) {
    init { require(endAt >= startAt) { "consumed span must not be inverted" } }
}

/** A positive share of minutes on one frozen local date. Zero shares are never representable. */
data class DatedAllocation(
    val date: LocalDate,
    val minutes: Int,
    val method: PlaytimeAllocationMethod,
) : Comparable<DatedAllocation> {
    init { require(minutes > 0) { "dated allocations store only positive shares" } }

    override fun compareTo(other: DatedAllocation): Int = date.compareTo(other.date)
}

/**
 * Minutes placed against one usable interval. A timed session is atomic by its persisted start
 * date (steam-sync/cloud specs): the whole share stays on [date], never fractionalized across the
 * dates the interval happens to cross.
 */
data class TimedPlacement(
    val evidenceIds: List<String>,
    val source: PlaytimeEvidenceSource,
    val startAt: Long,
    val endAt: Long,
    val minutes: Int,
    val date: LocalDate,
)

/** Placements that share one session row, chronologically, optionally extending an open one. */
data class TimedSession(
    val placements: List<TimedPlacement>,
    val extends: SessionDiffer.OpenSession? = null,
) {
    val startAt: Long get() = extends?.startAt ?: placements.first().startAt
    val endAt: Long get() = placements.last().endAt
    val addedMinutes: Int get() = placements.sumOf { it.minutes }
    val hasEstimate: Boolean get() = placements.any { it.source == PlaytimeEvidenceSource.ESTIMATE }
}

/** The leading elements that follow one another without a gap. */
internal fun <T> List<T>.contiguousPrefix(startAt: (T) -> Long, endAt: (T) -> Long): List<T> {
    if (isEmpty()) return this
    val count = 1 + zipWithNext().takeWhile { (previous, next) -> endAt(previous) == startAt(next) }.size
    return take(count)
}

/** Minutes the reporting-step rule places in one session span. */
internal data class ReportingStep(val startAt: Long, val endAt: Long, val minutes: Int)

data class PendingDateUnknown(val minutes: Int, val reason: PlaytimePendingReason)

/** Everything the caller needs to persist one game's recovered placement. */
data class PlaytimeAttributionPlan(
    val contributionId: PlaytimeContributionId?,
    val account: String,
    val appId: Long,
    val baselineEpoch: Long,
    /** Total quantity this plan accounts for: new delta plus any retained pending quantity. */
    val authorizedMinutes: Int,
    val zone: ZoneId,
    val provenance: PlaytimePlacementProvenance,
    val sessionActions: List<SessionDiffer.SessionAction>,
    val timedPlacements: List<TimedPlacement>,
    val residual: ResidualDateRecipe?,
    val pending: PendingDateUnknown?,
    val diagnostics: List<PlaytimeDiagnostic>,
    /**
     * The span [sessionActions] funded when the reporting-step rule chose it; null means the
     * observation window itself, as for an ordinary short-gap session.
     */
    val sessionSpan: ConsumedPlaytimeSpan? = null,
    /** The open session that a reporting step in [timedPlacements] directly follows and extends. */
    val extendedSession: SessionDiffer.OpenSession? = null,
) {
    init {
        require(authorizedMinutes >= 0) { "authorizedMinutes must not be negative" }
        require(creditedMinutes == authorizedMinutes) {
            "attribution lost quantity: credited $creditedMinutes of $authorizedMinutes"
        }
    }

    val sessionMinutes: Int get() = sessionActions.sumOf { it.addedMinutes }
    val timedMinutes: Int get() = timedPlacements.sumOf { it.minutes }
    val residualMinutes: Int get() = residual?.totalMinutes ?: 0
    val pendingMinutes: Int get() = pending?.minutes ?: 0

    /** Exactly the injected authorized total, by construction. */
    val creditedMinutes: Int get() = sessionMinutes + timedMinutes + residualMinutes + pendingMinutes

    val rejectedEvidenceCount: Int get() = diagnostics.count { it.code.isEvidenceRejection }

    /** Frozen local dates this plan credits. Journals a long window; prefer [residualPage] for paging. */
    fun changedDates(): Set<LocalDate> = buildSet {
        sessionActions
            .filter { it.addedMinutes > 0 }
            .forEach { add(Instant.ofEpochMilli(it.startAt).atZone(zone).toLocalDate()) }
        timedPlacements.forEach { add(it.date) }
        residual?.let { addAll(PlaytimeAllocationRecipes.positiveAllocations(it).map { it.date }) }
    }

    /**
     * The sessions that hold [timedPlacements]. A reporting step and the evidence it touches are
     * one session; every other placement keeps its own.
     */
    fun timedSessions(): List<TimedSession> {
        if (timedPlacements.firstOrNull()?.source != PlaytimeEvidenceSource.ESTIMATE) {
            return timedPlacements.map { TimedSession(listOf(it)) }
        }
        val chain = timedPlacements.contiguousPrefix({ it.startAt }, { it.endAt })
        return listOf(TimedSession(chain, extendedSession)) +
            timedPlacements.drop(chain.size).map { TimedSession(listOf(it)) }
    }

    fun residualAllocations(): List<DatedAllocation> =
        residual?.let { PlaytimeAllocationRecipes.positiveAllocations(it) }.orEmpty()

    /** Bounded projection over a long residual recipe; never materializes the whole window. */
    fun residualPage(pageIndex: Int, pageSize: Int): List<DatedAllocation> =
        residual?.let { PlaytimeAllocationRecipes.page(it, pageIndex, pageSize) }.orEmpty()
}

/**
 * All the caller knows when it asks where authorized minutes belong. The quantity comes from
 * [SessionDiffer]; everything else is evidence or context the planner may not infer itself.
 */
data class PlaytimeRecoveryRequest(
    val account: String,
    val appId: Long,
    val baselineEpoch: Long,
    /** Positive Steam-authorized delta computed by the existing differ this commit. */
    val authorizedDeltaMinutes: Int,
    /** Already-authorized minutes retained from a prior inverted-window commit, awaiting a valid window. */
    val unplacedPendingMinutes: Int = 0,
    /** Prior usable observation instant (normalized baseline boundary); null when unbaselined. */
    val previousObservationAt: Long? = null,
    /** This reading's observation instant, in epoch millis. */
    val recoveryObservedAt: Long,
    /** Recovery reading's device zone, frozen for the resulting date keys. */
    val zone: ZoneId,
    /** Original previous zone, retained for diagnostics only. */
    val previousZone: ZoneId? = null,
    /** The current calendar date at evaluation; the committer supplies actual today. */
    val evaluationDate: LocalDate? = null,
    /** Cumulative high-water before the *new* delta, when known, so a stable contribution ID can be derived. */
    val priorHighWaterMinutes: Int? = null,
    /**
     * The existing contribution a pending/replan placement belongs to. Pending quantity was already
     * authorized elsewhere and is never folded into a freshly derived identity.
     */
    val existingContributionId: PlaytimeContributionId? = null,
    /** Candidate open session the existing differ would otherwise extend. */
    val priorOpenSession: SessionDiffer.OpenSession? = null,
    /** Validated-candidate local/cloud timing evidence. */
    val evidence: List<PlaytimeTimingEvidence> = emptyList(),
    /** Spans already funded by another contribution; subtracted before placement. */
    val consumedSpans: List<ConsumedPlaytimeSpan> = emptyList(),
    /** Active cloud reader fence; cloud evidence must match it exactly. */
    val activeReaderIdentity: CloudReaderIdentity? = null,
    val gapToleranceMillis: Long = PlaytimeAttributionPlanner.DEFAULT_GAP_TOLERANCE_MILLIS,
    /** True when the clock moved backwards or the window is otherwise unusable. */
    val clockAnomalous: Boolean = false,
    /** A known publication-delay conflict invalidates the ordinary short-gap estimate. */
    val publicationDelayConflict: Boolean = false,
    /**
     * A targeted fetch's supplied play instant. It must lie inside the previous..recovery window,
     * except that the reporting-step rule accepts one up to a step before it: the retries of a
     * targeted check move the previous observation past the end of play.
     */
    val knownPlayInstantAt: Long? = null,
    /** This game's recorded play, which a reporting-step session must not overlap. */
    val recordedPlay: List<ConsumedPlaytimeSpan> = emptyList(),
    /** The whole increase Steam reported, when this request places only part of it. */
    val reportedIncreaseMinutes: Int? = null,
    /** Where already-placed evidence from the same increase begins, when there is any. */
    val placedEvidenceStartAt: Long? = null,
) {
    init {
        require(account.isNotBlank()) { "account must not be blank" }
        require(authorizedDeltaMinutes >= 0) { "authorizedDeltaMinutes must not be negative" }
        require(unplacedPendingMinutes >= 0) { "unplacedPendingMinutes must not be negative" }
        require(gapToleranceMillis >= 0L) { "gapToleranceMillis must not be negative" }
        require(authorizedDeltaMinutes == 0 || unplacedPendingMinutes == 0) {
            "a retained-pending replan must be its own request with no new delta; the caller loops instead"
        }
        require(unplacedPendingMinutes == 0 || existingContributionId != null) {
            "retained pending quantity needs its existing contribution identity; it cannot be re-authorized"
        }
    }
}

/** Translate cloud coverage without claiming unknown tails or transition-only estimates. */
internal fun CloudPresenceInterval.toRecoveryEvidence(
    account: String,
    activeIdentity: CloudReaderIdentity?,
    windowEnd: Long,
): PlaytimeTimingEvidence? {
    if (appId <= 0L) return null
    val rawEnd = endAt ?: windowEnd.takeIf { ongoing } ?: return null
    val confirmedEnd = when (coverage) {
        CloudCoverageState.CONTINUOUS -> rawEnd
        CloudCoverageState.OBSERVED_UNTIL -> observedUntil ?: return null
        CloudCoverageState.UNKNOWN, CloudCoverageState.LEGACY_TRANSITIONS -> return null
    }.coerceAtMost(rawEnd)
    if ((coverageLapseFrom == null) != (coverageLapseRecoveredAt == null)) return null
    if (confirmedEnd <= startAt) return null
    return PlaytimeTimingEvidence(
        evidenceId = "cloud:$appId:$startAt:$confirmedEnd:${coverageLapseFrom ?: 0}:${coverageLapseRecoveredAt ?: 0}",
        appId = appId,
        account = account,
        readerIdentity = activeIdentity,
        source = PlaytimeEvidenceSource.CLOUD,
        startAt = startAt,
        endAt = confirmedEnd,
        gapFromAt = coverageLapseFrom,
        gapRecoveredAt = coverageLapseRecoveredAt,
    )
}

object PlaytimeAttributionPlanner {

    /** Maximum window for an ordinary same-date estimate, including the boundary. */
    const val SHORT_GAP_MILLIS: Long = 30L * 60 * 1000

    /** How much play Steam can report at once. Observed, not documented by Valve. */
    private const val REPORTING_STEP_MINUTES: Long = 30L

    private const val MINUTE_MILLIS: Long = 60_000L

    /** Marks a stored share the reporting-step rule placed, in its structured evidence identity. */
    const val REPORTING_STEP_EVIDENCE_ID = "step"

    val DEFAULT_GAP_TOLERANCE_MILLIS: Long = CloudPresencePlaytimePlacement.DEFAULT_GAP_TOLERANCE_MILLIS

    internal fun qualifiesForOrdinaryEstimate(
        previous: Long?,
        observedAt: Long,
        zone: ZoneId,
        minutes: Int,
        clockAnomalous: Boolean,
    ): Boolean {
        if (previous == null || clockAnomalous || observedAt < previous) return false
        val elapsed = observedAt - previous
        return elapsed in 0..SHORT_GAP_MILLIS &&
            minutes.toLong() <= ceilMinutes(elapsed) + 1L &&
            localDate(observedAt, zone) == localDate(previous, zone)
    }

    /**
     * Steam can report about [REPORTING_STEP_MINUTES] of play at once, so an increase between two
     * close checks can exceed the time between them by one step. Kept apart from
     * [qualifiesForOrdinaryEstimate], which also decides whether the cloud is asked for real times.
     */
    internal fun qualifiesForReportingStep(
        previous: Long,
        observedAt: Long,
        zone: ZoneId,
        increaseMinutes: Long,
    ): Boolean {
        val elapsed = observedAt - previous
        return elapsed in 0..SHORT_GAP_MILLIS &&
            increaseMinutes <= ceilMinutes(elapsed) + REPORTING_STEP_MINUTES + 1L &&
            localDate(observedAt, zone) == localDate(previous, zone)
    }

    /**
     * The reporting-step rule: place up to [leftoverMinutes] in one session that ends at the
     * best-known end of play and goes back only as far as the minutes need, never across local
     * midnight, the game's earlier recorded play, or more than one step before the window.
     *
     * @return null when the rule doesn't apply or no whole minute fits.
     */
    internal fun placeReportingStep(
        previous: Long,
        observedAt: Long,
        zone: ZoneId,
        increaseMinutes: Long,
        leftoverMinutes: Int,
        evidenceStartAt: Long?,
        knownEndAt: Long?,
        recordedPlay: List<ConsumedPlaytimeSpan>,
    ): ReportingStep? {
        if (leftoverMinutes <= 0 ||
            !qualifiesForReportingStep(previous, observedAt, zone, increaseMinutes)
        ) return null
        val end = evidenceStartAt
            ?: knownEndAt?.takeIf { it in (previous - SHORT_GAP_MILLIS)..observedAt }
            ?: observedAt
        val floor = maxOf(
            localDate(observedAt, zone).atStartOfDay(zone).toInstant().toEpochMilli(),
            minOf(previous, end) - (REPORTING_STEP_MINUTES + 1L) * MINUTE_MILLIS,
            recordedPlay.filter { it.startAt < end }.maxOfOrNull { it.endAt } ?: Long.MIN_VALUE,
        )
        val minutes = minOf(leftoverMinutes.toLong(), (end - floor) / MINUTE_MILLIS).toInt()
        if (minutes <= 0) return null
        return ReportingStep(startAt = end - minutes * MINUTE_MILLIS, endAt = end, minutes = minutes)
    }

    fun plan(request: PlaytimeRecoveryRequest): PlaytimeAttributionPlan {
        val total = checkedTotalMinutes(
            delta = request.authorizedDeltaMinutes,
            pending = request.unplacedPendingMinutes,
        )
        request.existingContributionId?.let { identity ->
            require(identity.account == request.account && identity.appId == request.appId &&
                identity.baselineEpoch == request.baselineEpoch
            ) {
                "existing contribution identity must match the request's account/app/epoch"
            }
            require(identity.authorizedMinutes == total) {
                "existing contribution funded quantity ${identity.authorizedMinutes} does not match the total $total"
            }
        }
        val contributionId = contributionIdentity(request)
        val diagnostics = mutableListOf<PlaytimeDiagnostic>()

        if (total == 0) {
            return emptyPlan(request, contributionId, diagnostics)
        }

        val previous = request.previousObservationAt
        val inverted = request.clockAnomalous || (previous != null && request.recoveryObservedAt < previous)
        if (previous == null || inverted) {
            diagnostics += PlaytimeDiagnostic(
                code = PlaytimeDiagnosticCode.INVERTED_WINDOW,
                detail = "previous=$previous recovery=${request.recoveryObservedAt} anomalous=${request.clockAnomalous}",
            )
            return PlaytimeAttributionPlan(
                contributionId = contributionId,
                account = request.account,
                appId = request.appId,
                baselineEpoch = request.baselineEpoch,
                authorizedMinutes = total,
                zone = request.zone,
                provenance = PlaytimePlacementProvenance.RETROACTIVE_PLAY,
                sessionActions = emptyList(),
                timedPlacements = emptyList(),
                residual = null,
                pending = PendingDateUnknown(
                    minutes = total,
                    reason = if (previous == null) PlaytimePendingReason.NO_BASELINE_WINDOW
                    else PlaytimePendingReason.INVERTED_WINDOW,
                ),
                diagnostics = diagnostics,
            )
        }

        val usableSpans = usableSpans(request, previous, diagnostics)
        if (request.unplacedPendingMinutes > 0) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.REPLAN_PENDING,
                "placing ${request.unplacedPendingMinutes} retained pending minute(s)",
            )
        }
        val evaluationDate = request.evaluationDate ?: localDate(request.recoveryObservedAt, request.zone)
        return datedPlan(request, contributionId, total, previous, usableSpans, evaluationDate, diagnostics)
    }

    /** Wider checked sum: an unrepresentable authorized total is rejected, never wrapped. */
    private fun checkedTotalMinutes(delta: Int, pending: Int): Int {
        val total = delta.toLong() + pending
        require(total <= Int.MAX_VALUE) {
            "authorized playtime sum $delta + $pending overflows Int"
        }
        return total.toInt()
    }

    private fun contributionIdentity(request: PlaytimeRecoveryRequest): PlaytimeContributionId? = when {
        request.existingContributionId != null -> request.existingContributionId
        request.unplacedPendingMinutes > 0 -> null
        request.priorHighWaterMinutes == null -> null
        request.authorizedDeltaMinutes <= 0 -> null
        else -> {
            val to = request.priorHighWaterMinutes.toLong() + request.authorizedDeltaMinutes
            require(to <= Int.MAX_VALUE) {
                "cumulative range ${request.priorHighWaterMinutes} + ${request.authorizedDeltaMinutes} overflows Int"
            }
            PlaytimeContributionId(
                account = request.account,
                appId = request.appId,
                baselineEpoch = request.baselineEpoch,
                quantityRange = PlaytimeQuantityRange(request.priorHighWaterMinutes, to.toInt()),
            )
        }
    }

    private fun emptyPlan(
        request: PlaytimeRecoveryRequest,
        contributionId: PlaytimeContributionId?,
        diagnostics: List<PlaytimeDiagnostic>,
    ) = PlaytimeAttributionPlan(
        contributionId = contributionId,
        account = request.account,
        appId = request.appId,
        baselineEpoch = request.baselineEpoch,
        authorizedMinutes = 0,
        zone = request.zone,
        provenance = PlaytimePlacementProvenance.SYNC,
        sessionActions = emptyList(),
        timedPlacements = emptyList(),
        residual = null,
        pending = null,
        diagnostics = diagnostics,
    )

    private fun datedPlan(
        request: PlaytimeRecoveryRequest,
        contributionId: PlaytimeContributionId?,
        total: Int,
        previous: Long,
        usableSpans: List<Span>,
        evaluationDate: LocalDate,
        diagnostics: MutableList<PlaytimeDiagnostic>,
    ): PlaytimeAttributionPlan {
        // A supplied target instant is only usable inside the valid previous..recovery window;
        // anything else keeps the conservative permitted fallback instead of inventing a date.
        val knownInstant = request.knownPlayInstantAt
        val effectiveKnown = if (knownInstant == null) null
        else if (knownInstant >= previous && knownInstant <= request.recoveryObservedAt) knownInstant
        else {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.TARGET_OUTSIDE_WINDOW,
                "known instant $knownInstant outside [$previous, ${request.recoveryObservedAt}]",
            )
            null
        }

        val playEnd = effectiveKnown ?: request.recoveryObservedAt
        val elapsed = playEnd - previous
        fun reportingStep(leftover: Int, evidenceStartAt: Long?): ReportingStep? =
            if (request.unplacedPendingMinutes > 0) null
            else placeReportingStep(
                previous = previous,
                observedAt = request.recoveryObservedAt,
                zone = request.zone,
                increaseMinutes = (request.reportedIncreaseMinutes ?: total).toLong(),
                leftoverMinutes = leftover,
                evidenceStartAt = evidenceStartAt,
                knownEndAt = knownInstant,
                recordedPlay = request.recordedPlay,
            )

        // The ordinary estimate never starts a supplied end-only target at the previous snapshot:
        // only a periodic observation (no known instant) takes that path. Without continuity
        // evidence a target gets a start from the reporting-step rule or stays clock-unknown.
        val guardOk = elapsed >= 0L && total.toLong() <= ceilMinutes(elapsed) + 1L
        val sessionMinutes = when {
            request.unplacedPendingMinutes > 0 || request.publicationDelayConflict || !guardOk -> 0
            request.knownPlayInstantAt == null && qualifiesForOrdinaryEstimate(
                previous, playEnd, request.zone, total, request.clockAnomalous,
            ) -> total
            // Continuity can preserve a session but cannot fund more than whole confirmed minutes.
            coveredBy(usableSpans, previous, playEnd) -> minOf(total.toLong(), elapsed / 60_000L).toInt()
            else -> 0
        }

        if (sessionMinutes > 0) {
            val priorOpen = request.priorOpenSession
            // A prior row starting a different calendar date may only be extended when validated
            // timing really continues it from its last increase; otherwise close it and open a
            // same-day interval so the old row cannot absorb an uncovered midnight.
            val priorStartsSameDate = priorOpen != null &&
                localDate(priorOpen.startAt, request.zone) == localDate(playEnd, request.zone)
            val extendable = priorOpen != null &&
                priorOpen.lastIncreaseAt >= previous &&
                (priorStartsSameDate ||
                    coveredBy(usableSpans, priorOpen.lastIncreaseAt, playEnd))
            // Play that continues an open session leaves no room for a step before it.
            val step = if (extendable) null else reportingStep(total - sessionMinutes, previous)
            val extendsPrior = extendable || step?.follows(priorOpen, request.zone) == true
            val placedMinutes = sessionMinutes + (step?.minutes ?: 0)
            val actions = sessionActions(
                appId = request.appId,
                previous = step?.startAt ?: previous,
                playEnd = playEnd,
                total = placedMinutes,
                priorOpen = priorOpen,
                extendable = extendsPrior,
            )
            // A session is atomic by its start date; a continuing prior row keeps that start,
            // including across midnight with trusted continuity.
            val sessionStartDate = if (extendsPrior) localDate(priorOpen!!.startAt, request.zone)
            else localDate(previous, request.zone)
            val residual = recoveryResidual(request, previous, usableSpans, total - placedMinutes, effectiveKnown, diagnostics)
            return PlaytimeAttributionPlan(
                contributionId = contributionId,
                account = request.account,
                appId = request.appId,
                baselineEpoch = request.baselineEpoch,
                authorizedMinutes = total,
                zone = request.zone,
                provenance = if (sessionStartDate.isBefore(evaluationDate))
                    PlaytimePlacementProvenance.RETROACTIVE_PLAY
                else provenanceFor(request, evaluationDate, emptyList(), residual),
                sessionActions = actions,
                timedPlacements = emptyList(),
                residual = residual,
                pending = null,
                diagnostics = diagnostics,
                sessionSpan = step?.let { ConsumedPlaytimeSpan(it.startAt, playEnd) },
            )
        }

        val (evidenceTimed, unplacedMinutes) = placeEvidence(request, usableSpans, total)
        val evidenceStartAt = listOfNotNull(
            evidenceTimed.minOfOrNull { it.startAt }, request.placedEvidenceStartAt,
        ).minOrNull()
        val step = reportingStep(unplacedMinutes, evidenceStartAt)
        val stepPlacement = step?.let {
            TimedPlacement(
                evidenceIds = listOf(REPORTING_STEP_EVIDENCE_ID),
                source = PlaytimeEvidenceSource.ESTIMATE,
                startAt = it.startAt,
                endAt = it.endAt,
                minutes = it.minutes,
                date = localDate(it.startAt, request.zone),
            )
        }
        val placed = listOfNotNull(stepPlacement) + evidenceTimed
        val residual = recoveryResidual(
            request, previous, usableSpans, unplacedMinutes - (step?.minutes ?: 0), effectiveKnown, diagnostics,
        )
        val provenance = provenanceFor(request, evaluationDate, placed, residual)
        val stepExtendsPrior = step?.follows(request.priorOpenSession, request.zone) == true

        if (step != null && evidenceStartAt == null) {
            return PlaytimeAttributionPlan(
                contributionId = contributionId,
                account = request.account,
                appId = request.appId,
                baselineEpoch = request.baselineEpoch,
                authorizedMinutes = total,
                zone = request.zone,
                provenance = provenance,
                sessionActions = sessionActions(
                    appId = request.appId,
                    previous = step.startAt,
                    playEnd = step.endAt,
                    total = step.minutes,
                    priorOpen = request.priorOpenSession,
                    extendable = stepExtendsPrior,
                ),
                timedPlacements = emptyList(),
                residual = residual,
                pending = null,
                diagnostics = diagnostics,
                sessionSpan = ConsumedPlaytimeSpan(step.startAt, step.endAt),
            )
        }

        // Fallback: the stale open row is closed at its last trustworthy boundary and supplies no
        // new minutes; the authorized delta becomes dated allocations instead of extending it.
        val actions = listOfNotNull(
            request.priorOpenSession?.takeUnless { stepExtendsPrior }?.let { prior ->
                SessionDiffer.SessionAction.Close(
                    appId = request.appId,
                    startAt = prior.startAt,
                    endAt = prior.lastIncreaseAt,
                )
            },
        )

        return PlaytimeAttributionPlan(
            contributionId = contributionId,
            account = request.account,
            appId = request.appId,
            baselineEpoch = request.baselineEpoch,
            authorizedMinutes = total,
            zone = request.zone,
            provenance = provenance,
            sessionActions = actions,
            timedPlacements = placed,
            residual = residual,
            pending = null,
            diagnostics = diagnostics,
            extendedSession = request.priorOpenSession?.takeIf { stepExtendsPrior },
        )
    }

    /** A row that began on another date keeps its credit there, so it can't take today's minutes. */
    private fun ReportingStep.follows(open: SessionDiffer.OpenSession?, zone: ZoneId): Boolean =
        open != null && open.lastIncreaseAt == startAt &&
            localDate(open.startAt, zone) == localDate(startAt, zone)

    private fun recoveryResidual(
        request: PlaytimeRecoveryRequest,
        previous: Long,
        usableSpans: List<Span>,
        residualMinutes: Int,
        effectiveKnown: Long?,
        diagnostics: MutableList<PlaytimeDiagnostic>,
    ): ResidualDateRecipe? {
        if (residualMinutes == 0) return null
        if (effectiveKnown == null) {
            return residualRecipe(request, previous, usableSpans, residualMinutes, diagnostics)
        }
        val date = localDate(effectiveKnown, request.zone)
        return ResidualDateRecipe(
            method = PlaytimeAllocationMethod.KNOWN_TARGETED_DATE,
            firstDate = date,
            lastDate = date,
            eligibleDateCount = 1,
            baseMinutes = residualMinutes,
            remainderCount = 0,
            totalMinutes = residualMinutes,
            excludedRanges = emptyList(),
        )
    }

    private fun provenanceFor(
        request: PlaytimeRecoveryRequest,
        evaluationDate: LocalDate,
        timed: List<TimedPlacement>,
        residual: ResidualDateRecipe?,
    ): PlaytimePlacementProvenance {
        if (request.unplacedPendingMinutes > 0) return PlaytimePlacementProvenance.RETROACTIVE_PLAY
        if (residual?.method == PlaytimeAllocationMethod.MULTI_DAY_ESTIMATE) {
            return PlaytimePlacementProvenance.RETROACTIVE_PLAY
        }
        // The whole plan is corrective if any attributed date is past: mixed-fresh separation is
        // the committer's staged operation, never this planner's per-row decision.
        val attributedDates = buildList {
            timed.forEach { add(it.date) }
            residual?.let { r ->
                if (r.method == PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE ||
                    r.method == PlaytimeAllocationMethod.KNOWN_TARGETED_DATE
                ) {
                    add(r.firstDate)
                }
            }
        }
        return if (attributedDates.isEmpty() || attributedDates.none { it.isBefore(evaluationDate) }) {
            PlaytimePlacementProvenance.SYNC
        } else {
            PlaytimePlacementProvenance.RETROACTIVE_PLAY
        }
    }

    private fun sessionActions(
        appId: Long,
        previous: Long,
        playEnd: Long,
        total: Int,
        priorOpen: SessionDiffer.OpenSession?,
        extendable: Boolean,
    ): List<SessionDiffer.SessionAction> {
        val actions = mutableListOf<SessionDiffer.SessionAction>()
        if (extendable) {
            val open = priorOpen!!
            val minutes = checkedExtendSum(open.minutes, total)
            actions += SessionDiffer.SessionAction.Extend(
                appId = appId,
                startAt = open.startAt,
                minutes = minutes,
                endAt = playEnd,
                addedMinutes = total,
            )
        } else {
            if (priorOpen != null) {
                actions += SessionDiffer.SessionAction.Close(
                    appId = appId,
                    startAt = priorOpen.startAt,
                    endAt = priorOpen.lastIncreaseAt,
                )
            }
            actions += SessionDiffer.SessionAction.Open(
                appId = appId,
                startAt = previous,
                endAt = playEnd,
                minutes = total,
            )
        }
        return actions
    }

    private fun checkedExtendSum(priorMinutes: Int, added: Int): Int {
        val sum = priorMinutes.toLong() + added
        require(sum <= Int.MAX_VALUE) { "extended session minutes overflow Int" }
        return sum.toInt()
    }

    /** Bounded proportional placement of the whole confirmed minutes among usable spans. */
    private fun placeEvidence(
        request: PlaytimeRecoveryRequest,
        usableSpans: List<Span>,
        total: Int,
        wholeMinutesPerSpan: Boolean = false,
    ): Pair<List<TimedPlacement>, Int> {
        if (usableSpans.isEmpty()) return emptyList<TimedPlacement>() to total

        val minuteMillis = BigInteger.valueOf(60_000L)
        val spanMillis = usableSpans.map {
            val duration = BigInteger.valueOf(it.endAt).subtract(BigInteger.valueOf(it.startAt))
            if (wholeMinutesPerSpan) (duration / minuteMillis) * minuteMillis else duration
        }
        val totalSpanMillis = spanMillis.fold(BigInteger.ZERO, BigInteger::add)
        if (totalSpanMillis.signum() <= 0) return emptyList<TimedPlacement>() to total

        val confirmedMinutes = (totalSpanMillis / minuteMillis).toLong()
        val evidenceMinutes = minOf(total.toLong(), confirmedMinutes).toInt()
        if (evidenceMinutes <= 0) return emptyList<TimedPlacement>() to total

        val allocations = largestRemainder(evidenceMinutes, spanMillis)
        val timed = usableSpans.zip(allocations)
            .filter { (_, minutes) -> minutes > 0 }
            .map { (span, minutes) ->
                TimedPlacement(
                    evidenceIds = span.evidenceIds,
                    source = span.source,
                    startAt = span.startAt,
                    endAt = span.endAt,
                    minutes = minutes,
                    date = localDate(span.startAt, request.zone),
                )
            }
        return timed to (total - timed.sumOf { it.minutes })
    }

    /** A legacy row has no funded window for residual recovery; re-date it only in full. */
    internal fun placeHistoricalSession(request: PlaytimeRecoveryRequest): List<TimedPlacement> {
        val previous = request.previousObservationAt ?: return emptyList()
        if (request.recoveryObservedAt <= previous) return emptyList()
        // Evidence-ID boundaries can split one continuously confirmed interval. Recover only the
        // fractional capacity needed to fund this session; never bridge a real gap, and leave
        // independently sufficient whole-minute capacity untouched.
        val usable = usableSpans(request, previous, mutableListOf())
        val normalizedSpans = normalizeWholeMinuteCapacity(
            usable, request.authorizedDeltaMinutes,
        )
        val (timed, remaining) = placeEvidence(
            request, normalizedSpans, request.authorizedDeltaMinutes,
            wholeMinutesPerSpan = true,
        )
        return if (remaining == 0) timed else emptyList()
    }

    private fun residualRecipe(
        request: PlaytimeRecoveryRequest,
        previous: Long,
        usableSpans: List<Span>,
        residualMinutes: Int,
        diagnostics: MutableList<PlaytimeDiagnostic>,
    ): ResidualDateRecipe {
        val previousDate = localDate(previous, request.zone)
        val recoveryDate = localDate(request.recoveryObservedAt, request.zone)
        val firstWindow = if (recoveryDate.isAfter(previousDate)) previousDate.plusDays(1) else recoveryDate
        val lastWindow = recoveryDate
        // Calendar arithmetic only — a ten-year window never materializes its date list here.
        val count = if (recoveryDate.isAfter(previousDate)) {
            val days = ChronoUnit.DAYS.between(previousDate, recoveryDate)
            require(days < Int.MAX_VALUE) { "recovery window exceeds a representable day count" }
            days.toInt()
        } else {
            1
        }
        var exclusions = fullyCoveredRanges(firstWindow, lastWindow, request.zone, usableSpans)
        var eligible = count - PlaytimeAllocationRecipes.excludedCount(exclusions)
        if (eligible <= 0) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.UNBALANCED_FULL_COVERAGE,
                "every window date claimed covered; falling back across the permitted window",
            )
            exclusions = emptyList()
            eligible = count
        }
        val base = residualMinutes / eligible
        val remainder = residualMinutes % eligible
        val method = if (count == 1) {
            PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE
        } else {
            PlaytimeAllocationMethod.MULTI_DAY_ESTIMATE
        }
        return ResidualDateRecipe(
            method = method,
            firstDate = firstWindow,
            lastDate = lastWindow,
            eligibleDateCount = eligible,
            baseMinutes = base,
            remainderCount = remainder,
            totalMinutes = residualMinutes,
            excludedRanges = exclusions,
        )
    }

    /**
     * Dates wholly covered by usable timing evidence, expressed as merged finite ranges derived
     * only from the evidence spans themselves (bounded work regardless of window length).
     *
     * Coverage is judged on the source-agnostic contiguous union: adjacent LOCAL/CLOUD fragments
     * that together span a whole day cover it, while a genuine uncovered gap still breaks it.
     */
    private fun fullyCoveredRanges(
        windowStart: LocalDate,
        windowEnd: LocalDate,
        zone: ZoneId,
        spans: List<Span>,
    ): List<ClosedRange<LocalDate>> {
        val contiguous = mergeContiguousByTime(spans)
        val ranges = contiguous.mapNotNull { span -> fullDateRange(span, windowStart, windowEnd, zone) }
        return PlaytimeAllocationRecipes.normalizeRanges(ranges)
    }

    /** Merge spans that touch or overlap, ignoring source, without ever bridging a real gap. */
    private fun mergeContiguousByTime(spans: List<Span>): List<Span> {
        val ordered = spans.sortedBy { it.startAt }
        val merged = mutableListOf<Span>()
        for (span in ordered) {
            val last = merged.lastOrNull()
            if (last != null && span.startAt <= last.endAt) {
                merged[merged.lastIndex] = Span(
                    startAt = last.startAt,
                    endAt = maxOf(last.endAt, span.endAt),
                    source = last.source,
                    evidenceIds = (last.evidenceIds + span.evidenceIds).distinct().sorted(),
                )
            } else {
                merged += span
            }
        }
        return merged
    }

    /**
     * Recover only the fractional whole-minute capacity needed by this historical placement.
     * Merges never bridge a real gap, and are attempted only while whole-minute capacity is below
     * the requested minutes. This lets contiguous fractional remainders combine across midnight
     * without coalescing date placements when the requested minutes are already supported.
     */
    private fun normalizeWholeMinuteCapacity(
        spans: List<Span>,
        requiredMinutes: Int,
    ): List<Span> {
        if (spans.isEmpty() || requiredMinutes <= 0) return spans
        val minuteMillis = BigInteger.valueOf(60_000L)
        val required = BigInteger.valueOf(requiredMinutes.toLong())
        val normalized = spans.sortedBy { it.startAt }.toMutableList()

        fun duration(span: Span): BigInteger =
            BigInteger.valueOf(span.endAt).subtract(BigInteger.valueOf(span.startAt))

        fun wholeMinuteCapacity(): BigInteger = normalized.fold(BigInteger.ZERO) { total, span ->
            total + duration(span) / minuteMillis
        }

        while (wholeMinuteCapacity() < required) {
            var bestStart = -1
            var bestEnd = -1
            var bestLength = Int.MAX_VALUE
            var runStart = 0
            while (runStart < normalized.size) {
                var runEnd = runStart + 1
                while (runEnd < normalized.size &&
                    normalized[runEnd].startAt <= normalized[runEnd - 1].endAt
                ) {
                    runEnd++
                }

                // A shortest adjacent window whose remainders total one minute gains capacity.
                // A window may include an already-whole-minute span: only the unspent remainders
                // create its additional capacity, and this loop runs only while funding is short.
                var windowEnd = runStart
                var fractionalMillis = BigInteger.ZERO
                for (windowStart in runStart until runEnd) {
                    while (windowEnd < runEnd && fractionalMillis < minuteMillis) {
                        val spanDuration = duration(normalized[windowEnd])
                        fractionalMillis += spanDuration.remainder(minuteMillis)
                        windowEnd++
                    }
                    if (fractionalMillis < minuteMillis) break
                    val windowLast = windowEnd - 1
                    val windowLength = windowLast - windowStart + 1
                    if (windowLength < bestLength ||
                        (windowLength == bestLength &&
                            (bestStart < 0 || normalized[windowStart].startAt < normalized[bestStart].startAt))
                    ) {
                        bestStart = windowStart
                        bestEnd = windowLast
                        bestLength = windowLength
                    }
                    val firstDuration = duration(normalized[windowStart])
                    fractionalMillis -= firstDuration.remainder(minuteMillis)
                }
                runStart = runEnd
            }

            if (bestStart < 0) break
            val mergedSpans = normalized.subList(bestStart, bestEnd + 1).toList()
            val merged = Span(
                startAt = mergedSpans.first().startAt,
                endAt = mergedSpans.maxOf { it.endAt },
                source = mergedSpans.minBy { it.source.ordinal }.source,
                evidenceIds = mergedSpans.flatMap { it.evidenceIds }.distinct().sorted(),
            )
            normalized.subList(bestStart, bestEnd + 1).clear()
            normalized.add(bestStart, merged)
        }
        return normalized
    }

    private fun fullDateRange(
        span: Span,
        windowStart: LocalDate,
        windowEnd: LocalDate,
        zone: ZoneId,
    ): ClosedRange<LocalDate>? {
        val first = localDate(span.startAt, zone)
        val startsInside = first.atStartOfDay(zone).toInstant().toEpochMilli() < span.startAt
        val firstFull = if (startsInside) first.plusDays(1) else first
        val last = localDate(span.endAt, zone)
        val endsInside = last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() > span.endAt
        val lastFull = if (endsInside) last.minusDays(1) else last
        if (lastFull.isBefore(firstFull)) return null
        val start = maxOf(firstFull, windowStart)
        val end = minOf(lastFull, windowEnd)
        if (end.isBefore(start)) return null
        return start..end
    }

    /** Validated, window-clipped, unioned, consumed-subtracted segments; gaps are never bridged. */
    private fun usableSpans(
        request: PlaytimeRecoveryRequest,
        previous: Long,
        diagnostics: MutableList<PlaytimeDiagnostic>,
    ): List<Span> {
        val windowEnd = request.recoveryObservedAt
        val candidates = request.evidence.flatMap { evidence ->
            validateEvidence(evidence, request, previous, windowEnd, diagnostics)
        }
        val unioned = unionSegments(candidates)
        val consumed = mergeConsumed(request.consumedSpans)
        val subtracted = unioned.flatMap { subtract(it, consumed) }.filter { it.endAt > it.startAt }
        return subtracted.sortedWith(
            compareBy<Span> { it.startAt }
                .thenBy { it.endAt }
                .thenBy { it.evidenceIds.firstOrNull().orEmpty() },
        )
    }

    private fun validateEvidence(
        evidence: PlaytimeTimingEvidence,
        request: PlaytimeRecoveryRequest,
        windowStart: Long,
        windowEnd: Long,
        diagnostics: MutableList<PlaytimeDiagnostic>,
    ): List<Span> {
        if (evidence.appId != request.appId) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.WRONG_APP,
                "evidence ${evidence.evidenceId} appId=${evidence.appId}",
            )
            return emptyList()
        }
        // Every validated candidate carries an explicit account and it must match the request.
        val account = evidence.account
        if (account == null || account != request.account) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.WRONG_ACCOUNT,
                "evidence ${evidence.evidenceId} account=${account ?: "missing"}",
            )
            return emptyList()
        }
        if (evidence.source == PlaytimeEvidenceSource.CLOUD) {
            if (request.activeReaderIdentity == null) {
                diagnostics += PlaytimeDiagnostic(
                    PlaytimeDiagnosticCode.CLOUD_WITHOUT_ACTIVE_IDENTITY,
                    "cloud evidence ${evidence.evidenceId} without an active reader fence",
                )
                return emptyList()
            }
            if (evidence.readerIdentity != request.activeReaderIdentity) {
                diagnostics += PlaytimeDiagnostic(
                    PlaytimeDiagnosticCode.STALE_GENERATION,
                    "evidence ${evidence.evidenceId} identity=${evidence.readerIdentity}",
                )
                return emptyList()
            }
        }
        if (evidence.source == PlaytimeEvidenceSource.ESTIMATE) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.ESTIMATE_NOT_VALID,
                "estimate evidence ${evidence.evidenceId} is not confirmed timing",
            )
            return emptyList()
        }
        if (evidence.endAt <= evidence.startAt) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.EMPTY_INTERVAL,
                "evidence ${evidence.evidenceId} [${evidence.startAt}, ${evidence.endAt})",
            )
            return emptyList()
        }
        val gapFrom = evidence.gapFromAt
        val gapTo = evidence.gapRecoveredAt
        if ((gapFrom == null) != (gapTo == null)) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.INCOMPLETE_GAP,
                "evidence ${evidence.evidenceId} has one-sided gap",
            )
            return emptyList()
        }
        if (gapFrom != null) {
            // Endpoint subtraction in wider arithmetic: raw Long subtraction could overflow.
            val gap = BigInteger.valueOf(gapTo!!).subtract(BigInteger.valueOf(gapFrom))
            if (gap.signum() < 0 || gap > BigInteger.valueOf(request.gapToleranceMillis)) {
                diagnostics += PlaytimeDiagnostic(
                    PlaytimeDiagnosticCode.GAP_ABOVE_TOLERANCE,
                    "evidence ${evidence.evidenceId} gap=$gap ms tolerance=${request.gapToleranceMillis}ms",
                )
                return emptyList()
            }
        }
        val start = maxOf(evidence.startAt, windowStart)
        val end = minOf(evidence.endAt, windowEnd)
        if (end <= start) {
            diagnostics += PlaytimeDiagnostic(
                PlaytimeDiagnosticCode.OUTSIDE_WINDOW,
                "evidence ${evidence.evidenceId} outside [$windowStart, $windowEnd]",
            )
            return emptyList()
        }
        // A sub-tolerance gap is a real uncovered cut: it subtracts from the usable duration and
        // breaks continuity. The gap is clipped to the clipped interval so an out-of-range gap can
        // never fabricate a segment beyond it.
        val gapClipped = gapFrom?.let { from ->
            val to = gapTo!!
            val clippedStart = maxOf(from, start)
            val clippedEnd = minOf(to, end)
            (clippedStart to clippedEnd).takeIf { it.second > it.first }
        }
        val segments = if (gapClipped == null) {
            listOf(start to end)
        } else {
            val (gapStart, gapEnd) = gapClipped
            listOfNotNull(
                (start to gapStart).takeIf { gapStart > start },
                (gapEnd to end).takeIf { gapEnd < end },
            )
        }
        return segments
            .filter { it.second > it.first }
            .map { (s, e) -> Span(s, e, evidence.source, listOf(evidence.evidenceId)) }
    }

    /**
     * Split overlapping evidence into per-boundary segments so an uncovered gap is never bridged
     * and a cloud span never claims local certainty outside the actual local portion.
     */
    private fun unionSegments(spans: List<Span>): List<Span> {
        if (spans.isEmpty()) return emptyList()
        val bounds = spans.flatMap { listOf(it.startAt, it.endAt) }.distinct().sorted()
        val segments = mutableListOf<Span>()
        for (index in 0 until bounds.lastIndex) {
            val a = bounds[index]
            val b = bounds[index + 1]
            if (b <= a) continue
            val covering = spans.filter { it.startAt <= a && it.endAt >= b }
            if (covering.isEmpty()) continue
            val source = covering.minByOrNull { it.source.ordinal }!!.source
            val ids = covering.flatMap { it.evidenceIds }.distinct().sorted()
            segments += Span(a, b, source, ids)
        }
        return mergeIdentical(segments)
    }

    private fun mergeIdentical(spans: List<Span>): List<Span> {
        val merged = mutableListOf<Span>()
        for (span in spans) {
            val last = merged.lastOrNull()
            if (last != null && span.startAt == last.endAt &&
                span.source == last.source && span.evidenceIds == last.evidenceIds
            ) {
                merged[merged.lastIndex] = Span(last.startAt, span.endAt, span.source, last.evidenceIds)
            } else {
                merged += span
            }
        }
        return merged
    }

    private fun mergeConsumed(consumed: List<ConsumedPlaytimeSpan>): List<LongRange> =
        consumed
            .filter { it.endAt > it.startAt }
            .sortedBy { it.startAt }
            .fold(mutableListOf<LongRange>()) { acc, span ->
                val last = acc.lastOrNull()
                if (last != null && span.startAt <= last.last) {
                    acc[acc.lastIndex] = last.first..maxOf(last.last, span.endAt)
                } else {
                    acc += span.startAt..span.endAt
                }
                acc
            }

    private fun subtract(span: Span, consumed: List<LongRange>): List<Span> {
        var segments = listOf(span.startAt to span.endAt)
        for (cut in consumed) {
            segments = segments.flatMap { (start, end) ->
                when {
                    cut.last <= start || cut.first >= end -> listOf(start to end)
                    else -> buildList {
                        if (cut.first > start) add(start to cut.first)
                        if (cut.last < end) add(cut.last to end)
                    }
                }
            }
        }
        return segments.map { (start, end) -> Span(start, end, span.source, span.evidenceIds) }
    }

    /**
     * Largest-remainder split of [total] by [weights]. Callers pass weights in deterministic order
     * (start, end, first evidence id), so the input index is the stable tie break.
     */
    private fun largestRemainder(total: Int, weights: List<BigInteger>): List<Int> {
        val sum = weights.fold(BigInteger.ZERO, BigInteger::add)
        if (total <= 0 || sum.signum() <= 0) return List(weights.size) { 0 }
        val exact = weights.map { BigInteger.valueOf(total.toLong()) * it }
        val result = exact.map { it.divide(sum).toInt() }.toMutableList()
        var remainder = total - result.sum()
        if (remainder > 0) {
            val orderIndices = exact.indices.sortedWith(
                compareByDescending<Int> { exact[it].remainder(sum) }.thenBy { it },
            )
            for (index in orderIndices) {
                if (remainder == 0) break
                result[index]++
                remainder--
            }
        }
        check(result.sum() == total) { "largest-remainder split lost quantity" }
        return result
    }

    /** Whether a chain of usable segments covers [from, to) with no uncovered break. */
    private fun coveredBy(spans: List<Span>, from: Long, to: Long): Boolean {
        val ordered = spans
            .filter { it.endAt > from && it.startAt < to }
            .sortedBy { it.startAt }
        var cursor = from
        for (span in ordered) {
            if (span.startAt > cursor) return false
            cursor = maxOf(cursor, span.endAt)
            if (cursor >= to) return true
        }
        return cursor >= to
    }

    private fun localDate(epochMillis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    private fun ceilMinutes(elapsedMillis: Long): Long =
        if (elapsedMillis <= 0L) 0L else {
            elapsedMillis / 60_000L + if (elapsedMillis % 60_000L == 0L) 0L else 1L
        }

    private data class Span(
        val startAt: Long,
        val endAt: Long,
        val source: PlaytimeEvidenceSource,
        val evidenceIds: List<String>,
    )
}

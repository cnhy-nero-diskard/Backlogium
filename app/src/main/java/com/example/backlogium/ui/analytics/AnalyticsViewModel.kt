package com.example.backlogium.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.data.repo.AchievementEvidenceSnapshot
import com.example.backlogium.data.repo.AnalyticsEvidenceBounds
import com.example.backlogium.data.repo.CachedLibraryCounts
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.DatedActivityLedgerSnapshot
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.GameSource
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.data.repo.PlayerStats
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.UnlockedAchievementRarity
import com.example.backlogium.domain.CreditedAllocation
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.CurrentDateProvider
import com.example.backlogium.domain.PlaytimeAllocationMethod
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.sumProvenance
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.history.HistoryWindowBounds
import com.example.backlogium.ui.history.historyWindowBounds
import com.example.backlogium.ui.history.HistoryAllocationUi
import com.example.backlogium.ui.history.toHistoryAllocationUi
import com.example.backlogium.ui.history.recoveryShares
import com.example.backlogium.ui.components.RecoveryWindowShare
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** One bar in the daily playtime chart: a local date and that day's tracked minutes. */
data class AnalyticsDay(
    val date: LocalDate,
    val minutes: Int,
    /** Minutes of [minutes] whose placement is estimated. */
    val estimatedMinutes: Int = 0,
    /** Stored daily quest outcome, or null when no outcome was recorded for this date. */
    val questMet: Boolean? = null,
    val provenance: PlaytimeProvenance = PlaytimeProvenance(estimatedMinutes = estimatedMinutes.toLong()),
)

/** Quest consistency is measured only against dates with a stored outcome. */
data class AnalyticsQuestOutcomeSummary(
    val metDays: Int,
    val availableDays: Int,
    val unavailableDays: Int,
)

internal fun deriveAnalyticsQuestOutcomeSummary(
    days: List<AnalyticsDay>,
): AnalyticsQuestOutcomeSummary {
    val available = days.count { it.questMet != null }
    return AnalyticsQuestOutcomeSummary(
        metDays = days.count { it.questMet == true },
        availableDays = available,
        unavailableDays = days.size - available,
    )
}

/** One row in a most-played or inspected-day games list. */
data class AnalyticsGame(
    val appId: Long,
    val name: String,
    val iconUrl: String,
    val minutes: Int,
    /** Steam header art, carried for the overview hero; blank when unknown. */
    val headerUrl: String = "",
    /** Steam portrait hero capsule, carried for the overview hero; blank when unknown. */
    val heroCapsuleUrl: String = "",
    /** Minutes of [minutes] whose placement is estimated. */
    val estimatedMinutes: Int = 0,
    /**
     * Played through Family Sharing. Its minutes are in every total on this screen exactly like an
     * owned game's, and this is what lets the reader tell the two apart — the totals are honest
     * either way, but a shared game's minutes are what the app observed rather than a Steam total.
     */
    val isFamilyShared: Boolean = false,
    val provenance: PlaytimeProvenance = PlaytimeProvenance(estimatedMinutes = estimatedMinutes.toLong()),
)

/** One all-time unlocked achievement in the rarity drill-down. */
data class AnalyticsRarityAchievement(
    val appId: Long,
    val gameName: String,
    val achievementName: String,
    val rarityPercent: Double,
    val tier: RarityTier,
)

/** Count of unlocked achievements per rarity tier - the all-time rarity profile. */
data class RarityBreakdown(
    val common: Int = 0,
    val uncommon: Int = 0,
    val rare: Int = 0,
    val epic: Int = 0,
    val legendary: Int = 0,
) {
    val total: Int get() = common + uncommon + rare + epic + legendary
}

/** Aggregated session shape over the selected window - count, average, and longest session. */
data class SessionInsights(
    val sessionCount: Int = 0,
    val averageMinutes: Int = 0,
    val longestMinutes: Int = 0,
    val medianMinutes: Double? = null,
    val durationBuckets: List<Int> = listOf(0, 0, 0, 0),
)

/** When the player tends to play, bucketed by the local hour of session start. */
enum class TimeOfDayBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT,
}

data class TimeOfDayPattern(
    val morningMinutes: Int = 0,   // 5:00-11:59
    val afternoonMinutes: Int = 0, // 12:00-16:59
    val eveningMinutes: Int = 0,   // 17:00-20:59
    val nightMinutes: Int = 0,     // 21:00-4:59
) {
    /** The bucket with the most minutes, or null if all are zero. */
    val peakBucket: TimeOfDayBucket?
        get() = listOf(
            TimeOfDayBucket.MORNING to morningMinutes,
            TimeOfDayBucket.AFTERNOON to afternoonMinutes,
            TimeOfDayBucket.EVENING to eveningMinutes,
            TimeOfDayBucket.NIGHT to nightMinutes,
        ).filter { it.second > 0 }.maxByOrNull { it.second }?.first
}

internal fun deriveTimeOfDayPattern(
    sessions: List<PlaySession>,
    zone: ZoneId,
): TimeOfDayPattern = sessions.asSequence().filter { it.minutes > 0 }
    .fold(TimeOfDayPattern()) { acc, session ->
        val hour = Instant.ofEpochMilli(session.startAt).atZone(zone).hour
        when (hour) {
            in 5..11 -> acc.copy(morningMinutes = acc.morningMinutes + session.minutes)
            in 12..16 -> acc.copy(afternoonMinutes = acc.afternoonMinutes + session.minutes)
            in 17..20 -> acc.copy(eveningMinutes = acc.eveningMinutes + session.minutes)
            else -> acc.copy(nightMinutes = acc.nightMinutes + session.minutes)
        }
    }

internal data class AnalyticsTimingInsights(
    val sessionInsights: SessionInsights,
    val timeOfDayPattern: TimeOfDayPattern,
    val finalizedStatisticsUnavailable: Boolean,
    val timeOfDayUnavailable: Boolean,
)

internal fun deriveAnalyticsTimingInsights(
    sessions: List<PlaySession>,
    totalMinutes: Int,
    zone: ZoneId,
): AnalyticsTimingInsights {
    val sessionInsights = deriveSessionInsights(sessions)
    val timeOfDayPattern = deriveTimeOfDayPattern(sessions, zone)
    return AnalyticsTimingInsights(
        sessionInsights = sessionInsights,
        timeOfDayPattern = timeOfDayPattern,
        finalizedStatisticsUnavailable = totalMinutes > 0 && sessionInsights.sessionCount == 0,
        timeOfDayUnavailable = totalMinutes > 0 && timeOfDayPattern.peakBucket == null,
    )
}

/** A factual first sentence for the selected Analytics window. */
sealed interface AnalyticsHeadline {
    data object NoData : AnalyticsHeadline

    data class Compared(
        val currentMinutes: Int,
        val previousMinutes: Int,
    ) : AnalyticsHeadline {
        val changeMinutes: Int get() = currentMinutes - previousMinutes
    }

    data class LeadingGame(val game: AnalyticsGame) : AnalyticsHeadline {
        val gameName: String get() = game.name
        val minutes: Int get() = game.minutes
    }

    data class ActiveDays(
        val activeDays: Int,
        val totalDays: Int,
    ) : AnalyticsHeadline
}

/** Inputs kept deliberately small so headline priority can be tested without Android or Room. */
fun deriveAnalyticsHeadline(
    totalMinutes: Int,
    activeDays: Int,
    totalDays: Int,
    leadingGame: AnalyticsGame?,
    previousMinutes: Int? = null,
): AnalyticsHeadline {
    if (totalMinutes <= 0 && leadingGame == null) return AnalyticsHeadline.NoData
    if (totalMinutes > 0 && previousMinutes != null && previousMinutes > 0) {
        return AnalyticsHeadline.Compared(
            currentMinutes = totalMinutes,
            previousMinutes = previousMinutes,
        )
    }
    if (leadingGame != null) {
        return AnalyticsHeadline.LeadingGame(leadingGame)
    }
    return AnalyticsHeadline.ActiveDays(
        activeDays = activeDays,
        totalDays = totalDays,
    )
}

data class AnalyticsUiState(
    val loading: Boolean = true,
    /** True while the selected period is being recomputed from a new bounded query. */
    val updating: Boolean = false,
    val configured: Boolean = true,
    val window: AnalyticsWindow = INITIAL_WINDOW,
    /** The full calendar period identity used for the period label and navigation. */
    val windowBounds: AnalyticsWindowBounds = INITIAL_WINDOW.resolve(),
    val earliestTrackedDate: LocalDate? = null,
    val canStepEarlier: Boolean = false,
    val canStepLater: Boolean = false,
    val isCurrentWindow: Boolean = true,
    val headline: AnalyticsHeadline = AnalyticsHeadline.NoData,
    /** One entry per represented day through today, including zero-minute days, oldest first. */
    val dailyMinutes: List<AnalyticsDay> = emptyList(),
    /** The configured daily-quest threshold, drawn as a reference line on the chart. */
    val questThreshold: Int = 30,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    /** Count of quest-met days inside the selected window. */
    val questMetDaysCount: Int = 0,
    /** Represented dates with a stored quest outcome, used as the consistency denominator. */
    val questOutcomesAvailableDayCount: Int = 0,
    /** Represented dates without a stored quest outcome. */
    val questOutcomesUnavailableDayCount: Int = 0,
    /** Up to five games ranked by tracked minutes in the selected window, descending. */
    val topGames: List<AnalyticsGame> = emptyList(),
    val genreMix: AnalyticsGenreMix = AnalyticsGenreMix(),
    val genreDrift: List<AnalyticsGenreDrift> = emptyList(),
    val clockMatrix: AnalyticsClockMatrix = AnalyticsClockMatrix(),
    val achievementActivity: AnalyticsAchievementActivity = AnalyticsAchievementActivity(),
    val records: AnalyticsRecords = AnalyticsRecords(),
    val gameNames: Map<Long, String> = emptyMap(),
    val insightsZone: ZoneId = ZoneId.systemDefault(),
    val comparison: AnalyticsComparison? = null,
    val playMix: List<AnalyticsPlayShare> = emptyList(),
    val variety: AnalyticsVariety = AnalyticsVariety(),
    val focusShare: AnalyticsFocusShare = AnalyticsFocusShare(),
    val activeQuestConsistency: AnalyticsQuestOutcomeSummary = AnalyticsQuestOutcomeSummary(0, 0, 0),
    /** All-time rarity tier breakdown of unlocked achievements. */
    val rarityBreakdown: RarityBreakdown = RarityBreakdown(),
    /** Up to twenty all-time rarest unlocked achievements, ordered by frozen rarity percent. */
    val rarestAchievements: List<AnalyticsRarityAchievement> = emptyList(),
    /** Session shape over the selected window. */
    val sessionInsights: SessionInsights = SessionInsights(),
    /** Time-of-day play pattern over the selected window. */
    val timeOfDayPattern: TimeOfDayPattern = TimeOfDayPattern(),
    /** Per-day game totals used by chart-day inspection; absent days have no breakdown. */
    val gamesByDate: Map<LocalDate, List<AnalyticsGame>> = emptyMap(),
    /**
     * Of the window's tracked minutes, how many came from family-shared games. Zero for the
     * overwhelmingly common case of a library with none, where the figure is not shown at all
     * rather than stated as a zero.
     */
    val familySharedMinutes: Int = 0,
    /**
     * True when this window has play but no finalized positive-duration sessions for session-shape
     * statistics. Session-start attribution has an independent availability policy below.
     */
    val finalizedSessionStatsUnavailable: Boolean = false,
    /** True when played minutes exist but no positive timestamped session can supply a start hour. */
    val timeOfDayUnavailable: Boolean = false,
    /** Authorized recovered minutes with no valid date window yet; disclosed separately. */
    val pendingDateUnknownMinutes: Int = 0,
    /** Each represented day's estimated-window facts, for the chart day `!` explanation. */
    val estimatedSharesByDate: Map<LocalDate, List<RecoveryWindowShare>> = emptyMap(),
    /** The window's aggregate estimated-window facts, for aggregate `!` explanations. */
    val estimatedShares: List<RecoveryWindowShare> = emptyList(),
    /** Inspection state belongs to the account that supplied the snapshot. */

    val accountId: String? = null,
    /** Explanation slices for each game's estimated playtime during this window. */
    val estimatedSharesByGame: Map<Long, List<RecoveryWindowShare>> = emptyMap(),
    /** Of family-shared minutes, the portion supported by dated recovery allocations. */
    val familySharedEstimatedMinutes: Int = 0,
    val provenanceByGame: Map<Long, PlaytimeProvenance> = emptyMap(),
    val familySharedProvenance: PlaytimeProvenance = PlaytimeProvenance(estimatedMinutes = familySharedEstimatedMinutes.toLong()),
    val cachedLibraryCounts: CachedLibraryCounts? = null,
) {
    val playtimeProvenance: PlaytimeProvenance get() = dailyMinutes.map { it.provenance }.sumProvenance()
    /** True when there is at least one tracked minute in the selected window. */
    val hasData: Boolean
        get() = dailyMinutes.any { it.minutes > 0 } || topGames.isNotEmpty()

    /** Tracked windows and stored daily outcomes remain inspectable even when play is zero. */
    val hasRepresentedEvidence: Boolean
        get() = hasData || dailyMinutes.isNotEmpty() && (
            earliestTrackedDate != null || dailyMinutes.any { it.estimatedMinutes > 0 || it.questMet != null }
        )

    /**
     * Days actually represented as activity: the elapsed day count through today for the current
     * calendar month/year, otherwise the full period. Falls back to the period identity when no
     * represented days are loaded yet.
     */
    val representedDayCount: Int
        get() = dailyMinutes.size.takeIf { it > 0 } ?: windowBounds.dayCount
}

private data class AnalyticsInputs(
    val zone: ZoneId,
    val account: String?,
    val evidence: AchievementEvidenceSnapshot,
    val previousTotals: List<DatedCreditedTotal>,
    val window: AnalyticsWindow,
    /** The exact represented-date scope queried for this retained snapshot. */
    val activityBounds: AnalyticsWindowBounds?,
    val earliestTrackedDate: LocalDate?,
    val sessions: List<PlaySession>,
    val datedTotals: List<DatedCreditedTotal>,
    val comparison: AnalyticsComparison?,
    val history: Map<Long, com.example.backlogium.data.repo.RecordedActivityBounds>,
    val library: List<LibraryGame>,
    val dailyProgress: List<DayProgress>,
    val profile: PlayerStats?,
    val allocations: List<HistoryAllocationUi> = emptyList(),
    val pendingDateUnknownMinutes: Int = 0,
)

/** A selected window remembers whether it should continue following the current period. */
internal data class AnalyticsWindowSelection(
    val window: AnalyticsWindow,
    val followsCurrent: Boolean,
)

internal fun AnalyticsWindowSelection.forDate(today: LocalDate): AnalyticsWindow =
    if (followsCurrent) window.copy(anchor = today) else window

internal fun AnalyticsWindowSelection.withLength(
    effectiveWindow: AnalyticsWindow,
    length: AnalyticsWindowLength,
    today: LocalDate,
    earliestTrackedDate: LocalDate?,
): AnalyticsWindowSelection {
    val selectedWindow = effectiveWindow.withLength(length, earliestTrackedDate)
    return copy(
        window = selectedWindow,
        followsCurrent = selectedWindow.isCurrentWindow(today),
    )
}

internal fun AnalyticsWindowSelection.stepEarlierFrom(
    effectiveWindow: AnalyticsWindow,
    earliestTrackedDate: LocalDate,
): AnalyticsWindowSelection =
    effectiveWindow.stepEarlier().takeIf { candidate ->
        candidate.resolve().endInclusive >= earliestTrackedDate
    }?.let { candidate ->
        AnalyticsWindowSelection(window = candidate, followsCurrent = false)
    } ?: this

private data class DatedAnalyticsWindow(
    val window: AnalyticsWindow,
    val today: LocalDate,
)

private data class ResolvedAnalyticsWindow(
    val zone: ZoneId,
    val window: AnalyticsWindow,
    val today: LocalDate,
    /** Bounded query dates; the ledger snapshot applies its own canonical-history floor. */
    val activityBounds: AnalyticsWindowBounds?,
    val epochBounds: HistoryWindowBounds?,
    val earliestTrackedDate: LocalDate?,
    val canStepEarlier: Boolean,
    val canStepLater: Boolean,
    val isCurrentWindow: Boolean,
)

private val INITIAL_WINDOW = AnalyticsWindow(
    anchor = LocalDate.of(1970, 1, 1),
    length = AnalyticsWindowLength.THIRTY_DAYS,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    games: GameRepository,
    private val profileRepository: ProfileRepository,
    private val settings: SettingsRepository,
    private val credentials: CredentialsRepository,
    private val currentDate: CurrentDateProvider,
    private val time: TimeProvider,
) : ViewModel() {

    private val initialToday = time.today()
    private val selectedWindow = MutableStateFlow(
        AnalyticsWindowSelection(
            window = AnalyticsWindow(
                anchor = initialToday,
                length = AnalyticsWindowLength.THIRTY_DAYS,
            ),
            followsCurrent = true,
        ),
    )

    private val moment = currentDate.currentMoment.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000),
        com.example.backlogium.domain.CurrentLocalMoment(time.nowMillis(), initialToday, time.zone()))

    private val today: StateFlow<LocalDate> = moment.map { it.today }.distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = initialToday,
        )

    private val datedWindow: StateFlow<DatedAnalyticsWindow> = combine(
        selectedWindow,
        today,
    ) { selection, today ->
        DatedAnalyticsWindow(
            window = selection.forDate(today),
            today = today,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DatedAnalyticsWindow(
            window = selectedWindow.value.window,
            today = today.value,
        ),
    )

    /** The current selection, exposed separately for callers that need controls outside uiState. */
    val window: StateFlow<AnalyticsWindow> = datedWindow
        .map { it.window }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = datedWindow.value.window,
        )

    private val earliestTrackedDate: StateFlow<LocalDate?> = sessionRepository.earliestCanonicalActivityDate
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private fun resolveWindow(
        window: AnalyticsWindow,
        earliest: LocalDate?,
        today: LocalDate,
        zone: ZoneId = time.zone(),
    ): ResolvedAnalyticsWindow {
        // Query the bounded selected period in full; the coherent ledger snapshot supplies the
        // canonical floor used to clip displayed dates and validate comparisons.
        val activityBounds = window.resolveActivityBounds(today)
        return ResolvedAnalyticsWindow(
            zone = zone,
            window = window,
            today = today,
            activityBounds = activityBounds,
            epochBounds = activityBounds?.let { bounds ->
                historyWindowBounds(
                    start = bounds.start,
                    endInclusive = bounds.endInclusive,
                    zone = zone,
                )
            },
            earliestTrackedDate = earliest,
            canStepEarlier = window.canStepEarlier(earliest),
            canStepLater = window.canStepLater(today),
            isCurrentWindow = window.isCurrentWindow(today),
        )
    }

    private val resolvedWindow: StateFlow<ResolvedAnalyticsWindow> = combine(
        datedWindow,
        earliestTrackedDate,
        moment.map { it.zone }.distinctUntilChanged(),
    ) { dated, earliest, zone -> resolveWindow(dated.window, earliest, dated.today, zone) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = resolveWindow(datedWindow.value.window, null, datedWindow.value.today),
        )

    /** Select a new length while keeping the current anchor period. */
    fun selectWindowLength(length: AnalyticsWindowLength) {
        val dated = datedWindow.value
        selectedWindow.update {
            it.withLength(
                effectiveWindow = dated.window,
                length = length,
                today = dated.today,
                earliestTrackedDate = earliestTrackedDate.value,
            )
        }
    }

    /** Move the selected anchor to the immediately preceding reachable period. */
    fun stepAnchorEarlier() {
        val earliest = earliestTrackedDate.value ?: return
        val dated = datedWindow.value
        selectedWindow.update { current ->
            current.stepEarlierFrom(
                effectiveWindow = dated.window,
                earliestTrackedDate = earliest,
            )
        }
    }

    /** Move the selected anchor to the immediately following period when it remains bounded by today. */
    fun stepAnchorLater() {
        val dated = datedWindow.value
        selectedWindow.update { selection ->
            val current = dated.window
            current.stepLater().takeIf { candidate ->
                candidate.resolve().endInclusive <= AnalyticsWindow(dated.today, current.length)
                    .resolve().endInclusive
            }?.let { candidate ->
                AnalyticsWindowSelection(
                    window = candidate,
                    followsCurrent = candidate.isCurrentWindow(dated.today),
                )
            } ?: selection
        }
    }

    /** Return to the current period while preserving the selected length and chart display mode. */
    fun returnToCurrentWindow() {
        val today = today.value
        selectedWindow.update { current ->
            AnalyticsWindowSelection(
                window = current.window.copy(anchor = today),
                followsCurrent = true,
            )
        }
    }

    // Re-query every windowed source when the same resolved bounds change. Room keeps the reads
    // indexed in SQL; no wider history is fetched and pruned in memory.
    private val inputs: Flow<AnalyticsInputs> = combine(
        credentials.steamIdFlow.distinctUntilChanged(), resolvedWindow,
    ) { account, resolved -> account to resolved }.flatMapLatest { (account, resolved) ->
        // A current calendar month/year is only elapsed-to-date, so compare the same elapsed
        // subrange in the prior period rather than a full month/year against a partial one.
        // When the elapsed day-count does not fit in the prior period, or tracking began inside
        // either range, omit the previous-period headline and fall back.
        val comparisonBounds = resolved.window.comparablePreviousBounds(resolved.today)
        val ledgerSnapshotFlow: Flow<DatedActivityLedgerSnapshot> = resolved.activityBounds?.let { bounds ->
            val sessionBounds = requireNotNull(resolved.epochBounds)
            val evidenceStart = minOf(bounds.start, comparisonBounds?.start ?: bounds.start)
            sessionRepository.datedActivityLedgerSnapshot(
                zone = resolved.zone,
                startDateInclusive = bounds.start,
                endDateExclusive = bounds.endInclusive.plusDays(1),
                historyBefore = bounds.start,
                previousStartDateInclusive = comparisonBounds?.start,
                previousEndDateExclusive = comparisonBounds?.endInclusive?.plusDays(1),
                analyticsEvidenceBounds = AnalyticsEvidenceBounds(
                    sessionStartInclusiveMillis = sessionBounds.startInclusiveMillis,
                    sessionEndExclusiveMillis = sessionBounds.endExclusiveMillis,
                    achievementAccount = account,
                    achievementStartInclusiveMillis = evidenceStart.atStartOfDay(resolved.zone).toInstant().toEpochMilli(),
                    achievementEndExclusiveMillis = bounds.endInclusive.plusDays(1)
                        .atStartOfDay(resolved.zone).toInstant().toEpochMilli(),
                ),
            )
        } ?: flowOf(DatedActivityLedgerSnapshot(emptyList(), emptyMap(), emptyList()))
        combine(
            ledgerSnapshotFlow,
            profileRepository.dailyProgress,
            profileRepository.profile,
            sessionRepository.pendingDateUnknownQuantity,
        ) { current, dailyProgress, profile, pending ->
            val ledger = current
            AnalyticsInputs(
                zone = resolved.zone,
                account = account,
                evidence = current.evidence,
                previousTotals = ledger.previous,
                window = resolved.window,
                activityBounds = resolved.window.resolveActivityBounds(
                    resolved.today,
                    ledger.earliestCanonicalActivityDate,
                ),
                earliestTrackedDate = ledger.earliestCanonicalActivityDate,
                sessions = current.sessions,
                datedTotals = ledger.selected,
                comparison = deriveAnalyticsComparison(
                    window = resolved.window,
                    today = resolved.today,
                    earliestTrackedDate = ledger.earliestCanonicalActivityDate,
                    currentTotals = ledger.selected,
                    previousTotals = ledger.previous,
                ),
                history = ledger.history,
                library = current.library,
                dailyProgress = dailyProgress,
                profile = profile,
                allocations = ledger.allocations
                    .filter { it.method != PlaytimeAllocationMethod.EVIDENCE_INFORMED }
                    .map(CreditedAllocation::toHistoryAllocationUi),
                pendingDateUnknownMinutes = pending,
            )
        }
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        inputs,
        resolvedWindow,
        settings.ruleConfig,
        credentials.credentialsStateFlow,
    ) { inputs, resolved, ruleConfig, credState ->
        val account = (credState as? CredentialsState.Configured)?.steamId
        if (account == null || inputs.account != account || inputs.profile?.steamId != account) {
            return@combine AnalyticsUiState(loading = false, configured = account != null,
                window = resolved.window, windowBounds = resolved.window.resolve(), accountId = account)
        }
        val rarityDetails = inputs.evidence.lifetimeRarity
        // The period identity stays the full calendar period for labels and navigation, while
        // activity is represented only within observed history through today.
        val periodBounds = inputs.window.resolve()
        // Keep the old snapshot and its exact query bounds together while a new window loads.
        val dataBounds = inputs.activityBounds
        val dates = dataBounds?.dates().orEmpty()
        val gamesById = inputs.library.associateBy { it.appId }
        val totalsByDate = inputs.datedTotals.associateBy { it.date }
        val progressByDate = inputs.dailyProgress.mapNotNull { progress ->
            runCatching { LocalDate.parse(progress.date) }
                .getOrNull()
                ?.let { date -> date to progress }
        }.toMap()
        val dailyMinutes = dates.map { date ->
            val provenance = totalsByDate[date]?.provenanceByGame?.values.orEmpty().sumProvenance()
            AnalyticsDay(
                date = date,
                minutes = totalsByDate[date]?.minutes
                    ?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
                estimatedMinutes = provenance.estimatedMinutes.analyticsMinutes(),
                questMet = progressByDate[date]?.questMet,
                provenance = provenance,
            )
        }

        val questOutcomes = deriveAnalyticsQuestOutcomeSummary(dailyMinutes)

        val allocationsByGame = inputs.allocations.groupBy { it.appId }
        val provenanceByGame = mutableMapOf<Long, PlaytimeProvenance>()
        for (day in inputs.datedTotals) {
            day.provenanceByGame.forEach { (appId, evidence) ->
                provenanceByGame.merge(appId, evidence, PlaytimeProvenance::plus)
            }
        }
        val playMix = derivePlayMix(inputs.datedTotals, TOP_GAMES_LIMIT)
        val topGames = playMix.mapNotNull { share ->
            val appId = share.appId ?: return@mapNotNull null
            analyticsGame(
                appId, share.minutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                gamesById[appId], provenanceByGame[appId] ?: PlaytimeProvenance.legacy(share.minutes),
            )
        }
        val totalMinutes = dailyMinutes.sumOf { it.minutes }
        val familySharedIds = inputs.library.filter { it.source == GameSource.FAMILY_SHARED }.map { it.appId }.toSet()
        val familySharedMinutes = inputs.datedTotals.sumOf { day ->
            day.minutesByGame.filterKeys { it in familySharedIds }.values.sum()
        }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val familySharedProvenance = provenanceByGame.filterKeys { it in familySharedIds }.values.sumProvenance()
        val gamesByDate = totalsByDate.mapValues { (_, day) ->
            val minutesByDayGame = day.minutesByGame.mapValues { (_, minutes) -> minutes.analyticsMinutes() }
            joinGameMinutes(minutesByDayGame, gamesById, provenanceByGame = day.provenanceByGame)
        }

        val rarityBreakdown = rarityDetails.fold(RarityBreakdown()) { acc, achievement ->
            when (Gamification.tierFor(achievement.rarityPercent)) {
                RarityTier.COMMON -> acc.copy(common = acc.common + 1)
                RarityTier.UNCOMMON -> acc.copy(uncommon = acc.uncommon + 1)
                RarityTier.RARE -> acc.copy(rare = acc.rare + 1)
                RarityTier.EPIC -> acc.copy(epic = acc.epic + 1)
                RarityTier.LEGENDARY -> acc.copy(legendary = acc.legendary + 1)
            }
        }
        val rarestAchievements = rarityDetails
            .sortedWith(compareBy<UnlockedAchievementRarity> { it.rarityPercent }.thenBy { it.achievementName })
            .take(RAREST_ACHIEVEMENTS_LIMIT)
            .map { achievement ->
                AnalyticsRarityAchievement(
                    appId = achievement.appId,
                    gameName = achievement.gameName,
                    achievementName = achievement.achievementName,
                    rarityPercent = achievement.rarityPercent,
                    tier = Gamification.tierFor(achievement.rarityPercent),
                )
            }

        val genreTags = inputs.library.associate { it.appId to it.genres }
        val genreMix = deriveGenreMix(inputs.datedTotals, genreTags)
        val achievementActivity = deriveAchievementActivity(inputs.evidence, dataBounds, inputs.comparison, inputs.zone)
        val representedSessions = sessionsWithinStartBounds(inputs.sessions, dataBounds, inputs.zone)
        val timingInsights = deriveAnalyticsTimingInsights(representedSessions, totalMinutes, inputs.zone)

        val headline = deriveAnalyticsHeadline(
            totalMinutes = totalMinutes,
            activeDays = dailyMinutes.count { it.minutes > 0 },
            totalDays = dataBounds?.dayCount ?: 0,
            leadingGame = topGames.firstOrNull(),
            previousMinutes = inputs.comparison?.previous?.minutes
                ?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()?.takeIf { it > 0 },
        )
        // The figures below all derive from inputs.window. Keep the visible period metadata
        // on that same snapshot until the new bounded query lands, so old figures are never
        // relabelled as the newly selected period. Navigation affordances still follow the
        // selection via resolved, while loading stays false once a snapshot exists so the
        // empty state reflects the displayed snapshot rather than a zero-value stack.
        val updating = inputs.window != resolved.window || inputs.zone != resolved.zone

        AnalyticsUiState(
            accountId = account,
            loading = false,
            updating = updating,
            configured = true,
            window = inputs.window,
            windowBounds = periodBounds,
            earliestTrackedDate = inputs.earliestTrackedDate,
            canStepEarlier = resolved.canStepEarlier,
            canStepLater = resolved.canStepLater,
            isCurrentWindow = resolved.isCurrentWindow,
            headline = headline,
            dailyMinutes = dailyMinutes,
            questThreshold = ruleConfig.questThresholdMin,
            currentStreak = inputs.profile?.currentStreak ?: 0,
            longestStreak = inputs.profile?.longestStreak ?: 0,
            questMetDaysCount = questOutcomes.metDays,
            questOutcomesAvailableDayCount = questOutcomes.availableDays,
            questOutcomesUnavailableDayCount = questOutcomes.unavailableDays,
            topGames = topGames,
            genreMix = genreMix,
            genreDrift = deriveGenreDrift(genreMix, deriveGenreMix(inputs.previousTotals, genreTags), inputs.comparison != null),
            clockMatrix = deriveClockMatrix(representedSessions, inputs.zone),
            achievementActivity = achievementActivity,
            records = deriveRecords(inputs.datedTotals, representedSessions, inputs.history, achievementActivity.unlocks),
            gameNames = inputs.library.associate { it.appId to it.name },
            insightsZone = inputs.zone,
            comparison = inputs.comparison,
            playMix = playMix,
            variety = deriveVariety(inputs.datedTotals, inputs.history),
            focusShare = deriveFocusShare(inputs.datedTotals, inputs.library.filter { it.isGoal }.map { it.appId }.toSet()),
            activeQuestConsistency = deriveActiveQuestConsistency(dailyMinutes),
            rarityBreakdown = rarityBreakdown,
            rarestAchievements = rarestAchievements,
            sessionInsights = timingInsights.sessionInsights,
            timeOfDayPattern = timingInsights.timeOfDayPattern,
            gamesByDate = gamesByDate,
            familySharedMinutes = familySharedMinutes,
            familySharedEstimatedMinutes = familySharedProvenance.estimatedMinutes.analyticsMinutes(),
            familySharedProvenance = familySharedProvenance,
            provenanceByGame = provenanceByGame,
            finalizedSessionStatsUnavailable = timingInsights.finalizedStatisticsUnavailable,
            timeOfDayUnavailable = timingInsights.timeOfDayUnavailable,
            pendingDateUnknownMinutes = inputs.pendingDateUnknownMinutes,
            estimatedSharesByDate = inputs.allocations.groupBy { it.date }
                .mapValues { (_, list) -> recoveryShares(list) },
            estimatedShares = recoveryShares(inputs.allocations),
            estimatedSharesByGame = allocationsByGame.mapValues { (_, allocations) -> recoveryShares(allocations) },
        )
    }.combine(games.cachedLibraryCounts) { state, counts ->
        state.copy(cachedLibraryCounts = counts)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(
            window = datedWindow.value.window,
            windowBounds = datedWindow.value.window.resolve(),
        ),
    )

    private companion object {
        const val TOP_GAMES_LIMIT = 5
        const val RAREST_ACHIEVEMENTS_LIMIT = 20
    }
}

internal fun joinGameMinutes(
    minutesByGame: Map<Long, Int>,
    gamesById: Map<Long, LibraryGame>,
    estimatedMinutesByGame: Map<Long, Int> = emptyMap(),
    provenanceByGame: Map<Long, PlaytimeProvenance> = emptyMap(),
): List<AnalyticsGame> = minutesByGame.entries
    .mapNotNull { (appId, minutes) ->
        if (minutes <= 0) return@mapNotNull null
        val evidence = provenanceByGame[appId] ?: PlaytimeProvenance(
            estimatedMinutes = estimatedMinutesByGame[appId]?.toLong() ?: 0,
        )
        analyticsGame(appId, minutes, gamesById[appId], evidence)
    }
    .sortedWith(compareByDescending<AnalyticsGame> { it.minutes }.thenBy { it.appId })

private fun analyticsGame(appId: Long, minutes: Int, game: LibraryGame?, provenance: PlaytimeProvenance): AnalyticsGame =
    AnalyticsGame(
        appId = appId,
        name = game?.name?.takeIf { it.isNotBlank() } ?: "App $appId",
        iconUrl = game?.iconUrl.orEmpty(),
        minutes = minutes,
        headerUrl = game?.headerUrl.orEmpty(),
        heroCapsuleUrl = game?.heroCapsuleUrl.orEmpty(),
        estimatedMinutes = provenance.estimatedMinutes.analyticsMinutes(),
        isFamilyShared = game?.source == GameSource.FAMILY_SHARED,
        provenance = provenance,
    )

private fun Long.analyticsMinutes(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

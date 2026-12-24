package com.example.backlogium.ui.gamedetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.data.agent.AgentRepository
import com.example.backlogium.data.agent.DesktopLaunchState
import com.example.backlogium.data.repo.AchievementRepository
import com.example.backlogium.data.repo.CloudPresenceRepository
import com.example.backlogium.data.repo.FamilySharedGameRepository
import com.example.backlogium.data.repo.GameAchievement
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.HltbRepository
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.toDomain
import com.example.backlogium.domain.AchievementCatalogueState
import com.example.backlogium.domain.AchievementHydrationState
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.domain.GameVisibilityUseCase
import com.example.backlogium.domain.VisibilityChangeEffect
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.GameXpInput
import com.example.backlogium.domain.LibraryXp
import com.example.backlogium.domain.SetSharedGamePlaytimeUseCase
import com.example.backlogium.domain.RefreshGameAchievementsUseCase
import com.example.backlogium.gamification.AchievementInput
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RarityStanding
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.gamification.RuleConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import javax.inject.Inject

/** How the achievement list is ordered. Transient view state — deliberately not persisted. */
enum class AchievementSort {
    /** Most recently unlocked first. The default: "what did I just get" is the common question. */
    DATE_ACHIEVED,

    /** Rarest first, by the labeled current percentage. */
    RARITY,
}

/** One achievement row, pre-resolved against the engine's tier/XP rules for display. */
data class AchievementUi(
    val apiName: String,
    val displayName: String,
    val iconUrl: String?,
    val unlocked: Boolean,
    val tier: RarityTier?,
    val xp: Int,
    /** Current global unlock percentage, used for mixed rarity ordering. */
    val unlockPercent: Double?,
    val unlockedAt: Long?,
    val description: String?,
    val hidden: Boolean,
    /** Frozen first-unlock observation; only this value determines earned tier and XP. */
    val earnedPercent: Double? = null,
    val progressKnown: Boolean = true,
) {
    /**
     * Steam withholds a hidden achievement's description until it is unlocked, so a locked hidden
     * row has nothing to show and says so rather than leaving a blank line that reads as a bug.
     */
    val showHiddenLabel: Boolean get() = hidden && description == null
}

/** The game's own facts, above the achievement list. */
data class GameSummaryUi(
    val headerUrl: String = "",
    val iconUrl: String = "",
    /** Steam's lifetime playtime for the game. */
    val playtimeMinutes: Int = 0,
    /** Frozen historical playtime from the opt-in import; 0 when nothing was imported. */
    val importedMinutes: Int = 0,
    /** True while an applied cloud re-file has transferred this game's imported minutes to History. */
    val importedHistoryTransferApplied: Boolean = false,
    /** Minutes from sessions this app tracked itself. */
    val trackedMinutes: Int = 0,
    /**
     * A family-shared game's own hours-played estimate, in minutes; 0 for an owned game or when
     * unset (add-shared-game-playtime-and-filter).
     */
    val manualMinutes: Int = 0,
    val mainStoryMinutes: Int? = null,
    val mainExtraMinutes: Int? = null,
    val completionistMinutes: Int? = null,
    val allStylesMinutes: Int? = null,
    val achievementsUnlocked: Int = 0,
    val achievementsTotal: Int = 0,
    /** XP this game contributed to the player's total, from `LibraryXp` — same value the Library shows. */
    val xpContributed: Long = 0L,
    /**
     * The game's current Steam concurrent-player count, polled every 30 seconds while this
     * screen is open. Null until the first fetch resolves, and null again after any failed
     * poll — never persisted, never a placeholder zero.
     */
    val activePlayers: Int? = null,
    /** Ordered, cached Store genres. Empty means unknown or definitively unavailable. */
    val genres: List<GameGenre> = emptyList(),
    /** The game's tags from the chosen source; null while tags are off or this game's are unknown. */
    val tags: GameTags? = null,
    /** The one recency signal this game carries, already derived; null when it carries none. */
    val recencyState: GameRecencyState? = null,
    /** Steam's last-played time, or null where Steam reported none. */
    val lastPlayedAt: Long? = null,
    /**
     * True when this game is played through Family Sharing rather than owned. Drives the source
     * marking and the coverage disclosure; false for an owned game, which is presented exactly as
     * it was before family sharing existed.
     */
    val isFamilyShared: Boolean = false,
    val isGoal: Boolean = false,
    /**
     * Whether background presence monitoring is on. Only read for a family-shared game, where it
     * is the actionable remedy for partial coverage — the disclosure points at it rather than
     * merely apologising.
     */
    val liveMonitorEnabled: Boolean = false,
    /** Whether the optional cloud presence reader is configured as a second observer. */
    val cloudPresenceConfigured: Boolean = false,
    val steamSyncedAt: Long? = null,
    val hltbSavedAt: Long? = null,
) {
    /** True when any HLTB length resolved. Gates the whole block: no zeros, no placeholders. */
    val hasHltb: Boolean
        get() = mainStoryMinutes != null || mainExtraMinutes != null ||
            completionistMinutes != null || allStylesMinutes != null

    /** Keep the classification visible after a transfer exhausts this game's imported balance. */
    val showPlaytimeSplit: Boolean
        get() = importedMinutes > 0 || importedHistoryTransferApplied

    /**
     * The playtime figure to lead with. Steam reports no lifetime total for a family-shared game,
     * so [playtimeMinutes] is structurally 0 for one and leading with it would read as "0m played"
     * beside a history of real sessions. Tracked minutes are what the app actually knows, plus
     * [manualMinutes] — the player's own estimate on top (add-shared-game-playtime-and-filter).
     */
    val headlineMinutes: Int
        get() = if (isFamilyShared) {
            // Wider-type sum, clamped: a legacy near-Int.MAX estimate plus tracked minutes
            // must not wrap to a negative display value.
            (trackedMinutes.toLong() + manualMinutes.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else {
            playtimeMinutes
        }

    val lastPlayed: LastPlayed
        get() = when {
            headlineMinutes == 0 -> LastPlayed.Never
            lastPlayedAt == null -> LastPlayed.Unknown
            else -> LastPlayed.At(lastPlayedAt)
        }
}

/** What the summary can say about a game's last-played time. */
sealed interface LastPlayed {
    data object Never : LastPlayed
    data object Unknown : LastPlayed
    data class At(val epochMillis: Long) : LastPlayed
}

data class DesktopInstallationUi(val machine: String, val sizeBytes: Long?, val confirmedAt: Long)

enum class FocusChange { IDLE, PENDING, FAILED }

enum class CompletionTimeLookup { IDLE, IN_PROGRESS, FAILED }

data class CompletionTimeActionState(
    val lookup: CompletionTimeLookup = CompletionTimeLookup.IDLE,
    val openMatchCenter: Long? = null,
    val visitToken: String? = null,
)

data class GameDetailUiState(
    val loading: Boolean = true,
    /**
     * True once this game is hidden, so the surface it is displayed on closes itself. A hidden
     * game is not reachable by navigation, and a screen already open on one is the same case
     * arriving from the other direction (add-hidden-games).
     */
    val dismissed: Boolean = false,
    /** True while the hide preview's real recompute is running. */
    val hidePreviewing: Boolean = false,
    /** The disclosed effect awaiting confirmation; null when no hide has been requested. */
    val hideEffect: VisibilityChangeEffect? = null,
    val focusChange: FocusChange = FocusChange.IDLE,
    val completionTime: CompletionTimeActionState = CompletionTimeActionState(),
    val gameName: String = "",
    val summary: GameSummaryUi = GameSummaryUi(),
    val rarityStanding: RarityStanding.Result? = null,
    val achievements: List<AchievementUi> = emptyList(),
    val sort: AchievementSort = AchievementSort.DATE_ACHIEVED,
    val sortReversed: Boolean = false,
    val filter: AchievementFilter = AchievementFilter.ALL,
    val isRefreshingPlayerCount: Boolean = false,
    val achievementRefresh: AchievementRefreshActionState = AchievementRefreshActionState(),
    val catalogue: AchievementCatalogueState = AchievementCatalogueState(),
    val hydration: AchievementHydrationState = AchievementHydrationState.Idle,
    val hasAchievementRows: Boolean = achievements.isNotEmpty() || summary.achievementsTotal > 0,
    val hasUnknownAchievementProgress: Boolean = achievements.any { !it.progressKnown },
    val installation: DesktopInstallationUi? = null,
    val desktopLaunch: DesktopLaunchState? = null,
    /** Jev is not asked about anything until the player acts on the Game tags page. */
    val isJevStopped: Boolean = false,
) {
    /** True once every known achievement for this game is unlocked (100% completion). */
    val allUnlocked: Boolean
        get() = !hasUnknownAchievementProgress && summary.achievementsTotal > 0 &&
            summary.achievementsUnlocked == summary.achievementsTotal
}

/**
 * Drives the per-game detail screen: the game's own summary plus its achievements, each resolved
 * to a rarity tier and XP contribution via the engine's own `tierFor`/`achievementXp` (using the
 * persisted rarity snapshot, never the live percent — same rule the recompute uses).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GameDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val achievementRepository: AchievementRepository,
    private val gameRepository: GameRepository,
    private val hltbRepository: HltbRepository,
    private val sharedGames: FamilySharedGameRepository,
    private val setSharedGamePlaytime: SetSharedGamePlaytimeUseCase,
    sessionRepository: SessionRepository,
    settings: SettingsRepository,
    cloudPresence: CloudPresenceRepository,
    private val hiddenGamesRepository: HiddenGamesRepository,
    private val gameVisibility: GameVisibilityUseCase,
    refreshAchievements: RefreshGameAchievementsUseCase,
    private val desktopAgent: AgentRepository,
) : ViewModel() {

    internal suspend fun refreshDesktopWhileVisible() = desktopAgent.refreshWhileDetailVisible()

    internal fun desktopLaunch(appId: Long) = desktopAgent.launchState(appId)

    internal fun checkDesktop(pairingId: String) = desktopAgent.checkLaunchAvailability(pairingId)

    internal fun launchOnDesktop(appId: Long, pairingId: String) = desktopAgent.launchGame(appId, pairingId)

    private val appIdState = MutableStateFlow<Long?>(savedStateHandle["appId"])

    internal val appId: Long
        get() = checkNotNull(appIdState.value) {
            "GameDetailViewModel requires an app id before it can render"
        }

    /** Transient: a lens on the list, reset every visit rather than persisted as a preference. */
    private val visit = DetailVisitState(savedStateHandle)
    private var activeVisitToken: String? = savedStateHandle["detailVisit"]
    private val achievementAction = AchievementRefreshController(viewModelScope, refreshAchievements::invoke)

    /**
     * Polled every 30 seconds while this screen is open, not part of [content] — [content]
     * combines only local, offline-safe flows, and a slow or failed network call must never
     * hold up the rest of the summary or the achievement list.
     */
    private val activePlayers = MutableStateFlow<Int?>(null)
    private val refreshingPlayerCount = MutableStateFlow(false)
    private var activePlayersPollingJob: Job? = null
    private var hydrationJob: Job? = null
    private val hydration = MutableStateFlow<AchievementHydrationState>(AchievementHydrationState.Idle)
    private val catalogue = appIdState.filterNotNull().distinctUntilChanged()
        .flatMapLatest(achievementRepository::observeCatalogue)
    private val _removedSharedGameEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val removedSharedGameEvents: SharedFlow<Unit> = _removedSharedGameEvents.asSharedFlow()

    private val hidePreviewing = MutableStateFlow(false)
    private val hideEffect = MutableStateFlow<VisibilityChangeEffect?>(null)
    private val focusChange = MutableStateFlow(FocusChange.IDLE)
    private val completionTime = MutableStateFlow(CompletionTimeActionState())

    private val importedHistoryTransferAppIds = combine(
        settings.cloudPresenceRefilingApplied,
        settings.cloudPresenceRefilingReceipt,
    ) { applied, receipt ->
        if (!applied) {
            emptySet()
        } else {
            receipt?.transferredMinutesByAppId.orEmpty()
                .filter { it.minutes > 0 }
                .mapTo(mutableSetOf()) { it.appId }
        }
    }

    private val content = appIdState
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { appId ->
            combine(
                combine(
                    combine(
                        gameRepository.library,
                        achievementRepository.observeForGame(appId),
                        sessionRepository.trackedMinutesByGame,
                        sessionRepository.latestSessionAtByGame,
                    ) { games, achievements, trackedByGame, latestByGame ->
                        DetailLocalInputs(games, achievements, trackedByGame, latestByGame)
                    },
                    importedHistoryTransferAppIds,
                ) { inputs, transferredAppIds ->
                    inputs.copy(importedHistoryTransferAppIds = transferredAppIds)
                },
                settings.ruleConfig,
                settings.liveMonitorEnabled,
                hiddenGamesRepository.hiddenAppIds,
                cloudPresence.configuration,
            ) { inputs, config, liveMonitorEnabled, hidden, cloudConfiguration ->
                Content(
                    inputs.games.firstOrNull { it.appId == appId },
                    inputs.achievements,
                    inputs.trackedByGame[appId] ?: 0,
                    inputs.latestByGame[appId],
                    config,
                    liveMonitorEnabled,
                    importedHistoryTransferApplied = appId in inputs.importedHistoryTransferAppIds,
                    cloudPresenceConfigured = cloudConfiguration != null,
                    hidden = appId in hidden,
                )
            }
        }

    private val hideState = combine(hidePreviewing, hideEffect) { previewing, effect ->
        previewing to effect
    }
    private val actionState = combine(hideState, achievementAction.state) { hide, refresh -> hide to refresh }

    val uiState: StateFlow<GameDetailUiState> = combine(
        content,
        visit.lens,
        activePlayers,
        refreshingPlayerCount,
        combine(actionState, desktopAgent.state) { actions, desktop -> actions to desktop },
    ) { content, lens, activePlayers, isRefreshingPlayerCount, (actions, desktop) ->
        val rows = content.achievements.map { it.toUi(content.config) }
        GameDetailUiState(
            loading = false,
            dismissed = content.hidden,
            gameName = content.game?.name ?: "",
            summary = content.toSummary(rows, activePlayers),
            rarityStanding = content.toRarityStanding(),
            achievements = rows.visibleThrough(lens),
            hasAchievementRows = rows.isNotEmpty(),
            hasUnknownAchievementProgress = rows.any { !it.progressKnown },
            sort = lens.sort,
            sortReversed = lens.reversed,
            filter = lens.filter,
            isRefreshingPlayerCount = isRefreshingPlayerCount,
            hidePreviewing = actions.first.first,
            hideEffect = actions.first.second,
            achievementRefresh = actions.second,
            installation = content.game?.let { game ->
                val machine = desktop.desktop ?: return@let null
                val report = desktop.report ?: return@let null
                DesktopInstallationUi(machine.name, report.games[game.appId], report.confirmedAt)
            },
        )
    }.combine(catalogue) { state, catalogue -> state.copy(catalogue = catalogue) }
        .combine(hydration) { state, hydration -> state.copy(hydration = hydration) }
        .combine(focusChange) { state, focus -> state.copy(focusChange = focus) }
        .combine(completionTime) { state, lookup -> state.copy(completionTime = lookup) }
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GameDetailUiState(),
    )

    /** Supply the explicit id used by a state-hosted sheet; navigation supplies the saved-state id. */
    internal fun setAppId(value: Long) {
        if (appIdState.value == value) return
        stopPolling()
        stopBrowsing()
        appIdState.value = value
        activePlayers.value = null
        focusChange.value = FocusChange.IDLE
        completionTime.value = CompletionTimeActionState()
    }

    /** A composition owns one subscription, including retries; opening never sweeps the library. */
    internal fun startBrowsing() {
        if (hydrationJob?.isActive == true) return
        val id = appIdState.value ?: return
        hydrationJob = viewModelScope.launch {
            achievementRepository.hydrateDetail(id).collect { hydration.value = it }
        }
    }

    internal fun stopBrowsing() {
        hydrationJob?.cancel()
        hydrationJob = null
        hydration.value = AchievementHydrationState.Idle
    }

    fun retryAchievements() {
        stopBrowsing()
        startBrowsing()
    }

    /** Start live polling while this screen presentation is composed. */
    internal fun startPolling() {
        val appId = appIdState.value ?: return
        if (activePlayersPollingJob?.isActive == true) return
        activePlayersPollingJob = viewModelScope.launch { pollActivePlayers(appId) }
    }

    /** Stop live polling when a retained sheet ViewModel leaves composition. */
    internal fun stopPolling() {
        activePlayersPollingJob?.cancel()
        activePlayersPollingJob = null
    }

    /** Refresh only the live player count, making this fetch the new anchor for periodic polling. */
    fun refreshPlayerCount() {
        val appId = appIdState.value ?: return
        if (refreshingPlayerCount.value) return

        stopPolling()
        refreshingPlayerCount.value = true
        activePlayersPollingJob = viewModelScope.launch {
            refreshPlayerCountOnce(
                refreshing = refreshingPlayerCount,
                fetch = { gameRepository.currentPlayerCount(appId) },
                publish = { activePlayers.value = it },
            )
            // Keep the next poll relative to the manual fetch instead of the cancelled loop's
            // previous schedule, which could otherwise fire immediately after the gesture. The
            // refresh indicator has already ended; polling is background maintenance, not the
            // one-shot gesture still being in flight.
            delay(ACTIVE_PLAYERS_POLL_INTERVAL_MS)
            pollActivePlayers(appId)
        }
    }

    private suspend fun pollActivePlayers(appId: Long) {
        while (currentCoroutineContext().isActive) {
            activePlayers.value = gameRepository.currentPlayerCount(appId)
            delay(ACTIVE_PLAYERS_POLL_INTERVAL_MS)
        }
    }

    fun reverseSort() = visit.reverseSort()

    fun setSort(value: AchievementSort) {
        visit.setSort(value)
    }

    fun setFilter(value: AchievementFilter) = visit.setFilter(value)
    internal fun beginVisit(token: String) {
        if (visit.open(token)) {
            activeVisitToken = token
            completionTime.value = CompletionTimeActionState()
        }
        appIdState.value?.let { achievementAction.show(it, token) }
    }

    fun refreshAchievements() = achievementAction.refresh()

    fun toggleFocus() {
        val id = appIdState.value ?: return
        val current = uiState.value
        if (current.loading || current.dismissed || focusChange.value == FocusChange.PENDING) return
        focusChange.value = FocusChange.PENDING
        viewModelScope.launch {
            var result = FocusChange.IDLE
            try {
                if (current.summary.isGoal) gameRepository.untagGoal(id) else gameRepository.tagGoal(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                result = FocusChange.FAILED
            } finally {
                if (appIdState.value == id) focusChange.value = result
            }
        }
    }

    fun findCompletionTime() {
        val id = appIdState.value ?: return
        val current = uiState.value
        if (current.loading || current.dismissed || current.summary.hasHltb || current.gameName.isBlank()) return
        val action = completionTime.value
        if (action.lookup == CompletionTimeLookup.IN_PROGRESS || action.openMatchCenter != null) return

        val requestVisitToken = activeVisitToken
        completionTime.value = CompletionTimeActionState(CompletionTimeLookup.IN_PROGRESS)
        viewModelScope.launch {
            var result = CompletionTimeActionState()
            try {
                val found = hltbRepository.lookupForGame(id, current.gameName)
                // Decide from the persisted outcome, not a stale pre-request queue snapshot.
                result = if (hltbRepository.matchCenterQueue.first().any { it.appId == id }) {
                    CompletionTimeActionState(openMatchCenter = id, visitToken = requestVisitToken)
                } else if (found?.let {
                    it.matchStatus.toDomain() == HltbMatchState.RESOLVED &&
                        (it.mainStoryMinutes != null || it.mainExtraMinutes != null ||
                            it.completionistMinutes != null || it.allStylesMinutes != null)
                } == true) {
                    CompletionTimeActionState()
                } else {
                    CompletionTimeActionState(CompletionTimeLookup.FAILED)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                result = CompletionTimeActionState(CompletionTimeLookup.FAILED)
            } finally {
                if (appIdState.value == id && activeVisitToken == requestVisitToken) completionTime.value = result
            }
        }
    }

    fun consumeOpenMatchCenter(appId: Long) {
        if (completionTime.value.openMatchCenter == appId) {
            completionTime.value = CompletionTimeActionState()
        }
    }

    internal fun endPresentation() {
        stopPolling()
        stopBrowsing()
        achievementAction.leave()
    }

    /**
     * Remove a family-shared game and record the exclusion, so further play does not re-admit it.
     * A no-op for an owned game — the repository guards it in SQL, because the contents of the
     * player's Steam library are not the app's to decide.
     */
    fun removeSharedGame() {
        val appId = appIdState.value ?: return
        viewModelScope.launch {
            if (sharedGames.remove(appId)) _removedSharedGameEvents.emit(Unit)
        }
    }

    /**
     * Set (or clear, with 0 hours) a family-shared game's manual playtime estimate. A no-op for
     * an owned game, a negative input, or a non-finite/out-of-range one (`NaN`/`Infinity` would
     * otherwise throw in `roundToInt()` or overflow the minutes total) — [SetSharedGamePlaytimeUseCase]
     * guards the owned/negative cases and [manualHoursToMinutes] the rest
     * (add-shared-game-playtime-and-filter). [content] already recomputes its summary from the
     * same `GameRepository`/`GamificationUpdater` state this write updates, so no separate
     * refresh event is needed here.
     */
    fun setManualPlaytime(hours: Double) {
        val appId = appIdState.value ?: return
        val minutes = manualHoursToMinutes(hours) ?: return
        viewModelScope.launch { setSharedGamePlaytime(appId, minutes) }
    }

    /**
     * Ask what hiding this game would do. The preview runs the real recompute, so the dialog can
     * state the resulting XP and level rather than an estimate of them; nothing is written until
     * [confirmHide].
     */
    fun requestHide() {
        val appId = appIdState.value ?: return
        if (hidePreviewing.value || hideEffect.value != null) return
        hidePreviewing.value = true
        viewModelScope.launch {
            try {
                hideEffect.value = gameVisibility.previewHide(listOf(appId))
            } finally {
                hidePreviewing.value = false
            }
        }
    }

    /** Apply the disclosed hide. The screen then closes itself, the game having left the library. */
    fun confirmHide() {
        val effect = hideEffect.value ?: return
        hideEffect.value = null
        viewModelScope.launch { gameVisibility.hide(effect.appIds) }
    }

    /** Decline: nothing is hidden, no derived value changes, and no goal is cleared. */
    fun dismissHide() {
        hideEffect.value = null
    }

    internal companion object {
        const val ACTIVE_PLAYERS_POLL_INTERVAL_MS = 30_000L
        const val MINUTES_PER_HOUR = 60
    }
}

/**
 * Runs only the one-shot part of a player-count refresh. Keeping its completion state separate
 * from the follow-up polling loop prevents the pull indicator from remaining active for the
 * entire 30-second cadence (or forever while the loop is alive).
 */
internal suspend fun refreshPlayerCountOnce(
    refreshing: MutableStateFlow<Boolean>,
    fetch: suspend () -> Int?,
    publish: (Int?) -> Unit,
) {
    refreshing.value = true
    try {
        publish(fetch())
    } finally {
        refreshing.value = false
    }
}

/**
 * Validate a manual-hours estimate before it reaches `roundToInt()`. `String.toDoubleOrNull()`
 * accepts `NaN`/`Infinity`, and `NaN.roundToInt()` throws while unbounded values can overflow
 * the minutes total downstream — so non-finite, negative, and out-of-range inputs are rejected
 * here and in the dialog, which disables Save for them (add-shared-game-playtime-and-filter).
 * The ceiling is [SetSharedGamePlaytimeUseCase.MAX_MANUAL_SHARED_MINUTES], not `Int.MAX_VALUE`:
 * a near-max `Int` estimate plus any tracked minutes would overflow the `Int` sums downstream.
 *
 * @return the estimate in whole minutes, or null when [hours] must be rejected rather than written.
 */
internal fun manualHoursToMinutes(hours: Double): Int? {
    if (!hours.isFinite() || hours < 0.0) return null
    val minutes = hours * GameDetailViewModel.MINUTES_PER_HOUR
    if (minutes > SetSharedGamePlaytimeUseCase.MAX_MANUAL_SHARED_MINUTES) return null
    return minutes.roundToInt()
}

/**
 * Parse the dialog's raw text into the minutes [manualHoursToMinutes] accepts. Blank clears the
 * estimate (0); anything that parses to a rejected value — text, a pasted `NaN`/`Infinity`, a
 * negative, or an out-of-range total — yields null so the dialog can disable Save.
 *
 * @return 0 for blank input, whole minutes for a valid estimate, null when Save must stay disabled.
 */
internal fun parseManualHoursInput(input: String): Int? {
    if (input.isBlank()) return 0
    val hours = input.toDoubleOrNull() ?: return null
    return manualHoursToMinutes(hours)
}

/** The flows the screen derives from, gathered before any per-row work. */
private data class DetailLocalInputs(
    val games: List<LibraryGame>,
    val achievements: List<GameAchievement>,
    val trackedByGame: Map<Long, Int>,
    val latestByGame: Map<Long, Long>,
    val importedHistoryTransferAppIds: Set<Long> = emptySet(),
)

internal data class Content(
    val game: LibraryGame?,
    val achievements: List<GameAchievement>,
    val trackedMinutes: Int,
    val latestTrackedAt: Long? = null,
    val config: RuleConfig,
    /** Only consulted for a family-shared game, as the remedy its disclosure points at. */
    val liveMonitorEnabled: Boolean = false,
    /** Whether the optional cloud presence reader is configured as a second observer. */
    val cloudPresenceConfigured: Boolean = false,
    /** True while this game is hidden — the surface showing it closes rather than emptying out. */
    val hidden: Boolean = false,
    /** True while an applied cloud transfer has moved this game's imported minutes into sessions. */
    val importedHistoryTransferApplied: Boolean = false,
)

/**
 * The standing uses the full observed row count and the live global rates. It must not reuse
 * [GameAchievement.rarityPercent], which is intentionally frozen for XP/tier stability.
 */
internal fun Content.toRarityStanding(): RarityStanding.Result? {
    if (achievements.isEmpty() || achievements.any { !it.progressKnown }) return null
    return RarityStanding.derive(
        RarityStanding.Input(
            totalAchievements = achievements.size,
            unlockedAchievements = achievements.count { it.unlocked },
            globalUnlockPercents = achievements.map { it.globalPercent },
        ),
    )
}

internal fun Content.toSummary(rows: List<AchievementUi>, activePlayers: Int?): GameSummaryUi {
    val game = game ?: return GameSummaryUi()
    return GameSummaryUi(
        headerUrl = game.headerUrl,
        iconUrl = game.iconUrl,
        playtimeMinutes = game.playtimeForever,
        importedMinutes = game.backfillMinutes,
        importedHistoryTransferApplied = importedHistoryTransferApplied,
        trackedMinutes = trackedMinutes,
        manualMinutes = game.manualSharedMinutes,
        mainStoryMinutes = game.mainStoryMinutes,
        mainExtraMinutes = game.mainExtraMinutes,
        completionistMinutes = game.completionistMinutes,
        allStylesMinutes = game.allStylesMinutes,
        achievementsUnlocked = if (rows.all { it.progressKnown }) rows.count { it.unlocked } else 0,
        achievementsTotal = if (rows.all { it.progressKnown }) rows.size else 0,
        // The Library's own derivation, called rather than re-written, so the two agree by
        // construction: engine inputs (backfill + tracked minutes), never `playtimeForever`.
        xpContributed = LibraryXp.contribution(
            GameXpInput(
                appId = game.appId,
                // Wider-type sum, clamped: a legacy near-Int.MAX estimate plus tracked minutes
                // must not wrap to a negative XP input.
                minutesPlayed = (game.backfillMinutes.toLong() + game.manualSharedMinutes.toLong() +
                    trackedMinutes.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                completionistMinutes = game.completionistMinutes,
                unlockedRarityPercents = achievements.filter { it.unlocked }.map { it.rarityPercent },
            ),
            config,
        ),
        activePlayers = activePlayers,
        genres = game.genres,
        tags = game.tags,
        recencyState = game.recencyState,
        lastPlayedAt = when (game.source) {
            GameSource.FAMILY_SHARED -> latestTrackedAt
            GameSource.STEAM_OWNED -> game.lastPlayedAt
        },
        isFamilyShared = when (game.source) {
            GameSource.FAMILY_SHARED -> true
            GameSource.STEAM_OWNED -> false
        },
        isGoal = game.isGoal,
        liveMonitorEnabled = liveMonitorEnabled,
        cloudPresenceConfigured = cloudPresenceConfigured,
        steamSyncedAt = game.steamSyncedAt,
        hltbSavedAt = game.hltbSavedAt,
    )
}

/**
 * Resolves the engine's tier/XP for one achievement. Presentation only — the rarity percent that
 * feeds tier and XP is the repository's frozen snapshot, so neither follows the live global percent.
 *
 * Current rates and frozen earned observations are labeled separately.
 */
internal fun GameAchievement.toUi(config: RuleConfig): AchievementUi {
    val percent = rarityPercent
    val tierable = unlocked && percent != null
    // Same ceiling GamificationUpdater recomputes under: a legacy above-ceiling per-tier award
    // bypasses Settings validation, so the raw persisted config cannot reach the engine here
    // (auditfix-session-ledger-integrity, #114).
    val safeConfig = config.coercedToSafeCeilings()
    return AchievementUi(
        apiName = apiName,
        displayName = displayName,
        iconUrl = iconUrl,
        unlocked = unlocked,
        tier = if (tierable) Gamification.tierFor(percent!!) else null,
        // A single achievement's XP is bounded by RuleField's per-tier ceiling (at most
        // 1,000,000), so this narrowing is always exact — unlike a player's accumulated total,
        // one award can never overflow Int.
        xp = if (tierable) {
            Gamification.achievementXp(listOf(AchievementInput(apiName, true, percent)), safeConfig).toInt()
        } else {
            0
        },
        unlockPercent = globalPercent,
        earnedPercent = rarityPercent.takeIf { unlocked },
        unlockedAt = unlockedAt,
        description = description,
        hidden = hidden,
        progressKnown = progressKnown,
    )
}

/** Mixed ordering: unknown keys last, then stable display-name and API-name ties. */
internal fun AchievementSort.comparator(reversed: Boolean = false): Comparator<AchievementUi> {
    val byKey: Comparator<AchievementUi> = when (this) {
        AchievementSort.DATE_ACHIEVED -> compareBy(nullsLast(if (reversed) naturalOrder<Long>() else reverseOrder())) {
            it.unlockedAt
        }
        AchievementSort.RARITY -> compareBy(nullsLast(if (reversed) reverseOrder<Double>() else naturalOrder())) {
            it.unlockPercent
        }
    }
    return byKey.thenBy { it.displayName }.thenBy { it.apiName }
}

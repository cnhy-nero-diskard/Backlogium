package com.example.backlogium.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.data.agent.AgentRepository
import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.hltb.HltbCandidate
import com.example.backlogium.data.repo.AchievementRepository
import com.example.backlogium.data.repo.AchievementCountSummary
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.HltbRepository
import com.example.backlogium.data.repo.HltbRefreshOutcome
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.GameSource
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.NowPlaying
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.toDomain
import com.example.backlogium.domain.GameXpInput
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortPrefs
import com.example.backlogium.domain.LibraryXp
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.ui.search.gameSearchMatchTier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Transient (non-persisted) state of an in-flight or just-finished per-game HLTB lookup. */
enum class HltbFetchOp { IN_PROGRESS, FAILED }

/** Transient state for the inline candidate picker; never persisted with the library row. */
data class HltbPickerUiState(
    val candidates: List<HltbCandidate> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

internal fun HltbPickerUiState.withSearchResult(
    result: Result<List<HltbCandidate>>,
    ownsRequest: Boolean,
): HltbPickerUiState =
    if (!ownsRequest) {
        this
    } else {
        copy(
            candidates = result.getOrDefault(emptyList()),
            loading = false,
            failed = result.isFailure,
        )
    }
/** Transient manual-link state for the inline picker footer. */
data class PickerManualLinkUiState(
    val input: String = "",
    val validationError: String? = null,
    val loading: Boolean = false,
    val preview: HltbCandidate? = null,
    val notFound: Boolean = false,
    val failed: Boolean = false,
    val failureClass: com.example.backlogium.data.hltb.HltbFailureClass? = null,
)

data class GoalGameUi(
    override val appId: Long,
    override val name: String,
    val iconUrl: String,
    /** Store header art, drawn as a faint backdrop behind the row. */
    val headerUrl: String = "",
    /** Steam's portrait hero capsule, used by grid cells. */
    val heroCapsuleUrl: String = "",
    override val playtimeForever: Int,
    /** Steam's rolling two-week playtime — the "recently played" sort key, not displayed. */
    override val playtime2Weeks: Int = 0,
    /** XP this game has contributed to the player's total. Zero is a real value, not "unknown". */
    override val xpContributed: Long = 0L,
    /** HowLongToBeat Completionist length, if resolved. Null → no completion-based progress. */
    val completionistMinutes: Int? = null,
    /** Persisted match status, or NOT_COVERED when no lookup/dataset row has been stored. */
    override val hltbStatus: HltbMatchState = HltbMatchState.NOT_COVERED,
    /** In-flight/failed state of a manual lookup, layered over [hltbStatus]. */
    val fetchOp: HltbFetchOp? = null,
    /** Unlocked/total achievement counts, null when no achievement data is stored yet. */
    val achievementUnlocked: Int? = null,
    val achievementTotal: Int? = null,
    /** True while Steam's live presence reports this exact game as the one running right now. */
    val isCurrentlyPlaying: Boolean = false,
    override val genres: List<GameGenre> = emptyList(),
    /** The one recency signal this game carries, already derived; null when it carries none. */
    val recencyState: GameRecencyState? = null,
    /**
     * Played through Family Sharing rather than owned. Rendered as a short text label on the row,
     * never as colour alone; false for an owned game, which carries no marking at all.
     */
    override val isFamilyShared: Boolean = false,
    override val firstSeenAt: Long? = null,
    override val tags: GameTags? = null,
) : LibraryRow

data class BacklogGameUi(
    override val appId: Long,
    override val name: String,
    val iconUrl: String,
    val headerUrl: String = "",
    val heroCapsuleUrl: String = "",
    override val playtimeForever: Int,
    override val playtime2Weeks: Int = 0,
    override val xpContributed: Long = 0L,
    /**
     * HowLongToBeat Completionist length, if resolved. Present here too: the batch refresh fetches
     * a length for every owned game, so withholding completion progress from untagged rows was a
     * leftover from when only tagged games had a target at all.
     */
    val completionistMinutes: Int? = null,
    override val hltbStatus: HltbMatchState = HltbMatchState.NOT_COVERED,
    val fetchOp: HltbFetchOp? = null,
    val achievementUnlocked: Int? = null,
    val achievementTotal: Int? = null,
    /** True while Steam's live presence reports this exact game as the one running right now. */
    val isCurrentlyPlaying: Boolean = false,
    override val genres: List<GameGenre> = emptyList(),
    /** The one recency signal this game carries, already derived; null when it carries none. */
    val recencyState: GameRecencyState? = null,
    /**
     * Played through Family Sharing rather than owned. Rendered as a short text label on the row,
     * never as colour alone; false for an owned game, which carries no marking at all.
     */
    override val isFamilyShared: Boolean = false,
    override val firstSeenAt: Long? = null,
    override val tags: GameTags? = null,
) : LibraryRow

/** One processed game in a running selection lookup, including structured failure evidence. */
data class HltbLogEntry(val gameName: String, val outcome: HltbRefreshOutcome)

/** One progress snapshot of a running explicit-selection HowLongToBeat lookup. */
data class HltbSelectionProgress(
    val done: Int,
    val total: Int,
    val gameName: String,
    val outcome: HltbRefreshOutcome,
)

/** Stable batch-refresh input kept independent of the current discovery filters. */
data class LibraryBatchGame(
    val appId: Long,
    val name: String,
    val hltbStatus: HltbMatchState,
    val isGoal: Boolean = false,
)

/**
 * How a finished (or stopped) selection lookup went, tallied over every processed game rather
 * than the capped progress log. Raised once as state and consumed by the screen's snackbar, so the
 * result outlives the progress panel that disappears when the run ends.
 */
data class HltbBatchSummary(
    val processed: Int,
    val total: Int,
    val matched: Int,
    val needsReview: Int,
    val noMatch: Int,
    val failed: Int,
    val stopped: Boolean,
    val runId: Long = 0,
)

/** Folds one processed game's outcome into the running tallies. */
internal fun HltbBatchSummary.plus(outcome: HltbRefreshOutcome, done: Int, total: Int): HltbBatchSummary {
    val next = copy(processed = done, total = total)
    return when (outcome) {
        is HltbRefreshOutcome.Refreshed -> when (outcome.state) {
            HltbMatchState.RESOLVED -> next.copy(matched = matched + 1)
            HltbMatchState.NEEDS_REVIEW -> next.copy(needsReview = needsReview + 1)
            HltbMatchState.UNMATCHED, HltbMatchState.NOT_COVERED -> next.copy(noMatch = noMatch + 1)
        }
        HltbRefreshOutcome.NoMatch -> next.copy(noMatch = noMatch + 1)
        is HltbRefreshOutcome.Failed -> next.copy(failed = failed + 1)
    }
}

enum class FocusWrite { IDLE, SAVING, ADDED, FAILED }

data class LibraryUiState(
    val loading: Boolean = true,
    val configured: Boolean = true,
    /** The tracked ("Focus") section, already filtered and sorted for display. */
    val goalGames: List<GoalGameUi> = emptyList(),
    /** The rest of the library ("Your games"), already filtered and sorted for display. */
    val backlog: List<BacklogGameUi> = emptyList(),
    /** The complete visible library, used by tools and selection even when filters hide rows. */
    val allGames: List<LibraryBatchGame> = emptyList(),
    val reviewCount: Int = 0,
    /** Actionable match-center size (NEEDS_REVIEW plus UNMATCHED rescue); drives entry visibility. */
    val matchCenterCount: Int = 0,
    val hltbCandidatesByAppId: Map<Long, List<HltbCandidate>> = emptyMap(),
    val pickerStates: Map<Long, HltbPickerUiState> = emptyMap(),
    val pickerManualLinkStates: Map<Long, PickerManualLinkUiState> = emptyMap(),
    /**
     * One-shot: the appId whose just-finished lookup needs the match center. The active screen
     * navigates on this and clears it via [LibraryViewModel.consumeNeedsAttention] — never a
     * captured callback, which could outlive the composition that started the lookup.
     */
    val needsAttentionAppId: Long? = null,
    val refreshing: Boolean = false,
    val filters: LibraryFilters = LibraryFilters(),
    val readyToPlayConfirmedAt: Long? = null,
    val focusSort: LibrarySortKey = LibrarySortKey.NAME,
    val librarySort: LibrarySortKey = LibrarySortKey.PLAYTIME,
    val focusSortDirection: LibrarySortDirection = focusSort.defaultDirection,
    val librarySortDirection: LibrarySortDirection = librarySort.defaultDirection,
    val density: GameListDensity = GameListDensity.LIST,
    /** All known genres, kept unfiltered so the transient Library catalog remains usable while searching. */
    val availableGenres: List<GameGenre> = emptyList(),
    /** The tags of the visible library, unfiltered like [availableGenres], or why there are none. */
    val tagCatalog: LibraryTagCatalog = LibraryTagCatalog(),
    /**
     * Selected appIds, kept independent of the active filter so hiding a selected game does not
     * silently drop it from the pending refresh.
     */
    val selection: Set<Long> = emptySet(),
    /** Selection can be entered from Library tools before the first game is selected. */
    val selectionMode: Boolean = false,
    /**
     * Whether the library is empty *before* filtering. The full-screen "No games yet" state keys
     * off this, never off the filtered lists: a query matching nothing must not unmount the search
     * field that produced it.
     */
    val libraryEmpty: Boolean = true,
    val batchProgress: HltbSelectionProgress? = null,
    val batchLog: List<HltbLogEntry> = emptyList(),
    /** One-shot result of the last selection lookup; see [LibraryViewModel.consumeBatchSummary]. */
    val batchSummary: HltbBatchSummary? = null,
    val focusBaselineCount: Int = goalGames.size,
    val libraryBaselineCount: Int = backlog.size,
) {
    val query: String get() = filters.query

    /** A filter is active and matched nothing — an in-list empty state, not a blank screen. */
    val noMatches: Boolean
        get() = filters.hasActiveFilters && goalGames.isEmpty() && backlog.isEmpty()
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val gameRepository: GameRepository,
    private val hltbRepository: HltbRepository,
    private val achievementRepository: AchievementRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val credentials: CredentialsRepository,
    private val liveStatusRepository: LiveStatusRepository,
    val visit: LibraryVisitState,
    private val desktopAgent: AgentRepository,
    gameTags: GameTagRepository,
) : ViewModel() {

    /** Per-game manual-lookup state, keyed by appId. Not persisted — cleared on success. */
    private val fetchOps = MutableStateFlow<Map<Long, HltbFetchOp>>(emptyMap())
    private val pickerStates = MutableStateFlow<Map<Long, HltbPickerUiState>>(emptyMap())
    private val pickerJobs = mutableMapOf<Long, Job>()
    private val pickerManualLinkStates = MutableStateFlow<Map<Long, PickerManualLinkUiState>>(emptyMap())
    private val pickerManualLinkJobs = mutableMapOf<Long, Job>()

    /**
     * One-shot signal that a finished per-game lookup needs the match center (see [refreshGame]).
     * The ViewModel holds the appId as state rather than invoking a captured navigation lambda:
     * the lookup job lives in `viewModelScope` and can outlive the composition that started it
     * (dialog dismissed, tab changed, configuration change), so the active screen consumes this
     * under lifecycle collection and performs the navigation itself. Cleared by [consumeNeedsAttention].
     */
    private val needsAttention = MutableStateFlow<Long?>(null)

    /** Shared discovery filters survive destination disposal for the current visit. */
    private val filters = visit.filters

    /** Transient multi-select for the targeted refresh. Never persisted (see [clearSelection]). */
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val selectionMode = MutableStateFlow(false)

    /**
     * The running explicit-selection lookup, owned by this ViewModel rather than WorkManager: it
     * runs only while this screen is watching it, and leaving the screen cancels it — there is no
     * detached background HLTB work any more. Every game already processed keeps the data it
     * received, since each result is written to Room as it is looked up.
     */
    private val selectionLookup = MutableStateFlow(SelectionLookupState())
    private var lastLookupId = 0L
    private var selectionLookupJob: Job? = null

    private val content = combine(
        gameRepository.library,
        combine(hltbRepository.reviewQueue, hltbRepository.matchCenterQueue, ::Pair),
        credentials.credentialsStateFlow,
        liveStatusRepository.nowPlaying,
        // The lookup reports its progress often, and the library must not be rebuilt each time.
        gameTags.status.map { it.noticeWithoutTags() }.distinctUntilChanged(),
    ) { games, queues, credState, nowPlaying, noticeWithoutTags ->
        val (reviewQueue, matchCenterQueue) = queues
        val (goals, backlog) = games.partition(LibraryGame::isGoal)
        // Preserve the batch tool's Focus-name, then backlog-playtime order.
        val batchGames = goals.sortedBy(LibraryGame::name) + backlog.sortedWith(
            compareByDescending(LibraryGame::playtimeForever).thenBy(LibraryGame::name),
        )
        LibraryContent(
            configured = credState is CredentialsState.Configured,
            goals = goals,
            backlog = backlog,
            batchGames = batchGames.map { LibraryBatchGame(it.appId, it.name, it.hltbMatchState, it.isGoal) },
            reviewCount = reviewQueue.size,
            matchCenterCount = matchCenterQueue.size,
            hltbCandidatesByAppId = reviewQueue.associate { it.appId to it.candidates },
            playingAppId = (nowPlaying as? NowPlaying.InGame)?.gameId,
            tagCatalog = libraryTagCatalog(games.map(LibraryGame::tags), noticeWithoutTags),
        )
    }

    /**
     * The XP badge's inputs. `ruleConfig` is combined in like any other input rather than letting
     * the engine's `cfg` default apply: [RuleConfig] is user-tunable and persisted, and every other
     * caller threads the stored value — a defaulted config would compile and render plausible
     * numbers that do not add up to the player's total.
     */
    private val xpInputs = combine(
        sessionRepository.trackedMinutesByGame,
        achievementRepository.unlockedRarityByGame,
        settings.ruleConfig,
    ) { tracked, rarity, cfg -> XpInputs(tracked, rarity, cfg) }

    private val pickerCombined = combine(
        pickerStates,
        pickerManualLinkStates,
        needsAttention,
        ::Triple,
    )

    private val selectionPrefs = combine(selection, selectionMode) { selection, mode ->
        SelectionPrefs(selection = selection, selectionMode = mode)
    }

    private val viewPrefs = combine(
        combine(filters, selectionPrefs, fetchOps, pickerCombined, settings.librarySort) {
                filters, selectionPrefs, ops, pickerTriple, sort ->
            val (pickerStates, manualLinkStates, needsAttention) = pickerTriple
            ViewPrefs(
                filters = filters,
                selection = selectionPrefs.selection,
                selectionMode = selectionPrefs.selectionMode,
                ops = ops,
                pickerStates = pickerStates,
                pickerManualLinkStates = manualLinkStates,
                needsAttention = needsAttention,
                sort = sort,
                density = GameListDensity.LIST,
            )
        },
        settings.libraryDensity,
        desktopAgent.state.map { it.report }.distinctUntilChanged().onEach {
            // The retained visit also gates Library's first presentation when returning to the tab.
            filters.update { current -> current.forReport(desktopAgent.state.value.report) }
        },
    ) { prefs, density, report -> prefs.copy(density = density, report = report) }

    val uiState: StateFlow<LibraryUiState> = combine(
        content,
        xpInputs,
        achievementRepository.counts,
        viewPrefs,
        selectionLookup,
    ) { content, xp, counts, view, lookup ->
        val filters = view.filters.forReport(view.report)
        val goals = content.goals
            .map { it.toGoalUi(xp, counts, view.ops, content.playingAppId) }
            .filterByLibraryFilters(filters, view.report)
            .sortedFor(
                key = view.sort.focus,
                direction = view.sort.focusDirection,
                query = view.filters.query,
            )
        val backlog = content.backlog
            .map { it.toBacklogUi(xp, counts, view.ops, content.playingAppId) }
            .filterByLibraryFilters(filters, view.report)
            .sortedFor(
                key = view.sort.library,
                direction = view.sort.libraryDirection,
                query = view.filters.query,
            )
        LibraryUiState(
            loading = false,
            configured = content.configured,
            goalGames = goals,
            backlog = backlog,
            allGames = content.batchGames,
            focusBaselineCount = content.goals.size,
            libraryBaselineCount = content.backlog.size,
            reviewCount = content.reviewCount,
            matchCenterCount = content.matchCenterCount,
            hltbCandidatesByAppId = content.hltbCandidatesByAppId,
            pickerStates = view.pickerStates,
            pickerManualLinkStates = view.pickerManualLinkStates,
            needsAttentionAppId = view.needsAttention,
            refreshing = lookup.running,
            filters = filters,
            readyToPlayConfirmedAt = view.report?.confirmedAt,
            focusSort = view.sort.focus,
            librarySort = view.sort.library,
            focusSortDirection = view.sort.focusDirection,
            librarySortDirection = view.sort.libraryDirection,
            density = view.density,
            availableGenres = content.goals
                .asSequence()
                .plus(content.backlog.asSequence())
                .flatMap { it.genres.asSequence() }
                .toList(),
            tagCatalog = content.tagCatalog,
            selection = view.selection,
            selectionMode = view.selectionMode,
            libraryEmpty = content.goals.isEmpty() && content.backlog.isEmpty(),
            batchProgress = lookup.progress,
            batchLog = lookup.log,
            batchSummary = lookup.summary,
        )
    }.stateIn(
        scope = viewModelScope,
        // Keep the retained destination's filtered content current for identity-based restoration.
        started = SharingStarted.Eagerly,
        initialValue = LibraryUiState(),
    )

    fun tagGoal(appId: Long) = viewModelScope.launch {
        gameRepository.tagGoal(appId)
    }

    fun untagGoal(appId: Long) = viewModelScope.launch {
        gameRepository.untagGoal(appId)
    }

    fun setQuery(value: String) {
        filters.update { it.copy(query = value) }
    }

    fun clearQuery() {
        filters.update { it.copy(query = "") }
    }

    fun toggleGenreFilter(id: String) {
        filters.update { it.toggleGenre(id) }
    }

    fun clearGenreFilter(id: String) {
        filters.update { it.clearGenre(id) }
    }

    fun clearGenreFilters() {
        filters.update { it.copy(selectedGenreIds = emptySet()) }
    }

    fun toggleTagFilter(id: String, label: String, excluded: Boolean) {
        filters.update { it.toggleTag(id, label, excluded) }
    }

    fun clearTagFilter(id: String) {
        filters.update { it.clearTag(id) }
    }

    fun clearTagFilters() {
        filters.update(LibraryFilters::clearTags)
    }

    fun setMatchAllTags(enabled: Boolean) {
        filters.update { it.copy(matchAllTags = enabled) }
    }

    fun setNotCoveredOnly(enabled: Boolean) {
        filters.update { it.copy(notCoveredOnly = enabled) }
    }

    fun setFamilySharedOnly(enabled: Boolean) {
        filters.update { it.copy(familySharedOnly = enabled) }
    }

    fun setReadyToPlayOnly(enabled: Boolean) {
        val pairingId = desktopAgent.state.value.report?.pairingId.takeIf { enabled }
        filters.update { it.copy(readyToPlayPairingId = pairingId) }
    }

    fun clearFilters() {
        filters.value = LibraryFilters()
    }

    fun setFocusSort(key: LibrarySortKey) = viewModelScope.launch {
        settings.setFocusSort(key)
    }

    fun setLibrarySort(key: LibrarySortKey) = viewModelScope.launch {
        settings.setLibrarySort(key)
    }

    fun setFocusSortDirection(direction: LibrarySortDirection) = viewModelScope.launch {
        settings.setFocusSortDirection(direction)
    }

    fun setLibrarySortDirection(direction: LibrarySortDirection) = viewModelScope.launch {
        settings.setLibrarySortDirection(direction)
    }

    fun setDensity(density: GameListDensity) = viewModelScope.launch {
        settings.setLibraryDensity(density)
    }

    /** Add or remove one game from the selection; removing the last one exits selection mode. */
    fun toggleSelection(appId: Long) {
        val next = if (appId in selection.value) selection.value - appId else selection.value + appId
        selection.value = next
        selectionMode.value = next.isNotEmpty()
    }

    /** Enter selection mode without selecting a game, for the labeled tools action. */
    fun enterSelectionMode() {
        selectionMode.value = true
    }

    /** Select every game in the library, including games the active filters hide. */
    fun selectAll() {
        selection.value = uiState.value.allGames.mapTo(LinkedHashSet()) { it.appId }
        selectionMode.value = true
    }

    private val focusWriteState = MutableStateFlow(FocusWrite.IDLE)
    val focusWrite: StateFlow<FocusWrite> = focusWriteState

    fun consumeFocusResult(result: FocusWrite) {
        focusWriteState.compareAndSet(result, FocusWrite.IDLE)
    }

    fun addSelectionToFocus() {
        val selected = selection.value
        if (selected.isEmpty() || focusWriteState.value == FocusWrite.SAVING) return
        focusWriteState.value = FocusWrite.SAVING
        viewModelScope.launch {
            try {
                gameRepository.tagGoals(selected) {
                    // A later selection belongs to the user, even if the previous write just finished.
                    if (selection.value === selected) {
                        clearSelection()
                        focusWriteState.value = FocusWrite.ADDED
                    } else {
                        focusWriteState.value = FocusWrite.IDLE
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                focusWriteState.value = FocusWrite.FAILED
            }
        }
    }

    /** Drop the whole selection. Called on navigation away, so nothing outlives the screen. */
    fun clearSelection() {
        selection.value = emptySet()
        selectionMode.value = false
    }

    /**
     * Run the HowLongToBeat lookup over an explicit [games] selection (appId to name),
     * unconditionally — an explicit selection is always looked up regardless of any cached or
     * dataset-supplied data. Runs on this ViewModel's own scope: leaving the screen cancels it,
     * and any game already processed keeps the data it received, since each result is written to
     * Room as it is looked up. Cleared afterward so the action bar does not linger over a run the
     * user can already see in the progress panel.
     */
    fun refreshSelection(games: List<Pair<Long, String>>) {
        if (games.isEmpty()) return
        clearSelection()
        selectionLookupJob?.cancel()
        selectionLookupJob = viewModelScope.launch {
            selectionLookup.value = SelectionLookupState(running = true)
            var tally = HltbBatchSummary(0, games.size, 0, 0, 0, 0, stopped = false, runId = ++lastLookupId)
            try {
                hltbRepository.refreshSelection(games) { done, total, name, outcome ->
                    tally = tally.plus(outcome, done, total)
                    selectionLookup.update { current ->
                        current.copy(
                            progress = HltbSelectionProgress(done, total, name, outcome),
                            log = (current.log + HltbLogEntry(name, outcome)).takeLast(SELECTION_LOG_LIMIT),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                tally = tally.copy(stopped = true)
                throw cancelled
            } finally {
                // A run that processed nothing has nothing to report.
                selectionLookup.value = SelectionLookupState(summary = tally.takeIf { it.processed > 0 })
            }
        }
    }

    /**
     * Force a fresh HowLongToBeat lookup for a single game (ignoring the cache) and surface the
     * outcome: [HltbFetchOp.IN_PROGRESS] while it runs, then either [HltbFetchOp.FAILED] (the
     * request itself failed — cached data is left intact) or the persisted match status once it
     * succeeds (matched / needs review / no match). When the persisted result requires a manual
     * match decision (ambiguous or no match), the appId is raised as one-shot state (see
     * [needsAttention]) so the active screen can jump into the match center: holding it as state,
     * not invoking a callback, keeps the completion signal alive across the originating
     * composition being disposed or recreated while this `viewModelScope` job is still running.
     */
    fun refreshGame(appId: Long, name: String) = viewModelScope.launch {
        fetchOps.update { it + (appId to HltbFetchOp.IN_PROGRESS) }
        val result = hltbRepository.refresh(appId, name)
        fetchOps.update {
            if (result == null) it + (appId to HltbFetchOp.FAILED) else it - appId
        }
        when (result?.matchStatus.toDomain()) {
            HltbMatchState.NEEDS_REVIEW, HltbMatchState.UNMATCHED -> needsAttention.value = appId
            else -> Unit
        }
    }

    /** Consume the one-shot match-center request raised by [refreshGame]. */
    fun consumeNeedsAttention() {
        needsAttention.value = null
    }

    fun resolveMatch(appId: Long, candidate: HltbCandidate) = viewModelScope.launch {
        hltbRepository.replaceMatch(appId, candidate)
    }

    fun changeMatch(appId: Long, name: String) {
        pickerJobs.remove(appId)?.cancel()
        pickerStates.update { it + (appId to HltbPickerUiState(loading = true)) }
        lateinit var job: Job
        job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val result = try {
                Result.success(hltbRepository.searchCandidates(name))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure<List<HltbCandidate>>(error)
            }
            pickerStates.update { states ->
                val current = states[appId] ?: return@update states
                // Request identity is checked at publish time: only the current input, job, or date may publish.
                // Keep this in sync across OnboardingViewModel, LibraryViewModel.changeMatch(), and HistoryScreen.
                val ownsRequest = pickerJobs[appId] === job
                states + (appId to current.withSearchResult(result, ownsRequest))
            }
        }
        pickerJobs[appId] = job
        job.invokeOnCompletion {
            if (pickerJobs[appId] === job) pickerJobs.remove(appId)
        }
        job.start()
    }

    fun clearPicker(appId: Long) {
        pickerJobs.remove(appId)?.cancel()
        pickerStates.update { it - appId }
        clearPickerManualLink(appId)
    }

    fun updatePickerManualLinkInput(appId: Long, input: String) {
        pickerManualLinkStates.update { map ->
            val existing = map[appId] ?: PickerManualLinkUiState()
            map + (appId to existing.copy(input = input, validationError = null, notFound = false, failed = false, preview = null))
        }
    }

    fun previewPickerManualLink(appId: Long) {
        if (pickerManualLinkJobs[appId]?.isActive == true) return
        val state = pickerManualLinkStates.value[appId] ?: PickerManualLinkUiState()
        if (state.loading) return
        val input = state.input.trim()
        if (input.isEmpty()) {
            pickerManualLinkStates.update { it + (appId to state.copy(validationError = "Enter an HLTB link")) }
            return
        }
        pickerManualLinkStates.update { it + (appId to state.copy(loading = true, validationError = null, notFound = false, failed = false, preview = null)) }
        val job = viewModelScope.launch {
            // Resolve into the *latest* entry, never the snapshot taken before launch, and drop a
            // result whose submitted input was since edited (clearing loading so the new input
            // can be previewed) — a stale preview must never overwrite newer user input.
            val resolved: (PickerManualLinkUiState) -> PickerManualLinkUiState = when (val result = hltbRepository.previewLinkedCandidate(input)) {
                is com.example.backlogium.data.repo.ManualLinkPreviewResult.Preview -> {
                    { it.copy(loading = false, preview = result.candidate) }
                }
                is com.example.backlogium.data.repo.ManualLinkPreviewResult.Invalid -> {
                    { it.copy(loading = false, validationError = "Invalid HLTB link: ${result.reason}") }
                }
                is com.example.backlogium.data.repo.ManualLinkPreviewResult.NotFound -> {
                    { it.copy(loading = false, notFound = true) }
                }
                is com.example.backlogium.data.repo.ManualLinkPreviewResult.Failed -> {
                    { it.copy(loading = false, failed = true, failureClass = result.failureClass) }
                }
            }
            pickerManualLinkStates.update { map ->
                val current = map[appId] ?: return@update map
                val next = if (current.input.trim() == input) resolved(current) else current.copy(loading = false)
                map + (appId to next)
            }
        }
        pickerManualLinkJobs[appId] = job
        job.invokeOnCompletion { if (pickerManualLinkJobs[appId] === job) pickerManualLinkJobs.remove(appId) }
    }

    fun dismissPickerManualLinkPreview(appId: Long) {
        pickerManualLinkJobs[appId]?.cancel()
        pickerManualLinkJobs.remove(appId)
        pickerManualLinkStates.update { map ->
            val existing = map[appId] ?: return@update map
            map + (appId to existing.copy(preview = null, loading = false, notFound = false, failed = false, validationError = null))
        }
    }

    fun clearPickerManualLink(appId: Long) {
        pickerManualLinkJobs[appId]?.cancel()
        pickerManualLinkJobs.remove(appId)
        pickerManualLinkStates.update { it - appId }
    }

    fun confirmPickerManualLink(appId: Long) = viewModelScope.launch {
        val preview = pickerManualLinkStates.value[appId]?.preview ?: return@launch
        hltbRepository.replaceMatch(appId, preview)
        clearPicker(appId)
    }

    /** The screen has shown the last lookup's summary. */
    fun consumeBatchSummary(runId: Long) = selectionLookup.update {
        if (it.summary?.runId == runId) it.copy(summary = null) else it
    }

    /** Stop a running selection lookup. Every game already processed keeps its data. */
    fun stopHltbRefresh() = selectionLookupJob?.cancel()

    private companion object {
        /** The log is a progress aid, not a record: only the recent tail is worth keeping. */
        const val SELECTION_LOG_LIMIT = 50
    }
}

/** The unfiltered partitions of one visible library snapshot. */
private data class LibraryContent(
    val configured: Boolean,
    val goals: List<LibraryGame>,
    val backlog: List<LibraryGame>,
    val batchGames: List<LibraryBatchGame>,
    val reviewCount: Int,
    val matchCenterCount: Int,
    val hltbCandidatesByAppId: Map<Long, List<HltbCandidate>>,
    /** appId of the game Steam's live presence reports as running right now, if any. */
    val playingAppId: Long?,
    val tagCatalog: LibraryTagCatalog,
)

/** Everything the XP badge needs, gathered once per change rather than per row. */
internal data class XpInputs(
    val trackedByGame: Map<Long, Int>,
    val rarityByGame: Map<Long, List<Double?>>,
    val cfg: RuleConfig,
)

/** Transient view state (filter, selection, in-flight lookups) plus the persisted sort choices. */
private data class ViewPrefs(
    val filters: LibraryFilters,
    val selection: Set<Long>,
    val selectionMode: Boolean,
    val ops: Map<Long, HltbFetchOp>,
    val pickerStates: Map<Long, HltbPickerUiState>,
    val pickerManualLinkStates: Map<Long, PickerManualLinkUiState> = emptyMap(),
    /** One-shot match-center navigation request; see [LibraryViewModel.consumeNeedsAttention]. */
    val needsAttention: Long? = null,
    val sort: LibrarySortPrefs,
    val density: GameListDensity,
    val report: InstalledReport? = null,
)

private data class SelectionPrefs(
    val selection: Set<Long>,
    val selectionMode: Boolean,
)

/** The running selection lookup's state: whether it is active, its latest snapshot, and its log. */
private data class SelectionLookupState(
    val running: Boolean = false,
    val progress: HltbSelectionProgress? = null,
    val log: List<HltbLogEntry> = emptyList(),
    val summary: HltbBatchSummary? = null,
)

internal fun LibraryGame.toGoalUi(
    xp: XpInputs,
    counts: Map<Long, AchievementCountSummary>,
    ops: Map<Long, HltbFetchOp>,
    playingAppId: Long?,
) = GoalGameUi(
    appId = appId,
    name = name,
    iconUrl = iconUrl,
    headerUrl = headerUrl,
    heroCapsuleUrl = heroCapsuleUrl,
    playtimeForever = displayedPlaytimeMinutes(xp),
    playtime2Weeks = playtime2Weeks,
    xpContributed = xpContribution(xp),
    completionistMinutes = completionistMinutes,
    hltbStatus = hltbMatchState,
    fetchOp = ops[appId],
    achievementUnlocked = counts[appId]?.unlocked,
    achievementTotal = counts[appId]?.total,
    isCurrentlyPlaying = appId == playingAppId,
    genres = genres,
    recencyState = recencyState,
    firstSeenAt = firstSeenAt,
    tags = tags,
    isFamilyShared = when (source) {
        GameSource.FAMILY_SHARED -> true
        GameSource.STEAM_OWNED -> false
    },
)

internal fun LibraryGame.toBacklogUi(
    xp: XpInputs,
    counts: Map<Long, AchievementCountSummary>,
    ops: Map<Long, HltbFetchOp>,
    playingAppId: Long?,
) = BacklogGameUi(
    appId = appId,
    name = name,
    iconUrl = iconUrl,
    headerUrl = headerUrl,
    heroCapsuleUrl = heroCapsuleUrl,
    playtimeForever = displayedPlaytimeMinutes(xp),
    playtime2Weeks = playtime2Weeks,
    xpContributed = xpContribution(xp),
    completionistMinutes = completionistMinutes,
    hltbStatus = hltbMatchState,
    fetchOp = ops[appId],
    achievementUnlocked = counts[appId]?.unlocked,
    achievementTotal = counts[appId]?.total,
    isCurrentlyPlaying = appId == playingAppId,
    genres = genres,
    recencyState = recencyState,
    firstSeenAt = firstSeenAt,
    tags = tags,
    isFamilyShared = when (source) {
        GameSource.FAMILY_SHARED -> true
        GameSource.STEAM_OWNED -> false
    },
)

/**
 * The playtime figure the Library shows, sorts by, and measures completion progress against.
 *
 * For an owned game this is Steam's lifetime total, unchanged. For a family-shared game Steam
 * reports no total at all, so `playtimeForever` is structurally 0 and using it would render a game
 * with a real history of sessions as "0m" — and sort it to the bottom of every playtime ordering.
 * The observed session minutes are the only playtime such a game has, and the row labels them as
 * observed rather than presenting them as a Steam total. [manualSharedMinutes] is added on top —
 * the player's own estimate, additive with what was actually tracked
 * (add-shared-game-playtime-and-filter).
 */
internal fun LibraryGame.displayedPlaytimeMinutes(xp: XpInputs): Int = when (source) {
    GameSource.STEAM_OWNED -> playtimeForever
    // Wider-type sum, clamped: a legacy near-Int.MAX estimate plus tracked minutes must not wrap.
    GameSource.FAMILY_SHARED -> ((xp.trackedByGame[appId]?.toLong() ?: 0L) + manualSharedMinutes.toLong())
        .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

/**
 * This game's XP contribution, from the engine's own inputs: frozen backfill plus tracked session
 * minutes (never `playtimeForever`, which includes pre-install hours that only count when the
 * player imported history), tapered against its completionist length, plus its unlocked
 * achievements' rarity XP.
 */
private fun LibraryGame.xpContribution(xp: XpInputs): Long = LibraryXp.contribution(
    GameXpInput(
        appId = appId,
        minutesPlayed = backfillMinutes + (xp.trackedByGame[appId] ?: 0),
        completionistMinutes = completionistMinutes,
        unlockedRarityPercents = xp.rarityByGame[appId].orEmpty(),
    ),
    xp.cfg,
)

/** Case-insensitive name-or-genre filter ranked by the strongest match tier. */
internal fun <T : LibraryRow> List<T>.matching(query: String): List<T> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return this
    return mapNotNull { game ->
        gameSearchMatchTier(
            query = trimmed,
            name = game.name,
            genreLabels = game.genres.asSequence().map(GameGenre::label).asIterable(),
        )?.let { tier -> game to tier }
    }
        .sortedBy { (_, tier) -> tier.ordinal }
        .map { (game, _) -> game }
}

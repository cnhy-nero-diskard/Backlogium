package com.example.backlogium.ui.collections

import com.example.backlogium.R
import androidx.annotation.StringRes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.data.repo.AchievementRepository
import com.example.backlogium.data.repo.AchievementCountSummary
import com.example.backlogium.data.repo.CollectionRepository
import com.example.backlogium.data.repo.CollectionSaveDraft
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.NowPlaying
import com.example.backlogium.data.repo.PersonalPaceRepository
import com.example.backlogium.data.repo.SessionRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.CollectionBanner
import com.example.backlogium.domain.CollectionMemberSignals
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionMembershipState
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionSummary
import com.example.backlogium.domain.CollectionTimeBasis
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.displayedPlaytimeMinutes
import com.example.backlogium.domain.PersonalPaceProfile
import com.example.backlogium.domain.CurrentDateProvider
import com.example.backlogium.domain.defaultSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** One collection member: identity plus the local metrics shown in overview and edit surfaces. */
data class CollectionMemberUi(
    val appId: Long,
    val name: String,
    val iconUrl: String?,
    val headerUrl: String = "",
    val heroCapsuleUrl: String = "",
    val done: Boolean = false,
    val playtimeMinutes: Int = 0,
    val achievementsUnlocked: Int? = null,
    val achievementsTotal: Int? = null,
    val sessionCount: Int = 0,
    val mainStoryMinutes: Int? = null,
    val mainExtraMinutes: Int? = null,
    val completionistMinutes: Int? = null,
    val allStylesMinutes: Int? = null,
    /** Set only for read-only derived collections that need to explain completion. */
    val completionBasis: com.example.backlogium.domain.CompletionBasis? = null,
    /** Family-shared playtime is observed by Backlogium rather than a Steam lifetime total. */
    val isFamilyShared: Boolean = false,
    val isCurrentlyPlaying: Boolean = false,
)

private fun LibraryGame.displayedPlaytimeMinutes(trackedByGame: Map<Long, Int>): Int =
    source.displayedPlaytimeMinutes(playtimeForever, trackedByGame[appId] ?: 0, manualSharedMinutes)

/** Full management-screen state for one collection (create or edit), all local/offline-first. */
data class CollectionUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val collectionId: Long = 0L,
    val name: String = "",
    val description: String = "",
    val mode: CollectionMode = CollectionMode.BASIC,
    val sort: CollectionSort = CollectionSort.NAME,
    val density: GameListDensity = GameListDensity.LIST,
    val targetDate: LocalDate? = null,
    val accent: CollectionAccent? = null,
    val timeBasis: CollectionTimeBasis = CollectionTimeBasis.COMPLETIONIST,
    val banner: CollectionBanner? = null,
    val today: LocalDate = LocalDate.now(),
    /** Current members in their editing sequence (queue order for ordered-queue collections). */
    val members: List<CollectionMemberUi> = emptyList(),
    /** Every library game, so the add-games control can offer them without a second source. */
    val libraryGames: List<LibraryGame> = emptyList(),
    /** Set true after save/delete to trigger navigation back to Home. */
    val done: Boolean = false,
    /** True while save is in flight; guards against double taps and disables controls. */
    val saving: Boolean = false,
    @get:StringRes val saveError: Int? = null,
    internal val draftVersion: Long = 0L,
) {
    /** Library games not already members — the add-games control's pool. */
    val addableGames: List<LibraryGame>
        get() {
            val memberIds = members.mapTo(mutableSetOf()) { it.appId }
            return libraryGames.filter { it.appId !in memberIds }
        }
}


/**
 * Owns the collection management screen (tasks 4.2–4.6): create/edit of a collection's name,
 * mode, sort, accent, and deadline; add/remove of games; move up/down reordering and manual
 * done toggles for ordered-queue collections; and delete. Renders purely from local state
 * (Room + cached library) — no network. Membership edits are buffered and persisted through the
 * repository-owned transaction on save, so cancelling (popping back) discards them.
 */
@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val collectionRepository: CollectionRepository,
    private val gameRepository: GameRepository,
    private val hiddenGamesRepository: HiddenGamesRepository,
    private val achievementRepository: AchievementRepository,
    private val sessionRepository: SessionRepository,
    private val personalPaceRepository: PersonalPaceRepository,
    private val settings: SettingsRepository,
    private val liveStatusRepository: LiveStatusRepository,
    private val currentDate: CurrentDateProvider,
) : ViewModel() {

    /** 0 when creating a new collection; otherwise the collection being edited. */
    val collectionId: Long = savedStateHandle.get<Long>("collectionId") ?: 0L

    private val draft = MutableStateFlow(Draft())
    private val _loaded = MutableStateFlow(collectionId == 0L)
    private val _done = MutableStateFlow(false)
    private val _saving = MutableStateFlow(false)
    private val _saveError = MutableStateFlow<Int?>(null)

    init {
        if (collectionId != 0L) {
            viewModelScope.launch {
                reloadCommittedDraft()
                _loaded.value = true
            }
        }
    }

    /** Loading a saved collection replaces every draft field in a single state update. */
    private data class Draft(
        val name: String = "",
        val description: String? = null,
        val mode: CollectionMode = CollectionMode.BASIC,
        val sort: CollectionSort = CollectionSort.NAME,
        val targetDate: LocalDate? = null,
        val accent: CollectionAccent? = null,
        val timeBasis: CollectionTimeBasis = CollectionTimeBasis.COMPLETIONIST,
        val memberAppIds: List<Long> = emptyList(),
        val doneMarks: Set<Long> = emptySet(),
        val membershipBaseline: List<CollectionMembershipState>? = null,
        val version: Long = 0L,
    )

    private data class Session(
        val draft: Draft,
        val loaded: Boolean,
        val done: Boolean,
        val saving: Boolean,
    )

    private val session = combine(draft, _loaded, _done, _saving, ::Session)

    private data class LibraryMetrics(
        val games: List<LibraryGame>,
        val achievementsByGame: Map<Long, AchievementCountSummary>,
        val sessionCountByGame: Map<Long, Int>,
        val trackedMinutesByGame: Map<Long, Int>,
        val personalPace: PersonalPaceProfile,
        val hiddenAppIds: Set<Long> = emptySet(),
    )

    private val libraryMetrics: StateFlow<LibraryMetrics> = combine(
        gameRepository.library,
        achievementRepository.counts,
        sessionRepository.sessionCountByGame,
        sessionRepository.trackedMinutesByGame,
        personalPaceRepository.profile,
    ) { games, achievementsByGame, sessionCountByGame, trackedMinutesByGame, personalPace ->
        LibraryMetrics(games, achievementsByGame, sessionCountByGame, trackedMinutesByGame, personalPace)
    }.combine(hiddenGamesRepository.hiddenAppIds) { metrics, hidden ->
        metrics.copy(hiddenAppIds = hidden)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        LibraryMetrics(emptyList(), emptyMap(), emptyMap(), emptyMap(), PersonalPaceProfile.empty()),
    )

    // The date is an input for the same reason as on Home: a target-date banner counts down, and a
    // countdown resolved only when data changes is wrong from midnight until the next sync.
    val uiState: StateFlow<CollectionUiState> = combine(
        libraryMetrics,
        session,
        settings.collectionDensity,
        liveStatusRepository.nowPlaying,
        currentDate.currentDate,
    ) { metrics, s, density, nowPlaying, today ->
        val gamesById = metrics.games.associateBy { it.appId }
        val playingAppId = (nowPlaying as? NowPlaying.InGame)?.gameId
        // Hiding during an editing session must take effect here, not on the next visit: the
        // buffer below is a snapshot taken when the screen opened, so a game hidden from this
        // screen's own detail sheet would otherwise linger as a member whose game has left the
        // library — indistinguishable from a genuinely dangling row, and rendered as one. The
        // buffer keeps the id so saving still round-trips the membership hiding retains.
        val memberSignals = s.draft.memberAppIds.filterNot { it in metrics.hiddenAppIds }.map { appId ->
            val game = gamesById[appId]
            CollectionMemberSignals(
                appId = appId,
                name = game?.name,
                playtimeMinutes = game?.displayedPlaytimeMinutes(metrics.trackedMinutesByGame) ?: 0,
                completionistMinutes = game?.completionistMinutes,
                mainStoryMinutes = game?.mainStoryMinutes,
                mainExtraMinutes = game?.mainExtraMinutes,
                allStylesMinutes = game?.allStylesMinutes,
                achievementsUnlocked = metrics.achievementsByGame[appId]?.unlocked,
                achievementsTotal = metrics.achievementsByGame[appId]?.total,
                manualDone = appId in s.draft.doneMarks,
            )
        }
        // The stored sequence remains the source of truth for queue editing, while non-queue
        // collections render through their selected sort so newly added members land correctly.
        val orderedMemberSignals = CollectionSummary.order(
            mode = s.draft.mode,
            sort = s.draft.sort,
            members = memberSignals,
        )
        val banner = CollectionSummary.derive(
            mode = s.draft.mode,
            sort = s.draft.sort,
            targetDate = s.draft.targetDate,
            members = memberSignals,
            today = today,
            timeBasis = s.draft.timeBasis,
            personalPace = metrics.personalPace,
        )
        CollectionUiState(
            loading = !s.loaded,
            isNew = collectionId == 0L,
            collectionId = collectionId,
            name = s.draft.name,
            description = s.draft.description.orEmpty(),
            mode = s.draft.mode,
            sort = s.draft.sort,
            density = density,
            targetDate = s.draft.targetDate,
            accent = s.draft.accent,
            timeBasis = s.draft.timeBasis,
            banner = banner,
            today = today,
            members = orderedMemberSignals.map { member ->
                val appId = member.appId
                val game = gamesById[appId]
                CollectionMemberUi(
                    appId = appId,
                    // A dangling member (game absent from the library) stays listed under a
                    // readable fallback so it can still be removed; the pure summary omits it.
                    name = game?.name ?: "Game $appId",
                    iconUrl = game?.iconUrl,
                    headerUrl = game?.headerUrl.orEmpty(),
                    heroCapsuleUrl = game?.heroCapsuleUrl.orEmpty(),
                    done = appId in s.draft.doneMarks,
                    playtimeMinutes = game?.displayedPlaytimeMinutes(metrics.trackedMinutesByGame) ?: 0,
                    achievementsUnlocked = metrics.achievementsByGame[appId]?.unlocked,
                    achievementsTotal = metrics.achievementsByGame[appId]?.total,
                    sessionCount = metrics.sessionCountByGame[appId] ?: 0,
                    mainStoryMinutes = game?.mainStoryMinutes,
                    mainExtraMinutes = game?.mainExtraMinutes,
                    completionistMinutes = game?.completionistMinutes,
                    allStylesMinutes = game?.allStylesMinutes,
                    isFamilyShared = game?.source == GameSource.FAMILY_SHARED,
                    isCurrentlyPlaying = appId == playingAppId,
                )
            },
            libraryGames = metrics.games,
            done = s.done,
            saving = s.saving,
            draftVersion = s.draft.version,
        )
    }.combine(_saveError) { state, error -> state.copy(saveError = error) }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CollectionUiState(),
    )

    fun setName(value: String) {
        draft.update { it.copy(name = value) }
    }

    /** Explicitly discard a stale buffer and reload the committed draft before retrying. */
    fun refreshEditor() {
        viewModelScope.launch { reloadCommittedDraft() }
    }

    internal suspend fun discardEditorChanges(): Long? = reloadCommittedDraft()

    private suspend fun reloadCommittedDraft(): Long? {
        if (_saving.value || collectionId == 0L) return null
        val committed = try {
            collectionRepository.editorSnapshot(collectionId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (_saving.value) return null
        if (committed == null) {
            _saveError.value = R.string.collection_reload_failed
            return null
        }

        val version = draft.value.version + 1L
        draft.value = Draft(
            name = committed.name,
            description = committed.description,
            mode = committed.mode,
            sort = committed.sort,
            targetDate = committed.targetDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            accent = committed.accent,
            timeBasis = committed.timeBasis,
            memberAppIds = committed.memberAppIds,
            doneMarks = committed.doneAppIds,
            membershipBaseline = committed.membershipBaseline,
            version = version,
        )
        _saveError.value = null
        return version
    }

    fun setDescription(value: String) {
        draft.update { it.copy(description = value) }
    }

    fun setMode(mode: CollectionMode) {
        // A mode is a preset, so switching modes adopts that mode's sensible default sort
        // (spec: "Default sort per mode"); the user can then refine it if offered. The target
        // date is deadline-only, so leaving deadline mode drops it (spec: "Target date stored
        // only for deadline mode").
        draft.update {
            it.copy(
                mode = mode,
                sort = mode.defaultSort(),
                targetDate = it.targetDate.takeIf { mode == CollectionMode.DEADLINE_GOAL },
            )
        }
    }

    fun setSort(sort: CollectionSort) {
        draft.update { it.copy(sort = sort) }
    }

    fun setDensity(density: GameListDensity) = viewModelScope.launch {
        settings.setCollectionDensity(density)
    }

    fun setTargetDate(date: LocalDate?) {
        draft.update { it.copy(targetDate = date) }
    }

    fun setTimeBasis(basis: CollectionTimeBasis) {
        draft.update { it.copy(timeBasis = basis) }
    }

    /** Update an existing collection's deadline from the overview without opening the editor. */
    fun changeDeadline(date: LocalDate?) {
        setTargetDate(date)
        if (collectionId == 0L) return
        viewModelScope.launch {
            val collection = collectionRepository.getById(collectionId) ?: return@launch
            collectionRepository.updateDetails(
                id = collection.id,
                name = collection.name,
                mode = collection.mode,
                sort = collection.sort,
                targetDate = date?.toString(),
                accent = collection.accent,
                timeBasis = collection.timeBasis,
                description = collection.description,
            )
        }
    }

    fun setAccent(accent: CollectionAccent?) {
        draft.update { it.copy(accent = accent) }
    }

    fun addGame(appId: Long) {
        draft.update { current ->
            if (appId in current.memberAppIds) current else current.copy(memberAppIds = current.memberAppIds + appId)
        }
    }

    fun removeGame(appId: Long) {
        draft.update { current -> current.copy(memberAppIds = current.memberAppIds.filterNot { it == appId }) }
    }

    /**
     * Move a member up/down in the editing sequence (ordered-queue reordering).
     *
     * Indices are in the visible queue order — the raw buffer with hidden members filtered out,
     * which is what the editor renders for an ordered queue. The buffer retains hidden ids so
     * saving round-trips them, so visible positions cannot be applied to the raw list directly:
     * with raw [A, H, B] and H hidden, visible [A, B], moving visible B up (1 -> 0) must move B,
     * not raw index 1 (H). The visible order is permuted, then merged back with hidden ids kept
     * at their stored slots, so a visible reorder never moves a hidden member.
     */
    fun moveMember(fromIndex: Int, toIndex: Int) {
        val hidden = libraryMetrics.value.hiddenAppIds
        draft.update { current ->
            val visible = current.memberAppIds.filterNot { it in hidden }
            if (fromIndex !in visible.indices || toIndex !in visible.indices || fromIndex == toIndex) return@update current
            val reordered = visible.toMutableList()
            val moved = reordered.removeAt(fromIndex)
            reordered.add(toIndex, moved)
            val fill = reordered.iterator()
            current.copy(memberAppIds = current.memberAppIds.map { id -> if (id in hidden) id else fill.next() })
        }
    }

    /** Toggle the manual done mark for an ordered-queue member (buffered until save). */
    fun toggleMemberDone(appId: Long) {
        draft.update { current ->
            val marks = if (appId in current.doneMarks) current.doneMarks - appId else current.doneMarks + appId
            current.copy(doneMarks = marks)
        }
    }

    /** Persist the buffered fields and membership through the repository-owned transaction. */
    fun save() {
        val editor = draft.value
        if (_saving.value || editor.name.isBlank()) return
        val savedDraft = CollectionSaveDraft(
            id = collectionId,
            name = editor.name,
            mode = editor.mode,
            sort = editor.sort,
            targetDate = editor.targetDate?.toString(),
            accent = editor.accent,
            timeBasis = editor.timeBasis,
            description = editor.description,
            memberAppIds = editor.memberAppIds,
            doneAppIds = editor.doneMarks,
            membershipBaseline = editor.membershipBaseline,
        )
        _saving.value = true
        _saveError.value = null
        viewModelScope.launch {
            try {
                collectionRepository.save(savedDraft)
                _done.value = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _saveError.value = if (failure is com.example.backlogium.domain.CollectionEditConflict) {
                    R.string.collection_membership_conflict
                } else R.string.collection_save_failed
            } finally {
                _saving.value = false
            }
        }
    }

    /** Delete the collection; memberships cascade via the FK. */
    fun delete() {
        if (collectionId == 0L || _saving.value) return
        _saving.value = true
        _saveError.value = null
        viewModelScope.launch {
            try {
                collectionRepository.delete(collectionId)
                _done.value = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _saveError.value = R.string.collection_delete_failed
            } finally {
                _saving.value = false
            }
        }
    }
}

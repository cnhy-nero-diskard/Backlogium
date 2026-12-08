package com.example.backlogium.ui.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.data.hltb.SteamRoutes
import com.example.backlogium.data.repo.AchievementInsightsRepository
import com.example.backlogium.data.repo.CredentialsStateSource
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.DailyActivityRepository
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.PlayerStats
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.domain.AnalyticsWindow
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.CurrentDateProvider
import com.example.backlogium.domain.DailyActivityKey
import com.example.backlogium.domain.DailyActivityRead
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.WindowActivity
import com.example.backlogium.domain.WindowActivityUseCase
import com.example.backlogium.domain.backlogiumLevelState
import com.example.backlogium.domain.dayQuestFields
import com.example.backlogium.domain.observeDailyActivity
import com.example.backlogium.domain.overlaidBy
import com.example.backlogium.domain.readTodayActivity
import com.example.backlogium.domain.todayActivityKeys
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.ui.util.observeCalendar
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The player profile: a read-only composition of what Home and Analytics already derive.
 *
 * Every figure comes from the same function its other surface uses — [dayQuestFields] for the
 * quest, [backlogiumLevelState] for the level, [WindowActivityUseCase] for the 30 days — so a
 * profile screenshot can never show a number the rest of the app disagrees with. Collecting this
 * state starts no sync, recompute, Steam request, or cloud read: none of those entry points is
 * reachable from here, and the one write is the identity preference.
 *
 * Results are keyed by account and date and only accepted when the key still matches, so an
 * account switch or a midnight rollover never presents the previous key's figures as current.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val settings: SettingsRepository,
    credentials: CredentialsStateSource,
    gameRepository: GameRepository,
    achievementInsights: AchievementInsightsRepository,
    dailyActivityRepository: DailyActivityRepository,
    windowActivity: WindowActivityUseCase,
    currentDate: CurrentDateProvider,
    @param:ApplicationContext context: Context,
) : ViewModel() {

    // Re-emits at local midnight and on clock/zone changes, exactly as Home's calendar does.
    private val calendar: Flow<Pair<LocalDate, ZoneId>> = currentDate.observeCalendar(context)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private val account: Flow<String?> = credentials.credentialsStateFlow
        .map { (it as? CredentialsState.Configured)?.steamId }
        .distinctUntilChanged()

    private val todayActivity: Flow<DailyActivityRead> =
        observeDailyActivity(todayActivityKeys(account, calendar)) { key ->
            readTodayActivity(key, dailyActivityRepository::observeDay)
        }

    private val thirtyDays: Flow<Keyed<WindowActivity>?> =
        combine(account, calendar) { id, (today, zone) -> Triple(id, today, zone) }
            .distinctUntilChanged()
            .flatMapLatest { (id, today, zone) ->
                if (id == null) return@flatMapLatest flowOf(null)
                val key = DailyActivityKey(id, today, zone)
                windowActivity.observe(id, zone, today, AnalyticsWindow(today, AnalyticsWindowLength.THIRTY_DAYS))
                    .map<WindowActivity, Keyed<WindowActivity>?> { Keyed(key, it) }
                    .onStart { emit(null) }
            }

    private val highlights: Flow<Pair<String, ProfileHighlights>?> = account.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(null)
        // The read is account-fenced in SQL, and all-time: highlights have no period.
        combine(achievementInsights.between(id, 0L, Long.MAX_VALUE), gameRepository.library) { evidence, games ->
            id to deriveProfileHighlights(evidence, games)
        }.map<Pair<String, ProfileHighlights>, Pair<String, ProfileHighlights>?> { it }.onStart { emit(null) }
    }

    private data class Keyed<T>(val key: DailyActivityKey, val value: T)

    private data class ProfileInputs(
        val credentials: CredentialsState,
        val profile: PlayerStats?,
        val days: List<DayProgress>,
        val config: RuleConfig,
        val identityVisible: Boolean,
    )

    private val inputs: Flow<ProfileInputs> = combine(
        credentials.credentialsStateFlow,
        profileRepository.profile,
        profileRepository.dailyProgress,
        settings.ruleConfig,
        settings.profileIdentityVisible,
    ) { creds, profile, days, config, visible -> ProfileInputs(creds, profile, days, config, visible) }

    val uiState: StateFlow<PlayerProfileUiState> = combine(
        inputs,
        calendar,
        todayActivity,
        thirtyDays,
        combine(highlights, gameRepository.library, ::Pair),
    ) { inputs, (today, zone), todayRead, window, (highlightRead, library) ->
        val account = (inputs.credentials as? CredentialsState.Configured)?.steamId
            ?: return@combine PlayerProfileUiState.NotConnected
        playerProfileState(
            account = account,
            key = DailyActivityKey(account, today, zone),
            inputs = inputs,
            todayRead = todayRead,
            window = window?.takeIf { it.key == DailyActivityKey(account, today, zone) }?.value,
            highlights = highlightRead?.takeIf { it.first == account }?.second,
            library = library,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlayerProfileUiState.Loading,
    )

    /** The only write this screen makes. */
    fun setIdentityVisible(visible: Boolean) {
        viewModelScope.launch { settings.setProfileIdentityVisible(visible) }
    }

    /**
     * The active account's Steam Community profile, resolved only when the player asks to open
     * it. Keeping it out of [uiState] keeps the SteamID out of everything the screen renders and
     * announces; null when no valid account is configured.
     */
    suspend fun steamProfileUrl(): String? = account.first()?.let(SteamRoutes::profileUrl)

    private fun playerProfileState(
        account: String,
        key: DailyActivityKey,
        inputs: ProfileInputs,
        todayRead: DailyActivityRead,
        window: WindowActivity?,
        highlights: ProfileHighlights?,
        library: List<LibraryGame>,
    ): PlayerProfileUiState.Ready {
        // A stored row for another account is not this account's data: show its never-synced
        // state rather than a previous player's figures.
        val profile = inputs.profile?.takeIf { it.steamId == account }
        val synced = profile != null && profile.lastSyncAt > 0L
        val hero = ProfileHero(
            personaName = profile?.personaName?.takeIf { inputs.identityVisible && it.isNotBlank() },
            avatarUrl = profile?.avatarUrl?.takeIf { inputs.identityVisible && it.isNotBlank() },
            progression = null,
        )
        if (!synced) {
            return PlayerProfileUiState.Ready(
                identityVisible = inputs.identityVisible,
                hero = hero,
                freshness = ProfileFreshness.NeverSynced,
                quest = null,
                activity = null,
                highlights = null,
            )
        }
        val config = inputs.config
        val activity = todayRead.activity.takeIf { todayRead.key == key }
        val quest = dayQuestFields(inputs.days, key.date, config.questMode).overlaidBy(activity, config.questMode)
        val level = backlogiumLevelState(profile.totalXp, config)
        return PlayerProfileUiState.Ready(
            identityVisible = inputs.identityVisible,
            hero = hero.copy(
                progression = ProfileProgression(
                    level = level.level,
                    xpIntoLevel = level.xpIntoLevel,
                    xpForNext = level.xpForNext,
                    totalXp = level.totalXp,
                    currentStreak = profile.currentStreak,
                    longestStreak = profile.longestStreak,
                    includesImportedHistory = profile.playtimeBackfilled,
                    todayCounted = quest.questMet,
                ),
            ),
            freshness = if (profile.lastSyncError != null) {
                ProfileFreshness.LastAttemptFailed(profile.lastSyncAt)
            } else {
                ProfileFreshness.Synced(profile.lastSyncAt)
            },
            quest = ProfileQuest(
                minutesPlayed = quest.minutesPlayed,
                goalMinutes = config.questThresholdMin,
                mode = config.questMode,
                met = quest.questMet,
                creditUnavailable = quest.creditUnavailable,
            ),
            activity = window?.toProfileActivity(library),
            highlights = highlights,
        )
    }
}

/**
 * The profile's view of a window. Shared-game play is identified from what the ledger itself
 * recorded (shared cloud play) and from the window's family-shared games, so the qualifier
 * describes the actual mix rather than the library's current state alone.
 */
internal fun WindowActivity.toProfileActivity(library: List<LibraryGame>): ProfileActivity? {
    val bounds = bounds ?: return null
    val sharedIds = library.filter { it.source == GameSource.FAMILY_SHARED }.map { it.appId }.toSet()
    val sharedMinutes = ledger.selected
        .filter { it.date in bounds.start..bounds.endInclusive }
        .sumOf { day -> day.minutesByGame.filterKeys { it in sharedIds }.values.sum() }
    return ProfileActivity(
        start = bounds.start,
        endInclusive = bounds.endInclusive,
        clipped = bounds.start != window.resolve().start,
        trackedMinutes = trackedMinutes,
        activeDays = activeDays,
        questMetDays = questMetDays,
        provenance = provenance,
        includesSharedPlay = provenance.hasSharedCloudPlay || sharedMinutes > 0,
    )
}

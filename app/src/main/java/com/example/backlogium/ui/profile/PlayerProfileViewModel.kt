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
import com.example.backlogium.data.repo.PlayerStats
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.SteamLibraryStats
import com.example.backlogium.data.repo.forAccount
import com.example.backlogium.domain.CurrentDateProvider
import com.example.backlogium.domain.DailyActivityKey
import com.example.backlogium.domain.DailyActivityRead
import com.example.backlogium.domain.TrackedRecord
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
 * The player profile: a read-only composition of what Home, Analytics, and Settings already derive.
 *
 * Every figure comes from the same function its other surface uses — [backlogiumLevelState] for
 * the level, [dayQuestFields] for whether today already counts toward the streak, the fenced
 * [ProfileRepository.steamLibraryStats] for Steam's figures, and [WindowActivityUseCase]'s ledger
 * for the tracked days — so a profile screenshot can never show a number the rest of the app
 * disagrees with. Collecting this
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

    // Null until the read for the current account and date lands; a keyed null value means
    // nothing has been tracked yet.
    private val tracked: Flow<Keyed<TrackedRecord?>?> =
        combine(account, calendar) { id, (today, zone) -> Triple(id, today, zone) }
            .distinctUntilChanged()
            .flatMapLatest { (id, today, zone) ->
                if (id == null) return@flatMapLatest flowOf(null)
                val key = DailyActivityKey(id, today, zone)
                windowActivity.observeSinceTrackingBegan(zone, today)
                    .map<TrackedRecord?, Keyed<TrackedRecord?>?> { Keyed(key, it) }
                    .onStart { emit(null) }
            }

    private val unlockCount: Flow<Pair<String, Int>?> = account.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(null)
        achievementInsights.lifetimeUnlockCount(id)
            .map<Int, Pair<String, Int>?> { id to it }
            .onStart { emit(null) }
    }

    private data class LifetimeReads(
        val steam: SteamLibraryStats?,
        val unlocks: Pair<String, Int>?,
        val tracked: Keyed<TrackedRecord?>?,
    )

    private val lifetimeReads: Flow<LifetimeReads> =
        combine(profileRepository.steamLibraryStats, unlockCount, tracked, ::LifetimeReads)

    private val highlights: Flow<Pair<String, ProfileHighlights>?> = account.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(null)
        // These bounded reads are account-fenced in SQL, and all-time: highlights have no period.
        combine(achievementInsights.profileHighlightEvidence(id), gameRepository.library) { evidence, games ->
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
        lifetimeReads,
        highlights,
    ) { inputs, (today, zone), todayRead, lifetime, highlightRead ->
        val account = (inputs.credentials as? CredentialsState.Configured)?.steamId
            ?: return@combine PlayerProfileUiState.NotConnected
        val key = DailyActivityKey(account, today, zone)
        playerProfileState(
            account = account,
            key = key,
            inputs = inputs,
            todayRead = todayRead,
            lifetime = lifetime,
            highlights = highlightRead?.takeIf { it.first == account }?.second,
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
        lifetime: LifetimeReads,
        highlights: ProfileHighlights?,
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
                lifetime = null,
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
            lifetime = ProfileLifetime(
                steam = lifetime.steam.forAccount(account)?.let {
                    ProfileSteamFigures(it.steamLevel, it.ownedGameCount, it.playtimeMinutes)
                },
                achievementsUnlocked = lifetime.unlocks?.takeIf { it.first == account }?.second,
                tracked = when (val read = lifetime.tracked?.takeIf { it.key == key }) {
                    null -> ProfileTracked.Loading
                    else -> read.value?.let { ProfileTracked.Since(it.since, it.activeDays, it.questMetDays) }
                        ?: ProfileTracked.None
                },
            ),
            highlights = highlights,
        )
    }
}

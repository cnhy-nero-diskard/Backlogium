package com.example.backlogium.data.repo

import com.example.backlogium.data.local.AutoSnapshotSettings
import com.example.backlogium.data.local.LiveSessionState
import com.example.backlogium.data.local.PendingSessionEnd
import com.example.backlogium.data.local.PresenceMonitoringAvailability
import com.example.backlogium.data.local.AcquiredGamesAnnouncement
import com.example.backlogium.data.local.SharedGameAnnouncement
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.DailyProgress
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortPrefs
import com.example.backlogium.domain.SmartCollectionId
import com.example.backlogium.domain.SmartCollectionVisibility
import com.example.backlogium.domain.VersionedRuleConfig
import com.example.backlogium.gamification.RuleConfig
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Durable handoff for a session end. The event stays pending until its WorkManager schedule has
 * been accepted; replaying an already-accepted event is safe because scheduling replaces its
 * per-game generation.
 */
interface SessionEndOutbox {
    val pendingSessionEnds: Flow<List<PlaySessionEnd>>

    suspend fun recordSessionEnd(
        sessionEnd: PlaySessionEnd,
        nextLiveSession: LiveSessionState,
    )

    suspend fun acknowledgeSessionEnd(sessionEnd: PlaySessionEnd)
}

/**
 * Read/write access to app settings: the tunable gamification [RuleConfig] and the per-list
 * Library sort selections.
 *
 * Exists so consumers above `data/` depend on a repository rather than on DataStore: settings
 * are the one piece of state a cloud-backed build would most plausibly move, and [RuleConfig]
 * is already a plain type from the pure `:gamification` module, so the contract survives the
 * storage swap unchanged.
 *
 * Storage only, deliberately: a rule *change* is retroactive and has to be paired with a
 * recompute, which is [com.example.backlogium.domain.UpdateRuleConfigUseCase]'s job. Injecting
 * the gamification updater here would undo the cloud-seam boundary and make a storage class
 * depend on the domain layer.
 *
 * An interface rather than a class (mirroring [com.example.backlogium.domain.TimeProvider]) so
 * callers can be tested on the JVM without a `Context`-scoped DataStore.
 */
interface SettingsRepository : SessionEndOutbox {
    override val pendingSessionEnds: Flow<List<PlaySessionEnd>>
        get() = flowOf(emptyList())

    override suspend fun recordSessionEnd(
        sessionEnd: PlaySessionEnd,
        nextLiveSession: LiveSessionState,
    ) {
        if (nextLiveSession.startedAt == null) {
            clearLiveSession()
        } else {
            setLiveSession(nextLiveSession.appId, nextLiveSession.startedAt)
        }
    }

    override suspend fun acknowledgeSessionEnd(sessionEnd: PlaySessionEnd) = Unit

    val ruleConfig: Flow<RuleConfig>

    suspend fun setRuleConfig(config: RuleConfig)

    /** Rules and their DataStore provenance version, read as one preference snapshot. */
    val ruleConfigWithVersion: Flow<VersionedRuleConfig>
        get() = ruleConfig.map { VersionedRuleConfig(it, 0L) }

    suspend fun readRuleConfigWithVersion(): VersionedRuleConfig = ruleConfigWithVersion.first()

    /** Production storage overrides this to return the version from the same edit transaction. */
    suspend fun setRuleConfigAndGetVersion(config: RuleConfig): VersionedRuleConfig {
        setRuleConfig(config)
        return readRuleConfigWithVersion()
    }

    /**
     * The per-list Library sort selections. Unlike the achievement sort — a lens applied inside
     * one game's detail screen and discarded on the way out — the Library is returned to
     * constantly, so its ordering is remembered rather than re-picked every visit.
     */
    val librarySort: Flow<LibrarySortPrefs>

    suspend fun setFocusSort(key: LibrarySortKey)

    suspend fun setLibrarySort(key: LibrarySortKey)

    suspend fun setFocusSortDirection(direction: LibrarySortDirection)

    suspend fun setLibrarySortDirection(direction: LibrarySortDirection)

    /** Null means the preference has never been set; an empty value explicitly selects Auto. */
    val wishlistStoreCountry: Flow<String?> get() = flowOf(null)

    suspend fun setWishlistStoreCountry(country: String) = Unit

    /** Presentation preferences for the Library and collection overview, independently stored. */
    val libraryDensity: Flow<GameListDensity>

    suspend fun setLibraryDensity(density: GameListDensity)

    val collectionDensity: Flow<GameListDensity>

    suspend fun setCollectionDensity(density: GameListDensity)

    /** Per-list visibility for derived collections; old implementations default to all visible. */
    val smartCollectionVisibility: Flow<SmartCollectionVisibility>
        get() = flowOf(SmartCollectionVisibility())

    suspend fun setSmartCollectionVisibility(visibility: SmartCollectionVisibility) = Unit

    /**
     * Toggles a single list without disturbing the visibility of the others. The default falls
     * back to a whole-set read-modify-write; the production implementation applies the change
     * atomically inside one DataStore edit so concurrent toggles cannot discard each other.
     */
    suspend fun setSmartCollectionVisible(id: SmartCollectionId, visible: Boolean) =
        setSmartCollectionVisibility(smartCollectionVisibility.first().setVisible(id, visible))

    /** Automatic rolling snapshot configuration (add-backup-restore): see the Data & Backup section. */
    val autoSnapshotSettings: Flow<AutoSnapshotSettings>

    suspend fun setAutoSnapshotEnabled(enabled: Boolean)

    suspend fun setSnapshotRetentionCount(count: Int)

    suspend fun setSnapshotIntervalHours(hours: Int)

    /** The persisted live now-playing session (enhance-now-playing) — see [LiveSessionState]. */
    val liveSession: Flow<LiveSessionState>

    suspend fun setLiveSession(appId: Long?, startedAt: Long)

    suspend fun clearLiveSession()

    /**
     * Whether the runtime notification permission has already been requested once
     * (fix-live-status-detection), so the app asks at most once rather than on every launch.
     */
    val notificationPermissionRequested: Flow<Boolean>

    suspend fun setNotificationPermissionRequested()

    /** Explicit opt-in to keep the foreground presence service polling before a game is detected. */
    val progressAlerts: Flow<Map<com.example.backlogium.data.notifications.ProgressCategory, Boolean>>
        get() = kotlinx.coroutines.flow.flowOf(com.example.backlogium.data.notifications.ProgressCategory.entries.associateWith { it.defaultEnabled })
    suspend fun setProgressAlert(category: com.example.backlogium.data.notifications.ProgressCategory, enabled: Boolean) = Unit

    val achievementWatch: Flow<com.example.backlogium.domain.AchievementWatchPreferences>
        get() = flowOf(com.example.backlogium.domain.AchievementWatchPreferences())

    suspend fun setAchievementWatch(value: com.example.backlogium.domain.AchievementWatchPreferences) = Unit

    val liveMonitorEnabled: Flow<Boolean>

    suspend fun setLiveMonitorEnabled(enabled: Boolean)

    /**
     * Whether the player profile shows the Steam persona name and avatar. Device-wide rather than
     * per account, and read only by the profile. Old test doubles default to shown.
     */
    val profileIdentityVisible: Flow<Boolean>
        get() = flowOf(true)

    suspend fun setProfileIdentityVisible(visible: Boolean) = Unit

    /** The resumable cloud presence watermark; old test doubles default to no position. */
    val cloudReadPosition: Flow<String?>
        get() = flowOf(null)

    suspend fun setCloudReadPosition(position: String) = Unit

    suspend fun clearCloudReadPosition() = Unit

    val cloudReaderGeneration: Flow<Long>
        get() = flowOf(0L)

    /**
     * Fence and abandon any staged replacement in one durable edit: advance the generation and
     * clear the promotion marker together, so a crash between the two can never leave a marker
     * behind a newer generation for recovery to misread. Old test doubles default to no fence.
     */
    suspend fun abandonCloudReaderPromotion(): Long = 0L

    /**
     * Durable staged-replacement marker: non-null target generation while an endpoint
     * replacement's credential+generation promotion is mid-commit or its post-commit
     * cleanup has not finished. Old implementations always report no promotion.
     */
    val cloudReaderPromotionTarget: Flow<Long?>
        get() = flowOf(null)

    suspend fun markCloudReaderPromotion(target: Long) = Unit

    /**
     * Sets the persisted generation to the staged target, leaving the marker in place so a
     * death before the post-commit cleanup completes still leaves a recovery signal. Returns
     * the target, or null when no promotion was marked.
     */
    suspend fun finishCloudReaderPromotion(): Long? = null

    suspend fun clearCloudReaderPromotion() = Unit

    /**
     * Durable removal marker: non-null fence target while a removal's credential clear has
     * committed but its post-credential Settings cleanup has not finished. Recovery consumes it
     * before a later verification can inherit the removed reader's policy/cooldown. Old
     * implementations always report no removal in flight.
     */
    val cloudReaderRemovalTarget: Flow<Long?>
        get() = flowOf(null)

    /**
     * Record the removal's fence target before its credential-clear commit point, so recovery
     * can finish an interrupted removal's post-credential cleanup without double-advancing the
     * generation. Returns the recorded target.
     */
    suspend fun markCloudReaderRemoval(): Long = 0L

    suspend fun clearCloudReaderRemoval() = Unit

    /** Null until a verified reader is initialized or an existing reader is reconciled. */
    val cloudRoutineState: Flow<CloudRoutineState>
        get() = flowOf(CloudRoutineState())

    /** Idempotent: preserves preference, cooldown, and ordering on endpoint replacement. */
    suspend fun initializeCloudRoutinePolicy(): CloudRoutineState = CloudRoutineState()

    suspend fun setCloudRoutinePolicy(policy: CloudRoutinePolicy) = Unit

    suspend fun clearCloudRoutinePolicy() = Unit

    /** Called when a routine job actually begins, not when offline work is enqueued. */
    suspend fun recordCloudRoutineAdmission(at: Long): CloudRoutineState = CloudRoutineState()

    suspend fun recordCloudRoutineOutcome(admittedAt: Long, outcome: CloudReadSummaryOutcome) = Unit

    suspend fun recordCloudOtherRead(terminal: Boolean) = Unit

    /** Transactionally decide one opportunity across all routine triggers. */
    suspend fun admitCloudRoutine(at: Long): CloudRoutineAdmission = CloudRoutineAdmission.UNAVAILABLE

    val cloudReadSummary: Flow<CloudReadSummary>
        get() = flowOf(CloudReadSummary())

    suspend fun recordCloudReadSummary(
        at: Long,
        trigger: CloudReadTrigger,
        outcome: CloudReadSummaryOutcome,
        failure: CloudReadFailure? = null,
        observedAt: Long? = null,
        hasMore: Boolean? = null,
        windowStart: Long? = null,
        windowEnd: Long? = null,
    ) = Unit

    suspend fun clearCloudReadSummary() = Unit

    /** Durable watermark for cloud intervals already folded into presence sessions. */
    val cloudIngestPosition: Flow<String?>
        get() = flowOf(null)

    suspend fun setCloudIngestPosition(position: String) = Unit

    suspend fun clearCloudIngestPosition() = Unit

    /** Whether the one-time cloud-presence historical refile has been applied. */
    val cloudPresenceRefilingApplied: Flow<Boolean>
        get() = flowOf(false)

    /** Durable originals and rows created by the refile, used for an exact reversal. */
    suspend fun cloudPresenceRefilingBackup(): CloudPresenceRefilingBackup? = null

    /** Immutable outcome of the applied historical operation; absent for legacy re-files. */
    val cloudPresenceRefilingReceipt: Flow<CloudPresenceRefilingReceipt?>
        get() = flowOf(null)

    suspend fun setCloudPresenceRefilingBackup(backup: CloudPresenceRefilingBackup) = Unit

    suspend fun setCloudPresenceRefilingReceipt(receipt: CloudPresenceRefilingReceipt) = Unit

    /** Persist undo data, receipt and completion marker as one DataStore edit. */
    suspend fun completeCloudPresenceRefiling(
        backup: CloudPresenceRefilingBackup,
        receipt: CloudPresenceRefilingReceipt,
    ) {
        setCloudPresenceRefilingBackup(backup)
        setCloudPresenceRefilingReceipt(receipt)
        setCloudPresenceRefilingApplied(true)
    }

    suspend fun setCloudPresenceRefilingApplied(applied: Boolean) = Unit

    suspend fun clearCloudPresenceRefiling() = Unit

    /** Durable availability state for the opt-in monitor; old test doubles default to available. */
    /**
     * The newly-acquired-games announcement written by the most recent acquiring poll. Read-only
     * apart from the dismissal: only a poll may create one, so a restore cannot manufacture an
     * announcement and neither can a UI surface.
     */
    val acquiredGames: Flow<AcquiredGamesAnnouncement>

    /** Dismiss the current announcement. Per-batch: a later acquisition clears the flag again. */
    suspend fun setAcquiredGamesDismissed()

    /**
     * Durable foreground cue when automatic family-shared admission could not post a
     * notification — the oldest undismissed admission, when more than one is queued.
     */
    val sharedGameAnnouncement: Flow<SharedGameAnnouncement?>
        get() = flowOf(null)

    /** Dismiss [appId]'s durable admission cue; any other queued admission's cue stays queued. */
    suspend fun clearSharedGameAnnouncement(appId: Long) = Unit

    val liveMonitoringAvailability: Flow<PresenceMonitoringAvailability>
        get() = flowOf(PresenceMonitoringAvailability.AVAILABLE)

    suspend fun setLiveMonitoringAvailability(availability: PresenceMonitoringAvailability) = Unit
}

data class CloudPresenceRefilingBackup(
    val sessions: List<Session>,
    val createdSessionIds: Set<Long> = emptySet(),
    val dailyProgress: List<DailyProgress> = emptyList(),
    val createdDailyProgressDates: Set<String> = emptySet(),
)

/** Durable user-facing outcome, captured from the immutable Room journal rather than live Steam data. */
@Serializable
data class CloudPresenceRefilingReceipt(
    val version: Int = CURRENT_VERSION,
    val operationId: String,
    val account: String,
    val startChoice: String,
    val selectedStartAt: Long,
    val effectiveStartAt: Long,
    val throughAt: Long,
    val coveredStartAt: Long?,
    val coveredEndAt: Long?,
    val confirmedCutoffAt: Long?,
    val zoneId: String,
    val pagesFetched: Int,
    val transitionsFetched: Int,
    val sessionsRefiled: Int,
    val datesAffected: List<String>,
    val createdSessionIds: List<Long>,
    val transferredMinutesByAppId: List<CloudPresenceRefilingGameMinutes>,
    val remainingImportedMinutesByAppId: List<CloudPresenceRefilingGameMinutes>,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class CloudPresenceRefilingGameMinutes(
    val appId: Long,
    val minutes: Int,
)

/** The only production implementation: a thin pass-through to Preferences DataStore. */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val settings: SettingsDataStore,
) : SettingsRepository {
    override val ruleConfig: Flow<RuleConfig> = settings.ruleConfigFlow

    override suspend fun setRuleConfig(config: RuleConfig) = settings.setRuleConfig(config)

    override val ruleConfigWithVersion: Flow<VersionedRuleConfig> = settings.ruleConfigWithVersionFlow

    override suspend fun setRuleConfigAndGetVersion(config: RuleConfig): VersionedRuleConfig =
        settings.setRuleConfigAndGetVersion(config)

    override val librarySort: Flow<LibrarySortPrefs> = settings.librarySortFlow

    override suspend fun setFocusSort(key: LibrarySortKey) = settings.setFocusSort(key)

    override suspend fun setLibrarySort(key: LibrarySortKey) = settings.setLibrarySort(key)

    override suspend fun setFocusSortDirection(direction: LibrarySortDirection) =
        settings.setFocusSortDirection(direction)

    override suspend fun setLibrarySortDirection(direction: LibrarySortDirection) =
        settings.setLibrarySortDirection(direction)

    override val wishlistStoreCountry: Flow<String?> = settings.wishlistStoreCountryFlow

    override suspend fun setWishlistStoreCountry(country: String) = settings.setWishlistStoreCountry(country)

    override val libraryDensity: Flow<GameListDensity> = settings.libraryDensityFlow

    override suspend fun setLibraryDensity(density: GameListDensity) =
        settings.setLibraryDensity(density)

    override val collectionDensity: Flow<GameListDensity> = settings.collectionDensityFlow

    override suspend fun setCollectionDensity(density: GameListDensity) =
        settings.setCollectionDensity(density)

    override val smartCollectionVisibility: Flow<SmartCollectionVisibility> =
        settings.smartCollectionVisibilityFlow

    override suspend fun setSmartCollectionVisibility(visibility: SmartCollectionVisibility) =
        settings.setSmartCollectionVisibility(visibility)

    override suspend fun setSmartCollectionVisible(id: SmartCollectionId, visible: Boolean) =
        settings.setSmartCollectionVisible(id, visible)

    override val autoSnapshotSettings: Flow<AutoSnapshotSettings> = settings.autoSnapshotSettingsFlow

    override suspend fun setAutoSnapshotEnabled(enabled: Boolean) =
        settings.setAutoSnapshotEnabled(enabled)

    override suspend fun setSnapshotRetentionCount(count: Int) =
        settings.setSnapshotRetentionCount(count)

    override suspend fun setSnapshotIntervalHours(hours: Int) =
        settings.setSnapshotIntervalHours(hours)

    override val liveSession: Flow<LiveSessionState> = settings.liveSessionFlow

    override suspend fun setLiveSession(appId: Long?, startedAt: Long) =
        settings.setLiveSession(appId, startedAt)

    override suspend fun clearLiveSession() = settings.clearLiveSession()

    override val pendingSessionEnds: Flow<List<PlaySessionEnd>> =
        settings.pendingSessionEndsFlow.map { entries ->
            entries.map { PlaySessionEnd(it.appId, it.endedAt, it.steamId) }
        }

    override suspend fun recordSessionEnd(
        sessionEnd: PlaySessionEnd,
        nextLiveSession: LiveSessionState,
    ) = settings.recordSessionEnd(
        PendingSessionEnd(sessionEnd.appId, sessionEnd.endedAt, sessionEnd.steamId),
        nextLiveSession,
    )

    override suspend fun acknowledgeSessionEnd(sessionEnd: PlaySessionEnd) =
        settings.acknowledgeSessionEnd(
            PendingSessionEnd(sessionEnd.appId, sessionEnd.endedAt, sessionEnd.steamId),
        )

    override val notificationPermissionRequested: Flow<Boolean> =
        settings.notificationPermissionRequestedFlow

    override suspend fun setNotificationPermissionRequested() =
        settings.setNotificationPermissionRequested()

    override val progressAlerts = settings.progressAlertPreferences
    override suspend fun setProgressAlert(category: com.example.backlogium.data.notifications.ProgressCategory, enabled: Boolean) =
        settings.setProgressAlert(category, enabled)

    override val achievementWatch = settings.achievementWatchFlow

    override suspend fun setAchievementWatch(value: com.example.backlogium.domain.AchievementWatchPreferences) =
        settings.setAchievementWatch(value)

    override val liveMonitorEnabled: Flow<Boolean> = settings.liveMonitorEnabledFlow

    override val profileIdentityVisible: Flow<Boolean> = settings.profileIdentityVisibleFlow

    override suspend fun setProfileIdentityVisible(visible: Boolean) =
        settings.setProfileIdentityVisible(visible)

    override suspend fun setLiveMonitorEnabled(enabled: Boolean) =
        settings.setLiveMonitorEnabled(enabled)

    override val acquiredGames: Flow<AcquiredGamesAnnouncement> = settings.acquiredGamesFlow

    override suspend fun setAcquiredGamesDismissed() = settings.setAcquiredGamesDismissed()

    override val sharedGameAnnouncement: Flow<SharedGameAnnouncement?> =
        settings.sharedGameAnnouncementFlow

    override suspend fun clearSharedGameAnnouncement(appId: Long) =
        settings.clearSharedGameAnnouncement(appId)

    override val cloudReadPosition: Flow<String?> = settings.cloudReadPositionFlow

    override suspend fun setCloudReadPosition(position: String) =
        settings.setCloudReadPosition(position)

    override suspend fun clearCloudReadPosition() = settings.clearCloudReadPosition()

    override val cloudReaderGeneration: Flow<Long> = settings.cloudReaderGenerationFlow

    override suspend fun abandonCloudReaderPromotion(): Long = settings.abandonCloudReaderPromotion()

    override val cloudReaderPromotionTarget: Flow<Long?> = settings.cloudReaderPromotionTargetFlow

    override suspend fun markCloudReaderPromotion(target: Long) =
        settings.markCloudReaderPromotion(target)

    override suspend fun finishCloudReaderPromotion(): Long? = settings.finishCloudReaderPromotion()

    override suspend fun clearCloudReaderPromotion() = settings.clearCloudReaderPromotion()

    override val cloudReaderRemovalTarget: Flow<Long?> = settings.cloudReaderRemovalTargetFlow

    override suspend fun markCloudReaderRemoval(): Long = settings.markCloudReaderRemoval()

    override suspend fun clearCloudReaderRemoval() = settings.clearCloudReaderRemoval()

    override val cloudRoutineState: Flow<CloudRoutineState> = settings.cloudRoutineStateFlow

    override suspend fun initializeCloudRoutinePolicy(): CloudRoutineState =
        settings.initializeCloudRoutinePolicy()

    override suspend fun setCloudRoutinePolicy(policy: CloudRoutinePolicy) =
        settings.setCloudRoutinePolicy(policy)

    override suspend fun clearCloudRoutinePolicy() = settings.clearCloudRoutinePolicy()

    override suspend fun recordCloudRoutineAdmission(at: Long): CloudRoutineState =
        settings.recordCloudRoutineAdmission(at)

    override suspend fun recordCloudRoutineOutcome(admittedAt: Long, outcome: CloudReadSummaryOutcome) =
        settings.recordCloudRoutineOutcome(admittedAt, outcome)

    override suspend fun recordCloudOtherRead(terminal: Boolean) =
        settings.recordCloudOtherRead(terminal)

    override suspend fun admitCloudRoutine(at: Long): CloudRoutineAdmission =
        settings.admitCloudRoutine(at)

    override val cloudReadSummary: Flow<CloudReadSummary> = settings.cloudReadSummaryFlow

    override suspend fun recordCloudReadSummary(
        at: Long, trigger: CloudReadTrigger, outcome: CloudReadSummaryOutcome,
        failure: CloudReadFailure?, observedAt: Long?, hasMore: Boolean?,
        windowStart: Long?, windowEnd: Long?,
    ) = settings.recordCloudReadSummary(
        at, trigger, outcome, failure, observedAt, hasMore, windowStart, windowEnd,
    )

    override suspend fun clearCloudReadSummary() = settings.clearCloudReadSummary()

    override val cloudIngestPosition: Flow<String?> = settings.cloudIngestPositionFlow

    override suspend fun setCloudIngestPosition(position: String) =
        settings.setCloudIngestPosition(position)

    override suspend fun clearCloudIngestPosition() = settings.clearCloudIngestPosition()

    override val cloudPresenceRefilingApplied: Flow<Boolean> =
        settings.cloudPresenceRefilingAppliedFlow

    override suspend fun cloudPresenceRefilingBackup(): CloudPresenceRefilingBackup? =
        settings.cloudPresenceRefilingBackup()

    override val cloudPresenceRefilingReceipt: Flow<CloudPresenceRefilingReceipt?> =
        settings.cloudPresenceRefilingReceiptFlow

    override suspend fun setCloudPresenceRefilingBackup(backup: CloudPresenceRefilingBackup) =
        settings.setCloudPresenceRefilingBackup(backup)

    override suspend fun setCloudPresenceRefilingReceipt(receipt: CloudPresenceRefilingReceipt) =
        settings.setCloudPresenceRefilingReceipt(receipt)

    override suspend fun completeCloudPresenceRefiling(
        backup: CloudPresenceRefilingBackup,
        receipt: CloudPresenceRefilingReceipt,
    ) = settings.completeCloudPresenceRefiling(backup, receipt)

    override suspend fun setCloudPresenceRefilingApplied(applied: Boolean) =
        settings.setCloudPresenceRefilingApplied(applied)

    override suspend fun clearCloudPresenceRefiling() = settings.clearCloudPresenceRefiling()

    override val liveMonitoringAvailability: Flow<PresenceMonitoringAvailability> =
        settings.liveMonitoringAvailabilityFlow

    override suspend fun setLiveMonitoringAvailability(availability: PresenceMonitoringAvailability) =
        settings.setLiveMonitoringAvailability(availability)
}

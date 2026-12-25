package com.example.backlogium.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.R
import com.example.backlogium.data.backup.BackupDeadlineConflict
import com.example.backlogium.data.backup.BackupExport
import com.example.backlogium.data.backup.BackupFile
import com.example.backlogium.data.backup.BackupRepository
import com.example.backlogium.data.backup.BackupValidationProblem
import com.example.backlogium.data.backup.ParsedBackup
import com.example.backlogium.data.local.entity.CloudHistoricalOperation
import com.example.backlogium.data.credentials.maskApiKey
import com.example.backlogium.data.hltb.HltbContributionExporter
import com.example.backlogium.data.hltb.HltbContributionPreparation
import com.example.backlogium.data.repo.CachedLibraryCounts
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.forAccount
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.CloudConfigurationResult
import com.example.backlogium.data.repo.CloudPresenceRepository
import com.example.backlogium.data.repo.CloudRoutinePolicy
import com.example.backlogium.data.repo.CloudRoutineState
import com.example.backlogium.data.repo.CloudReadSummary
import com.example.backlogium.data.repo.CloudPresenceSessionIngestor
import com.example.backlogium.data.repo.CloudPresenceRangeLookupResult
import com.example.backlogium.data.repo.CloudPresenceRefilingReceipt
import com.example.backlogium.data.repo.CloudHistoricalBatchResult
import com.example.backlogium.data.repo.CloudHistoricalStartResult
import com.example.backlogium.data.repo.CloudHistoricalApplyGuardResult
import com.example.backlogium.data.repo.CloudReadFailure
import com.example.backlogium.data.repo.CloudReadResult
import com.example.backlogium.data.steamassets.SteamAssetDownloadMode
import com.example.backlogium.data.steamassets.SteamAssetRepository
import com.example.backlogium.data.steamassets.SteamAssetRunSummary
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.FamilySharedGameRepository
import com.example.backlogium.data.repo.ManualImportUnavailableAt
import com.example.backlogium.data.repo.ManualSharedGameImportResult
import com.example.backlogium.data.repo.PlayerDataProbe
import com.example.backlogium.data.repo.HistoryImportReadiness
import com.example.backlogium.data.repo.ProfileRepository
import com.example.backlogium.data.repo.RemovedSharedGame
import com.example.backlogium.data.repo.HltbDatasetAvailability
import com.example.backlogium.data.repo.HltbDatasetCheckResult
import com.example.backlogium.data.repo.HltbDatasetCoverage
import com.example.backlogium.data.repo.HltbDatasetProgress
import com.example.backlogium.data.repo.HltbDatasetRepository
import com.example.backlogium.data.repo.SettingsRepository
import com.example.backlogium.data.repo.SteamLibraryStats
import com.example.backlogium.data.repo.WishlistRepository
import com.example.backlogium.data.updates.AppUpdateRepository
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.UpdateCheckResult
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupStatus
import com.example.backlogium.domain.CloudPresencePlaytimeRefilingUseCase
import com.example.backlogium.domain.CloudPresenceRefilingOperation
import com.example.backlogium.domain.CloudPresenceRefilingResult
import com.example.backlogium.domain.CloudPresenceHistoricalStartChoice
import com.example.backlogium.domain.PlaytimeBackfillResetResult
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.UpdateRuleConfigUseCase
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.ui.util.HapticIntent
import com.example.backlogium.work.PresenceServiceStarter
import com.example.backlogium.work.GenreEnrichmentStatus
import com.example.backlogium.work.SteamAssetDownloadProgress
import com.example.backlogium.work.SteamAssetDownloadStatus
import com.example.backlogium.work.HltbDatasetAvailabilityScheduler
import com.example.backlogium.work.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * The concrete before/after a rule change will produce, computed by actually running the
 * recompute under the candidate config. Held so the confirmation can name real numbers — a
 * warning that disagrees with what happens is worse than no warning.
 */
data class RuleChangeConfirmation(
    val config: RuleConfig,
    val kind: RuleChangeKind,
    val currentStreakBefore: Int,
    val currentStreakAfter: Int,
    val longestStreakBefore: Int,
    val longestStreakAfter: Int,
    val totalXpBefore: Long,
    val totalXpAfter: Long,
    val levelBefore: Int,
    val levelAfter: Int,
)

enum class SettingsResultSeverity { INFO, SUCCESS, ERROR }

data class SettingsActionFeedback(
    val message: SettingsText,
    val severity: SettingsResultSeverity,
) {
    companion object {
        fun success(message: SettingsText) = SettingsActionFeedback(message, SettingsResultSeverity.SUCCESS)
        fun error(message: SettingsText) = SettingsActionFeedback(message, SettingsResultSeverity.ERROR)
    }
}

enum class CloudReaderAction { VERIFY, READ, REMOVE }

data class CloudReaderStatus(
    val action: CloudReaderAction,
    val result: SettingsActionFeedback? = null,
)

internal suspend fun settingsCloudActionFeedback(
    failureMessage: SettingsText,
    action: suspend () -> SettingsActionFeedback,
): SettingsActionFeedback = try {
    action()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    SettingsActionFeedback.error(failureMessage)
}

internal fun CloudConfigurationResult.toSettingsActionFeedback(): SettingsActionFeedback = when (this) {
    CloudConfigurationResult.Saved -> SettingsActionFeedback.success(
        SettingsText(R.string.settings_cloud_feedback_connected),
    )
    CloudConfigurationResult.NoSteamAccount ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_verify_account_required))
    CloudConfigurationResult.InvalidEndpoint ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_invalid_endpoint))
    CloudConfigurationResult.RejectedCredential ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_credential_rejected))
    CloudConfigurationResult.Unreachable ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_verify_unreachable))
    CloudConfigurationResult.UnusableResponse ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_unusable_response))
    is CloudConfigurationResult.AccountMismatch -> SettingsActionFeedback.error(
        SettingsText(
            R.string.settings_cloud_feedback_account_mismatch,
            listOf(endpointAccount, expectedAccount),
        ),
    )
}

internal fun CloudReadResult.toSettingsActionFeedback(): SettingsActionFeedback = when (this) {
    CloudReadResult.Unconfigured ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_configure_first))
    CloudReadResult.NoSteamAccount ->
        SettingsActionFeedback.error(SettingsText(R.string.settings_cloud_feedback_read_account_required))
    is CloudReadResult.Success -> SettingsActionFeedback.success(
        SettingsText(
            R.plurals.settings_cloud_feedback_read_success,
            listOf(snapshot.observationCount),
            quantity = snapshot.observationCount,
        ),
    )
    is CloudReadResult.Failed -> SettingsActionFeedback.error(failure.settingsMessage())
}

private fun CloudReadFailure.settingsMessage(): SettingsText = when (this) {
    CloudReadFailure.UNREACHABLE -> SettingsText(R.string.settings_cloud_feedback_read_unreachable)
    CloudReadFailure.REJECTED_CREDENTIAL -> SettingsText(R.string.settings_cloud_feedback_read_credential_rejected)
    CloudReadFailure.ACCOUNT_MISMATCH -> SettingsText(R.string.settings_cloud_feedback_read_account_mismatch)
    CloudReadFailure.UNUSABLE_RESPONSE -> SettingsText(R.string.settings_cloud_feedback_read_unusable_response)
}

internal fun CloudPresenceRefilingResult.toSettingsActionFeedback(): SettingsActionFeedback =
    SettingsActionFeedback.success(toSettingsText())

private fun CloudHistoricalOperation.matches(
    confirmation: CloudHistoricalRefilingConfirmation,
): Boolean = account == confirmation.metadata.account &&
    readerGeneration == confirmation.metadata.readerGeneration &&
    endpointIdentity == confirmation.metadata.endpointIdentity &&
    selectedStartAt == confirmation.selection.selectedStartAt &&
    fromAt == confirmation.selection.effectiveStartAt &&
    throughAt == confirmation.selection.throughAt &&
    startChoice == confirmation.selection.choice.name &&
    zoneId == confirmation.selection.zoneId &&
    confirmedCutoffAt == confirmation.confirmedCutoffAt

private fun CloudPresenceRefilingResult.toSettingsText(): SettingsText = when (operation) {
    CloudPresenceRefilingOperation.APPLIED -> SettingsText(
        R.string.settings_cloud_refiling_applied,
        listOf(
            SettingsText(
                R.plurals.settings_cloud_refiling_sessions_applied,
                listOf(sessionsRefiled),
                quantity = sessionsRefiled,
            ),
            SettingsText(
                R.plurals.settings_cloud_refiling_dates,
                listOf(datesAffected.size),
                quantity = datesAffected.size,
            ),
        ),
    )
    CloudPresenceRefilingOperation.REVERSED -> SettingsText(
        R.string.settings_cloud_refiling_reversed,
        listOf(
            SettingsText(
                R.plurals.settings_cloud_refiling_sessions_restored,
                listOf(sessionsRefiled),
                quantity = sessionsRefiled,
            ),
            SettingsText(
                R.plurals.settings_cloud_refiling_dates,
                listOf(datesAffected.size),
                quantity = datesAffected.size,
            ),
        ),
    )
    CloudPresenceRefilingOperation.NO_OP -> SettingsText(R.string.settings_cloud_refiling_not_needed)
}

enum class SharedRestoreStatus { PENDING, FAILED }

data class SettingsUiState(
    val loading: Boolean = true,
    val configured: Boolean = false,
    val wishlistStoreCountry: String? = null,
    /** Active SteamID64, shown in the Account section when configured. */
    val steamId: String = "",
    val steamLibraryStats: SteamLibraryStats? = null,
    /** Masked form of the API key; the raw key never reaches the UI. */
    val apiKeyMasked: String = "",
    /** Cloud reader endpoint; the credential itself is exposed only in masked form. */
    val cloudEndpoint: String = "",
    val cloudTokenMasked: String = "",
    val cloudLastSuccessAt: Long? = null,
    val cloudLastFailureAt: Long? = null,
    val cloudLastFailure: CloudReadFailure? = null,
    val cloudHealthy: Boolean? = null,
    val cloudBusy: Boolean = false,
    val cloudRoutine: CloudRoutineState = CloudRoutineState(),
    val cloudReadSummary: CloudReadSummary = CloudReadSummary(),
    val cloudReaderStatus: CloudReaderStatus? = null,
    val cloudPresenceRefilingApplied: Boolean = false,
    val cloudPresenceRefilingBusy: Boolean = false,
    val cloudPresenceRefilingMessage: SettingsText? = null,
    val cloudPresenceRefilingMessageSeverity: SettingsResultSeverity? = null,
    val cloudPresenceTransferApplied: Boolean = false,
    val cloudPresenceRefilingReceipt: CloudPresenceRefilingReceipt? = null,
    val cloudHistoricalRangeControls: CloudHistoricalRangeControls = CloudHistoricalRangeControls(),
    val lastSyncAt: Long = 0L,
    val lastSyncError: String? = null,
    val isSyncing: Boolean = false,
    val isReconciling: Boolean = false,
    val steamOperation: com.example.backlogium.domain.OperationProgress? = null,
    val achievementOperation: com.example.backlogium.domain.OperationProgress? = null,
    val genreEnrichmentStatus: GenreEnrichmentStatus = GenreEnrichmentStatus.IDLE,
    val steamAssetStatus: SteamAssetDownloadStatus = SteamAssetDownloadStatus.IDLE,
    val steamAssetProgress: SteamAssetDownloadProgress? = null,
    val storedSteamAssetCount: Int = 0,
    val storedSteamAssetBytes: Long = 0L,
    val lastSteamAssetRun: SteamAssetRunSummary? = null,
    val hasSteamAssetInventory: Boolean = false,
    /** Explicit opt-in to poll Steam every 30 seconds before a game is detected. */
    val liveMonitorEnabled: Boolean = false,
    val progressAlerts: Map<com.example.backlogium.data.notifications.ProgressCategory, Boolean> = com.example.backlogium.data.notifications.ProgressCategory.entries.associateWith { it.defaultEnabled },
    val achievementWatch: com.example.backlogium.domain.AchievementWatchPreferences = com.example.backlogium.domain.AchievementWatchPreferences(),
    /** True once historical Steam playtime has been imported (one-time). */
    val historyImported: Boolean = false,
    val historyReadiness: HistoryImportReadiness = HistoryImportReadiness.NEEDS_SYNC,
    val isImportingHistory: Boolean = false,
    val historyError: Boolean = false,
    /** The persisted rules — what "discard" returns to and what a change is measured against. */
    val savedConfig: RuleConfig = RuleConfig(),
    val draft: RuleDraft = RuleDraft.from(RuleConfig()),
    val advancedExpanded: Boolean = false,
    /** True while a preview recompute runs, so the save affordance can show progress. */
    val previewing: Boolean = false,
    val confirmation: RuleChangeConfirmation? = null,
    // --- Data & Backup (add-backup-restore) ---
    val autoSnapshotEnabled: Boolean = true,
    val snapshotRetentionCount: Int = 7,
    val snapshotIntervalHours: Int = 24,
    val backups: BackupStatus = BackupStatus(),
    /** True while an export/import/restore is in flight. */
    val backupBusy: Boolean = false,
    /** One-shot status text (export/import success, or a rejected-file reason). */
    val backupMessage: SettingsText? = null,
    /** True while a cross-account mismatch warning awaits the user's confirm/cancel. */
    val mismatchImportPending: Boolean = false,
    /** The mismatched backup's recorded SteamID64, for the warning dialog's text. */
    val mismatchImportSteamId: String = "",
    /** How many games are hidden, for the section's summary line (add-hidden-games). */
    val hiddenGameCount: Int = 0,
    /** How many library items the store reports as non-games and that are not hidden yet. */
    val nonGameCandidateCount: Int = 0,
    val appUpdateState: AppUpdateState = AppUpdateState(),
    val updateCheckInProgress: Boolean = false,
    val updateCheckMessage: SettingsText? = null,
    val updateCheckSeverity: SettingsResultSeverity? = null,
    val manualSharedGameInput: String = "",
    val manualSharedGameBusy: Boolean = false,
    val manualSharedGameFeedback: ManualImportFeedback? = null,
    /**
     * Family-shared games the player removed, newest first. Empty means nothing was ever removed,
     * and the section is not shown at all — a permanently empty list would be a standing
     * explanation of a feature most players never touch.
     */
    val removedSharedGames: List<RemovedSharedGame> = emptyList(),
    val sharedRestoreStatus: Map<Long, SharedRestoreStatus> = emptyMap(),
    val hltbDatasetAppliedVersion: Long? = null,
    val hltbDatasetGatheredAt: Long? = null,
    /** How many of the user's owned games the applied dataset covers. */
    val hltbDatasetCoveredGameCount: Int = 0,
    val hltbDatasetAvailableVersion: Long? = null,
    val hltbDatasetDailyEnabled: Boolean = false,
    val hltbDatasetCheckInProgress: Boolean = false,
    val hltbDatasetApplyInProgress: Boolean = false,
    val hltbDatasetApplyMessage: SettingsText? = null,
    val hltbDatasetApplySeverity: SettingsResultSeverity? = null,
    val hltbDatasetCheckMessage: SettingsText? = null,
    val hltbDatasetCheckSeverity: SettingsResultSeverity? = null,
    /** True while the contribution-export disclosure awaits the user's confirm/decline. */
    val hltbContributionDisclosurePending: Boolean = false,
    val hltbContributionBusy: Boolean = false,
    val hltbContributionMessage: SettingsText? = null,
    val hltbContributionSeverity: SettingsResultSeverity? = null,
    val cachedLibraryCounts: CachedLibraryCounts? = null,
) {
    /** The candidate config, or null while any field is invalid. */
    val candidate: RuleConfig? get() = draft.toConfig(savedConfig)

    /** True when there is a valid, saveable change pending. */
    val dirty: Boolean get() = candidate?.let { it != savedConfig } == true

    val hasInvalidField: Boolean get() = draft.invalidFields.isNotEmpty()
}

/**
 * State for the Settings destination: the account, sync, data, and rule-configuration controls
 * that used to be scattered across Home.
 *
 * Rule edits are held as a local [RuleDraft] rather than written through on each keystroke,
 * because every rule is retroactive — persisting one re-evaluates the player's entire recorded
 * history. Saving therefore goes through [UpdateRuleConfigUseCase.preview] first, so the
 * confirmation can state what will actually happen, and only [UpdateRuleConfigUseCase.apply]
 * on an explicit confirm both persists and recomputes.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
    games: GameRepository,
    private val updateRuleConfig: UpdateRuleConfigUseCase,
    private val credentials: CredentialsRepository,
    private val settings: SettingsRepository,
    private val wishlistRepository: WishlistRepository,
    private val backupRepository: BackupRepository,
    private val presenceServiceStarter: PresenceServiceStarter,
    private val syncScheduler: SyncScheduler,
    private val appUpdates: AppUpdateRepository,
    private val steamAssets: SteamAssetRepository,
    private val sharedGames: FamilySharedGameRepository,
    private val hltbDatasetRepository: HltbDatasetRepository,
    private val hltbDatasetAvailabilityScheduler: HltbDatasetAvailabilityScheduler,
    private val hltbContributionExporter: HltbContributionExporter,
    hiddenGames: HiddenGamesRepository,
    private val cloudPresence: CloudPresenceRepository,
    private val cloudPresenceIngestor: CloudPresenceSessionIngestor,
    private val cloudPresenceRefiling: CloudPresencePlaytimeRefilingUseCase,
    private val time: TimeProvider,
) : ViewModel() {

    // Null until the user touches something: the draft then tracks the edit rather than being
    // reseeded by every unrelated emission from the profile/credentials flows. Reset to null
    // after a save or a discard so it re-seeds from whatever was persisted.
    private val draftEdit = MutableStateFlow<RuleDraft?>(null)
    private val advancedExpanded = MutableStateFlow(false)
    private val previewing = MutableStateFlow(false)
    private val confirmation = MutableStateFlow<RuleChangeConfirmation?>(null)
    private val isImportingHistory = MutableStateFlow(false)
    private val historyError = MutableStateFlow(false)

    private val backupBusy = MutableStateFlow(false)
    private val backupMessage = MutableStateFlow<SettingsText?>(null)
    private val pendingMismatchImport = MutableStateFlow<BackupFile?>(null)
    private val _backupShareRequests = MutableSharedFlow<Uri>(extraBufferCapacity = 1)
    val backupShareRequests = _backupShareRequests.asSharedFlow()
    private val updateCheckInProgress = MutableStateFlow(false)
    private val updateCheckMessage = MutableStateFlow<SettingsText?>(null)
    private val updateCheckSeverity = MutableStateFlow<SettingsResultSeverity?>(null)
    private val manualSharedGameInput = MutableStateFlow("")
    private val manualSharedGameBusy = MutableStateFlow(false)
    private val sharedRestoreStatus = MutableStateFlow<Map<Long, SharedRestoreStatus>>(emptyMap())
    private val manualSharedGameFeedback = MutableStateFlow<ManualImportFeedback?>(null)
    private val hltbDatasetAction = MutableStateFlow<DatasetAction?>(null)
    private val hltbDatasetReport = MutableStateFlow<DatasetReport?>(null)
    private val hltbContributionDisclosurePending = MutableStateFlow(false)
    private val hltbContributionBusy = MutableStateFlow(false)
    private val hltbContributionMessage = MutableStateFlow<SettingsText?>(null)
    private val hltbContributionSeverity = MutableStateFlow<SettingsResultSeverity?>(null)
    private val cloudBusy = MutableStateFlow(false)
    private val cloudReaderStatus = MutableStateFlow<CloudReaderStatus?>(null)
    private val cloudRefilingBusy = MutableStateFlow(false)
    private val cloudRefilingMessage = MutableStateFlow<SettingsActionFeedback?>(null)
    private val cloudHistoricalRangeControls = MutableStateFlow(CloudHistoricalRangeControls())
    // The account detail can be disposed by Back while WorkManager keeps syncing, so attribution
    // belongs to this graph-scoped state holder rather than the detail composable.
    private val manualSyncFeedback = ManualSyncFeedbackTracker()
    /** Held only between a successful [prepareContributionExport] and the SAF destination pick. */
    private var preparedContribution: HltbContributionPreparation.Ready? = null
    private val _hapticIntents = MutableSharedFlow<HapticIntent>(extraBufferCapacity = 4)
    private val _toastMessages = MutableSharedFlow<SettingsText>(extraBufferCapacity = 4)
    /** Emits a suggested file name once a contribution is prepared and ready to be written. */
    private val _contributionExportRequests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val toastMessages: SharedFlow<SettingsText> = _toastMessages.asSharedFlow()
    val hapticIntents: SharedFlow<HapticIntent> = _hapticIntents.asSharedFlow()
    val contributionExportRequests: SharedFlow<String> = _contributionExportRequests.asSharedFlow()

    init {
        refreshBackups()
        viewModelScope.launch { cloudPresence.refreshConfiguration() }
        viewModelScope.launch {
            cloudPresence.currentHistoricalOperation()?.let { operation ->
                cloudHistoricalRangeControls.update {
                    it.copy(
                        operation = operation,
                        acquisitionStatus = operation.toSettingsAcquisitionStatus(),
                    )
                }
            }
        }
        viewModelScope.launch {
            profileRepository.profile.collect { profile ->
                if (profile != null && !profile.playtimeBackfilled) {
                    cloudHistoricalRangeControls.update {
                        it.copy(transferPreDataPlay = false, cutoffLocalDateTime = null)
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(profileRepository.syncInProgress, profileRepository.profile) { syncing, profile ->
                syncing to profile?.lastSyncError
            }.collect { (syncing, lastSyncError) ->
                if (manualSyncFeedback.onSyncStateChanged(syncing, lastSyncError)) {
                    _hapticIntents.tryEmit(HapticIntent.Reject)
                }
            }
        }
    }

    private val assetWorkState = combine(syncScheduler.steamAssetDownloadStatus, syncScheduler.steamAssetDownloadProgress) { status, progress ->
        status to progress
    }

    // Counts only: the section itself owns the list and every mutation (HiddenGamesViewModel).
    private val hiddenState = combine(
        hiddenGames.hiddenGames,
        hiddenGames.nonGameCandidates,
    ) { hidden, candidates -> hidden.size to candidates.size }

    private val cloudState = combine(
        cloudPresence.configuration,
        cloudPresence.status,
    ) { configuration, status ->
        CloudLocal(
            endpoint = configuration?.endpoint.orEmpty(),
            tokenMasked = configuration?.maskedToken.orEmpty(),
            lastSuccessAt = status.lastSuccessAt,
            lastFailureAt = status.lastFailureAt,
            lastFailure = status.lastFailure,
            healthy = status.healthy,
        )
    }

    private val storedState = combine(
        profileRepository.profile,
        credentials.credentialsStateFlow,
        settings.ruleConfig,
        profileRepository.syncInProgress,
        settings.autoSnapshotSettings,
    ) { profile, credState, config, syncing, autoSnapshot ->
        val configured = credState as? CredentialsState.Configured
        SettingsUiState(
            loading = false,
            configured = configured != null,
            steamId = configured?.steamId ?: "",
            apiKeyMasked = configured?.let { maskApiKey(it.apiKey) } ?: "",
            lastSyncAt = profile?.lastSyncAt ?: 0L,
            lastSyncError = profile?.lastSyncError,
            isSyncing = syncing,
            historyImported = profile?.playtimeBackfilled ?: false,
            savedConfig = config,
            draft = RuleDraft.from(config),
            autoSnapshotEnabled = autoSnapshot.enabled,
            snapshotRetentionCount = autoSnapshot.retentionCount,
            snapshotIntervalHours = autoSnapshot.intervalHours,
        )
    }.combine(profileRepository.steamLibraryStats) { state, stats ->
        state.copy(steamLibraryStats = stats.forAccount(state.steamId))
    }.combine(settings.liveMonitorEnabled) { state, monitorEnabled ->
        state.copy(liveMonitorEnabled = monitorEnabled)
    }.combine(settings.progressAlerts) { state, preferences ->
        state.copy(progressAlerts = preferences)
    }.combine(settings.achievementWatch) { state, preferences ->
        state.copy(achievementWatch = preferences)
    }.combine(settings.cloudPresenceRefilingApplied) { state, applied ->
        state.copy(cloudPresenceRefilingApplied = applied)
    }.combine(settings.cloudPresenceRefilingReceipt) { state, receipt ->
        state.copy(cloudPresenceRefilingReceipt = receipt)
    }.combine(
        combine(settings.cloudPresenceRefilingApplied, settings.cloudPresenceRefilingReceipt) { applied, receipt ->
            applied && receipt?.transferredMinutesByAppId?.any { it.minutes > 0 } == true
        },
    ) { state, transferApplied ->
        state.copy(cloudPresenceTransferApplied = transferApplied)
    }.combine(syncScheduler.steamOperation) { state, operation ->
        state.copy(steamOperation = operation)
    }.combine(syncScheduler.achievementOperation) { state, operation ->
        state.copy(achievementOperation = operation)
    }.combine(syncScheduler.genreEnrichmentStatus) { state, genreStatus ->
        state.copy(genreEnrichmentStatus = genreStatus)
    }.combine(assetWorkState) { state, asset ->
        state.copy(steamAssetStatus = asset.first, steamAssetProgress = asset.second)
    }.combine(profileRepository.historyImportReadiness) { state, readiness ->
        state.copy(historyReadiness = readiness)
    }.combine(profileRepository.reconciliationInProgress) { state, reconciling ->
        state.copy(isReconciling = reconciling)
    }.combine(steamAssets.storageState) { state, asset ->
        state.copy(
            storedSteamAssetCount = asset.storedCount,
            storedSteamAssetBytes = asset.storedBytes,
            hasSteamAssetInventory = asset.hasInventory,
            lastSteamAssetRun = asset.lastRun,
        )
    }.combine(sharedGames.removedGames) { state, removed ->
        state.copy(removedSharedGames = removed)
    }.combine(sharedRestoreStatus) { state, statuses ->
        state.copy(sharedRestoreStatus = statuses)
    }.combine(hiddenState) { state, hidden ->
        state.copy(hiddenGameCount = hidden.first, nonGameCandidateCount = hidden.second)
    }

    private val ruleLocalState = combine(
        draftEdit,
        advancedExpanded,
        previewing,
        confirmation,
        isImportingHistory,
    ) { edit, expanded, isPreviewing, pending, importing ->
        RuleLocal(edit, expanded, isPreviewing, pending, importing)
    }

    private val backupLocalState = combine(
        backupBusy,
        backupMessage,
        pendingMismatchImport,
        backupRepository.backupStatus,
    ) { busy, message, mismatch, status ->
        BackupLocal(busy, message, mismatch, status)
    }

    private val localState = combine(ruleLocalState, backupLocalState) { rule, backup ->
        Local(rule, backup)
    }

    private val manualSharedState = combine(
        manualSharedGameInput,
        manualSharedGameBusy,
        manualSharedGameFeedback,
    ) { input, busy, message -> Triple(input, busy, message) }

    private val hltbDatasetLocalState = combine(
        hltbDatasetRepository.coverage,
        hltbDatasetRepository.availableVersion,
        hltbDatasetRepository.dailyAvailabilityEnabled,
        hltbDatasetAction,
        hltbDatasetReport,
        ::HltbDatasetLocal,
    )

    private val hltbContributionLocalState = combine(
        hltbContributionDisclosurePending,
        hltbContributionBusy,
        hltbContributionMessage,
        hltbContributionSeverity,
    ) { disclosurePending, busy, message, severity ->
        HltbContributionLocal(disclosurePending, busy, message, severity)
    }

    private val hltbLocalState = combine(
        hltbDatasetLocalState,
        hltbContributionLocalState,
    ) { dataset, contribution -> HltbLocal(dataset, contribution) }

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(storedState, localState) { stored, local ->
            stored.copy(
                draft = local.rule.draft ?: stored.draft,
                advancedExpanded = local.rule.advancedExpanded,
                previewing = local.rule.previewing,
                confirmation = local.rule.confirmation,
                isImportingHistory = local.rule.importing,
                backupBusy = local.backup.busy,
                backupMessage = local.backup.message,
                backups = local.backup.status,
                mismatchImportPending = local.backup.pendingMismatch != null,
                mismatchImportSteamId = local.backup.pendingMismatch?.identity?.steamId64 ?: "",
            )
        },
        appUpdates.state,
        combine(updateCheckInProgress, updateCheckMessage, updateCheckSeverity) { inProgress, message, severity ->
            UpdateCheckLocal(inProgress, message, severity)
        },
    ) { state, updates, updateLocal ->
        state.copy(
            appUpdateState = updates,
            updateCheckInProgress = updateLocal.inProgress,
            updateCheckMessage = updateLocal.message,
            updateCheckSeverity = updateLocal.severity,
        )
    }.combine(manualSharedState) { state, manual ->
        state.copy(
            manualSharedGameInput = manual.first,
            manualSharedGameBusy = manual.second,
            manualSharedGameFeedback = manual.third,
        )
    }.combine(hltbLocalState) { state, hltb ->
        state.copy(
            hltbDatasetAppliedVersion = hltb.dataset.coverage.appliedVersion,
            hltbDatasetGatheredAt = hltb.dataset.coverage.gatheredAt,
            hltbDatasetCoveredGameCount = hltb.dataset.coverage.coveredGameCount,
            hltbDatasetAvailableVersion = hltb.dataset.availableVersion,
            hltbDatasetDailyEnabled = hltb.dataset.dailyEnabled,
            hltbDatasetCheckInProgress = hltb.dataset.action == DatasetAction.CHECK,
            hltbDatasetApplyInProgress = hltb.dataset.action == DatasetAction.APPLY,
            hltbDatasetCheckMessage = hltb.dataset.report?.takeIf { it.action == DatasetAction.CHECK }?.message,
            hltbDatasetCheckSeverity = hltb.dataset.report?.takeIf { it.action == DatasetAction.CHECK }?.severity,
            hltbDatasetApplyMessage = hltb.dataset.report?.takeIf { it.action == DatasetAction.APPLY }?.message,
            hltbDatasetApplySeverity = hltb.dataset.report?.takeIf { it.action == DatasetAction.APPLY }?.severity,
            hltbContributionDisclosurePending = hltb.contribution.disclosurePending,
            hltbContributionBusy = hltb.contribution.busy,
            hltbContributionMessage = hltb.contribution.message,
            hltbContributionSeverity = hltb.contribution.severity,
        )
    }.combine(historyError) { state, failed ->
        state.copy(historyError = failed)
    }.combine(cloudState) { state, cloud ->
        state.copy(
            cloudEndpoint = cloud.endpoint,
            cloudTokenMasked = cloud.tokenMasked,
            cloudLastSuccessAt = cloud.lastSuccessAt,
            cloudLastFailureAt = cloud.lastFailureAt,
            cloudLastFailure = cloud.lastFailure,
            cloudHealthy = cloud.healthy,
        )
    }.combine(settings.cloudRoutineState) { state, routine ->
        state.copy(cloudRoutine = routine)
    }.combine(cloudPresence.readSummary) { state, summary ->
        state.copy(cloudReadSummary = summary)
    }.combine(combine(cloudBusy, cloudReaderStatus) { busy, status -> busy to status }) { state, local ->
        state.copy(
            cloudBusy = local.first,
            cloudReaderStatus = local.second,
        )
    }.combine(combine(cloudRefilingBusy, cloudRefilingMessage) { busy, message -> busy to message }) { state, local ->
        state.copy(
            cloudPresenceRefilingBusy = local.first,
            cloudPresenceRefilingMessage = local.second?.message,
            cloudPresenceRefilingMessageSeverity = local.second?.severity,
        )
    }.combine(cloudHistoricalRangeControls) { state, controls ->
        state.copy(
            cloudHistoricalRangeControls = resolveCloudHistoricalRangeControls(
                controls = controls,
                historyImported = state.historyImported,
                nowAt = time.nowMillis(),
                zone = time.zone(),
            ),
        )
    }.combine(wishlistRepository.storeCountry) { state, country ->
        state.copy(wishlistStoreCountry = country)
    }.combine(games.cachedLibraryCounts) { state, counts ->
        state.copy(cachedLibraryCounts = counts)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun onWishlistStoreCountryChanged(country: String?) {
        viewModelScope.launch { wishlistRepository.setStoreCountry(country) }
    }

    fun syncNow() {
        manualSyncFeedback.onManualSyncStarted()
        profileRepository.syncNow()
    }

    fun verifyCloudPresence(endpoint: String, token: String) = runCloudReaderAction(
        CloudReaderAction.VERIFY,
        R.string.settings_cloud_feedback_verify_failed,
    ) {
        cloudPresence.verifyAndSave(endpoint, token, consume = cloudPresenceIngestor::ingest)
            .toSettingsActionFeedback()
    }

    fun readCloudPresence() = runCloudReaderAction(
        CloudReaderAction.READ,
        R.string.settings_cloud_feedback_read_failed,
    ) {
        cloudPresence.read(consume = cloudPresenceIngestor::ingest).toSettingsActionFeedback()
    }

    private fun runCloudReaderAction(
        action: CloudReaderAction,
        @StringRes failureRes: Int,
        run: suspend () -> SettingsActionFeedback,
    ) {
        if (cloudBusy.value || cloudRefilingBusy.value) return
        viewModelScope.launch {
            val running = CloudReaderStatus(action)
            cloudBusy.value = true
            cloudReaderStatus.value = running
            try {
                val result = settingsCloudActionFeedback(SettingsText(failureRes), run)
                cloudReaderStatus.value = running.copy(result = result)
            } finally {
                if (cloudReaderStatus.value == running) cloudReaderStatus.value = null
                cloudBusy.value = false
            }
        }
    }

    fun setCloudRoutinePolicy(policy: CloudRoutinePolicy) {
        viewModelScope.launch {
            if (cloudPresence.configuration.first() != null) settings.setCloudRoutinePolicy(policy)
        }
    }

    /** Explicitly refresh the authenticated range bound; this never drains transition pages. */
    fun refreshCloudHistoricalRange() {
        if (cloudBusy.value || cloudRefilingBusy.value || uiState.value.cloudPresenceRefilingApplied) return
        viewModelScope.launch {
            cloudHistoricalRangeControls.update {
                it.copy(
                    lookupStatus = CloudHistoricalRangeLookupStatus.LOADING,
                    metadata = null,
                    lookupFailure = null,
                )
            }
            // A local configuration check avoids even issuing the metadata HTTP request when
            // the reader has not been configured. The lookup itself repeats this guard.
            if (cloudPresence.configuration.first() == null) {
                cloudHistoricalRangeControls.update {
                    it.copy(lookupStatus = CloudHistoricalRangeLookupStatus.UNCONFIGURED)
                }
                return@launch
            }
            val refreshed = when (val result = cloudPresence.lookupRangeMetadata()) {
                CloudPresenceRangeLookupResult.Unconfigured ->
                    cloudHistoricalRangeControls.value.copy(
                        lookupStatus = CloudHistoricalRangeLookupStatus.UNCONFIGURED,
                        metadata = null,
                    )
                CloudPresenceRangeLookupResult.NoSteamAccount ->
                    cloudHistoricalRangeControls.value.copy(
                        lookupStatus = CloudHistoricalRangeLookupStatus.NO_STEAM_ACCOUNT,
                        metadata = null,
                    )
                is CloudPresenceRangeLookupResult.Failed ->
                    cloudHistoricalRangeControls.value.copy(
                        lookupStatus = CloudHistoricalRangeLookupStatus.FAILED,
                        metadata = null,
                        lookupFailure = result.failure,
                    )
                is CloudPresenceRangeLookupResult.Success ->
                    cloudHistoricalRangeControls.value.copy(
                        lookupStatus = if (result.metadata.earliestObservedAt == null) {
                            CloudHistoricalRangeLookupStatus.EMPTY
                        } else {
                            CloudHistoricalRangeLookupStatus.AVAILABLE
                        },
                        metadata = result.metadata,
                        lookupFailure = null,
                    )
            }
            cloudHistoricalRangeControls.value = refreshed
        }
    }

    fun setCloudHistoricalStartChoice(choice: CloudPresenceHistoricalStartChoice) {
        cloudHistoricalRangeControls.update { it.copy(startChoice = choice) }
    }

    fun setCloudHistoricalStartDate(date: LocalDate?) {
        cloudHistoricalRangeControls.update { it.copy(customStartDate = date) }
    }

    fun setCloudHistoricalTransfer(enabled: Boolean) {
        if (enabled && !uiState.value.historyImported) return
        cloudHistoricalRangeControls.update {
            it.copy(
                transferPreDataPlay = enabled,
                cutoffLocalDateTime = if (enabled) it.cutoffLocalDateTime else null,
            )
        }
    }

    fun setCloudHistoricalCutoff(cutoff: LocalDateTime?) {
        if (!uiState.value.historyImported || !cloudHistoricalRangeControls.value.transferPreDataPlay) return
        cloudHistoricalRangeControls.update { it.copy(cutoffLocalDateTime = cutoff) }
    }

    fun removeCloudPresence() = runCloudReaderAction(
        CloudReaderAction.REMOVE,
        R.string.settings_cloud_feedback_remove_failed,
    ) {
        cloudPresence.removeConfiguration()
        cloudHistoricalRangeControls.update {
            it.copy(
                operation = null,
                pendingConfirmation = null,
                acquisitionStatus = CloudHistoricalAcquisitionStatus.IDLE,
            )
        }
        SettingsActionFeedback.success(SettingsText(R.string.settings_cloud_feedback_removed))
    }

    fun refileCloudPresence() {
        if (cloudBusy.value || cloudRefilingBusy.value || uiState.value.cloudPresenceRefilingApplied) return
        val current = cloudHistoricalRangeControls.value
        if (current.pendingConfirmation != null || current.operation != null) return
        val selected = resolveCloudHistoricalRangeControls(
            controls = current,
            historyImported = uiState.value.historyImported,
            nowAt = time.nowMillis(),
            zone = time.zone(),
        )
        if (selected.selection == null) return
        if (selected.transferPreDataPlay &&
            selected.cutoffResolution !is com.example.backlogium.domain.CloudPresencePreDataCutoffResolution.Confirmed
        ) return

        viewModelScope.launch {
            cloudBusy.value = true
            cloudRefilingBusy.value = true
            cloudReaderStatus.value = null
            cloudRefilingMessage.value = null
            try {
                when (val refreshed = cloudPresence.lookupRangeMetadata()) {
                    CloudPresenceRangeLookupResult.Unconfigured -> {
                        cloudHistoricalRangeControls.update {
                            it.copy(lookupStatus = CloudHistoricalRangeLookupStatus.UNCONFIGURED, metadata = null)
                        }
                        cloudRefilingMessage.value = SettingsActionFeedback.error(
                            SettingsText(R.string.settings_cloud_feedback_configure_first),
                        )
                    }
                    CloudPresenceRangeLookupResult.NoSteamAccount -> {
                        cloudHistoricalRangeControls.update {
                            it.copy(lookupStatus = CloudHistoricalRangeLookupStatus.NO_STEAM_ACCOUNT, metadata = null)
                        }
                        cloudRefilingMessage.value = SettingsActionFeedback.error(
                            SettingsText(R.string.settings_cloud_feedback_read_account_required),
                        )
                    }
                    is CloudPresenceRangeLookupResult.Failed -> {
                        cloudHistoricalRangeControls.update {
                            it.copy(
                                lookupStatus = CloudHistoricalRangeLookupStatus.FAILED,
                                metadata = null,
                                lookupFailure = refreshed.failure,
                            )
                        }
                        cloudRefilingMessage.value = SettingsActionFeedback.error(refreshed.failure.settingsMessage())
                    }
                    is CloudPresenceRangeLookupResult.Success -> {
                        val updated = resolveCloudHistoricalRangeControls(
                            controls = selected.copy(
                                lookupStatus = if (refreshed.metadata.earliestObservedAt == null) {
                                    CloudHistoricalRangeLookupStatus.EMPTY
                                } else {
                                    CloudHistoricalRangeLookupStatus.AVAILABLE
                                },
                                metadata = refreshed.metadata,
                                pendingConfirmation = null,
                            ),
                            historyImported = uiState.value.historyImported,
                            nowAt = time.nowMillis(),
                            zone = time.zone(),
                        )
                        cloudHistoricalRangeControls.value = updated
                        val refreshedSelection = updated.selection
                        val cutoff = (updated.cutoffResolution as? com.example.backlogium.domain.CloudPresencePreDataCutoffResolution.Confirmed)
                            ?.cutoffAt
                        if (refreshedSelection == null ||
                            (updated.transferPreDataPlay && cutoff == null)
                        ) {
                            cloudRefilingMessage.value = SettingsActionFeedback.error(
                                SettingsText(R.string.settings_cloud_range_selection_changed),
                            )
                        } else {
                            val ceiling = if (updated.transferPreDataPlay) {
                                cloudPresenceRefiling.currentImportedBalanceCeiling()
                            } else {
                                emptyList()
                            }
                            cloudHistoricalRangeControls.update {
                                it.copy(
                                    pendingConfirmation = CloudHistoricalRefilingConfirmation(
                                        metadata = refreshed.metadata,
                                        selection = refreshedSelection,
                                        confirmedCutoffAt = cutoff,
                                        importedBalanceCeiling = ceiling,
                                    ),
                                )
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_refile_failed),
                )
            } finally {
                cloudBusy.value = false
                cloudRefilingBusy.value = false
            }
        }
    }

    fun cancelCloudPresenceRefilingConfirmation() {
        cloudHistoricalRangeControls.update { it.copy(pendingConfirmation = null) }
    }

    fun confirmCloudPresenceRefiling() {
        if (cloudBusy.value || cloudRefilingBusy.value || uiState.value.cloudPresenceRefilingApplied) return
        val confirmation = cloudHistoricalRangeControls.value.pendingConfirmation ?: return
        cloudBusy.value = true
        cloudRefilingBusy.value = true
        cloudRefilingMessage.value = null
        cloudHistoricalRangeControls.update {
            it.copy(
                pendingConfirmation = null,
                acquisitionStatus = CloudHistoricalAcquisitionStatus.STARTING,
                acquisitionFailure = null,
                lastBatchPages = 0,
                lastBatchTransitions = 0,
            )
        }
        viewModelScope.launch {
            try {
                runAfterCloudHistoricalConfirmation(confirmation) { confirmed ->
                    when (val started = cloudPresence.beginHistoricalAcquisition(
                        selectedStartAt = confirmed.selection.selectedStartAt,
                        effectiveStartAt = confirmed.selection.effectiveStartAt,
                        metadata = confirmed.metadata,
                        startChoice = confirmed.selection.choice.name,
                        zoneId = confirmed.selection.zoneId,
                        confirmedCutoffAt = confirmed.confirmedCutoffAt,
                    )) {
                        is CloudHistoricalStartResult.Started -> {
                            cloudHistoricalRangeControls.update { it.copy(operation = started.operation) }
                            acquireCloudHistoricalBatch(started.operation.operationId)
                        }
                        is CloudHistoricalStartResult.Existing -> {
                            val operation = started.operation
                            cloudHistoricalRangeControls.update {
                                it.copy(
                                    operation = operation,
                                    acquisitionStatus = operation.toSettingsAcquisitionStatus(),
                                )
                            }
                            if (operation.matches(confirmed)) {
                                acquireCloudHistoricalBatch(operation.operationId)
                            } else {
                                cloudRefilingMessage.value = SettingsActionFeedback.error(
                                    SettingsText(R.string.settings_cloud_range_existing_operation),
                                )
                            }
                        }
                        is CloudHistoricalStartResult.Failed -> {
                            cloudHistoricalRangeControls.update {
                                it.copy(
                                    acquisitionStatus = CloudHistoricalAcquisitionStatus.FAILED,
                                    acquisitionFailure = started.failure,
                                )
                            }
                            cloudRefilingMessage.value = SettingsActionFeedback.error(started.failure.settingsMessage())
                        }
                        CloudHistoricalStartResult.Unconfigured ->
                            cloudRefilingMessage.value = SettingsActionFeedback.error(
                                SettingsText(R.string.settings_cloud_feedback_configure_first),
                            )
                        CloudHistoricalStartResult.NoSteamAccount ->
                            cloudRefilingMessage.value = SettingsActionFeedback.error(
                                SettingsText(R.string.settings_cloud_feedback_read_account_required),
                            )
                        CloudHistoricalStartResult.NoAvailableRange ->
                            cloudRefilingMessage.value = SettingsActionFeedback.error(
                                SettingsText(R.string.settings_cloud_range_empty),
                            )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                cloudHistoricalRangeControls.update {
                    it.copy(
                        acquisitionStatus = if (it.operation?.acquisitionComplete == true) {
                            CloudHistoricalAcquisitionStatus.APPLY_FAILED
                        } else {
                            CloudHistoricalAcquisitionStatus.FAILED
                        },
                    )
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_refile_failed),
                )
            } finally {
                cloudBusy.value = false
                cloudRefilingBusy.value = false
            }
        }
    }

    fun changeCloudPresenceRefilingDates() {
        if (cloudBusy.value || cloudRefilingBusy.value || uiState.value.cloudPresenceRefilingApplied) return
        val operation = cloudHistoricalRangeControls.value.operation ?: return
        cloudBusy.value = true
        cloudRefilingBusy.value = true
        viewModelScope.launch {
            try {
                if (cloudPresence.discardHistoricalAcquisition(operation.operationId)) {
                    cloudHistoricalRangeControls.update {
                        it.copy(
                            operation = null,
                            pendingConfirmation = null,
                            acquisitionStatus = CloudHistoricalAcquisitionStatus.IDLE,
                            acquisitionFailure = null,
                            lastBatchPages = 0,
                            lastBatchTransitions = 0,
                        )
                    }
                    cloudRefilingMessage.value = null
                } else {
                    cloudRefilingMessage.value = SettingsActionFeedback.error(
                        SettingsText(R.string.settings_cloud_range_discard_failed),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_range_discard_failed),
                )
            } finally {
                cloudBusy.value = false
                cloudRefilingBusy.value = false
            }
        }
    }

    fun continueCloudPresenceRefiling() {
        if (cloudBusy.value || cloudRefilingBusy.value || uiState.value.cloudPresenceRefilingApplied) return
        val operation = cloudHistoricalRangeControls.value.operation ?: return
        viewModelScope.launch {
            cloudBusy.value = true
            cloudRefilingBusy.value = true
            cloudRefilingMessage.value = null
            try {
                if (operation.acquisitionComplete) {
                    applyCompletedCloudHistoricalOperation(operation)
                } else {
                    acquireCloudHistoricalBatch(operation.operationId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                cloudHistoricalRangeControls.update {
                    it.copy(
                        acquisitionStatus = if (it.operation?.acquisitionComplete == true) {
                            CloudHistoricalAcquisitionStatus.APPLY_FAILED
                        } else {
                            CloudHistoricalAcquisitionStatus.FAILED
                        },
                    )
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_refile_failed),
                )
            } finally {
                cloudBusy.value = false
                cloudRefilingBusy.value = false
            }
        }
    }

    private suspend fun acquireCloudHistoricalBatch(operationId: String) {
        cloudHistoricalRangeControls.update {
            it.copy(acquisitionStatus = CloudHistoricalAcquisitionStatus.RUNNING, acquisitionFailure = null)
        }
        when (val result = cloudPresence.acquireHistoricalBatch(
            operationId = operationId,
            consume = cloudPresenceIngestor::ingestHistorical,
            onProgress = { operation, pages, transitions ->
                cloudHistoricalRangeControls.update {
                    it.copy(
                        operation = operation,
                        acquisitionStatus = CloudHistoricalAcquisitionStatus.RUNNING,
                        lastBatchPages = pages,
                        lastBatchTransitions = transitions,
                    )
                }
            },
        )) {
            is CloudHistoricalBatchResult.Partial -> cloudHistoricalRangeControls.update {
                it.copy(
                    operation = result.operation,
                    acquisitionStatus = CloudHistoricalAcquisitionStatus.PARTIAL,
                    lastBatchPages = result.pagesFetched,
                    lastBatchTransitions = result.transitionsFetched,
                    acquisitionFailure = null,
                )
            }
            is CloudHistoricalBatchResult.Failed -> {
                cloudHistoricalRangeControls.update {
                    it.copy(
                        operation = result.operation ?: it.operation,
                        acquisitionStatus = CloudHistoricalAcquisitionStatus.FAILED,
                        lastBatchPages = result.pagesFetched,
                        lastBatchTransitions = result.transitionsFetched,
                        acquisitionFailure = result.failure,
                    )
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(result.failure.settingsMessage())
            }
            is CloudHistoricalBatchResult.Complete -> {
                cloudHistoricalRangeControls.update {
                    it.copy(
                        operation = result.operation,
                        acquisitionStatus = CloudHistoricalAcquisitionStatus.READY,
                        lastBatchPages = result.pagesFetched,
                        lastBatchTransitions = result.transitionsFetched,
                    )
                }
                applyCompletedCloudHistoricalOperation(result.operation)
            }
            CloudHistoricalBatchResult.OperationNotFound -> {
                cloudHistoricalRangeControls.update {
                    it.copy(operation = null, acquisitionStatus = CloudHistoricalAcquisitionStatus.FAILED)
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_refile_failed),
                )
            }
            CloudHistoricalBatchResult.Unconfigured -> {
                cloudHistoricalRangeControls.update {
                    it.copy(acquisitionStatus = CloudHistoricalAcquisitionStatus.FAILED)
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_configure_first),
                )
            }
            CloudHistoricalBatchResult.NoSteamAccount -> {
                cloudHistoricalRangeControls.update {
                    it.copy(acquisitionStatus = CloudHistoricalAcquisitionStatus.FAILED)
                }
                cloudRefilingMessage.value = SettingsActionFeedback.error(
                    SettingsText(R.string.settings_cloud_feedback_read_account_required),
                )
            }
        }
    }

    private suspend fun applyCompletedCloudHistoricalOperation(operation: CloudHistoricalOperation) {
        cloudHistoricalRangeControls.update {
            it.copy(operation = operation, acquisitionStatus = CloudHistoricalAcquisitionStatus.APPLYING)
        }
        val result = cloudPresenceRefiling.applyHistorical(operation) { apply ->
            when (val guarded = cloudPresence.withCurrentHistoricalOperationForApply(
                operation.operationId,
                apply,
            )) {
                is CloudHistoricalApplyGuardResult.Ready -> guarded.value
                CloudHistoricalApplyGuardResult.OperationNotFound,
                CloudHistoricalApplyGuardResult.AcquisitionIncomplete,
                CloudHistoricalApplyGuardResult.Unconfigured,
                CloudHistoricalApplyGuardResult.NoSteamAccount,
                CloudHistoricalApplyGuardResult.StaleIdentity,
                -> error("Historical re-file is no longer valid for the active cloud reader")
            }
        }
        cloudHistoricalRangeControls.update {
            it.copy(acquisitionStatus = CloudHistoricalAcquisitionStatus.APPLIED)
        }
        if (result.operation == CloudPresenceRefilingOperation.APPLIED) {
            _hapticIntents.tryEmit(HapticIntent.Confirm)
        }
        cloudRefilingMessage.value = result.toSettingsActionFeedback()
    }

    fun reverseCloudPresenceRefiling() {
        if (cloudBusy.value || cloudRefilingBusy.value) return
        val receipt = uiState.value.cloudPresenceRefilingReceipt
        viewModelScope.launch {
            cloudRefilingBusy.value = true
            cloudRefilingMessage.value = null
            try {
                cloudRefilingMessage.value = settingsCloudActionFeedback(
                    failureMessage = SettingsText(R.string.settings_cloud_feedback_restore_failed),
                ) {
                    val result = cloudPresenceRefiling.reverse()
                    if (result.operation == CloudPresenceRefilingOperation.REVERSED) {
                        cloudHistoricalRangeControls.update {
                            it.restoreAfterCloudHistoricalReversal(receipt)
                        }
                        _hapticIntents.tryEmit(HapticIntent.Confirm)
                    }
                    result.toSettingsActionFeedback()
                }
            } finally {
                cloudRefilingBusy.value = false
            }
        }
    }

    fun onManualSharedGameInputChanged(value: String) {
        manualSharedGameInput.value = value
        manualSharedGameFeedback.value = null
    }

    fun importManualSharedGame() {
        if (manualSharedGameBusy.value) return
        viewModelScope.launch {
            manualSharedGameBusy.value = true
            manualSharedGameFeedback.value = null
            try {
                val configured = credentials.currentCredentials()
                val feedback = if (configured == null) {
                    ManualImportFeedback(
                        ManualImportFeedbackTone.ERROR,
                        SettingsText(R.string.settings_shared_game_title_account_required),
                        SettingsText(R.string.settings_shared_game_message_account_required),
                    )
                } else {
                    manualImportFeedback(
                        sharedGames.importManually(
                            manualSharedGameInput.value,
                            configured.apiKey,
                            configured.steamId,
                        ),
                    )
                }
                manualSharedGameFeedback.value = feedback
                when (feedback.tone) {
                    ManualImportFeedbackTone.SUCCESS -> _hapticIntents.tryEmit(HapticIntent.Confirm)
                    ManualImportFeedbackTone.ERROR -> _hapticIntents.tryEmit(HapticIntent.Reject)
                    ManualImportFeedbackTone.INFO -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val feedback = ManualImportFeedback(
                    ManualImportFeedbackTone.ERROR,
                    SettingsText(R.string.settings_shared_game_title_import_failed),
                    SettingsText(R.string.settings_shared_game_message_import_failed),
                )
                manualSharedGameFeedback.value = feedback
                _hapticIntents.tryEmit(HapticIntent.Reject)
            } finally {
                manualSharedGameBusy.value = false
            }
        }
    }

    fun downloadSteamAssets(mode: SteamAssetDownloadMode) = syncScheduler.downloadSteamAssets(mode)

    fun cancelSteamAssetDownload() = syncScheduler.cancelSteamAssetDownload()

    /** Manual checks bypass the worker cadence but persist the same last-attempt timestamp. */
    fun checkForUpdates() {
        if (updateCheckInProgress.value) return
        viewModelScope.launch {
            updateCheckInProgress.value = true
            updateCheckMessage.value = null
            updateCheckSeverity.value = null
            try {
                when (appUpdates.check(force = true)) {
                    is UpdateCheckResult.Available -> updateCheckSeverity.value = SettingsResultSeverity.SUCCESS
                    is UpdateCheckResult.NoUpdate,
                    is UpdateCheckResult.SkippedRecent,
                    -> {
                        updateCheckMessage.value = SettingsText(R.string.settings_up_to_date)
                        updateCheckSeverity.value = SettingsResultSeverity.SUCCESS
                    }
                    is UpdateCheckResult.Failed -> {
                        updateCheckMessage.value = SettingsText(R.string.settings_update_check_failed)
                        updateCheckSeverity.value = SettingsResultSeverity.ERROR
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                updateCheckMessage.value = SettingsText(R.string.settings_update_check_failed)
                updateCheckSeverity.value = SettingsResultSeverity.ERROR
            } finally {
                updateCheckInProgress.value = false
            }
        }
    }

    fun checkHltbDataset() = runDatasetAction(DatasetAction.CHECK) {
        when (val result = hltbDatasetRepository.checkAvailability()) {
            is HltbDatasetAvailability.Available -> Unit
            is HltbDatasetAvailability.NoUpdate -> {
                val label = if (result.appliedVersion == null) R.string.settings_completion_unavailable
                    else R.string.settings_completion_already_up_to_date
                reportDatasetAction(DatasetAction.CHECK, SettingsText(label), SettingsResultSeverity.SUCCESS)
            }
            is HltbDatasetAvailability.Failed -> reportDatasetFailure(DatasetAction.CHECK)
        }
    }

    fun applyHltbDataset(version: Long) = runDatasetAction(DatasetAction.APPLY) {
        val result = hltbDatasetRepository.downloadAndApply(version) { progress ->
            reportDatasetAction(DatasetAction.APPLY, progress.describe())
        }
        when (result) {
            is HltbDatasetCheckResult.Applied -> reportDatasetAction(
                DatasetAction.APPLY,
                SettingsText(
                    R.plurals.settings_completion_dataset_updated,
                    listOf(result.gamesGainingLengths),
                    quantity = result.gamesGainingLengths,
                ),
                SettingsResultSeverity.SUCCESS,
            )
            is HltbDatasetCheckResult.UpToDate -> reportDatasetAction(
                DatasetAction.APPLY, SettingsText(R.string.settings_completion_already_up_to_date), SettingsResultSeverity.SUCCESS,
            )
            is HltbDatasetCheckResult.Failed -> reportDatasetFailure(DatasetAction.APPLY)
        }
    }

    fun setDailyHltbDatasetChecks(enabled: Boolean) {
        viewModelScope.launch { hltbDatasetAvailabilityScheduler.setEnabled(enabled) }
    }

    private fun runDatasetAction(action: DatasetAction, block: suspend () -> Unit) {
        if (!hltbDatasetAction.compareAndSet(null, action)) return
        hltbDatasetReport.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                reportDatasetFailure(action)
            } finally {
                hltbDatasetAction.value = null
            }
        }
    }

    private fun reportDatasetAction(action: DatasetAction, message: SettingsText, severity: SettingsResultSeverity? = null) {
        hltbDatasetReport.value = DatasetReport(action, message, severity)
    }

    private fun reportDatasetFailure(action: DatasetAction) {
        val label = if (action == DatasetAction.CHECK) R.string.settings_update_check_failed
            else R.string.settings_completion_apply_failed
        reportDatasetAction(action, SettingsText(label), SettingsResultSeverity.ERROR)
    }

    private fun HltbDatasetProgress.describe(): SettingsText = when (this) {
        HltbDatasetProgress.Checking -> SettingsText(R.string.settings_completion_checking_newer)
        is HltbDatasetProgress.Downloading -> SettingsText(R.string.settings_completion_downloading)
        HltbDatasetProgress.Verifying -> SettingsText(R.string.settings_completion_verifying)
        HltbDatasetProgress.Applying -> SettingsText(R.string.settings_completion_applying)
    }

    /** Step 1 of the contribution export: show what the file reveals before anything is written. */
    fun onRequestContributionExport() {
        hltbContributionDisclosurePending.value = true
    }

    fun onDismissContributionDisclosure() {
        hltbContributionDisclosurePending.value = false
    }

    /**
     * The user proceeded past the disclosure. Prepares the contribution now, before any SAF
     * destination is chosen, so "nothing to contribute" never opens a file picker for nothing.
     */
    fun onConfirmContributionDisclosure() {
        hltbContributionDisclosurePending.value = false
        if (hltbContributionBusy.value) return
        viewModelScope.launch {
            hltbContributionBusy.value = true
            hltbContributionMessage.value = null
            hltbContributionSeverity.value = null
            try {
                when (val prepared = hltbContributionExporter.prepare()) {
                    HltbContributionPreparation.NothingToContribute -> {
                        hltbContributionMessage.value = SettingsText(R.string.settings_completion_no_resolved_games)
                        hltbContributionSeverity.value = SettingsResultSeverity.INFO
                        hltbContributionBusy.value = false
                    }
                    is HltbContributionPreparation.Ready -> {
                        preparedContribution = prepared
                        _contributionExportRequests.tryEmit(HltbContributionExporter.DEFAULT_FILE_NAME)
                        // hltbContributionBusy stays true until the destination is picked or cancelled.
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                hltbContributionMessage.value = SettingsText(R.string.settings_completion_prepare_failed)
                hltbContributionSeverity.value = SettingsResultSeverity.ERROR
                hltbContributionBusy.value = false
            }
        }
    }

    /** The SAF picker returned without a destination — nothing was written. */
    fun onContributionExportCancelled() {
        preparedContribution = null
        hltbContributionBusy.value = false
    }

    fun onContributionDestinationPicked(destination: Uri, contentResolver: ContentResolver) {
        val prepared = preparedContribution
        preparedContribution = null
        if (prepared == null) {
            hltbContributionBusy.value = false
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    hltbContributionExporter.writeTo(prepared, destination, contentResolver)
                }
                hltbContributionMessage.value = SettingsText(
                    R.plurals.settings_completion_contribution_saved,
                    listOf(prepared.mappingCount),
                    quantity = prepared.mappingCount,
                )
                hltbContributionSeverity.value = SettingsResultSeverity.SUCCESS
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                hltbContributionMessage.value = SettingsText(R.string.settings_completion_contribution_save_failed)
                hltbContributionSeverity.value = SettingsResultSeverity.ERROR
            } finally {
                hltbContributionBusy.value = false
            }
        }
    }

    /** Enqueue a one-time full achievement refresh, regardless of charging/wifi conditions. */
    fun reconcileNow() {
        viewModelScope.launch { profileRepository.reconcileNow() }
    }

    fun onProgressAlertChanged(category: com.example.backlogium.data.notifications.ProgressCategory, enabled: Boolean) = viewModelScope.launch {
        settings.setProgressAlert(category, enabled)
    }

    fun onAchievementWatchChanged(preferences: com.example.backlogium.domain.AchievementWatchPreferences) = viewModelScope.launch {
        settings.setAchievementWatch(preferences)
    }

    /** Start only from this visible Settings interaction; disabling is observed by the service. */
    fun onLiveMonitorEnabledChanged(enabled: Boolean) = viewModelScope.launch {
        settings.setLiveMonitorEnabled(enabled)
        _hapticIntents.tryEmit(HapticIntent.Toggle(enabled))
        if (enabled) presenceServiceStarter.startFromForeground(trigger = "settings")
    }

    fun setAdvancedExpanded(expanded: Boolean) = advancedExpanded.update { expanded }

    fun onFieldChanged(field: RuleField, text: String) {
        draftEdit.update { (it ?: RuleDraft.from(uiState.value.savedConfig)).with(field, text) }
    }

    fun onQuestModeChanged(mode: QuestMode) {
        draftEdit.update { (it ?: RuleDraft.from(uiState.value.savedConfig)).copy(questMode = mode) }
    }

    /** Abandon the pending edit and fall back to what is persisted. */
    fun discardChanges() {
        draftEdit.value = null
        confirmation.value = null
    }

    /**
     * Run the candidate config through a real (non-persisting) recompute and raise the
     * confirmation describing its concrete effect. Nothing is written by this.
     */
    fun requestSave() {
        val state = uiState.value
        val candidate = state.candidate ?: return
        val kind = state.savedConfig.changeKind(candidate)
        if (!kind.any || previewing.value) return

        viewModelScope.launch {
            previewing.update { true }
            try {
                val before = profileRepository.currentStats()
                val after = updateRuleConfig.preview(candidate)
                confirmation.value = RuleChangeConfirmation(
                    config = candidate,
                    kind = kind,
                    currentStreakBefore = before?.currentStreak ?: 0,
                    currentStreakAfter = after.currentStreak,
                    longestStreakBefore = before?.longestStreak ?: 0,
                    longestStreakAfter = after.longestStreak,
                    totalXpBefore = before?.totalXp ?: 0L,
                    totalXpAfter = after.xpState.totalXp,
                    levelBefore = before?.level ?: 1,
                    levelAfter = after.xpState.level,
                )
            } finally {
                previewing.update { false }
            }
        }
    }

    /** Decline: persist nothing, run no recompute, and leave the edit on screen. */
    fun dismissConfirmation() {
        confirmation.value = null
    }

    /** Confirm: persist the config and recompute under it as one operation. */
    fun confirmSave() {
        val pending = confirmation.value ?: return
        confirmation.value = null
        viewModelScope.launch {
            updateRuleConfig.apply(pending.config)
            // Re-seed the draft from what was persisted, so the screen reflects storage again.
            draftEdit.value = null
            _hapticIntents.tryEmit(HapticIntent.Confirm)
        }
    }

    /** Run the one-time historical-playtime import. Idempotent in the use case. */
    fun importSteamHistory() = runHistoryOp { profileRepository.importSteamHistory() }

    fun resumeHistoryImport() = runHistoryOp { profileRepository.resumeSteamHistory() }

    /** Undo a prior import so it can be run again (recovery / opt-out). */
    fun resetHistoryImport() = runHistoryOp {
        if (profileRepository.resetSteamHistoryImport() == PlaytimeBackfillResetResult.BLOCKED_BY_CLOUD_TRANSFER) {
            _toastMessages.tryEmit(SettingsText(R.string.settings_history_reset_cloud_refile_required))
        }
    }

    // Serialize import/reset behind one in-flight flag so the buttons show progress and
    // concurrent taps can't overlap.
    private fun runHistoryOp(op: suspend () -> Unit) {
        if (isImportingHistory.value) return
        isImportingHistory.value = true
        historyError.value = false
        viewModelScope.launch {
            try {
                op()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                historyError.value = true
            } finally {
                isImportingHistory.update { false }
            }
        }
    }

    fun onAutoSnapshotEnabledChanged(enabled: Boolean) = viewModelScope.launch {
        settings.setAutoSnapshotEnabled(enabled)
    }

    fun onSnapshotRetentionCountChanged(count: Int) = viewModelScope.launch {
        settings.setSnapshotRetentionCount(count)
    }

    fun onSnapshotIntervalHoursChanged(hours: Int) = viewModelScope.launch {
        settings.setSnapshotIntervalHours(hours)
    }

    fun onBackupFolderPicked(uri: Uri, flags: Int) = runBackupOp {
        val result = backupRepository.selectBackupFolder(uri, flags)
        if (result != null && result != BackupFolderAccess.Ready) {
            backupMessage.value = SettingsText(backupFolderError(result))
        }
    }

    fun onRetryBackupMigration() {
        backupRepository.resumeLegacyBackupMigration()
    }

    fun onShareBackup(backup: BackupEntry) = runBackupOp {
        val uri = backupRepository.prepareShare(backup)
        if (uri != null) {
            _backupShareRequests.emit(uri)
        } else {
            onBackupShareUnavailable()
            backupRepository.refreshBackups()
        }
    }

    fun onBackupShareUnavailable() {
        backupMessage.value = SettingsText(R.string.settings_backup_share_unavailable)
    }

    /** Export a backup to a user-chosen SAF destination. Always available. */
    fun onExportBackup(destination: Uri) = runBackupOp {
        backupMessage.value = backupRepository.exportTo(destination).describe()
    }

    /** A file was picked via SAF's OpenDocument — validate, then import or warn on mismatch. */
    fun onImportBackupPicked(source: Uri) = runBackupOp {
        importParsedBackup(backupRepository.parseFrom(source), R.string.settings_backup_invalid_file)
    }

    /** Restore a listed automatic snapshot through the same merge path as a manual import. */
    fun onRestoreSnapshot(backup: BackupEntry) = runBackupOp {
        importParsedBackup(backupRepository.parseStoredBackup(backup), R.string.settings_backup_snapshot_unreadable)
    }

    private suspend fun importParsedBackup(parsed: ParsedBackup, @StringRes invalidMessage: Int) {
        when (parsed) {
            ParsedBackup.InvalidFormat -> backupMessage.value = SettingsText(invalidMessage)
            is ParsedBackup.Invalid -> backupMessage.value = parsed.problems.describeRejection()
            is ParsedBackup.TooLarge -> backupMessage.value = parsed.describeTooLarge()
            is ParsedBackup.Valid -> proceedOrWarn(parsed.file)
        }
    }

    private suspend fun proceedOrWarn(file: BackupFile) {
        if (backupRepository.isMismatched(file)) {
            pendingMismatchImport.value = file
        } else {
            val summary = backupRepository.importBackup(file)
            backupMessage.value = summary.toSettingsMessage()
            _hapticIntents.tryEmit(HapticIntent.Confirm)
        }
    }

    /** The user confirmed the import despite the cross-account warning. */
    fun onConfirmMismatchImport() {
        val file = pendingMismatchImport.value ?: return
        pendingMismatchImport.value = null
        runBackupOp {
            val summary = backupRepository.importBackup(file)
            backupMessage.value = summary.toSettingsMessage()
            _hapticIntents.tryEmit(HapticIntent.Confirm)
        }
    }

    private fun com.example.backlogium.data.backup.BackupImportSummary.toSettingsMessage(): SettingsText = when {
        recoveryConflicts.isNotEmpty() -> SettingsText(
            R.string.settings_backup_imported_recovery_conflict,
            args = listOf(recoveryConflicts.size, recoveryConflicts.joinToString(" • ") { it.detail }),
        )
        recoveryWarnings.isNotEmpty() -> SettingsText(
            R.string.settings_backup_imported_recovery_warning,
            args = listOf(recoveryWarnings.size, recoveryWarnings.joinToString(" • ") { it.detail }),
        )
        else -> SettingsText(R.string.settings_backup_imported)
    }

    /** Delete one retained automatic snapshot after the user confirms the action in the UI. */
    fun onDeleteSnapshot(backup: BackupEntry) = runBackupOp {
        if (backupRepository.deleteStoredBackup(backup)) {
            backupMessage.value = SettingsText(R.string.settings_backup_snapshot_deleted)
            _hapticIntents.tryEmit(HapticIntent.Confirm)
        } else {
            backupMessage.value = SettingsText(R.string.settings_backup_snapshot_unavailable)
        }
    }

    fun onDismissMismatchImport() {
        pendingMismatchImport.value = null
    }

    fun onDismissBackupMessage() {
        backupMessage.value = null
    }

    fun restoreSharedGame(appId: Long) {
        if (sharedRestoreStatus.value[appId] == SharedRestoreStatus.PENDING) return
        sharedRestoreStatus.update { it + (appId to SharedRestoreStatus.PENDING) }
        viewModelScope.launch {
            val restored = try {
                sharedGames.reverseRemoval(appId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            sharedRestoreStatus.update {
                if (restored) it - appId else it + (appId to SharedRestoreStatus.FAILED)
            }
            _hapticIntents.tryEmit(if (restored) HapticIntent.Confirm else HapticIntent.Reject)
        }
    }

    fun refreshBackups() {
        viewModelScope.launch {
            try {
                backupRepository.refreshBackups()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                backupMessage.value = SettingsText(R.string.settings_backup_operation_failed)
            }
        }
    }

    // Serialize export/import/restore behind one in-flight flag, mirroring runHistoryOp.
    private fun runBackupOp(op: suspend () -> Unit) {
        if (backupBusy.value) return
        backupBusy.value = true
        backupMessage.value = null
        viewModelScope.launch {
            try {
                op()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (conflict: BackupDeadlineConflict) {
                backupMessage.value = SettingsText(
                    R.string.settings_backup_deadline_conflict, args = listOf(conflict.collectionName),
                )
            } catch (_: Exception) {
                backupMessage.value = SettingsText(R.string.settings_backup_operation_failed)
            } finally {
                backupBusy.update { false }
            }
        }
    }

    private data class RuleLocal(
        val draft: RuleDraft?,
        val advancedExpanded: Boolean,
        val previewing: Boolean,
        val confirmation: RuleChangeConfirmation?,
        val importing: Boolean,
    )

    private data class BackupLocal(
        val busy: Boolean,
        val message: SettingsText?,
        val pendingMismatch: BackupFile?,
        val status: BackupStatus,
    )

    private data class Local(val rule: RuleLocal, val backup: BackupLocal)

    private enum class DatasetAction { CHECK, APPLY }

    private data class HltbDatasetLocal(
        val coverage: HltbDatasetCoverage,
        val availableVersion: Long?,
        val dailyEnabled: Boolean,
        val action: DatasetAction?,
        val report: DatasetReport?,
    )

    private data class DatasetReport(
        val action: DatasetAction,
        val message: SettingsText,
        val severity: SettingsResultSeverity?,
    )

    private data class HltbContributionLocal(
        val disclosurePending: Boolean,
        val busy: Boolean,
        val message: SettingsText?,
        val severity: SettingsResultSeverity?,
    )

    private data class HltbLocal(val dataset: HltbDatasetLocal, val contribution: HltbContributionLocal)

    private data class UpdateCheckLocal(
        val inProgress: Boolean,
        val message: SettingsText?,
        val severity: SettingsResultSeverity?,
    )

    private data class CloudLocal(
        val endpoint: String,
        val tokenMasked: String,
        val lastSuccessAt: Long?,
        val lastFailureAt: Long?,
        val lastFailure: CloudReadFailure?,
        val healthy: Boolean?,
    )
}


/** Names what failed and where, rather than reporting only that the import failed (tasks.md 2.5). */
private fun List<BackupValidationProblem>.describeRejection(): SettingsText = SettingsText(
    R.string.settings_backup_rejected,
    listOf(
        SettingsTextList(
            items = map { problem ->
                SettingsText(
                    R.string.settings_backup_validation_problem,
                    listOf(problem.recordType, problem.index, problem.detail),
                )
            },
            separatorResId = R.string.settings_backup_validation_separator,
        ),
    ),
)

internal fun BackupExport.describe(): SettingsText = when (this) {
    BackupExport.COMPLETE -> SettingsText(R.string.settings_backup_exported)
    BackupExport.WITHOUT_JEV_ANSWERS -> SettingsText(R.string.settings_backup_exported_without_jev)
}

private fun ParsedBackup.TooLarge.describeTooLarge(): SettingsText {
    fun Long.toMb() = this / (1024 * 1024)
    return SettingsText(
        R.string.settings_backup_too_large,
        listOf(actualBytes.toMb(), limitBytes.toMb()),
    )
}

enum class ManualImportFeedbackTone { SUCCESS, INFO, ERROR }

data class ManualImportFeedback(
    val tone: ManualImportFeedbackTone,
    val title: SettingsText,
    val message: SettingsText,
)

internal fun manualImportFeedback(result: ManualSharedGameImportResult): ManualImportFeedback = when (result) {
    ManualSharedGameImportResult.InvalidInput -> ManualImportFeedback(
        ManualImportFeedbackTone.ERROR,
        SettingsText(R.string.settings_shared_game_feedback_title_invalid_input),
        SettingsText(R.string.settings_shared_game_feedback_invalid_input),
    )
    is ManualSharedGameImportResult.Owned -> ManualImportFeedback(
        ManualImportFeedbackTone.INFO,
        SettingsText(R.string.settings_shared_game_feedback_title_owned),
        SettingsText(R.string.settings_shared_game_feedback_owned, listOf(result.name)),
    )
    is ManualSharedGameImportResult.Excluded -> ManualImportFeedback(
        ManualImportFeedbackTone.ERROR,
        SettingsText(R.string.settings_shared_game_feedback_title_excluded),
        SettingsText(R.string.settings_shared_game_feedback_excluded, listOf(result.appId)),
    )
    is ManualSharedGameImportResult.NotAGame -> ManualImportFeedback(
        ManualImportFeedbackTone.ERROR,
        SettingsText(R.string.settings_shared_game_feedback_title_not_game),
        SettingsText(R.string.settings_shared_game_feedback_not_game, listOf(result.appId)),
    )
    is ManualSharedGameImportResult.Unavailable -> ManualImportFeedback(
        ManualImportFeedbackTone.ERROR,
        SettingsText(R.string.settings_shared_game_feedback_title_unavailable),
        SettingsText(
            when (result.at) {
                ManualImportUnavailableAt.OWNED_LIBRARY -> R.string.settings_shared_game_feedback_owned_unavailable
                ManualImportUnavailableAt.STORE -> R.string.settings_shared_game_feedback_store_unavailable
            },
        ),
    )
    is ManualSharedGameImportResult.Imported -> {
        val probe = when (val data = result.playerData) {
            is PlayerDataProbe.Returned -> if (data.total == 0) {
                SettingsText(R.string.settings_shared_game_feedback_no_achievements)
            } else {
                SettingsText(
                    R.plurals.settings_shared_game_feedback_achievements_returned,
                    listOf(data.total, data.unlocked),
                    quantity = data.total,
                )
            }
            PlayerDataProbe.NoData -> SettingsText(R.string.settings_shared_game_feedback_no_player_data)
            PlayerDataProbe.Unavailable ->
                SettingsText(R.string.settings_shared_game_feedback_achievement_check_unavailable)
        }
        ManualImportFeedback(
            ManualImportFeedbackTone.SUCCESS,
            SettingsText(
                if (result.alreadyTracked) R.string.settings_shared_game_feedback_title_already_tracked
                else R.string.settings_shared_game_feedback_title_imported,
            ),
            SettingsText(
                R.string.settings_shared_game_feedback_imported,
                listOf(
                    SettingsText(
                        if (result.alreadyTracked) R.string.settings_shared_game_feedback_already_tracked
                        else R.string.settings_shared_game_feedback_tracked_now,
                        listOf(result.name),
                    ),
                    probe,
                ),
            ),
        )
    }
}

internal fun manualImportMessage(result: ManualSharedGameImportResult): SettingsText =
    manualImportFeedback(result).message

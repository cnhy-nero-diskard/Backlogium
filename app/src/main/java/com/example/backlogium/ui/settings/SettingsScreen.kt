package com.example.backlogium.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backlogium.BuildConfig
import com.example.backlogium.R
import com.example.backlogium.data.backup.backupFileName
import com.example.backlogium.data.backup.backupShareChooser
import com.example.backlogium.data.repo.CloudRoutinePolicy
import com.example.backlogium.data.repo.HistoryImportReadiness
import com.example.backlogium.data.repo.RemovedSharedGame
import com.example.backlogium.data.repo.SteamLibraryStats
import com.example.backlogium.data.steamassets.SteamAssetDownloadMode
import com.example.backlogium.data.updates.AppUpdateState
import com.example.backlogium.data.updates.ReleaseNotesContract
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.CloudPresenceHistoricalStartChoice
import com.example.backlogium.domain.steamStoreCountry
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.ui.components.CachedLibrarySummary
import com.example.backlogium.ui.util.HapticIntent
import com.example.backlogium.ui.util.UiFormat
import com.example.backlogium.ui.util.playIfNotSilent
import com.example.backlogium.ui.util.rememberHaptics
import com.example.backlogium.work.GenreEnrichmentStatus
import compose.icons.TablerIcons
import compose.icons.tablericons.BrandSteam
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Download
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Pencil
import compose.icons.tablericons.Tool
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect

/**
 * Shared Settings-graph host. It owns activity-result launchers, transient dialogs, haptics, and
 * toasts so every overview/detail destination talks to one state holder and one action surface.
 * In the app shell this wraps the NavHost, rather than being called from an individual destination.
 */
@Composable
internal fun SettingsGraphScreen(
    viewModel: SettingsViewModel?,
    content: @Composable (SettingsGraphSession?) -> Unit,
) {
    val graphSession = if (viewModel == null) {
        null
    } else {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val haptics = rememberHaptics()
        val context = LocalContext.current

        val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri -> uri?.let(viewModel::onExportBackup) }
        val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> uri?.let(viewModel::onImportBackupPicked) }
        val backupFolderLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                data?.data?.let { viewModel.onBackupFolderPicked(it, data.flags) }
            }
        }
        val contributionExportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val resolver = context.contentResolver
            if (uri != null) {
                viewModel.onContributionDestinationPicked(uri, resolver)
            } else {
                viewModel.onContributionExportCancelled()
            }
        }
        SettingsGraphEffectCollectors(
            hapticIntents = viewModel.hapticIntents,
            toastMessages = viewModel.toastMessages,
            contributionExportRequests = viewModel.contributionExportRequests,
            onHapticIntent = haptics::playIfNotSilent,
            onToastMessage = { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() },
            onContributionExportRequest = contributionExportLauncher::launch,
        )
        LaunchedEffect(viewModel, context) {
            viewModel.backupShareRequests.collect { uri ->
                try {
                    context.startActivity(backupShareChooser(uri))
                } catch (_: ActivityNotFoundException) {
                    viewModel.onBackupShareUnavailable()
                }
            }
        }

        val actions = remember(viewModel, exportLauncher, importLauncher, backupFolderLauncher) {
            SettingsActions(
                onSyncNow = viewModel::syncNow,
                onWishlistStoreCountryChanged = viewModel::onWishlistStoreCountryChanged,
                onReconcileNow = viewModel::reconcileNow,
                onDownloadSteamAssets = viewModel::downloadSteamAssets,
                onCancelSteamAssetDownload = viewModel::cancelSteamAssetDownload,
                onLiveMonitorEnabledChanged = viewModel::onLiveMonitorEnabledChanged,
                onAchievementWatchChanged = viewModel::onAchievementWatchChanged,
                onProgressAlertChanged = viewModel::onProgressAlertChanged,
                onFieldChanged = viewModel::onFieldChanged,
                onQuestModeChanged = viewModel::onQuestModeChanged,
                onAdvancedExpandedChanged = viewModel::setAdvancedExpanded,
                onRequestSave = viewModel::requestSave,
                onDiscardChanges = viewModel::discardChanges,
                onConfirmSave = viewModel::confirmSave,
                onDismissConfirmation = viewModel::dismissConfirmation,
                onImportHistory = viewModel::importSteamHistory,
                onResetHistoryImport = viewModel::resetHistoryImport,
                onResumeHistoryImport = viewModel::resumeHistoryImport,
                onAutoSnapshotEnabledChanged = viewModel::onAutoSnapshotEnabledChanged,
                onSnapshotRetentionCountChanged = viewModel::onSnapshotRetentionCountChanged,
                onSnapshotIntervalHoursChanged = viewModel::onSnapshotIntervalHoursChanged,
                onExportBackup = { exportLauncher.launch(backupFileName(System.currentTimeMillis())) },
                onImportBackup = { importLauncher.launch(arrayOf("application/json")) },
                onChooseBackupFolder = {
                    backupFolderLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                        addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                        )
                    })
                },
                onRefreshBackups = viewModel::refreshBackups,
                onRetryBackupMigration = viewModel::onRetryBackupMigration,
                onShareBackup = viewModel::onShareBackup,
                onRestoreSnapshot = viewModel::onRestoreSnapshot,
                onDeleteSnapshot = viewModel::onDeleteSnapshot,
                onConfirmMismatchImport = viewModel::onConfirmMismatchImport,
                onDismissMismatchImport = viewModel::onDismissMismatchImport,
                onDismissBackupMessage = viewModel::onDismissBackupMessage,
                onCheckForUpdates = viewModel::checkForUpdates,
                onRestoreSharedGame = viewModel::restoreSharedGame,
                onManualSharedGameInputChanged = viewModel::onManualSharedGameInputChanged,
                onImportManualSharedGame = viewModel::importManualSharedGame,
                onCheckHltbDataset = viewModel::checkHltbDataset,
                onApplyHltbDataset = viewModel::applyHltbDataset,
                onDailyHltbDatasetChecksChanged = viewModel::setDailyHltbDatasetChecks,
                onRequestContributionExport = viewModel::onRequestContributionExport,
                onDismissContributionDisclosure = viewModel::onDismissContributionDisclosure,
                onConfirmContributionDisclosure = viewModel::onConfirmContributionDisclosure,
                onVerifyCloudPresence = viewModel::verifyCloudPresence,
                onReadCloudPresence = viewModel::readCloudPresence,
                onCloudRoutinePolicyChanged = viewModel::setCloudRoutinePolicy,
                onRemoveCloudPresence = viewModel::removeCloudPresence,
                onRefileCloudPresence = viewModel::refileCloudPresence,
                onReverseCloudPresenceRefiling = viewModel::reverseCloudPresenceRefiling,
                onRefreshCloudHistoricalRange = viewModel::refreshCloudHistoricalRange,
                onCloudHistoricalStartChoiceChanged = viewModel::setCloudHistoricalStartChoice,
                onCloudHistoricalStartDateChanged = viewModel::setCloudHistoricalStartDate,
                onCloudHistoricalTransferChanged = viewModel::setCloudHistoricalTransfer,
                onCloudHistoricalCutoffChanged = viewModel::setCloudHistoricalCutoff,
                onConfirmCloudPresenceRefiling = viewModel::confirmCloudPresenceRefiling,
                onCancelCloudPresenceRefilingConfirmation = viewModel::cancelCloudPresenceRefilingConfirmation,
                onContinueCloudPresenceRefiling = viewModel::continueCloudPresenceRefiling,
                onChangeCloudPresenceRefilingDates = viewModel::changeCloudPresenceRefilingDates,
            )
        }
        SettingsGraphSession(state = state, actions = actions)
    }

    content(graphSession)
    graphSession?.let { SettingsDialogs(state = it.state, actions = it.actions) }
}

/** The one graph-scoped presentation context shared by every Settings destination. */
internal data class SettingsGraphSession(
    val state: SettingsUiState,
    val actions: SettingsActions,
)

/** Collects one-shot graph events. The app shell composes this once above its NavHost. */
@Composable
internal fun SettingsGraphEffectCollectors(
    hapticIntents: Flow<HapticIntent>,
    toastMessages: Flow<SettingsText>,
    contributionExportRequests: Flow<String>,
    onHapticIntent: (HapticIntent) -> Unit,
    onToastMessage: (String) -> Unit,
    onContributionExportRequest: (String) -> Unit,
) {
    val context = LocalContext.current
    val currentOnHapticIntent by rememberUpdatedState(onHapticIntent)
    val currentOnToastMessage by rememberUpdatedState(onToastMessage)
    val currentOnContributionExportRequest by rememberUpdatedState(onContributionExportRequest)
    LaunchedEffect(hapticIntents) {
        hapticIntents.collect { currentOnHapticIntent(it) }
    }
    LaunchedEffect(toastMessages) {
        toastMessages.collect { currentOnToastMessage(it.resolve(context.resources)) }
    }
    LaunchedEffect(contributionExportRequests) {
        contributionExportRequests.collect { currentOnContributionExportRequest(it) }
    }
}

/** Every action the screen can raise, so the rendering half stays free of the view model. */
data class SettingsActions(
    val onSyncNow: () -> Unit,
    val onWishlistStoreCountryChanged: (String?) -> Unit = {},
    val onReconcileNow: () -> Unit,
    val onDownloadSteamAssets: (SteamAssetDownloadMode) -> Unit = {},
    val onCancelSteamAssetDownload: () -> Unit = {},
    val onLiveMonitorEnabledChanged: (Boolean) -> Unit,
    val onProgressAlertChanged: (com.example.backlogium.data.notifications.ProgressCategory, Boolean) -> Unit = { _, _ -> },
    val onAchievementWatchChanged: (com.example.backlogium.domain.AchievementWatchPreferences) -> Unit = {},
    val onFieldChanged: (RuleField, String) -> Unit,
    val onQuestModeChanged: (QuestMode) -> Unit,
    val onAdvancedExpandedChanged: (Boolean) -> Unit,
    val onRequestSave: () -> Unit,
    val onDiscardChanges: () -> Unit,
    val onConfirmSave: () -> Unit,
    val onDismissConfirmation: () -> Unit,
    val onImportHistory: () -> Unit,
    val onResetHistoryImport: () -> Unit,
    val onResumeHistoryImport: () -> Unit = {},
    val onAutoSnapshotEnabledChanged: (Boolean) -> Unit,
    val onSnapshotRetentionCountChanged: (Int) -> Unit,
    val onSnapshotIntervalHoursChanged: (Int) -> Unit,
    val onExportBackup: () -> Unit,
    val onImportBackup: () -> Unit,
    val onRestoreSnapshot: (BackupEntry) -> Unit,
    val onDeleteSnapshot: (BackupEntry) -> Unit,
    val onChooseBackupFolder: () -> Unit = {},
    val onRefreshBackups: () -> Unit = {},
    val onRetryBackupMigration: () -> Unit = {},
    val onShareBackup: (BackupEntry) -> Unit = {},
    val onConfirmMismatchImport: () -> Unit,
    val onDismissMismatchImport: () -> Unit,
    val onDismissBackupMessage: () -> Unit,
    val onCheckForUpdates: () -> Unit = {},
    val onOpenUpdate: () -> Unit = {},
    val onRestoreSharedGame: (Long) -> Unit = {},
    val onManualSharedGameInputChanged: (String) -> Unit = {},
    val onImportManualSharedGame: () -> Unit = {},
    val onCheckHltbDataset: () -> Unit = {},
    val onApplyHltbDataset: (Long) -> Unit = {},
    val onDailyHltbDatasetChecksChanged: (Boolean) -> Unit = {},
    val onRequestContributionExport: () -> Unit = {},
    val onDismissContributionDisclosure: () -> Unit = {},
    val onConfirmContributionDisclosure: () -> Unit = {},
    val onVerifyCloudPresence: (String, String) -> Unit = { _, _ -> },
    val onReadCloudPresence: () -> Unit = {},
    val onCloudRoutinePolicyChanged: (CloudRoutinePolicy) -> Unit = {},
    val onRemoveCloudPresence: () -> Unit = {},
    val onRefileCloudPresence: () -> Unit = {},
    val onReverseCloudPresenceRefiling: () -> Unit = {},
    val onRefreshCloudHistoricalRange: () -> Unit = {},
    val onCloudHistoricalStartChoiceChanged: (CloudPresenceHistoricalStartChoice) -> Unit = {},
    val onCloudHistoricalStartDateChanged: (LocalDate?) -> Unit = {},
    val onCloudHistoricalTransferChanged: (Boolean) -> Unit = {},
    val onCloudHistoricalCutoffChanged: (LocalDateTime?) -> Unit = {},
    val onConfirmCloudPresenceRefiling: () -> Unit = {},
    val onCancelCloudPresenceRefilingConfirmation: () -> Unit = {},
    val onContinueCloudPresenceRefiling: () -> Unit = {},
    val onChangeCloudPresenceRefilingDates: () -> Unit = {},
)

@Composable
internal fun SettingsDetailScreen(
    group: SettingsGroup,
    state: SettingsUiState,
    actions: SettingsActions,
    onBack: () -> Unit = {},
    onEditCredentials: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenSetup: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onOpenHiddenGames: () -> Unit = {},
    onOpenReview: () -> Unit = {},
    selected: SettingsSection? = null,
    selectedControl: SettingsControl? = null,
    desktopPaired: Boolean = false,
    upgradeable: Boolean = !BuildConfig.DEBUG,
    installedVersion: String = BuildConfig.VERSION_NAME,
    onOpen: (SettingsGroup, SettingsSection?) -> Unit = { _, _ -> },
    desktopContent: @Composable () -> Unit = {},
    gameTagsContent: @Composable () -> Unit = {},
) {
    val editingRules = group == SettingsGroup.GAMEPLAY || group == SettingsGroup.ADVANCED
    val guardExit = editingRules && (state.dirty || state.hasInvalidField)
    var pendingExit by rememberSaveable { mutableStateOf<String?>(null) }
    fun leave(target: String) {
        when (target) {
            "diagnostics" -> onOpenDiagnostics()
            "account" -> onOpen(SettingsGroup.STEAM_ACCOUNT, SettingsSection.ACCOUNT)
            else -> onBack()
        }
    }
    fun requestExit(target: String) {
        if (guardExit) pendingExit = target else leave(target)
    }
    androidx.activity.compose.BackHandler(enabled = guardExit) { requestExit("back") }
    pendingExit?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingExit = null },
            title = { Text(stringResource(R.string.settings_unsaved)) },
            text = { Text(stringResource(R.string.settings_unsaved_message)) },
            confirmButton = {
                TextButton(onClick = { pendingExit = null }) { Text(stringResource(R.string.settings_stay)) }
            },
            dismissButton = {
                SettingsDestructiveAction(stringResource(R.string.settings_discard), !state.previewing) {
                    actions.onDiscardChanges()
                    pendingExit = null
                    leave(target)
                }
            },
        )
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        SettingsHeader(stringResource(group.titleRes)) { requestExit("back") }
        if (state.loading) {
            SettingsLoadingRows()
            return@Column
        }
        if (group == SettingsGroup.DESKTOP) {
            androidx.compose.runtime.CompositionLocalProvider(LocalSettingsControl provides selectedControl) {
                if (selectedControl?.available(state, desktopPaired) == false) {
                    Text(stringResource(R.string.settings_match_unavailable))
                }
                if (selected == SettingsSection.DESKTOP && selectedControl == null) {
                    SettingsMatchHeading(SettingsSection.DESKTOP)
                }
                desktopContent()
            }
            return@Column
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (group == SettingsGroup.SYNCHRONIZATION && state.lastSyncError != null) {
                Text(stringResource(R.string.settings_summary_account_sync_failed), color = MaterialTheme.colorScheme.error)
            }
            val sections = SettingsSection.entries.filter { it.group == group && it.available(state, upgradeable) }
            if ((selected != null && selected !in sections) || selectedControl?.available(state, desktopPaired) == false) {
                Text(stringResource(R.string.settings_match_unavailable))
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalSettingsControl provides selectedControl) {
                for (section in sections) {
                    if (section == selected && selectedControl == null) {
                        SettingsMatchHeading(section)
                    }
                    when (section) {
                        SettingsSection.ACCOUNT -> {
                            SteamAccountCard(
                                configured = state.configured,
                                steamId = state.steamId,
                                apiKeyMasked = state.apiKeyMasked,
                                onEdit = onEditCredentials,
                            )
                        }
                        SettingsSection.SETUP -> RunSetupCard(state.configured, onOpenSetup)
                        SettingsSection.STOREFRONT -> WishlistStoreCountryCard(state.wishlistStoreCountry, actions.onWishlistStoreCountryChanged)
                        SettingsSection.SYNC -> {
                            SyncCard(
                                lastSyncAt = state.lastSyncAt,
                                syncing = state.isSyncing,
                                reconciling = state.isReconciling,
                                steamOperation = state.steamOperation,
                                achievementOperation = state.achievementOperation,
                                genreStatus = state.genreEnrichmentStatus,
                                onSyncNow = actions.onSyncNow,
                                onReconcileNow = actions.onReconcileNow,
                            )
                        }
                        SettingsSection.VERSION -> Text(stringResource(R.string.settings_update_version, installedVersion))
                        SettingsSection.UPDATES -> {
                            UpdateCard(
                                state = state.appUpdateState,
                                checking = state.updateCheckInProgress,
                                message = state.updateCheckMessage,
                                failed = state.updateCheckSeverity == SettingsResultSeverity.ERROR,
                                onCheck = actions.onCheckForUpdates,
                                onOpenUpdate = onOpenUpdate,
                            )
                        }
                        SettingsSection.PROJECT -> ProjectCard()
                        SettingsSection.LIVE_MONITOR -> {
                            LiveMonitorCard(
                                enabled = state.liveMonitorEnabled,
                                configured = state.configured,
                                onEnabledChanged = actions.onLiveMonitorEnabledChanged,
                            )
                            if (!state.configured) SettingsLink(SettingsGroup.STEAM_ACCOUNT) {
                                requestExit("account")
                            }
                        }
                        SettingsSection.ACHIEVEMENT_WATCH -> {
                            AchievementWatchSettings(state.achievementWatch, state.liveMonitorEnabled, actions.onAchievementWatchChanged)
                            if (!state.liveMonitorEnabled) {
                                SettingsLink(SettingsGroup.GAMEPLAY, onClick = { onOpen(SettingsGroup.GAMEPLAY, SettingsSection.LIVE_MONITOR) })
                            }
                        }
                        SettingsSection.PROGRESS_ALERTS -> ProgressAlertSettings(state.progressAlerts, actions.onProgressAlertChanged)
                        SettingsSection.MATCH_CENTER -> MatchCenterCard(onOpenReview)
                        SettingsSection.STEAM_PROFILE -> state.steamProfileUrl?.let { url ->
                            SteamProfileCard(url, state.steamLibraryStats)
                        }
                        SettingsSection.FAMILY_SHARING -> ManualSharedGameCard(state, actions)
                        SettingsSection.REMOVED_SHARED_GAMES -> {
                            RemovedSharedGamesCard(
                                removed = state.removedSharedGames,
                                statuses = state.sharedRestoreStatus,
                                onRestore = actions.onRestoreSharedGame,
                            )
                        }
                        SettingsSection.DAILY_QUEST -> {
                            SectionHeader(stringResource(R.string.settings_section_daily_quest))
                            DailyQuestCard(state, actions)
                        }
                        SettingsSection.HIDDEN_GAMES -> {
                            HiddenGamesCard(
                                hiddenCount = state.hiddenGameCount,
                                nonGameCandidateCount = state.nonGameCandidateCount,
                                onOpen = onOpenHiddenGames,
                            )
                        }
                        SettingsSection.CLOUD_PRESENCE -> CloudPresenceCard(state, actions)
                        SettingsSection.COMPLETION_TIMES -> {
                            CompletionTimesCard(state, actions)
                        }
                        SettingsSection.OFFLINE_STEAM_ASSETS -> {
                            OfflineSteamAssetsCard(
                                state = state,
                                onStart = actions.onDownloadSteamAssets,
                                onCancel = actions.onCancelSteamAssetDownload,
                                onOpenSync = { onOpen(SettingsGroup.SYNCHRONIZATION, SettingsSection.SYNC) },
                            )
                        }
                        SettingsSection.HISTORY -> {
                            HistoryImportCard(
                                readiness = state.historyReadiness,
                                error = state.historyError,
                                importing = state.isImportingHistory,
                                cloudTransferApplied = state.cloudPresenceTransferApplied,
                                onImport = actions.onImportHistory,
                                onReset = actions.onResetHistoryImport,
                                onOpenSync = { onOpen(SettingsGroup.SYNCHRONIZATION, SettingsSection.SYNC) },
                                onResume = actions.onResumeHistoryImport,
                            )
                        }
                        SettingsSection.DATA_BACKUP -> BackupSettingsContent(state, actions)
                        SettingsSection.DIAGNOSTICS -> SettingsPreferenceRow(stringResource(R.string.settings_diagnostics_title), TablerIcons.Tool, { requestExit("diagnostics") }, stringResource(R.string.settings_diagnostics_description))
                        SettingsSection.ADVANCED_RULES -> AdvancedCard(state, actions)
                        SettingsSection.DESKTOP -> Unit
                        SettingsSection.CLOUD_HISTORY -> CloudHistoryContent(state, actions)
                        SettingsSection.GAME_TAGS -> gameTagsContent()
                    }
                }
            }
            if (editingRules) RuleDraftActions(state, actions)
            when (group) {
                SettingsGroup.LIBRARY -> SettingsPreferenceRow(
                    title = stringResource(SettingsGroup.GAME_TAGS.titleRes),
                    icon = SettingsGroup.GAME_TAGS.icon,
                    onClick = { onOpen(SettingsGroup.GAME_TAGS, null) },
                    subtitle = stringResource(R.string.game_tags_link),
                )
                SettingsGroup.SYNCHRONIZATION -> {
                    for (page in listOf(SettingsGroup.CLOUD_CONNECTION, SettingsGroup.CLOUD_HISTORY, SettingsGroup.STEAM_HISTORY)) {
                        SettingsLink(page) { onOpen(page, null) }
                    }
                }
                SettingsGroup.CLOUD_HISTORY -> if (SettingsSection.CLOUD_HISTORY !in sections) {
                    Text(stringResource(R.string.settings_connect_reader_first))
                    SettingsLink(SettingsGroup.CLOUD_CONNECTION) { onOpen(SettingsGroup.CLOUD_CONNECTION, null) }
                }
                SettingsGroup.STORAGE -> SettingsLink(SettingsGroup.BACKUPS) { onOpen(SettingsGroup.BACKUPS, null) }
                SettingsGroup.PRIVACY -> {
                    state.cachedLibraryCounts?.let { counts ->
                        Card(Modifier.fillMaxWidth()) {
                            CachedLibrarySummary(counts, Modifier.padding(16.dp))
                        }
                    }
                    for ((label, description, target) in listOf(
                        Triple(R.string.settings_privacy_account, R.string.settings_privacy_account_info, SettingsSection.ACCOUNT),
                        Triple(R.string.settings_privacy_notifications, R.string.settings_privacy_notifications_info, SettingsSection.PROGRESS_ALERTS),
                        Triple(R.string.settings_privacy_cloud, R.string.settings_privacy_cloud_info, SettingsSection.CLOUD_PRESENCE),
                        Triple(R.string.settings_privacy_contribution, R.string.settings_privacy_contribution_info, SettingsSection.COMPLETION_TIMES),
                        Triple(R.string.settings_page_game_tags, R.string.game_tags_privacy, SettingsSection.GAME_TAGS),
                    )) {
                        SettingsPreferenceRow(
                            title = stringResource(label),
                            icon = target.group.icon,
                            onClick = { onOpen(target.group, target) },
                            subtitle = stringResource(description),
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun SettingsMatchHeading(section: SettingsSection) {
    val requester = remember { BringIntoViewRequester() }
    var located by rememberSaveable(section) { mutableStateOf(false) }
    Text(stringResource(section.titleRes), Modifier.bringIntoViewRequester(requester),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    LaunchedEffect(section) {
        if (!located) {
            requester.bringIntoView()
            located = true
        }
    }
}

@Composable
internal fun SettingsLoadingContent(group: SettingsGroup, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SettingsHeader(stringResource(group.titleRes), onBack)
        SettingsLoadingRows()
    }
}

@Composable
private fun SettingsLoadingRows() {
    repeat(4) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_summary_loading), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SettingsDialogs(state: SettingsUiState, actions: SettingsActions) {
    state.confirmation?.let { confirmation ->
        RuleChangeDialog(
            confirmation = confirmation,
            onConfirm = actions.onConfirmSave,
            onDismiss = actions.onDismissConfirmation,
        )
    }
    if (state.mismatchImportPending) {
        MismatchImportDialog(
            currentSteamId = state.steamId,
            backupSteamId = state.mismatchImportSteamId,
            onConfirm = actions.onConfirmMismatchImport,
            onDismiss = actions.onDismissMismatchImport,
        )
    }
    state.backupMessage?.let { message ->
        AlertDialog(
            onDismissRequest = actions.onDismissBackupMessage,
            title = { Text(stringResource(R.string.settings_backup_title)) },
            text = { Text(message.resolveText()) },
            confirmButton = {
                TextButton(onClick = actions.onDismissBackupMessage) {
                    Text(stringResource(R.string.settings_ok))
                }
            },
        )
    }
    if (state.hltbContributionDisclosurePending) {
        AlertDialog(
            onDismissRequest = actions.onDismissContributionDisclosure,
            title = { Text(stringResource(R.string.settings_contribution_disclosure_title)) },
            text = { Text(stringResource(R.string.settings_contribution_disclosure)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmContributionDisclosure) {
                    Text(stringResource(R.string.settings_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissContributionDisclosure) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

/**
 * The way back into first-run setup. Skipping setup during onboarding is a legitimate choice, and
 * making it unrecoverable except by clearing credentials would turn a reasonable "not now" into a
 * trap. Present whether or not setup has ever run; the checklist itself shows each stage's last
 * outcome and explains the missing-credentials case rather than starting stages that cannot succeed.
 */
@Composable
private fun RunSetupCard(configured: Boolean, onOpenSetup: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenSetup() }) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_run_setup_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (configured) {
                    stringResource(R.string.settings_run_setup_configured)
                } else {
                    stringResource(R.string.settings_run_setup_unconfigured)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The way back to anything hidden (add-hidden-games). Present whether or not anything is hidden:
 * the section is where a player looks to find out, and a hide with no route back would be a trap.
 * The count lives here; the section itself owns the list and every mutation.
 */
@Composable
private fun HiddenGamesCard(
    hiddenCount: Int,
    nonGameCandidateCount: Int,
    onOpen: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable { onOpen() }) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_section_hidden_games), style = MaterialTheme.typography.titleMedium)
            Text(
                text = when {
                    hiddenCount > 0 -> pluralStringResource(R.plurals.settings_hidden_count, hiddenCount, hiddenCount)
                    nonGameCandidateCount > 0 -> pluralStringResource(
                        R.plurals.settings_hidden_candidates,
                        nonGameCandidateCount,
                        nonGameCandidateCount,
                    )
                    else -> stringResource(R.string.settings_hidden_none)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

/**
 * The active SteamID and a masked API key, with an action that reopens onboarding. The raw key
 * never reaches this composable — [apiKeyMasked] is already redacted upstream. While
 * unconfigured the same card becomes the way into onboarding.
 */
@Composable
private fun SteamAccountCard(
    configured: Boolean,
    steamId: String,
    apiKeyMasked: String,
    onEdit: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = TablerIcons.BrandSteam,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_steam_account_title), style = MaterialTheme.typography.titleMedium)
                if (configured) {
                    Text(
                        text = stringResource(R.string.settings_steam_id, steamId),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = stringResource(R.string.settings_api_key, apiKeyMasked),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settings_steam_not_connected),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (configured) {
                TextButton(onClick = onEdit) {
                    Icon(
                        imageVector = TablerIcons.Pencil,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.settings_edit))
                }
            } else {
                Button(onClick = onEdit) { Text(stringResource(R.string.settings_connect)) }
            }
        }
    }
}

@Composable
internal fun WishlistStoreCountryCard(country: String?, onChange: (String?) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth().clickable { editing = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.settings_wishlist_storefront), style = MaterialTheme.typography.titleMedium)
            Text(country ?: stringResource(R.string.settings_wishlist_storefront_auto))
        }
    }
    if (editing) {
        var input by remember(country) { mutableStateOf(country.orEmpty()) }
        val selected = steamStoreCountry(input)
        val valid = input.isBlank() || selected != null
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.settings_wishlist_storefront)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_wishlist_storefront_help))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.settings_wishlist_storefront_code)) },
                        singleLine = true,
                        isError = !valid,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        onChange(selected)
                        editing = false
                    },
                ) { Text(stringResource(R.string.settings_wishlist_storefront_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

/**
 * Last successful sync plus the manual triggers. "Sync now" disables while a sync is already in
 * flight; "Full achievement refresh" disables while a reconciliation pass — forced or deferred —
 * is already enqueued or running, so a second tap can't cancel and restart an in-progress one.
 */
@Composable
internal fun SyncCard(
    lastSyncAt: Long,
    syncing: Boolean,
    reconciling: Boolean,
    steamOperation: com.example.backlogium.domain.OperationProgress?,
    achievementOperation: com.example.backlogium.domain.OperationProgress?,
    genreStatus: GenreEnrichmentStatus,
    onSyncNow: () -> Unit,
    onReconcileNow: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (syncing) {
                    stringResource(R.string.settings_syncing)
                } else {
                    stringResource(R.string.settings_last_sync, UiFormat.dateTime(lastSyncAt))
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(genreStatusLabelRes(genreStatus)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            )
            Button(onClick = onSyncNow, enabled = !syncing, modifier = Modifier.settingsControl(SettingsControl.SYNC_NOW)) {
                Text(stringResource(if (syncing) R.string.settings_sync_in_progress else R.string.settings_sync_now))
            }
            steamOperation?.let {
                com.example.backlogium.ui.components.OperationStatusRow(
                    stringResource(R.string.operation_steam), it)
            }

            HorizontalDivider()
            OutlinedButton(
                onClick = onReconcileNow,
                enabled = !reconciling,
                modifier = Modifier.settingsControl(SettingsControl.RECONCILE),
            ) {
                Text(stringResource(if (reconciling) R.string.settings_refreshing else R.string.settings_full_achievement_refresh))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.settings_refresh_included),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.settings_refresh_on_demand),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            achievementOperation?.let {
                com.example.backlogium.ui.components.OperationStatusRow(
                    stringResource(R.string.operation_achievements), it)
            }
        }
    }
}

@Composable
internal fun AchievementWatchSettings(
    preferences: com.example.backlogium.domain.AchievementWatchPreferences,
    liveMonitorEnabled: Boolean,
    onChanged: (com.example.backlogium.domain.AchievementWatchPreferences) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_watch), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (liveMonitorEnabled) R.string.settings_watch_running else R.string.settings_watch_prerequisite), style = MaterialTheme.typography.bodySmall)
            SettingsSwitch(stringResource(R.string.settings_watch_active), preferences.enabled) {
                onChanged(preferences.copy(enabled = it))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 30).forEach { seconds ->
                    FilterChip(selected = preferences.intervalSeconds == seconds,
                        onClick = { onChanged(preferences.copy(intervalSeconds = seconds)) },
                        label = { Text(stringResource(R.string.settings_watch_interval, seconds)) })
                }
            }
            SettingsSwitch(stringResource(R.string.settings_unlock_alerts), preferences.alertsEnabled, Modifier.settingsControl(SettingsControl.UNLOCK_ALERTS)) {
                onChanged(preferences.copy(alertsEnabled = it))
            }
            Text(stringResource(R.string.settings_watch_info),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@StringRes
private fun genreStatusLabelRes(status: GenreEnrichmentStatus): Int = when (status) {
    GenreEnrichmentStatus.IDLE -> R.string.settings_genres_idle
    GenreEnrichmentStatus.QUEUED -> R.string.settings_genres_queued
    GenreEnrichmentStatus.RUNNING -> R.string.settings_genres_fetching
    GenreEnrichmentStatus.RETRYING -> R.string.settings_genres_retrying
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SteamProfileCard(url: String, stats: SteamLibraryStats?) {
    val uriHandler = LocalUriHandler.current
    val openProfile = stringResource(R.string.settings_open_steam_profile)
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = openProfile) { uriHandler.openUri(url) }
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TablerIcons.BrandSteam, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                stats?.personaName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.settings_steam_profile),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(TablerIcons.ExternalLink, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        if (stats == null) {
            Text(
                stringResource(R.string.settings_steam_profile_first_sync),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                stats.steamLevel?.let { level ->
                    SteamProfileMetric(UiFormat.count(level), R.string.settings_steam_profile_level)
                }
                SteamProfileMetric(UiFormat.count(stats.ownedGameCount), R.string.settings_steam_profile_owned_games)
                SteamProfileMetric(
                    UiFormat.localizedMinutes(stats.playtimeMinutes),
                    R.string.settings_steam_profile_playtime,
                )
            }
        }
    }
}

@Composable
private fun SteamProfileMetric(value: String, @StringRes label: Int) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectCard() {
    val uriHandler = LocalUriHandler.current
    val repository = ReleaseNotesContract.REPOSITORY_URL
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_project_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_project_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, url) in listOf(
                    R.string.settings_project_repository to repository,
                    R.string.settings_project_maintainer to repository.substringBeforeLast('/'),
                    R.string.settings_project_issues to "$repository/issues",
                    R.string.settings_project_releases to "$repository/releases",
                    R.string.settings_project_license to "$repository/blob/master/LICENSE",
                )) {
                    TextButton(onClick = { uriHandler.openUri(url) }) {
                        Icon(TablerIcons.ExternalLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(label))
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateCard(
    state: AppUpdateState,
    checking: Boolean,
    message: SettingsText?,
    failed: Boolean,
    onCheck: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("updates_section"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = state.lastCheckAtMillis?.let {
                    stringResource(R.string.settings_update_last_checked, UiFormat.dateTime(it))
                } ?: stringResource(R.string.settings_update_never_checked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.available != null) {
                Text(
                    text = stringResource(R.string.settings_update_available, state.available.versionName),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = onOpenUpdate, modifier = Modifier.settingsControl(SettingsControl.REVIEW_UPDATE)) {
                    Text(stringResource(R.string.settings_update_review))
                }
            }
            if (message != null && (failed || state.available == null)) {
                Text(message.resolveText(), style = MaterialTheme.typography.bodySmall)
            } else if (state.available == null && state.lastCheckAtMillis != null) {
                Text(stringResource(R.string.settings_update_none), style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onCheck, enabled = !checking, modifier = Modifier.settingsControl(SettingsControl.CHECK_UPDATE)) {
                if (checking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(
                        if (checking) R.string.settings_update_checking else R.string.settings_update_check,
                    ),
                )
            }
        }
    }
}

@Composable
private fun MatchCenterCard(onOpenReview: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.settings_match_center_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onOpenReview) {
                Text(stringResource(R.string.settings_match_center_title))
            }
        }
    }
}

@Composable
private fun CompletionTimesCard(state: SettingsUiState, actions: SettingsActions) {
    val appliedVersion = state.hltbDatasetAppliedVersion
    val availableVersion = state.hltbDatasetAvailableVersion?.takeIf { it > (appliedVersion ?: 0L) }
    val busy = state.hltbDatasetCheckInProgress || state.hltbDatasetApplyInProgress
    val announcedVersion = availableVersion?.takeUnless {
        busy || state.hltbDatasetCheckMessage != null || state.hltbDatasetApplyMessage != null
    }
    var showAvailability by remember(announcedVersion) { mutableStateOf(announcedVersion != null) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(announcedVersion) {
        if (announcedVersion != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(5_000L, containsText = true) ?: 5_000L)
            showAvailability = false
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("completion_times_section"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.settings_completion_dataset_title), style = MaterialTheme.typography.titleMedium)
            if (appliedVersion != null) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.settings_completion_installed_version, appliedVersion),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    state.hltbDatasetGatheredAt?.let { gatheredAt ->
                        Text(
                            text = stringResource(
                                R.string.settings_completion_gathered,
                                UiFormat.dateTime(gatheredAt),
                                state.hltbDatasetCoveredGameCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.settings_completion_none),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            state.hltbDatasetCheckMessage?.let { message ->
                Text(message.resolveText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = actions.onCheckHltbDataset,
                enabled = !busy,
                modifier = Modifier.settingsControl(SettingsControl.DATASET),
            ) {
                if (state.hltbDatasetCheckInProgress) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(
                    if (state.hltbDatasetCheckInProgress) R.string.settings_completion_checking else R.string.settings_completion_check,
                ))
            }
            availableVersion?.let { version ->
                Column {
                    Button(
                        onClick = { actions.onApplyHltbDataset(version) },
                        enabled = !busy,
                        modifier = Modifier.settingsControl(SettingsControl.APPLY_DATASET),
                    ) {
                        Text(stringResource(R.string.settings_completion_apply_version, version))
                    }
                    AnimatedVisibility(visible = showAvailability) {
                        Text(
                            stringResource(R.string.settings_completion_offer, version),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            state.hltbDatasetApplyMessage?.let { message ->
                Text(message.resolveText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider()
            SettingsSwitch(
                label = stringResource(R.string.settings_completion_daily),
                checked = state.hltbDatasetDailyEnabled,
                modifier = Modifier.settingsControl(SettingsControl.DAILY_DATASET),
                onChanged = actions.onDailyHltbDatasetChecksChanged,
            )
            Text(
                stringResource(R.string.settings_completion_daily_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()

            Text(
                text = stringResource(R.string.settings_completion_contribute),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.hltbContributionMessage?.let { message ->
                Text(message.resolveText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = actions.onRequestContributionExport,
                enabled = !state.hltbContributionBusy,
                modifier = Modifier.settingsControl(SettingsControl.CONTRIBUTE),
            ) {
                Text(
                    stringResource(
                        if (state.hltbContributionBusy) R.string.settings_completion_preparing
                        else R.string.settings_completion_export,
                    ),
                )
            }
        }
    }
}

/** Explicitly armed background presence polling, separate from the periodic full Steam sync. */
@Composable
private fun LiveMonitorCard(
    enabled: Boolean,
    configured: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(enabled, enabled = configured, role = Role.Switch, onValueChange = onEnabledChanged)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_monitor_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (configured) {
                        stringResource(R.string.settings_monitor_configured)
                    } else {
                        stringResource(R.string.settings_monitor_unconfigured)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(16.dp))
            Switch(
                checked = enabled,
                onCheckedChange = null,
                enabled = configured,
            )
        }
    }
}

/**
 * The family-shared games the player removed, and the way back. Shown only when something has been
 * removed: a standing empty section would explain a feature most players never touch.
 *
 * Restoring recreates the tracked shared-game row immediately, so it is visible in Library and
 * available to add to collections again. Future play observations provide its sessions.
 */
@Composable
private fun RemovedSharedGamesCard(
    removed: List<RemovedSharedGame>,
    statuses: Map<Long, SharedRestoreStatus>,
    onRestore: (Long) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.settings_removed_shared_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            removed.forEach { game ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = game.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRestore(game.appId) }, enabled = statuses[game.appId] != SharedRestoreStatus.PENDING) {
                        Text(stringResource(if (statuses[game.appId] == SharedRestoreStatus.PENDING)
                            R.string.settings_restoring_game else R.string.settings_track_again))
                    }
                }
                if (statuses[game.appId] == SharedRestoreStatus.FAILED) {
                    Text(stringResource(R.string.settings_shared_game_toast_restore_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DailyQuestCard(state: SettingsUiState, actions: SettingsActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RuleTextField(RuleField.QUEST_GOAL_MINUTES, state, actions)

            Column {
                Text(
                    stringResource(R.string.settings_quest_counts_toward),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuestMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.draft.questMode == mode,
                            onClick = { actions.onQuestModeChanged(mode) },
                            label = { Text(stringResource(questModeLabelRes(mode))) },
                        )
                    }
                }
            }

            RuleTextField(RuleField.STREAK_GRACE_DAYS, state, actions)
            Text(
                text = stringResource(R.string.settings_quest_grace_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The advanced rules, collapsed by default. The controls are composed only while expanded, so
 * an unexpanded section costs nothing and cannot be interacted with by accident.
 */
@Composable
private fun AdvancedCard(state: SettingsUiState, actions: SettingsActions) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings-advanced-toggle")
                    .clickable(role = Role.Button) { actions.onAdvancedExpandedChanged(!state.advancedExpanded) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_advanced_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.settings_advanced_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (state.advancedExpanded) {
                        TablerIcons.ChevronUp
                    } else {
                        TablerIcons.ChevronDown
                    },
                    contentDescription = stringResource(
                        if (state.advancedExpanded) R.string.settings_collapse else R.string.settings_expand,
                    ),
                )
            }

            AnimatedVisibility(visible = state.advancedExpanded) {
                Column(
                    modifier = Modifier.padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RuleField.entries.filter { it.advanced }.forEach { field ->
                        RuleTextField(field, state, actions)
                    }
                }
            }
        }
    }
}

/** A single numeric rule input, rejecting values the engine cannot meaningfully use. */
@Composable
private fun RuleTextField(
    field: RuleField,
    state: SettingsUiState,
    actions: SettingsActions,
) {
    val error = state.draft.errorFor(field)
    OutlinedTextField(
        value = state.draft.values[field].orEmpty(),
        onValueChange = { actions.onFieldChanged(field, it) },
        label = { Text(stringResource(field.labelResource())) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let {
            {
                Text(
                    stringResource(
                        field.rejectionResource(),
                        *field.rejectionResourceArgs().toTypedArray(),
                    ),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Both rule editors use this draft. Review previews the effect before applying the changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDraftActions(state: SettingsUiState, actions: SettingsActions) {
    if (!state.dirty && !state.hasInvalidField) return

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = actions.onRequestSave,
            enabled = state.dirty && !state.previewing,
        ) {
            if (state.previewing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(if (state.previewing) R.string.settings_reviewing_rules else R.string.settings_review_rules))
        }
        TextButton(onClick = actions.onDiscardChanges, enabled = !state.previewing) {
            Text(stringResource(R.string.settings_discard_rule_edits))
        }
    }
}

/**
 * States the concrete effect of the pending rule change before any of it lands.
 *
 * Deriving every gamification value from raw inputs means a rule change re-evaluates the
 * player's entire recorded history, so this names the real numbers the recompute produced —
 * not a generic "this may affect your progress". The longest streak shown is the protected
 * high-water value, which is what will actually be written.
 */
@Composable
private fun RuleChangeDialog(
    confirmation: RuleChangeConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_apply_rules_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_apply_rules_message))
                if (confirmation.kind.questRules) {
                    Text(
                        text = stringResource(
                            R.string.settings_current_streak,
                            confirmation.currentStreakBefore,
                            confirmation.currentStreakAfter,
                        ),
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_longest_streak,
                            confirmation.longestStreakBefore,
                            confirmation.longestStreakAfter,
                        ),
                    )
                }
                if (confirmation.kind.advancedRules) {
                    Text(
                        text = stringResource(
                            R.string.settings_total_xp,
                            confirmation.totalXpBefore,
                            confirmation.totalXpAfter,
                        ),
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_level,
                            confirmation.levelBefore,
                            confirmation.levelAfter,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.settings_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

/**
 * One-time "Import Steam history" control (add-playtime-backfill). Before importing it offers
 * the action behind a confirmation that spells out the effect (counts past playtime toward XP,
 * one-time, matched games capped / unmatched counted in full). After importing it reflects the
 * completed state and offers a reset that undoes the import so it can be run again.
 */
@Composable
internal fun HistoryImportCard(
    readiness: HistoryImportReadiness,
    importing: Boolean,
    cloudTransferApplied: Boolean,
    onImport: () -> Unit,
    onReset: () -> Unit,
    onOpenSync: () -> Unit,
    onResume: () -> Unit,
    error: Boolean = false,
) {
    val imported = readiness == HistoryImportReadiness.IMPORTED
    var showConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.settings_history_title), style = MaterialTheme.typography.titleMedium)
            if (error) Text(stringResource(R.string.settings_history_operation_failed),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(4.dp))
            if (imported) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = TablerIcons.CircleCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_history_imported),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_history_imported_description),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (cloudTransferApplied) {
                    Text(
                        text = stringResource(R.string.settings_history_reset_cloud_refile_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { showResetConfirm = true },
                    enabled = historyImportResetEnabled(imported, importing, cloudTransferApplied),
                ) {
                    if (importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(stringResource(R.string.settings_history_reset))
                    }
                }
            } else if (readiness == HistoryImportReadiness.NEEDS_SYNC) {
                Text(
                    stringResource(R.string.settings_history_needs_sync),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onOpenSync) {
                    Text(stringResource(R.string.settings_review_sync))
                }
            } else if (readiness == HistoryImportReadiness.PENDING) {
                Text(
                    stringResource(R.string.settings_history_pending),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onResume, enabled = !importing) {
                    Text(stringResource(R.string.settings_history_resume))
                }
            } else {
                Text(
                    text = stringResource(R.string.settings_history_unimported_description),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showConfirm = true },
                    enabled = !importing,
                ) {
                    if (importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = TablerIcons.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_history_import))
                    }
                }
            }
        }
    }

    if (showConfirm && readiness == HistoryImportReadiness.READY) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.settings_history_import_title)) },
            text = {
                Text(stringResource(R.string.settings_history_import_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        onImport()
                    },
                ) {
                    Text(stringResource(R.string.settings_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showResetConfirm && imported) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.settings_history_reset_title)) },
            text = {
                Text(stringResource(R.string.settings_history_reset_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onReset()
                    },
                ) {
                    Text(stringResource(R.string.settings_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

/**
 * User-facing names for the quest scope. `GOAL_ONLY` keeps its engine name while its label follows
 * the Library's "Focus" wording — this chip is the one place where that section's name has a
 * functional consequence, so leaving it as "Goal games only" would leave the relabel half-done.
 */
@StringRes
private fun questModeLabelRes(mode: QuestMode): Int = when (mode) {
    QuestMode.ANY -> R.string.settings_quest_any_game
    QuestMode.GOAL_ONLY -> R.string.settings_quest_focus_only
}

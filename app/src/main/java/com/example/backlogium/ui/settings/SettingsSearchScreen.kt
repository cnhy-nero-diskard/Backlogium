package com.example.backlogium.ui.settings

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.BuildConfig
import com.example.backlogium.R
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.domain.CloudPresenceHistoricalStartChoice

internal enum class SettingsControl(val section: SettingsSection, @StringRes val label: Int, @StringRes val synonyms: Int? = null) {
    SYNC_NOW(SettingsSection.SYNC, R.string.settings_sync_now),
    RECONCILE(SettingsSection.SYNC, R.string.settings_full_achievement_refresh, R.string.settings_find_reconcile),
    UNLOCK_ALERTS(SettingsSection.ACHIEVEMENT_WATCH, R.string.settings_unlock_alerts),
    ALERT_NEW_GAMES(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_owned, R.string.settings_find_alert_new_games),
    ALERT_SHARED_GAMES(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_shared, R.string.settings_find_alert_shared_games),
    ALERT_BROKEN_STREAKS(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_streak, R.string.settings_find_alert_streaks),
    ALERT_DAILY_QUOTA(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_quota, R.string.settings_find_alert_quota),
    ALERT_COMPLETED_GAMES(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_completion, R.string.settings_find_alert_completed_games),
    ALERT_YESTERDAY_RECAP(SettingsSection.PROGRESS_ALERTS, R.string.progress_alerts_recap, R.string.settings_find_alert_recap),
    DESKTOP_FIND(SettingsSection.DESKTOP, R.string.desktop_search, R.string.settings_find_desktop_discovery),
    DESKTOP_ENTER_ADDRESS(SettingsSection.DESKTOP, R.string.desktop_enter_address, R.string.settings_find_desktop_address),
    DESKTOP_REFRESH(SettingsSection.DESKTOP, R.string.desktop_refresh),
    DESKTOP_UNPAIR(SettingsSection.DESKTOP, R.string.desktop_unpair),
    DESKTOP_SORT(SettingsSection.DESKTOP, R.string.desktop_sort_installations, R.string.settings_find_desktop_sort),
    CLOUD_VERIFY_SAVE(
        SettingsSection.CLOUD_PRESENCE,
        R.string.settings_cloud_verify_save,
        R.string.settings_find_cloud_verify_save,
    ),
    CLOUD_VERIFY_REPLACEMENT(
        SettingsSection.CLOUD_PRESENCE,
        R.string.settings_cloud_verify_replacement,
        R.string.settings_find_cloud_verify_replacement,
    ),
    CLOUD_REMOVE_READER(SettingsSection.CLOUD_PRESENCE, R.string.settings_cloud_remove_reader),
    CLOUD_READ(SettingsSection.CLOUD_PRESENCE, R.string.settings_cloud_read_now),
    CLOUD_SCHEDULE(SettingsSection.CLOUD_PRESENCE, R.string.settings_cloud_routine_title, R.string.settings_find_schedule),
    UNDO_REFILING(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_undo_refiling, R.string.settings_find_undo_refiling),
    CLOUD_RANGE_REFRESH(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_refresh, R.string.settings_find_cloud_range_refresh),
    CLOUD_RANGE_RECENT_START(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_recent_choice),
    CLOUD_RANGE_CUSTOM_START(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_custom_choice),
    CLOUD_RANGE_START_DATE(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_choose_date),
    CLOUD_RANGE_TRANSFER(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_transfer_imported),
    CLOUD_RANGE_CUTOFF(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_choose_cutoff),
    CLOUD_RANGE_REVIEW(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_review, R.string.settings_find_cloud_range_review),
    CLOUD_RANGE_CONTINUE(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_continue, R.string.settings_find_cloud_range_continue),
    CLOUD_RANGE_CHANGE_DATES(SettingsSection.CLOUD_HISTORY, R.string.settings_cloud_range_change_dates),
    DATASET(SettingsSection.COMPLETION_TIMES, R.string.settings_completion_check),
    APPLY_DATASET(SettingsSection.COMPLETION_TIMES, R.string.settings_completion_apply),
    DAILY_DATASET(SettingsSection.COMPLETION_TIMES, R.string.settings_completion_daily),
    CONTRIBUTE(SettingsSection.COMPLETION_TIMES, R.string.settings_completion_export),
    AUTO_SNAPSHOT(SettingsSection.DATA_BACKUP, R.string.settings_backup_automatic_title),
    BACKUP_FOLDER(SettingsSection.DATA_BACKUP, R.string.settings_backup_folder, R.string.settings_find_backup_folder),
    BACKUP_MIGRATION(SettingsSection.DATA_BACKUP, R.string.settings_backup_retry_migration, R.string.settings_find_backup_migration),
    RETENTION(SettingsSection.DATA_BACKUP, R.string.settings_backup_keep, R.string.settings_find_retention),
    INTERVAL(SettingsSection.DATA_BACKUP, R.string.settings_backup_interval, R.string.settings_find_backup_interval),
    SNAPSHOTS(SettingsSection.DATA_BACKUP, R.string.settings_backup_snapshots, R.string.settings_find_restore),
    SHARE_BACKUP(SettingsSection.DATA_BACKUP, R.string.settings_backup_share, R.string.settings_find_backup_share),
    EXPORT_BACKUP(SettingsSection.DATA_BACKUP, R.string.settings_export_backup),
    IMPORT_BACKUP(SettingsSection.DATA_BACKUP, R.string.settings_import_backup),
    CHECK_UPDATE(SettingsSection.UPDATES, R.string.settings_update_check),
    REVIEW_UPDATE(SettingsSection.UPDATES, R.string.settings_update_review, R.string.settings_find_release_notes);

    fun available(state: SettingsUiState, desktopPaired: Boolean = false): Boolean = when (this) {
        DESKTOP_FIND, DESKTOP_ENTER_ADDRESS -> !desktopPaired
        DESKTOP_REFRESH, DESKTOP_UNPAIR -> desktopPaired
        CLOUD_VERIFY_SAVE -> state.cloudEndpoint.isBlank()
        CLOUD_VERIFY_REPLACEMENT, CLOUD_REMOVE_READER -> state.cloudEndpoint.isNotBlank()
        CLOUD_READ, CLOUD_SCHEDULE -> state.cloudEndpoint.isNotBlank()
        UNDO_REFILING -> state.cloudPresenceRefilingApplied
        CLOUD_RANGE_REFRESH, CLOUD_RANGE_REVIEW -> state.cloudEndpoint.isNotBlank() &&
            !state.cloudPresenceRefilingApplied && state.cloudHistoricalRangeControls.operation == null
        CLOUD_RANGE_RECENT_START, CLOUD_RANGE_CUSTOM_START, CLOUD_RANGE_TRANSFER -> state.cloudEndpoint.isNotBlank() &&
            !state.cloudPresenceRefilingApplied && state.cloudHistoricalRangeControls.operation == null &&
            state.cloudHistoricalRangeControls.lookupStatus == CloudHistoricalRangeLookupStatus.AVAILABLE
        CLOUD_RANGE_START_DATE -> state.cloudEndpoint.isNotBlank() &&
            !state.cloudPresenceRefilingApplied && state.cloudHistoricalRangeControls.operation == null &&
            state.cloudHistoricalRangeControls.lookupStatus == CloudHistoricalRangeLookupStatus.AVAILABLE &&
            state.cloudHistoricalRangeControls.startChoice == CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE
        CLOUD_RANGE_CUTOFF -> state.cloudEndpoint.isNotBlank() && state.historyImported &&
            !state.cloudPresenceRefilingApplied && state.cloudHistoricalRangeControls.operation == null &&
            state.cloudHistoricalRangeControls.lookupStatus == CloudHistoricalRangeLookupStatus.AVAILABLE &&
            state.cloudHistoricalRangeControls.transferPreDataPlay
        CLOUD_RANGE_CONTINUE -> state.cloudEndpoint.isNotBlank() && !state.cloudPresenceRefilingApplied &&
            state.cloudHistoricalRangeControls.operation != null && state.cloudHistoricalRangeControls.acquisitionStatus in setOf(
                CloudHistoricalAcquisitionStatus.PARTIAL,
                CloudHistoricalAcquisitionStatus.FAILED,
                CloudHistoricalAcquisitionStatus.READY,
                CloudHistoricalAcquisitionStatus.APPLY_FAILED,
            )
        CLOUD_RANGE_CHANGE_DATES -> state.cloudEndpoint.isNotBlank() && !state.cloudPresenceRefilingApplied &&
            state.cloudHistoricalRangeControls.operation?.state in setOf("ACQUIRING", "COMPLETE")
        BACKUP_MIGRATION -> state.backups.folder.access == BackupFolderAccess.Ready &&
            state.backups.migration in setOf(BackupMigration.Pending, BackupMigration.NeedsAttention)
        SNAPSHOTS -> state.backups.entries.isNotEmpty()
        SHARE_BACKUP -> state.backups.entries.isNotEmpty() && !state.backupBusy
        BACKUP_FOLDER -> !state.backupBusy
        REVIEW_UPDATE -> state.appUpdateState.available != null
        APPLY_DATASET -> state.hltbDatasetAvailableVersion != null
        else -> true
    }
}

internal val LocalSettingsControl = compositionLocalOf<SettingsControl?> { null }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.settingsControl(control: SettingsControl): Modifier {
    if (control != LocalSettingsControl.current) return this
    val requester = remember { BringIntoViewRequester() }
    val match = stringResource(R.string.settings_search_match)
    var located by rememberSaveable(control) { mutableStateOf(false) }
    LaunchedEffect(control) {
        if (!located) {
            withFrameNanos { }
            requester.bringIntoView()
            located = true
        }
    }
    return bringIntoViewRequester(requester).border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
        .semantics { stateDescription = match }
}

internal data class SettingsSearchResult(
    val group: SettingsGroup,
    val section: SettingsSection?,
    val label: String,
    val control: SettingsControl? = null,
) {
    val route: String get() = if (control == null) group.target(section) else "${group.route}?setting=${control.name}"
}

/** Index only localized metadata. Runtime state selects eligible entries before text matching. */
internal fun searchSettings(
    resources: Resources,
    query: String,
    state: SettingsUiState,
    upgradeable: Boolean,
    desktopPaired: Boolean = false,
): List<SettingsSearchResult> {
    if (query.isBlank() || state.loading) return emptyList()
    val words = query.trim().split(Regex("\\s+"))
    fun matches(text: String) = words.all { text.contains(it, ignoreCase = true) }
    return buildList {
        for (group in SettingsGroup.entries) {
            val title = resources.getString(group.titleRes)
            val sections = SettingsSection.entries.filter { it.group == group && it.available(state, upgradeable) }
            if (group != SettingsGroup.CLOUD_HISTORY || sections.isNotEmpty()) {
                if (matches(title) && sections.none { resources.getString(it.titleRes).equals(title, true) }) {
                    add(SettingsSearchResult(group, null, title))
                }
            }
            for (section in sections) {
                val label = resources.getString(section.titleRes)
                val controls = SettingsControl.entries.filter { control ->
                    control.section == section && control.available(state, desktopPaired) &&
                        matches("${resources.getString(control.label)} ${control.synonyms?.let { resources.getString(it) }.orEmpty()}")
                }
                if (controls.isNotEmpty()) {
                    for (control in controls) add(SettingsSearchResult(group, section, resources.getString(control.label), control))
                } else if (matches("$label ${resources.getString(section.keywordsRes)}")) {
                    add(SettingsSearchResult(group, section, label))
                }
            }
        }
    }
}

@Composable
internal fun SettingsSearchScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    desktopPaired: Boolean = false,
    onOpen: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val resources = LocalContext.current.resources
    val results = remember(query, state, desktopPaired, LocalConfiguration.current) {
        searchSettings(resources, query, state, !BuildConfig.DEBUG, desktopPaired)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        SettingsHeader(stringResource(R.string.settings_search), onBack)
        OutlinedTextField(query, { query = it }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            label = { Text(stringResource(R.string.settings_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        if (query.isNotBlank() && results.isEmpty()) {
            Text(stringResource(if (state.loading) R.string.settings_summary_loading else R.string.settings_no_results),
                Modifier.padding(16.dp))
        }
        key(query) {
            LazyColumn(state = rememberLazyListState()) {
                items(results, key = { it.route }) { result ->
                    SettingsPreferenceRow(result.label, result.group.icon, { onOpen(result.route) },
                        stringResource(result.group.titleRes).takeUnless { it == result.label })
                }
            }
        }
    }
}

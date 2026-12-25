package com.example.backlogium.ui.settings

import androidx.compose.ui.graphics.vector.ImageVector
import compose.icons.TablerIcons
import compose.icons.tablericons.Bell
import compose.icons.tablericons.Book
import compose.icons.tablericons.BrandSteam
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Cloud
import compose.icons.tablericons.Database
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.History
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Lock
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Tag
import compose.icons.tablericons.Tool
import android.content.res.Resources
import androidx.annotation.AnyRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.backlogium.R
import com.example.backlogium.data.hltb.SteamRoutes
import com.example.backlogium.work.SteamAssetDownloadStatus

/** Stable routes owned by the nested Settings graph. */
object SettingsRoutes {
    const val GRAPH = "settings_graph"
    const val OVERVIEW = "settings"
    const val ACCOUNT_SYNC = "settings/account-sync"
    const val GAMEPLAY = "settings/gameplay"
    const val DATA_PRIVACY = "settings/data-privacy"
    const val ADVANCED = "settings/advanced"

    const val SEARCH = "settings/search"
}

enum class SettingsGroup(
    @StringRes val titleRes: Int,
    val route: String,
    val icon: ImageVector,
    @StringRes val category: Int? = null,
) {
    STEAM_ACCOUNT(R.string.settings_page_steam_account, "settings/steam-account", TablerIcons.BrandSteam),
    LIBRARY(R.string.settings_page_library, "settings/library", TablerIcons.Book, R.string.settings_category_preferences),
    GAME_TAGS(R.string.settings_page_game_tags, "settings/game-tags", TablerIcons.Tag, R.string.settings_category_preferences),
    GAMEPLAY(R.string.settings_page_gameplay, "settings/gameplay", TablerIcons.DeviceGamepad, R.string.settings_category_preferences),
    NOTIFICATIONS(R.string.settings_page_notifications, "settings/notifications", TablerIcons.Bell, R.string.settings_category_preferences),
    SYNCHRONIZATION(R.string.settings_page_synchronization, "settings/synchronization", TablerIcons.Refresh, R.string.settings_category_connectivity),
    DESKTOP(R.string.settings_page_desktop, "settings/desktop", TablerIcons.DeviceDesktop, R.string.settings_category_connectivity),
    STORAGE(R.string.settings_page_storage, "settings/storage", TablerIcons.Database, R.string.settings_category_connectivity),
    COMPLETION_TIMES(R.string.settings_page_completion_times, "settings/completion-times", TablerIcons.Clock, R.string.settings_category_connectivity),
    PRIVACY(R.string.settings_page_privacy, "settings/privacy", TablerIcons.Lock, R.string.settings_category_application),
    ADVANCED(R.string.settings_page_advanced, "settings/advanced", TablerIcons.Tool, R.string.settings_category_application),
    ABOUT(R.string.settings_page_about, "settings/about", TablerIcons.InfoCircle, R.string.settings_category_application),
    CLOUD_CONNECTION(R.string.settings_page_cloud_connection, "settings/cloud-connection", TablerIcons.Cloud),
    CLOUD_HISTORY(R.string.settings_page_cloud_history, "settings/cloud-history", TablerIcons.History),
    STEAM_HISTORY(R.string.settings_page_steam_history, "settings/steam-history", TablerIcons.History),
    BACKUPS(R.string.settings_page_backups, "settings/backups", TablerIcons.Database);

    fun target(section: SettingsSection?): String = if (section?.group == this) "$route?setting=${section.name}" else route
}

enum class SettingsSection(val group: SettingsGroup, @StringRes val titleRes: Int, @StringRes val keywordsRes: Int) {
    ACCOUNT(SettingsGroup.STEAM_ACCOUNT, R.string.settings_steam_account_title, R.string.settings_terms_account),
    SETUP(SettingsGroup.STEAM_ACCOUNT, R.string.settings_run_setup_title, R.string.settings_terms_setup),
    SYNC(SettingsGroup.SYNCHRONIZATION, R.string.settings_section_sync, R.string.settings_terms_sync),
    CLOUD_PRESENCE(SettingsGroup.CLOUD_CONNECTION, R.string.settings_cloud_reader_title, R.string.settings_terms_cloud_presence),
    MATCH_CENTER(SettingsGroup.COMPLETION_TIMES, R.string.settings_match_center_title, R.string.settings_terms_match_center),
    COMPLETION_TIMES(SettingsGroup.COMPLETION_TIMES, R.string.settings_section_completion_times, R.string.settings_terms_completion_times),
    OFFLINE_STEAM_ASSETS(SettingsGroup.STORAGE, R.string.settings_section_offline_assets, R.string.settings_terms_offline_steam_assets),
    VERSION(SettingsGroup.ABOUT, R.string.settings_installed_version, R.string.settings_terms_version),
    UPDATES(SettingsGroup.ABOUT, R.string.settings_section_updates, R.string.settings_terms_updates),
    PROJECT(SettingsGroup.ABOUT, R.string.settings_project_title, R.string.settings_terms_project),
    LIVE_MONITOR(SettingsGroup.GAMEPLAY, R.string.settings_section_live_monitor, R.string.settings_terms_live_monitor),
    STEAM_PROFILE(SettingsGroup.LIBRARY, R.string.settings_steam_profile, R.string.settings_terms_steam_profile),
    FAMILY_SHARING(SettingsGroup.LIBRARY, R.string.settings_section_manual_addition, R.string.settings_terms_family_sharing),
    REMOVED_SHARED_GAMES(SettingsGroup.LIBRARY, R.string.settings_section_removed_shared_games, R.string.settings_terms_removed_shared_games),
    DAILY_QUEST(SettingsGroup.GAMEPLAY, R.string.settings_section_daily_quest, R.string.settings_terms_daily_quest),
    HIDDEN_GAMES(SettingsGroup.LIBRARY, R.string.settings_section_hidden_games, R.string.settings_terms_hidden_games),
    HISTORY(SettingsGroup.STEAM_HISTORY, R.string.settings_history_title, R.string.settings_terms_history),
    DATA_BACKUP(SettingsGroup.BACKUPS, R.string.settings_page_backups, R.string.settings_terms_data_backup),
    DIAGNOSTICS(SettingsGroup.ADVANCED, R.string.settings_diagnostics_title, R.string.settings_terms_diagnostics),
    ADVANCED_RULES(SettingsGroup.ADVANCED, R.string.settings_advanced_title, R.string.settings_terms_advanced_rules),
    STOREFRONT(SettingsGroup.LIBRARY, R.string.settings_wishlist_storefront, R.string.settings_terms_storefront),
    ACHIEVEMENT_WATCH(SettingsGroup.NOTIFICATIONS, R.string.settings_watch, R.string.settings_terms_achievement_watch),
    PROGRESS_ALERTS(SettingsGroup.NOTIFICATIONS, R.string.progress_alerts_title, R.string.settings_terms_progress_alerts),
    DESKTOP(SettingsGroup.DESKTOP, R.string.desktop_title, R.string.settings_terms_desktop),
    CLOUD_HISTORY(SettingsGroup.CLOUD_HISTORY, R.string.settings_cloud_range_title, R.string.settings_terms_cloud_history),
    GAME_TAGS(SettingsGroup.GAME_TAGS, R.string.settings_page_game_tags, R.string.settings_terms_game_tags),
}

enum class SettingsOperation {
    VIEW_VERSION,
    OPEN_STEAM_PROFILE,
    OPEN_PROJECT_REPOSITORY,
    OPEN_PROJECT_MAINTAINER,
    OPEN_PROJECT_ISSUES,
    OPEN_PROJECT_RELEASES,
    OPEN_PROJECT_LICENSE,
    CHANGE_READER_SCHEDULE,
    VIEW_ROUTINE_DETAILS,
    RESUME_STEAM_HISTORY,
    SELECT_STOREFRONT,
    TOGGLE_ACHIEVEMENT_WATCH,
    CHANGE_WATCH_INTERVAL,
    TOGGLE_UNLOCK_ALERTS,
    CHANGE_PROGRESS_ALERT,
    OPEN_APP_NOTIFICATION_SETTINGS,
    OPEN_CHANNEL_SETTINGS,
    DISCOVER_DESKTOP,
    ENTER_DESKTOP_ADDRESS,
    VERIFY_DESKTOP,
    VERIFY_FINGERPRINT,
    SUBMIT_PAIRING_CODE,
    REFRESH_DESKTOP,
    VIEW_DESKTOP_INSTALLATIONS,
    SORT_DESKTOP_INSTALLATIONS,
    UNPAIR_DESKTOP,
    OPEN_MATCH_CENTER,
    REFRESH_RANGE,
    SELECT_START_DATE,
    SELECT_TRANSFER,
    SELECT_CUTOFF,
    REVIEW_RANGE,
    CONFIRM_RANGE,
    CONTINUE_RANGE,
    CHANGE_DATES,
    EDIT_CREDENTIALS,
    OPEN_SETUP,
    SYNC_NOW,
    RECONCILE_NOW,
    CHECK_FOR_UPDATES,
    REVIEW_UPDATE,
    OPEN_UPDATE_BANNER,
    VERIFY_CLOUD_READER,
    READ_CLOUD_PRESENCE,
    REMOVE_CLOUD_READER,
    REFILE_CLOUD_PRESENCE,
    REVERSE_CLOUD_REFILING,
    CHECK_COMPLETION_DATASET,
    APPLY_COMPLETION_DATASET,
    TOGGLE_DAILY_DATASET_CHECK,
    EXPORT_COMPLETION_CONTRIBUTION,
    DOWNLOAD_STEAM_ASSETS,
    CANCEL_STEAM_ASSET_DOWNLOAD,
    TOGGLE_LIVE_MONITOR,
    IMPORT_SHARED_GAME,
    RESTORE_SHARED_GAME,
    OPEN_HIDDEN_GAMES,
    CHANGE_QUEST_RULES,
    IMPORT_STEAM_HISTORY,
    RESET_STEAM_HISTORY,
    TOGGLE_AUTO_SNAPSHOTS,
    EDIT_SNAPSHOT_SETTINGS,
    AUTHORIZE_BACKUP_FOLDER,
    RETRY_BACKUP_MIGRATION,
    SHARE_BACKUP,
    EXPORT_BACKUP,
    IMPORT_BACKUP,
    RESTORE_SNAPSHOT,
    DELETE_SNAPSHOT,
    OPEN_DIAGNOSTICS,
    EDIT_ADVANCED_RULES,
    SAVE_RULES,
    DISCARD_RULES,
    CHOOSE_TAG_SOURCE,
    CONNECT_JEV,
    REPLACE_JEV_KEY,
    RETRY_JEV_LOOKUP,
    ASK_JEV_AGAIN,
    GO_ON_AFTER_RESTORE,
    DISCONNECT_JEV,
    VIEW_JEV_USAGE,
}

enum class SettingsDialog {
    ASSET_DOWNLOAD_MODE,
    CONTRIBUTION_DISCLOSURE,
    HISTORY_IMPORT,
    HISTORY_RESET,
    BACKUP_MESSAGE,
    BACKUP_ACCOUNT_MISMATCH,
    BACKUP_SHARE_DISCLOSURE,
    BACKUP_SCHEDULE_EDIT,
    SNAPSHOT_DELETE,
    RULE_CHANGE_CONFIRMATION,
    DESKTOP_VERIFICATION,
    RANGE_CONFIRMATION,
    STOREFRONT_SELECTION,
    JEV_LOOKUP,
    JEV_ASK_AGAIN,
    JEV_DISCONNECT,
}

enum class SettingsBusyState {
    SYNC,
    RECONCILIATION,
    UPDATE_CHECK,
    CLOUD_READ,
    CLOUD_REFILING,
    COMPLETION_DATASET,
    COMPLETION_CONTRIBUTION,
    STEAM_ASSET_DOWNLOAD,
    MANUAL_SHARED_GAME,
    HISTORY_IMPORT,
    BACKUP,
    RULE_PREVIEW,
    DESKTOP_DISCOVERY,
    DESKTOP_PAIRING,
    TAG_LOOKUP,
    JEV_KEY_CHECK,
}

data class SettingsInventoryEntry(
    val section: SettingsSection,
    val operations: Set<SettingsOperation>,
    val dialogs: Set<SettingsDialog> = emptySet(),
    val busyStates: Set<SettingsBusyState> = emptySet(),
    val testTags: Set<String> = emptySet(),
)

val SETTINGS_INVENTORY: List<SettingsInventoryEntry> = listOf(
    SettingsInventoryEntry(
        SettingsSection.ACCOUNT,
        setOf(SettingsOperation.EDIT_CREDENTIALS),
    ),
    SettingsInventoryEntry(
        SettingsSection.SETUP,
        setOf(SettingsOperation.OPEN_SETUP),
    ),
    SettingsInventoryEntry(
        SettingsSection.SYNC,
        setOf(SettingsOperation.SYNC_NOW, SettingsOperation.RECONCILE_NOW),
        busyStates = setOf(SettingsBusyState.SYNC, SettingsBusyState.RECONCILIATION),
    ),
    SettingsInventoryEntry(
        SettingsSection.CLOUD_PRESENCE,
        setOf(
            SettingsOperation.VERIFY_CLOUD_READER,
            SettingsOperation.READ_CLOUD_PRESENCE,
            SettingsOperation.REMOVE_CLOUD_READER,
            SettingsOperation.CHANGE_READER_SCHEDULE,
            SettingsOperation.VIEW_ROUTINE_DETAILS,
        ),
        busyStates = setOf(SettingsBusyState.CLOUD_READ),
    ),
    SettingsInventoryEntry(
        SettingsSection.COMPLETION_TIMES,
        setOf(
            SettingsOperation.CHECK_COMPLETION_DATASET,
            SettingsOperation.APPLY_COMPLETION_DATASET,
            SettingsOperation.TOGGLE_DAILY_DATASET_CHECK,
            SettingsOperation.EXPORT_COMPLETION_CONTRIBUTION,
        ),
        dialogs = setOf(SettingsDialog.CONTRIBUTION_DISCLOSURE),
        busyStates = setOf(SettingsBusyState.COMPLETION_DATASET, SettingsBusyState.COMPLETION_CONTRIBUTION),
        testTags = setOf("completion_times_section"),
    ),
    SettingsInventoryEntry(
        SettingsSection.OFFLINE_STEAM_ASSETS,
        setOf(SettingsOperation.DOWNLOAD_STEAM_ASSETS, SettingsOperation.CANCEL_STEAM_ASSET_DOWNLOAD),
        dialogs = setOf(SettingsDialog.ASSET_DOWNLOAD_MODE),
        busyStates = setOf(SettingsBusyState.STEAM_ASSET_DOWNLOAD),
        testTags = setOf("offline-steam-assets"),
    ),
    SettingsInventoryEntry(SettingsSection.VERSION, setOf(SettingsOperation.VIEW_VERSION)),
    SettingsInventoryEntry(
        SettingsSection.UPDATES,
        setOf(SettingsOperation.CHECK_FOR_UPDATES, SettingsOperation.REVIEW_UPDATE, SettingsOperation.OPEN_UPDATE_BANNER),
        busyStates = setOf(SettingsBusyState.UPDATE_CHECK),
        testTags = setOf("updates_section", "settings-update-banner"),
    ),
    SettingsInventoryEntry(
        SettingsSection.PROJECT,
        setOf(
            SettingsOperation.OPEN_PROJECT_REPOSITORY,
            SettingsOperation.OPEN_PROJECT_MAINTAINER,
            SettingsOperation.OPEN_PROJECT_ISSUES,
            SettingsOperation.OPEN_PROJECT_RELEASES,
            SettingsOperation.OPEN_PROJECT_LICENSE,
        ),
    ),
    SettingsInventoryEntry(
        SettingsSection.LIVE_MONITOR,
        setOf(SettingsOperation.TOGGLE_LIVE_MONITOR),
    ),
    SettingsInventoryEntry(SettingsSection.STEAM_PROFILE, setOf(SettingsOperation.OPEN_STEAM_PROFILE)),
    SettingsInventoryEntry(
        SettingsSection.FAMILY_SHARING,
        setOf(SettingsOperation.IMPORT_SHARED_GAME),
        busyStates = setOf(SettingsBusyState.MANUAL_SHARED_GAME),
        testTags = setOf(
            "settings-manual-shared-game-input",
            "settings-manual-shared-game-import",
            "settings-manual-shared-game-feedback",
        ),
    ),
    SettingsInventoryEntry(
        SettingsSection.REMOVED_SHARED_GAMES,
        setOf(SettingsOperation.RESTORE_SHARED_GAME),
    ),
    SettingsInventoryEntry(
        SettingsSection.DAILY_QUEST,
        setOf(SettingsOperation.CHANGE_QUEST_RULES),
    ),
    SettingsInventoryEntry(
        SettingsSection.HIDDEN_GAMES,
        setOf(SettingsOperation.OPEN_HIDDEN_GAMES),
    ),
    SettingsInventoryEntry(
        SettingsSection.HISTORY,
        setOf(SettingsOperation.IMPORT_STEAM_HISTORY, SettingsOperation.RESET_STEAM_HISTORY, SettingsOperation.RESUME_STEAM_HISTORY),
        dialogs = setOf(SettingsDialog.HISTORY_IMPORT, SettingsDialog.HISTORY_RESET),
        busyStates = setOf(SettingsBusyState.HISTORY_IMPORT),
    ),
    SettingsInventoryEntry(
        SettingsSection.DATA_BACKUP,
        setOf(
            SettingsOperation.TOGGLE_AUTO_SNAPSHOTS,
            SettingsOperation.EDIT_SNAPSHOT_SETTINGS,
            SettingsOperation.AUTHORIZE_BACKUP_FOLDER,
            SettingsOperation.RETRY_BACKUP_MIGRATION,
            SettingsOperation.SHARE_BACKUP,
            SettingsOperation.EXPORT_BACKUP,
            SettingsOperation.IMPORT_BACKUP,
            SettingsOperation.RESTORE_SNAPSHOT,
            SettingsOperation.DELETE_SNAPSHOT,
        ),
        dialogs = setOf(
            SettingsDialog.BACKUP_MESSAGE,
            SettingsDialog.BACKUP_ACCOUNT_MISMATCH,
            SettingsDialog.BACKUP_SHARE_DISCLOSURE,
            SettingsDialog.BACKUP_SCHEDULE_EDIT,
            SettingsDialog.SNAPSHOT_DELETE,
        ),
        busyStates = setOf(SettingsBusyState.BACKUP),
    ),
    SettingsInventoryEntry(
        SettingsSection.DIAGNOSTICS,
        setOf(SettingsOperation.OPEN_DIAGNOSTICS),
    ),
    SettingsInventoryEntry(
        SettingsSection.ADVANCED_RULES,
        setOf(SettingsOperation.EDIT_ADVANCED_RULES, SettingsOperation.SAVE_RULES, SettingsOperation.DISCARD_RULES),
        dialogs = setOf(SettingsDialog.RULE_CHANGE_CONFIRMATION),
        busyStates = setOf(SettingsBusyState.RULE_PREVIEW),
        testTags = setOf("settings-advanced-toggle"),
    ),
    SettingsInventoryEntry(
        SettingsSection.STOREFRONT,
        setOf(
            SettingsOperation.SELECT_STOREFRONT,
        ),
        dialogs = setOf(SettingsDialog.STOREFRONT_SELECTION),
    ),
    SettingsInventoryEntry(
        SettingsSection.ACHIEVEMENT_WATCH,
        setOf(
            SettingsOperation.TOGGLE_ACHIEVEMENT_WATCH,
            SettingsOperation.CHANGE_WATCH_INTERVAL,
            SettingsOperation.TOGGLE_UNLOCK_ALERTS,
        ),
    ),
    SettingsInventoryEntry(
        SettingsSection.PROGRESS_ALERTS,
        setOf(
            SettingsOperation.CHANGE_PROGRESS_ALERT,
            SettingsOperation.OPEN_APP_NOTIFICATION_SETTINGS,
            SettingsOperation.OPEN_CHANNEL_SETTINGS,
        ),
    ),
    SettingsInventoryEntry(
        SettingsSection.DESKTOP,
        setOf(
            SettingsOperation.DISCOVER_DESKTOP,
            SettingsOperation.ENTER_DESKTOP_ADDRESS,
            SettingsOperation.VERIFY_DESKTOP,
            SettingsOperation.VERIFY_FINGERPRINT,
            SettingsOperation.SUBMIT_PAIRING_CODE,
            SettingsOperation.REFRESH_DESKTOP,
            SettingsOperation.VIEW_DESKTOP_INSTALLATIONS,
            SettingsOperation.SORT_DESKTOP_INSTALLATIONS,
            SettingsOperation.UNPAIR_DESKTOP,
        ),
        dialogs = setOf(SettingsDialog.DESKTOP_VERIFICATION),
        busyStates = setOf(SettingsBusyState.DESKTOP_DISCOVERY, SettingsBusyState.DESKTOP_PAIRING),
    ),
    SettingsInventoryEntry(
        SettingsSection.MATCH_CENTER,
        setOf(
            SettingsOperation.OPEN_MATCH_CENTER,
        ),
    ),
    SettingsInventoryEntry(
        SettingsSection.CLOUD_HISTORY,
        setOf(
            SettingsOperation.REFRESH_RANGE,
            SettingsOperation.SELECT_START_DATE,
            SettingsOperation.SELECT_TRANSFER,
            SettingsOperation.SELECT_CUTOFF,
            SettingsOperation.REVIEW_RANGE,
            SettingsOperation.CONFIRM_RANGE,
            SettingsOperation.CONTINUE_RANGE,
            SettingsOperation.CHANGE_DATES,
            SettingsOperation.REFILE_CLOUD_PRESENCE,
            SettingsOperation.REVERSE_CLOUD_REFILING,
        ),
        dialogs = setOf(SettingsDialog.RANGE_CONFIRMATION),
        busyStates = setOf(SettingsBusyState.CLOUD_REFILING),
    ),
    SettingsInventoryEntry(
        SettingsSection.GAME_TAGS,
        setOf(
            SettingsOperation.CHOOSE_TAG_SOURCE,
            SettingsOperation.CONNECT_JEV,
            SettingsOperation.REPLACE_JEV_KEY,
            SettingsOperation.RETRY_JEV_LOOKUP,
            SettingsOperation.ASK_JEV_AGAIN,
            SettingsOperation.GO_ON_AFTER_RESTORE,
            SettingsOperation.DISCONNECT_JEV,
            SettingsOperation.VIEW_JEV_USAGE,
        ),
        dialogs = setOf(SettingsDialog.JEV_LOOKUP, SettingsDialog.JEV_ASK_AGAIN, SettingsDialog.JEV_DISCONNECT),
        busyStates = setOf(SettingsBusyState.TAG_LOOKUP, SettingsBusyState.JEV_KEY_CHECK),
        testTags = setOf("game-tags-status", "jev-connection", "jev-usage"),
    ),
)

fun settingsInventoryIssues(): List<String> = buildList {
    val sections = SETTINGS_INVENTORY.map { it.section }
    if (sections.size != SettingsSection.entries.size) add("section count does not cover every Settings section")
    if (sections.toSet().size != sections.size) add("a Settings section is assigned more than once")
    if (sections.toSet() != SettingsSection.entries.toSet()) add("a Settings section is unmapped")

    val operations = SETTINGS_INVENTORY.flatMap { it.operations }
    if (operations.toSet().size != operations.size) add("a Settings operation is assigned more than once")
    if (operations.toSet() != SettingsOperation.entries.toSet()) add("a Settings operation is unmapped")

    val dialogs = SETTINGS_INVENTORY.flatMap { it.dialogs }
    if (dialogs.toSet().size != dialogs.size) add("a Settings dialog is assigned more than once")
    if (dialogs.toSet() != SettingsDialog.entries.toSet()) add("a Settings dialog is unmapped")

    val busyStates = SETTINGS_INVENTORY.flatMap { it.busyStates }
    if (busyStates.toSet().size != busyStates.size) add("a Settings busy state is assigned more than once")
    if (busyStates.toSet() != SettingsBusyState.entries.toSet()) add("a Settings busy state is unmapped")
}


data class SettingsText(
    @param:AnyRes
    val resId: Int,
    val args: List<Any?> = emptyList(),
    val quantity: Int? = null,
) {
    @Suppress("ResourceType")
    fun resolve(resources: Resources): String {
        val resolvedArgs = args.map { it.resolveSettingsTextArgument(resources) }.toTypedArray()
        return quantity?.let { resources.getQuantityString(resId, it, *resolvedArgs) }
            ?: resources.getString(resId, *resolvedArgs)
    }
}

data class SettingsTextList(
    val items: List<SettingsText>,
    @param:StringRes val separatorResId: Int,
) {
    fun resolve(resources: Resources): String =
        items.joinToString(resources.getString(separatorResId)) { it.resolve(resources) }
}

private fun Any?.resolveSettingsTextArgument(resources: Resources): Any? = when (this) {
    is SettingsText -> resolve(resources)
    is SettingsTextList -> resolve(resources)
    else -> this
}

@Composable
internal fun SettingsText.resolveText(): String = resolve(LocalContext.current.resources)

internal fun historyImportResetEnabled(
    imported: Boolean,
    importing: Boolean,
    cloudTransferApplied: Boolean,
): Boolean = imported && !importing && !cloudTransferApplied


/** Summaries contain public resource text only. A healthy destination needs no subtitle. */
internal fun SettingsGroup.status(state: SettingsUiState, upgradeable: Boolean): SettingsText? {
    if (state.loading) return null
    val error = SettingsResultSeverity.ERROR
    val status = when (this) {
        SettingsGroup.STEAM_ACCOUNT if !state.configured -> R.string.settings_summary_account_connect
        SettingsGroup.LIBRARY if state.manualSharedGameFeedback?.tone == ManualImportFeedbackTone.ERROR ||
            SharedRestoreStatus.FAILED in state.sharedRestoreStatus.values -> R.string.settings_summary_gameplay_attention
        SettingsGroup.LIBRARY if state.manualSharedGameBusy -> R.string.settings_summary_gameplay_checking
        SettingsGroup.LIBRARY if state.nonGameCandidateCount > 0 -> return SettingsText(
            R.plurals.settings_summary_gameplay_candidates, listOf(state.nonGameCandidateCount), state.nonGameCandidateCount)
        SettingsGroup.SYNCHRONIZATION if state.lastSyncError != null -> R.string.settings_summary_account_sync_failed
        SettingsGroup.SYNCHRONIZATION if state.cloudHealthy == false || state.cloudReaderStatus?.result?.severity == error ||
            state.cloudPresenceRefilingMessageSeverity == error || state.historyError -> R.string.settings_review_sync
        SettingsGroup.SYNCHRONIZATION if state.isSyncing || state.isReconciling || state.isImportingHistory ||
            state.cloudBusy || state.cloudPresenceRefilingBusy -> R.string.settings_summary_account_syncing
        SettingsGroup.STORAGE if state.steamAssetStatus == SteamAssetDownloadStatus.FAILED -> R.string.settings_review_assets
        SettingsGroup.STORAGE if state.backupBusy || state.steamAssetStatus in setOf(
            SteamAssetDownloadStatus.QUEUED, SteamAssetDownloadStatus.PREPARING, SteamAssetDownloadStatus.RUNNING,
        ) -> R.string.settings_storage_busy
        SettingsGroup.COMPLETION_TIMES if state.hltbDatasetCheckSeverity == error ||
            state.hltbDatasetApplySeverity == error || state.hltbContributionSeverity == error ->
            R.string.settings_review_completion
        SettingsGroup.COMPLETION_TIMES if state.hltbDatasetCheckInProgress ||
            state.hltbDatasetApplyInProgress || state.hltbContributionBusy -> R.string.settings_completion_busy
        SettingsGroup.ADVANCED if state.hasInvalidField -> R.string.settings_summary_advanced_invalid
        SettingsGroup.ADVANCED if state.previewing -> R.string.settings_summary_advanced_working
        SettingsGroup.ADVANCED if state.dirty || state.confirmation != null -> R.string.settings_summary_advanced_review
        SettingsGroup.ABOUT if upgradeable && state.updateCheckSeverity == error -> R.string.settings_summary_account_update_check_failed
        SettingsGroup.ABOUT if upgradeable && state.updateCheckInProgress -> R.string.settings_update_checking
        SettingsGroup.ABOUT if upgradeable && state.appUpdateState.available != null -> R.string.settings_summary_account_update_ready
        else -> return null
    }
    return SettingsText(status)
}

internal val SettingsUiState.steamProfileUrl: String?
    get() = if (configured) SteamRoutes.profileUrl(steamId) else null

internal fun SettingsSection.available(state: SettingsUiState, upgradeable: Boolean): Boolean = when (this) {
    SettingsSection.STEAM_PROFILE -> state.steamProfileUrl != null
    SettingsSection.STOREFRONT -> state.configured
    SettingsSection.REMOVED_SHARED_GAMES -> state.removedSharedGames.isNotEmpty()
    SettingsSection.UPDATES -> upgradeable
    SettingsSection.CLOUD_HISTORY -> state.cloudEndpoint.isNotBlank() || state.cloudPresenceRefilingApplied
    else -> true
}

package com.example.backlogium.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.backlogium.R
import com.example.backlogium.data.backup.backupFileName
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.Download
import compose.icons.tablericons.Folder
import compose.icons.tablericons.History
import compose.icons.tablericons.Share
import compose.icons.tablericons.Trash
import compose.icons.tablericons.Upload

@Composable
internal fun BackupSettingsContent(state: SettingsUiState, actions: SettingsActions) {
    var deleteTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var shareTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var scheduleField by rememberSaveable { mutableStateOf<SettingsControl?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = actions.onRefreshBackups)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BackupFolderControls(state, actions)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = actions.onImportBackup,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).settingsControl(SettingsControl.IMPORT_BACKUP),
                enabled = !state.backupBusy,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(TablerIcons.Download, null, Modifier.size(16.dp))
                Text(stringResource(R.string.settings_import_backup), Modifier.padding(start = 4.dp))
            }
            OutlinedButton(
                onClick = actions.onExportBackup,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).settingsControl(SettingsControl.EXPORT_BACKUP),
                enabled = !state.backupBusy,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Icon(TablerIcons.Upload, null, Modifier.size(16.dp))
                Text(stringResource(R.string.settings_export_backup), Modifier.padding(start = 4.dp))
            }
        }
        if (state.backupBusy) {
            val progress = stringResource(R.string.settings_storage_busy)
            LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = progress })
        }
        BackupScheduleCard(state, actions.onAutoSnapshotEnabledChanged) { scheduleField = it }
        SavedBackups(
            entries = state.backups.entries,
            actionsEnabled = !state.backupBusy,
            onShare = { shareTarget = it },
            onRestore = actions.onRestoreSnapshot,
            onDelete = { deleteTarget = it },
        )
    }

    scheduleField?.let { field ->
        val retention = field == SettingsControl.RETENTION
        BackupScheduleDialog(
            label = field.label,
            inputLabel = if (retention) field.label else R.string.settings_backup_hours_label,
            value = if (retention) state.snapshotRetentionCount else state.snapshotIntervalHours,
            onDismiss = { scheduleField = null },
            onSave = { value ->
                scheduleField = null
                if (retention) actions.onSnapshotRetentionCountChanged(value)
                else actions.onSnapshotIntervalHoursChanged(value)
            },
        )
    }

    shareTarget?.let { backup ->
        AlertDialog(
            onDismissRequest = { shareTarget = null },
            title = { Text(stringResource(R.string.settings_backup_share)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(backupFileName(backup.writtenAtMillis), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.settings_backup_share_disclosure))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    shareTarget = null
                    actions.onShareBackup(backup)
                }) {
                    Text(stringResource(R.string.settings_backup_share))
                }
            },
            dismissButton = {
                TextButton(onClick = { shareTarget = null }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }

    deleteTarget?.let { backup ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.settings_delete_snapshot_title)) },
            text = {
                Text(stringResource(R.string.settings_delete_snapshot_message, UiFormat.dateTime(backup.writtenAtMillis)))
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    actions.onDeleteSnapshot(backup)
                }) {
                    Text(stringResource(R.string.settings_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

@Composable
private fun BackupFolderControls(state: SettingsUiState, actions: SettingsActions) {
    val status = state.backups
    val access = status.folder.access
    val colors = MaterialTheme.colorScheme
    val pickerLabel = when (access) {
        BackupFolderAccess.NotConfigured -> R.string.settings_backup_choose_folder
        BackupFolderAccess.Ready, BackupFolderAccess.Unsupported -> R.string.settings_backup_change_folder
        else -> R.string.settings_backup_reconnect_folder
    }
    val folderMessage = when (access) {
        BackupFolderAccess.NotConfigured ->
            if (state.autoSnapshotEnabled) R.string.settings_backup_paused else R.string.settings_backup_choose_prompt
        BackupFolderAccess.Ready -> null
        else -> backupFolderError(access)
    }
    val attemptMessage = when (status.attempt) {
        BackupAttempt.Interrupted -> R.string.settings_backup_interrupted
        BackupAttempt.OutOfSpace -> R.string.settings_backup_out_of_space
        BackupAttempt.InvalidBackup -> R.string.settings_backup_invalid_export
        BackupAttempt.StorageFailure -> R.string.settings_backup_storage_failure
        BackupAttempt.RetentionIncomplete -> R.string.settings_backup_retention_incomplete
        BackupAttempt.Saved, null -> null
    }
    val migrationMessage = when (status.migration) {
        BackupMigration.Idle -> null
        BackupMigration.Pending -> R.string.settings_backup_migration_pending
        BackupMigration.Copying -> R.string.settings_backup_migrating
        BackupMigration.NeedsAttention -> R.string.settings_backup_migration_failed
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = colors.onTertiaryContainer.copy(alpha = 0.12f),
                    contentColor = colors.onTertiaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(TablerIcons.Folder, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_backup_folder),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        status.folder.name ?: stringResource(R.string.settings_backup_no_folder),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                    )
                }
            }
            Column(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                status.lastVerifiedAt?.let {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(TablerIcons.CircleCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            stringResource(R.string.settings_backup_last_verified, UiFormat.dateTime(it)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (status.entries.firstOrNull()?.leavesOutJev == true) {
                    Text(
                        stringResource(R.string.settings_backup_without_jev),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state.autoSnapshotEnabled && access != BackupFolderAccess.Ready && access != BackupFolderAccess.NotConfigured) {
                    Text(stringResource(R.string.settings_backup_paused_access), style = MaterialTheme.typography.titleSmall)
                }
                folderMessage?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                attemptMessage?.let {
                    Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
                migrationMessage?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                if (status.migration == BackupMigration.Copying) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            val pickerModifier = Modifier.settingsControl(SettingsControl.BACKUP_FOLDER)
            if (access == BackupFolderAccess.Ready) {
                OutlinedButton(
                    onClick = actions.onChooseBackupFolder,
                    modifier = pickerModifier,
                    enabled = !state.backupBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onTertiaryContainer),
                    border = BorderStroke(1.dp, colors.onTertiaryContainer.copy(alpha = 0.4f)),
                ) {
                    Text(stringResource(pickerLabel))
                }
            } else {
                Button(onClick = actions.onChooseBackupFolder, modifier = pickerModifier, enabled = !state.backupBusy) {
                    Text(stringResource(pickerLabel))
                }
            }
            if (SettingsControl.BACKUP_MIGRATION.available(state)) {
                TextButton(
                    onClick = actions.onRetryBackupMigration,
                    modifier = Modifier.settingsControl(SettingsControl.BACKUP_MIGRATION),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer),
                ) {
                    Text(stringResource(R.string.settings_backup_retry_migration))
                }
            }
        }
    }
}

@StringRes
internal fun backupFolderError(access: BackupFolderAccess): Int = when (access) {
    BackupFolderAccess.PermissionLost -> R.string.settings_backup_folder_permission
    BackupFolderAccess.Missing -> R.string.settings_backup_folder_missing
    BackupFolderAccess.Unsupported -> R.string.settings_backup_folder_unsupported
    else -> R.string.settings_backup_folder_unavailable
}

@Composable
private fun BackupScheduleCard(state: SettingsUiState, onToggle: (Boolean) -> Unit, onEdit: (SettingsControl) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 10.dp)) {
                SettingsSwitch(
                    stringResource(R.string.settings_backup_automatic_title),
                    state.autoSnapshotEnabled,
                    Modifier.settingsControl(SettingsControl.AUTO_SNAPSHOT),
                    onToggle,
                )
                Text(
                    stringResource(R.string.settings_backup_sync_trigger),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            val interval = pluralStringResource(
                R.plurals.settings_backup_hours, state.snapshotIntervalHours, state.snapshotIntervalHours,
            )
            for ((field, value) in listOf(
                SettingsControl.INTERVAL to interval,
                SettingsControl.RETENTION to state.snapshotRetentionCount.toString(),
            )) {
                ListItem(
                    headlineContent = { Text(stringResource(field.label)) },
                    trailingContent = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            Icon(TablerIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.settingsControl(field).clickable(role = Role.Button) { onEdit(field) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun SavedBackups(
    entries: List<BackupEntry>,
    actionsEnabled: Boolean,
    onShare: (BackupEntry) -> Unit,
    onRestore: (BackupEntry) -> Unit,
    onDelete: (BackupEntry) -> Unit,
) {
    val latest = entries.firstOrNull()
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.settings_backup_snapshots),
                Modifier.weight(1f).settingsControl(SettingsControl.SNAPSHOTS).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (latest != null) {
                val description = stringResource(R.string.settings_backup_share_latest)
                TextButton(
                    onClick = { onShare(latest) },
                    modifier = Modifier.settingsControl(SettingsControl.SHARE_BACKUP)
                        .semantics { contentDescription = description },
                    enabled = actionsEnabled,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(TablerIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.settings_backup_share_latest_action), Modifier.padding(start = 6.dp))
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column {
                if (latest == null) {
                    Text(
                        stringResource(R.string.settings_backup_empty),
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                entries.forEachIndexed { index, backup ->
                    key(backup.id) {
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SavedBackupRow(backup, actionsEnabled, { onShare(backup) }, { onRestore(backup) }, { onDelete(backup) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedBackupRow(
    backup: BackupEntry,
    enabled: Boolean,
    onShare: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val date = UiFormat.dateTime(backup.writtenAtMillis)
    val location = stringResource(if (backup.isPrivate) R.string.settings_backup_private else R.string.settings_backup_shared)
    var menuExpanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = {
            Text(UiFormat.date(backup.writtenAtMillis), style = MaterialTheme.typography.titleSmall)
        },
        supportingContent = {
            Text(
                stringResource(R.string.settings_backup_row_details, UiFormat.timeOfDay(backup.writtenAtMillis), location),
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onShare, enabled = enabled) {
                    Icon(TablerIcons.Share, stringResource(R.string.settings_backup_share_row, date))
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, enabled = enabled) {
                        Icon(TablerIcons.DotsVertical, stringResource(R.string.settings_backup_actions, date))
                    }
                    DropdownMenu(expanded = menuExpanded && enabled, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_restore)) },
                            leadingIcon = { Icon(TablerIcons.History, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRestore()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(TablerIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun BackupScheduleDialog(
    @StringRes label: Int,
    @StringRes inputLabel: Int,
    value: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var draft by rememberSaveable(label) { mutableStateOf(value.toString()) }
    val number = draft.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(label)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(inputLabel)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { number?.let(onSave) }, enabled = number != null) {
                Text(stringResource(R.string.settings_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

/**
 * Cross-account warning shown before an import/restore proceeds when the backup's recorded
 * SteamID64 differs from the signed-in account (warn, don't block — the SteamID is public and
 * carries no credential).
 */
@Composable
internal fun MismatchImportDialog(
    currentSteamId: String,
    backupSteamId: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_different_account_title)) },
        text = {
            Text(
                stringResource(
                    R.string.settings_different_account_message,
                    backupSteamId,
                    currentSteamId,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.settings_import_anyway)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

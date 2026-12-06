package com.example.backlogium.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.backlogium.R
import com.example.backlogium.domain.BackupAttempt
import com.example.backlogium.domain.BackupEntry
import com.example.backlogium.domain.BackupFolderAccess
import com.example.backlogium.domain.BackupMigration
import com.example.backlogium.ui.util.UiFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DataBackupCard(state: SettingsUiState, actions: SettingsActions) {
    var deleteTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var shareTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var scheduleField by rememberSaveable { mutableStateOf<SettingsControl?>(null) }
    val latest = state.backups.entries.firstOrNull()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = actions.onRefreshBackups)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .settingsControl(SettingsControl.AUTO_SNAPSHOT)
                    .toggleable(state.autoSnapshotEnabled, role = Role.Switch, onValueChange = actions.onAutoSnapshotEnabledChanged),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.settings_backup_automatic_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(checked = state.autoSnapshotEnabled, onCheckedChange = null)
            }

            BackupFolderControls(state, actions)

            Column {
                for ((field, value) in listOf(
                    SettingsControl.RETENTION to state.snapshotRetentionCount,
                    SettingsControl.INTERVAL to state.snapshotIntervalHours,
                )) {
                    TextButton(
                        onClick = { scheduleField = field },
                        modifier = Modifier.fillMaxWidth().settingsControl(field),
                    ) {
                        Text(stringResource(field.label), Modifier.weight(1f))
                        Text(value.toString())
                    }
                }
            }

            HorizontalDivider()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = actions.onExportBackup,
                    modifier = Modifier.settingsControl(SettingsControl.EXPORT_BACKUP),
                    enabled = !state.backupBusy,
                ) {
                    Text(stringResource(R.string.settings_export_backup))
                }
                OutlinedButton(
                    onClick = actions.onImportBackup,
                    modifier = Modifier.settingsControl(SettingsControl.IMPORT_BACKUP),
                    enabled = !state.backupBusy,
                ) {
                    Text(stringResource(R.string.settings_import_backup))
                }
            }
            if (state.backupBusy) {
                val progress = stringResource(R.string.settings_storage_busy)
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp).semantics { contentDescription = progress },
                    strokeWidth = 2.dp,
                )
            }

            HorizontalDivider()
            if (latest == null) {
                BackupStatusText(stringResource(R.string.settings_backup_empty))
            } else {
                val shareLatest = stringResource(R.string.settings_backup_share_latest)
                Text(
                    stringResource(R.string.settings_backup_snapshots),
                    Modifier.settingsControl(SettingsControl.SNAPSHOTS),
                    style = MaterialTheme.typography.titleSmall,
                )
                OutlinedButton(
                    onClick = { shareTarget = latest },
                    modifier = Modifier.settingsControl(SettingsControl.SHARE_BACKUP)
                        .semantics { contentDescription = shareLatest },
                    enabled = !state.backupBusy,
                ) {
                    Text(stringResource(R.string.settings_backup_share))
                }
                for (backup in state.backups.entries) {
                    val date = UiFormat.dateTime(backup.writtenAtMillis)
                    Column {
                        Text(date, style = MaterialTheme.typography.bodyMedium)
                        BackupStatusText(stringResource(
                            if (backup.isPrivate) R.string.settings_backup_private else R.string.settings_backup_shared,
                        ))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BackupRowAction(R.string.settings_backup_share, R.string.settings_backup_share_row, date, !state.backupBusy) {
                                shareTarget = backup
                            }
                            BackupRowAction(R.string.settings_restore, R.string.settings_backup_restore_row, date, !state.backupBusy) {
                                actions.onRestoreSnapshot(backup)
                            }
                            BackupRowAction(R.string.settings_delete, R.string.settings_backup_delete_row, date, !state.backupBusy) {
                                deleteTarget = backup
                            }
                        }
                    }
                }
            }
        }
    }

    scheduleField?.let { field ->
        val retention = field == SettingsControl.RETENTION
        BackupScheduleDialog(
            label = field.label,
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
                    Text(backup.fileName)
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
    val pickerLabel = when (access) {
        BackupFolderAccess.NotConfigured -> R.string.settings_backup_choose_folder
        BackupFolderAccess.Ready, BackupFolderAccess.Unsupported -> R.string.settings_backup_change_folder
        else -> R.string.settings_backup_reconnect_folder
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_backup_folder), style = MaterialTheme.typography.titleSmall)
        status.folder.name?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        OutlinedButton(
            onClick = actions.onChooseBackupFolder,
            modifier = Modifier.settingsControl(SettingsControl.BACKUP_FOLDER),
            enabled = !state.backupBusy,
        ) {
            Text(stringResource(pickerLabel))
        }
        val folderMessage = when (access) {
            BackupFolderAccess.NotConfigured ->
                if (state.autoSnapshotEnabled) R.string.settings_backup_paused else R.string.settings_backup_choose_prompt
            BackupFolderAccess.Ready -> null
            else -> backupFolderError(access)
        }
        Column(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (state.autoSnapshotEnabled && access != BackupFolderAccess.Ready && access != BackupFolderAccess.NotConfigured) {
                BackupStatusText(stringResource(R.string.settings_backup_paused_access))
            }
            folderMessage?.let { BackupStatusText(stringResource(it)) }
            status.lastVerifiedAt?.let {
                BackupStatusText(stringResource(R.string.settings_backup_last_verified, UiFormat.dateTime(it)))
            }
            val attemptMessage = when (status.attempt) {
                BackupAttempt.Interrupted -> R.string.settings_backup_interrupted
                BackupAttempt.OutOfSpace -> R.string.settings_backup_out_of_space
                BackupAttempt.InvalidBackup -> R.string.settings_backup_invalid_export
                BackupAttempt.StorageFailure -> R.string.settings_backup_storage_failure
                BackupAttempt.RetentionIncomplete -> R.string.settings_backup_retention_incomplete
                BackupAttempt.Saved, null -> null
            }
            attemptMessage?.let { BackupStatusText(stringResource(it), isError = true) }
            val migrationMessage = when (status.migration) {
                BackupMigration.Idle -> null
                BackupMigration.Pending -> if (access == BackupFolderAccess.Ready) null else R.string.settings_backup_migration_pending
                BackupMigration.Copying -> R.string.settings_backup_migrating
                BackupMigration.NeedsAttention -> R.string.settings_backup_migration_failed
            }
            migrationMessage?.let { BackupStatusText(stringResource(it)) }
        }
        if (SettingsControl.BACKUP_MIGRATION.available(state)) {
            TextButton(
                onClick = actions.onRetryBackupMigration,
                modifier = Modifier.settingsControl(SettingsControl.BACKUP_MIGRATION),
            ) {
                Text(stringResource(R.string.settings_backup_retry_migration))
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
private fun BackupStatusText(text: String, isError: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BackupRowAction(
    @StringRes label: Int,
    @StringRes accessibleLabel: Int,
    date: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(accessibleLabel, date)
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Text(stringResource(label))
    }
}

@Composable
private fun BackupScheduleDialog(@StringRes label: Int, value: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var draft by rememberSaveable(label) { mutableStateOf(value.toString()) }
    val number = draft.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(label)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(stringResource(label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { number?.let(onSave) }, enabled = number != null) {
                Text(stringResource(R.string.settings_ok))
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

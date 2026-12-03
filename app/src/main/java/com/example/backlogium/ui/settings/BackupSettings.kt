package com.example.backlogium.ui.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.backup.SnapshotMeta
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Download
import compose.icons.tablericons.Upload

/**
 * The "Data & Backup" section (add-backup-restore): automatic-snapshot configuration, the
 * current snapshot list with per-entry restore, and the manual export/import actions — always
 * enabled regardless of the auto-snapshot toggle.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun DataBackupCard(state: SettingsUiState, actions: SettingsActions) {
    var deleteTarget by remember { mutableStateOf<SnapshotMeta?>(null) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).settingsControl(SettingsControl.AUTO_SNAPSHOT)
                    .toggleable(state.autoSnapshotEnabled, role = Role.Switch, onValueChange = actions.onAutoSnapshotEnabledChanged),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_backup_automatic_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(
                            R.string.settings_backup_schedule,
                            state.snapshotIntervalHours,
                            state.snapshotRetentionCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.autoSnapshotEnabled,
                    onCheckedChange = null,
                )
            }

            OutlinedTextField(
                value = state.snapshotRetentionCount.toString(),
                onValueChange = { text ->
                    text.trim().toIntOrNull()?.takeIf { it > 0 }
                        ?.let(actions.onSnapshotRetentionCountChanged)
                },
                label = { Text(stringResource(R.string.settings_backup_keep)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().settingsControl(SettingsControl.RETENTION),
            )
            OutlinedTextField(
                value = state.snapshotIntervalHours.toString(),
                onValueChange = { text ->
                    text.trim().toIntOrNull()?.takeIf { it > 0 }
                        ?.let(actions.onSnapshotIntervalHoursChanged)
                },
                label = { Text(stringResource(R.string.settings_backup_interval)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().settingsControl(SettingsControl.INTERVAL),
            )

            if (state.snapshots.isNotEmpty()) {
                HorizontalDivider()
                Text(stringResource(R.string.settings_backup_snapshots), Modifier.settingsControl(SettingsControl.SNAPSHOTS), style = MaterialTheme.typography.bodyMedium)
                state.snapshots.forEach { snapshot ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = UiFormat.dateTime(snapshot.writtenAtMillis),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { actions.onRestoreSnapshot(snapshot) },
                                enabled = !state.backupBusy,
                            ) {
                                Text(stringResource(R.string.settings_restore))
                            }
                            TextButton(
                                onClick = { deleteTarget = snapshot },
                                enabled = !state.backupBusy,
                            ) {
                                Text(stringResource(R.string.settings_delete))
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = actions.onExportBackup,
                    modifier = Modifier.settingsControl(SettingsControl.EXPORT_BACKUP),
                    enabled = !state.backupBusy,
                ) {
                    Icon(
                        imageVector = TablerIcons.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_export_backup))
                }
                OutlinedButton(
                    onClick = actions.onImportBackup,
                    modifier = Modifier.settingsControl(SettingsControl.IMPORT_BACKUP),
                    enabled = !state.backupBusy,
                ) {
                    Icon(
                        imageVector = TablerIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_import_backup))
                }
            }
            if (state.backupBusy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
    }

    deleteTarget?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.settings_delete_snapshot_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_delete_snapshot_message,
                        UiFormat.dateTime(snapshot.writtenAtMillis),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        actions.onDeleteSnapshot(snapshot)
                    },
                ) {
                    Text(stringResource(R.string.settings_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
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

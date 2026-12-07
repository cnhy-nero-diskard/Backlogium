package com.example.backlogium.ui.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.BuildConfig
import com.example.backlogium.R
import com.example.backlogium.data.updates.ReleaseChange
import com.example.backlogium.data.updates.ReleaseHistoryEntry
import com.example.backlogium.data.updates.releaseNoteSections
import com.example.backlogium.data.updates.validatedFullChangelogUrl

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppUpdateSheet(
    state: AppUpdateUiState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetryHistory: () -> Unit = {},
) {
    val update = state.previewUpdate ?: return
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.settings_update_banner),
                modifier = Modifier.testTag("app-update-product-heading").semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                "${BuildConfig.VERSION_NAME} → ${update.versionName}",
                modifier = Modifier.testTag("app-update-version-transition"),
                style = MaterialTheme.typography.titleMedium,
            )
            Column(
                modifier = Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .testTag("app-update-sheet-content"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.loadingHistory) {
                    Text(stringResource(R.string.app_update_history_loading))
                } else if (!update.historyComplete) {
                    Text(stringResource(R.string.app_update_history_incomplete))
                }
                for (entry in update.releaseHistory) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                entry.tag,
                                modifier = Modifier.semantics { heading() },
                                style = if (entry.tag == update.tag) MaterialTheme.typography.titleLarge
                                    else MaterialTheme.typography.titleMedium,
                            )
                            ReleaseChangeLabel(entry.change)
                        }
                        ReleaseNotesContent(entry, uriHandler)
                    }
                }
                if (!state.loadingHistory && (!update.historyComplete || update.releaseHistory.any { it.notesRetryable })) {
                    TextButton(onClick = onRetryHistory) { Text(stringResource(R.string.app_update_retry_notes)) }
                }
            }
            UpdateProgressAndActions(state.operation, onUpdate, onLater, onCancel)
        }
    }
}

@Composable
private fun ReleaseChangeLabel(change: ReleaseChange?) {
    val colors = MaterialTheme.colorScheme
    val (label, container, content) = when (change) {
        ReleaseChange.MAJOR -> Triple(R.string.app_update_change_major, colors.tertiaryContainer, colors.onTertiaryContainer)
        ReleaseChange.MINOR -> Triple(R.string.app_update_change_minor, colors.primaryContainer, colors.onPrimaryContainer)
        ReleaseChange.PATCH -> Triple(R.string.app_update_change_patch, colors.secondaryContainer, colors.onSecondaryContainer)
        null -> Triple(R.string.app_update_change_unknown, colors.surfaceVariant, colors.onSurfaceVariant)
    }
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(percent = 50)) {
        Text(stringResource(label), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun ReleaseNotesContent(entry: ReleaseHistoryEntry, uriHandler: UriHandler = LocalUriHandler.current) {
    val sections = entry.releaseNoteSections()
    if (sections.isEmpty()) {
        Text(stringResource(if (entry.notesRetryable) R.string.app_update_notes_unavailable else R.string.app_update_no_notes))
    }
    for (section in sections) {
        Text(
            section.title,
            modifier = Modifier.testTag("app-update-section-${section.key}").semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        for (item in section.items) {
            Row(
                modifier = Modifier.fillMaxWidth().testTag("app-update-item-${section.key}"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("•", style = MaterialTheme.typography.bodyMedium)
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    val changelog = entry.validatedFullChangelogUrl()
    if (changelog != null) {
        TextButton(
            onClick = { runCatching { uriHandler.openUri(changelog) } },
            modifier = Modifier.testTag("app-update-full-changelog"),
        ) {
            Text(stringResource(R.string.app_update_open_changelog))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateProgressAndActions(
    operation: UpdateOperation,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
) {
    when (operation) {
        is UpdateOperation.Downloading -> {
            val total = operation.totalBytes?.takeIf { it > 0 }
            if (total == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.app_update_downloading))
            } else {
                val fraction = (operation.bytesRead.toDouble() / total).coerceIn(0.0, 1.0)
                LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.app_update_download_percent, (fraction * 100).toInt()))
            }
        }
        UpdateOperation.VerifyingDigest -> Text(stringResource(R.string.app_update_verify_download))
        UpdateOperation.VerifyingSigner -> Text(stringResource(R.string.app_update_verify_signature))
        UpdateOperation.Installing -> Text(stringResource(R.string.app_update_open_installer))
        UpdateOperation.AwaitingConfirmation -> Text(stringResource(R.string.app_update_await_confirmation))
        UpdateOperation.PermissionRequired -> Text(stringResource(R.string.app_update_install_permission))
        is UpdateOperation.Failed -> Text(operation.message, color = MaterialTheme.colorScheme.error)
        UpdateOperation.Idle -> Unit
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        when (operation) {
            is UpdateOperation.Downloading, UpdateOperation.VerifyingDigest, UpdateOperation.VerifyingSigner ->
                TextButton(onClick = onCancel) { Text(stringResource(R.string.app_update_cancel_download)) }
            UpdateOperation.Installing, UpdateOperation.AwaitingConfirmation -> Unit
            else -> {
                TextButton(onClick = onLater) { Text(stringResource(R.string.app_update_later)) }
                Button(onClick = onUpdate) {
                    Text(stringResource(
                        if (operation == UpdateOperation.Idle) R.string.app_update_now else R.string.app_update_retry,
                    ))
                }
            }
        }
    }
}

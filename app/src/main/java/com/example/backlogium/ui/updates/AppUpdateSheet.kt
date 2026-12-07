package com.example.backlogium.ui.updates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
    state: AppUpdateUiState,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
    onCancelInstall: (String, Int) -> Unit,
    onDismiss: () -> Unit,
    onRetryHistory: () -> Unit = {},
) {
    val update = state.previewUpdate ?: return
    val colors = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.settings_update_banner),
                    modifier = Modifier.testTag("app-update-product-heading").semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    color = colors.surfaceContainer,
                ) {
                    Text(
                        stringResource(R.string.app_update_version_transition, BuildConfig.VERSION_NAME, update.versionName),
                        modifier = Modifier.testTag("app-update-version-transition").padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .padding(bottom = 12.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("app-update-sheet-content")
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.loadingHistory) {
                    Text(stringResource(R.string.app_update_history_loading))
                } else if (!update.historyComplete) {
                    Text(stringResource(R.string.app_update_history_incomplete))
                }
                for (entry in update.releaseHistory) {
                    ReleaseHistoryCard(entry, isTarget = entry.tag == update.tag, uriHandler = uriHandler)
                }
                if (!state.loadingHistory && (!update.historyComplete || update.releaseHistory.any { it.notesRetryable })) {
                    TextButton(onClick = onRetryHistory) { Text(stringResource(R.string.app_update_retry_notes)) }
                }
            }
            HorizontalDivider()
            UpdateProgressAndActions(state.operation, onUpdate, onLater, onCancel, onCancelInstall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReleaseHistoryCard(entry: ReleaseHistoryEntry, isTarget: Boolean, uriHandler: UriHandler) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isTarget) colors.surfaceContainerHigh else colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    entry.tag,
                    modifier = Modifier.align(Alignment.CenterVertically).semantics { heading() },
                    style = if (isTarget) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                )
                ReleaseChangeLabel(entry.change, Modifier.align(Alignment.CenterVertically))
            }
            ReleaseNotesContent(entry, uriHandler)
        }
    }
}

@Composable
private fun ReleaseChangeLabel(change: ReleaseChange?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val (label, container, content) = when (change) {
        ReleaseChange.MAJOR -> Triple(R.string.app_update_change_major, colors.tertiaryContainer, colors.onTertiaryContainer)
        ReleaseChange.MINOR -> Triple(R.string.app_update_change_minor, colors.primaryContainer, colors.onPrimaryContainer)
        ReleaseChange.PATCH -> Triple(R.string.app_update_change_patch, colors.secondaryContainer, colors.onSecondaryContainer)
        null -> Triple(R.string.app_update_change_unknown, colors.surfaceVariant, colors.onSurfaceVariant)
    }
    Surface(modifier = modifier, color = container, contentColor = content, shape = RoundedCornerShape(percent = 50)) {
        Text(stringResource(label), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun ReleaseNotesContent(entry: ReleaseHistoryEntry, uriHandler: UriHandler = LocalUriHandler.current) {
    val sections = remember(entry) { entry.releaseNoteSections() }
    val changelog = remember(entry) { entry.validatedFullChangelogUrl() }
    val typography = MaterialTheme.typography
    val notesColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sections.isEmpty()) {
            Text(
                stringResource(if (entry.notesRetryable) R.string.app_update_notes_unavailable else R.string.app_update_no_notes),
                style = typography.bodyMedium,
                color = notesColor,
            )
        }
        for (section in sections) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    section.title,
                    modifier = Modifier.testTag("app-update-section-${section.key}").semantics { heading() },
                    style = typography.titleSmall,
                )
                for (item in section.items) {
                    Row(
                        modifier = Modifier.fillMaxWidth().testTag("app-update-item-${section.key}"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("•", style = typography.bodyMedium, color = notesColor)
                        Text(item, Modifier.weight(1f), style = typography.bodyMedium, color = notesColor)
                    }
                }
            }
        }
        if (changelog != null) {
            TextButton(
                onClick = { runCatching { uriHandler.openUri(changelog) } },
                modifier = Modifier.testTag("app-update-full-changelog"),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                Text(stringResource(R.string.app_update_open_changelog))
            }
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
    onCancelInstall: (String, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("app-update-footer"),
        color = if (operation == UpdateOperation.Idle) Color.Transparent else colors.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (operation) {
                is UpdateOperation.Downloading -> {
                    val fraction = operation.totalBytes?.takeIf { it > 0 }?.let { total ->
                        (operation.bytesRead.toDouble() / total).coerceIn(0.0, 1.0)
                    }
                    Text(
                        if (fraction == null) stringResource(R.string.app_update_downloading)
                        else stringResource(R.string.app_update_download_percent, (fraction * 100).toInt()),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
                UpdateOperation.VerifyingDigest -> Text(stringResource(R.string.app_update_verify_download))
                UpdateOperation.VerifyingSigner -> Text(stringResource(R.string.app_update_verify_signature))
                UpdateOperation.Installing -> Text(stringResource(R.string.app_update_open_installer))
                is UpdateOperation.AwaitingConfirmation -> {
                    Text(stringResource(R.string.app_update_await_confirmation, operation.tag))
                    operation.cancellationError?.let { Text(it, color = colors.error) }
                }
                UpdateOperation.PermissionRequired -> Text(stringResource(R.string.app_update_install_permission))
                is UpdateOperation.Failed -> Text(operation.message, color = colors.error)
                UpdateOperation.Idle -> Unit
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                when (operation) {
                    is UpdateOperation.Downloading, UpdateOperation.VerifyingDigest, UpdateOperation.VerifyingSigner ->
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.app_update_cancel_download)) }
                    UpdateOperation.Installing -> Unit
                    is UpdateOperation.AwaitingConfirmation -> {
                        val sessionId = operation.sessionId
                        if (sessionId != null) {
                            TextButton(onClick = { onCancelInstall(operation.tag, sessionId) }) {
                                Text(stringResource(R.string.app_update_cancel_install))
                            }
                        }
                    }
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
    }
}

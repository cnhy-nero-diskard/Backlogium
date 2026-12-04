package com.example.backlogium.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.local.entity.CloudHistoricalOperation
import com.example.backlogium.data.local.entity.CloudHistoricalStates
import com.example.backlogium.data.repo.CloudPresenceRefilingReceipt
import com.example.backlogium.data.repo.CloudReadFailure
import com.example.backlogium.data.repo.CloudReadSummaryOutcome
import com.example.backlogium.data.repo.CloudRoutinePolicy
import com.example.backlogium.domain.CloudPresenceHistoricalRangeResolution
import com.example.backlogium.domain.CloudPresenceHistoricalStartChoice
import com.example.backlogium.domain.CloudPresencePreDataCutoffResolution
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertCircle
import compose.icons.tablericons.CircleCheck
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

internal const val CLOUD_PRESENCE_DISCLOSURE =
    "Compare a bounded cloud presence window with this phone's local ledger. " +
        "Cloud presence adds a record of when play happened, even while Backlogium is closed. " +
        "Recovered shared-game sessions update observed time and progress without retroactive celebrations. " +
        "Backlogium functions fully without it. " +
        "It never imports Steam lifetime playtime or invents unobserved time."

internal const val CLOUD_PRESENCE_REFILING_DISCLOSURE =
    "Dates, daily quests, and streaks may change. If you opt in, already-imported playtime can move " +
        "from imported to dated tracked sessions. Experience, levels, combined credited minutes, and " +
        "total Steam playtime will not change."

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CloudPresenceCard(
    state: SettingsUiState,
    actions: SettingsActions,
) {
    var endpoint by remember(state.cloudEndpoint) { mutableStateOf(state.cloudEndpoint) }
    var token by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val readerStatus = state.cloudReaderStatus
    val actionsEnabled = !state.cloudBusy && !state.cloudPresenceRefilingBusy &&
        (readerStatus == null || readerStatus.result != null)
    LaunchedEffect(readerStatus) {
        if (readerStatus?.action == CloudReaderAction.VERIFY &&
            readerStatus.result?.severity == SettingsResultSeverity.SUCCESS
        ) {
            token = ""
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.settings_cloud_reader_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_cloud_disclosure),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.cloudEndpoint.isNotBlank()) {
                Text(
                    stringResource(R.string.settings_cloud_connected, state.cloudEndpoint),
                    style = MaterialTheme.typography.bodySmall,
                )
                val healthText = when {
                    state.cloudHealthy == true ->
                        state.cloudLastSuccessAt?.let {
                            stringResource(R.string.settings_cloud_healthy_with_last_read, UiFormat.dateTime(it))
                        } ?: stringResource(R.string.settings_cloud_healthy)
                    state.cloudHealthy == false ->
                        stringResource(
                            R.string.settings_cloud_last_read_failed,
                            stringResource(cloudFailureLabelRes(state.cloudLastFailure)),
                        ) + state.cloudLastSuccessAt?.let {
                            stringResource(R.string.settings_cloud_last_success, UiFormat.dateTime(it))
                        }.orEmpty()
                    else -> stringResource(R.string.settings_cloud_configured_no_read)
                }
                Text(
                    text = healthText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.cloudHealthy == false) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    stringResource(R.string.settings_cloud_credential, state.cloudTokenMasked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = { Text(stringResource(R.string.settings_cloud_reader_url)) },
                singleLine = true,
                readOnly = !actionsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = {
                    Text(
                        stringResource(
                            if (state.cloudEndpoint.isBlank()) {
                                R.string.settings_cloud_reader_credential
                            } else {
                                R.string.settings_cloud_replace_credential
                            },
                        ),
                    )
                },
                placeholder = {
                    if (state.cloudEndpoint.isNotBlank()) Text(state.cloudTokenMasked)
                },
                singleLine = true,
                readOnly = !actionsEnabled,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        focus.clearFocus()
                        actions.onVerifyCloudPresence(endpoint, token)
                    },
                    enabled = actionsEnabled && endpoint.isNotBlank() && token.isNotBlank(),
                    modifier = Modifier.settingsControl(
                        if (state.cloudEndpoint.isBlank()) SettingsControl.CLOUD_VERIFY_SAVE
                        else SettingsControl.CLOUD_VERIFY_REPLACEMENT,
                    ),
                ) {
                    Text(
                        stringResource(
                            if (state.cloudEndpoint.isBlank()) {
                                R.string.settings_cloud_verify_save
                            } else {
                                R.string.settings_cloud_verify_replacement
                            },
                        ),
                    )
                }
                if (state.cloudEndpoint.isNotBlank()) {
                    OutlinedButton(
                        onClick = actions.onReadCloudPresence,
                        modifier = Modifier.settingsControl(SettingsControl.CLOUD_READ),
                        enabled = actionsEnabled,
                    ) {
                        Text(stringResource(R.string.settings_cloud_read_now))
                    }
                }
            }
            CloudReaderFeedback(readerStatus)
            if (state.cloudEndpoint.isNotBlank()) {
                CloudRoutineControls(state, actions.onCloudRoutinePolicyChanged)
                SettingsDestructiveAction(
                    stringResource(R.string.settings_cloud_remove_reader),
                    actionsEnabled,
                    modifier = Modifier.settingsControl(SettingsControl.CLOUD_REMOVE_READER),
                ) { actions.onRemoveCloudPresence() }
            }
        }
    }
}

@Composable
private fun CloudReaderFeedback(status: CloudReaderStatus?) {
    AnimatedContent(
        targetState = status,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        label = "Cloud reader feedback",
    ) { current ->
        if (current != null) {
            val result = current.result
            val colors = MaterialTheme.colorScheme
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = when (result?.severity) {
                    SettingsResultSeverity.SUCCESS -> colors.primaryContainer
                    SettingsResultSeverity.ERROR -> colors.errorContainer
                    else -> colors.surfaceContainerHighest
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (result == null) {
                        CircularProgressIndicator(
                            Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            trackColor = colors.outlineVariant,
                        )
                        Text(stringResource(when (current.action) {
                            CloudReaderAction.VERIFY -> R.string.settings_cloud_verifying
                            CloudReaderAction.READ -> R.string.settings_cloud_reading
                            CloudReaderAction.REMOVE -> R.string.settings_cloud_removing
                        }), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val failed = result.severity == SettingsResultSeverity.ERROR
                        Icon(if (failed) TablerIcons.AlertCircle else TablerIcons.CircleCheck, contentDescription = null)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (failed && current.action == CloudReaderAction.VERIFY) {
                                Text(stringResource(R.string.settings_cloud_connection_failed),
                                    style = MaterialTheme.typography.titleSmall)
                            }
                            Text(result.message.resolveText(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CloudHistoryContent(state: SettingsUiState, actions: SettingsActions) {
    Text(
        stringResource(R.string.settings_cloud_refiling_disclosure),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!state.cloudPresenceRefilingApplied) {
        val historicalOperation = state.cloudHistoricalRangeControls.operation
        if (historicalOperation == null) {
            CloudHistoricalRangeControlsCard(state, actions)
        } else {
            CloudHistoricalProgressCard(
                operation = historicalOperation,
                status = state.cloudHistoricalRangeControls.acquisitionStatus,
                pagesThisBatch = state.cloudHistoricalRangeControls.lastBatchPages,
                transitionsThisBatch = state.cloudHistoricalRangeControls.lastBatchTransitions,
                busy = state.cloudPresenceRefilingBusy,
                onContinue = actions.onContinueCloudPresenceRefiling,
                onChangeDates = actions.onChangeCloudPresenceRefilingDates,
            )
        }
    }
    if (state.cloudPresenceRefilingApplied) {
        state.cloudPresenceRefilingReceipt?.let { receipt ->
            CloudHistoricalReceiptCard(receipt = receipt)
        }
        OutlinedButton(
            onClick = actions.onReverseCloudPresenceRefiling,
            modifier = Modifier.settingsControl(SettingsControl.UNDO_REFILING),
            enabled = !state.cloudBusy && !state.cloudPresenceRefilingBusy,
        ) {
            Text(
                stringResource(
                    if (state.cloudPresenceRefilingBusy) {
                        R.string.settings_cloud_restoring
                    } else {
                        R.string.settings_cloud_undo_refiling
                    },
                ),
            )
        }
    } else {
        val controls = state.cloudHistoricalRangeControls
        val canReview = controls.selection != null &&
            (!controls.transferPreDataPlay ||
                controls.cutoffResolution is CloudPresencePreDataCutoffResolution.Confirmed) &&
            controls.operation == null
        if (controls.operation == null) {
            Button(
                onClick = actions.onRefileCloudPresence,
                modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_REVIEW),
                enabled = !state.cloudBusy && !state.cloudPresenceRefilingBusy && canReview,
            ) {
                Text(
                    stringResource(
                        if (state.cloudPresenceRefilingBusy) {
                            R.string.settings_cloud_refiling
                        } else {
                            R.string.settings_cloud_range_review
                        },
                    ),
                )
            }
        }
    }
    state.cloudPresenceRefilingMessage?.let { message ->
        Text(
            message.resolveText(),
            style = MaterialTheme.typography.bodySmall,
            color = if (
                state.cloudPresenceRefilingMessageSeverity == SettingsResultSeverity.ERROR
            ) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
    state.cloudHistoricalRangeControls.pendingConfirmation?.let { confirmation ->
        AlertDialog(
            onDismissRequest = actions.onCancelCloudPresenceRefilingConfirmation,
            title = { Text(stringResource(R.string.settings_cloud_range_confirmation_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.settings_cloud_range_confirmation_selected,
                            historicalInstant(confirmation.selection.selectedStartAt, confirmation.selection.zoneId),
                            historicalInstant(confirmation.selection.effectiveStartAt, confirmation.selection.zoneId),
                            historicalInstant(confirmation.selection.throughAt, confirmation.selection.zoneId),
                        ),
                    )
                    if (confirmation.confirmedCutoffAt != null) {
                        Text(
                            stringResource(
                                R.string.settings_cloud_range_confirmation_cutoff,
                                historicalInstant(confirmation.confirmedCutoffAt, confirmation.selection.zoneId),
                            ),
                        )
                    }
                    if (confirmation.selection.choice == CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE &&
                        confirmation.selection.selectedStartAt != confirmation.selection.effectiveStartAt
                    ) {
                        Text(stringResource(R.string.settings_cloud_range_confirmation_clipped))
                    }
                    if (confirmation.confirmedCutoffAt != null) {
                        Text(
                            stringResource(
                                R.string.settings_cloud_range_confirmation_imported_ceiling,
                                confirmation.importedBalanceCeilingMinutes,
                            ),
                        )
                    }
                    Text(stringResource(R.string.settings_cloud_range_confirmation_coverage))
                    Text(stringResource(R.string.settings_cloud_range_confirmation_disclosure))
                    Text(stringResource(R.string.settings_cloud_range_confirmation_batches))
                }
            },
            confirmButton = {
                Button(
                    onClick = actions.onConfirmCloudPresenceRefiling,
                    enabled = !state.cloudBusy && !state.cloudPresenceRefilingBusy,
                ) {
                    Text(stringResource(R.string.settings_cloud_range_confirmation_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onCancelCloudPresenceRefilingConfirmation) {
                    Text(stringResource(R.string.settings_cloud_range_confirmation_cancel))
                }
            },
        )
    }
}

@Composable
private fun CloudHistoricalRangeControlsCard(
    state: SettingsUiState,
    actions: SettingsActions,
) {
    val controls = state.cloudHistoricalRangeControls
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val isLookupBusy = controls.lookupStatus == CloudHistoricalRangeLookupStatus.LOADING

    HorizontalDivider()
    Text(stringResource(R.string.settings_cloud_range_title), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.settings_cloud_range_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        onClick = actions.onRefreshCloudHistoricalRange,
        modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_REFRESH),
        enabled = !isLookupBusy && !state.cloudBusy && !state.cloudPresenceRefilingBusy,
    ) {
        if (isLookupBusy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            stringResource(
                if (isLookupBusy) R.string.settings_cloud_range_refreshing
                else R.string.settings_cloud_range_refresh,
            ),
        )
    }

    when (controls.lookupStatus) {
        CloudHistoricalRangeLookupStatus.NOT_REQUESTED ->
            Text(stringResource(R.string.settings_cloud_range_not_checked), style = MaterialTheme.typography.bodySmall)
        CloudHistoricalRangeLookupStatus.LOADING -> Unit
        CloudHistoricalRangeLookupStatus.AVAILABLE,
        CloudHistoricalRangeLookupStatus.EMPTY -> {
            val metadata = controls.metadata
            if (metadata?.earliestObservedAt != null) {
                Text(
                    stringResource(
                        R.string.settings_cloud_range_earliest,
                        UiFormat.dateTime(metadata.earliestObservedAt),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    stringResource(R.string.settings_cloud_range_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            metadata?.let {
                Text(
                    stringResource(R.string.settings_cloud_range_checked_at, UiFormat.dateTime(it.readAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        CloudHistoricalRangeLookupStatus.UNCONFIGURED ->
            Text(stringResource(R.string.settings_cloud_range_unconfigured), style = MaterialTheme.typography.bodySmall)
        CloudHistoricalRangeLookupStatus.NO_STEAM_ACCOUNT ->
            Text(stringResource(R.string.settings_cloud_feedback_read_account_required), style = MaterialTheme.typography.bodySmall)
        CloudHistoricalRangeLookupStatus.FAILED ->
            Text(
                stringResource(
                    R.string.settings_cloud_range_lookup_failed,
                    stringResource(cloudFailureLabelRes(controls.lookupFailure)),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
    }

    if (controls.lookupStatus == CloudHistoricalRangeLookupStatus.AVAILABLE) {
        listOf(
            CloudPresenceHistoricalStartChoice.RECENT_31_DAYS to R.string.settings_cloud_range_recent_choice,
            CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE to R.string.settings_cloud_range_custom_choice,
        ).forEach { (choice, labelRes) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().settingsControl(
                    if (choice == CloudPresenceHistoricalStartChoice.RECENT_31_DAYS) {
                        SettingsControl.CLOUD_RANGE_RECENT_START
                    } else {
                        SettingsControl.CLOUD_RANGE_CUSTOM_START
                    },
                ).selectable(
                    selected = controls.startChoice == choice,
                    role = Role.RadioButton,
                    onClick = { actions.onCloudHistoricalStartChoiceChanged(choice) },
                ),
            ) {
                RadioButton(selected = controls.startChoice == choice, onClick = null)
                Text(stringResource(labelRes), modifier = Modifier.padding(start = 8.dp))
            }
        }

        if (controls.startChoice == CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE) {
            OutlinedButton(
                onClick = {
                    val initialDate = controls.customStartDate ?: LocalDate.now(zone)
                    android.app.DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            actions.onCloudHistoricalStartDateChanged(LocalDate.of(year, month + 1, day))
                        },
                        initialDate.year,
                        initialDate.monthValue - 1,
                        initialDate.dayOfMonth,
                    ).show()
                },
                modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_START_DATE),
            ) {
                Text(
                    controls.customStartDate?.toString()
                        ?: stringResource(R.string.settings_cloud_range_choose_date),
                )
            }
        }

        when (val resolution = controls.rangeResolution) {
            is CloudPresenceHistoricalRangeResolution.Ready -> {
                val selection = resolution.selection
                Text(
                    stringResource(
                        R.string.settings_cloud_range_selected,
                        UiFormat.dateTime(selection.selectedStartAt),
                        UiFormat.dateTime(selection.effectiveStartAt),
                        UiFormat.dateTime(selection.throughAt),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            CloudPresenceHistoricalRangeResolution.NoAvailableEvidence ->
                Text(stringResource(R.string.settings_cloud_range_empty), color = MaterialTheme.colorScheme.error)
            CloudPresenceHistoricalRangeResolution.CustomDateNotInPast ->
                Text(stringResource(R.string.settings_cloud_range_custom_must_be_past), color = MaterialTheme.colorScheme.error)
            CloudPresenceHistoricalRangeResolution.BeforeEarliestEvidence ->
                Text(stringResource(R.string.settings_cloud_range_before_earliest), color = MaterialTheme.colorScheme.error)
            CloudPresenceHistoricalRangeResolution.InvalidLocalMidnight ->
                Text(stringResource(R.string.settings_cloud_range_invalid_midnight), color = MaterialTheme.colorScheme.error)
            CloudPresenceHistoricalRangeResolution.OutsideFixedRange ->
                Text(stringResource(R.string.settings_cloud_range_outside_fixed), color = MaterialTheme.colorScheme.error)
            null -> if (controls.startChoice == CloudPresenceHistoricalStartChoice.CUSTOM_LOCAL_DATE) {
                Text(stringResource(R.string.settings_cloud_range_choose_date), style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .settingsControl(SettingsControl.CLOUD_RANGE_TRANSFER)
                .heightIn(min = 48.dp)
                .toggleable(
                    controls.transferPreDataPlay,
                    enabled = state.historyImported,
                    role = Role.Checkbox,
                    onValueChange = actions.onCloudHistoricalTransferChanged,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(
                checked = controls.transferPreDataPlay,
                onCheckedChange = null,
                enabled = state.historyImported,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.settings_cloud_range_transfer_imported))
                Text(
                    stringResource(if (state.historyImported) {
                        R.string.settings_cloud_range_transfer_hint
                    } else {
                        R.string.settings_cloud_range_import_required
                    }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (controls.transferPreDataPlay && state.historyImported) {
            Text(
                stringResource(R.string.settings_cloud_range_cutoff_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    val initial = controls.cutoffLocalDateTime ?: LocalDateTime.now(zone)
                    android.app.DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            val pickedDate = LocalDate.of(year, month + 1, day)
                            val initialTime = controls.cutoffLocalDateTime?.toLocalTime() ?: LocalTime.NOON
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    actions.onCloudHistoricalCutoffChanged(pickedDate.atTime(hour, minute))
                                },
                                initialTime.hour,
                                initialTime.minute,
                                android.text.format.DateFormat.is24HourFormat(context),
                            ).show()
                        },
                        initial.year,
                        initial.monthValue - 1,
                        initial.dayOfMonth,
                    ).show()
                },
                modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_CUTOFF),
            ) {
                Text(
                    controls.cutoffLocalDateTime?.toString()
                        ?: stringResource(R.string.settings_cloud_range_choose_cutoff),
                )
            }
            Text(
                stringResource(R.string.settings_cloud_range_cutoff_zone, zone.id),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (controls.cutoffResolution) {
                CloudPresencePreDataCutoffResolution.NotConfirmed,
                is CloudPresencePreDataCutoffResolution.Confirmed -> Unit
                CloudPresencePreDataCutoffResolution.InvalidLocalDateTime ->
                    Text(stringResource(R.string.settings_cloud_range_invalid_cutoff_dst), color = MaterialTheme.colorScheme.error)
                CloudPresencePreDataCutoffResolution.OutsideSelectedRange ->
                    Text(stringResource(R.string.settings_cloud_range_cutoff_outside), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun CloudHistoricalProgressCard(
    operation: CloudHistoricalOperation,
    status: CloudHistoricalAcquisitionStatus,
    pagesThisBatch: Int,
    transitionsThisBatch: Int,
    busy: Boolean,
    onContinue: () -> Unit,
    onChangeDates: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        Text(stringResource(R.string.settings_cloud_range_progress_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(
                R.string.settings_cloud_range_progress_selected,
                historicalInstant(operation.selectedStartAt, operation.zoneId),
                historicalInstant(operation.fromAt, operation.zoneId),
                historicalInstant(operation.throughAt, operation.zoneId),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        operation.confirmedCutoffAt?.let { cutoff ->
            Text(
                stringResource(
                    R.string.settings_cloud_range_confirmation_cutoff,
                    historicalInstant(cutoff, operation.zoneId),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(
                R.string.settings_cloud_range_progress_totals,
                operation.pagesFetched,
                operation.transitionsFetched,
                operation.coveredStartAt?.let { historicalInstant(it, operation.zoneId) }
                    ?: stringResource(R.string.settings_cloud_range_progress_not_covered),
                operation.coveredEndAt?.let { historicalInstant(it, operation.zoneId) }
                    ?: stringResource(R.string.settings_cloud_range_progress_not_covered),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        when (status) {
            CloudHistoricalAcquisitionStatus.STARTING -> Text(stringResource(R.string.settings_cloud_range_starting))
            CloudHistoricalAcquisitionStatus.RUNNING -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(R.string.settings_cloud_range_running, pagesThisBatch, transitionsThisBatch),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            CloudHistoricalAcquisitionStatus.PARTIAL -> Text(
                stringResource(R.string.settings_cloud_range_partial, pagesThisBatch, transitionsThisBatch),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CloudHistoricalAcquisitionStatus.FAILED -> Text(
                stringResource(R.string.settings_cloud_range_failed_continue),
                color = MaterialTheme.colorScheme.error,
            )
            CloudHistoricalAcquisitionStatus.READY -> Text(stringResource(R.string.settings_cloud_range_ready_apply))
            CloudHistoricalAcquisitionStatus.APPLYING -> Text(stringResource(R.string.settings_cloud_range_applying))
            CloudHistoricalAcquisitionStatus.APPLY_FAILED -> Text(
                stringResource(R.string.settings_cloud_range_apply_failed),
                color = MaterialTheme.colorScheme.error,
            )
            CloudHistoricalAcquisitionStatus.APPLIED -> Unit
            CloudHistoricalAcquisitionStatus.IDLE -> Text(stringResource(R.string.settings_cloud_range_partial, 0, 0))
        }
        if (status in setOf(
                CloudHistoricalAcquisitionStatus.PARTIAL,
                CloudHistoricalAcquisitionStatus.FAILED,
                CloudHistoricalAcquisitionStatus.READY,
                CloudHistoricalAcquisitionStatus.APPLY_FAILED,
            )
        ) {
            Button(
                onClick = onContinue,
                enabled = !busy,
                modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_CONTINUE),
            ) {
                Text(
                    stringResource(
                        if (operation.acquisitionComplete) {
                            R.string.settings_cloud_range_apply_complete
                        } else {
                            R.string.settings_cloud_range_continue
                        },
                    ),
                )
            }
        }
        if (operation.state in setOf(CloudHistoricalStates.ACQUIRING, CloudHistoricalStates.COMPLETE)) {
            TextButton(
                onClick = onChangeDates,
                enabled = !busy,
                modifier = Modifier.settingsControl(SettingsControl.CLOUD_RANGE_CHANGE_DATES),
            ) {
                Text(stringResource(R.string.settings_cloud_range_change_dates))
            }
            Text(
                stringResource(R.string.settings_cloud_range_change_dates_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CloudHistoricalReceiptCard(receipt: CloudPresenceRefilingReceipt) {
    val summary = receipt.toSettingsSummary()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.settings_cloud_range_receipt_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(
                R.string.settings_cloud_range_progress_selected,
                historicalInstant(summary.selectedStartAt, summary.zoneId),
                historicalInstant(summary.effectiveStartAt, summary.zoneId),
                historicalInstant(summary.throughAt, summary.zoneId),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        summary.confirmedCutoffAt?.let { cutoff ->
            Text(
                stringResource(
                    R.string.settings_cloud_range_confirmation_cutoff,
                    historicalInstant(cutoff, summary.zoneId),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(
                R.string.settings_cloud_range_receipt_coverage,
                summary.coveredStartAt?.let { historicalInstant(it, summary.zoneId) }
                    ?: stringResource(R.string.settings_cloud_range_progress_not_covered),
                summary.coveredEndAt?.let { historicalInstant(it, summary.zoneId) }
                    ?: stringResource(R.string.settings_cloud_range_progress_not_covered),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            stringResource(
                R.string.settings_cloud_range_receipt_counts,
                summary.pagesFetched,
                summary.transitionsFetched,
                summary.sessionsRefiled,
                summary.datesAffected,
                summary.transferredMinutes,
                summary.remainingImportedMinutes,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun historicalInstant(epochMillis: Long, zoneId: String): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.of(zoneId)).toString()

private val routineSliderStops = listOf(
    CloudRoutinePolicy.OFF_MANUAL_ONLY,
    CloudRoutinePolicy.EVERY_48_HOURS,
    CloudRoutinePolicy.DAILY,
    CloudRoutinePolicy.AUTOMATIC,
    CloudRoutinePolicy.EVERY_12_HOURS,
)

@Composable
private fun CloudRoutineControls(
    state: SettingsUiState,
    onPolicyChanged: (CloudRoutinePolicy) -> Unit,
) {
    var showRoutineDetails by remember { mutableStateOf(false) }
    val routine = state.cloudRoutine
    val currentPolicy = routine.policy ?: CloudRoutinePolicy.AUTOMATIC
    var sliderStop by remember(currentPolicy) { mutableIntStateOf(routineSliderStops.indexOf(currentPolicy)) }
    val title = stringResource(R.string.settings_cloud_routine_title)
    val label = stringResource(when (routineSliderStops[sliderStop]) {
        CloudRoutinePolicy.AUTOMATIC -> R.string.settings_cloud_routine_automatic
        CloudRoutinePolicy.EVERY_12_HOURS -> R.string.settings_cloud_routine_12h
        CloudRoutinePolicy.DAILY -> R.string.settings_cloud_routine_daily
        CloudRoutinePolicy.EVERY_48_HOURS -> R.string.settings_cloud_routine_48h
        CloudRoutinePolicy.OFF_MANUAL_ONLY -> R.string.settings_cloud_routine_manual_only
    })
    Column(Modifier.settingsControl(SettingsControl.CLOUD_SCHEDULE)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Slider(
            value = sliderStop.toFloat(),
            onValueChange = { sliderStop = it.roundToInt() },
            onValueChangeFinished = {
                val selected = routineSliderStops[sliderStop]
                if (selected != currentPolicy) onPolicyChanged(selected)
            },
            valueRange = 0f..routineSliderStops.lastIndex.toFloat(),
            steps = routineSliderStops.size - 2,
            enabled = !state.cloudBusy && !state.cloudPresenceRefilingBusy,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = title
                stateDescription = label
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.settings_cloud_routine_slider_off), style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.settings_cloud_routine_slider_max), style = MaterialTheme.typography.labelMedium)
        }
    }
    Text(stringResource(R.string.settings_cloud_routine_summary),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (routine.policy == CloudRoutinePolicy.OFF_MANUAL_ONLY) {
        Text(stringResource(R.string.settings_cloud_routine_off_status),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TextButton(onClick = { showRoutineDetails = !showRoutineDetails }) {
        Text(stringResource(if (showRoutineDetails) {
            R.string.settings_cloud_routine_details_hide
        } else {
            R.string.settings_cloud_routine_details_show
        }))
    }
    if (showRoutineDetails) {
        Text(stringResource(R.string.settings_cloud_routine_details),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val attempt = routine.lastAdmittedAt
    Text(if (attempt != null) {
        stringResource(R.string.settings_cloud_routine_last_attempt, UiFormat.dateTime(attempt),
            stringResource(when (routine.lastOutcome) {
                CloudReadSummaryOutcome.COMPLETE -> R.string.history_cloud_read_complete
                CloudReadSummaryOutcome.NO_NEW_DATA -> R.string.history_cloud_read_no_transitions
                CloudReadSummaryOutcome.PARTIAL -> R.string.history_cloud_read_partial
                CloudReadSummaryOutcome.FAILED -> R.string.history_cloud_read_failed
                null -> R.string.settings_cloud_routine_no_outcome
            }))
    } else stringResource(R.string.settings_cloud_routine_no_attempt),
        style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.history_cloud_last_success,
        state.cloudReadSummary.lastSuccessAt?.let(UiFormat::dateTime) ?:
            stringResource(R.string.history_cloud_unknown)), style = MaterialTheme.typography.bodySmall)
    val minimumGapHours = routine.policy?.minimumGapHours
    if (minimumGapHours != null && attempt != null) {
        val next = attempt + minimumGapHours * 60L * 60L * 1000L
        Text(stringResource(R.string.settings_cloud_routine_eligible, UiFormat.dateTime(next)),
            style = MaterialTheme.typography.bodySmall)
    }
}

@StringRes
private fun cloudFailureLabelRes(failure: CloudReadFailure?): Int = when (failure) {
    CloudReadFailure.UNREACHABLE -> R.string.settings_cloud_failure_unreachable
    CloudReadFailure.REJECTED_CREDENTIAL -> R.string.settings_cloud_failure_rejected
    CloudReadFailure.ACCOUNT_MISMATCH -> R.string.settings_cloud_failure_mismatch
    CloudReadFailure.UNUSABLE_RESPONSE -> R.string.settings_cloud_failure_unusable
    null -> R.string.settings_cloud_failure_unknown
}

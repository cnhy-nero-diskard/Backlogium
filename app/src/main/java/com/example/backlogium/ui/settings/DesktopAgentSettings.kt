package com.example.backlogium.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.backlogium.R
import com.example.backlogium.data.agent.AgentAddress
import com.example.backlogium.data.agent.AgentConnection
import com.example.backlogium.data.agent.AgentException
import com.example.backlogium.data.agent.AgentFailure
import com.example.backlogium.data.agent.AgentRepository
import com.example.backlogium.data.agent.DesktopCandidate
import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.agent.VerifiedDesktop
import com.example.backlogium.ui.util.UiFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

internal data class DesktopPairingUi(
    val candidates: List<DesktopCandidate> = emptyList(),
    val searching: Boolean = false,
    val searched: Boolean = false,
    val busy: Boolean = false,
    val verified: VerifiedDesktop? = null,
    val error: Int? = null,
)

@HiltViewModel
internal class DesktopAgentSettingsViewModel @Inject constructor(
    private val agent: AgentRepository,
) : ViewModel() {
    val desktop = agent.state
    private val mutablePairingUi = MutableStateFlow(DesktopPairingUi())
    val pairingUi = mutablePairingUi.asStateFlow()
    private var search: Job? = null

    fun discover() {
        search?.cancel()
        search = viewModelScope.launch {
            mutablePairingUi.value = DesktopPairingUi(searching = true, searched = true)
            try {
                withTimeoutOrNull(8_000) {
                    agent.discover().collect { candidate ->
                        mutablePairingUi.update { ui ->
                            ui.copy(candidates = (ui.candidates + candidate).distinctBy { it.address to it.advertisedId })
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutablePairingUi.update { it.copy(error = R.string.desktop_discovery_failed) }
            } finally {
                mutablePairingUi.update { it.copy(searching = false) }
            }
        }
    }

    fun verify(addressText: String) {
        val address = AgentAddress.parse(addressText)
        if (address == null) {
            mutablePairingUi.update { it.copy(error = R.string.desktop_invalid_address) }
            return
        }
        perform {
            val verified = agent.verify(address)
            mutablePairingUi.update { it.copy(verified = verified) }
        }
    }

    fun verify(candidate: DesktopCandidate) = perform {
        val verified = agent.verify(candidate.address)
        if (verified.fingerprint != candidate.advertisedId) throw AgentException(AgentFailure.UNVERIFIED)
        mutablePairingUi.update { it.copy(verified = verified) }
    }

    fun cancelVerification() {
        if (!mutablePairingUi.value.busy) {
            mutablePairingUi.update { it.copy(verified = null, error = null) }
        }
    }

    fun pair(confirmed: VerifiedDesktop, pin: String) {
        if (confirmed !== mutablePairingUi.value.verified || pin.length != 6 || pin.any { it !in '0'..'9' }) return
        perform {
            agent.pair(confirmed, pin)
            search?.cancel()
            mutablePairingUi.value = DesktopPairingUi()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                agent.refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutablePairingUi.update { it.copy(error = R.string.desktop_storage_failed) }
            }
        }
    }

    fun unpair() = perform { agent.unpair() }

    private fun perform(operation: suspend () -> Unit) {
        if (mutablePairingUi.value.busy) return
        mutablePairingUi.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AgentException) {
                val message = when (failure.failure) {
                    AgentFailure.UNREACHABLE -> R.string.desktop_unreachable
                    AgentFailure.UNVERIFIED -> R.string.desktop_unverified
                    AgentFailure.PIN_REJECTED -> R.string.desktop_pin_rejected
                    AgentFailure.AUTHENTICATION_FAILED -> R.string.desktop_authentication_failed
                    AgentFailure.PAIRING_OUTCOME_UNKNOWN -> R.string.desktop_pairing_outcome_unknown
                    AgentFailure.REPORT_UNAVAILABLE, AgentFailure.LAUNCH_OUTCOME_UNKNOWN -> R.string.desktop_pairing_failed
                }
                mutablePairingUi.update { it.copy(error = message) }
            } catch (_: Exception) {
                mutablePairingUi.update { it.copy(error = R.string.desktop_storage_failed) }
            } finally {
                mutablePairingUi.update { it.copy(busy = false) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun DesktopAgentSettings(viewModel: DesktopAgentSettingsViewModel = hiltViewModel()) {
    val state by viewModel.desktop.collectAsStateWithLifecycle()
    val pairing by viewModel.pairingUi.collectAsStateWithLifecycle()
    DesktopAgentSettingsContent(
        state, pairing, viewModel::discover, viewModel::verify, viewModel::verify, viewModel::refresh,
        viewModel::unpair, viewModel::cancelVerification, viewModel::pair,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun DesktopAgentSettingsContent(
    state: com.example.backlogium.data.agent.DesktopAgentState,
    pairing: DesktopPairingUi,
    onDiscover: () -> Unit,
    onVerifyCandidate: (DesktopCandidate) -> Unit,
    onVerifyAddress: (String) -> Unit,
    onRefresh: () -> Unit,
    onUnpair: () -> Unit,
    onDismiss: () -> Unit,
    onPair: (VerifiedDesktop, String) -> Unit,
) {
    var manualAddress by rememberSaveable { mutableStateOf("") }
    var enteringAddress by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.desktop_title), style = MaterialTheme.typography.titleMedium)
            val desktop = state.desktop
            if (desktop == null) {
                Text(stringResource(R.string.desktop_pair_instructions), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDiscover, enabled = !pairing.searching && !pairing.busy) {
                        Text(stringResource(
                            if (pairing.searching) R.string.desktop_searching else R.string.desktop_search,
                        ))
                    }
                    TextButton(onClick = { enteringAddress = !enteringAddress }, enabled = !pairing.busy) {
                        Text(stringResource(
                            if (enteringAddress) R.string.desktop_hide_address else R.string.desktop_enter_address,
                        ))
                    }
                }
                val fallbackName = stringResource(R.string.desktop_discovered_fallback)
                val candidatesByName = pairing.candidates.groupingBy { it.name.ifBlank { fallbackName } }.eachCount()
                pairing.candidates.forEach { candidate ->
                    val name = candidate.name.ifBlank { fallbackName }
                    TextButton(onClick = { onVerifyCandidate(candidate) }, enabled = !pairing.busy) {
                        Text(
                            if (candidatesByName.getValue(name) > 1) {
                                stringResource(R.string.desktop_discovered_at_address, name, candidate.address.authority)
                            } else {
                                name
                            },
                        )
                    }
                }
                if (pairing.searched && !pairing.searching && pairing.candidates.isEmpty() && pairing.error == null) {
                    Text(stringResource(R.string.desktop_no_results), style = MaterialTheme.typography.bodySmall)
                }
                if (enteringAddress) {
                    val focus = LocalFocusManager.current
                    val canContinue = !pairing.busy && manualAddress.isNotBlank()
                    val continueToPairing = {
                        if (canContinue) {
                            focus.clearFocus()
                            onVerifyAddress(manualAddress)
                        }
                    }
                    val addressForm = remember { BringIntoViewRequester() }
                    LaunchedEffect(addressForm) {
                        withFrameNanos { }
                        addressForm.bringIntoView()
                    }
                    Column(
                        modifier = Modifier.bringIntoViewRequester(addressForm),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = manualAddress,
                            onValueChange = { manualAddress = it },
                            label = { Text(stringResource(R.string.desktop_address)) },
                            placeholder = { Text(stringResource(R.string.desktop_address_example)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { continueToPairing() }),
                            enabled = !pairing.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextButton(
                            onClick = continueToPairing,
                            enabled = canContinue,
                        ) {
                            Text(stringResource(R.string.desktop_verify_address))
                        }
                    }
                }
            } else {
                val report = state.report?.takeIf { it.pairingId == desktop.pairingId }
                var showReport by rememberSaveable(desktop.pairingId) { mutableStateOf(false) }
                Text(desktop.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(when (state.connection) {
                        AgentConnection.CHECKING -> R.string.desktop_checking
                        AgentConnection.CONNECTED -> R.string.desktop_connected
                        AgentConnection.UNCHECKED -> R.string.desktop_connection_unchecked
                        AgentConnection.UNREACHABLE -> R.string.desktop_unreachable
                        AgentConnection.UNVERIFIED -> R.string.desktop_unverified
                        AgentConnection.AUTHENTICATION_FAILED -> R.string.desktop_authentication_failed
                        AgentConnection.REPORT_UNAVAILABLE -> R.string.desktop_report_unavailable
                    }),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.desktop_paired_address, desktop.address.authority),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.connection == AgentConnection.CONNECTED) {
                    state.supportsLaunch?.let { supported ->
                        Text(
                            stringResource(if (supported) R.string.desktop_agent_launch_supported
                                else R.string.desktop_launch_update_required),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (report != null) {
                    val count = report.games.size
                    Text(
                        pluralStringResource(R.plurals.desktop_installed_apps, count, count),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(R.string.desktop_last_report, UiFormat.dateTime(report.confirmedAt)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (state.connection != AgentConnection.CONNECTED) {
                        Text(
                            stringResource(R.string.desktop_saved_report),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (report.games.isNotEmpty()) {
                        OutlinedButton(onClick = { showReport = true }) {
                            Text(stringResource(R.string.desktop_view_report))
                        }
                        if (showReport) DesktopInstallationReportDialog(report) { showReport = false }
                    }
                } else {
                    Text(stringResource(R.string.desktop_no_report), style = MaterialTheme.typography.bodySmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onRefresh,
                        enabled = !pairing.busy && state.connection != AgentConnection.CHECKING,
                    ) { Text(stringResource(R.string.desktop_refresh)) }
                    TextButton(onClick = onUnpair, enabled = !pairing.busy) {
                        Text(stringResource(R.string.desktop_unpair))
                    }
                }
            }
            if (pairing.verified == null) {
                pairing.error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    pairing.verified?.let { verified ->
        DesktopFingerprintDialog(verified, pairing, onDismiss) {
            onPair(verified, it)
        }
    }
}

@Composable
private fun DesktopInstallationReportDialog(report: InstalledReport, onDismiss: () -> Unit) {
    val entries = remember(report) { report.games.entries.sortedBy { it.key } }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.desktop_report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.desktop_report_description))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { it.key }) { (appId, sizeBytes) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.desktop_report_app_id, appId), Modifier.weight(1f))
                            Text(Formatter.formatShortFileSize(context, sizeBytes))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.desktop_close_report)) }
        },
    )
}

@Composable
private fun DesktopFingerprintDialog(
    verified: VerifiedDesktop,
    pairing: DesktopPairingUi,
    onDismiss: () -> Unit,
    onPair: (String) -> Unit,
) {
    var confirmed by remember(verified) { mutableStateOf(false) }
    var pin by remember(verified) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.desktop_verify_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.desktop_verify_instructions))
                Text(
                    verified.fingerprint.chunked(16).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.toggleable(
                        value = confirmed,
                        enabled = !pairing.busy,
                        role = Role.Checkbox,
                        onValueChange = { confirmed = it },
                    ),
                ) {
                    Checkbox(checked = confirmed, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.desktop_fingerprints_match))
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { digit -> digit in '0'..'9' }.take(6) },
                    label = { Text(stringResource(R.string.desktop_pin)) },
                    enabled = confirmed && !pairing.busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                pairing.error?.let {
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onPair(pin) }, enabled = confirmed && pin.length == 6 && !pairing.busy) {
                Text(stringResource(R.string.desktop_pair))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !pairing.busy) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

package com.example.backlogium.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.example.backlogium.data.agent.DesktopAgentState
import com.example.backlogium.data.agent.DesktopInstallation
import com.example.backlogium.data.agent.DesktopInstallationCatalog
import com.example.backlogium.data.agent.DesktopInstallationList
import com.example.backlogium.data.agent.PairedDesktop
import com.example.backlogium.data.agent.VerifiedDesktop
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertCircle
import compose.icons.tablericons.ArrowsSort
import compose.icons.tablericons.Check
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceDesktop
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Refresh
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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
    catalog: DesktopInstallationCatalog,
) : ViewModel() {
    val desktop = agent.state
    val installations = catalog.observe(desktop.map { state ->
        state.report?.takeIf { it.pairingId == state.desktop?.pairingId }
    })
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
    val installations by viewModel.installations.collectAsStateWithLifecycle(DesktopInstallationList())
    DesktopAgentSettingsContent(
        state, pairing, viewModel::discover, viewModel::verify, viewModel::verify, viewModel::refresh,
        viewModel::unpair, viewModel::cancelVerification, viewModel::pair, installations,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun DesktopAgentSettingsContent(
    state: DesktopAgentState,
    pairing: DesktopPairingUi,
    onDiscover: () -> Unit,
    onVerifyCandidate: (DesktopCandidate) -> Unit,
    onVerifyAddress: (String) -> Unit,
    onRefresh: () -> Unit,
    onUnpair: () -> Unit,
    onDismiss: () -> Unit,
    onPair: (VerifiedDesktop, String) -> Unit,
    installations: DesktopInstallationList = DesktopInstallationList(),
) {
    val desktop = state.desktop
    if (desktop != null) {
        PairedDesktopContent(desktop, state, pairing, installations, onRefresh, onUnpair)
        return
    }
    val sortRequested = LocalSettingsControl.current == SettingsControl.DESKTOP_SORT
    var manualAddress by rememberSaveable { mutableStateOf("") }
    var enteringAddress by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.desktop_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.desktop_pair_instructions), style = MaterialTheme.typography.bodyMedium)
            if (sortRequested) {
                Text(stringResource(R.string.desktop_sort_prerequisite), Modifier.settingsControl(SettingsControl.DESKTOP_SORT))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onDiscover,
                    enabled = !pairing.searching && !pairing.busy,
                    modifier = Modifier.settingsControl(SettingsControl.DESKTOP_FIND),
                ) {
                    Text(stringResource(
                        if (pairing.searching) R.string.desktop_searching else R.string.desktop_search,
                    ))
                }
                TextButton(
                    onClick = { enteringAddress = !enteringAddress },
                    enabled = !pairing.busy,
                    modifier = Modifier.settingsControl(SettingsControl.DESKTOP_ENTER_ADDRESS),
                ) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairedDesktopContent(
    desktop: PairedDesktop,
    state: DesktopAgentState,
    pairing: DesktopPairingUi,
    list: DesktopInstallationList,
    onRefresh: () -> Unit,
    onUnpair: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val report = state.report?.takeIf { it.pairingId == desktop.pairingId }
    val sortRequested = LocalSettingsControl.current == SettingsControl.DESKTOP_SORT
    val listState = rememberLazyListState()
    var sortTargetScrollHandled by rememberSaveable(desktop.pairingId) { mutableStateOf(false) }
    LaunchedEffect(sortRequested) {
        if (sortRequested) {
            if (!sortTargetScrollHandled) {
                listState.scrollToItem(1)
                sortTargetScrollHandled = true
            }
        } else {
            sortTargetScrollHandled = false
        }
    }
    var sortBySize by rememberSaveable(desktop.pairingId) { mutableStateOf(false) }
    val entries = remember(report, list.report, list.installations, sortBySize) {
        if (report == null || report != list.report) emptyList()
        else {
            val byName = compareBy<DesktopInstallation> { it.name == null }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name.orEmpty() }
                .thenBy { it.appId }
            val order = if (sortBySize) compareByDescending(DesktopInstallation::sizeBytes).then(byName) else byName
            list.installations.sortedWith(order)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp,
            bottom = 16.dp + LocalNavigationClearance.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                            Icon(TablerIcons.DeviceDesktop, null, Modifier.padding(10.dp).size(24.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(desktop.name, style = MaterialTheme.typography.titleMedium)
                            Text(desktop.address.authority, style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DesktopConnectionStatus(state.connection)
                        if (state.connection == AgentConnection.CONNECTED && state.supportsLaunch != null) {
                            Row(
                                modifier = Modifier.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(TablerIcons.PlayerPlay, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                                Text(
                                    stringResource(if (state.supportsLaunch) R.string.desktop_agent_launch_supported
                                        else R.string.desktop_agent_launch_unsupported),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val failure = pairing.error ?: if (state.connection == AgentConnection.AUTHENTICATION_FAILED) {
                        R.string.desktop_authentication_failed
                    } else {
                        null
                    }
                    failure?.let { Text(stringResource(it), color = colors.error, style = MaterialTheme.typography.bodySmall) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRefresh,
                            enabled = !pairing.busy && state.connection != AgentConnection.CHECKING,
                            modifier = Modifier.settingsControl(SettingsControl.DESKTOP_REFRESH),
                        ) {
                            Icon(TablerIcons.Refresh, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.desktop_refresh))
                        }
                        SettingsDestructiveAction(
                            stringResource(R.string.desktop_unpair),
                            !pairing.busy,
                            modifier = Modifier.settingsControl(SettingsControl.DESKTOP_UNPAIR),
                        ) { onUnpair() }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.desktop_installed_games), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                        if (report != null && report == list.report) {
                            Text(pluralStringResource(R.plurals.desktop_installation_count, entries.size, entries.size),
                                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    if (entries.size > 1) InstallationSortControl(sortBySize) { sortBySize = it }
                }
                if (sortRequested && entries.size <= 1) {
                    Text(
                        stringResource(R.string.desktop_sort_prerequisite),
                        Modifier.settingsControl(SettingsControl.DESKTOP_SORT),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                val subtitle = if (report == null) {
                    stringResource(R.string.desktop_no_report)
                } else {
                    stringResource(
                        if (state.connection == AgentConnection.CONNECTED) R.string.desktop_last_report else R.string.desktop_saved_report,
                        UiFormat.dateTime(report.confirmedAt),
                    )
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val note = when {
                    report == null -> null
                    report != list.report || list.findingDetails -> R.string.desktop_finding_games
                    entries.isEmpty() -> R.string.desktop_no_installations
                    else -> null
                }
                note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
            }
        }
        items(entries, key = { it.appId }) { entry ->
            ListItem(
                modifier = Modifier.clip(MaterialTheme.shapes.medium),
                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
                leadingContent = { GameIcon(entry.iconUrl, iconSize = 44.dp) },
                headlineContent = { Text(entry.name ?: stringResource(R.string.desktop_unknown_game)) },
                supportingContent = if (entry.name == null) {
                    { Text(stringResource(R.string.desktop_report_app_id, entry.appId)) }
                } else {
                    null
                },
                trailingContent = { Text(Formatter.formatShortFileSize(context, entry.sizeBytes)) },
            )
        }
    }
}

@Composable
private fun InstallationSortControl(bySize: Boolean, onSortChanged: (Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.settingsControl(SettingsControl.DESKTOP_SORT)) {
            Icon(TablerIcons.ArrowsSort, stringResource(R.string.desktop_sort_installations), Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(if (bySize) R.string.desktop_sort_size else R.string.desktop_sort_name))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((size, label) in listOf(
                false to R.string.desktop_sort_name_ascending,
                true to R.string.desktop_sort_size_descending,
            )) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        onSortChanged(size)
                        expanded = false
                    },
                    modifier = Modifier.semantics { selected = size == bySize },
                    trailingIcon = if (size == bySize) {
                        { Icon(TablerIcons.Check, contentDescription = null, Modifier.size(16.dp)) }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun DesktopConnectionStatus(connection: AgentConnection) {
    val colors = MaterialTheme.colorScheme
    val (label, icon) = when (connection) {
        AgentConnection.CHECKING -> R.string.desktop_status_checking to TablerIcons.Refresh
        AgentConnection.CONNECTED -> R.string.desktop_connected to TablerIcons.CircleCheck
        AgentConnection.UNCHECKED -> R.string.desktop_connection_unchecked to TablerIcons.Clock
        AgentConnection.UNREACHABLE -> R.string.desktop_status_unreachable to TablerIcons.AlertCircle
        AgentConnection.UNVERIFIED -> R.string.desktop_status_unverified to TablerIcons.AlertCircle
        AgentConnection.AUTHENTICATION_FAILED -> R.string.desktop_status_authentication_failed to TablerIcons.AlertCircle
        AgentConnection.REPORT_UNAVAILABLE -> R.string.desktop_status_report_unavailable to TablerIcons.AlertCircle
    }
    Surface(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.extraLarge,
        color = when (icon) {
            TablerIcons.CircleCheck -> colors.primaryContainer
            TablerIcons.AlertCircle -> colors.errorContainer
            else -> colors.surfaceContainerHighest
        },
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (connection == AgentConnection.CHECKING) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, null, Modifier.size(14.dp))
            }
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        }
    }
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

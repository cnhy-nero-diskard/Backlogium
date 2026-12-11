package com.example.backlogium.ui.gamedetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.agent.DesktopLaunchState
import com.example.backlogium.data.agent.LaunchAttempt
import com.example.backlogium.data.agent.LaunchAvailability
import com.example.backlogium.data.agent.LaunchPresence
import com.example.backlogium.data.agent.LaunchResponse
import compose.icons.TablerIcons
import compose.icons.tablericons.PlayerPlay

@Composable
internal fun DesktopLaunchControl(state: DesktopLaunchState, onCheck: () -> Unit, onLaunch: () -> Unit) {
    val available = state.availability == LaunchAvailability.READY
    val active = state.attempt?.active == true
    val availabilityMessage = when (state.availability) {
        LaunchAvailability.READY -> null
        LaunchAvailability.NOT_INSTALLED -> R.string.desktop_launch_not_installed
        LaunchAvailability.UNCHECKED -> R.string.desktop_launch_unchecked
        LaunchAvailability.CHECKING -> R.string.desktop_checking
        LaunchAvailability.REPORT_UNAVAILABLE -> R.string.desktop_report_unavailable
        LaunchAvailability.UNREACHABLE -> R.string.desktop_unreachable
        LaunchAvailability.UNVERIFIED -> R.string.desktop_unverified
        LaunchAvailability.AUTHENTICATION_FAILED -> R.string.desktop_authentication_failed
        LaunchAvailability.UPDATE_REQUIRED -> R.string.desktop_launch_update_required
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (available) {
            FilledTonalButton(onClick = onLaunch, enabled = !active, modifier = Modifier.fillMaxWidth()) {
                Icon(TablerIcons.PlayerPlay, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.desktop_launch_action))
            }
        } else if (!active) {
            availabilityMessage?.let { LaunchStatus(it) }
            if (state.availability != LaunchAvailability.NOT_INSTALLED &&
                state.availability != LaunchAvailability.CHECKING
            ) {
                TextButton(onClick = onCheck) { Text(stringResource(R.string.desktop_launch_check_again)) }
            }
        }
        when (val attempt = state.attempt) {
            null -> Unit
            LaunchAttempt.Sending -> LaunchStatus(R.string.desktop_launch_sending)
            LaunchAttempt.Unknown -> LaunchStatus(R.string.desktop_launch_unknown)
            is LaunchAttempt.Refused -> LaunchStatus(when (attempt.reason) {
                LaunchResponse.Refused.INVALID_REQUEST -> R.string.desktop_launch_refused_invalid
                LaunchResponse.Refused.NOT_INSTALLED -> R.string.desktop_launch_refused_not_installed
                LaunchResponse.Refused.INSTALLATION_UNAVAILABLE -> R.string.desktop_launch_refused_unavailable
                LaunchResponse.Refused.INVOCATION_FAILED -> R.string.desktop_launch_refused_invocation
                LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED -> R.string.desktop_launch_refused_authorization
            })
            is LaunchAttempt.Acknowledged -> when (attempt.presence) {
                null -> LaunchStatus(R.string.desktop_launch_checking_steam)
                else -> {
                    LaunchStatus(R.string.desktop_launch_requested)
                    LaunchStatus(when (attempt.presence) {
                        LaunchPresence.MATCH -> R.string.desktop_launch_steam_match
                        LaunchPresence.NO_MATCH -> R.string.desktop_launch_steam_no_match
                        LaunchPresence.NO_INTERNET -> R.string.desktop_launch_steam_no_internet
                        LaunchPresence.UNAVAILABLE -> R.string.desktop_launch_steam_unavailable
                    })
                }
            }
        }
    }
}

@Composable
private fun LaunchStatus(message: Int) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

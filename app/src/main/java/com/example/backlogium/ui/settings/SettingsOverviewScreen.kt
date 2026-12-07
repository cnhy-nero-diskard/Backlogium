package com.example.backlogium.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.BuildConfig
import com.example.backlogium.R
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowLeft
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.Search

@Composable
internal fun SettingsOverviewScreen(
    state: SettingsUiState,
    onSearch: () -> Unit = {},
    upgradeable: Boolean = !BuildConfig.DEBUG,
    onOpenUpdate: (String) -> Unit = {},
    onOpenGroup: (SettingsGroup) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_overview_title), Modifier.weight(1f).testTag("settings-overview-title"),
                style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = onSearch) {
                Icon(TablerIcons.Search, stringResource(R.string.settings_search))
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = LocalNavigationClearance.current)) {
            val update = state.appUpdateState.available
            if (upgradeable && update != null) {
                ListItem(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth().testTag("settings-update-banner")
                        .clickable(role = Role.Button) { onOpenUpdate(update.tag) },
                    headlineContent = { Text(stringResource(R.string.settings_update_banner)) },
                    supportingContent = { Text(stringResource(R.string.settings_update_version, update.versionName)) },
                    trailingContent = { Icon(TablerIcons.ChevronRight, null, Modifier.size(18.dp)) },
                    colors = ListItemDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        headlineColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        supportingColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        trailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
            var previousCategory: Int? = null
            for (group in SettingsGroup.entries) {
                if (group != SettingsGroup.STEAM_ACCOUNT && group.category == null) continue
                group.category?.let { category ->
                    if (category != previousCategory) {
                        HorizontalDivider()
                        Text(stringResource(category), Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp)
                            .semantics { heading() }, style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
                previousCategory = group.category
                SettingsPreferenceRow(stringResource(group.titleRes), group.icon, { onOpenGroup(group) },
                    group.status(state, upgradeable)?.resolveText(),
                    Modifier.testTag("settings-group-${group.route.substringAfterLast('/')}"))
            }
        }
    }
}

@Composable
internal fun SettingsPreferenceRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(TablerIcons.ChevronRight, null, Modifier.size(18.dp)) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
}

@Composable
internal fun SettingsLink(group: SettingsGroup, onClick: () -> Unit) =
    SettingsPreferenceRow(stringResource(group.titleRes), group.icon, onClick)

@Composable
internal fun SettingsHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings-back")) {
            Icon(TablerIcons.ArrowLeft, stringResource(R.string.settings_back_action))
        }
        Text(title, Modifier.testTag("settings-detail-title").semantics { heading() },
            style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun SettingsSwitch(label: String, checked: Boolean, modifier: Modifier = Modifier, onChanged: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(checked, role = Role.Switch, onValueChange = onChanged),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun SettingsDestructiveAction(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
        Text(label)
    }
}

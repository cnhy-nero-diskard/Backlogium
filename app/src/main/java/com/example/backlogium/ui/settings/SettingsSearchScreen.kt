package com.example.backlogium.ui.settings

import android.content.res.Resources
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.BuildConfig
import com.example.backlogium.R

internal data class SettingsSearchResult(val group: SettingsGroup, val section: SettingsSection?, val label: String)

/** Index only localized metadata. Runtime state selects eligible entries before text matching. */
internal fun searchSettings(
    resources: Resources,
    query: String,
    state: SettingsUiState,
    upgradeable: Boolean,
): List<SettingsSearchResult> {
    if (query.isBlank() || state.loading) return emptyList()
    val words = query.trim().split(Regex("\\s+"))
    fun matches(text: String) = words.all { text.contains(it, ignoreCase = true) }
    return buildList {
        for (group in SettingsGroup.entries) {
            val title = resources.getString(group.titleRes)
            val sections = SettingsSection.entries.filter { it.group == group && it.available(state, upgradeable) }
            if (group != SettingsGroup.CLOUD_HISTORY || sections.isNotEmpty()) {
                if (matches(title) && sections.none { resources.getString(it.titleRes).equals(title, true) }) {
                    add(SettingsSearchResult(group, null, title))
                }
            }
            for (section in sections) {
                val label = resources.getString(section.titleRes)
                if (matches("$label ${resources.getString(section.keywordsRes)}")) {
                    add(SettingsSearchResult(group, section, label))
                }
            }
        }
    }
}

@Composable
internal fun SettingsSearchScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onOpen: (SettingsGroup, SettingsSection?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val resources = LocalContext.current.resources
    val results = remember(query, state, LocalConfiguration.current) {
        searchSettings(resources, query, state, !BuildConfig.DEBUG)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        SettingsHeader(stringResource(R.string.settings_search), onBack)
        OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(stringResource(R.string.settings_search)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        if (query.isNotBlank() && results.isEmpty()) {
            Text(stringResource(if (state.loading) R.string.settings_summary_loading else R.string.settings_no_results),
                Modifier.padding(16.dp))
        }
        key(query) {
            LazyColumn(state = rememberLazyListState()) {
                items(results, key = { it.section?.name ?: it.group.route }) { result ->
                    SettingsPreferenceRow(result.label, result.group.icon, { onOpen(result.group, result.section) },
                        stringResource(result.group.titleRes).takeUnless { it == result.label })
                }
            }
        }
    }
}

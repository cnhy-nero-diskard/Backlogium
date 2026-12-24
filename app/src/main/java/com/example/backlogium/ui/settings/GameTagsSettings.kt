package com.example.backlogium.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.backlogium.R
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.util.UiFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class GameTagsState(
    val lookup: TagLookupStatus = TagLookupStatus(),
    /** Visible library games. */
    val games: Int = 0,
    /** Those that the chosen source has answered for. */
    val answered: Int = 0,
)

@HiltViewModel
internal class GameTagsViewModel @Inject constructor(
    private val tags: GameTagRepository,
    library: GameRepository,
) : ViewModel() {
    val state: StateFlow<GameTagsState?> = combine(tags.status, library.library) { lookup, games ->
        GameTagsState(lookup, games.size, games.count { it.tags?.source == lookup.source })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun choose(source: TagSource) {
        viewModelScope.launch { tags.choose(source) }
    }
}

@Composable
internal fun GameTagsSettings(viewModel: GameTagsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let { GameTagsContent(it, onChoose = viewModel::choose) }
}

/** Everything about game tags is chosen here. Each source explains itself before it is used. */
@Composable
internal fun GameTagsContent(state: GameTagsState, onChoose: (TagSource) -> Unit) {
    val source = state.lookup.source
    Text(stringResource(R.string.game_tags_intro), style = MaterialTheme.typography.bodyMedium)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TagSourceChoice(
            title = stringResource(R.string.game_tags_off),
            details = listOf(stringResource(R.string.game_tags_off_info)),
            selected = source == TagSource.OFF,
            onClick = { onChoose(TagSource.OFF) },
        )
        TagSourceChoice(
            title = stringResource(R.string.game_tags_steam),
            details = listOf(
                stringResource(R.string.game_tags_steam_judge), stringResource(R.string.game_tags_steam_sent),
            ),
            selected = source == TagSource.STEAM,
            onClick = { onChoose(TagSource.STEAM) },
        )
    }
    if (source != TagSource.OFF) TagLookupCard(state)
}

@Composable
private fun TagSourceChoice(title: String, details: List<String>, selected: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            // Choosing the current source again would only repeat its lookup.
            Modifier.fillMaxWidth()
                .selectable(selected, role = Role.RadioButton) { if (!selected) onClick() }
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected, onClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                for (detail in details) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TagLookupCard(state: GameTagsState) {
    val lookup = state.lookup
    Card(Modifier.fillMaxWidth().testTag("game-tags-status")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lookupMessage(state)?.let { message ->
                Text(
                    message.resolveText(),
                    // Progress changes too often to be read out each time.
                    Modifier.semantics {
                        if (lookup.work !is TagLookupWork.Running) liveRegion = LiveRegionMode.Polite
                    },
                    color = if (lookup.problem != null && lookup.work !is TagLookupWork.Running) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            (lookup.work as? TagLookupWork.Running)?.let { running ->
                if (running.total > 0) {
                    LinearProgressIndicator({ running.done.toFloat() / running.total }, Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (state.games > 0) {
                Text(
                    stringResource(R.string.game_tags_steam_answered, state.answered, state.games),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            lookup.lastLookupAt?.let {
                Text(
                    stringResource(R.string.game_tags_last_lookup, UiFormat.dateTime(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** What the lookup is doing, or null when it has finished and there is nothing to add. */
internal fun lookupMessage(state: GameTagsState): SettingsText? {
    val work = state.lookup.work
    return when {
        work is TagLookupWork.Running && work.total > 0 ->
            SettingsText(R.string.game_tags_running_progress, listOf(work.done, work.total))
        work is TagLookupWork.Running -> SettingsText(R.string.game_tags_running)
        state.lookup.problem == TagLookupResult.STEAM_UNREACHABLE -> SettingsText(R.string.game_tags_steam_unreachable)
        state.games == 0 -> SettingsText(R.string.game_tags_empty_library)
        work is TagLookupWork.Waiting -> SettingsText(R.string.game_tags_waiting)
        else -> null
    }
}

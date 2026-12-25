package com.example.backlogium.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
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
import com.example.backlogium.BuildConfig
import com.example.backlogium.R
import com.example.backlogium.data.repo.GameRepository
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.data.repo.JevRepository
import com.example.backlogium.domain.JevGames
import com.example.backlogium.domain.JevUsage
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.components.jevCostEstimate
import com.example.backlogium.ui.util.UiFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** The saved TypeSafe key in masked form, or null while Jev is not connected. */
    val jevKey: String? = null,
    val jevGames: JevGames = JevGames(),
    val jevSetup: JevSetup = JevSetup(),
    val jevUsage: JevUsage = JevUsage(),
) {
    /** Jev is chosen, but this device can no longer decrypt the key. Nothing goes on without a new one. */
    val isJevKeyMissing: Boolean get() = lookup.source == TagSource.JEV && jevKey == null
}

internal sealed interface GameTagsAction {
    /** Off and Steam take effect at once. Jev first leads to its key, then to its confirmation. */
    data class Choose(val source: TagSource) : GameTagsAction
    data object EnterKey : GameTagsAction
    data object CloseKey : GameTagsAction

    /** Not a data class, so that no message can contain the key. */
    class CheckKey(val key: String) : GameTagsAction
    data object TryAgain : GameTagsAction
    data object AskAgain : GameTagsAction

    /** The page itself states the number of games and the cost, so this needs no dialog. */
    data object GoOnAfterRestore : GameTagsAction
    data object Disconnect : GameTagsAction
    data object ConfirmDialog : GameTagsAction
    data object CloseDialog : GameTagsAction
}

@HiltViewModel
internal class GameTagsViewModel @Inject constructor(
    private val tags: GameTagRepository,
    private val jev: JevRepository,
    library: GameRepository,
) : ViewModel() {
    private val setup = MutableStateFlow(JevSetup())
    private var keyCheck: Job? = null

    val state: StateFlow<GameTagsState?> = combine(
        tags.status, library.library, combine(jev.maskedKey, jev.usage, ::Pair), jev.games, setup,
    ) { lookup, games, (jevKey, jevUsage), jevGames, setup ->
        val answered = games.count { it.tags?.source == lookup.source }
        GameTagsState(lookup, games.size, answered, jevKey, jevGames, setup, jevUsage)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun on(action: GameTagsAction) {
        when (action) {
            is GameTagsAction.Choose -> choose(action.source)
            GameTagsAction.EnterKey -> show(JevSetup(isEnteringKey = true))
            GameTagsAction.CloseKey, GameTagsAction.CloseDialog -> show(JevSetup())
            is GameTagsAction.CheckKey -> check(action.key)
            GameTagsAction.TryAgain -> viewModelScope.launch { tags.tryAgain() }
            GameTagsAction.AskAgain -> show(JevSetup(dialog = JevDialog.ASK_AGAIN))
            GameTagsAction.GoOnAfterRestore -> {
                val games = jevGames().due
                viewModelScope.launch { jev.goOnAfterRestore(confirmedGames = games) }
            }
            GameTagsAction.Disconnect -> show(JevSetup(dialog = JevDialog.DISCONNECT))
            GameTagsAction.ConfirmDialog -> {
                val confirmed = setup.value.dialog
                // A restore can add games after this. The player has only agreed to what the page says now.
                val games = jevGames()
                show(JevSetup())
                viewModelScope.launch {
                    when (confirmed) {
                        JevDialog.LOOK_UP -> tags.choose(TagSource.JEV, confirmedGames = games.due)
                        JevDialog.ASK_AGAIN -> jev.askAgainAboutAll(confirmedGames = games.answered + games.due)
                        JevDialog.DISCONNECT -> jev.disconnect()
                        null -> Unit
                    }
                }
            }
        }
    }

    private fun jevGames(): JevGames = state.value?.jevGames ?: JevGames()

    private fun choose(source: TagSource) = when {
        source != TagSource.JEV -> {
            show(JevSetup())
            viewModelScope.launch { tags.choose(source) }
            Unit
        }
        state.value?.jevKey == null -> show(JevSetup(isEnteringKey = true))
        else -> show(JevSetup(dialog = JevDialog.LOOK_UP))
    }

    private fun check(key: String) {
        // The player came here by choosing Jev, so its confirmation is next. A replaced key only goes on.
        val isNewChoice = state.value?.let { it.jevKey == null && !it.isJevKeyMissing } ?: true
        show(JevSetup(isEnteringKey = true, isChecking = true))
        keyCheck = viewModelScope.launch {
            val result = jev.connect(key)
            setup.value = when {
                result != JevKeyCheck.ACCEPTED -> JevSetup(isEnteringKey = true, check = result)
                isNewChoice -> JevSetup(check = result, dialog = JevDialog.LOOK_UP)
                else -> JevSetup(check = result)
            }
        }
    }

    /** Whatever the player does next, a key check that is still running must not get in its way. */
    private fun show(next: JevSetup) {
        keyCheck?.cancel()
        setup.value = next
    }
}

@Composable
internal fun GameTagsSettings(viewModel: GameTagsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Debug builds suggest the key from local.properties. In a release build it is empty.
    state?.let { GameTagsContent(it, if (it.jevKey == null) BuildConfig.JEV_API_KEY else "", viewModel::on) }
}

/** Everything about game tags is chosen here. Each source explains itself before it is used. */
@Composable
internal fun GameTagsContent(state: GameTagsState, initialKey: String = "", onAction: (GameTagsAction) -> Unit) {
    val source = state.lookup.source
    val onChoose = { chosen: TagSource -> onAction(GameTagsAction.Choose(chosen)) }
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
        TagSourceChoice(
            title = stringResource(R.string.game_tags_jev),
            details = listOf(
                stringResource(R.string.game_tags_jev_judge), stringResource(R.string.game_tags_jev_sent),
                stringResource(R.string.game_tags_jev_cost),
            ),
            selected = source == TagSource.JEV,
            onClick = { onChoose(TagSource.JEV) },
        )
    }
    // The first key belongs next to the choice that asks for it. Later the lookup matters more.
    val isSetUp = state.jevKey != null || state.isJevKeyMissing
    if (!isSetUp && state.jevSetup.isEnteringKey) JevConnectionCard(state, initialKey, onAction)
    if (source != TagSource.OFF) TagLookupCard(state, onAction)
    if (isSetUp) JevConnectionCard(state, initialKey, onAction)
    // The total stays after disconnecting.
    if (state.jevKey != null || state.jevUsage.allKeys.input > 0) JevUsageCard(state.jevUsage, state.jevKey != null)
    JevDialogs(state, onAction)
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
private fun TagLookupCard(state: GameTagsState, onAction: (GameTagsAction) -> Unit) {
    val lookup = state.lookup
    val isJev = lookup.source == TagSource.JEV
    val isRunning = lookup.work is TagLookupWork.Running
    val isKeyMissing = state.isJevKeyMissing
    val isRefused = lookup.problem?.needsPlayer == true
    val showsProblem = isKeyMissing || isRefused || lookup.problem != null && !lookup.isOnHold
    Card(Modifier.fillMaxWidth().testTag("game-tags-status")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lookupMessage(state)?.let { message ->
                Text(
                    message.resolveText(),
                    // Progress changes too often to be read out each time.
                    Modifier.semantics {
                        if (!isRunning) liveRegion = LiveRegionMode.Polite
                    },
                    color = if (showsProblem && !isRunning) {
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
            when {
                // Only a key helps, and it is entered below.
                isKeyMissing -> Unit
                isRefused -> OutlinedButton({ onAction(GameTagsAction.TryAgain) }) {
                    Text(stringResource(R.string.game_tags_try_again))
                }
                lookup.isOnHold -> {
                    Text(jevCostEstimate(state.jevGames.due), style = MaterialTheme.typography.bodyMedium)
                    Button({ onAction(GameTagsAction.GoOnAfterRestore) }) {
                        Text(stringResource(R.string.game_tags_look_up))
                    }
                }
            }
            if (state.games > 0) {
                Text(
                    pluralStringResource(
                        if (isJev) R.plurals.game_tags_jev_answered else R.plurals.game_tags_steam_answered,
                        state.games, state.answered, state.games,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val isDone =
                lookup.work is TagLookupWork.Idle && lookup.problem == null && !lookup.isOnHold && !isKeyMissing
            if (isJev && isDone && state.answered < state.games) {
                Text(stringResource(R.string.game_tags_jev_not_asked), style = MaterialTheme.typography.bodyMedium)
            }
            val unchanged = state.jevGames.unchanged
            if (isJev && unchanged > 0) {
                Text(
                    pluralStringResource(R.plurals.game_tags_jev_unchanged, unchanged, unchanged),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            // While a lookup is running, this would be the time of its latest answer.
            lookup.lastLookupAt?.takeIf { !isRunning }?.let {
                Text(
                    stringResource(R.string.game_tags_last_lookup, UiFormat.dateTime(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isJev && state.jevGames.answered > 0) {
                OutlinedButton(
                    onClick = { onAction(GameTagsAction.AskAgain) },
                    enabled = lookup.work is TagLookupWork.Idle && !lookup.needsPlayer && !isKeyMissing,
                ) { Text(stringResource(R.string.jev_again)) }
            }
        }
    }
}

/** What the lookup is doing, or null when it has finished and there is nothing to add. */
internal fun lookupMessage(state: GameTagsState): SettingsText? {
    val work = state.lookup.work
    val problem = problemText(state.lookup.problem)
    val isRefused = state.lookup.problem?.needsPlayer == true
    return when {
        state.isJevKeyMissing -> SettingsText(R.string.game_tags_jev_key_missing)
        // A refusal comes first, because agreeing to more lookups would not help. Other problems solve themselves.
        state.lookup.isOnHold && !isRefused -> SettingsText(R.string.game_tags_jev_on_hold)
        work is TagLookupWork.Running && work.total > 0 ->
            SettingsText(R.plurals.game_tags_running_progress, listOf(work.done, work.total), quantity = work.total)
        work is TagLookupWork.Running -> SettingsText(R.string.game_tags_running)
        problem != null -> SettingsText(problem)
        state.games == 0 -> SettingsText(R.string.game_tags_empty_library)
        work is TagLookupWork.Waiting -> SettingsText(R.string.game_tags_waiting)
        else -> null
    }
}

private fun problemText(problem: TagLookupResult?): Int? = when (problem) {
    TagLookupResult.STEAM_UNREACHABLE -> R.string.game_tags_steam_unreachable
    TagLookupResult.TYPESAFE_UNREACHABLE -> R.string.game_tags_typesafe_unreachable
    TagLookupResult.KEY_REJECTED -> R.string.game_tags_jev_key_rejected
    TagLookupResult.REFUSED -> R.string.game_tags_jev_refused
    TagLookupResult.FINISHED, TagLookupResult.STOPPED, null -> null
}

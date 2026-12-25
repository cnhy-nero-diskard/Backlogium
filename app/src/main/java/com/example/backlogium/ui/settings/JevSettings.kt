package com.example.backlogium.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.domain.JevCost
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.JevUsage
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.components.AskJevAgainDialog
import com.example.backlogium.ui.components.JevCostDialog
import com.example.backlogium.ui.components.jevCostText
import com.example.backlogium.ui.util.UiFormat

/** What the player is doing about Jev. No game is sent before a dialog about its cost is confirmed. */
internal data class JevSetup(
    val isEnteringKey: Boolean = false,
    val isChecking: Boolean = false,
    /** What became of the latest key, or null before a check. */
    val check: JevKeyCheck? = null,
    val dialog: JevDialog? = null,
)

internal enum class JevDialog { LOOK_UP, ASK_AGAIN, DISCONNECT }

/** The player's TypeSafe key: entering it, and once it is saved, replacing or deleting it. */
@Composable
internal fun JevConnectionCard(state: GameTagsState, initialKey: String, onAction: (GameTagsAction) -> Unit) {
    val setup = state.jevSetup
    Card(Modifier.fillMaxWidth().testTag("jev-connection")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (state.jevKey == null) R.string.jev_connect else R.string.jev_connected),
                style = MaterialTheme.typography.titleMedium,
            )
            // The key is long, and four dots say as much as sixty.
            state.jevKey?.let { Text(stringResource(R.string.jev_saved_key, it.takeLast(8))) }
            if (setup.isEnteringKey) {
                JevKeyForm(setup, initialKey, onAction)
            } else {
                if (setup.check == JevKeyCheck.ACCEPTED) {
                    Text(
                        stringResource(R.string.jev_key_accepted),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ onAction(GameTagsAction.EnterKey) }) {
                        Text(stringResource(if (state.jevKey == null) R.string.jev_enter_key else R.string.jev_replace_key))
                    }
                    SettingsDestructiveAction(stringResource(R.string.jev_disconnect), enabled = true) {
                        onAction(GameTagsAction.Disconnect)
                    }
                }
            }
        }
    }
}

/** The entered key is only remembered, because saved instance state could write it to storage. */
@Composable
private fun JevKeyForm(setup: JevSetup, initialKey: String, onAction: (GameTagsAction) -> Unit) {
    var key by remember { mutableStateOf(initialKey) }
    val focus = remember { FocusRequester() }
    val browser = LocalUriHandler.current
    val canCheck = key.isNotBlank() && !setup.isChecking
    val check = { if (canCheck) onAction(GameTagsAction.CheckKey(key)) }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Text(stringResource(R.string.jev_key_info), style = MaterialTheme.typography.bodyMedium)
    TextButton({ browser.openUri(JEV_KEYS_URL) }) { Text(stringResource(R.string.jev_get_key)) }
    OutlinedTextField(
        value = key,
        onValueChange = { key = it },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        readOnly = setup.isChecking,
        label = { Text(stringResource(R.string.jev_key)) },
        supportingText = keyProblem(setup.check)?.let { problem ->
            {
                Text(
                    stringResource(problem),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        // Only TypeSafe can say that a key is wrong.
        isError = setup.check == JevKeyCheck.REJECTED,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { check() }),
        singleLine = true,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(check, enabled = canCheck) {
            Text(stringResource(if (setup.isChecking) R.string.jev_checking else R.string.jev_check_key))
        }
        TextButton({ onAction(GameTagsAction.CloseKey) }) { Text(stringResource(R.string.jev_cancel)) }
    }
}

private fun keyProblem(check: JevKeyCheck?): Int? = when (check) {
    JevKeyCheck.REJECTED -> R.string.jev_key_rejected
    JevKeyCheck.UNREACHABLE -> R.string.jev_key_unchecked
    JevKeyCheck.NOT_SAVED -> R.string.jev_key_not_saved
    JevKeyCheck.ACCEPTED, null -> null
}

/** What Jev has used so far. Without a key, only the total means anything. */
@Composable
internal fun JevUsageCard(usage: JevUsage, hasKey: Boolean) {
    Card(Modifier.fillMaxWidth().testTag("jev-usage")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.jev_usage), style = MaterialTheme.typography.titleMedium)
            if (usage.allKeys.input == 0L) {
                Text(stringResource(R.string.jev_usage_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                if (hasKey) JevTokenCount(R.string.jev_usage_key, usage.currentKey)
                JevTokenCount(R.string.jev_usage_all, usage.allKeys)
            }
            Text(
                stringResource(R.string.jev_usage_info),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun JevTokenCount(@StringRes label: Int, tokens: JevTokens) {
    // A key from before the first count has no date yet.
    val since = tokens.since ?: return
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            stringResource(label, UiFormat.date(since)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.jev_usage_tokens, UiFormat.count(tokens.input), UiFormat.count(tokens.output)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (tokens.input > 0) {
            Text(
                stringResource(R.string.jev_usage_cost, jevCostText(JevCost.centsForTokens(tokens.input))),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
internal fun JevDialogs(state: GameTagsState, onAction: (GameTagsAction) -> Unit) {
    val confirm = { onAction(GameTagsAction.ConfirmDialog) }
    val dismiss = { onAction(GameTagsAction.CloseDialog) }
    when (state.jevSetup.dialog) {
        JevDialog.LOOK_UP -> JevCostDialog(
            title = stringResource(R.string.jev_look_up_title),
            games = state.jevGames.due,
            details = listOf(stringResource(R.string.jev_look_up_later), stringResource(R.string.jev_look_up_sent)),
            confirmLabel = stringResource(R.string.jev_look_up_confirm),
            onConfirm = confirm,
            onDismiss = dismiss,
        )
        JevDialog.ASK_AGAIN -> AskJevAgainDialog(
            title = stringResource(R.string.jev_again_title),
            games = state.jevGames.answered,
            onConfirm = confirm,
            onDismiss = dismiss,
        )
        JevDialog.DISCONNECT -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.jev_disconnect_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.jev_disconnect_info))
                    if (state.lookup.source == TagSource.JEV) Text(stringResource(R.string.jev_disconnect_off))
                }
            },
            confirmButton = {
                SettingsDestructiveAction(stringResource(R.string.jev_disconnect), enabled = true, onClick = confirm)
            },
            dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.jev_cancel)) } },
        )
        null -> Unit
    }
}

private const val JEV_KEYS_URL = "https://console.typesafe.ai/keys"

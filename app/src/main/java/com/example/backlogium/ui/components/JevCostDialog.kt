package com.example.backlogium.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.JevCost

/**
 * Comes before every request that Jev is asked about games, because the player's own credit pays for
 * it. Always gives the number of games and the cost. [details] are particular to the request.
 */
@Composable
internal fun JevCostDialog(
    title: String,
    games: Int,
    details: List<String>,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (games == 0) {
                    stringResource(R.string.jev_cost_nothing)
                } else {
                    val count = pluralStringResource(R.plurals.jev_games, games, games)
                    stringResource(R.string.jev_cost_estimate, count, jevCost(games))
                },
            )
            for (detail in details) Text(detail)
        }
    },
    confirmButton = { Button(onConfirm) { Text(confirmLabel) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.jev_cancel)) } },
)

@Composable
internal fun jevCost(games: Int): String {
    val cents = JevCost.cents(games)
    return if (cents <= 1) stringResource(R.string.jev_cost_small) else stringResource(R.string.jev_cost_cents, cents)
}

/** Promises nothing: asked twice with the same model and description, Jev changes few tags. */
@Composable
internal fun AskJevAgainDialog(title: String, games: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) = JevCostDialog(
    title = title,
    games = games,
    details = listOf(stringResource(R.string.jev_again_same), stringResource(R.string.jev_again_keep)),
    confirmLabel = stringResource(R.string.jev_again_confirm),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

package com.example.backlogium.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.XpAccounting
import com.example.backlogium.ui.util.UiFormat

@Composable
internal fun XpAttributionControl(label: String, accounting: XpAccounting) {
    var showDetails by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { showDetails = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
        Text(label)
    }
    if (accounting.updating) {
        Text(
            stringResource(R.string.xp_attribution_updating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text(stringResource(R.string.xp_attribution_title)) },
            text = {
                val undated = accounting.undated
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.xp_attribution_explanation))
                    Text(
                        stringResource(R.string.xp_attribution_undated_total, UiFormat.count(undated.totalXp)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(stringResource(R.string.xp_attribution_undated_play, UiFormat.count(undated.playtimeXp)))
                    Text(stringResource(R.string.xp_attribution_undated_unlocks, UiFormat.count(undated.achievementXp)))
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.activity_close)) }
            },
        )
    }
}

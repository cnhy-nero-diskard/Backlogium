package com.example.backlogium.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.DailyActivity
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.util.UiFormat
import kotlin.math.abs

@Composable
internal fun DailyActivityDetails(
    activity: DailyActivity,
    provenance: PlaytimeProvenance? = null,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.activity_measurement_help)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val visible = stringResource(R.string.activity_recorded_total, UiFormat.count(activity.recordedMinutes))
                if (provenance == null) Text(visible)
                else ProvenanceDisclosure(ProvenanceFigure.PLAYTIME, visible, evidence = provenance) { Text(visible) }
                val stored = activity.storedMinutes?.let { stringResource(R.string.activity_stored_total, UiFormat.count(it)) }
                if (stored == null) Text(stringResource(R.string.activity_stored_unavailable))
                else if (provenance == null) Text(stored)
                else ProvenanceDisclosure(ProvenanceFigure.STORED_PLAYTIME, stored) { Text(stored) }
                val focus = activity.storedFocusMinutes?.let { stringResource(R.string.activity_stored_focus_total, UiFormat.count(it)) }
                if (focus == null) Text(stringResource(R.string.activity_focus_unavailable))
                else if (provenance == null) Text(focus)
                else ProvenanceDisclosure(ProvenanceFigure.STORED_FOCUS, focus) { Text(focus) }
                val difference = activity.differenceMinutes
                if (difference != null && difference != 0L) {
                    val comparison = stringResource(
                        if (difference > 0) R.string.activity_credit_difference else R.string.activity_recorded_difference,
                        UiFormat.count(abs(difference)),
                    )
                    if (provenance == null) Text(comparison)
                    else ProvenanceDisclosure(ProvenanceFigure.DAILY_DIFFERENCE, comparison) { Text(comparison) }
                }
                if (activity.games.isEmpty() && activity.storedMinutes != null) {
                    Text(stringResource(R.string.activity_allocation_unavailable))
                }
                Text(stringResource(R.string.activity_measurement_explanation))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.activity_close)) } },
    )
}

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
                QualifiedText(ProvenanceFigure.PLAYTIME, visible, evidence = provenance)
                val stored = activity.storedMinutes?.let { stringResource(R.string.activity_stored_total, UiFormat.count(it)) }
                Text(stored ?: stringResource(R.string.activity_stored_unavailable))
                val focus = activity.storedFocusMinutes?.let { stringResource(R.string.activity_stored_focus_total, UiFormat.count(it)) }
                Text(focus ?: stringResource(R.string.activity_focus_unavailable))
                val difference = activity.differenceMinutes?.takeIf { it != 0L }
                if (difference != null) {
                    Text(stringResource(
                        if (difference > 0) R.string.activity_credit_difference else R.string.activity_recorded_difference,
                        UiFormat.count(abs(difference)),
                    ))
                }
                if (activity.games.isEmpty() && activity.storedMinutes != null) {
                    Text(stringResource(R.string.activity_allocation_unavailable))
                }
                Text(stringResource(R.string.activity_measurement_explanation))
                // This dialog is already the day's explanation action, so it hosts the provenance
                // sections itself rather than opening a second dialog from a marker.
                ProvenanceSections(dailyActivityProvenanceSections(activity, provenance))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.activity_close)) } },
    )
}

/** How the day's figures were recorded, listing only the figures the dialog shows. */
internal fun dailyActivityProvenanceSections(
    activity: DailyActivity,
    provenance: PlaytimeProvenance?,
): List<ProvenanceSection> = listOf(
    ProvenanceSection(
        R.string.provenance_section_recorded,
        buildList {
            add(ProvenanceEntry(ProvenanceFigure.PLAYTIME, provenance))
            if (activity.storedMinutes != null) add(ProvenanceEntry(ProvenanceFigure.STORED_PLAYTIME))
            if (activity.storedFocusMinutes != null) add(ProvenanceEntry(ProvenanceFigure.STORED_FOCUS))
            if ((activity.differenceMinutes ?: 0L) != 0L) add(ProvenanceEntry(ProvenanceFigure.DAILY_DIFFERENCE))
        },
    ),
)

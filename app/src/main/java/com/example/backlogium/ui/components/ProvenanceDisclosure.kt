package com.example.backlogium.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Help

/** The text and the reading order stay the same when animations are disabled. */
@Composable
internal fun ProvenanceDisclosure(
    figure: ProvenanceFigure,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
    details: List<String> = emptyList(),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val description = value?.let { stringResource(R.string.provenance_accessibility, title, it) } ?: title
    ProvenanceDisclosureLayout(figure, title, description, qualifier, evidence, details) { action, marker ->
        Column(modifier.then(action), verticalArrangement = Arrangement.Center) {
            content()
            marker?.invoke()
        }
    }
}

/** Attach the explanation to an existing figure while placing the visible label in its layout. */
@Composable
internal fun ProvenanceDisclosureLayout(
    figure: ProvenanceFigure?,
    title: String,
    description: String? = null,
    qualifier: String? = null,
    evidence: PlaytimeProvenance? = null,
    details: List<String> = emptyList(),
    layout: @Composable (Modifier, (@Composable () -> Unit)?) -> Unit,
) {
    if (figure == null) {
        layout(Modifier.semantics(mergeDescendants = true) { }, null)
        return
    }
    val classification = stringResource(figure.label)
    val source = qualifier ?: figure.qualifier?.let { stringResource(it) }
    val estimate = evidence?.estimatedMinutes?.takeIf { it > 0 }?.let {
        stringResource(R.string.analytics_estimated_portion, UiFormat.localizedMinutes(it))
    }
    val marker = listOfNotNull(classification, source, estimate).reduce { first, next ->
        stringResource(R.string.provenance_marker, first, next)
    }
    val action = stringResource(R.string.provenance_action, title)
    var expanded by rememberSaveable(figure, title) { mutableStateOf(false) }
    layout(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = action) { expanded = true }
            .semantics {
                if (description != null) contentDescription = description
                stateDescription = marker
            },
    ) {
        Row(
            modifier = Modifier.clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TablerIcons.Help, contentDescription = null, modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary)
            Text(marker, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(title) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(marker, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(figure.explanation))
                    evidence?.let { playtimeEvidenceDetails(it) }.orEmpty().forEach { Text(it) }
                    details.forEach { Text(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.provenance_close)) }
            },
        )
    }
}

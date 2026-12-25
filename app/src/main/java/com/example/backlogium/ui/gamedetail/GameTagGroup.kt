package com.example.backlogium.ui.gamedetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource

/**
 * The tags the chosen source reported for this game, strongest first. Tags that only follow from
 * another one help filters and comparisons, and are not claimed here. Without tags there is no group.
 */
@Composable
internal fun GameTagGroup(tags: GameTags) {
    val labels = tags.reported.map { it.label }
    if (labels.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    // A single leftover tag takes less room than the action that would reveal it.
    val hidden = (labels.size - COMPACT_TAGS).takeIf { it > 1 } ?: 0
    DetailGroupLabel(stringResource(R.string.detail_tags))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(
                if (tags.source == TagSource.JEV) R.string.detail_tags_by_jev else R.string.detail_tags_by_steam,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LabelTiles(if (expanded) labels else labels.dropLast(hidden))
    }
    if (hidden == 0) return
    val state = stringResource(if (expanded) R.string.detail_tags_expanded else R.string.detail_tags_collapsed)
    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.semantics { stateDescription = state },
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        Text(
            if (expanded) stringResource(R.string.detail_tags_show_fewer)
            else stringResource(R.string.detail_tags_show_more, hidden),
        )
    }
}

private const val COMPACT_TAGS = 6

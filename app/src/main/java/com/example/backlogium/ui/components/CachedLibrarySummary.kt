package com.example.backlogium.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.repo.CachedLibraryCounts

@Composable
internal fun CachedLibrarySummary(counts: CachedLibraryCounts, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.cached_library_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = pluralStringResource(R.plurals.cached_library_entries, counts.cached, counts.cached),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.cached_library_visibility, counts.visible, counts.hidden),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.cached_library_scope),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

package com.example.backlogium.ui.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewSheet(state: InstalledReleaseUiState, onAcknowledge: () -> Unit) {
    val tag = state.tag ?: return
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(
        onDismissRequest = onAcknowledge,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.whats_new_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.settings_update_version, tag.removePrefix("v")),
                style = MaterialTheme.typography.titleMedium,
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.notes == null) Text(stringResource(R.string.whats_new_loading))
                else ReleaseNotesContent(state.notes, uriHandler)
            }
            Button(onClick = onAcknowledge, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.whats_new_done))
            }
        }
    }
}

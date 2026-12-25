package com.example.backlogium.ui.gamedetail

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.R
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.JevRepository
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagRenewal
import com.example.backlogium.domain.TagSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Asks Jev for a new answer about the open game. */
@HiltViewModel
internal class JevAgainViewModel @Inject constructor(
    tags: GameTagRepository,
    private val jev: JevRepository,
) : ViewModel() {
    /** Jev is not asked about anything until the player acts on the Game tags page, for example to enter a key. */
    val isStopped: StateFlow<Boolean> =
        combine(tags.status, jev.maskedKey) { status, key -> status.needsPlayer || key == null }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun ask(appId: Long) {
        viewModelScope.launch { jev.askAgain(appId) }
    }
}

/** What the banner menu offers about Jev, or null when there is no earlier answer to replace. */
internal data class JevAgainOffer(val isWaiting: Boolean, val isStopped: Boolean)

internal fun jevAgainOffer(tags: GameTags?, isStopped: Boolean): JevAgainOffer? =
    tags?.takeIf { it.source == TagSource.JEV }
        ?.let { JevAgainOffer(isWaiting = it.renewal == TagRenewal.WAITING, isStopped = isStopped) }

/**
 * Follows a request for a new answer. New tags are often the same as before, and a game without
 * tags shows no group at all, so without this nothing would tell the player that Jev has answered.
 * The outcome is only reported to a visit that saw the request waiting.
 */
@Composable
internal fun JevAgainNote(tags: GameTags) {
    if (tags.source != TagSource.JEV) return
    val isWaiting = tags.renewal == TagRenewal.WAITING
    var sawRequest by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isWaiting) { if (isWaiting) sawRequest = true }
    val note = when {
        isWaiting -> R.string.detail_jev_note_waiting
        !sawRequest -> return
        tags.renewal == TagRenewal.NO_NEW_ANSWER -> R.string.detail_jev_note_unchanged
        else -> R.string.detail_jev_note_answered
    }
    Text(
        stringResource(note),
        Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

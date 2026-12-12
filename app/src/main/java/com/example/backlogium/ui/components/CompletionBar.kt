package com.example.backlogium.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.example.backlogium.gamification.Gamification
import com.example.backlogium.ui.theme.overrunExcess

/**
 * Playtime against the HowLongToBeat Completionist length, shared by the Library row and game detail.
 *
 * Past the completion length the bar **rescales** rather than sitting pinned at 100%, which said
 * nothing about how far past you were. The whole bar becomes your playtime: the HowLongToBeat
 * length keeps the accent gold, and the excess beyond it fills the rest in a darker, redder shade
 * of that same gold. So the bar stays full — no empty track — and the gold segment shrinking is
 * exactly the "how far past am I" signal. Callers with an accurate adjacent caption can mark the
 * visual segment as decorative rather than exposing its fraction as completion progress.
 */
@Composable
internal fun CompletionBar(
    playtimeMinutes: Int,
    completionistMinutes: Int,
    modifier: Modifier = Modifier,
    decorative: Boolean = false,
) {
    val overrun = isPastCompletion(playtimeMinutes, completionistMinutes)
    val fraction = if (overrun) {
        // Bar spans the playtime; the gold portion is the completion length's share of it.
        completionistMinutes.toFloat() / playtimeMinutes.toFloat()
    } else {
        Gamification.goalProgress(playtimeMinutes, completionistMinutes).fraction.toFloat()
    }
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.fillMaxWidth().then(
            if (decorative) Modifier.clearAndSetSemantics {} else Modifier,
        ),
        // Under the length, the track is "still to play" and keeps its default treatment. Past it,
        // the track *is* the excess, so it takes the overrun color instead.
        trackColor = if (overrun) {
            MaterialTheme.colorScheme.overrunExcess
        } else {
            ProgressIndicatorDefaults.linearTrackColor
        },
    )
}

internal fun isPastCompletion(playtimeMinutes: Int, completionistMinutes: Int): Boolean =
    completionistMinutes > 0 && playtimeMinutes > completionistMinutes

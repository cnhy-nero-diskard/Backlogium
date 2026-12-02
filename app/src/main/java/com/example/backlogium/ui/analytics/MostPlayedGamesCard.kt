package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun MostPlayedGamesCard(state: AnalyticsUiState, scope: String) {
    val locale = Locale.getDefault()
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val games = state.topGames.associateBy { it.appId }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.analytics_most_played),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(scope, style = MaterialTheme.typography.bodySmall)
            if (state.playMix.isEmpty()) {
                Text(stringResource(R.string.analytics_genre_empty), style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val style = MaterialTheme.typography.labelMedium
                Text(stringResource(R.string.analytics_rank_game), Modifier.weight(5f), style = style)
                Text(stringResource(R.string.analytics_rank_playtime), Modifier.weight(2.5f), style = style, textAlign = TextAlign.End)
                val basis = stringResource(R.string.analytics_share_basis)
                Text(stringResource(R.string.analytics_rank_share), Modifier.weight(1.5f)
                    .semantics { contentDescription = basis }, style = style, textAlign = TextAlign.End)
            }
            state.playMix.forEach { share ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val game = games[share.appId]
                val name = when {
                    game != null -> game.name
                    share.appId != null -> stringResource(R.string.analytics_unknown_game, share.appId.toString())
                    else -> stringResource(R.string.analytics_remaining_games)
                }
                Row(
                    Modifier.fillMaxWidth().testTag("analytics-rank-${share.appId ?: "remaining"}")
                        .semantics(mergeDescendants = true) { },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Row(
                        Modifier.weight(5f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (share.appId != null) GameIcon(iconUrl = game?.iconUrl.orEmpty(), iconSize = 24.dp)
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyMedium)
                            if (game?.isFamilyShared == true) {
                                Text(stringResource(R.string.analytics_family_sharing), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text(
                        UiFormat.count(share.minutes), Modifier.weight(2.5f),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
                    )
                    Text(
                        percent.format(share.percent / 100), Modifier.weight(1.5f),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
                    )
                }
                val estimatedShares = if (share.appId == null) {
                    state.estimatedSharesByGame.filterKeys { it !in games }.values.flatten()
                } else state.estimatedSharesByGame[share.appId].orEmpty()
                val estimated = game?.estimatedMinutes?.toLong() ?: estimatedShares.sumOf { it.shareMinutes.toLong() }
                if (estimated > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (estimated == share.minutes) stringResource(R.string.analytics_estimated_label)
                            else stringResource(R.string.analytics_estimated_portion, UiFormat.localizedMinutes(estimated)),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        if (estimatedShares.isNotEmpty()) {
                            RecoveryExplanationControl(estimatedShares,
                                Modifier.testTag("analytics-rank-estimate-${share.appId ?: "remaining"}"))
                        }
                    }
                }
            }
        }
    }
}

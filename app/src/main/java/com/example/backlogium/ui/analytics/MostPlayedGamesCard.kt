package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ChartBar
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun MostPlayedGamesCard(state: AnalyticsUiState, scope: String) {
    val locale = Locale.getDefault()
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val games = state.topGames.associateBy { it.appId }
    val showHelpColumn = state.estimatedSharesByGame.values.any { it.isNotEmpty() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            AnalyticsCardTitle(stringResource(R.string.analytics_most_played), TablerIcons.ChartBar)
            AnalyticsDetailNote(scope)
            if (state.playMix.isEmpty()) {
                AnalyticsDetailNote(stringResource(R.string.analytics_genre_empty))
                return@Column
            }
            val rows = state.playMix.map { share ->
                Triple(share, UiFormat.count(share.minutes), percent.format(share.percent / 100))
            }
            val minutesHeading = stringResource(R.string.analytics_rank_playtime)
            val shareHeading = stringResource(R.string.analytics_rank_share)
            val headerStyle = MaterialTheme.typography.labelMedium
            val shareStyle = MaterialTheme.typography.bodyMedium
            val minutesStyle = shareStyle.copy(fontWeight = FontWeight.SemiBold)
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val minutesWidth = with(density) {
                maxOf(
                    measurer.measure(minutesHeading, headerStyle).size.width,
                    rows.maxOf { (_, minutes) -> measurer.measure(minutes, minutesStyle).size.width },
                ).toDp()
            }
            val shareWidth = with(density) {
                maxOf(
                    measurer.measure(shareHeading, headerStyle).size.width,
                    rows.maxOf { (_, _, share) -> measurer.measure(share, shareStyle).size.width },
                ).toDp()
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Spacer(Modifier.weight(1f))
                Text(minutesHeading, Modifier.width(minutesWidth), style = headerStyle, textAlign = TextAlign.End)
                val basis = stringResource(R.string.analytics_share_basis)
                Text(shareHeading, Modifier.width(shareWidth)
                    .semantics { contentDescription = basis }, style = headerStyle, textAlign = TextAlign.End)
                if (showHelpColumn) Spacer(Modifier.width(48.dp))
            }
            rows.forEach { (share, minutesText, shareText) ->
                HorizontalDivider()
                val game = games[share.appId]
                val name = when {
                    game != null -> game.name
                    share.appId != null -> stringResource(R.string.analytics_unknown_game, share.appId.toString())
                    else -> stringResource(R.string.analytics_remaining_games)
                }
                val estimatedShares = if (share.appId == null) {
                    state.estimatedSharesByGame.filterKeys { it !in games }.values.flatten()
                } else state.estimatedSharesByGame[share.appId].orEmpty()
                val estimated = game?.estimatedMinutes?.toLong() ?: estimatedShares.sumOf { it.shareMinutes.toLong() }
                Row(
                    Modifier.fillMaxWidth().testTag("analytics-rank-${share.appId ?: "remaining"}")
                        .semantics(mergeDescendants = true) { },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (share.appId != null) GameIcon(iconUrl = game?.iconUrl.orEmpty(), iconSize = 24.dp)
                        else Spacer(Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyMedium)
                            if (game?.isFamilyShared == true) {
                                AnalyticsDetailNote(stringResource(R.string.analytics_family_sharing))
                            }
                            if (estimated > 0) {
                                AnalyticsDetailNote(
                                    if (estimated == share.minutes) stringResource(R.string.analytics_estimated_label)
                                    else stringResource(R.string.analytics_estimated_portion, UiFormat.localizedMinutes(estimated)),
                                )
                            }
                        }
                    }
                    Text(
                        minutesText, Modifier.width(minutesWidth).padding(vertical = 4.dp),
                        style = minutesStyle, textAlign = TextAlign.End,
                    )
                    Text(
                        shareText, Modifier.width(shareWidth).padding(vertical = 4.dp),
                        style = shareStyle, textAlign = TextAlign.End,
                    )
                    if (estimated > 0 && estimatedShares.isNotEmpty()) {
                        RecoveryExplanationControl(
                            estimatedShares, Modifier.testTag("analytics-rank-estimate-${share.appId ?: "remaining"}"),
                        )
                    } else if (showHelpColumn) {
                        Spacer(Modifier.width(48.dp))
                    }
                }
            }
        }
    }
}

package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.domain.sumProvenance
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.Dots
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun MostPlayedGamesCard(state: AnalyticsUiState) {
    val locale = Locale.getDefault()
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val games = state.topGames.associateBy { it.appId }
    val rows = state.playMix.map { share ->
        Triple(share, UiFormat.minutes(share.minutes), percent.format(share.percent / 100))
    }
    val colors = MaterialTheme.colorScheme
    val amountStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val shareStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val minutesWidth = with(density) {
        (rows.maxOfOrNull { (_, amount) -> measurer.measure(amount, amountStyle).size.width } ?: 0).toDp()
    }
    val shareWidth = with(density) {
        (rows.maxOfOrNull { (_, _, share) -> measurer.measure(share, shareStyle).size.width } ?: 0).toDp()
    }

    AnalyticsPanel {
        AnalyticsCardTitle(stringResource(R.string.analytics_most_played), TablerIcons.DeviceGamepad)
        ProvenanceDisclosure(ProvenanceFigure.PLAY_MIX, stringResource(R.string.analytics_most_played)) {
            AnalyticsDetailNote(stringResource(R.string.analytics_share_basis))
        }
        rows.forEachIndexed { index, (share, minutesText, shareText) ->
            if (index > 0) HorizontalDivider(color = colors.surfaceVariant)
            val game = games[share.appId]
            val name = when {
                game != null -> game.name
                share.appId != null -> stringResource(R.string.analytics_unknown_game, share.appId.toString())
                else -> stringResource(R.string.analytics_remaining_games)
            }
            val estimatedShares = if (share.appId == null) {
                state.estimatedSharesByGame.filterKeys { it !in games }.values.flatten()
            } else state.estimatedSharesByGame[share.appId].orEmpty()
            val evidence = when {
                game != null -> game.provenance
                share.appId == null && state.provenanceByGame.isNotEmpty() ->
                    state.provenanceByGame.filterKeys { it !in games }.values.sumProvenance()
                else -> PlaytimeProvenance(estimatedMinutes = estimatedShares.sumOf { it.shareMinutes.toLong() })
            }
            val estimated = evidence.estimatedMinutes
            val fraction = (share.percent / 100).toFloat()
            val estimatedFraction = if (share.minutes > 0) fraction * estimated / share.minutes else 0f
            Column(
                Modifier.fillMaxWidth().testTag("analytics-rank-${share.appId ?: "remaining"}")
                    .semantics(mergeDescendants = true) { },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (share.appId != null) GameIcon(iconUrl = game?.iconUrl.orEmpty(), iconSize = 32.dp)
                    else Icon(TablerIcons.Dots, contentDescription = null, modifier = Modifier.size(32.dp), tint = colors.onSurfaceVariant)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        if (game?.isFamilyShared == true) AnalyticsDetailNote(stringResource(R.string.analytics_family_sharing))
                    }
                    if (estimatedShares.isNotEmpty()) {
                        RecoveryExplanationControl(
                            estimatedShares,
                            Modifier.testTag("analytics-rank-estimate-${share.appId ?: "remaining"}"),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnalyticsMeter(fraction, Modifier.weight(1f), estimated = estimatedFraction)
                    Text(minutesText, Modifier.width(minutesWidth), style = amountStyle, textAlign = TextAlign.End)
                    Text(shareText, Modifier.width(shareWidth), style = shareStyle,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.End)
                }
                ProvenanceDisclosure(ProvenanceFigure.PLAYTIME, name, value = minutesText, evidence = evidence)
            }
        }
    }
}

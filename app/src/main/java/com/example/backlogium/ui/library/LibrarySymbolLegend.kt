package com.example.backlogium.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.GameRecencyState
import com.example.backlogium.ui.components.RecencyBadge
import com.example.backlogium.ui.components.accessibilityLabelRes
import com.example.backlogium.ui.theme.overrunExcess
import compose.icons.TablerIcons
import compose.icons.tablericons.AlertCircle
import compose.icons.tablericons.Bolt
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.CircleDashed
import compose.icons.tablericons.CircleX
import compose.icons.tablericons.Clock
import compose.icons.tablericons.Help
import compose.icons.tablericons.Percentage
import compose.icons.tablericons.TrendingUp
import compose.icons.tablericons.Trophy

/**
 * One glyph per HowLongToBeat state, shared by the row badge and the legend so the two cannot
 * drift. The shapes differ, not only the tints: at 10dp on a game icon, four tints of one clock
 * were the only thing telling matched, review, no-match and failed apart.
 */
internal object HltbGlyphs {
    val Matched: ImageVector get() = TablerIcons.Clock
    val NeedsReview: ImageVector get() = TablerIcons.Help
    val NoMatch: ImageVector get() = TablerIcons.CircleDashed
    val Failed: ImageVector get() = TablerIcons.CircleX
    val NotCovered: ImageVector get() = TablerIcons.AlertCircle
}

/**
 * The key to the glyphs and percentages on Library rows and tiles. Collapsed until asked for: it
 * answers a question, it is not an introduction. Each glyph is tinted as it is on a row.
 */
@Composable
internal fun LibrarySymbolLegend() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.library_legend_expanded else R.string.library_legend_collapsed)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.semantics { stateDescription = state },
            // Starts where the sheet's title and the legend rows do.
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            Text(stringResource(R.string.library_legend_title))
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
        if (!expanded) return@Column

        val colors = MaterialTheme.colorScheme
        val faded = colors.onSurfaceVariant.copy(alpha = 0.35f)
        Text(
            stringResource(R.string.library_legend_hltb),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        LegendRow(TablerIcons.Percentage, colors.onSurfaceVariant, R.string.library_legend_percent)
        LegendRow(TablerIcons.TrendingUp, colors.overrunExcess, R.string.library_legend_overrun)
        LegendRow(TablerIcons.Bolt, colors.onSurfaceVariant, R.string.library_legend_xp)
        LegendRow(TablerIcons.Trophy, colors.onSurfaceVariant, R.string.library_legend_achievements)
        LegendRow(HltbGlyphs.Matched, colors.primary, R.string.library_legend_matched)
        LegendRow(HltbGlyphs.NeedsReview, colors.tertiary, R.string.library_legend_needs_review)
        LegendRow(HltbGlyphs.NoMatch, faded, R.string.library_legend_no_match)
        LegendRow(HltbGlyphs.Failed, colors.error, R.string.library_legend_failed)
        LegendRow(HltbGlyphs.NotCovered, faded, R.string.library_legend_not_covered)
        GameRecencyState.entries.forEach { state ->
            LegendRow(stringResource(state.accessibilityLabelRes)) { // The row text already names the state.
                RecencyBadge(state = state, size = 20.dp, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
private fun LegendRow(icon: ImageVector, tint: Color, label: Int) {
    LegendRow(stringResource(label)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LegendRow(text: String, symbol: @Composable () -> Unit) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        symbol()
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

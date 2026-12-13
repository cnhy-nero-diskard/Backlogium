package com.example.backlogium.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.theme.achievementProgress
import compose.icons.TablerIcons
import compose.icons.tablericons.Trophy

@Composable
internal fun AchievementProgressBadge(
    unlocked: Int?,
    total: Int?,
    modifier: Modifier = Modifier,
    showInlineTrack: Boolean = true,
) {
    if (unlocked == null || total == null || total <= 0) return
    val colors = MaterialTheme.colorScheme
    if (unlocked == total) {
        val description = stringResource(R.string.library_completed_percent)
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(6.dp))
                .background(colors.primary)
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(TablerIcons.Trophy, null, Modifier.size(14.dp), tint = colors.onPrimary)
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.library_achievement_percent),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
        return
    }

    val fraction = achievementFraction(unlocked, total)
    val description = stringResource(R.string.library_achievements_unlocked, unlocked, total)
    Column(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(TablerIcons.Trophy, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.library_achievement_value, unlocked, total),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showInlineTrack) {
            Box(
                Modifier
                    .padding(start = 18.dp, top = 2.dp)
                    .size(width = 44.dp, height = 6.dp)
                    .border(1.dp, colors.outline)
                    .padding(1.dp),
            ) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.achievementProgress))
            }
        }
    }
}

/** The trophy badge provides the accessibility label and progress semantics for this track. */
@Composable
internal fun AchievementProgressBar(unlocked: Int?, total: Int?, modifier: Modifier = Modifier) {
    if (unlocked == null || total == null || total <= 0 || unlocked == total) return
    val fraction = achievementFraction(unlocked, total)
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
        color = MaterialTheme.colorScheme.achievementProgress,
    )
}

private fun achievementFraction(unlocked: Int, total: Int): Float =
    (unlocked.toFloat() / total).coerceIn(0f, 1f)

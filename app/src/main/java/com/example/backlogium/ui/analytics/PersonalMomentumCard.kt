package com.example.backlogium.ui.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.FigureQualifier
import com.example.backlogium.ui.components.QualifiedFigure
import com.example.backlogium.ui.components.QualifiedText
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.domain.MomentumAvailability
import com.example.backlogium.domain.MomentumCandidate
import com.example.backlogium.domain.MomentumKind
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.Help
import compose.icons.tablericons.TrendingUp
import java.text.NumberFormat
import java.time.LocalDate

@Composable
internal fun PersonalMomentumCard(state: MomentumUiState, onOpenGame: (Long) -> Unit) {
    val result = state.read.result
    var explain by rememberSaveable(state.read.key?.accountId) { mutableStateOf(false) }
    AnalyticsPanel(Modifier.testTag("personal-momentum")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AnalyticsCardTitle(stringResource(R.string.momentum_title), TablerIcons.TrendingUp, Modifier.weight(1f))
            IconButton(onClick = { explain = true }) {
                Icon(TablerIcons.Help, stringResource(R.string.momentum_explain), Modifier.size(20.dp))
            }
        }
        if (state.read.updating || result == null) {
            Text(
                stringResource(R.string.momentum_updating),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (result != null) {
            val weeks = result.weeks
            val showYear = weeks.baselineStart.year != result.key.today.year
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MomentumDates(
                    stringResource(R.string.momentum_baseline_dates), weeks.baselineStart, weeks.baselineEnd,
                    showYear, Modifier.weight(1f).testTag("momentum-baseline-dates"),
                )
                MomentumDates(
                    stringResource(R.string.momentum_current_dates), weeks.currentStart, weeks.currentEnd,
                    showYear, Modifier.weight(1f).testTag("momentum-current-dates"),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.momentum_scope), Modifier.testTag("momentum-scope"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.momentum_tracking_gaps), Modifier.testTag("momentum-tracking-caveat"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (result.availability) {
                MomentumAvailability.LEARNING -> AnalyticsDetailNote(stringResource(R.string.momentum_learning))
                MomentumAvailability.EMPTY_LIBRARY -> AnalyticsDetailNote(stringResource(R.string.momentum_empty))
                MomentumAvailability.NO_INCREASE -> AnalyticsDetailNote(stringResource(R.string.momentum_no_increase))
                MomentumAvailability.CANDIDATES -> {
                    for (kind in MomentumKind.entries) {
                        val rows = result.candidates.filter { it.kind == kind }
                        if (rows.isNotEmpty()) {
                            val label = if (kind == MomentumKind.GROWTH) R.string.momentum_growth_group else R.string.momentum_new_group
                            AnalyticsDetailSection(stringResource(label)) {
                                Column { rows.forEach { row -> MomentumRow(row, onOpenGame) } }
                            }
                        }
                    }
                }
            }
        }
        if (state.detailUnavailable) Text(
            stringResource(R.string.momentum_unavailable),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (explain) MomentumExplanation { explain = false }
}

@Composable
private fun MomentumDates(label: String, start: LocalDate, end: LocalDate, showYear: Boolean, modifier: Modifier) {
    val fullDates = UiFormat.dateRange(start, end)
    Column(modifier.semantics(mergeDescendants = true) { }) {
        AnalyticsDetailNote(label)
        Text(
            if (showYear) fullDates else UiFormat.dateRange(start, end, includeYear = false),
            Modifier.clearAndSetSemantics { text = AnnotatedString(fullDates) },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun MomentumRow(row: MomentumCandidate, onOpenGame: (Long) -> Unit) {
    val openLabel = stringResource(R.string.momentum_open_game, row.game.name)
    val growth = if (row.kind == MomentumKind.GROWTH) {
        NumberFormat.getPercentInstance().apply { maximumFractionDigits = 0 }
            .format(row.additionalMinutes.toDouble() / row.baselineMinutes)
    } else null
    val amounts = stringResource(
        R.string.momentum_recorded_amounts, UiFormat.localizedMinutes(row.baselineMinutes), UiFormat.localizedMinutes(row.currentMinutes),
    )
    val reason = if (growth != null) {
        stringResource(R.string.momentum_growth_reason, UiFormat.localizedMinutes(row.additionalMinutes), growth)
    } else stringResource(R.string.momentum_new_reason)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("momentum-open-${row.game.appId}")
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) { onOpenGame(row.game.appId) }
            .semantics {
                contentDescription = openLabel
                stateDescription = "$amounts $reason"
            }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameIcon(row.game.iconUrl, iconSize = 28.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            Text(row.game.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.momentum_minutes_change, UiFormat.count(row.baselineMinutes), UiFormat.count(row.currentMinutes)),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (growth != null) Text(
                    stringResource(R.string.momentum_minutes_gained, UiFormat.count(row.additionalMinutes)),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Icon(
            TablerIcons.ChevronRight, contentDescription = null, Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MomentumExplanation(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.momentum_explain), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AnalyticsDetailSection(stringResource(R.string.momentum_count_title)) {
                    AnalyticsDetailNote(stringResource(R.string.momentum_count_note))
                    AnalyticsDetailNote(stringResource(R.string.momentum_history_note))
                    AnalyticsDetailNote(stringResource(R.string.momentum_tracking_gaps))
                }
                AnalyticsDetailSection(stringResource(R.string.momentum_include_title)) {
                    AnalyticsDetailRow(stringResource(R.string.momentum_recent_week), stringResource(R.string.momentum_recent_minimum))
                    AnalyticsDetailRow(
                        stringResource(R.string.momentum_growth_group),
                        stringResource(R.string.momentum_increase_minimum),
                        caption = stringResource(R.string.momentum_baseline_minimum),
                    )
                    AnalyticsDetailRow(stringResource(R.string.momentum_new_group), stringResource(R.string.momentum_new_minimum))
                }
                AnalyticsDetailSection(stringResource(R.string.momentum_order_title)) {
                    AnalyticsDetailNote(stringResource(R.string.momentum_order_note))
                    AnalyticsDetailNote(stringResource(R.string.momentum_order_new_note))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

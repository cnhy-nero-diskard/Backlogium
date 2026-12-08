package com.example.backlogium.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.ui.theme.collectionAccentColor
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Tag
import java.math.RoundingMode
import java.text.NumberFormat
import kotlin.math.abs

private data class GenreSlice(val label: String, val percent: Double, val color: Color)

@Composable
internal fun GenreInsights(state: AnalyticsUiState) {
    val mix = state.genreMix
    val colors = MaterialTheme.colorScheme
    val percent = NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 }
    val tagged = percent.format(if (mix.totalMinutes > 0) mix.knownMinutes.toDouble() / mix.totalMinutes else 0.0)
    val previous = state.comparison?.previousBounds
    val canShowDrift = previous != null && state.genreDrift.isNotEmpty()
    var expanded by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }
    var showingDrift by rememberSaveable(state.window, state.accountId, canShowDrift) { mutableStateOf(false) }
    var showDetails by rememberSaveable(state.window, state.accountId) { mutableStateOf(false) }

    InsightHeader(
        title = stringResource(R.string.analytics_genre_title),
        icon = TablerIcons.Tag,
        summary = when {
            mix.shares.isEmpty() -> stringResource(R.string.analytics_genre_empty)
            expanded -> null
            mix.knownMinutes == 0L -> stringResource(R.string.analytics_no_genre_tags)
            else -> stringResource(R.string.analytics_genre_tagged_share, tagged)
        },
        expanded = expanded,
        action = stringResource(if (expanded) R.string.analytics_hide_genres else R.string.analytics_show_genres)
            .takeIf { mix.shares.isNotEmpty() },
        onClick = { expanded = !expanded },
    )
    if (mix.shares.isEmpty()) return

    val unknown = stringResource(R.string.analytics_genre_unknown)
    val palette = listOf(
        colors.primary,
        colors.tertiary,
        colors.collectionAccentColor(CollectionAccent.TEAL),
        colors.collectionAccentColor(CollectionAccent.ROSE),
    )
    val knownShares = mix.shares.filter { it.genre != null }
    val slices = buildList {
        knownShares.take(palette.size).forEachIndexed { index, share ->
            add(GenreSlice(requireNotNull(share.genre).label, share.percent, palette[index]))
        }
        val other = knownShares.drop(palette.size).sumOf { it.percent }
        if (other > 0) {
            add(GenreSlice(stringResource(R.string.analytics_genre_other), other, colors.collectionAccentColor(CollectionAccent.VIOLET)))
        }
        mix.shares.firstOrNull { it.genre == null }?.let {
            add(GenreSlice(unknown, it.percent, colors.collectionAccentColor(CollectionAccent.SLATE)))
        }
    }
    if (!expanded) {
        if (mix.knownMinutes > 0) {
            Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)) {
                slices.forEach { Box(Modifier.weight(it.percent.toFloat()).fillMaxHeight().background(it.color)) }
            }
        }
        ProvenanceDisclosure(ProvenanceFigure.GENRE_MIX, stringResource(R.string.analytics_genre_title))
        return
    }

    val tabColors = SegmentedButtonDefaults.colors(
        activeContainerColor = colors.primaryContainer,
        activeContentColor = colors.onPrimaryContainer,
        inactiveContainerColor = colors.surface,
        disabledInactiveContentColor = colors.onSurfaceVariant.copy(alpha = 0.48f),
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(0, 2), selected = !showingDrift,
                onClick = { showingDrift = false }, colors = tabColors,
                label = { Text(stringResource(R.string.analytics_genre_mix)) },
            )
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(1, 2), selected = showingDrift, enabled = canShowDrift,
                onClick = { showingDrift = true }, colors = tabColors,
                label = { Text(stringResource(R.string.analytics_genre_drift)) },
            )
        }
        IconButton(onClick = { showDetails = true }) {
            Icon(TablerIcons.InfoCircle, stringResource(R.string.analytics_genre_help))
        }
    }

    val number = NumberFormat.getNumberInstance().apply {
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }
    val previousDates = previous?.let { UiFormat.dateRange(it.start, it.endInclusive) }
    if (showingDrift && previousDates != null) {
        ProvenanceDisclosure(ProvenanceFigure.GENRE_DRIFT, stringResource(R.string.analytics_genre_drift),
            qualifier = previousDates)
        GenreDriftChart(state.genreDrift, previousDates, unknown, number)
    } else {
        ProvenanceDisclosure(ProvenanceFigure.GENRE_MIX, stringResource(R.string.analytics_genre_mix))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 320.dp && LocalDensity.current.fontScale <= 1.15f) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    GenreDonut(slices, tagged)
                    GenreLegend(slices, percent, Modifier.weight(1f))
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GenreDonut(slices, tagged)
                    GenreLegend(slices, percent)
                }
            }
        }
    }
    if (showDetails) {
        GenreDetails(state, previousDates, showingDrift, unknown, number, percent) { showDetails = false }
    }
}

@Composable
private fun GenreDonut(slices: List<GenreSlice>, tagged: String) {
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(144.dp).testTag("analytics-genre-mix-chart")) {
            val band = 18.dp.toPx()
            val inset = Offset(band / 2, band / 2)
            val diameter = Size(size.width - band, size.height - band)
            var start = -90f
            slices.forEach { slice ->
                val sweep = (slice.percent * 3.6).toFloat()
                val gap = if (slices.size == 1) 0f else minOf(3f, sweep / 3)
                drawArc(slice.color, start + gap / 2, sweep - gap, useCenter = false,
                    topLeft = inset, size = diameter, style = Stroke(band))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tagged, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            AnalyticsDetailNote(stringResource(R.string.analytics_genre_tagged))
        }
    }
}

@Composable
private fun GenreLegend(slices: List<GenreSlice>, percent: NumberFormat, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        slices.forEach { slice ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(slice.color, CircleShape))
                Text(slice.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(percent.format(slice.percent / 100), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun GenreDriftChart(drift: List<AnalyticsGenreDrift>, dates: String, unknown: String, number: NumberFormat) {
    AnalyticsDetailNote(stringResource(R.string.analytics_vs_period, dates))
    val changes = drift.filter { abs(it.percentagePoints) >= 0.05 }.sortedByDescending { abs(it.percentagePoints) }
    val peak = changes.firstOrNull()?.let { abs(it.percentagePoints) } ?: 0.0
    if (peak == 0.0) {
        AnalyticsDetailNote(stringResource(R.string.analytics_genre_no_change))
        return
    }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        changes.take(6).forEach { change ->
            val points = change.percentagePoints
            val tone = if (points < 0) colors.tertiary else colors.primary
            val signed = signedPoints(points, number)
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(change.genre?.label ?: unknown, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    val description = stringResource(R.string.analytics_share_points, signed)
                    Text(
                        stringResource(R.string.analytics_genre_points_short, signed),
                        Modifier.semantics { contentDescription = description },
                        style = MaterialTheme.typography.labelLarge, color = tone, fontWeight = FontWeight.SemiBold,
                    )
                }
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val center = size.width / 2
                    val width = (center * abs(points) / peak).toFloat()
                    val left = if (points < 0) center - width else center
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(colors.surfaceVariant, cornerRadius = radius)
                    drawRoundRect(tone, Offset(left, 0f), Size(width, size.height), radius)
                    drawLine(colors.onSurfaceVariant, Offset(center, 0f), Offset(center, size.height), 1.dp.toPx())
                }
            }
        }
    }
}

@Composable
private fun GenreDetails(
    state: AnalyticsUiState,
    previousDates: String?,
    showingDrift: Boolean,
    unknown: String,
    number: NumberFormat,
    percent: NumberFormat,
    onDismiss: () -> Unit,
) {
    val mix = state.genreMix
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.analytics_genre_help)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showingDrift && previousDates != null) {
                    AnalyticsDetailNote(stringResource(R.string.analytics_vs_period, previousDates))
                    AnalyticsDetailNote(stringResource(R.string.analytics_genre_drift_basis))
                    state.genreDrift.forEach { change ->
                        AnalyticsDetailRow(
                            change.genre?.label ?: unknown,
                            stringResource(R.string.analytics_genre_points_short, signedPoints(change.percentagePoints, number)),
                        )
                    }
                } else {
                    AnalyticsDetailNote(stringResource(R.string.analytics_genre_coverage, UiFormat.count(mix.knownMinutes), UiFormat.count(mix.totalMinutes)))
                    AnalyticsDetailRow(stringResource(R.string.analytics_genre_titles), UiFormat.count(mix.coveredGames))
                    AnalyticsDetailNote(stringResource(R.string.analytics_genre_basis))
                    if (previousDates == null) {
                        AnalyticsDetailNote(stringResource(R.string.analytics_genre_drift_no_range))
                    } else if (state.genreDrift.isEmpty()) {
                        AnalyticsDetailNote(stringResource(R.string.analytics_genre_drift_missing))
                    }
                    AnalyticsDetailSection(stringResource(R.string.analytics_genre_breakdown)) {
                        mix.shares.forEach { share ->
                            AnalyticsDetailRow(
                                label = share.genre?.label ?: unknown,
                                value = percent.format(share.percent / 100),
                                modifier = Modifier.testTag("analytics-genre-${share.genre?.id ?: "unknown"}"),
                                caption = stringResource(R.string.analytics_axis_minutes, number.format(share.minutes)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

private fun signedPoints(points: Double, number: NumberFormat): String =
    when {
        abs(points) < 0.05 -> number.format(0)
        points > 0 -> "+" + number.format(points)
        else -> number.format(points)
    }

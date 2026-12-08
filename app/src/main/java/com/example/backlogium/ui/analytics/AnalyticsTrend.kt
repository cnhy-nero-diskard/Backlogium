package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowLength
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.sumProvenance
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.Calendar
import compose.icons.tablericons.ChartBar
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronLeft
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.CircleMinus
import compose.icons.tablericons.Filter
import compose.icons.tablericons.Help
import compose.icons.tablericons.X
import java.time.LocalDate

internal const val TAG_ANALYTICS_CHART_OPTIONS = "analytics-chart-options"
internal const val TAG_ANALYTICS_CHART = "analytics-chart"
internal const val TAG_ANALYTICS_PREVIOUS_BUCKET = "analytics-previous-bucket"
internal const val TAG_ANALYTICS_NEXT_BUCKET = "analytics-next-bucket"
internal const val TAG_ANALYTICS_TREND_BUCKET = "analytics-trend-bucket"
internal const val TAG_ANALYTICS_PREVIOUS_DAY = "analytics-previous-day"
internal const val TAG_ANALYTICS_NEXT_DAY = "analytics-next-day"
internal const val TAG_ANALYTICS_INSPECTED_DAY = "analytics-inspected-day"
internal const val TAG_ANALYTICS_SELECTED_GAP = "analytics-selected-gap"
internal const val TAG_ANALYTICS_CHART_ESTIMATE_HELP = "analytics-chart-estimate-help"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnalyticsTrendInspector(
    state: AnalyticsUiState,
    omitQuietDays: Boolean,
    onOmitZeroDaysChange: (Boolean) -> Unit,
) {
    val days = state.dailyMinutes
    var dateEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var calendarOpen by remember { mutableStateOf(false) }
    var showGapDates by remember(state.window) { mutableStateOf(false) }
    val day = analyticsDayToInspect(days, dateEpochDay?.let(LocalDate::ofEpochDay)) ?: return
    val selectDate: (LocalDate) -> Unit = { dateEpochDay = it.toEpochDay() }
    SideEffect { dateEpochDay = day.date.toEpochDay() }

    val length = state.window.length
    val grouped = length.hasGroupedTrend()
    val buckets = remember(days, length) { analyticsTrendBuckets(days, length) }
    val bucketIndex = buckets.indexOfFirst { day.date in it }
    val bucket = buckets[bucketIndex]
    val selectBucket: (AnalyticsTrendBucket) -> Unit = { selectDate(it.dateToInspect(days, day.date)) }
    val dayIndex = days.indexOf(day)
    val before = days.getOrNull(dayIndex - 1)?.date?.takeIf { !grouped || it in bucket }
    val after = days.getOrNull(dayIndex + 1)?.date?.takeIf { !grouped || it in bucket }
    val showPlot = state.hasData
    val filter = showPlot && !grouped && omitQuietDays
    val gaps = remember(days, filter) { if (filter) analyticsDateGaps(days) else emptyList() }
    val gapLabels = gaps.map {
        pluralStringResource(
            R.plurals.analytics_omitted_date_range,
            it.count(),
            UiFormat.count(it.count()),
            UiFormat.date(days[it.first].date),
            UiFormat.date(days[it.last].date),
        )
    }
    val selectedGap = if (filter && day.minutes == 0) {
        stringResource(R.string.analytics_selected_gap, UiFormat.date(day.date))
    } else null
    val games = state.gamesByDate[day.date].orEmpty()
    val goal = stringResource(when {
        day.questMet == true -> R.string.analytics_daily_goal_met
        day.questMet == false -> R.string.analytics_quest_outcome_not_met
        state.questThreshold <= 0 -> R.string.analytics_no_daily_goal
        else -> R.string.analytics_quest_outcome_unavailable
    })
    val minutes = UiFormat.localizedMinutes(day.minutes)
    val detailedMinutes = when {
        day.estimatedMinutes == 0 -> minutes
        day.estimatedMinutes == day.minutes -> stringResource(R.string.analytics_estimated_portion, minutes)
        else -> stringResource(R.string.analytics_estimated_day_total, minutes, UiFormat.localizedMinutes(day.estimatedMinutes))
    }
    val breakdown = if (games.isEmpty()) stringResource(R.string.analytics_no_games_day) else games.map { game ->
        stringResource(R.string.analytics_game_minutes, game.name, UiFormat.localizedMinutes(game.minutes))
    }.joinToString(", ")
    val dayDescription = stringResource(
        R.string.analytics_selected_day_summary, UiFormat.date(day.date), detailedMinutes, goal, breakdown,
    )
    val bucketDescription = if (grouped) stringResource(
        if (length == AnalyticsWindowLength.ONE_YEAR) R.string.analytics_month_bucket_summary
        else R.string.analytics_week_bucket_summary,
        UiFormat.dateRange(bucket.start, bucket.endInclusive), UiFormat.localizedMinutes(bucket.minutes),
    ) else ""
    val chartDescription = if (grouped) {
        stringResource(R.string.analytics_group_chart_summary, bucketDescription, dayDescription)
    } else {
        val details = (listOfNotNull(dayDescription, selectedGap) + gapLabels).joinToString(" ")
        stringResource(R.string.analytics_chart_summary, details)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val colors = MaterialTheme.colorScheme
        if (showPlot) {
            val plotTitle = stringResource(when (length) {
                AnalyticsWindowLength.ONE_YEAR -> R.string.analytics_monthly_playtime
                AnalyticsWindowLength.NINETY_DAYS -> R.string.analytics_weekly_playtime
                else -> R.string.analytics_daily_playtime
            })
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AnalyticsCardTitle(plotTitle, TablerIcons.ChartBar, Modifier.align(Alignment.CenterVertically))
                if (!grouped) {
                    FilterChip(
                        modifier = Modifier.align(Alignment.CenterVertically).testTag(TAG_ANALYTICS_CHART_OPTIONS),
                        selected = omitQuietDays,
                        onClick = { onOmitZeroDaysChange(!omitQuietDays) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.onPrimaryContainer,
                            selectedLeadingIconColor = colors.onPrimaryContainer,
                        ),
                        label = { Text(stringResource(R.string.analytics_active_days_only)) },
                        leadingIcon = { Icon(TablerIcons.Filter, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }
            PlaytimePlot(
                buckets = buckets, selectedIndex = bucketIndex, gaps = gaps,
                threshold = if (grouped) 0 else state.questThreshold,
                description = chartDescription, onSelect = selectBucket,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProvenanceDisclosure(ProvenanceFigure.PLAYTIME, plotTitle,
                    modifier = Modifier.align(Alignment.CenterVertically))
                if (buckets.any { it.estimatedMinutes > 0 }) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(Modifier.size(8.dp)) { drawCircle(colors.tertiary) }
                        Text(stringResource(R.string.analytics_estimated_label), style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (!grouped && state.questThreshold > 0) {
                    Column(Modifier.align(Alignment.CenterVertically)) { DailyGoalLegend(state.questThreshold) }
                }
                if (gaps.isNotEmpty()) {
                    val count = gaps.sumOf { it.count() }
                    TextButton(
                        onClick = { showGapDates = !showGapDates },
                        modifier = Modifier.align(Alignment.CenterVertically),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                    ) {
                        val label = if (showGapDates) stringResource(R.string.analytics_hide_gap_dates)
                            else pluralStringResource(R.plurals.analytics_active_only_omission_note, count, UiFormat.count(count))
                        Text(
                            stringResource(R.string.analytics_hidden_dates_count, UiFormat.count(count)),
                            Modifier.semantics { contentDescription = label },
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Icon(
                            if (showGapDates) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                            contentDescription = null, modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            if (grouped) {
                val previous = buckets.getOrNull(bucketIndex - 1)
                val next = buckets.getOrNull(bucketIndex + 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnalyticsStepButton(true, stringResource(R.string.analytics_previous_group), previous != null,
                        Modifier.testTag(TAG_ANALYTICS_PREVIOUS_BUCKET)) { previous?.let(selectBucket) }
                    val evidence = days.filter { it.date >= bucket.start && it.date <= bucket.endInclusive }
                        .map { it.provenance }.sumProvenance()
                    ProvenanceDisclosure(
                        ProvenanceFigure.PLAYTIME, bucketDescription,
                        modifier = Modifier.weight(1f).testTag(TAG_ANALYTICS_TREND_BUCKET)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        evidence = evidence,
                    ) {
                        Text(bucketDescription, style = MaterialTheme.typography.labelLarge)
                    }
                    AnalyticsStepButton(false, stringResource(R.string.analytics_next_group), next != null,
                        Modifier.testTag(TAG_ANALYTICS_NEXT_BUCKET)) { next?.let(selectBucket) }
                }
            }
            if (selectedGap != null) {
                Text(selectedGap, Modifier.testTag(TAG_ANALYTICS_SELECTED_GAP), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }

        Column(Modifier.fillMaxWidth().testTag(TAG_ANALYTICS_INSPECTED_DAY)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = dayDescription
                }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.surfaceVariant),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnalyticsStepButton(true, stringResource(R.string.analytics_previous_day), before != null,
                    Modifier.testTag(TAG_ANALYTICS_PREVIOUS_DAY)) { before?.let(selectDate) }
                Text(UiFormat.date(day.date), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center)
                AnalyticsStepButton(false, stringResource(R.string.analytics_next_day), after != null,
                    Modifier.testTag(TAG_ANALYTICS_NEXT_DAY)) { after?.let(selectDate) }
                IconButton(onClick = { calendarOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(TablerIcons.Calendar, stringResource(R.string.analytics_open_calendar), tint = colors.primary)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ProvenanceDisclosure(
                    ProvenanceFigure.PLAYTIME,
                    stringResource(R.string.provenance_day_playtime),
                    modifier = Modifier.align(Alignment.CenterVertically),
                    value = minutes,
                    evidence = day.provenance,
                ) {
                    Text(minutes, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                ProvenanceDisclosure(
                    ProvenanceFigure.QUEST, goal, modifier = Modifier.align(Alignment.CenterVertically),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            when (day.questMet) {
                                true -> TablerIcons.CircleCheck
                                false -> TablerIcons.X
                                null -> if (state.questThreshold > 0) TablerIcons.Help else TablerIcons.CircleMinus
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (day.questMet == true) colors.primary else colors.onSurfaceVariant,
                        )
                        AnalyticsDetailNote(goal)
                    }
                }
                if (!state.estimatedSharesByDate[day.date].isNullOrEmpty()) {
                    RecoveryExplanationControl(
                        shares = state.estimatedSharesByDate[day.date].orEmpty(),
                        modifier = Modifier.align(Alignment.CenterVertically)
                            .testTag(TAG_ANALYTICS_CHART_ESTIMATE_HELP),
                        label = stringResource(R.string.analytics_estimate_explanation_short),
                    )
                }
            }
        }
        if (games.isNotEmpty()) {
            HorizontalDivider(color = colors.surfaceVariant)
            Text(stringResource(R.string.analytics_games_played), style = MaterialTheme.typography.labelMedium)
            games.forEach { game ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameIcon(iconUrl = game.iconUrl, iconSize = 24.dp)
                    Text(game.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Column(horizontalAlignment = Alignment.End) {
                        val amount = UiFormat.localizedMinutes(game.minutes)
                        ProvenanceDisclosure(ProvenanceFigure.PLAYTIME, game.name, value = amount, evidence = game.provenance) {
                            Text(
                                amount, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        if (filter && showGapDates && gaps.isNotEmpty()) {
            AnalyticsDetailSection(stringResource(R.string.analytics_quiet_date_ranges)) {
                gaps.forEach { gap ->
                    AnalyticsDetailRow(
                        UiFormat.dateRange(days[gap.first].date, days[gap.last].date),
                        pluralStringResource(R.plurals.analytics_days_count, gap.count(), UiFormat.count(gap.count())),
                        Modifier.testTag("analytics-gap-${days[gap.first].date}"),
                    )
                }
            }
        }
    }
    if (calendarOpen) AnalyticsActivityCalendar(days, day.date, onDismiss = { calendarOpen = false }) {
        selectDate(it)
        calendarOpen = false
    }
}

@Composable
internal fun AnalyticsStepButton(
    earlier: Boolean,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp)) {
        Icon(if (earlier) TablerIcons.ChevronLeft else TablerIcons.ChevronRight, contentDescription = label)
    }
}

@Composable
private fun PlaytimePlot(
    buckets: List<AnalyticsTrendBucket>,
    selectedIndex: Int,
    gaps: List<IntRange>,
    threshold: Int,
    description: String,
    onSelect: (AnalyticsTrendBucket) -> Unit,
) {
    val onBucketTap by rememberUpdatedState(onSelect)
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    val axis = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.64f)
    val estimated = MaterialTheme.colorScheme.tertiary
    val thresholdColor = MaterialTheme.colorScheme.onSurfaceVariant
    val chartHeight = 142.dp
    val max = niceChartMax(maxOf(threshold, buckets.maxOf { it.minutes }))
    val axisText = MaterialTheme.typography.labelSmall
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.height(chartHeight),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            listOf(max, max / 2, 0).forEach { amount ->
                Text(UiFormat.minutes(amount), style = axisText, color = labelColor)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(
                Modifier.fillMaxWidth().height(chartHeight).testTag(TAG_ANALYTICS_CHART)
                    .semantics { contentDescription = description }
                    .pointerInput(buckets, gaps) {
                        detectTapGestures { touch ->
                            val index = (touch.x / (size.width.toFloat() / buckets.size)).toInt().coerceIn(buckets.indices)
                            if (gaps.none { index in it }) onBucketTap(buckets[index])
                        }
                    },
            ) {
                val slot = size.width / buckets.size
                val barWidth = (slot * 0.68f).coerceAtLeast(1.dp.toPx()).coerceAtMost(slot)
                val baseline = size.height - 1.dp.toPx()
                listOf(0f, baseline / 2).forEach { y ->
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                buckets.forEachIndexed { index, bucket ->
                    if (gaps.any { index in it }) return@forEachIndexed
                    val x = index * slot
                    val center = x + slot / 2
                    val selected = index == selectedIndex
                    if (selected) {
                        drawRoundRect(primary.copy(alpha = 0.14f), Offset(x, 0f), Size(slot, baseline), CornerRadius(4.dp.toPx()))
                    }
                    if (bucket.minutes > 0) {
                        val h = (bucket.minutes.toFloat() / max * baseline).coerceAtLeast(1.dp.toPx())
                        val timedHeight = h * (bucket.minutes - bucket.estimatedMinutes).coerceIn(0, bucket.minutes) / bucket.minutes
                        val topLeft = Offset(center - barWidth / 2, baseline - h)
                        val dimensions = Size(barWidth, h)
                        val radius = CornerRadius(3.dp.toPx())
                        val timedColor = primary.copy(alpha = if (selected) 1f else 0.80f)
                        if (bucket.estimatedMinutes > 0) {
                            drawRoundRect(estimated.copy(alpha = if (selected) 1f else 0.75f), topLeft, dimensions, radius)
                            if (timedHeight > 0f) {
                                clipRect(top = baseline - timedHeight) {
                                    drawRoundRect(timedColor.copy(alpha = 1f), topLeft, dimensions, radius)
                                }
                            }
                        } else {
                            drawRoundRect(timedColor, topLeft, dimensions, radius)
                        }
                    } else {
                        drawLine(axis, Offset(center, baseline), Offset(center, baseline - 4.dp.toPx()), strokeWidth = 1.dp.toPx())
                    }
                    drawLine(axis, Offset(x, baseline), Offset(x + slot, baseline), strokeWidth = 2.dp.toPx())
                }
                gaps.forEach { gap ->
                    drawLine(
                        axis, Offset(gap.first * slot, baseline), Offset((gap.last + 1) * slot, baseline),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())),
                    )
                }
                if (threshold > 0) {
                    val y = baseline * (1f - threshold.toFloat() / max)
                    drawLine(thresholdColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                }
                if (buckets[selectedIndex].minutes == 0) {
                    val x = (selectedIndex + 0.5f) * slot
                    drawCircle(primary, radius = 3.dp.toPx(), center = Offset(x, baseline - 4.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(UiFormat.dateRange(buckets.first().start, buckets.first().start, includeYear = false),
                    Modifier.weight(1f), style = axisText, color = labelColor)
                Text(UiFormat.dateRange(buckets.last().endInclusive, buckets.last().endInclusive, includeYear = false),
                    Modifier.weight(1f), style = axisText, color = labelColor, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun DailyGoalLegend(threshold: Int) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(18.dp).height(2.dp)) {
            drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())))
        }
        Text(stringResource(R.string.analytics_daily_goal, UiFormat.localizedMinutes(threshold)), style = MaterialTheme.typography.labelSmall)
    }
}

private fun niceChartMax(minutes: Int): Long {
    val step = when {
        minutes <= 60 -> 15
        minutes <= 180 -> 30
        minutes <= 360 -> 60
        minutes <= 720 -> 120
        else -> 240
    }
    return ((minutes.coerceAtLeast(1).toLong() + step - 1) / step) * step
}

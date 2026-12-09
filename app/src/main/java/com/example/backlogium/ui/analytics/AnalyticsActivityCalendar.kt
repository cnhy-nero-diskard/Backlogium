package com.example.backlogium.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.backlogium.R
import com.example.backlogium.domain.sumProvenance
import com.example.backlogium.ui.components.FigureQualifier
import com.example.backlogium.ui.components.QualifiedFigure
import com.example.backlogium.ui.components.QualifiedText
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.util.UiFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun AnalyticsActivityCalendar(
    days: List<AnalyticsDay>,
    inspectedDate: LocalDate,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val first = YearMonth.from(days.first().date)
    val last = YearMonth.from(days.last().date)
    var month by remember(inspectedDate, first, last) { mutableStateOf(YearMonth.from(inspectedDate)) }
    val locale = Locale.getDefault()
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val byDate = remember(days) { days.associateBy { it.date } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 8.dp).widthIn(max = 440.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(R.string.analytics_activity_calendar),
                    modifier = Modifier.padding(horizontal = 12.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AnalyticsStepButton(true, stringResource(R.string.analytics_calendar_previous), month > first) {
                        month = month.minusMonths(1)
                    }
                    Text(
                        month.format(monthFormatter),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    AnalyticsStepButton(false, stringResource(R.string.analytics_calendar_next), month < last) {
                        month = month.plusMonths(1)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    DayOfWeek.entries.forEach { day ->
                        Text(
                            day.getDisplayName(TextStyle.NARROW, locale),
                            modifier = Modifier.weight(1f).semantics { contentDescription = day.getDisplayName(TextStyle.FULL, locale) },
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                val offset = month.atDay(1).dayOfWeek.value - 1
                val cells = List<LocalDate?>(offset) { null } + (1..month.lengthOfMonth()).map(month::atDay)
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { index ->
                            val day = byDate[week.getOrNull(index)]
                            if (day == null) Spacer(Modifier.weight(1f).height(48.dp))
                            else CalendarDayButton(day, inspectedDate, dateFormatter, Modifier.weight(1f), onSelect)
                        }
                    }
                }
                Text(
                    stringResource(R.string.analytics_calendar_dot_legend),
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                FigureQualifier(
                    ProvenanceFigure.PLAYTIME,
                    modifier = Modifier.padding(horizontal = 12.dp),
                    evidence = days.filter { YearMonth.from(it.date) == month }.map { it.provenance }.sumProvenance(),
                )
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(horizontal = 8.dp)) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    }
}

@Composable
private fun CalendarDayButton(
    day: AnalyticsDay,
    inspectedDate: LocalDate,
    dateFormatter: DateTimeFormatter,
    modifier: Modifier,
    onSelect: (LocalDate) -> Unit,
) {
    val active = day.minutes > 0
    val isSelected = day.date == inspectedDate
    val date = stringResource(
        R.string.analytics_calendar_day, day.date.format(dateFormatter), UiFormat.localizedMinutes(day.minutes),
    )
    val state = stringResource(if (active) R.string.analytics_calendar_active else R.string.analytics_calendar_quiet)
    TextButton(
        onClick = { onSelect(day.date) },
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.height(48.dp).semantics {
            contentDescription = date
            stateDescription = state
            selected = isSelected
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                UiFormat.count(day.date.dayOfMonth),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            )
            if (active) {
                Text("•", modifier = Modifier.align(Alignment.BottomCenter).padding(top = 20.dp).clearAndSetSemantics { },
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

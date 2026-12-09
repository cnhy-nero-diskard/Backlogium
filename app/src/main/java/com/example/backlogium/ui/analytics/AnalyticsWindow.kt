package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindow
import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowKind
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Locale-aware period text; the [LocalDate] bounds themselves remain unchanged. */
fun formatAnalyticsWindowPeriod(
    window: AnalyticsWindow,
    bounds: AnalyticsWindowBounds,
    locale: Locale = Locale.getDefault(),
): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return when (window.length.kind) {
        AnalyticsWindowKind.CALENDAR -> {
            if (bounds.start.monthValue == 1 && bounds.endInclusive.monthValue == 12) {
                DateTimeFormatter.ofPattern("yyyy", locale).format(bounds.start)
            } else if (bounds.start.year == bounds.endInclusive.year) {
                DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(bounds.start)
            } else {
                "${formatter.format(bounds.start)} - ${formatter.format(bounds.endInclusive)}"
            }
        }
        AnalyticsWindowKind.ROLLING ->
            "${formatter.format(bounds.start)} - ${formatter.format(bounds.endInclusive)}"
    }
}

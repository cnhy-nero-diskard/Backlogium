package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.AnalyticsWindow
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.ui.components.RecoveryWindowShare
import com.example.backlogium.ui.components.RecoveryExplanationKind
import com.example.backlogium.ui.theme.BacklogiumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.example.backlogium.ui.util.UiFormat
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AnalyticsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun headlineWindowContextAndDefaultChartModeAreVisible() {
        val state = analyticsState()
        val previous = state.window.stepEarlier().resolve()
        setContent(state.copy(comparison = AnalyticsComparison(
            currentBounds = state.windowBounds, previousBounds = previous,
            current = AnalyticsPeriodFacts(135, 2, 1), previous = AnalyticsPeriodFacts(90, 1, 1),
        )))

        composeRule.onNodeWithTag("analytics-overview").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-period-total").assertIsDisplayed()
        composeRule.onNodeWithText("Playtime · all visible games").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-period-change").assertIsDisplayed().assertTextContains("+45m")
            .assert(hasContentDescription("Up from 1 hr 30 mins · ${UiFormat.dateRange(previous.start, previous.endInclusive)}"))
        composeRule.onNodeWithTag("analytics-overview-dates").assertIsDisplayed()
        val filter = composeRule.onNodeWithTag(TAG_ANALYTICS_CHART_OPTIONS).performScrollTo()
        filter.assertTextContains("Active days only").assertIsSelected().performClick()
        filter.assertIsNotSelected().performClick()
        filter.assertIsSelected()

    }

    @Test
    fun chartSummaryAndControlsExposeSelectedDayDetailsWithoutAPreciseTap() {
        setContent(analyticsState())

        composeRule.onNode(
            hasContentDescription("Daily playtime chart", substring = true),
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY)
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        // The inspected-day list precedes the period-wide most-played list with the same title.
        composeRule.onAllNodesWithText("Game X")[0].performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Games played")[0].performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag(TAG_ANALYTICS_NEXT_DAY)
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY)
            .assert(hasContentDescription("No games played", substring = true))
    }

    @Test
    fun mostPlayedEstimateOpensAndDismisses() {
        val initial = analyticsState()
        val share = RecoveryWindowShare(
            kind = RecoveryExplanationKind.KNOWN_TARGETED_DATE,
            windowStart = TODAY.minusDays(1), windowEnd = TODAY, creditedDate = TODAY,
            windowTotalMinutes = 30, shareMinutes = 30, zone = "UTC",
        )
        setContent(initial.copy(
            dailyMinutes = initial.dailyMinutes.map { day -> if (day.date == TODAY) day.copy(estimatedMinutes = 30) else day },
            topGames = initial.topGames.map { it.copy(estimatedMinutes = 30) },
            estimatedShares = listOf(share),
            estimatedSharesByGame = mapOf(1L to listOf(share)),
        ))
        composeRule.onNodeWithTag(TAG_ANALYTICS_ESTIMATE_HELP).performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("from a targeted check", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithTag("analytics-rank-estimate-1").performScrollTo().performClick()
        composeRule.onNodeWithText("from a targeted check", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithText("Estimated playtime").assertDoesNotExist()
    }

    @Test
    fun questStatusAndDenominatorUseStoredOutcomes() {
        setContent(
            state = analyticsState().copy(
                dailyMinutes = listOf(
                    AnalyticsDay(TODAY.minusDays(2), 30, questMet = null),
                    // The total reaches the visible threshold, but the stored focus-only outcome did not.
                    AnalyticsDay(TODAY.minusDays(1), 90, questMet = false),
                    // The total is below the threshold, but the stored outcome says the quest was met.
                    AnalyticsDay(TODAY, 45, questMet = true),
                ),
                questMetDaysCount = 1,
                questOutcomesAvailableDayCount = 2,
                questOutcomesUnavailableDayCount = 1,
            ),
        )

        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        composeRule.onNodeWithText("Quest not met").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        composeRule.onNodeWithText("No quest result").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-quest-results").performScrollTo().assertIsDisplayed()
            .assertTextContains("Quests met").assertTextContains("1/2").assertTextContains("Saved results · 1 missing")
    }

    @Test
    fun inspectedDateSurvivesQuestOutcomeRefreshAndFallsBackWhenRemoved() {
        val state = mutableStateOf(
            analyticsState().copy(
                dailyMinutes = listOf(
                    AnalyticsDay(TODAY.minusDays(2), 20, questMet = false),
                    AnalyticsDay(TODAY.minusDays(1), 30, questMet = null),
                    AnalyticsDay(TODAY, 40, questMet = false),
                ),
            ),
        )
        composeRule.setContent {
            BacklogiumTheme {
                AnalyticsContent(state = state.value, actions = AnalyticsActions())
            }
        }
        val chart = composeRule.onNodeWithTag(TAG_ANALYTICS_CHART)

        chart.assert(hasContentDescription("Quest not met", substring = true))
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        chart.assert(hasContentDescription("No quest result", substring = true))

        composeRule.runOnIdle {
            state.value = state.value.copy(
                dailyMinutes = state.value.dailyMinutes.map { day ->
                    if (day.date == TODAY.minusDays(1)) day.copy(questMet = true) else day
                },
            )
        }
        chart.assert(hasContentDescription("Quest met", substring = true))

        composeRule.runOnIdle {
            state.value = state.value.copy(
                dailyMinutes = state.value.dailyMinutes.filterNot { it.date == TODAY.minusDays(1) },
            )
        }
        chart.assert(hasContentDescription("Quest not met", substring = true))

        composeRule.runOnIdle {
            state.value = state.value.copy(
                accountId = "first-fixture",
                dailyMinutes = listOf(AnalyticsDay(TODAY.minusDays(1), 5), AnalyticsDay(TODAY, 40)),
            )
        }
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        chart.assert(hasContentDescription("Sep 20, 2026", substring = true))
        composeRule.runOnIdle { state.value = state.value.copy(updating = true) }
        chart.assert(hasContentDescription("Sep 20, 2026", substring = true))
        composeRule.runOnIdle { state.value = state.value.copy(accountId = "replacement-fixture", updating = false) }
        chart.assert(hasContentDescription("Sep 21, 2026", substring = true))
    }

    @Test
    fun lifetimeStreaksAreGroupedApartFromWindowQuestResults() {
        setContent(
            state = analyticsState().copy(
                updating = true,
                isCurrentWindow = false,
                canStepLater = true,
            ),
        )

        composeRule.onNodeWithText("Lifetime streaks").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Current streak").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Longest streak").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-quest-results").performScrollTo().assertIsDisplayed()
            .assertTextContains("Quests met").assertTextContains("1/3").assertTextContains("Saved results", substring = true)
    }

    @Test
    fun filteredAxisKeepsQuietSelectionAtBothEndsAndWhenToggled() {
        val first = TODAY.minusDays(4)
        val days = listOf(0, 25, 0, 45, 0).mapIndexed { index, minutes ->
            AnalyticsDay(first.plusDays(index.toLong()), minutes)
        }
        setContent(analyticsState().copy(dailyMinutes = days, timeOfDayPattern = TimeOfDayPattern(nightMinutes = 150),
            clockMatrix = AnalyticsClockMatrix(listOf(AnalyticsClockCell(java.time.DayOfWeek.SUNDAY, TimeOfDayBucket.NIGHT, 150)), 1),
        ))

        val chart = composeRule.onNodeWithTag(TAG_ANALYTICS_CHART)
        val selection = composeRule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY)
        val previous = composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY)
        val next = composeRule.onNodeWithTag(TAG_ANALYTICS_NEXT_DAY)
        val gap = composeRule.onNodeWithTag(TAG_ANALYTICS_SELECTED_GAP)
        val filter = composeRule.onNodeWithTag(TAG_ANALYTICS_CHART_OPTIONS)

        next.performScrollTo().performClick().assertIsNotEnabled()
        selection.assert(hasContentDescription("Sep 21, 2026, 0 mins, No quest result", substring = true))
        gap.assertTextContains("Sep 21, 2026 · hidden quiet day")
        filter.performScrollTo().performClick()
        gap.assertDoesNotExist()
        chart.assert(hasContentDescription("Sep 21, 2026, 0 mins", substring = true))
        filter.performClick()
        gap.assertTextContains("Sep 21, 2026 · hidden quiet day")

        previous.performScrollTo().performClick()
        gap.assertDoesNotExist()
        previous.performClick()
        gap.assertTextContains("Sep 19, 2026 · hidden quiet day")
        chart.performScrollTo().performTouchInput { click(Offset(width * 0.1f, height * 0.8f)) }
        gap.assertTextContains("Sep 19, 2026 · hidden quiet day")
        previous.performScrollTo().performClick()
        previous.performClick().assertIsNotEnabled()
        gap.assertTextContains("Sep 17, 2026 · hidden quiet day")
        next.performClick()
        next.performClick()
        gap.assertTextContains("Sep 19, 2026 · hidden quiet day")

        composeRule.onNodeWithContentDescription("3 quiet days hidden").performScrollTo().performClick()
        composeRule.onNodeWithTag("analytics-gap-2026-09-17").performScrollTo().assertTextContains("1 day").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-gap-2026-09-21").assertTextContains("1 day")
        composeRule.onNodeWithContentDescription("List view").performScrollTo().performClick()
        composeRule.onNodeWithText("By local start time").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open and finished sessions use their local start time", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun allQuietRepresentedDatesRemainInspectableAcrossMonthNavigation() {
        val start = LocalDate.of(2026, 1, 30)
        val quietDays = listOf(
            AnalyticsDay(start, 0),
            AnalyticsDay(start.plusDays(1), 0, questMet = false),
            AnalyticsDay(start.plusDays(2), 0, questMet = true),
            AnalyticsDay(start.plusDays(3), 0),
        )
        val window = AnalyticsWindow(start.plusDays(3), AnalyticsWindowLength.ONE_YEAR)
        setContent(
            analyticsState(window = window).copy(
                windowBounds = window.resolve(),
                headline = AnalyticsHeadline.NoData,
                dailyMinutes = quietDays,
                topGames = emptyList(),
            ),
        )

        composeRule.onNodeWithTag(TAG_ANALYTICS_CHART).assertDoesNotExist()
        composeRule.onNodeWithText("No playtime in this period").assertIsDisplayed()
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().assertIsEnabled()
        composeRule.onNodeWithContentDescription("Calendar").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Previous month").performClick()
        composeRule.onNodeWithText("January 2026").performScrollTo().assertIsDisplayed()

        val quietDate = start.plusDays(1).format(
            java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL),
        )
        composeRule.onNode(hasContentDescription(quietDate, substring = true))
            .performScrollTo().performClick()
        composeRule.onNodeWithText("Quest not met").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY)
            .assert(hasContentDescription("No games played", substring = true))
    }

    @Test
    fun groupedControlsAndTouchKeepTheDayInTheirClippedBucket() {
        val first = LocalDate.of(2026, 9, 30)
        val last = first.plusDays(10)
        val days = AnalyticsWindowBounds(first, last).dates().map { date ->
            AnalyticsDay(date, if (date == first.plusDays(2) || date == last) 60 else 0)
        }
        val window = AnalyticsWindow(last, AnalyticsWindowLength.NINETY_DAYS)
        setContent(analyticsState(window = window).copy(dailyMinutes = days))

        val previousGroup = composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_BUCKET)
        val nextGroup = composeRule.onNodeWithTag(TAG_ANALYTICS_NEXT_BUCKET)
        val day = composeRule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY)
        val chart = composeRule.onNodeWithTag(TAG_ANALYTICS_CHART)
        nextGroup.assertIsNotEnabled()
        composeRule.onNodeWithTag(TAG_ANALYTICS_NEXT_DAY).assertIsNotEnabled()
        day.assert(hasContentDescription("Oct 10, 2026", substring = true))

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        previousGroup.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        previousGroup.assertIsFocused()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        previousGroup.assertIsNotEnabled()
        day.assert(hasContentDescription("Oct 2, 2026, 1 hr", substring = true))
        composeRule.onNodeWithTag(TAG_ANALYTICS_TREND_BUCKET)
            .assertTextContains("Week · ${UiFormat.dateRange(first, first.plusDays(4))} · 1 hr")

        val nextDay = composeRule.onNodeWithTag(TAG_ANALYTICS_NEXT_DAY)
        nextDay.performScrollTo().performClick()
        day.assert(hasContentDescription("Oct 3, 2026, 0 mins", substring = true))
        chart.performScrollTo().performTouchInput { click(Offset(width * 0.25f, height * 0.8f)) }
        day.assert(hasContentDescription("Oct 3, 2026, 0 mins", substring = true))
        nextDay.performScrollTo().performClick().assertIsNotEnabled()
        nextGroup.performScrollTo().performClick().assertIsNotEnabled()
        day.assert(hasContentDescription("Oct 10, 2026, 1 hr", substring = true))
        composeRule.onNodeWithTag(TAG_ANALYTICS_TREND_BUCKET)
            .assertTextContains("Week · ${UiFormat.dateRange(first.plusDays(5), last)} · 1 hr")
    }

    @Test
    fun largeTextWindowControlsAndOfflineChartNavigationFitNarrowViewport() {
        val state = analyticsState(
            isCurrentWindow = false,
            canStepEarlier = true,
            canStepLater = true,
        )
        var selectedLength: AnalyticsWindowLength? = null
        var earlier = 0
        var later = 0

        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                BacklogiumTheme {
                    Box(Modifier.width(320.dp).height(720.dp)) {
                        AnalyticsContent(
                            state = state,
                            actions = AnalyticsActions(
                                onLengthSelected = { selectedLength = it },
                                onStepEarlier = { earlier++ },
                                onStepLater = { later++ },
                            ),
                        )
                    }
                }
            }
        }

        val options = mapOf(
            "2 weeks" to AnalyticsWindowLength.TWO_WEEKS,
            "30 days" to AnalyticsWindowLength.THIRTY_DAYS,
            "90 days" to AnalyticsWindowLength.NINETY_DAYS,
            "1 month" to AnalyticsWindowLength.ONE_MONTH,
            "1 year" to AnalyticsWindowLength.ONE_YEAR,
        )
        options.forEach { (label, length) ->
            composeRule.onNodeWithTag(TAG_ANALYTICS_WINDOW_OPTIONS).performScrollTo().performClick()
            composeRule.onNodeWithText("By number of days").assertIsDisplayed()
            composeRule.onNodeWithText("By calendar").assertIsDisplayed()
            composeRule.onNodeWithTag("$TAG_ANALYTICS_WINDOW_OPTIONS-$length")
                .assertTextContains(label).performClick()
            assertEquals(length, selectedLength)
        }

        composeRule.onNodeWithTag(TAG_ANALYTICS_EARLIER).performScrollTo().performClick()
        composeRule.onNodeWithTag(TAG_ANALYTICS_LATER).performScrollTo().performClick()
        composeRule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        composeRule.onNode(hasContentDescription("Daily playtime chart", substring = true))
            .performScrollTo().assertIsDisplayed()
        assertEquals(1, earlier)
        assertEquals(1, later)
    }

    @Test
    fun initialLoadingStateHidesSentinelPeriodMetadata() {
        // The bare default carries the 1970 INITIAL_WINDOW sentinel with loading=true and no
        // snapshot yet: no period identity, length, or option row may surface from it.
        setContent(state = AnalyticsUiState())

        composeRule.onNodeWithText("Analytics").assertIsDisplayed()
        composeRule.onNodeWithText("Loading playtime…").assertIsDisplayed()
        composeRule.onNodeWithTag("analytics-overview-dates").assertDoesNotExist()
        composeRule.onNodeWithText("30 days", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag(TAG_ANALYTICS_WINDOW_OPTIONS).assertDoesNotExist()
        composeRule.onNodeWithTag(TAG_ANALYTICS_CHART_OPTIONS).assertDoesNotExist()
        composeRule.onNodeWithText("1970", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("1969", substring = true).assertDoesNotExist()
    }

    @Test
    fun periodNavigationUsesAccessibleEarlierLaterAndCurrentActions() {
        var earlier = 0
        var later = 0
        var current = 0
        setContent(
            state = analyticsState(
                window = AnalyticsWindow(TODAY.minusDays(30), AnalyticsWindowLength.THIRTY_DAYS),
                isCurrentWindow = false,
                canStepEarlier = true,
                canStepLater = true,
            ),
            actions = AnalyticsActions(
                onStepEarlier = { earlier++ },
                onStepLater = { later++ },
                onReturnToCurrent = { current++ },
            ),
        )

        composeRule.onNodeWithTag(TAG_ANALYTICS_EARLIER).performScrollTo().performClick()
        composeRule.onNodeWithTag(TAG_ANALYTICS_LATER).performScrollTo().performClick()
        composeRule.onNodeWithTag(TAG_ANALYTICS_CURRENT).performScrollTo().performClick()

        assertEquals(1, earlier)
        assertEquals(1, later)
        assertEquals(1, current)
    }

    private fun setContent(
        state: AnalyticsUiState,
        actions: AnalyticsActions = AnalyticsActions(),
    ) {
        composeRule.setContent {
            BacklogiumTheme {
                AnalyticsContent(state = state, actions = actions)
            }
        }
    }

    private fun analyticsState(
        window: AnalyticsWindow = AnalyticsWindow(TODAY, AnalyticsWindowLength.THIRTY_DAYS),
        isCurrentWindow: Boolean = true,
        canStepEarlier: Boolean = false,
        canStepLater: Boolean = false,
    ) = AnalyticsUiState(
        loading = false,
        configured = true,
        window = window,
        windowBounds = window.resolve(),
        canStepEarlier = canStepEarlier,
        canStepLater = canStepLater,
        isCurrentWindow = isCurrentWindow,
        headline = AnalyticsHeadline.Compared(currentMinutes = 135, previousMinutes = 90),
        dailyMinutes = listOf(
            AnalyticsDay(TODAY.minusDays(2), 0, questMet = false),
            AnalyticsDay(TODAY.minusDays(1), 90, questMet = false),
            AnalyticsDay(TODAY, 45, questMet = true),
        ),
        questThreshold = 60,
        currentStreak = 2,
        longestStreak = 5,
        questMetDaysCount = 1,
        questOutcomesAvailableDayCount = 3,
        questOutcomesUnavailableDayCount = 0,
        topGames = listOf(AnalyticsGame(1L, "Game X", "", 135)),
        playMix = listOf(AnalyticsPlayShare(1L, 135, 100.0)),
        sessionInsights = SessionInsights(sessionCount = 3, averageMinutes = 45, longestMinutes = 90),
        timeOfDayPattern = TimeOfDayPattern(eveningMinutes = 135),
        gamesByDate = mapOf(
            TODAY.minusDays(1) to listOf(AnalyticsGame(1L, "Game X", "", 90)),
        ),
    )

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 9, 21)
    }
}

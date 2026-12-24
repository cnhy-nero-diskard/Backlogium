package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.AnalyticsWindow
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.data.network.ConnectivityStatus
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.data.repo.AchievementEvidenceSnapshot
import com.example.backlogium.data.repo.DatedAchievementEvidence
import com.example.backlogium.data.repo.DatedCompletionEvidence
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.MomentumAvailability
import com.example.backlogium.domain.MomentumKey
import com.example.backlogium.domain.MomentumRead
import com.example.backlogium.domain.PersonalMomentum
import com.example.backlogium.domain.completedWeeks
import com.example.backlogium.ui.components.OfflineStatus
import com.example.backlogium.ui.components.RecoveryExplanationKind
import com.example.backlogium.ui.components.RecoveryWindowShare
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.NavigationViewport
import com.example.backlogium.ui.navigation.navigateToTopLevelDestination
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class AnalyticsRedesignDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ScreenshotTestActivity>()

    private val today = LocalDate.of(2026, 12, 2)
    private val earliest = LocalDate.of(2025, 8, 12)
    private val august = LocalDate.of(2026, 8, 17)
    private val october = LocalDate.of(2026, 10, 8)
    private val november = LocalDate.of(2026, 11, 15)
    private val allocated = today.minusDays(2)
    private val quiet = today.minusDays(1)
    private val sessions = listOf(
        session(august, appId = 1, minutes = 135),
        session(october, appId = 2, minutes = 80),
        session(november, appId = 1, minutes = 52),
        session(today, appId = 3, minutes = 24, open = true),
    )

    @Test fun light() = compareLayouts(dark = false, enlarged = false)
    @Test fun dark() = compareLayouts(dark = true, enlarged = false)
    @Test fun light360dp130Percent() = compareLayouts(dark = false, enlarged = true)
    @Test fun dark360dp130Percent() = compareLayouts(dark = true, enlarged = true)

    @Test
    fun offlineTabPeriodChangesPreserveOrReplaceTheInspectedDate() {
        if (InstrumentationRegistry.getArguments().getString("analyticsOffline") == "true") {
            val manager = rule.activity.getSystemService(ConnectivityManager::class.java)
            val validated = manager.getNetworkCapabilities(manager.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            assertFalse("The acceptance run requires an offline emulator", validated == true)
        }
        val period = mutableStateOf(AnalyticsWindow(today, AnalyticsWindowLength.THIRTY_DAYS))
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                BacklogiumTheme {
                    val nav = rememberNavController()
                    val route = nav.currentBackStackEntryAsState().value?.destination?.route
                    Scaffold(
                        modifier = Modifier.width(360.dp),
                        topBar = { OfflineStatus(ConnectivityStatus.OFFLINE) },
                        bottomBar = { AppBottomNavigation(route, { nav.navigateToTopLevelDestination(it.route) }) },
                    ) { insets ->
                        NavigationViewport(route, insets) {
                            NavHost(nav, startDestination = Destination.HOME.route) {
                                composable(Destination.HOME.route) { Text("Local Home fixture") }
                                composable(Destination.ANALYTICS.route) {
                                    val window = period.value
                                    AnalyticsContent(
                                        state = fixture("30-day", window),
                                        actions = AnalyticsActions(
                                            onLengthSelected = { period.value = window.withLength(it, earliest) },
                                            onStepEarlier = { period.value = window.stepEarlier() },
                                            onStepLater = { period.value = window.stepLater() },
                                            onReturnToCurrent = { period.value = window.copy(anchor = today) },
                                        ),
                                        momentum = emptyMomentum(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.onNodeWithContentDescription("Analytics").performClick().assertIsSelected()
        rule.onNodeWithText("Offline · Your saved library and local changes are still available").assertIsDisplayed()
        val chart = rule.onNodeWithTag(TAG_ANALYTICS_CHART)
        rule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
        chart.assert(hasContentDescription("Dec 1, 2026 · hidden quiet day", substring = true))

        selectLength(AnalyticsWindowLength.NINETY_DAYS)
        rule.onNodeWithText("Weekly playtime").assertExists()
        chart.assert(hasContentDescription("Exact-date inspection: Dec 1, 2026", substring = true))
        selectLength(AnalyticsWindowLength.ONE_YEAR)
        rule.onNodeWithText("Monthly playtime").assertExists()
        chart.assert(hasContentDescription("Exact-date inspection: Dec 1, 2026", substring = true))

        rule.onNodeWithTag(TAG_ANALYTICS_EARLIER).performScrollTo().performClick()
        rule.onNodeWithText("No playtime in this period").assertExists()
        rule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY).assert(
            hasContentDescription("Dec 31, 2025", substring = true),
        )
        rule.onNodeWithTag(TAG_ANALYTICS_LATER).performScrollTo().performClick()
        chart.assert(hasContentDescription("Exact-date inspection: Dec 2, 2026", substring = true))
        rule.onNodeWithTag(TAG_ANALYTICS_EARLIER).performScrollTo().performClick()

        rule.onNodeWithContentDescription("Home").performClick().assertIsSelected()
        rule.onNodeWithContentDescription("Analytics").performClick().assertIsSelected()
        rule.onNodeWithText("No playtime in this period").assertExists()
        rule.onNodeWithTag(TAG_ANALYTICS_CURRENT).performScrollTo().performClick()
        chart.assert(hasContentDescription("Exact-date inspection: Dec 2, 2026", substring = true))
        chart.performScrollTo().assertIsDisplayed()
        capture("offline-navigation", dark = false, enlarged = true)
    }

    private fun selectLength(length: AnalyticsWindowLength) {
        rule.onNodeWithTag(TAG_ANALYTICS_WINDOW_OPTIONS).performScrollTo().performClick()
        rule.onNodeWithTag("$TAG_ANALYTICS_WINDOW_OPTIONS-$length").performClick()
    }

    private fun compareLayouts(dark: Boolean, enlarged: Boolean) {
        val scenario = mutableStateOf("30-day")
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, if (enlarged) 1.3f else 1f)) {
                BacklogiumTheme(darkTheme = dark) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Surface(if (enlarged) Modifier.width(360.dp) else Modifier.fillMaxWidth()) {
                            key(scenario.value) { AnalyticsContent(fixture(scenario.value), momentum = emptyMomentum()) }
                        }
                    }
                }
            }
        }
        for (kind in listOf("30-day", "90-day", "year-August", "quiet", "missing-metadata", "empty", "timed-only", "allocations-only")) {
            rule.runOnIdle { scenario.value = kind }
            rule.onNodeWithTag("analytics-overview").assertIsDisplayed()
            rule.onNodeWithTag(TAG_ANALYTICS_WINDOW_OPTIONS).assertIsDisplayed()
            if (kind == "empty") {
                rule.onNodeWithText("No playtime in this period").assertIsDisplayed()
                rule.onNodeWithTag(TAG_ANALYTICS_CHART).assertDoesNotExist()
            } else if (!enlarged) {
                rule.onNodeWithTag(TAG_ANALYTICS_CHART).assertIsDisplayed()
            }
            when (kind) {
                "year-August" -> {
                    repeat(4) { rule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_BUCKET).performScrollTo().performClick() }
                    rule.onNodeWithTag(TAG_ANALYTICS_CHART).assert(hasContentDescription("Exact-date inspection: Aug 17, 2026", substring = true))
                    rule.onNodeWithTag(TAG_ANALYTICS_TREND_BUCKET).performScrollTo().assertIsDisplayed()
                }
                "quiet" -> {
                    rule.onNodeWithContentDescription("Calendar").performScrollTo().performClick()
                    rule.onNodeWithContentDescription("Tuesday, December 1, 2026: 0 mins").performClick()
                    rule.onNodeWithTag(TAG_ANALYTICS_SELECTED_GAP).performScrollTo().assertIsDisplayed()
                    rule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY).assert(
                        hasContentDescription("Dec 1, 2026, 0 mins, No quest result", substring = true),
                    )
                }
                "missing-metadata" -> {
                    rule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY).performScrollTo().assertIsDisplayed()
                    rule.onNodeWithTag("analytics-rank-3").assertTextContains("App 3").assertTextContains("24m")
                        .assertTextContains("16.8%")
                }
            }
            capture(kind, dark, enlarged)
            if (kind == "quiet") {
                val filter = rule.onNodeWithTag(TAG_ANALYTICS_CHART_OPTIONS)
                filter.performScrollTo().performClick().assertIsNotSelected()
                rule.onNodeWithTag(TAG_ANALYTICS_SELECTED_GAP).assertDoesNotExist()
                rule.onNodeWithTag(TAG_ANALYTICS_INSPECTED_DAY).performScrollTo()
                // The figure is an element of its own, so the day's combined text leaves it out.
                rule.onNode(hasText("0 mins") and hasAnyAncestor(hasTestTag(TAG_ANALYTICS_INSPECTED_DAY)), useUnmergedTree = true)
                    .assertIsDisplayed()
                capture("quiet-unfiltered", dark, enlarged)
                rule.onNodeWithTag(TAG_ANALYTICS_PREVIOUS_DAY).performScrollTo().performClick()
                rule.onNodeWithTag(TAG_ANALYTICS_CHART_ESTIMATE_HELP).performScrollTo().performClick()
                rule.onNodeWithText("from a targeted check", substring = true).assertIsDisplayed()
                rule.onNodeWithText("Got it").performClick()
            }
            if (kind == "30-day") {
                alignSection("Your momentum")
                rule.onNodeWithText("No standout increases").assertIsDisplayed()
                capture("momentum-empty", dark, enlarged)
                rule.onNodeWithContentDescription("Momentum rules").performClick()
                // The card behind the dialog says this too.
                rule.onNode(hasText("Gaps in tracking can affect results.") and hasAnyAncestor(isDialog())).assertIsDisplayed()
                capture("momentum-help", dark, enlarged)
                rule.onNodeWithText("OK").performClick()

                alignSection("Most played")
                rule.onNodeWithTag("analytics-rank-2").assertTextContains("1 hr 7 mins estimated", substring = true).assertIsDisplayed()
                rule.onNodeWithTag("analytics-rank-estimate-2").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                assertSingleLine("46.9%", "analytics-rank-2")
                capture("most-played", dark, enlarged)

                alignSection("Your play stats")
                rule.onNodeWithTag("analytics-focus-share").assertTextContains("52/143 min").assertIsDisplayed()
                rule.onNodeWithTag("analytics-quest-results").assertTextContains("1/2").assertIsDisplayed()
                assertSingleLine("52/143 min", "analytics-focus-share")
                capture("core-play-stats", dark, enlarged)
                rule.onNodeWithText("More stats").performScrollTo().performClick()
                alignSection("Your play stats")
                rule.onNodeWithTag("analytics-active-quest-results").assertTextContains("1/2").assertIsDisplayed()
                capture("core-play-details", dark, enlarged)
                rule.onNodeWithText("Less stats").performScrollTo().performClick()
                rule.onNodeWithContentDescription("How we count").performScrollTo().performClick()
                rule.onNodeWithText("Uses each day’s saved result and rules.").assertIsDisplayed()
                capture("core-play-help", dark, enlarged)
                rule.onNodeWithText("OK").performClick()
            }
            if (kind in setOf("30-day", "timed-only", "allocations-only")) {
                captureInsights(kind, dark, enlarged)
            }
        }
    }

    private fun captureInsights(kind: String, dark: Boolean, enlarged: Boolean) {
        alignSection("Your sessions")
        if (kind == "allocations-only") {
            rule.onNodeWithText("Playtime has no session times").assertIsDisplayed()
        } else {
            rule.onNodeWithText("Finished").assertTextContains("1").assertIsDisplayed()
            rule.onNodeWithText("76 min with start times · 2 days").performScrollTo().assertIsDisplayed()
        }
        alignSection("Your sessions")
        capture("$kind-session-insights", dark, enlarged)
        alignSection("Achievements")
        rule.onNodeWithTag("analytics-achievement-unlocks").assertIsDisplayed()
            .assertTextContains(if (kind == "allocations-only") "0 dated unlocks" else "1 dated unlock")
        if (kind == "30-day") {
            rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().performClick()
            alignSection("Achievements")
            rule.onNodeWithTag("analytics-unlocks-rarity-LEGENDARY").assertIsDisplayed()
            capture("achievement-details", dark, enlarged)
            rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().performClick()

            rule.onNodeWithText("Genres").performScrollTo().performClick()
            alignSection("Genres")
            capture("genre-details", dark, enlarged)
            rule.onNodeWithText("Genres").performScrollTo().performClick()

            rule.onNodeWithText("Records").performScrollTo().performClick()
            alignSection("Records")
            capture("record-details", dark, enlarged)
        } else {
            capture("$kind-achievement-insights", dark, enlarged)
        }
    }

    private fun alignSection(title: String) {
        val node = rule.onNodeWithText(title).performScrollTo()
        val offset = node.fetchSemanticsNode().boundsInRoot.top - 96f
        rule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offset) }
    }

    private fun assertSingleLine(value: String, rowTag: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(value) and hasAnyAncestor(hasTestTag(rowTag)), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(value, 1, layouts.single().lineCount)
    }

    private fun emptyMomentum(): MomentumUiState {
        val key = MomentumKey("fixture", today, ZoneOffset.UTC)
        val result = PersonalMomentum(key, completedWeeks(today), MomentumAvailability.NO_INCREASE, emptyList())
        return MomentumUiState(MomentumRead(key, result, false))
    }

    private fun fixture(kind: String, selectedWindow: AnalyticsWindow? = null): AnalyticsUiState {
        val length = when (kind) {
            "90-day" -> AnalyticsWindowLength.NINETY_DAYS
            "year-August" -> AnalyticsWindowLength.ONE_YEAR
            "empty" -> AnalyticsWindowLength.ONE_MONTH
            else -> AnalyticsWindowLength.THIRTY_DAYS
        }
        val window = selectedWindow ?: AnalyticsWindow(if (kind == "empty") today.withMonth(7) else today, length)
        val bounds = requireNotNull(window.resolveActivityBounds(today, earliest))
        val windowSessions = if (kind == "allocations-only") emptyList()
            else sessionsWithinStartBounds(sessions, bounds, ZoneOffset.UTC)
        val gamesByDate = windowSessions.associate { played ->
            val date = java.time.Instant.ofEpochMilli(played.startAt).atOffset(ZoneOffset.UTC).toLocalDate()
            date to listOf(game(played.appId, played.minutes, missing = kind == "missing-metadata"))
        }.toMutableMap()
        if (kind != "timed-only" && allocated in bounds.start..bounds.endInclusive) {
            gamesByDate[allocated] = listOf(game(2, 67, estimated = 67))
        }
        val days = bounds.dates().map { date ->
            val played = gamesByDate[date].orEmpty()
            AnalyticsDay(date, played.sumOf { it.minutes }, played.sumOf { it.estimatedMinutes },
                questMet = when (date) { august, november -> true; today -> false; else -> null })
        }
        val totals = gamesByDate.map { (date, games) ->
            DatedCreditedTotal(date, games.sumOf { it.minutes.toLong() }, games.associate { it.appId to it.minutes.toLong() })
        }
        val mix = derivePlayMix(totals)
        val topGames = mix.map { share ->
            val id = requireNotNull(share.appId)
            game(id, share.minutes.toInt(), missing = kind == "missing-metadata",
                estimated = gamesByDate.values.flatten().filter { it.appId == id }.sumOf { it.estimatedMinutes })
        }
        val total = days.sumOf { it.minutes }
        val timing = deriveAnalyticsTimingInsights(windowSessions, total, ZoneOffset.UTC)
        val comparison = deriveAnalyticsComparison(window, today, earliest, totals,
            listOf(DatedCreditedTotal(window.stepEarlier().resolve().start, 80, mapOf(1L to 80L))))
        val quests = deriveAnalyticsQuestOutcomeSummary(days)
        val estimate = listOf(RecoveryWindowShare(RecoveryExplanationKind.KNOWN_TARGETED_DATE,
            allocated, allocated, "UTC", 67, 67, allocated)).takeIf { allocated in gamesByDate }.orEmpty()
        val unlocks = windowSessions.filter { it.appId == 1L }.map { session ->
            DatedAchievementEvidence(session.appId, "fixture-${session.id}", "A new discovery", session.startAt, 0.2)
        }
        return AnalyticsUiState(
            loading = false, window = window, windowBounds = window.resolve(), earliestTrackedDate = earliest,
            canStepEarlier = window.canStepEarlier(earliest), canStepLater = window.canStepLater(today),
            isCurrentWindow = window.isCurrentWindow(today), dailyMinutes = days, gamesByDate = gamesByDate,
            topGames = topGames, playMix = mix, comparison = comparison,
            headline = deriveAnalyticsHeadline(total, days.count { it.minutes > 0 }, days.size, topGames.firstOrNull(),
                comparison?.previous?.minutes?.toInt()),
            sessionInsights = timing.sessionInsights, timeOfDayPattern = timing.timeOfDayPattern,
            finalizedSessionStatsUnavailable = timing.finalizedStatisticsUnavailable,
            timeOfDayUnavailable = timing.timeOfDayUnavailable, clockMatrix = deriveClockMatrix(windowSessions, ZoneOffset.UTC),
            questMetDaysCount = quests.metDays, questOutcomesAvailableDayCount = quests.availableDays,
            questOutcomesUnavailableDayCount = quests.unavailableDays, activeQuestConsistency = deriveActiveQuestConsistency(days),
            focusShare = deriveFocusShare(totals, setOf(1)), variety = deriveVariety(totals, emptyMap()),
            estimatedShares = estimate, estimatedSharesByDate = mapOf(allocated to estimate),
            estimatedSharesByGame = mapOf(2L to estimate),
            achievementActivity = deriveAchievementActivity(
                AchievementEvidenceSnapshot(
                    unlocks = unlocks,
                    completions = unlocks.take(1).map { DatedCompletionEvidence(it.appId, it.at) },
                    unsupportedUnlocks = 2,
                ),
                bounds, comparison, ZoneOffset.UTC,
            ),
            genreMix = deriveGenreMix(totals, mapOf(1L to listOf(GameGenre("adventure", "Adventure")),
                2L to listOf(GameGenre("action", "Action")))),
            records = deriveRecords(totals, windowSessions, emptyMap(), unlocks),
            insightsZone = ZoneOffset.UTC,
        )
    }

    private fun session(date: LocalDate, appId: Long, minutes: Int, open: Boolean = false) =
        PlaySession(date.toEpochDay(), appId, date.atTime(23, 30).toInstant(ZoneOffset.UTC).toEpochMilli(), minutes, open)

    /** Takes the estimate as an argument because `copy` does not update the provenance derived from it. */
    private fun game(appId: Long, minutes: Int, missing: Boolean = false, estimated: Int = 0): AnalyticsGame {
        val name = when (appId) { 1L -> "Outer Wilds"; 2L -> "Hades II"; else -> if (missing) "App $appId" else "Celeste" }
        return AnalyticsGame(appId, name, "", minutes, estimatedMinutes = estimated)
    }

    private fun capture(kind: String, dark: Boolean, enlarged: Boolean) {
        val stage = InstrumentationRegistry.getArguments().getString("analyticsCaptureStage") ?: return
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        android.os.SystemClock.sleep(250) // Let the dialog and ripple finish on the emulator's display surface.
        val theme = if (dark) "dark" else "light"
        val size = if (enlarged) "360dp-130" else "standard"
        File(instrumentation.targetContext.getExternalFilesDir(null), "analytics-$stage-$kind-$theme-$size.png")
            .outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

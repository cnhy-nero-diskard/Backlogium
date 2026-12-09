package com.example.backlogium.ui.home

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.NavigationViewport
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.domain.*
import com.example.backlogium.gamification.QuestMode
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeDailyActivityTest {
    @get:Rule val rule = createAndroidComposeRule<ScreenshotTestActivity>()
    private val date = LocalDate.of(2026, 10, 3)
    private fun state(account: String = "fixture-a", day: LocalDate = date) = HomeUiState(
        loading = false, hasRenderableContent = true,
        dailyActivityKey = DailyActivityKey(account, day),
        dailyActivity = DailyActivity(day, account, listOf(
            DailyActivityGame(1, "A game with a longer title for accessible wrapping", 25, true),
            DailyActivityGame(2, "Another game", 15, false),
        ), 60, true, storedFocusMinutes = 25),
        todayMinutes = 60, questMet = true,
    )

    @Test fun expandedLightDeviceEvidence() = capture(false, 1f, "home-daily-light")
    @Test fun expandedDarkLargeFontDeviceEvidence() = capture(true, 1.5f, "home-daily-dark-large")

    @Test fun navigationReturnRestoresSameDayExpansion() {
        val homeVisible = mutableStateOf(true)
        rule.setContent {
            val holder = rememberSaveableStateHolder()
            BacklogiumTheme {
                if (homeVisible.value) holder.SaveableStateProvider("home") {
                    HomeContent(state(), HomeContentActions(onOpenDailyGame = { homeVisible.value = false }))
                }
            }
        }
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.onNodeWithText("A game with a longer title for accessible wrapping")
            .performScrollTo().performClick()
        rule.runOnIdle { homeVisible.value = true }
        rule.onNodeWithText("Hide today’s game breakdown").assertExists()
        rule.onNodeWithText("Totals differ · View details").performScrollTo().performClick()
        rule.onNodeWithText("Stored daily minutes: 60").assertExists()
        rule.onNodeWithText("Stored Focus minutes: 25").assertExists()
        // The details action is also where the day's figures explain how they were recorded.
        rule.onNodeWithText("How these were recorded").assertExists()
    }

    @Test fun focusQuestAndRecoveredGameKeepTheirOwnAmounts() {
        val original = state()
        val activity = requireNotNull(original.dailyActivity)
        val estimate = CreditedAllocation(
            placementId = "recovered",
            appId = 2L,
            date = date,
            minutes = 15,
            method = PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE,
            zone = "UTC",
            windowStartDate = date,
            windowEndDate = date,
            windowTotalMinutes = 15,
            goalAtCredit = false,
        )
        val focus = original.copy(
            todayMinutes = 25,
            questMet = false,
            questMode = QuestMode.GOAL_ONLY,
            dailyActivity = activity.copy(
                questMet = false,
                games = listOf(activity.games[0], activity.games[1].copy(allocations = listOf(estimate))),
            ),
        )
        rule.setContent { BacklogiumTheme { HomeContent(focus) } }

        rule.onNodeWithText("Focus play today · 25 mins of 30 mins").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.onNodeWithText("Totals differ · View details").performScrollTo().performClick()
        rule.onNodeWithText("Stored daily minutes: 60").assertIsDisplayed()
        rule.onNodeWithText("Stored Focus minutes: 25").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Close").performClick()
        rule.onNodeWithContentDescription("Estimated playtime — show explanation")
            .performScrollTo().performClick()
        rule.onNodeWithText("Exact session times are unavailable", substring = true).assertIsDisplayed()
    }

    @Test fun enlargedNarrowShellKeepsEstimateAndGameActionsIndependentAsMembershipChanges() {
        val fixture = state()
        val activity = requireNotNull(fixture.dailyActivity)
        val name = "Les aventures extraordinaires – Édition intégrale"
        val estimate = CreditedAllocation("recovered", 1, date, 15, PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE,
            "UTC", date, date, 15, false)
        val game = DailyActivityGame(1, name, 15, true, allocations = listOf(estimate))
        var games by mutableStateOf(emptyList<DailyActivityGame>())
        var opened: Long? = null
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                BacklogiumTheme {
                    Scaffold(Modifier.width(320.dp), bottomBar = { AppBottomNavigation(Destination.HOME.route, {}) }) { padding ->
                        NavigationViewport(Destination.HOME.route, padding) {
                            HomeContent(fixture.copy(dailyActivity = activity.copy(games = games)),
                                HomeContentActions(onOpenDailyGame = { opened = it }))
                        }
                    }
                }
            }
        }
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.onNodeWithText("Per-game allocation unavailable").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { games = listOf(game) }
        rule.onNodeWithText("15 mins · 1 game").performScrollTo().assertIsDisplayed()
        val button = rule.onNodeWithContentDescription("Estimated playtime — show explanation")
        button.performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("Got it").performClick()
        assertEquals(null, opened)
        rule.onNodeWithText(name).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1L, opened)
        rule.runOnIdle { games = listOf(game) + (2L..15L).map { DailyActivityGame(it, "Game $it", 1, true) } }
        rule.onNodeWithText("29 mins · 15 games").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Game 15").performScrollTo().performClick()
        assertEquals(15L, opened)
        rule.onNodeWithContentDescription("Home").assertIsSelected()
    }

    private fun capture(dark: Boolean, fontScale: Float, name: String) {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                BacklogiumTheme(darkTheme = dark) { Surface(color = MaterialTheme.colorScheme.background) {
                    HomeContent(state())
                } }
            }
        }
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().assertIsDisplayed()
        captureImage("$name-collapsed")
        rule.onNodeWithText("Show today’s game breakdown").performClick()
        rule.onNodeWithText("40 mins · 2 games").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("A game with a longer title for accessible wrapping")
            .performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        captureImage("$name-expanded")
    }

    @Test fun collapseResetsOnDateAndAccountAndNavigationRemainsNamed() {
        val current = mutableStateOf(state())
        var opened: Long? = null
        rule.setContent { BacklogiumTheme {
            HomeContent(current.value, HomeContentActions(onOpenDailyGame = { opened = it }))
        } }
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.onNodeWithText("A game with a longer title for accessible wrapping")
            .performScrollTo().performClick()
        assertEquals(1L, opened)
        // A normal local refresh keeps expansion; a new date/account starts collapsed.
        rule.runOnIdle { current.value = state().copy(todayMinutes = 61) }
        rule.onNodeWithText("Hide today’s game breakdown").assertExists()
        rule.runOnIdle { current.value = state(day = date.plusDays(1)) }
        rule.onNodeWithText("Show today’s game breakdown").assertExists()
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.runOnIdle { current.value = state(account = "fixture-b", day = date.plusDays(1)) }
        rule.onNodeWithText("Show today’s game breakdown").assertExists()
        rule.onNodeWithText("Stored daily minutes: 60").assertDoesNotExist()
    }

    @Test fun threeGameBreakdownAndStreakStates() {
        val fixture = state()
        val games = listOf(
            DailyActivityGame(1, "A long localized adventure title – Édition intégrale", 182, true),
            DailyActivityGame(2, "Second game", 126, true),
            DailyActivityGame(3, "Missing cover", 7, true),
        )
        val current = mutableStateOf(fixture.copy(
            todayMinutes = 315, currentStreak = 5, longestStreak = 5,
            dailyActivity = fixture.dailyActivity!!.copy(games = games, storedMinutes = 315),
        ))
        rule.setContent { BacklogiumTheme { HomeContent(current.value) } }
        rule.onNodeWithText("Show today’s game breakdown").performScrollTo().performClick()
        rule.onAllNodesWithText("Missing cover", substring = true).onFirst().performScrollTo()
        rule.onNodeWithText("5 hrs 15 mins · 3 games").assertExists()
        captureImage("home-315")
        for ((now, best) in listOf(5 to 5, 3 to 5, 0 to 0)) {
            rule.runOnIdle { current.value = current.value.copy(currentStreak = now, longestStreak = best) }
            rule.onAllNodesWithText("Longest", substring = true, ignoreCase = true).onFirst().performScrollTo()
            if (now > 0 && now == best) rule.onNodeWithText("Personal best").assertExists()
            else rule.onNodeWithText("Personal best").assertDoesNotExist()
            captureImage("home-streak-$now-$best")
        }
    }

    private fun captureImage(name: String) {
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
        file.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

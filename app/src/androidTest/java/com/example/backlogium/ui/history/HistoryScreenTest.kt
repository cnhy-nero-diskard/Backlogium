package com.example.backlogium.ui.history

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.backlogium.data.repo.CloudReadSummary
import com.example.backlogium.data.repo.CloudReadSummaryOutcome
import com.example.backlogium.data.repo.ContributionState
import com.example.backlogium.data.repo.SessionCloudContribution
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.domain.UndatedXp
import com.example.backlogium.domain.XpAccounting
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.NavigationViewport
import com.example.backlogium.ui.navigation.rememberNavigationBackdrop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HistoryScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun populatedHistorySeparatesTodayAndEarlierAndExplainsMeasurement() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(day(TODAY, game = game()), day("2026-09-20")),
            ),
        )

        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("Quest met").assertIsDisplayed()
        composeRule.onNodeWithText("Previous days").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag(TAG_HISTORY_MEASUREMENT_HELP).performClick()
        composeRule.onNodeWithText("How tracked sessions are measured").assertIsDisplayed()
        composeRule.onNodeWithText("Session starts are approximate", substring = true).assertIsDisplayed()
        // The sheet also explains History's figures now, so its dismiss action can sit below the fold.
        composeRule.onNodeWithText("Got it").performScrollTo().performClick()
        composeRule.onNodeWithText("How tracked sessions are measured").assertDoesNotExist()
    }

    @Test
    fun loadingWithNoDaysShowsProgressInsteadOfEmptyState() {
        setContent(
            HistoryUiState(
                loading = true,
                configured = true,
                days = emptyList(),
            ),
        )

        composeRule.onNodeWithTag(TAG_HISTORY_LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("No history yet").assertDoesNotExist()
    }

    @Test
    fun emptyConfiguredHistoryKeepsCloudActivityReachableWithLoadedWindowAndStatus() {
        val showCloudActivity = mutableStateOf(false)
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            windowStartDate = "2026-08-23",
            cloudReaderConfigured = true,
            cloudReadSummary = CloudReadSummary(
                lastAttemptAt = 1_758_000_000_000L,
                lastOutcome = CloudReadSummaryOutcome.FAILED,
            ),
            statusNow = 1_758_000_000_000L,
        )
        composeRule.setContent {
            BacklogiumTheme {
                if (showCloudActivity.value) {
                    CloudActivityContent(state = state, onBack = { showCloudActivity.value = false })
                } else {
                    HistoryContent(state = state, onOpenCloudActivity = { showCloudActivity.value = true })
                }
            }
        }

        composeRule.onNodeWithText("Cloud activity").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Back to History").assertIsDisplayed()
        composeRule.onNodeWithText("History loaded:", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(
            "No cloud contributions are recorded in this loaded History window.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Reader status").assertIsDisplayed()
        composeRule.onNodeWithText("Reader request failed", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recovered play · 0 contributions").assertDoesNotExist()
        composeRule.onNodeWithText("Back to History").performClick()
        composeRule.onNodeWithText("No history yet").assertIsDisplayed()
    }

    @Test
    fun cloudActivityLoadingKeepsBackActionAvailable() {
        var backClicks = 0
        composeRule.setContent {
            BacklogiumTheme {
                CloudActivityContent(
                    state = HistoryUiState(loading = true, cloudReaderConfigured = true),
                    onBack = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("Back to History").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Loading cloud activity").assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, backClicks) }
    }

    @Test
    fun observationFreshnessRefreshesAtTheStaleBoundaryWithoutAReaderRequest() {
        val observationAt = 1_000L
        val oneDay = 24L * 60L * 60L * 1000L
        val state = mutableStateOf(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                cloudReaderConfigured = true,
                cloudReadSummary = CloudReadSummary(latestObservationAt = observationAt),
                statusNow = observationAt + oneDay,
            ),
        )
        val refreshCount = mutableIntStateOf(0)

        composeRule.setContent {
            BacklogiumTheme {
                CloudActivityContent(
                    state = state.value,
                    onStatusTimeRefresh = {
                        refreshCount.intValue++
                        state.value = state.value.copy(statusNow = state.value.statusNow + 1L)
                    },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) { refreshCount.intValue > 0 }
        composeRule.runOnIdle {
            assertEquals(1, refreshCount.intValue)
            assertEquals(true, observationOlderThanDay(state.value.cloudReadSummary, state.value.statusNow))
        }
    }

    @Test
    fun appResumeRefreshesObservationAgeWithoutReadingCloudHistory() {
        val observationAt = 1_000L
        val oneDay = 24L * 60L * 60L * 1000L
        val state = mutableStateOf(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                cloudReaderConfigured = true,
                cloudReadSummary = CloudReadSummary(latestObservationAt = observationAt),
                statusNow = observationAt + oneDay - 60L * 60L * 1000L,
            ),
        )
        val refreshCount = mutableIntStateOf(0)
        val advanceClock = mutableStateOf(false)
        val lifecycleOwner = TestHistoryLifecycleOwner()

        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                BacklogiumTheme {
                    RefreshCloudStatusTimeOnResume {
                        refreshCount.intValue++
                        if (advanceClock.value) {
                            state.value = state.value.copy(statusNow = observationAt + oneDay + 1L)
                        }
                    }
                    CloudActivityContent(state = state.value)
                }
            }
        }
        composeRule.runOnUiThread {
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        composeRule.waitForIdle()
        val refreshesBeforeResume = composeRule.runOnIdle { refreshCount.intValue }
        composeRule.runOnIdle { advanceClock.value = true }
        composeRule.runOnUiThread {
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        composeRule.waitUntil(timeoutMillis = 5_000) { refreshCount.intValue > refreshesBeforeResume }
        composeRule.runOnIdle {
            assertEquals(true, observationOlderThanDay(state.value.cloudReadSummary, state.value.statusNow))
        }
    }

    @Test
    fun cloudActivityCountsAndActionsRemainLegibleAtLargeFontScale() {
        val recovered = HistorySessionUi(
            id = 81L,
            startAt = 1_758_432_000_000L,
            minutes = 35,
            open = false,
            cloudContribution = SessionCloudContribution(recoveredSharedPlay = ContributionState.FULL),
        )
        val timed = HistorySessionUi(
            id = 82L,
            startAt = 1_758_432_000_000L,
            minutes = 20,
            open = false,
            cloudContribution = SessionCloudContribution(timingInformedSteamPlay = ContributionState.PARTIAL),
        )
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = listOf(day("2026-09-20").copy(
                games = listOf(
                    game(appId = 81L, name = "Accessible target", session = recovered),
                    game(appId = 82L, name = "Timed target", session = timed),
                ),
            )),
            cloudReaderConfigured = true,
            cloudReadSummary = CloudReadSummary(latestObservationAt = 1L),
            statusNow = 24L * 60L * 60L * 1000L + 2L,
        )

        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                BacklogiumTheme {
                    CloudActivityContent(state = state)
                }
            }
        }

        composeRule.onNodeWithText("Back to History").assertIsDisplayed()
        composeRule.onNodeWithText("Recovered play · 1 contribution")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cloud-timed Steam play · 1 contribution")
            .performScrollTo().assertIsDisplayed()
        val accessibleItem = composeRule.onNodeWithText("Accessible target")
        accessibleItem.performScrollTo().assertIsDisplayed()
        accessibleItem.assert(hasClickAction())
        composeRule.onNode(hasScrollToIndexAction()).performScrollToKey("cloud-reader-status")
        composeRule.onNodeWithText("Reader status").performClick()
        composeRule.onNodeWithText("The latest observation is over a day old.")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Reader success does not confirm current poller health. Missing observations do not mean no play.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unconfiguredHistoryDoesNotShowCloudActivityEntry() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = emptyList(),
                cloudReaderConfigured = false,
            ),
        )

        composeRule.onNodeWithText("Cloud activity").assertDoesNotExist()
    }

    @Test
    fun todayExpandsAndGameSemanticsExposeTimeAndExpandedSession() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(day(TODAY, game = game())),
            ),
        )
        composeRule.waitForIdle()

        val gameNode = composeRule.onNode(
            hasContentDescription("Test Game", substring = true) and
                (hasStateDescription("Collapsed") or hasStateDescription("Expanded")),
        )
        gameNode.performScrollTo().assertIsDisplayed()
        gameNode.assert(hasStateDescription("Collapsed"))

        gameNode.performClick()
        composeRule.waitForIdle()
        gameNode.assert(hasStateDescription("Expanded"))
        val playtimeNodes = composeRule.onAllNodesWithText("Recorded: 45 mins", substring = true)
        playtimeNodes.assertCountEquals(1)
        playtimeNodes[0].performScrollTo().assertIsDisplayed()
    }

    @Test
    fun revealExpandsAndShowsExactDistantSessionAndReportsChangedTarget() {
        val targetDate = LocalDate.parse(TODAY).minusDays(20).toString()
        val targetSession = HistorySessionUi(
            id = 991L,
            startAt = 1_758_432_000_000L,
            minutes = 91,
            open = false,
            cloudContribution = SessionCloudContribution(recoveredSharedPlay = ContributionState.FULL),
        )
        val days = (0..20).map { offset ->
            val date = LocalDate.parse(TODAY).minusDays(offset.toLong()).toString()
            when (offset) {
                0 -> day(date, game(appId = 200L, name = "Today's game"))
                1 -> day(date, game(appId = 201L, name = "First earlier game"))
                2 -> day(date, game(appId = 202L, name = "Second earlier game"))
                20 -> day(date, game(appId = 991L, name = "Distant target", session = targetSession))
                else -> day(date)
            }
        }
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = days,
            cloudReaderConfigured = true,
        )
        val reveal = mutableStateOf<HistoryReveal?>(null)

        composeRule.setContent {
            BacklogiumTheme {
                HistoryContent(
                    state = state,
                    reveal = reveal.value,
                    onRevealHandled = { reveal.value = null },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(historyDayTestTag(TODAY)).assert(hasStateDescription("Expanded"))
        listOf(1, 2).forEach { offset ->
            val date = LocalDate.parse(TODAY).minusDays(offset.toLong()).toString()
            composeRule.onNode(hasScrollToIndexAction()).performScrollToKey("day-$date")
            composeRule.onNodeWithTag(historyDayTestTag(date)).performClick()
            composeRule.onNodeWithTag(historyDayTestTag(date)).assert(hasStateDescription("Expanded"))
        }
        composeRule.onNodeWithTag(historySessionTestTag(targetSession.id)).assertDoesNotExist()

        composeRule.runOnIdle {
            reveal.value = HistoryReveal(targetDate, 991L, targetSession.id)
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(historyDayTestTag(targetDate))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(TAG_HISTORY_REVEAL_UNAVAILABLE).assertDoesNotExist()
        composeRule.onNodeWithText("Distant target").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(historySessionTestTag(targetSession.id))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(historySessionTestTag(targetSession.id)).assertIsDisplayed()
            .assert(hasStateDescription("Selected session"))

        composeRule.runOnIdle {
            reveal.value = HistoryReveal(targetDate, 991L, targetSession.id + 1)
        }
        composeRule.onNodeWithTag(TAG_HISTORY_REVEAL_UNAVAILABLE).assertIsDisplayed()
        composeRule.onNodeWithText(
            "That cloud-assisted session is no longer in the loaded History window.",
        ).assertIsDisplayed()
    }

    @Test
    fun shellRevealKeepsSelectedSessionAndCloudActionAboveCapsuleAtNarrowLargeText() {
        val targetSessionId = 36L
        val targetGameId = 991L
        val targetSessions = (1L..targetSessionId).map { id ->
            HistorySessionUi(
                id = id,
                startAt = 1_758_432_000_000L + id,
                minutes = 30,
                open = false,
                cloudContribution = if (id == targetSessionId) {
                    SessionCloudContribution(recoveredSharedPlay = ContributionState.FULL)
                } else SessionCloudContribution(),
            )
        }
        val targetDay = HistoryDayGroup(
            date = TODAY,
            minutesPlayed = targetSessions.sumOf { it.minutes },
            attributedXp = 240,
            goalMinutesPlayed = 0,
            questMet = false,
            games = listOf(
                HistoryGameGroup(
                    appId = targetGameId,
                    name = "Session near the capsule",
                    iconUrl = "",
                    minutesPlayed = targetSessions.sumOf { it.minutes },
                    sessions = targetSessions,
                ),
            ),
            achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
        )
        val followingDate = LocalDate.parse(TODAY).minusDays(1).toString()
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = listOf(targetDay, day(followingDate, game(
                appId = 992L,
                name = "Content after the selected session",
                session = HistorySessionUi(1_000L, 1_758_432_000_000L, 18, false),
            ))),
            cloudReaderConfigured = true,
            xpAccounting = XpAccounting(UndatedXp(120, 5), updating = false),
        )
        val fontScale = mutableStateOf(1f)
        val reveal = mutableStateOf<HistoryReveal?>(null)
        val handledReveals = mutableIntStateOf(0)

        composeRule.setContent {
            val physicalDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(physicalDensity.density, fontScale.value)) {
                BacklogiumTheme {
                    val backdrop = rememberNavigationBackdrop()
                    Scaffold(
                        modifier = Modifier.width(320.dp),
                        bottomBar = {
                            AppBottomNavigation(
                                Destination.HISTORY.route,
                                {},
                                Modifier.testTag("history-shell-bottom-bar"),
                                backdrop,
                            )
                        },
                    ) { insets ->
                        NavigationViewport(Destination.HISTORY.route, insets, backdrop) {
                            HistoryContent(
                                state = state,
                                reveal = reveal.value,
                                onRevealHandled = {
                                    handledReveals.intValue++
                                    reveal.value = null
                                },
                            )
                        }
                    }
                }
            }
        }

        listOf(1f, 1.5f).forEachIndexed { index, scale ->
            composeRule.runOnIdle { fontScale.value = scale }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                reveal.value = HistoryReveal(TODAY, targetGameId, targetSessionId)
            }
            composeRule.waitUntil(timeoutMillis = 5_000) {
                handledReveals.intValue == index + 1
            }

            val session = composeRule.onNodeWithTag(historySessionTestTag(targetSessionId))
                .assertIsDisplayed().assert(hasStateDescription("Selected session"))
            val cloudAction = composeRule.onNodeWithTag(TAG_HISTORY_CLOUD_MARK).assertIsDisplayed()
            val capsuleTop = composeRule.onNodeWithTag("history-shell-bottom-bar").getBoundsInRoot().top
            assertTrue("selected row must clear the capsule at font scale $scale",
                session.getBoundsInRoot().bottom <= capsuleTop)
            assertTrue("cloud action must clear the capsule at font scale $scale",
                cloudAction.getBoundsInRoot().bottom <= capsuleTop)
        }
    }

    @Test
    fun allocationLeavesLabelOnlyEstimatedPortionsWithoutFabricatedClockTimes() {
        val allocation = HistoryAllocationUi(
            placementId = "leaf-1",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 70,
            method = HistoryAllocationMethod.SINGLE_DAY_ESTIMATE,
            window = HistoryAllocationWindow(
                windowStartDate = LocalDate.parse(TODAY),
                windowEndDate = LocalDate.parse(TODAY),
                zone = "UTC",
                totalMinutes = 70,
            ),
        )
        val targetedAllocation = HistoryAllocationUi(
            placementId = "leaf-targeted",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 45,
            method = HistoryAllocationMethod.KNOWN_TARGETED_DATE,
            provenance = PlaytimeProvenance(steamMinutes = 45),
        )
        val evidenceAllocation = HistoryAllocationUi(
            placementId = "leaf-evidence",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 30,
            method = HistoryAllocationMethod.EVIDENCE_INFORMED,
            provenance = PlaytimeProvenance(steamMinutes = 30, localTimedMinutes = 15, cloudTimedMinutes = 15),
        )
        val partialAllocation = HistoryAllocationUi(
            placementId = "leaf-partial",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 80,
            method = HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
            provenance = PlaytimeProvenance(steamMinutes = 80, estimatedMinutes = 20),
        )
        val totalMinutes = allocation.minutes + targetedAllocation.minutes + evidenceAllocation.minutes +
            partialAllocation.minutes
        val estimatedMinutes = allocation.minutes + partialAllocation.provenance.estimatedMinutes.toInt()
        val allocationGame = HistoryGameGroup(
            appId = 42L,
            name = "Estimated game",
            iconUrl = "",
            minutesPlayed = totalMinutes,
            sessions = emptyList(),
            allocations = listOf(allocation, targetedAllocation, evidenceAllocation, partialAllocation),
        )
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = listOf(
                HistoryDayGroup(
                    date = TODAY,
                    minutesPlayed = totalMinutes,
                    goalMinutesPlayed = 0,
                    questMet = false,
                    games = listOf(allocationGame),
                    achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
                    estimatedMinutes = estimatedMinutes,
                ),
            ),
        )
        setContent(state)
        composeRule.waitForIdle()

        // Today auto-expands; expand the game to reveal the allocation leaf.
        composeRule.onNode(hasContentDescription("Estimated game", substring = true) and hasStateDescription("Collapsed"))
            .performScrollTo().performClick()
        composeRule.waitForIdle()

        val allocationTag = historyAllocationTestTag("leaf-1")
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(allocationTag))
        composeRule.onNodeWithTag(allocationTag).assertIsDisplayed()
        composeRule.onNodeWithText("1 hr 10 mins estimated · exact session times unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("45 mins · exact session times unavailable")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("30 mins · exact session times unavailable")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 hr 20 mins · 20 mins estimated · exact session times unavailable")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("45 mins estimated · exact session times unavailable").assertDoesNotExist()
        composeRule.onNodeWithText("30 mins estimated · exact session times unavailable").assertDoesNotExist()

        // No clock boundary may be fabricated for unknown-time play, and only the estimated
        // portion is announced as estimated.
        val leafDescription = composeRule.onNodeWithTag(historyAllocationTestTag("leaf-1"))
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .joinToString()
        assertEquals("1 hr 10 mins of estimated playtime, exact session times unavailable", leafDescription)
        assertFalse(leafDescription.contains("~"))
        assertFalse(leafDescription.contains("AM") || leafDescription.contains("PM"))
        assertFalse(leafDescription.contains("live"))
        val targetedDescription = composeRule.onNodeWithTag(historyAllocationTestTag("leaf-targeted"))
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        val evidenceDescription = composeRule.onNodeWithTag(historyAllocationTestTag("leaf-evidence"))
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        val partialDescription = composeRule.onNodeWithTag(historyAllocationTestTag("leaf-partial"))
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertEquals("45 mins, exact session times unavailable", targetedDescription)
        assertEquals("30 mins, exact session times unavailable", evidenceDescription)
        assertEquals("1 hr 20 mins total, 20 mins estimated, exact session times unavailable", partialDescription)

        // Activating the ! opens the single-day explanation, which must not claim a multi-day
        // distribution.
        composeRule.onNodeWithTag(allocationTag).performScrollTo()
        composeRule.onNode(
            hasTestTag(TAG_HISTORY_ESTIMATE_HELP) and
                hasAnyAncestor(hasTestTag(historyAllocationTestTag("leaf-1"))),
        ).performClick()
        composeRule.onNodeWithText("Estimated playtime").assertIsDisplayed()
        composeRule.onNodeWithText("One estimated day", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Split evenly across these dates", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithText("Estimated playtime").assertDoesNotExist()
    }

    @Test
    fun mixedDayAggregateExplainsWindowTotalVersusDayShare() {
        val allocation = HistoryAllocationUi(
            placementId = "agg-1",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 26,
            method = HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
            window = HistoryAllocationWindow(
                windowStartDate = LocalDate.parse(TODAY).minusDays(3),
                windowEndDate = LocalDate.parse(TODAY),
                zone = "UTC",
                totalMinutes = 105,
            ),
        )
        val game = HistoryGameGroup(
            appId = 42L,
            name = "Windowed game",
            iconUrl = "",
            minutesPlayed = 26,
            sessions = emptyList(),
            allocations = listOf(allocation),
        )
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(
                    HistoryDayGroup(
                        date = TODAY,
                        minutesPlayed = 26,
                        goalMinutesPlayed = 0,
                        questMet = false,
                        games = listOf(game),
                        achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
                        estimatedMinutes = 26,
                    ),
                ),
            ),
        )
        composeRule.waitForIdle()

        // The day aggregate carries a visible ! that explains the residual window's total against
        // this day's share of it.
        composeRule.onNodeWithTag(TAG_HISTORY_DAY_ESTIMATE_HELP)
            .performScrollTo().performClick()
        composeRule.onNodeWithText("Estimated playtime").assertIsDisplayed()
        composeRule.onNodeWithText("Shown here · 26 mins", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Recovered · 1 hr 45 mins", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun estimatedControlsAndLeavesRemainLegibleAtLargeFontScale() {
        val allocation = HistoryAllocationUi(
            placementId = "font-1",
            appId = 42L,
            date = LocalDate.parse(TODAY),
            minutes = 26,
            method = HistoryAllocationMethod.MULTI_DAY_ESTIMATE,
            window = HistoryAllocationWindow(
                windowStartDate = LocalDate.parse(TODAY).minusDays(3),
                windowEndDate = LocalDate.parse(TODAY),
                zone = "UTC",
                totalMinutes = 105,
            ),
        )
        val game = HistoryGameGroup(
            appId = 42L,
            name = "Font size target",
            iconUrl = "",
            minutesPlayed = 26,
            sessions = emptyList(),
            allocations = listOf(allocation),
        )
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = listOf(
                HistoryDayGroup(
                    date = TODAY,
                    minutesPlayed = 26,
                    goalMinutesPlayed = 0,
                    questMet = false,
                    games = listOf(game),
                    achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
                    estimatedMinutes = 26,
                ),
            ),
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                BacklogiumTheme {
                    HistoryContent(state = state)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasContentDescription("Font size target", substring = true) and hasStateDescription("Collapsed"))
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        val allocationTag = historyAllocationTestTag("font-1")
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(allocationTag))
        composeRule.onNodeWithTag(allocationTag).assertIsDisplayed()
        composeRule.onNodeWithText("exact session times unavailable", substring = true)
            .assertIsDisplayed()
        composeRule.onNode(
            hasTestTag(TAG_HISTORY_ESTIMATE_HELP) and
                hasAnyAncestor(hasTestTag(historyAllocationTestTag("font-1"))),
        ).assertIsDisplayed()
    }

    @Test
    fun unavailableRecoveryKeepsLastGoodDataAndDisclosesHonestly() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(day(TODAY, game = game())),
                recoveryStatus = RecoveryStatusUi.REMOTE_UNAVAILABLE,
            ),
        )

        composeRule.onNodeWithText(
            "Steam playtime is unavailable right now",
            substring = true,
        ).assertIsDisplayed()
        // Last-good figures stay on screen rather than being cleared or zeroed.
        composeRule.onNodeWithTag(historyDayTestTag(TODAY)).assertIsDisplayed()
    }

    @Test
    fun unchangedReadIsNotPresentedAsKnownRecoveryDebt() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(day(TODAY, game = game())),
                recoveryStatus = RecoveryStatusUi.UNCHANGED_NO_KNOWN_PLAY,
            ),
        )

        composeRule.onNodeWithText(
            "reported its playtime successfully",
            substring = true,
        ).assertIsDisplayed()
    }

    @Test
    fun pendingDateUnknownQuantityIsDisclosedSeparatelyFromDatedRows() {
        setContent(
            HistoryUiState(
                loading = false,
                configured = true,
                today = TODAY,
                days = listOf(day(TODAY, game = game())),
                pendingDateUnknownMinutes = 35,
            ),
        )

        composeRule.onNodeWithTag(TAG_HISTORY_RECOVERY_STATUS).assertIsDisplayed()
        composeRule.onNodeWithText(
            "of recovered play could not be assigned to a date yet",
            substring = true,
        ).assertIsDisplayed()
        // The dated day rows remain normally present.
        composeRule.onNodeWithTag(historyDayTestTag(TODAY)).assertIsDisplayed()
    }

    @Test
    fun cloudActivityItemReturnsToItsVisibleHistorySession() {
        val targetSession = HistorySessionUi(
            id = 72L,
            startAt = 1_758_432_000_000L,
            minutes = 34,
            open = false,
            cloudContribution = SessionCloudContribution(recoveredSharedPlay = ContributionState.PARTIAL),
        )
        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = TODAY,
            days = listOf(day("2026-09-20", game(
                appId = 72L,
                name = "Activity target",
                session = targetSession,
            ))),
            cloudReaderConfigured = true,
        )
        val showingHistory = mutableStateOf(true)
        val reveal = mutableStateOf<HistoryReveal?>(null)

        composeRule.setContent {
            BacklogiumTheme {
                if (showingHistory.value) {
                    HistoryContent(
                        state = state,
                        onOpenCloudActivity = { showingHistory.value = false },
                        reveal = reveal.value,
                        onRevealHandled = { reveal.value = null },
                    )
                } else {
                    CloudActivityContent(
                        state = state,
                        onOpenSession = { item ->
                            reveal.value = HistoryReveal(item.date, item.game.appId, item.session.id)
                            showingHistory.value = true
                        },
                        onBack = { showingHistory.value = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Cloud activity").performClick()
        composeRule.onNodeWithText("Show session").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(historySessionTestTag(targetSession.id))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(historySessionTestTag(targetSession.id)).assertIsDisplayed()
    }

    private fun setContent(state: HistoryUiState) {
        composeRule.setContent {
            BacklogiumTheme {
                HistoryContent(state = state)
            }
        }
    }

    private fun day(date: String, game: HistoryGameGroup? = null) = HistoryDayGroup(
        date = date,
        minutesPlayed = game?.minutesPlayed ?: 0,
        goalMinutesPlayed = 0,
        questMet = game != null,
        games = game?.let(::listOf).orEmpty(),
        achievements = HistoryAchievements(iconUrls = emptyList(), overflowCount = 0),
    )

    private fun game(
        appId: Long = 42L,
        name: String = "Test Game",
        session: HistorySessionUi = HistorySessionUi(
            id = 1L,
            startAt = 1_758_432_000_000L,
            minutes = 45,
            open = false,
        ),
    ) = HistoryGameGroup(
        appId = appId,
        name = name,
        iconUrl = "",
        minutesPlayed = session.minutes,
        sessions = listOf(session),
    )

    private companion object {
        const val TODAY = "2026-09-21"
    }

    private class TestHistoryLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }
}

package com.example.backlogium.ui.history

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.intercept.Interceptor
import coil.request.CachePolicy
import coil.request.ErrorResult
import com.example.backlogium.data.repo.AchievementUnlockSummary
import com.example.backlogium.data.repo.ContributionState
import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.data.repo.SessionCloudContribution
import com.example.backlogium.domain.PlaytimeReadProjector
import com.example.backlogium.domain.SessionCredit
import com.example.backlogium.domain.TimedShareCredit
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35])
class HistoryScreenRegressionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ScreenshotTestActivity>()

    private lateinit var previousLocale: Locale
    private lateinit var previousTimeZone: TimeZone

    @Before
    fun useStableLocaleAndTimeZone() {
        previousLocale = Locale.getDefault()
        previousTimeZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreLocaleAndTimeZone() {
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousTimeZone)
    }

    @Suppress("DEPRECATION") // Capture the artwork policy with an isolated loader.
    @Test
    fun unlockOnlyDayShowsUnknownPlayAndCanExpandWithoutInventingASession() {
        val date = LocalDate.of(2026, 10, 15)
        val progress = DayProgress(date.minusDays(1).toString(), 0, 0, false)
        val days = groupHistory(
            sessions = emptyList(),
            games = emptyList(),
            dailyProgress = listOf(progress),
            achievementUnlocks = listOf(AchievementUnlockSummary(
                99, "https://example.invalid/achievement.png", atUtc(10), "First Steps",
            )),
            zone = ZoneId.of("UTC"),
        )
        val policies = CopyOnWriteArrayList<CachePolicy>()
        val imageLoader = ImageLoader.Builder(composeRule.activity).components {
            add(Interceptor { chain ->
                policies.add(chain.request.networkCachePolicy)
                ErrorResult(null, chain.request, IllegalStateException("Fixture art absent from cache"))
            })
        }.build()
        try {
            composeRule.setContent {
                CompositionLocalProvider(LocalImageLoader provides imageLoader) {
                    BacklogiumTheme {
                        HistoryContent(HistoryUiState(loading = false, today = date.toString(), days = days))
                    }
                }
            }
            composeRule.onNodeWithText("Playtime unknown").assertIsDisplayed()
            composeRule.onNodeWithText("Focus playtime unknown").assertIsDisplayed()
            composeRule.onNodeWithText("Recorded quest outcome unavailable").assertIsDisplayed()
            composeRule.onNodeWithText("First Steps").assertIsDisplayed()
            composeRule.onNodeWithText("App 99").assertIsDisplayed()
            composeRule.onAllNodesWithText("Approximate start", substring = true).assertCountEquals(0)
            composeRule.onNode(hasScrollToIndexAction()).performScrollToKey("day-${progress.date}")
            composeRule.onNodeWithText("Total Gametime · 0 mins").assertIsDisplayed()
            composeRule.onNodeWithText("Quest not met").assertIsDisplayed()
            composeRule.waitUntil { policies.isNotEmpty() }
            assertEquals(setOf(CachePolicy.DISABLED), policies.toSet())
        } finally {
            imageLoader.shutdown()
        }
    }

    @Test
    fun fullyFundedSessionsKeepClockRowsAndCloudActivityEntry() {
        val date = LocalDate.of(2026, 10, 15)
        val zone = ZoneId.of("UTC")
        val ordinaryStart = atUtc(10)
        val cloudStart = atUtc(11)
        val ordinary = playSession(
            id = 81L,
            appId = 10L,
            startAt = ordinaryStart,
            minutes = 20,
            contribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.NONE,
            ),
        )
        val cloudTimed = playSession(
            id = 82L,
            appId = 20L,
            startAt = cloudStart,
            minutes = 30,
            contribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.FULL,
            ),
        )
        val days = groupHistory(
            sessions = listOf(ordinary, cloudTimed),
            games = listOf(
                LibraryGame(appId = 10L, name = "Ordinary target", iconUrl = "", playtimeForever = 0),
                LibraryGame(appId = 20L, name = "Timed target", iconUrl = "", playtimeForever = 0),
            ),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = zone,
            sessionActivities = listOf(
                fullyFundedActivity(ordinary, date),
                fullyFundedActivity(cloudTimed, date),
            ),
        )
        val day = days.single()
        assertEquals(50, day.minutesPlayed)
        assertEquals(
            mapOf("Ordinary target" to 20, "Timed target" to 30),
            day.games.associate { it.name to it.minutesPlayed },
        )

        val state = HistoryUiState(
            loading = false,
            configured = true,
            today = date.toString(),
            windowStartDate = date.toString(),
            days = days,
            cloudReaderConfigured = true,
        )
        val showCloudActivity = mutableStateOf(false)
        composeRule.mainClock.autoAdvance = true
        composeRule.setContent {
            BacklogiumTheme {
                if (showCloudActivity.value) {
                    CloudActivityContent(state = state)
                } else {
                    HistoryContent(
                        state = state,
                        onOpenCloudActivity = { showCloudActivity.value = true },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total Gametime · 50 mins").assertIsDisplayed()
        composeRule.onNodeWithText("Ordinary target").performScrollTo().performClick()
        composeRule.onNodeWithText("Approximate start: ${UiFormat.timeOfDay(ordinaryStart)} · Recorded: 20 mins", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Includes 20 mins funded from Steam on this date").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Timed target").performScrollTo().performClick()
        composeRule.onNodeWithText("Approximate start: ${UiFormat.timeOfDay(cloudStart)} · Recorded: 30 mins", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Includes 30 mins funded from Steam on this date").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag(TAG_HISTORY_CLOUD_MARK).assertCountEquals(1)

        composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        composeRule.onNodeWithText("Cloud activity").performClick()
        composeRule.onNodeWithText("Cloud-timed Steam play · 1 contribution").assertIsDisplayed()
        composeRule.onNodeWithText("Timed target").assertIsDisplayed()
        composeRule.onNodeWithText(
            "${formatHistoryDate(date.toString())} · ${UiFormat.approxTime(cloudStart)} · 30 mins",
        ).assertIsDisplayed()
        composeRule.onAllNodesWithText("Ordinary target").assertCountEquals(0)
    }

    @Test
    fun laterFocusFlagDoesNotChangeHistoricalFocusLabelOrStoredCredit() {
        val date = LocalDate.of(2026, 10, 15)
        val session = playSession(
            id = 91L,
            appId = 10L,
            startAt = atUtc(10),
            minutes = 60,
            contribution = SessionCloudContribution(
                recoveredSharedPlay = ContributionState.NONE,
                timingInformedSteamPlay = ContributionState.NONE,
            ),
        )
        val progress = DayProgress(
            date = date.toString(),
            minutesPlayed = 60,
            goalMinutesPlayed = 0,
            questMet = false,
        )

        fun grouped(isGoal: Boolean) = groupHistory(
            sessions = listOf(session),
            games = listOf(LibraryGame(
                appId = 10L,
                name = "History target",
                iconUrl = "",
                playtimeForever = 0,
                isGoal = isGoal,
            )),
            dailyProgress = listOf(progress),
            achievementUnlocks = emptyList(),
            zone = ZoneId.of("UTC"),
        ).single()

        val whenPlayed = grouped(isGoal = false)
        val afterMarkedFocus = grouped(isGoal = true)
        listOf(whenPlayed, afterMarkedFocus).forEach { historicalDay ->
            assertEquals(60, historicalDay.minutesPlayed)
            assertEquals(0, historicalDay.goalMinutesPlayed)
            assertEquals(60L, historicalDay.activity?.storedMinutes)
            assertEquals(0L, historicalDay.activity?.storedFocusMinutes)
        }

        val days = mutableStateOf(listOf(whenPlayed))
        composeRule.setContent {
            BacklogiumTheme {
                HistoryContent(
                    state = HistoryUiState(
                        loading = false,
                        configured = true,
                        days = days.value,
                        today = date.toString(),
                        windowStartDate = date.toString(),
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        fun assertHistoricalSummary() {
            composeRule.onNodeWithText("Total Gametime · 1 hr").performScrollTo().assertIsDisplayed()
            composeRule.onAllNodesWithText("visible Focus play", substring = true).assertCountEquals(0)
        }

        assertHistoricalSummary()
        days.value = listOf(afterMarkedFocus)
        composeRule.waitForIdle()
        assertHistoricalSummary()
    }

    @Test
    fun gameDetailsActionIsConciseAccessibleAndTargetsEachLongNamedGame() {
        val date = LocalDate.of(2026, 10, 15)
        val firstName = "An Exceptionally Long Game Name That Remains Available to Assistive Technology"
        val secondName = "Another Very Long Game Name That Must Keep Its Own Detail Target"
        val days = groupHistory(
            sessions = listOf(
                playSession(101L, 10L, atUtc(10), 20, noContribution()),
                playSession(102L, 20L, atUtc(11), 15, noContribution()),
            ),
            games = listOf(
                LibraryGame(10L, firstName, "", playtimeForever = 0),
                LibraryGame(20L, secondName, "", playtimeForever = 0),
            ),
            dailyProgress = emptyList(),
            achievementUnlocks = emptyList(),
            zone = ZoneId.of("UTC"),
        )
        val openedApps = mutableListOf<Long>()
        composeRule.setContent {
            BacklogiumTheme {
                HistoryContent(
                    state = HistoryUiState(
                        loading = false,
                        configured = true,
                        today = date.plusDays(1).toString(),
                        windowStartDate = date.minusDays(30).toString(),
                        days = days,
                    ),
                    onOpenGame = openedApps::add,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(historyDayTestTag(date.toString())).performClick()
        composeRule.onNodeWithText(firstName).performScrollTo().performClick()
        composeRule.onAllNodesWithText("Game details", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithContentDescription("Open $firstName details")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText(secondName).performScrollTo().performClick()
        composeRule.onAllNodesWithText("Game details", useUnmergedTree = true).assertCountEquals(2)
        composeRule.onNodeWithContentDescription("Open $secondName details")
            .performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf(10L, 20L), openedApps)
    }

    private fun playSession(
        id: Long,
        appId: Long,
        startAt: Long,
        minutes: Int,
        contribution: SessionCloudContribution,
    ) = PlaySession(
        id = id,
        appId = appId,
        startAt = startAt,
        minutes = minutes,
        open = false,
        endAt = startAt + minutes * 60_000L,
        cloudContribution = contribution,
    )

    private fun noContribution() = SessionCloudContribution(
        recoveredSharedPlay = ContributionState.NONE,
        timingInformedSteamPlay = ContributionState.NONE,
    )

    private fun fullyFundedActivity(session: PlaySession, date: LocalDate) =
        PlaytimeReadProjector.sessionActivities(
            sessions = listOf(
                SessionCredit(
                    id = session.id,
                    appId = session.appId,
                    startAt = session.startAt,
                    minutes = session.minutes,
                    open = session.open,
                    endAt = session.endAt,
                ),
            ),
            timedShares = listOf(
                TimedShareCredit(
                    placementId = "funded-${session.id}",
                    contributionId = "funded-${session.id}",
                    appId = session.appId,
                    sessionId = session.id,
                    minutes = session.minutes.toLong(),
                    creditedDate = date,
                    frozenZone = "UTC",
                ),
            ),
            zone = ZoneId.of("UTC"),
            startDateInclusive = date,
            endDateExclusive = date.plusDays(1),
        ).single()

    private fun atUtc(hour: Int): Long =
        ZonedDateTime.of(2026, 10, 15, hour, 0, 0, 0, ZoneId.of("UTC"))
            .toInstant().toEpochMilli()
}

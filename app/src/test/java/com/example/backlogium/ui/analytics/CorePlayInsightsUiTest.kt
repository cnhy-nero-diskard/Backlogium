package com.example.backlogium.ui.analytics

import com.example.backlogium.domain.AnalyticsWindowBounds
import com.example.backlogium.domain.AnalyticsWindowLength
import com.example.backlogium.domain.AnalyticsWindow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.data.repo.PlaySession
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.MomentumAvailability
import com.example.backlogium.domain.MomentumCandidate
import com.example.backlogium.domain.MomentumGame
import com.example.backlogium.domain.MomentumKey
import com.example.backlogium.domain.MomentumKind
import com.example.backlogium.domain.MomentumRead
import com.example.backlogium.domain.PersonalMomentum
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.completedWeeks
import com.example.backlogium.ui.components.RecoveryExplanationKind
import com.example.backlogium.ui.components.RecoveryWindowShare
import com.example.backlogium.ui.screenshot.ScreenshotTest
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.example.backlogium.ui.util.UiFormat
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w320dp-h720dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Category(ScreenshotTest::class)
class CorePlayInsightsUiTest {
    @get:Rule val rule = createAndroidComposeRule<ScreenshotTestActivity>()
    private lateinit var previousLocale: java.util.Locale
    private lateinit var previousZone: java.util.TimeZone
    @Before fun configureLocale() {
        previousLocale = java.util.Locale.getDefault()
        previousZone = java.util.TimeZone.getDefault()
        java.util.Locale.setDefault(java.util.Locale.US)
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
    }
    @After fun restoreLocale() {
        java.util.Locale.setDefault(previousLocale)
        java.util.TimeZone.setDefault(previousZone)
    }
    private val date = LocalDate.of(2026, 11, 27)
    private val scope = "Nov 14, 2026 – Nov 27, 2026"
    private fun momentumFixture(availability: MomentumAvailability): MomentumUiState {
        val key = MomentumKey("fixture", date, ZoneId.of("UTC"))
        val candidates = listOf(
            MomentumCandidate(MomentumGame(1, "Fixture game", ""), 120, 80, 2, MomentumKind.GROWTH),
            MomentumCandidate(MomentumGame(2, "Newly recorded game", ""), 90, 0, 2, MomentumKind.NEWLY_RECORDED),
        )
        return MomentumUiState(MomentumRead(key, PersonalMomentum(
            key, completedWeeks(date), availability,
            if (availability == MomentumAvailability.CANDIDATES) candidates else emptyList(),
        )))
    }

    private fun fixture(count: Int = 90): AnalyticsUiState {
        val window = AnalyticsWindow(date, if (count > 180) AnalyticsWindowLength.ONE_YEAR else if (count > 60) AnalyticsWindowLength.NINETY_DAYS else AnalyticsWindowLength.TWO_WEEKS)
        val days = (count - 1 downTo 0).map { offset ->
            AnalyticsDay(
                date.minusDays(offset.toLong()),
                minutes = when (offset) { 0 -> 60; 3 -> 20; else -> 0 },
                questMet = when (offset) { 3 -> true; 2 -> false; else -> null },
            )
        }
        val outcomes = deriveAnalyticsQuestOutcomeSummary(days)
        return AnalyticsUiState(loading = false, window = window, windowBounds = window.resolve(),
            dailyMinutes = days, gamesByDate = mapOf(date to listOf(AnalyticsGame(1, "Fixture game", "", 60))),
            topGames = listOf(AnalyticsGame(1, "Fixture game", "", 60)), variety = AnalyticsVariety(1, listOf(1)),
            focusShare = AnalyticsFocusShare(60, 80), activeQuestConsistency = deriveActiveQuestConsistency(days),
            questMetDaysCount = outcomes.metDays, questOutcomesAvailableDayCount = outcomes.availableDays,
            questOutcomesUnavailableDayCount = outcomes.unavailableDays,
            playMix = listOf(AnalyticsPlayShare(1, 60, 100.0)), sessionInsights = SessionInsights(2, 30, 40, 30.0, listOf(1, 1, 0, 0)))
    }

    private fun advancedFixture(): AnalyticsUiState {
        val state = fixture(14)
        val totals = listOf(com.example.backlogium.domain.DatedCreditedTotal(date, 61, mapOf(1L to 61L)))
        val session = com.example.backlogium.data.repo.PlaySession(1, 1,
            date.atTime(23, 30).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli(), 61, false)
        val unlock = com.example.backlogium.data.repo.DatedAchievementEvidence(1, "fixture", "Fixture unlock", session.startAt, 1.0)
        return state.copy(genreMix = deriveGenreMix(totals, mapOf(1L to listOf(
            com.example.backlogium.data.repo.GameGenre("a", "Action"), com.example.backlogium.data.repo.GameGenre("p", "Puzzle")))),
            clockMatrix = deriveClockMatrix(listOf(session), ZoneId.of("UTC")),
            timeOfDayPattern = deriveTimeOfDayPattern(listOf(session), ZoneId.of("UTC")),
            achievementActivity = AnalyticsAchievementActivity(listOf(unlock),
                completions = listOf(com.example.backlogium.data.repo.DatedCompletionEvidence(2, session.startAt)), rarity = mapOf(com.example.backlogium.gamification.RarityTier.LEGENDARY to 1), unsupportedUnlocks = 2, unsupportedCompletions = 1),
            records = deriveRecords(totals, listOf(session), mapOf(1L to com.example.backlogium.data.repo.RecordedActivityBounds(date.minusDays(60), date.minusDays(31))), listOf(unlock)),
            gameNames = mapOf(1L to "Fixture game", 2L to "The Game With A Long Edition Name"), insightsZone = ZoneId.of("UTC"),
            rarityBreakdown = RarityBreakdown(legendary = 4),
            rarestAchievements = listOf(AnalyticsRarityAchievement(1, "Fixture game", "Lifetime unlock", 0.1, com.example.backlogium.gamification.RarityTier.LEGENDARY)),
        )
    }

    private fun busiestDayFixture(
        date: LocalDate,
        totalMinutes: Long,
        estimatedMinutes: Int,
        sessions: List<PlaySession>,
        share: RecoveryWindowShare? = null,
    ): AnalyticsUiState {
        val totals = listOf(DatedCreditedTotal(date, totalMinutes, mapOf(1L to totalMinutes)))
        val window = AnalyticsWindow(date, AnalyticsWindowLength.TWO_WEEKS)
        return AnalyticsUiState(
            loading = false,
            window = window,
            windowBounds = window.resolve(),
            dailyMinutes = listOf(AnalyticsDay(date, totalMinutes.toInt(), estimatedMinutes)),
            records = deriveRecords(totals, sessions, emptyMap(), emptyList()),
            estimatedSharesByDate = share?.let { mapOf(date to listOf(it)) }.orEmpty(),
            gameNames = mapOf(1L to "Fixture game"),
            insightsZone = ZoneId.of("UTC"),
        )
    }

    private fun alignAdvancedTitle(title: String, useContentDescription: Boolean = false) {
        val node = (if (useContentDescription) rule.onNodeWithContentDescription(title) else rule.onNodeWithText(title))
            .performScrollTo()
        val offset = node.fetchSemanticsNode().boundsInRoot.top - 16f
        rule.onNodeWithTag("advanced-scroll").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, offset) }
        rule.waitForIdle()
    }

    @Test fun advancedValuesAndRecordsRemainReachableOfflineAtLargeText() {
        rule.setContent { BacklogiumTheme(darkTheme = true) { CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("advanced-scroll")) {
                AnalyticsSessionCard(advancedFixture())
                AdvancedPlayInsights(advancedFixture(), scope)
            }
        } } }
        rule.onNodeWithText("Session length").assertDoesNotExist()
        alignAdvancedTitle("When you play")
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-clock-large/dark/narrow.png")
        rule.onNodeWithContentDescription("Afternoon").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Friday · Night: 61 min").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("List view").performScrollTo().performClick()
        rule.onNodeWithTag("analytics-clock-MONDAY-MORNING").performScrollTo()
            .assertTextContains("Morning").assertTextContains("0 min").assertIsDisplayed()
        rule.onNodeWithContentDescription("Grid view").performScrollTo().performClick()
        rule.onNodeWithText("Genres").performScrollTo().performClick()
        alignAdvancedTitle("Genres")
        rule.onNode(hasText("Action") and hasText("50%")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Drift").assertIsNotEnabled()
        rule.onNodeWithText("30.5 min").assertDoesNotExist()
        rule.onNodeWithContentDescription("About genres").performScrollTo().performClick()
        rule.onNodeWithTag("analytics-genre-a").performScrollTo().assertIsDisplayed()
            .assertTextContains("Action").assertTextContains("30.5 min").assertTextContains("50%")
        rule.onNodeWithText("Drift needs a comparable earlier period.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("OK").performClick()
        rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().assertTextContains("1 dated unlock")
        rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().performClick()
        alignAdvancedTitle("Unlocks by rarity")
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-achievements-large/dark/narrow.png")
        rule.onNodeWithText("Unlocks needing a date or confirmation").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-unlocks-rarity-LEGENDARY").performScrollTo()
            .assertTextContains("Legendary").assertTextContains("1").assertIsDisplayed()
        rule.onNodeWithText("The Game With A Long Edition Name").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().performClick()
        rule.onNodeWithText("Records").performScrollTo().performClick()
        rule.onNodeWithTag("analytics-record-session").performScrollTo()
            .assertTextContains("Longest session").assertTextContains("1 hr 1 min").assertIsDisplayed()
        alignAdvancedTitle("Records")
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-records-large/dark/narrow.png")
        rule.onNodeWithText("Longest break").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Fixture unlock").performScrollTo().assertIsDisplayed()
    }

    @Test fun busiestDayEstimateAndExplanationFollowTheSelectedPeriod() {
        val mixedDate = date
        val allocatedDate = date.plusDays(14)
        val timedDate = date.plusDays(28)
        val mixed = busiestDayFixture(
            mixedDate,
            totalMinutes = 120,
            estimatedMinutes = 40,
            sessions = listOf(
                PlaySession(1, 1, mixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(), 80, false),
                PlaySession(2, 1, mixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(), 999, true),
            ),
            share = RecoveryWindowShare(
                RecoveryExplanationKind.MULTI_DAY_ESTIMATE,
                mixedDate.minusDays(1), mixedDate, "UTC", 80, 40, mixedDate,
            ),
        )
        val allocationOnly = busiestDayFixture(
            allocatedDate,
            totalMinutes = 75,
            estimatedMinutes = 75,
            sessions = emptyList(),
            share = RecoveryWindowShare(
                RecoveryExplanationKind.SINGLE_DAY_ESTIMATE,
                allocatedDate, allocatedDate, "UTC", 75, 75, allocatedDate,
            ),
        )
        val timedOnly = busiestDayFixture(
            timedDate,
            totalMinutes = 90,
            estimatedMinutes = 0,
            sessions = listOf(PlaySession(
                3, 1, timedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(), 90, false,
            )),
        )
        val periods = listOf(mixed, allocationOnly, timedOnly)
        val selected = mutableStateOf(0)

        rule.setContent {
            BacklogiumTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { selected.value++ }) { Text("Next period") }
                    val state = periods[selected.value]
                    AdvancedPlayInsights(state, UiFormat.dateRange(state.windowBounds.start, state.windowBounds.endInclusive))
                }
            }
        }

        rule.onNodeWithText("Busiest day · 2h · 40 mins estimated").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-busy-summary-help")
            .assert(hasAnyDescendant(hasTestTag("analytics-record-busy-summary-estimate-help")))
        rule.onNodeWithTag("analytics-record-busy-summary-estimate-help").assertIsDisplayed()
            .assert(hasContentDescription("Estimated playtime — show explanation"))
            .performClick()
        rule.onNodeWithText("Recovered · 1 hr 20 mins").assertIsDisplayed()
        rule.onNodeWithText("Shown here · 40 mins").assertIsDisplayed()
        rule.onNodeWithText("Got it").performClick()

        rule.onNodeWithText("Records").performScrollTo().performClick()
        rule.onNodeWithTag("analytics-record-busy-row")
            .assert(hasAnyDescendant(hasTestTag("analytics-record-busy-row-estimate-help")))
        rule.onNode(hasText("2 hrs · 40 mins estimated", substring = true) and
            hasAnyAncestor(hasTestTag("analytics-record-busy-row")), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-session").assertTextContains("1 hr 20 mins")
        rule.onNodeWithText("Busiest-day and game-run records use credited play dates and may include estimated allocations.", substring = true)
            .assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-busy-row-estimate-help").performClick()
        rule.onNodeWithText("Shown here · 40 mins").assertIsDisplayed()
        rule.onNodeWithText("Got it").performClick()

        rule.onNodeWithText("Next period").performScrollTo().performClick()
        rule.onNodeWithText("Busiest day · 1h 15m · 1 hr 15 mins estimated").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-busy-summary-estimate-help").assertIsDisplayed().performClick()
        rule.onNodeWithText("Recovered · 1 hr 15 mins").assertIsDisplayed()
        rule.onNodeWithText("One estimated day").assertIsDisplayed()
        rule.onNodeWithText("Got it").performClick()
        rule.onNodeWithText("Records").performScrollTo().performClick()
        rule.onNodeWithTag("analytics-record-busy-row")
            .assert(hasAnyDescendant(hasTestTag("analytics-record-busy-row-estimate-help")))
        rule.onNode(hasText("1 hr 15 mins · 1 hr 15 mins estimated", substring = true) and
            hasAnyAncestor(hasTestTag("analytics-record-busy-row")), useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-busy-row-estimate-help").performClick()
        rule.onNodeWithText("Recovered · 1 hr 15 mins").assertIsDisplayed()
        rule.onNodeWithText("One estimated day").assertIsDisplayed()
        rule.onNodeWithText("Got it").performClick()

        rule.onNodeWithText("Next period").performScrollTo().performClick()
        rule.onNodeWithText("Busiest day · 1h 30m").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-record-busy-summary-estimate-help").assertDoesNotExist()
        rule.onNodeWithText("Records").performScrollTo().performClick()
        rule.onNode(hasText("1 hr 30 mins") and hasAnyAncestor(hasTestTag("analytics-record-busy-row")),
            useUnmergedTree = true).assertIsDisplayed()
        rule.onNode(hasText("estimated", substring = true) and hasAnyAncestor(hasTestTag("analytics-record-busy-row")),
            useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun genreChartsKeepSharesAndSignedChangesReadableAtLargeText() {
        val play = fixture(14)
        val earlier = AnalyticsWindowBounds(play.windowBounds.start.minusDays(14), play.windowBounds.endInclusive.minusDays(14))
        val genres = listOf("Action", "Adventure", "Strategy", "Massively Multiplayer", "Puzzle", "Sandbox")
            .mapIndexed { index, name -> (index + 1L) to listOf(GameGenre(name.lowercase(), name)) }.toMap()
        val current = deriveGenreMix(listOf(DatedCreditedTotal(date, 100, mapOf(
            1L to 30L, 2L to 25L, 3L to 15L, 4L to 10L, 5L to 8L, 6L to 7L, 7L to 5L,
        ))), genres)
        val previous = deriveGenreMix(listOf(DatedCreditedTotal(earlier.endInclusive, 100, mapOf(
            1L to 10L, 2L to 45L, 3L to 20L, 4L to 12L, 5L to 4L, 6L to 4L, 7L to 5L,
        ))), genres)
        val state = mutableStateOf(play.copy(
            genreMix = current,
            genreDrift = deriveGenreDrift(current, previous, comparable = true),
            comparison = AnalyticsComparison(play.windowBounds, earlier,
                AnalyticsPeriodFacts(100, 1, 7), AnalyticsPeriodFacts(100, 1, 7)),
        ))
        rule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("advanced-scroll")) {
                            AdvancedPlayInsights(state.value, scope)
                        }
                    }
                }
            }
        }
        rule.onNodeWithText("Genres").performClick()
        alignAdvancedTitle("Genres")
        rule.onNodeWithTag("analytics-genre-mix-chart").assertIsDisplayed()
        rule.onNode(hasText("Other genres") and hasText("15%")).assertIsDisplayed()
        rule.onNode(hasText("Unknown genre") and hasText("5%")).assertIsDisplayed()
        rule.onNodeWithText("Sandbox").assertDoesNotExist()
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-genre-large/dark/narrow.png")

        rule.onNodeWithText("Drift").performClick().assertIsSelected()
        rule.onNodeWithTag("analytics-genre-mix-chart").assertDoesNotExist()
        rule.onNode(hasText("Action") and hasText("+20 pp")).assertIsDisplayed()
        rule.onNode(hasText("Adventure") and hasText("-20 pp")).assertIsDisplayed()
        rule.onNodeWithText("vs ${UiFormat.dateRange(earlier.start, earlier.endInclusive)}").assertIsDisplayed()
        rule.onNodeWithText("Drift measures changes in playtime share in percentage points.").assertDoesNotExist()
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-genre-drift-large/dark/narrow.png")
        rule.onNodeWithContentDescription("About genres").performClick()
        rule.onNode(hasText("Unknown genre") and hasText("0 pp")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("OK").performClick()

        rule.runOnIdle { state.value = state.value.copy(genreDrift = deriveGenreDrift(current, current, comparable = true)) }
        rule.onNodeWithText("No change in share").assertIsDisplayed()
    }

    @Test fun tagComparisonKeepsBothSharesReadableAtLargeText() {
        val tagged = mapOf(
            "Story Rich" to listOf(1L, 2L, 3L, 4L), "Psychological Horror" to listOf(2L, 3L, 11L),
            "Open World" to listOf(1L, 5L, 6L), "Turn-Based Tactics" to listOf(6L, 7L, 8L, 9L),
            "Roguelike" to listOf(8L, 9L, 10L, 11L), "Atmospheric" to listOf(1L, 3L, 7L, 10L),
        )
        val play = listOf(DatedCreditedTotal(date, 1_530, mapOf(1L to 610L, 2L to 380L, 3L to 330L, 7L to 90L, 12L to 45L, 13L to 75L)))
        val comparison = deriveTagComparison(
            TagSource.STEAM,
            (1L..12L).map { LibraryGame(it, "Game $it", "", playtimeForever = 0) } +
                LibraryGame(13, "Borrowed game", "", playtimeForever = 0, source = GameSource.FAMILY_SHARED),
            (1L..11L).associateWith { game ->
                GameTags(TagSource.STEAM, tagged.filterValues { game in it }.keys.map { GameTag(it, it) }, checkedAt = 1)
            },
            selected = play, previous = null,
        )
        rule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("advanced-scroll")) {
                            AdvancedPlayInsights(advancedFixture().copy(
                                tagComparison = comparison, gameNames = mapOf(1L to "The Game With A Long Edition Name"),
                            ), scope)
                        }
                    }
                }
            }
        }
        alignAdvancedTitle("Tags owned and played")
        rule.onNodeWithTag("analytics-tags").performClick()
        rule.onNode(hasText("Story Rich") and hasText("93.6% of playtime, 36.4% of owned games") and hasText("+57.3 pp"))
            .assertIsDisplayed()
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-tags-large/dark/narrow.png")
        rule.onNodeWithText("Mostly from The Game With A Long Edition Name").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("so the shares do not add up to 100%", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun clockMatrixHasAnAccessibleValueForEveryDayAndBucket() {
        rule.setContent { BacklogiumTheme(darkTheme = true) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("advanced-scroll")) {
                AnalyticsSessionCard(advancedFixture())
            }
        } }
        rule.onNode(hasText("Finished") and hasText("2")).assertIsDisplayed()
        rule.onNode(hasText("Avg. length") and hasText("30m")).assertIsDisplayed()
        rule.onNode(hasText("Longest session") and hasText("40m")).assertIsDisplayed()
        rule.onNodeWithText("Session details").performScrollTo().performClick()
        rule.onNodeWithText("120+ min").performScrollTo().assertIsDisplayed()
        alignAdvancedTitle("Morning", useContentDescription = true)
        rule.onRoot().captureRoboImage("alternatives/analytics/advanced-clock-values/dark/narrow.png")
        java.time.DayOfWeek.entries.forEach { day -> TimeOfDayBucket.entries.forEach { bucket ->
            val minutes = if (day == java.time.DayOfWeek.FRIDAY && bucket == TimeOfDayBucket.NIGHT) 61 else 0
            val label = bucket.name.lowercase().replaceFirstChar { it.uppercase() }
            rule.onNodeWithContentDescription("${day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US)} · $label: $minutes min")
                .performScrollTo().assertIsDisplayed()
        } }
    }

    @Test fun wholeViewKeepsRetainedDatesAndLifetimeScopeThenClearsAdvancedAccountFacts() {
        val state = mutableStateOf(advancedFixture())
        rule.setContent { BacklogiumTheme { AnalyticsContent(state.value) } }
        rule.onNodeWithText("Achievements").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().assertTextContains("1 dated unlock").assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(updating = true) }
        rule.onNodeWithTag("analytics-achievement-unlocks").assertTextContains("1 dated unlock")
        val earlier = date.minusDays(14)
        rule.runOnIdle {
            state.value = state.value.copy(updating = false,
                window = AnalyticsWindow(earlier, AnalyticsWindowLength.TWO_WEEKS),
                windowBounds = AnalyticsWindow(earlier, AnalyticsWindowLength.TWO_WEEKS).resolve(),
                dailyMinutes = listOf(AnalyticsDay(earlier, 10)), achievementActivity = AnalyticsAchievementActivity())
        }
        rule.onNodeWithTag("analytics-achievement-unlocks").performScrollTo().assertTextContains("0 dated unlocks").assertIsDisplayed()
        rule.onNodeWithTag("analytics-insights-scope").assertTextContains("Nov 13, 2026", substring = true)
        rule.onNodeWithText("Lifetime").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("4 unlocked").assertExists()
        rule.onNodeWithText("Show the rarest achievements").performScrollTo().performClick()
        rule.onNodeWithText("Lifetime unlock").performScrollTo().assertIsDisplayed()
        rule.runOnIdle {
            state.value = AnalyticsUiState(loading = false, window = state.value.window, windowBounds = state.value.windowBounds)
        }
        rule.onNodeWithText("Records").performScrollTo().performClick()
        rule.onNodeWithText("No dated unlocks with rarity").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Fixture unlock", substring = true).assertDoesNotExist()
        rule.onNodeWithText("4 unlocked").assertDoesNotExist()
    }

    @Test fun exactCalendarDateAndMonthNavigationShareInspectorAtLargeText() {
        rule.setContent { BacklogiumTheme(darkTheme = true) { CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { AnalyticsContent(fixture()) } } }
        rule.onNodeWithText("Weekly playtime").assertIsDisplayed()
        // Figures carry no classification; the screen explains its sources once, in its panel.
        rule.onAllNodesWithText("Inferred", substring = true).assertCountEquals(0)
        rule.onNodeWithText("About these numbers").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.provenance_streak_detail)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Close").performClick()
        val chart = rule.onNodeWithTag(TAG_ANALYTICS_CHART)
        val openCalendar = rule.onNodeWithContentDescription("Calendar")
        val novemberQuiet = rule.onNodeWithContentDescription("Thursday, November 26, 2026: 0 mins")
        val novemberActive = rule.onNodeWithContentDescription("Friday, November 27, 2026: 1 hr")

        rule.onNodeWithText("Activity calendar").assertDoesNotExist()
        openCalendar.performScrollTo().performClick()
        novemberActive.assertIsSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Active day"))
        novemberQuiet.assertIsNotSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Quiet day"))
        novemberQuiet.performClick()
        rule.onNodeWithText("Activity calendar").assertDoesNotExist()
        chart.assert(hasContentDescription("Exact-date inspection: Nov 26, 2026", substring = true))

        openCalendar.performScrollTo().performClick()
        novemberQuiet.assertIsSelected()
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithText("October 2026").assertIsDisplayed()
        rule.onNodeWithContentDescription("Next month").performClick()
        novemberQuiet.assertIsSelected()
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithText("Cancel").performClick()
        chart.assert(hasContentDescription("Exact-date inspection: Nov 26, 2026", substring = true))

        openCalendar.performScrollTo().performClick()
        rule.onNode(isDialog()).captureRoboImage("alternatives/analytics/calendar-large/dark/narrow.png")
        rule.onNodeWithContentDescription("Previous month").performClick()
        rule.onNodeWithContentDescription("Thursday, October 1, 2026: 0 mins").performClick()
        chart.assert(hasContentDescription("Exact-date inspection: Oct 1, 2026", substring = true))
        rule.onNodeWithTag(TAG_ANALYTICS_TREND_BUCKET)
            .assertTextContains("Week · ${UiFormat.dateRange(LocalDate.of(2026, 9, 28), LocalDate.of(2026, 10, 4))} · 0 mins")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-mdpi")
    fun analyticsNavigationTargetsRemain48dpAt130PercentText() {
        rule.setContent {
            BacklogiumTheme(darkTheme = true) {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.3f)) {
                    AnalyticsContent(fixture(14))
                }
            }
        }

        listOf(TAG_ANALYTICS_EARLIER, TAG_ANALYTICS_LATER).forEach { tag ->
            rule.onNodeWithTag(tag).assertIsDisplayed()
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        }
        rule.onNodeWithText("Daily playtime").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag(TAG_ANALYTICS_CHART_OPTIONS).performScrollTo().assertIsDisplayed()
        listOf(TAG_ANALYTICS_PREVIOUS_DAY, TAG_ANALYTICS_NEXT_DAY).forEach { tag ->
            rule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        }
        rule.onNodeWithContentDescription("Calendar").performScrollTo().assertIsDisplayed()
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
    }

    @Test fun coreFactsRemainReachableAtLargeText() {
        val initial = fixture(14)
        val currentBounds = requireNotNull(initial.window.resolveActivityBounds(date))
        val previousBounds = requireNotNull(initial.window.comparablePreviousBounds(date))
        val firstRange = "Nov 14"
        val nextWindow = initial.window.stepEarlier()
        val nextCurrentBounds = requireNotNull(nextWindow.resolveActivityBounds(date))
        val nextPreviousBounds = requireNotNull(nextWindow.comparablePreviousBounds(date))
        val nextCurrentRange = "Oct 31"
        val nextPreviousRange = "Oct 17"
        val estimated = initial.copy(
            headline = AnalyticsHeadline.Compared(80, 120),
            dailyMinutes = initial.dailyMinutes.map { if (it.date == date) it.copy(estimatedMinutes = 25) else it },
            familySharedMinutes = 50,
            familySharedEstimatedMinutes = 10,
            familySharedProvenance = PlaytimeProvenance(estimatedMinutes = 10),
            comparison = AnalyticsComparison(
                currentBounds, previousBounds,
                AnalyticsPeriodFacts(80, 2, 1, estimatedMinutes = 25),
                AnalyticsPeriodFacts(120, 3, 2, estimatedMinutes = 40),
            ),
        )
        val state = mutableStateOf(estimated)
        rule.setContent { BacklogiumTheme(darkTheme = true) { CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                CorePlayInsights(state.value, analyticsOverviewSnapshot(state.value))
            }
        } } }
        rule.onNodeWithText("Your play stats").assertIsDisplayed()
        rule.onRoot().captureRoboImage("alternatives/analytics/core-large/dark/narrow.png")
        rule.onNodeWithTag("analytics-daily-average").assertTextContains("40m")
            .assertTextContains("25 mins estimated in this range")
        rule.onNodeWithTag("analytics-focus-share").performScrollTo().assertIsDisplayed()
            .assertTextContains("Current Focus").assertTextContains("60/80 min")
        rule.onNodeWithTag("analytics-quest-results").performScrollTo().assertIsDisplayed()
            .assertTextContains("1/2").assertTextContains("Saved results", substring = true)
        rule.onNodeWithText("More stats").performScrollTo().performClick()
        rule.onNodeWithText("Family Sharing").performScrollTo().assertIsDisplayed()
            .assertTextContains("50 mins")
            // The estimate is printed beside the figure; the classification lives in the screen's panel.
            .assertTextContains("10 mins estimated")
            .assertHasNoClickAction()
        rule.onNodeWithText(firstRange, substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Oct 31", substring = true).performScrollTo()
            .assertTextContains("40 mins estimated in this range", substring = true)
        rule.onNodeWithText("Playtime change").assertTextContains(
            "Change includes estimates from one or both ranges.", substring = true,
        )
        rule.onNodeWithText("Playtime change").performScrollTo()
        rule.onRoot().captureRoboImage("alternatives/analytics/core-estimate-comparison-large/dark/narrow.png")
        rule.onNodeWithTag("analytics-active-quest-results").performScrollTo().assertIsDisplayed()
            .assertTextContains("Quests met").assertTextContains("1/1")
        rule.onNodeWithText("Days without results").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { state.value = estimated.copy(updating = true) }
        rule.onNodeWithText(firstRange, substring = true).performScrollTo().assertExists()
        val nextState = estimated.copy(
            window = nextWindow,
            windowBounds = nextWindow.resolve(),
            headline = AnalyticsHeadline.Compared(45, 90),
            dailyMinutes = listOf(AnalyticsDay(nextCurrentBounds.endInclusive, 45)),
            comparison = AnalyticsComparison(
                nextCurrentBounds, nextPreviousBounds,
                AnalyticsPeriodFacts(45, 1, 1),
                AnalyticsPeriodFacts(90, 2, 1, estimatedMinutes = 10),
            ),
        )
        rule.runOnIdle { state.value = nextState }
        rule.onNodeWithText(firstRange, substring = true).assertDoesNotExist()
        rule.onNodeWithText("More stats").performScrollTo().performClick()
        val nextCurrentRow = rule.onNodeWithText(nextCurrentRange, substring = true)
            .performScrollTo().assertExists()
        assertFalse(nextCurrentRow.fetchSemanticsNode().config[SemanticsProperties.Text]
            .joinToString().contains("estimated", ignoreCase = true))
        rule.onNodeWithText(nextPreviousRange, substring = true)
            .assertTextContains("10 mins estimated in this range", substring = true)
        rule.onNodeWithContentDescription("How we count").performScrollTo().performClick()
        rule.onNodeWithText("Uses your current Focus tags and all visible playtime.").assertIsDisplayed()
        rule.onNodeWithText("Dated recovery estimates count toward totals, averages, family-shared playtime, and comparisons. Labels show each affected range’s estimated portion; recovered playtime may have unknown session times.").assertIsDisplayed()
        rule.onNodeWithText("OK").performClick()
    }

    @Test fun overviewComparisonQualifiesEstimatedBaselineAndChange() {
        val initial = fixture(14)
        val currentBounds = requireNotNull(initial.window.resolveActivityBounds(date))
        val previousBounds = requireNotNull(initial.window.comparablePreviousBounds(date))
        val state = initial.copy(
            headline = AnalyticsHeadline.Compared(80, 120),
            dailyMinutes = initial.dailyMinutes.map { if (it.date == date) it.copy(estimatedMinutes = 25) else it },
            comparison = AnalyticsComparison(
                currentBounds, previousBounds,
                AnalyticsPeriodFacts(80, 2, 1, estimatedMinutes = 25),
                AnalyticsPeriodFacts(120, 3, 2, estimatedMinutes = 40),
            ),
        )
        rule.setContent { BacklogiumTheme { AnalyticsContent(state) } }

        val description = rule.onNodeWithTag("analytics-period-change")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue(description.contains("40 mins estimated"))
        assertTrue(description.contains("Change includes estimates from one or both ranges."))
        rule.onNodeWithText("Change includes estimates from one or both ranges.", substring = true)
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun momentumEvidenceScopeAndHistoryGateStayVisibleAcrossStates() {
        val availability = mutableStateOf(MomentumAvailability.CANDIDATES)
        rule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        PersonalMomentumCard(momentumFixture(availability.value)) {}
                    }
                }
            }
        }

        listOf(
            "candidates" to MomentumAvailability.CANDIDATES,
            "learning" to MomentumAvailability.LEARNING,
            "no-increase" to MomentumAvailability.NO_INCREASE,
        ).forEach { (name, state) ->
            rule.runOnIdle { availability.value = state }
            rule.onNodeWithTag("momentum-scope").assertIsDisplayed()
                .assertTextEquals("Recorded sessions · fixed 7-day comparison · independent of selected period.")
            rule.onNodeWithTag("momentum-tracking-caveat").assertIsDisplayed()
                .assertTextEquals("Gaps in tracking can affect results.")
            when (state) {
                MomentumAvailability.CANDIDATES -> rule.onNodeWithText("Played more").assertIsDisplayed()
                MomentumAvailability.LEARNING -> rule.onNodeWithText(
                    "A finalized session dated on or before the baseline start is needed. This does not prove continuous tracking.",
                ).assertIsDisplayed()
                MomentumAvailability.NO_INCREASE -> rule.onNodeWithText("No standout increases").assertIsDisplayed()
                MomentumAvailability.EMPTY_LIBRARY -> error("Not captured")
            }
            rule.onNode(isDialog()).assertDoesNotExist()
            rule.onNodeWithTag("personal-momentum").captureRoboImage(
                "alternatives/analytics/momentum-$name/dark/narrow.png",
            )
        }
    }

    @Test fun openSessionKeepsStartAttributionWhileFinalizedStatisticsStayUnavailable() {
        val openSession = com.example.backlogium.data.repo.PlaySession(
            id = 1L,
            appId = 1L,
            startAt = date.atTime(19, 0).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli(),
            minutes = 45,
            open = true,
        )
        val ongoing = deriveAnalyticsTimingInsights(listOf(openSession), 45, ZoneId.of("UTC"))
        val allocated = deriveAnalyticsTimingInsights(emptyList(), 45, ZoneId.of("UTC"))
        val game = AnalyticsGame(1, "Fixture game", "", 45)
        val state = mutableStateOf(
            fixture().copy(
                headline = AnalyticsHeadline.LeadingGame(game),
                dailyMinutes = listOf(AnalyticsDay(date, 45)),
                topGames = listOf(game),
                sessionInsights = ongoing.sessionInsights,
                timeOfDayPattern = ongoing.timeOfDayPattern,
                clockMatrix = deriveClockMatrix(listOf(openSession), ZoneId.of("UTC")),
                finalizedSessionStatsUnavailable = ongoing.finalizedStatisticsUnavailable,
                timeOfDayUnavailable = ongoing.timeOfDayUnavailable,
            ),
        )
        rule.setContent { BacklogiumTheme { AnalyticsContent(state.value) } }

        rule.onNodeWithText("Finished-session stats unavailable")
            .performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Peak time: Evening").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Playtime has no session times", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Median session", substring = true).assertDoesNotExist()

        val allocatedGame = game.copy(estimatedMinutes = 45)
        rule.runOnIdle {
            state.value = state.value.copy(
                headline = AnalyticsHeadline.LeadingGame(allocatedGame),
                dailyMinutes = listOf(AnalyticsDay(date, 45, estimatedMinutes = 45)),
                topGames = listOf(allocatedGame),
                gamesByDate = mapOf(date to listOf(allocatedGame)),
                sessionInsights = allocated.sessionInsights,
                timeOfDayPattern = allocated.timeOfDayPattern,
                clockMatrix = AnalyticsClockMatrix(),
                finalizedSessionStatsUnavailable = allocated.finalizedStatisticsUnavailable,
                timeOfDayUnavailable = allocated.timeOfDayUnavailable,
            )
        }

        rule.onNodeWithText("Playtime has no session times")
            .performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Peak time: Evening").assertDoesNotExist()
    }

    @Test fun periodSwitchReplacesLongTrendAndExactDayWithoutRelabellingRetainedData() {
        val state = mutableStateOf(fixture())
        rule.setContent { BacklogiumTheme(darkTheme = true) { AnalyticsContent(state.value) } }
        rule.onNodeWithText("Weekly playtime").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(updating = true) }
        rule.onNodeWithText("Weekly playtime").assertExists()
        rule.runOnIdle { state.value = fixture(300).copy(updating = false) }
        rule.onNodeWithText("Monthly playtime").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { state.value = fixture(14).copy(dailyMinutes = listOf(AnalyticsDay(date.minusDays(1), 20))) }
        rule.onNodeWithTag(TAG_ANALYTICS_CHART).assert(hasContentDescription("Nov 26, 2026", substring = true))
    }
}

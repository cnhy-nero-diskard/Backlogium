package com.example.backlogium.ui.history

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import org.junit.Assert.assertEquals
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.data.repo.*
import com.example.backlogium.domain.UndatedXp
import com.example.backlogium.domain.XpAccounting
import com.example.backlogium.ui.home.HOME_LEVEL_UP_STATIC_TAG
import com.example.backlogium.ui.home.HOME_STREAK_MILESTONE_STATIC_TAG
import com.example.backlogium.ui.home.HomeContent
import com.example.backlogium.ui.home.HomeDailyXp
import com.example.backlogium.ui.home.HomeUiState
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HistoryClarityDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ScreenshotTestActivity>()
    private val today = LocalDate.of(2026, 10, 3)
    private lateinit var oldZone: TimeZone
    @Before fun zone() { oldZone = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    @After fun restore() { TimeZone.setDefault(oldZone) }
    private fun at(day: LocalDate, hour: Int, minute: Int = 0) = day.atTime(hour, minute).atZone(ZoneId.of("UTC")).toInstant().toEpochMilli()

    @Test fun dailyAttributionIsConsistentAcrossHomeAndHistory() {
        val older = today.minusDays(35)
        val achievement = AchievementUnlockSummary(99, null, at(today, 9), "First steps")
        val progress = DayProgress(older.toString(), 55, 20, true)
        val days = groupHistory(emptyList(), emptyList(), listOf(progress), listOf(achievement), ZoneId.of("UTC"))
            .map { it.copy(attributedXp = if (it.evidenceOnly) 40 else 0) }
        val xp = XpAccounting(UndatedXp(playtimeXp = 125, achievementXp = 15), updating = true)
        val loadedOlder = mutableStateOf(false)
        val home = mutableStateOf(false)
        rule.setContent {
            BacklogiumTheme(darkTheme = true) {
                Surface {
                    if (home.value) {
                        HomeContent(HomeUiState(loading = false, todayXp = HomeDailyXp(40, xp)))
                    } else {
                        HistoryContent(
                            HistoryUiState(loading = false, today = today.toString(), xpAccounting = xp,
                                days = if (loadedOlder.value) days else days.take(1), hasOlderHistory = !loadedOlder.value),
                            onLoadOlder = { loadedOlder.value = true },
                        )
                    }
                }
            }
        }
        rule.onNodeWithText("40 XP attributed · current rules").assertIsDisplayed()
        rule.onNodeWithText("Playtime unknown").assertIsDisplayed()
        rule.onNodeWithText("Recorded quest outcome unavailable").assertIsDisplayed()
        rule.onNodeWithText("App 99").assertIsDisplayed()
        screenshot("attributed-unlock")
        rule.onNode(hasScrollToIndexAction()).performScrollToKey("load-older")
        rule.onNodeWithText("Load older").performClick()
        rule.onNode(hasScrollToIndexAction()).performScrollToKey("day-$older")
        rule.onNodeWithText("Total Gametime · 55 mins").assertIsDisplayed()
        rule.onNodeWithText("20 mins of Focus play").assertIsDisplayed()
        rule.onNodeWithText("Quest met").assertIsDisplayed()

        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        rule.onNodeWithText("How XP is attributed").performClick()
        rule.onNodeWithText("Undated XP · 140").assertIsDisplayed()
        rule.onNodeWithText("Close").performClick()
        rule.runOnIdle { home.value = true }
        val todayXp = rule.onNodeWithText("XP attributed today · 40")
        todayXp.performScrollTo().assertIsDisplayed()
        screenshot("attributed-home")
        todayXp.performClick()
        rule.onNodeWithText("XP attribution").assertIsDisplayed()
        rule.onNodeWithText("Undated XP · 140").assertIsDisplayed()
        rule.onNodeWithText("Playtime · 125 XP", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Achievements · 15 XP", substring = true).assertIsDisplayed()
        rule.onNodeWithTag(HOME_LEVEL_UP_STATIC_TAG).assertDoesNotExist()
        rule.onNodeWithTag(HOME_STREAK_MILESTONE_STATIC_TAG).assertDoesNotExist()
        screenshot("attributed-home-accounting")
    }

    private fun fixture(sparse: Boolean): HistoryUiState {
        val games = listOf(LibraryGame(1, "Primary Game", "", playtimeForever = 0),
            LibraryGame(2, "Side Game", "", playtimeForever = 0))
        val sessions = if (sparse) listOf(
            PlaySession(1, 1, at(today, 3), 5, false), PlaySession(2, 1, at(today, 22), 10, false),
        ) else listOf(
            PlaySession(1, 1, at(today, 9), 40, false, cloudContribution = SessionCloudContribution(ContributionState.PARTIAL, ContributionState.FULL)),
            PlaySession(2, 2, at(today, 10), 30, false), PlaySession(3, 1, at(today, 11), 20, true),
            PlaySession(4, 1, at(today.minusDays(1), 23, 50), 80, true),
        )
        val progress = listOf(DayProgress(today.toString(), if (sparse) 5 else 110, 0, true),
            DayProgress(today.minusDays(8).toString(), 60, 0, true))
        return HistoryUiState(loading = false, today = today.toString(), windowStartDate = today.minusDays(29).toString(),
            days = groupHistory(sessions, games, progress, emptyList(), ZoneId.of("UTC")), cloudReaderConfigured = true)
    }

    @Test fun findingLoadedOlderAndEmptyLocalDatesPreservesTheTimeline() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        val state = mutableStateOf(fixture(false).copy(accountId = "first", today = "2026-10-06",
            windowStartDate = "2026-10-02", days = fixture(false).days.take(2)))
        val reads = mutableListOf<Pair<String, LocalDate>>()
        rule.setContent {
            BacklogiumTheme {
                HistoryContent(state.value, observeDate = { account, date ->
                    reads.add(account to date)
                    kotlinx.coroutines.flow.flowOf(state.value.days.first().copy(date = date.toString()))
                })
            }
        }
        fun find(day: Int) {
            rule.onNode(hasScrollToIndexAction()).performScrollToKey("earlier-history-heading")
            rule.onNodeWithText("Find date").performClick()
            rule.onNode(hasText("October $day,", substring = true) and hasClickAction()).performClick()
            rule.onNode(hasText("Find date") and hasAnyAncestor(isDialog())).performClick()
        }
        find(2)
        rule.onNodeWithTag(historyDayTestTag("2026-10-02")).assert(hasStateDescription("Expanded"))
        find(1)
        rule.onNodeWithTag(historyDayTestTag("2026-10-01")).assertIsDisplayed()
        rule.onNodeWithText("Back to History").performClick()
        rule.onNodeWithTag(historyDayTestTag("2026-10-02")).assert(hasStateDescription("Expanded"))
        find(4)
        rule.onNodeWithText("No recorded activity on this date.").assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(accountId = "replacement") }
        rule.onNodeWithText("Back to History").assertDoesNotExist()
        assertEquals(listOf("first" to LocalDate.of(2026, 10, 1)), reads)
    }

    @Test fun mismatchedDayHasSeparateDetailsAndProportionalGameBars() {
        rule.setContent { BacklogiumTheme { HistoryContent(fixture(false)) } }
        rule.onNodeWithText("Total Gametime · 1 hr 30 mins").assertIsDisplayed()
        val share = rule.onNodeWithContentDescription("1 hr of 1 hr 30 mins recorded this day")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(2f / 3f, share.current, 0.001f)
        // Shorter day cards let the list compose a later mismatched day too; this checks the first.
        rule.onAllNodesWithText("Totals differ · View details").onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Stored daily minutes: 110").assertExists()
        rule.onNodeWithText("Close").performClick()
    }

    @Test fun cloudWindowCaptures() {
        val state = mutableStateOf(fixture(false))
        rule.setContent { BacklogiumTheme { Surface { CloudActivityContent(state.value) } } }
        rule.waitForIdle()
        screenshot("cloud-busy")
        rule.runOnIdle { state.value = state.value.copy(days = emptyList()) }
        rule.waitForIdle()
        screenshot("cloud-empty")
    }

    @Test fun mixedAndCollapsedCaptures() {
        val state = fixture(false)
        val extra = HistoryAllocationUi("mixed", 1, today, 10, HistoryAllocationMethod.SINGLE_DAY_ESTIMATE,
            HistoryAllocationWindow(today, today, "UTC", 10))
        val day = state.days.first()
        val game = day.games.first()
        val updated = game.copy(allocations = listOf(extra), recordedMinutes = game.recordedMinutes + 10)
        val games = listOf(updated) + day.games.drop(1)
        val mixed = day.copy(games = games, estimatedMinutes = 10, activity = day.activity?.copy(
            games = day.activity!!.games.map { if (it.appId == 1L) it.copy(minutes = it.minutes + 10) else it }))
        rule.setContent { BacklogiumTheme { Surface { HistoryContent(state.copy(days = listOf(mixed) + state.days.drop(1))) } } }
        rule.onNodeWithText("Primary Game").performClick()
        rule.onNodeWithTag(historyAllocationTestTag("mixed")).performScrollTo().assertIsDisplayed()
        screenshot("mixed")
        rule.onNode(hasScrollToIndexAction()).performScrollToKey("day-${day.date}")
        rule.onNodeWithTag(historyDayTestTag(day.date)).performClick()
        rule.onNodeWithTag(historyDayTestTag(day.date)).assert(hasStateDescription("Collapsed"))
        screenshot("collapsed")
    }

    @Test fun multiGameLight() = capture(false, 1f, false, "multi-light")
    @Test fun multiGameDarkLarge() = capture(true, 1.5f, false, "multi-dark-large")
    @Test fun sparseAndProgressOnlyLight() = capture(false, 1f, true, "sparse-light")

    @Test fun navigationReturnRefreshPagingMidnightAndAccountResetPreserveValidState() {
        val state = mutableStateOf(fixture(false).copy(accountId = "first", hasOlderHistory = true))
        val details = mutableStateOf(false)
        var opens = 0
        var older = 0
        rule.setContent {
            val holder = rememberSaveableStateHolder()
            BacklogiumTheme {
                if (details.value) TextButton(onClick = { details.value = false }) { Text("Back") }
                else holder.SaveableStateProvider("history") {
                    HistoryContent(state.value, onOpenGame = { opens++; details.value = true }, onLoadOlder = { older++ })
                }
            }
        }
        rule.onNodeWithText("Primary Game").performClick()
        rule.onNodeWithContentDescription("Open Primary Game details").performScrollTo().performClick()
        rule.onNodeWithText("Back").performClick()
        rule.onNodeWithTag(historySessionTestTag(1)).assertExists()
        rule.runOnIdle { state.value = state.value.copy(updating = true) }
        rule.onNodeWithTag(historySessionTestTag(1)).assertExists()
        rule.onNode(hasScrollAction()).performScrollToKey("load-older")
        rule.onNodeWithText("Load older").performClick()
        rule.runOnIdle {
            assertEquals(1, opens); assertEquals(1, older)
            state.value = state.value.copy(updating = false, today = today.plusDays(1).toString(), hasOlderHistory = false)
        }
        rule.onNode(hasScrollAction()).performScrollToKey("games-${today}")
        rule.onNodeWithTag(historySessionTestTag(1)).assertExists()
        rule.runOnIdle { state.value = state.value.copy(accountId = "replacement") }
        rule.onNodeWithTag(historySessionTestTag(1)).assertDoesNotExist()
    }

    private fun capture(dark: Boolean, font: Float, sparse: Boolean, name: String) {
        val state = fixture(sparse)
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, font)) {
                BacklogiumTheme(darkTheme = dark) { Surface(color = MaterialTheme.colorScheme.background) {
                    HistoryContent(state, reveal = HistoryReveal(today.toString(), 1, 1))
                } }
            }
        }
        rule.onNodeWithTag(historySessionTestTag(1)).assertExists()
        rule.waitForIdle()
        screenshot(name)
        if (!sparse) {
            val previousDate = today.minusDays(1)
            rule.onNode(hasScrollToIndexAction()).performScrollToKey("day-$previousDate")
            rule.onNodeWithTag(historyDayTestTag(previousDate.toString())).performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToKey("games-$previousDate")
            rule.onAllNodesWithText("Primary Game").onLast().performClick()
            rule.onNodeWithTag(historySessionTestTag(4)).performScrollTo().assertIsDisplayed()
            rule.waitForIdle()
            screenshot("$name-overnight")
        } else {
            rule.onNode(hasScrollToIndexAction()).performScrollToKey("day-${today.minusDays(8)}")
            screenshot("$name-progress-only")
        }
    }

    @Test fun longRecoverySheetNormal() = checkRecoverySheet(1f)
    @Test fun longRecoverySheetLarge() = checkRecoverySheet(1.5f)

    private fun checkRecoverySheet(font: Float) {
        val entries = List(24) { index ->
            HistoryAllocationUi(
                placementId = "recovery-$index", appId = 1, date = today, minutes = index + 1,
                method = HistoryAllocationMethod.entries[index % HistoryAllocationMethod.entries.size],
                window = HistoryAllocationWindow(today.minusDays(1), today, "UTC", index + 1),
            )
        }
        val days = groupHistory(
            emptyList(), listOf(LibraryGame(1, "Primary Game", "", playtimeForever = 0)),
            emptyList(), emptyList(), ZoneId.of("UTC"), allocations = entries,
        )
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, font)) {
                BacklogiumTheme {
                    HistoryContent(HistoryUiState(loading = false, today = today.toString(), days = days))
                }
            }
        }
        rule.onNodeWithTag(TAG_HISTORY_DAY_ESTIMATE_HELP).performScrollTo().performClick()
        rule.waitForIdle()
        screenshot("recovery-$font")
        rule.onNodeWithText("Got it").assertIsDisplayed()
        rule.onAllNodesWithText("Time zone · UTC").onLast().performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Got it").performClick()
        rule.onNodeWithText("Estimated playtime").assertDoesNotExist()
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(100, 2000)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val arguments = InstrumentationRegistry.getArguments()
        val stage = arguments.getString("captureStage") ?: "revised"
        val directory = arguments.getString("additionalTestOutputDir")?.let(::File)
            ?.takeIf { it.isDirectory && it.canWrite() }
            ?: instrumentation.targetContext.getExternalFilesDir(null)
        val file = File(directory, "history-$stage-$name.png")
        file.outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

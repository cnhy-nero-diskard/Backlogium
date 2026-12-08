package com.example.backlogium.ui.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.example.backlogium.ui.screenshot.NARROW_SCREEN_QUALIFIERS
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What the profile says, in visible text and to a screen reader, for each state the ViewModel can
 * produce. Rendering is checked separately by the Roborazzi baselines.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = NARROW_SCREEN_QUALIFIERS)
class PlayerProfileScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private var state by mutableStateOf<PlayerProfileUiState>(PlayerProfileUiState.Loading)
    private var fontScale by mutableStateOf(1f)
    private val identityChanges = mutableListOf<Boolean>()
    private val openedGames = mutableListOf<Long>()
    private var steamOpens = 0

    private var contentSet = false

    /** `setContent` may run once per test; later calls swap the state the content renders. */
    private fun show(shown: PlayerProfileUiState) {
        state = shown
        if (contentSet) {
            compose.waitForIdle()
            return
        }
        contentSet = true
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                BacklogiumTheme {
                    PlayerProfileContent(state, onBack = {}, onIdentityVisibleChange = { identityChanges += it },
                        onOpenGame = { openedGames += it }, onOpenSteamProfile = { steamOpens++ })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun figure(tag: String): SemanticsNode = compose.onNodeWithTag(tag).fetchSemanticsNode()
    private val SemanticsNode.spoken: String
        get() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
    private val SemanticsNode.marker: String get() = config.getOrNull(SemanticsProperties.StateDescription).orEmpty()

    // 4.1 — hero, identity, and what every figure announces

    @Test fun populatedHeroAnnouncesEachFigureWithItsUnitPeriodAndProvenance() {
        show(PlayerProfileFixtures.populated())

        compose.onNodeWithText("Fixture Player").assertExists()
        with(figure("profile-level")) {
            assertEquals("Backlogium level 14, all time. 620 of 900 XP toward the next level, 12,345 XP total", spoken)
            assertEquals("Inferred", marker)
        }
        with(figure("profile-streak")) {
            assertEquals("Streak, all time. 12 days, Longest: 31 days", spoken)
            assertEquals("Inferred", marker)
        }
        // The period is stated once, as the progression section's heading.
        compose.onNodeWithText("All time").assertExists()
        compose.onNodeWithTag("profile-freshness", useUnmergedTree = false)
            .assertTextContains("Last synced")
        compose.onNodeWithContentDescription("Show my Steam name and avatar").assertIsOn()
    }

    @Test fun importedHistoryQualifiesTheLevelInTextAndSemantics() {
        show(PlayerProfileFixtures.sharedAndImported())

        assertTrue(figure("profile-level").spoken.endsWith("12,345 XP total, includes imported Steam history"))
        compose.onNodeWithText("Includes imported Steam history").assertExists()
    }

    @Test fun anUnmetQuestKeepsHomesIntactStreakWording() {
        show(PlayerProfileFixtures.sparse())

        assertTrue(figure("profile-streak").spoken.startsWith("Streak, all time. 3-day streak"))
    }

    @Test fun everyLevelNumberIsTheBacklogiumLevel() {
        for (shown in allStates()) {
            show(shown)
            val unlabelled = Regex("(?i)(?<!backlogium )level\\s*\\d")
            allStrings().forEach { text ->
                assertFalse("unlabelled level in \"$text\" for $shown", unlabelled.containsMatchIn(text))
            }
        }
    }

    @Test fun noIdentifierCredentialOrPresenceAppearsInAnyState() {
        val forbidden = listOf(
            PlayerProfileFixtures.STEAM_ID, "steamcommunity", "/profiles/", "/id/", "API key",
            "Online", "Offline", "In game", "Away", "Snooze", "Steam level", "games owned",
        )
        for (shown in allStates()) {
            show(shown)
            allStrings().forEach { text ->
                forbidden.forEach { assertFalse("\"$it\" in \"$text\" for $shown", text.contains(it, ignoreCase = true)) }
            }
        }
    }

    @Test fun hiddenIdentityShowsTheNeutralPairAndTheToggleCanRestoreIt() {
        show(PlayerProfileFixtures.populated(identityVisible = false))

        compose.onNodeWithText("Steam player").assertExists()
        compose.onNodeWithText("Fixture Player").assertDoesNotExist()
        compose.onNodeWithContentDescription("Show my Steam name and avatar").assertIsOff().performClick()
        assertEquals(listOf(true), identityChanges)
    }

    @Test fun freshnessNamesTheLastSuccessfulSyncOrTheFirstSync() {
        show(PlayerProfileFixtures.syncFailed())
        compose.onNodeWithText("Latest sync failed · figures from", substring = true).assertExists()

        show(PlayerProfileFixtures.neverSynced())
        compose.onNodeWithText("Figures appear after the first sync").assertExists()
        compose.onNodeWithText("Steam player").assertExists()
        compose.onNodeWithTag("profile-level").assertDoesNotExist()
    }

    @Test fun notConnectedShowsNoFiguresAndNoToggle() {
        show(PlayerProfileUiState.NotConnected)

        compose.onNodeWithTag("profile-not-connected").assertExists()
        compose.onNodeWithTag("profile-hero").assertDoesNotExist()
        compose.onNodeWithTag("profile-identity-toggle").assertDoesNotExist()
    }

    // 4.2 — the cards

    @Test fun questFiguresStateTodayAndSeparateTheRuleFromTheMinutes() {
        show(PlayerProfileFixtures.populated())

        with(figure("profile-quest-status")) {
            assertEquals("Today’s quest. Complete", spoken)
            assertEquals("Inferred", marker)
        }
        with(figure("profile-quest-minutes")) {
            assertEquals("Played today. 45 mins of 1 hr played", spoken)
            assertEquals("Tracked", marker)
        }
    }

    @Test fun unavailableCreditSaysSoInsteadOfInProgress() {
        show(PlayerProfileFixtures.creditUnavailable())

        assertEquals("Today’s quest. Recorded quest outcome unavailable", figure("profile-quest-status").spoken)
        compose.onNodeWithText("In progress").assertDoesNotExist()
    }

    @Test fun thirtyDaysStateTheirDatesAndEachFiguresPeriod() {
        show(PlayerProfileFixtures.populated())

        compose.onNodeWithText("Last 30 days").assertExists()
        val activity = PlayerProfileFixtures.activity
        compose.onNodeWithText(UiFormat.dateRange(activity.start, activity.endInclusive)).assertExists()
        with(figure("profile-tracked")) {
            assertEquals("Tracked play, last 30 days. 14 hrs 20 mins", spoken)
            assertEquals("Tracked", marker)
        }
        with(figure("profile-active-days")) {
            assertEquals("Active days, last 30 days. 18 days", spoken)
            assertEquals("Inferred", marker)
        }
        with(figure("profile-quests-met")) {
            assertEquals("Quests met, last 30 days. 9 days", spoken)
            assertEquals("Inferred", marker)
        }
    }

    @Test fun sharedPlayInTheWindowIsNamedInTheTotalsQualifier() {
        show(PlayerProfileFixtures.sharedAndImported())

        with(figure("profile-tracked")) {
            assertEquals("Tracked play, last 30 days. 14 hrs 20 mins, includes family-shared play", spoken)
            assertEquals("Tracked", marker)
        }
        compose.onNodeWithText("Tracked play · includes family-shared play").assertExists()
    }

    @Test fun emptySectionsExplainThemselvesInsteadOfShowingZeros() {
        show(PlayerProfileFixtures.sparse())

        compose.onNodeWithTag("profile-no-activity").assertExists()
        compose.onNodeWithTag("profile-tracked").assertDoesNotExist()
        compose.onNodeWithText("Tracking began", substring = true).assertExists()
        compose.onNodeWithTag("profile-no-unlocks").assertExists()
        compose.onNodeWithTag("profile-rarest").assertDoesNotExist()
        allStrings().forEach { assertFalse("zero result in \"$it\"", it.matches(Regex("0 (days|minutes)"))) }
    }

    @Test fun theRarestUnlockNamesItsRecordedPercentAndInferredTier() {
        show(PlayerProfileFixtures.populated())

        with(figure("profile-rarest-percent")) {
            assertEquals("Unlock rate recorded at sync. 2.1% of players", spoken)
            assertEquals("Observed · Steam snapshot", marker)
        }
        with(figure("profile-rarest-tier")) {
            assertEquals("Rarity tier. Epic", spoken)
            assertEquals("Inferred", marker)
        }
    }

    // 8.2 — the Steam profile action

    @Test fun theSteamActionIsOfferedOnAConnectedProfileAndNamesNoIdentifier() {
        show(PlayerProfileFixtures.populated(identityVisible = false))

        compose.onNodeWithContentDescription("View my profile on Steam").performClick()
        assertEquals(1, steamOpens)

        show(PlayerProfileUiState.NotConnected)
        compose.onNodeWithTag("profile-steam-link").assertDoesNotExist()
    }

    // 4.3 — highlights open their game

    @Test fun activatingAHighlightOpensItsGame() {
        show(PlayerProfileFixtures.populated())

        listOf("profile-rarest", "profile-recent-0", "profile-recent-2").forEach {
            compose.onNodeWithTag(it).performScrollTo().performClick()
        }

        assertEquals(listOf(620L, 730L, 440L), openedGames)
    }

    // 4.4 — the first viewport and large type

    @Test fun theHeroAndFreshnessFitTheFirstCompactViewport() {
        for (shown in listOf(PlayerProfileFixtures.populated(), PlayerProfileFixtures.syncFailed(), PlayerProfileFixtures.longName())) {
            show(shown)
            val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
            listOf("profile-hero", "profile-level", "profile-streak", "profile-freshness").forEach { tag ->
                val bounds = figure(tag).boundsInRoot
                assertTrue("$tag at $bounds leaves $viewport", bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
            }
        }
    }

    @Test fun aLongNameWrapsToTwoLinesThenTruncates() {
        show(PlayerProfileFixtures.longName())

        val layout = textLayout(compose.onNodeWithTag("profile-name"))
        assertEquals(2, layout.lineCount)
        assertTrue(layout.isTruncated())
    }

    @Test fun largeTypeReflowsWithoutTruncatingAnyLabelUnitPeriodOrQualifier() {
        fontScale = 2f
        for (shown in listOf(PlayerProfileFixtures.populated(), PlayerProfileFixtures.sharedAndImported(), PlayerProfileFixtures.sparse())) {
            show(shown)
            // Provenance markers are cleared from semantics (their text is the node's state
            // description), and they set no line limit, so they wrap rather than truncate.
            textNodes(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).forEach { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()
                assertFalse("\"$text\" is truncated at 2× type", layouts.single().isTruncated())
            }
        }
    }

    private fun allStates(): List<PlayerProfileUiState> = listOf(
        PlayerProfileUiState.Loading, PlayerProfileUiState.NotConnected,
        PlayerProfileFixtures.populated(), PlayerProfileFixtures.populated(identityVisible = false),
        PlayerProfileFixtures.sparse(), PlayerProfileFixtures.neverSynced(), PlayerProfileFixtures.syncFailed(),
        PlayerProfileFixtures.sharedAndImported(), PlayerProfileFixtures.creditUnavailable(),
    )

    /** Every string the profile exposes: visible text, descriptions, states, and action labels. */
    private fun allStrings(): List<String> = buildList {
        fun visit(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            node.config.getOrNull(SemanticsProperties.StateDescription)?.let { add(it) }
            node.config.getOrNull(SemanticsActions.OnClick)?.label?.let { add(it) }
            node.children.forEach(::visit)
        }
        visit(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }

    private fun textNodes(node: SemanticsNode): List<SemanticsNode> =
        listOfNotNull(node.takeIf { SemanticsActions.GetTextLayoutResult in it.config }) +
            node.children.flatMap(::textNodes)

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }
}

/**
 * Text that lost characters: ellipsized, cut short of its end, clipped vertically, or drawn past its
 * box. `hasVisualOverflow` alone also flags a fully laid-out one-line text whose paragraph was laid
 * out at the max width but sized to its content.
 */
private fun TextLayoutResult.isTruncated(): Boolean {
    val last = lineCount - 1
    return didOverflowHeight || isLineEllipsized(last) ||
        getLineEnd(last, visibleEnd = true) < layoutInput.text.trimEnd().length ||
        (0..last).any { getLineRight(it) > size.width + 0.5f }
}

private fun SemanticsNodeInteraction.assertTextContains(text: String): SemanticsNodeInteraction = apply {
    val node = fetchSemanticsNode()
    val all = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
    assertTrue("\"$text\" not in \"$all\"", all.contains(text))
}

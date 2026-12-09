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
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.intercept.Interceptor
import coil.request.ErrorResult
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
import java.util.concurrent.atomic.AtomicInteger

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

    // 4.1 — hero, identity, and what every figure announces

    @Test fun populatedHeroAnnouncesEachFigureWithItsUnitAndPeriod() {
        show(PlayerProfileFixtures.populated())

        compose.onNodeWithText("Fixture Player").assertExists()
        assertEquals(
            "Backlogium level 14, all time. 620 of 900 XP toward the next level, 12,345 XP total",
            figure("profile-level").spoken,
        )
        assertEquals("Streak, all time. 12 days, Best streak: 31 days", figure("profile-streak").spoken)
        // Progression, the local unlock count, and the independently cropped highlights section name their period.
        assertEquals(3, compose.onAllNodesWithText("All time").fetchSemanticsNodes().size)
        compose.onNodeWithTag("profile-freshness", useUnmergedTree = false)
            .assertTextContains("Last synced")
        // The identity preference sits behind the overflow, not in the screenshot-bound hero.
        compose.onNodeWithContentDescription("More options").assertHasClickAction()
        compose.onNodeWithText("Show my Steam name and avatar").assertDoesNotExist()
    }

    @Test fun oneStatsButtonOpensTheExplanationsAtLargeType() {
        fontScale = 2f
        show(PlayerProfileFixtures.imported())
        assertEquals(1, textLayout(compose.onNodeWithText("Profile")).lineCount)

        val sourceNotes = listOf(
            "Your XP includes imported Steam history.",
            "Steam playtime, games owned, and Steam level are Steam’s figures as of your last sync. They include hidden games and match Settings.",
            "Achievements unlocked counts the unlocks Backlogium has synced from Steam, including hidden games.",
            "Active days and quests met count the days Backlogium has tracked since it began tracking your play.",
        )
        sourceNotes.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        assertFalse(allStrings().any { it in listOf("Inferred", "Tracked", "Observed", "Observed · Steam snapshot") })
        listOf(
            "profile-level", "profile-streak", "profile-steam-playtime", "profile-games-owned", "profile-steam-level",
            "profile-achievements-unlocked", "profile-active-days", "profile-quests-met", "profile-rarest-percent", "profile-rarest-tier",
        ).forEach { compose.onNodeWithTag(it, useUnmergedTree = true).assertHasNoClickAction() }

        compose.onNodeWithText("About stats").assertHasClickAction().performClick()
        compose.onNodeWithText("Level and streak").assertExists()
        sourceNotes.forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithText("Steam provides your unlock dates", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        sourceNotes.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test fun anUnmetQuestKeepsHomesIntactStreakWording() {
        show(PlayerProfileFixtures.sparse())

        assertTrue(figure("profile-streak").spoken.startsWith("Streak, all time. 3-day streak"))
    }

    @Test fun everyLevelNumberIsTheBacklogiumLevel() {
        for (shown in allStates()) {
            show(shown)
            // A level number is always named as Backlogium's or Steam's.
            val unlabelled = Regex("(?i)(?<!backlogium |steam )level\\s*\\d")
            allStrings().forEach { text ->
                assertFalse("unlabelled level in \"$text\" for $shown", unlabelled.containsMatchIn(text))
            }
        }
    }

    @Test fun noIdentifierCredentialOrPresenceAppearsInAnyState() {
        val forbidden = listOf(
            PlayerProfileFixtures.STEAM_ID, "steamcommunity", "/profiles/", "/id/", "API key",
            "Online", "Offline", "In game", "Away", "Snooze",
        )
        for (shown in allStates()) {
            show(shown)
            allStrings().forEach { text ->
                forbidden.forEach { assertFalse("\"$it\" in \"$text\" for $shown", text.contains(it, ignoreCase = true)) }
            }
        }
    }

    @Test fun identityActionsHideAndRestoreThePersona() {
        show(PlayerProfileFixtures.populated())
        compose.onNodeWithTag("profile-overflow").performClick()
        compose.onNodeWithTag("profile-identity-toggle").assertIsOn().performClick()
        assertEquals(listOf(false), identityChanges)

        show(PlayerProfileFixtures.populated(identityVisible = false))

        compose.onNodeWithText("Steam player").assertExists()
        compose.onNodeWithText("Fixture Player").assertDoesNotExist()
        compose.onNodeWithTag("profile-overflow").performClick()
        compose.onNodeWithTag("profile-identity-toggle").assertIsOff().performClick()
        assertEquals(listOf(false, true), identityChanges)
    }

    @Test fun freshnessNamesTheLastSuccessfulSyncOrTheFirstSync() {
        val failed = PlayerProfileFixtures.syncFailed()
        show(failed)
        val lastSuccessAt = (failed.freshness as ProfileFreshness.LastAttemptFailed).lastSuccessAt
        compose.onNodeWithTag("profile-freshness").assertTextContains("Showing progress from your last sync on ${UiFormat.dateTime(lastSuccessAt)}")

        show(PlayerProfileFixtures.neverSynced())
        compose.onNodeWithText("Your progress and achievements will appear after your first Steam sync.").assertExists()
        compose.onNodeWithText("Steam player").assertExists()
        compose.onNodeWithTag("profile-level").assertDoesNotExist()
        compose.onNodeWithTag("profile-lifetime").assertDoesNotExist()
        compose.onNodeWithTag("profile-highlights").assertDoesNotExist()
        compose.onNodeWithText("About stats").assertDoesNotExist()
    }

    @Test fun notConnectedShowsNoFiguresAndNoToggle() {
        show(PlayerProfileUiState.NotConnected)

        compose.onNodeWithTag("profile-not-connected").assertExists()
        compose.onNodeWithTag("profile-hero").assertDoesNotExist()
        compose.onNodeWithTag("profile-identity-toggle").assertDoesNotExist()
    }

    // 9.4 — the lifetime record

    @Test fun lifetimeFiguresNameSteamsAndStateTheirPeriod() {
        show(PlayerProfileFixtures.populated())

        compose.onNodeWithText("Lifetime").assertExists()
        compose.onNodeWithText("From Steam").assertExists()
        // Formatted as Settings formats the same figure.
        assertEquals("Steam playtime, all time, from Steam. 1840 hrs", figure("profile-steam-playtime").spoken)
        assertEquals("Games owned, all time, from Steam. 312 games", figure("profile-games-owned").spoken)
        assertEquals("Steam level, all time, from Steam. 42", figure("profile-steam-level").spoken)
        assertEquals("Achievements unlocked, all time. 2,114 achievements", figure("profile-achievements-unlocked").spoken)
        val since = UiFormat.date((PlayerProfileFixtures.lifetime.tracked as ProfileTracked.Since).start)
        compose.onNodeWithText("Tracked by Backlogium since $since").assertExists()
        assertEquals("Active days, tracked since $since. 211 days", figure("profile-active-days").spoken)
        assertEquals("Quests met, tracked since $since. 96 days", figure("profile-quests-met").spoken)
    }

    @Test fun locallySyncedUnlocksStaySeparateWhenSteamFiguresAreUnavailable() {
        show(
            PlayerProfileFixtures.populated().copy(
                lifetime = PlayerProfileFixtures.lifetime.copy(steam = null),
            ),
        )

        compose.onNodeWithText("From Steam").assertDoesNotExist()
        assertEquals("Achievements unlocked, all time. 2,114 achievements", figure("profile-achievements-unlocked").spoken)
        assertTrue(figure("profile-active-days").spoken.startsWith("Active days, tracked since "))
    }

    @Test fun noDailyOrWindowedFigureAppearsInAnyState() {
        val windowed = listOf("Today’s quest", "Played today", "Last 30 days", "last 30 days", "In progress")
        for (shown in allStates()) {
            show(shown)
            allStrings().forEach { text ->
                windowed.forEach { assertFalse("\"$it\" in \"$text\" for $shown", text.contains(it)) }
            }
        }
    }

    @Test fun emptySectionsExplainThemselvesInsteadOfShowingZeros() {
        show(PlayerProfileFixtures.sparse())

        compose.onNodeWithTag("profile-no-tracked-history").assertExists()
        compose.onNodeWithTag("profile-active-days").assertDoesNotExist()
        compose.onNodeWithTag("profile-achievements-unlocked").assertDoesNotExist()
        // Steam's own figures do not depend on Backlogium's tracking, and a missing level is omitted.
        compose.onNodeWithTag("profile-games-owned").assertExists()
        compose.onNodeWithTag("profile-steam-level").assertDoesNotExist()
        compose.onNodeWithTag("profile-no-unlocks").assertExists()
        compose.onNodeWithTag("profile-rarest").assertDoesNotExist()
        allStrings().forEach { assertFalse("zero result in \"$it\"", it.matches(Regex("0 (days|minutes|achievements)"))) }
    }

    @Test fun theRarestUnlockShowsItsPercentAndTier() {
        show(PlayerProfileFixtures.populated())

        val spokenPercent = "Rarest unlock, all time. 2.1% of players"
        assertEquals(
            spokenPercent,
            compose.onNodeWithTag("profile-rarest-percent", useUnmergedTree = true).fetchSemanticsNode().spoken,
        )
        assertTrue(compose.onNodeWithTag("profile-rarest").fetchSemanticsNode().spoken.contains(spokenPercent))
        val tier = compose.onNodeWithTag("profile-rarest-tier", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("Rarity tier. Epic", tier.spoken)
        assertEquals("Common", figure("profile-recent-0").config[SemanticsProperties.StateDescription])
    }

    // 8.2 — the Steam profile action

    @Test fun theSteamActionIsOfferedOnAConnectedProfileAndNamesNoIdentifier() {
        show(PlayerProfileFixtures.populated(identityVisible = false))

        compose.onNodeWithContentDescription("View on Steam").performClick()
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
            val viewport = compose.onRoot().getUnclippedBoundsInRoot()
            listOf("profile-hero", "profile-level", "profile-streak", "profile-freshness").forEach { tag ->
                val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertTrue("$tag at $bounds leaves $viewport", bounds.top >= viewport.top && bounds.bottom <= viewport.bottom)
            }
        }
    }

    @Test fun aFailedAvatarLoadShowsTheThemedFallback() {
        // Every other fixture has no avatar URL; this one has a URL whose load fails.
        val attempted = AtomicInteger()
        val failing = ImageLoader.Builder(compose.activity).components {
            add(Interceptor { chain ->
                attempted.incrementAndGet()
                ErrorResult(null, chain.request, IllegalStateException("Avatar unreachable"))
            })
        }.build()
        val populated = PlayerProfileFixtures.populated() as PlayerProfileUiState.Ready
        val withAvatar = populated.copy(hero = populated.hero.copy(avatarUrl = "https://avatars.invalid/fixture.jpg"))

        compose.setContent {
            CompositionLocalProvider(LocalImageLoader provides failing) {
                BacklogiumTheme {
                    PlayerProfileContent(withAvatar, onBack = {}, onIdentityVisibleChange = {}, onOpenGame = {}, onOpenSteamProfile = {})
                }
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) { attempted.get() > 0 }
        compose.waitForIdle()

        compose.onNodeWithTag("profile-avatar-fallback", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Fixture Player").assertIsDisplayed()
        compose.onNodeWithTag("profile-level").assertIsDisplayed()
    }

    @Test fun aLongNameWrapsToTwoLinesThenTruncates() {
        show(PlayerProfileFixtures.longName())

        val layout = textLayout(compose.onNodeWithTag("profile-name"))
        assertEquals(2, layout.lineCount)
        assertTrue(layout.isTruncated())
    }

    @Test fun largeTypeReflowsWithoutTruncatingAnyLabelUnitPeriodOrQualifier() {
        fontScale = 2f
        for (shown in listOf(PlayerProfileFixtures.populated(), PlayerProfileFixtures.imported(), PlayerProfileFixtures.sparse())) {
            show(shown)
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
        PlayerProfileFixtures.imported(),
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

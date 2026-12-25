package com.example.backlogium.ui.settings

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelStore
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.repo.JevKeyCheck
import com.example.backlogium.data.repo.JevTestBed
import com.example.backlogium.data.repo.TagTestTime
import com.example.backlogium.data.repo.tagTestLibrary
import com.example.backlogium.domain.JevGames
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.JevUsage
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.ui.gamedetail.JevAgainViewModel
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.security.InvalidKeyException

/** Connecting, choosing and disconnecting Jev on the Game tags page, and what the page says about it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class JevSettingsTest {
    /** Closed last: its cleanup waits for the page's collectors, which end with the composition. */
    @get:Rule(order = 0) val settingsFile = SettingsDataStoreRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private var state by mutableStateOf(GameTagsState(games = 273))
    private val actions = mutableListOf<GameTagsAction>()

    // --- The whole way through ------------------------------------------------------------------

    @Test fun choosingJevAsksForAKeyAndThenForAConfirmation() = page(key = null) { bed ->
        waitForPage()
        button("Steam (standard)").performClick()
        waitFor("Steam has answered for 0 of 3 games.")

        button("Jev (AI)").performClick()
        waitFor("Connect Jev")
        assertEquals(TagSource.STEAM, bed.source())
        button("Check and save key").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput(KEY)
        button("Check and save key").performScrollTo().assertIsEnabled().performClick()

        // Connected, but the earlier choice stays until the player confirms.
        waitFor("Look up tags with Jev?")
        assertEquals(KEY, bed.keys.key)
        text("Jev will be asked about 3 games. The estimated cost is less than 1 US cent").assertExists()
        text("Games added later are looked up without asking you again").assertExists()
        button("Cancel").performClick()
        waitForNo("Look up tags with Jev?")
        assertEquals(TagSource.STEAM, bed.source())
        button("Steam (standard)").assertIsSelected()

        // With a saved key, choosing Jev goes straight to the confirmation.
        button("Jev (AI)").performClick()
        waitFor("Look up tags with Jev?")
        assertEquals(TagSource.STEAM, bed.source())
        assertEquals(emptyList<String>(), bed.typeSafe.asked)
        button("Use Jev").performClick()
        waitFor("Jev has answered for 0 of 3 games.")
        assertEquals(TagSource.JEV, bed.source())

        runBlocking { bed.lookup.run() }
        waitFor("Jev has answered for 3 of 3 games.")
    }

    @Test fun aKeyThatWasNotAcceptedIsNotSaved() = page(key = null) { bed ->
        waitForPage()
        button("Jev (AI)").performClick()
        waitFor("Connect Jev")
        compose.onNode(hasSetTextAction()).performTextInput(KEY)

        bed.typeSafe.keyStatus = 401
        button("Check and save key").performScrollTo().performClick()
        waitFor("TypeSafe did not accept this key, so it was not saved.")

        bed.typeSafe.keyStatus = 503
        button("Check and save key").performScrollTo().performClick()
        waitFor("TypeSafe could not be reached, so the key was not checked or saved.")
        text("did not accept").assertDoesNotExist()

        assertNull(bed.keys.key)
        button("Cancel").performScrollTo().performClick()
        waitForNo("Connect Jev")
        assertEquals(TagSource.OFF, bed.source())
    }

    @Test fun aKeyThatCanNoLongerBeReadIsEnteredAgainWithoutANewChoice() = page(key = null) { bed ->
        runBlocking { bed.chooseJevFor(1L..3L) }
        waitFor(KEY_MISSING)
        text("Jev is not asked about games without").assertDoesNotExist()
        button("Try again").assertDoesNotExist()
        text("Connect Jev").assertExists()

        button("Enter key").performScrollTo().performClick()
        waitFor("Check and save key")
        compose.onNode(hasSetTextAction()).performTextInput(KEY)
        button("Check and save key").performScrollTo().performClick()
        waitFor("TypeSafe accepted the key.")
        waitForNo(KEY_MISSING)
        assertEquals(KEY, bed.keys.key)
        // Jev is still the choice that the player confirmed earlier.
        text("Look up tags with Jev?").assertDoesNotExist()
        waitFor("Waiting to look up tags. This needs a connection.")
        runBlocking { bed.lookup.run() }
        assertEquals(3, bed.typeSafe.asked.size)
    }

    @Test fun anAcceptedKeyThatCannotBeSavedIsReported() = page(key = null) { bed ->
        waitForPage()
        bed.keys.writeFailure = InvalidKeyException("Keystore operation failed")
        button("Jev (AI)").performClick()
        waitFor("Connect Jev")
        compose.onNode(hasSetTextAction()).performTextInput(KEY)
        button("Check and save key").performScrollTo().performClick()
        waitFor("TypeSafe accepted the key, but it could not be saved on this device.")
        text("Look up tags with Jev?").assertDoesNotExist()

        bed.keys.writeFailure = null
        button("Check and save key").performScrollTo().performClick()
        waitFor("Look up tags with Jev?")
        assertEquals(KEY, bed.keys.key)
    }

    @Test fun theSavedKeyIsMasked_replaced_andDeletedOnlyAfterAConfirmation() = page("the-earlier-key-1234") { bed ->
        runBlocking {
            bed.chooseJevFor(1L..3L)
            bed.saveAnswer(1, "horror")
        }
        waitFor("TypeSafe key: ••••1234")
        text("the-earlier-key").assertDoesNotExist()

        button("Replace key").performScrollTo().performClick()
        waitFor("Check and save key")
        text("TypeSafe key: ••••1234").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement(KEY)
        val dots = AnnotatedString("•".repeat(KEY.length))
        compose.onNode(hasSetTextAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, dots))
        button("Check and save key").performScrollTo().performClick()
        waitFor("TypeSafe accepted the key.")
        waitFor("TypeSafe key: ••••${KEY.takeLast(4)}")
        text(KEY).assertDoesNotExist()
        // Replacing a key is no new choice.
        text("Look up tags with Jev?").assertDoesNotExist()

        button("Disconnect Jev").performScrollTo().performClick()
        waitFor("Disconnect Jev?")
        text("Only a backup or another paid lookup can bring the answers back.").assertExists()
        text("Game tags will turn off.").assertExists()
        button("Cancel").performClick()
        waitForNo("Disconnect Jev?")
        assertEquals(KEY, bed.keys.key)

        button("Disconnect Jev").performScrollTo().performClick()
        waitFor("Disconnect Jev?")
        compose.onAllNodesWithText("Disconnect Jev")[1].performClick()
        waitForNo("Jev is connected")
        assertNull(bed.keys.key)
        assertEquals(TagSource.OFF, bed.source())
        assertEquals(emptyMap<Long, Any>(), runBlocking { bed.tags.tags.first() })
    }

    // --- What the page says ---------------------------------------------------------------------

    @Test fun theConfirmationStatesTheNumberOfGamesAndTheCost() {
        state = state.copy(jevKey = MASKED, jevGames = JevGames(due = 273), jevSetup = JevSetup(dialog = JevDialog.LOOK_UP))
        show()
        text("Jev will be asked about 273 games. The estimated cost is about 2 US cents, paid with your own TypeSafe credit.")
            .assertExists()
        text("Games without a description are not sent and cost nothing.").assertExists()

        compose.runOnIdle { state = state.copy(jevGames = JevGames(due = 1)) }
        text("Jev will be asked about 1 game. The estimated cost is less than 1 US cent").assertExists()

        compose.runOnIdle { state = state.copy(jevGames = JevGames(due = 0, answered = 273)) }
        text("No game needs to be looked up, so nothing will be charged now.").assertExists()
        assertEquals(emptyList<GameTagsAction>(), actions)
        button("Use Jev").performClick()
        assertEquals(listOf(GameTagsAction.ConfirmDialog), actions)
    }

    @Test fun tokensAreCountedForThisKeyAndInTotal() = page("the-earlier-key-1234") { bed ->
        runBlocking { bed.chooseJevFor(1L..3L) }
        waitFor("No tokens have been counted on this device yet.")

        runBlocking { bed.lookup.run() }
        waitFor("With this key, since $TODAY")
        assertEquals(2, count("3,450 input and 129 output tokens"))
        assertEquals(2, count("Estimated cost: less than 1 US cent"))

        bed.keys.key = null
        runBlocking { bed.jev.connect(KEY) }
        waitFor("0 input and 0 output tokens")
        text("In total, since $TODAY").assertExists()
        assertEquals(1, count("3,450 input and 129 output tokens"))

        // The total outlives the connection.
        runBlocking { bed.jev.disconnect() }
        waitForNo("With this key, since $TODAY")
        assertEquals(1, count("3,450 input and 129 output tokens"))
    }

    @Test fun theUsageCostIsAnEstimate() {
        val since = 1_767_225_600_000
        state = state.copy(
            jevKey = MASKED, jevUsage = JevUsage(JevTokens(403_650, 15_093, since), JevTokens(24_000_000, 900_000, since)),
        )
        show()
        text("403,650 input and 15,093 output tokens").assertExists()
        text("Estimated cost: about 2 US cents").assertExists()
        text("Estimated cost: about 101 US cents").assertExists()
        text("The TypeSafe console shows what you were charged.").assertExists()

        compose.runOnIdle { state = state.copy(jevKey = null, jevUsage = JevUsage()) }
        compose.onNodeWithTag("jev-usage").assertDoesNotExist()
    }

    @Test fun aRunningLookupShowsItsProgress() {
        jev(TagLookupWork.Running(done = 100, total = 273), answered = 100)
        show()
        text("Looking up tags: 100 of 273 games").assertExists()
        text("Jev has answered for 100 of 273 games.").assertExists()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(100f / 273, 0f..1f))).assertExists()
        text("without a Store description").assertDoesNotExist()

        // The player asked again about a single game.
        jev(TagLookupWork.Running(done = 0, total = 1), answered = 270)
        compose.onNodeWithText("Looking up tags: 0 of 1 game").assertExists()
    }

    @Test fun aFinishedLookupExplainsWhyGamesAreMissing() {
        jev(answered = 270)
        show()
        text("Jev has answered for 270 of 273 games.").assertExists()
        text("Jev is not asked about games without a Store description.").assertExists()

        jev(answered = 273)
        text("without a Store description").assertDoesNotExist()
    }

    @Test fun aTemporaryProblemNamesWhoCouldNotBeReached() {
        jev(TagLookupWork.Waiting, TagLookupResult.TYPESAFE_UNREACHABLE)
        show()
        text("TypeSafe could not be reached. Saved tags are still used, and the app will try again.").assertExists()
        button("Try again").assertDoesNotExist()

        jev(TagLookupWork.Waiting, TagLookupResult.STEAM_UNREACHABLE)
        text("Steam could not be reached. Saved tags are still used, and the app will try again.").assertExists()
    }

    @Test fun aRefusalSaysWhichOneItWasAndOffersBothWaysOn() {
        val reasons = mapOf(
            TagLookupResult.KEY_REJECTED to "TypeSafe no longer accepts your key",
            TagLookupResult.REFUSED to "Check your key and your credit at TypeSafe",
        )
        jev()
        show()
        for ((problem, reason) in reasons) {
            jev(problem = problem)
            text(reason).assertExists()
            text("Saved tags are still used.").assertExists()
            button("Try again").performScrollTo().performClick()
            button("Replace key").performScrollTo().performClick()
        }
        assertEquals(List(2) { listOf(GameTagsAction.TryAgain, GameTagsAction.EnterKey) }.flatten(), actions)
    }

    @Test fun askingAgainAboutAllGamesIsConfirmedFirst() = page("the-key") { bed ->
        runBlocking {
            bed.chooseJevFor(1L..3L)
            bed.saveAnswer(1, "horror")
            bed.saveAnswer(2)
            bed.lookup.run()
            bed.typeSafe.asked.clear()
        }
        waitFor("Jev has answered for 3 of 3 games.")

        button("Ask Jev again").performScrollTo().performClick()
        waitFor("Ask Jev again?")
        text("Jev will be asked about 3 games. The estimated cost is less than 1 US cent").assertExists()
        text("The tags may stay the same. Asking again mostly helps after an app update with a newer Jev model")
            .assertExists()
        button("Cancel").performClick()
        waitForNo("Ask Jev again?")
        runBlocking { bed.lookup.run() }
        assertEquals(emptyList<String>(), bed.typeSafe.asked)

        button("Ask Jev again").performScrollTo().performClick()
        waitFor("Ask Jev again?")
        button("Ask again").performClick()
        waitFor("Waiting to look up tags. This needs a connection.")
        button("Ask Jev again").assertIsNotEnabled()
        runBlocking { bed.lookup.run() }
        assertEquals(3, bed.typeSafe.asked.size)
        assertEquals("Jev has answered for 3 of 3 games.", 1, count("Jev has answered for 3 of 3 games."))
    }

    @Test fun askingAgainIsOfferedOnlyWhenItCanBeDone() {
        jev(answered = 270)
        show()
        button("Ask Jev again").assertDoesNotExist()

        state = state.copy(jevGames = JevGames(answered = 270))
        button("Ask Jev again").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(GameTagsAction.AskAgain), actions)

        for (lookup in listOf(
            TagLookupStatus(TagSource.JEV, TagLookupWork.Running(1, 270)),
            TagLookupStatus(TagSource.JEV, problem = TagLookupResult.KEY_REJECTED),
            TagLookupStatus(TagSource.JEV, problem = TagLookupResult.REFUSED),
        )) {
            compose.runOnIdle { state = state.copy(lookup = lookup) }
            button("Ask Jev again").assertIsNotEnabled()
        }
        compose.runOnIdle { state = state.copy(lookup = TagLookupStatus(TagSource.STEAM)) }
        button("Ask Jev again").assertDoesNotExist()
    }

    @Test fun afterARestoreThePageStatesTheCostAndWaitsForThePlayer() = page("the-key") { bed ->
        runBlocking {
            bed.chooseJevFor(1L..3L)
            bed.saveAnswer(1, "horror")
            bed.cache.holdDueForJev(outdatedAt = 0)
        }
        waitFor("Lookups have been on hold since you restored a backup.")
        text("Jev will be asked about 2 games. The estimated cost is less than 1 US cent").assertExists()
        text("Jev is not asked about games without").assertDoesNotExist()
        button("Ask Jev again").assertIsNotEnabled()
        runBlocking { bed.lookup.run() }
        assertEquals(emptyList<String>(), bed.typeSafe.asked)

        button("Look up tags").performScrollTo().performClick()
        waitForNo("on hold")
        runBlocking { bed.lookup.run() }
        assertEquals(listOf("Game 2", "Game 3"), bed.typeSafe.asked)
    }

    @Test fun aRefusedKeyIsDealtWithBeforeTheHold() {
        jev(problem = TagLookupResult.KEY_REJECTED)
        state = state.copy(lookup = state.lookup.copy(isOnHold = true), jevGames = JevGames(due = 2))
        show()
        text("TypeSafe no longer accepts your key").assertExists()
        button("Look up tags").assertDoesNotExist()
        button("Try again").performScrollTo().performClick()

        // The problem is over, and the hold is what remains. A lookup cannot be running then.
        val onHold = TagLookupStatus(TagSource.JEV, TagLookupWork.Waiting, isOnHold = true)
        compose.runOnIdle { state = state.copy(lookup = onHold) }
        text("Lookups have been on hold since you restored a backup.").assertExists()
        button("Try again").assertDoesNotExist()
        button("Look up tags").performScrollTo().performClick()
        assertEquals(listOf(GameTagsAction.TryAgain, GameTagsAction.GoOnAfterRestore), actions)
    }

    @Test fun aMissingKeyIsDealtWithBeforeEverythingElse() {
        val problems = listOf(null, TagLookupResult.KEY_REJECTED, TagLookupResult.TYPESAFE_UNREACHABLE)
        state = missingKey(problem = null)
        show()
        for (problem in problems) for (isOnHold in listOf(false, true)) {
            compose.runOnIdle { state = missingKey(problem, isOnHold) }
            compose.onNodeWithText(KEY_MISSING).assertExists()
            text("Jev has answered for 4 of 10 games.").assertExists()
            button("Try again").assertDoesNotExist()
            button("Look up tags").assertDoesNotExist()
            button("Ask Jev again").assertIsNotEnabled()
        }
        button("Enter key").performScrollTo().performClick()
        button("Disconnect Jev").performScrollTo().performClick()
        assertEquals(listOf(GameTagsAction.EnterKey, GameTagsAction.Disconnect), actions)

        // Without Jev in use, a missing key is nothing to report.
        compose.runOnIdle { state = state.copy(lookup = TagLookupStatus(TagSource.STEAM)) }
        compose.onNodeWithText(KEY_MISSING).assertDoesNotExist()
        button("Enter key").assertDoesNotExist()
    }

    private fun missingKey(problem: TagLookupResult?, isOnHold: Boolean = false) = GameTagsState(
        TagLookupStatus(TagSource.JEV, problem = problem, isOnHold = isOnHold),
        games = 10, answered = 4, jevKey = null, jevGames = JevGames(due = 6, answered = 4),
    )

    /** The game's menu then leads to this page instead of offering a request that cannot be sent. */
    @Test fun gameDetailTreatsAMissingKeyAsStopped() = page(key = null) { bed ->
        runBlocking { bed.chooseJevFor(1L..3L) }
        val detail = JevAgainViewModel(bed.tags, bed.jev)
        val owner = ViewModelStore().apply { put("detail", detail) }
        val reader = CoroutineScope(Dispatchers.Unconfined).launch { detail.isStopped.collect {} }
        waitUntil { detail.isStopped.value }

        runBlocking { bed.jev.connect(KEY) }
        waitUntil { !detail.isStopped.value }
        reader.cancel()
        compose.runOnIdle { owner.clear() }
    }

    @Test fun gamesWithoutANewAnswerAreCounted() {
        jev(answered = 270)
        state = state.copy(jevGames = JevGames(answered = 270, unchanged = 2))
        show()
        text("When asked again, Jev gave no new answer for 2 games. Their tags have not changed.").assertExists()
        compose.runOnIdle { state = state.copy(jevGames = JevGames(answered = 270)) }
        text("no new answer").assertDoesNotExist()
    }

    @Test fun jevCanBeDisconnectedWhileSteamIsInUse() {
        state = state.copy(
            lookup = TagLookupStatus(TagSource.STEAM), jevKey = MASKED, jevSetup = JevSetup(dialog = JevDialog.DISCONNECT),
        )
        show()
        text("This deletes your TypeSafe key and all of Jev's answers from this device.").assertExists()
        text("Game tags will turn off.").assertDoesNotExist()
    }

    @Test fun aRunningKeyCheckCannotBeStartedTwice() {
        state = state.copy(jevSetup = JevSetup(isEnteringKey = true, isChecking = true))
        show(initialKey = KEY)
        button("Checking…").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(jevSetup = JevSetup(isEnteringKey = true, check = JevKeyCheck.UNREACHABLE)) }
        button("Check and save key").performScrollTo().assertIsEnabled().performClick()
        assertEquals(KEY, (actions.single() as GameTagsAction.CheckKey).key)
    }

    private fun jev(
        work: TagLookupWork = TagLookupWork.Idle, problem: TagLookupResult? = null, answered: Int = 100,
    ) {
        state = GameTagsState(
            TagLookupStatus(TagSource.JEV, work, problem), games = 273, answered = answered, jevKey = MASKED,
        )
    }

    private fun show(initialKey: String = "") = compose.setContent {
        BacklogiumTheme(darkTheme = true) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GameTagsContent(state, initialKey) { actions += it }
            }
        }
    }

    /** The real page over three games, with Steam and TypeSafe replaced. */
    private fun page(key: String?, test: (JevTestBed) -> Unit) {
        WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
        val bed = JevTestBed(settingsFile.create())
        bed.keys.key = key
        runBlocking {
            bed.chooseJevFor(1L..3L)
            bed.settings.setTagSource(TagSource.OFF)
        }
        val viewModel = GameTagsViewModel(bed.tags, bed.jev, tagTestLibrary(bed.db, bed.tags, bed.time))
        val owner = ViewModelStore().apply { put("page", viewModel) }
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                // Not GameTagsSettings, which suggests the key from local.properties in debug builds.
                val shown by viewModel.state.collectAsState()
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    shown?.let { GameTagsContent(it, onAction = viewModel::on) }
                }
            }
        }
        try {
            test(bed)
        } finally {
            compose.runOnIdle { owner.clear() }
            bed.close()
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }

    private fun JevTestBed.source(): TagSource = runBlocking { tags.source.first() }

    private fun button(label: String) = compose.onNodeWithText(label)

    private fun text(part: String) = compose.onNodeWithText(part, substring = true)

    private fun waitForPage() = waitFor("Steam (standard)")

    private fun waitFor(text: String) = waitUntil { count(text) > 0 }

    private fun waitForNo(text: String) = waitUntil { count(text) == 0 }

    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    /** The view model runs on the main looper, which Robolectric only advances on request. */
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(WAIT) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private companion object {
        const val KEY = "a-test-key-that-is-long-enough-5678"
        const val MASKED = "••••••••••••1234"
        const val KEY_MISSING = "This device can no longer read your TypeSafe key, so Jev is not asked about more games. " +
            "Saved tags are still used. Enter the key again to go on."
        const val WAIT = 5_000L
        val TODAY = UiFormat.date(TagTestTime().now)
    }
}

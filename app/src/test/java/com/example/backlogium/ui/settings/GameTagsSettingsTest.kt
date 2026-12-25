package com.example.backlogium.ui.settings

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelStore
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.repo.JevTestBed
import com.example.backlogium.data.repo.LibraryTagApi
import com.example.backlogium.data.repo.SteamTagDataSource
import com.example.backlogium.data.repo.SteamTagLookup
import com.example.backlogium.data.repo.tagTestGame
import com.example.backlogium.data.repo.tagTestLibrary
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.ui.screenshot.noopActions
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.UiFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-mdpi")
class GameTagsSettingsTest {
    /** Closed last: its cleanup waits for the page's collectors, which end with the composition. */
    @get:Rule(order = 0) val settingsFile = SettingsDataStoreRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private var state by mutableStateOf(GameTagsState(games = 273))
    private val chosen = mutableListOf<TagSource>()

    @Test fun off_explainsSteamBeforeItIsChosen() {
        show()

        choice("Off").assertIsSelected()
        choice("Steam (standard)").assertIsNotSelected()
        text("Tags such as Turn-Based").assertIsDisplayed()
        text("They are saved on this device.").assertIsDisplayed()
        text("Free, and needs no account or key.").assertIsDisplayed()
        text("but not your Steam ID or play history.").assertIsDisplayed()
        text("Chosen by Jev, an AI model from TypeSafe").assertIsDisplayed()
        text("TypeSafe receives each game's name and Store description").assertIsDisplayed()
        text("Needs your own TypeSafe key.").assertIsDisplayed()
        compose.onNodeWithTag("jev-connection").assertDoesNotExist()
        compose.onNodeWithTag("game-tags-status").assertDoesNotExist()
        assertEquals(emptyList<TagSource>(), chosen)

        choice("Steam (standard)").performClick()
        assertEquals(listOf(TagSource.STEAM), chosen)
    }

    @Test fun running_showsProgressAndCanBeTurnedOff() {
        val running = TagLookupWork.Running(done = 100, total = 273)
        lookup(TagLookupStatus(TagSource.STEAM, running, lastLookupAt = CHECKED_AT), answered = 100)
        show()

        text("Looking up tags: 100 of 273 games").assertIsDisplayed()
        text("Steam has answered for 100 of 273 games.").assertIsDisplayed()
        text("Last lookup:").assertDoesNotExist()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(100f / 273, 0f..1f))).assertExists()

        choice("Off").performClick()
        assertEquals(listOf(TagSource.OFF), chosen)
    }

    @Test fun ready_countsTheAnswersAndDatesTheLastLookup() {
        lookup(TagLookupStatus(TagSource.STEAM, lastLookupAt = CHECKED_AT), answered = 270)
        show()

        text("Steam has answered for 270 of 273 games.").assertIsDisplayed()
        text("Last lookup: ${UiFormat.dateTime(CHECKED_AT)}").assertIsDisplayed()
        assertEquals(null, lookupMessage(state))

        // Choosing the current source again is not a new lookup.
        choice("Steam (standard)").assertIsSelected().performClick()
        assertEquals(emptyList<TagSource>(), chosen)
    }

    @Test fun failed_namesSteamAndSaysThatSavedTagsStayInUse() {
        lookup(
            TagLookupStatus(
                TagSource.STEAM, TagLookupWork.Waiting, TagLookupResult.STEAM_UNREACHABLE, lastLookupAt = CHECKED_AT,
            ),
            answered = 100,
        )
        show()

        text("Steam could not be reached. Saved tags are still used, and the app will try again.").assertIsDisplayed()
        text("Steam has answered for 100 of 273 games.").assertIsDisplayed()
    }

    @Test fun waitingAndAnEmptyLibraryAreExplained() {
        lookup(TagLookupStatus(TagSource.STEAM, TagLookupWork.Waiting), answered = 0)
        show()
        text("Waiting to look up tags. This needs a connection.").assertIsDisplayed()

        compose.runOnIdle { state = state.copy(games = 0) }
        text("Your library is empty.").assertIsDisplayed()
        text("Steam has answered for").assertDoesNotExist()
    }

    @Test fun theMainListLeadsToThePageInOneTap() {
        val opened = mutableListOf<SettingsGroup>()
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                SettingsOverviewScreen(SettingsUiState(loading = false, configured = true)) { opened += it }
            }
        }
        // Among the preferences, which still have a single heading.
        compose.onNodeWithText("Preferences").assertIsDisplayed()
        val rows = listOf("Library & games", "Game tags", "Gameplay & tracking")
            .map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(rows.sorted(), rows)

        compose.onNodeWithText("Game tags").performClick()
        assertEquals(listOf(SettingsGroup.GAME_TAGS), opened)
    }

    @Test fun privacyLeadsToThePage_andLibraryNoLongerDoes() {
        val opened = mutableListOf<String>()
        var group by mutableStateOf(SettingsGroup.LIBRARY)
        compose.setContent {
            BacklogiumTheme(darkTheme = true) {
                SettingsDetailScreen(
                    group, SettingsUiState(loading = false, configured = true), noopActions(),
                    onOpen = { page, section -> opened += page.target(section) },
                )
            }
        }
        compose.onNodeWithText("Game tags").assertDoesNotExist()
        compose.runOnIdle { group = SettingsGroup.PRIVACY }
        text("Steam receives your games' app IDs. If you use Jev, TypeSafe also receives each game's name")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Game tags").performScrollTo().performClick()

        assertEquals(listOf("settings/game-tags?setting=GAME_TAGS"), opened)
    }

    @Test fun thePageFollowsTheChoiceAndTheSavedAnswers() {
        val context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val bed = JevTestBed(settingsFile.create())
        bed.steam.tagIds = { appId -> if (appId == 3L) null else listOf(LibraryTagApi.STORY_RICH) }
        runBlocking { bed.db.gameDao().upsertAll((1L..3L).map { tagTestGame(it) }) }
        val viewModel = GameTagsViewModel(bed.tags, bed.jev, tagTestLibrary(bed.db, bed.tags, bed.time))
        val owner = ViewModelStore().apply { put("page", viewModel) }
        compose.setContent { BacklogiumTheme(darkTheme = true) { Column { GameTagsSettings(viewModel) } } }

        waitFor("Steam (standard)")
        choice("Steam (standard)").performClick()
        waitFor("Waiting to look up tags. This needs a connection.")
        text("Steam has answered for 0 of 3 games.").assertExists()

        runBlocking { SteamTagLookup(bed.cache, SteamTagDataSource(bed.steam), bed.settings, bed.time).run() }
        waitFor("Steam has answered for 2 of 3 games.")
        waitFor("Last lookup: ${UiFormat.dateTime(bed.time.now)}")

        choice("Off").performClick()
        waitUntil { compose.onAllNodesWithTag("game-tags-status").fetchSemanticsNodes().isEmpty() }
        compose.runOnIdle { owner.clear() }
        bed.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun lookup(lookup: TagLookupStatus, answered: Int) {
        state = GameTagsState(lookup, games = 273, answered = answered)
    }

    private fun show() = compose.setContent {
        BacklogiumTheme(darkTheme = true) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GameTagsContent(state) { chosen += (it as GameTagsAction.Choose).source }
            }
        }
    }

    private fun choice(title: String) = compose.onNodeWithText(title)

    private fun text(part: String) = compose.onNodeWithText(part, substring = true)

    private fun waitFor(text: String) =
        waitUntil { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    /** The view model runs on the main looper, which Robolectric only advances on request. */
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(WAIT) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private companion object {
        const val CHECKED_AT = 1_800_000_000_000L
        const val WAIT = 10_000L
    }
}

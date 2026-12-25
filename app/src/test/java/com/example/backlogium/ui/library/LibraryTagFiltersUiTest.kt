package com.example.backlogium.ui.library

import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import com.example.backlogium.data.repo.GameTagRepository
import com.example.backlogium.data.repo.tagTestDatabase
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.work.TagEnrichmentScheduler
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h800dp-mdpi")
class LibraryTagFiltersUiTest {
    @get:Rule(order = 0) val settingsFile = SettingsDataStoreRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    private val games = listOf(
        game(1, "Tactics", tags(TACTICS, implied = listOf(TURN_BASED))),
        game(2, "Dungeon", tags(TURN_BASED, HORROR)),
        game(3, "Novel", tags(STORY_RICH)),
        game(4, "Mystery", null),
    )
    private val catalog = libraryTagCatalog(games.map { it.tags }, LibraryTagNotice.NONE_FOUND)
    private val shownCatalog = mutableStateOf(catalog)
    private val visit = LibraryVisitState().apply { routeChanged(true, 0) }
    private var openedGameTags = 0

    @Test fun theCatalogCountsWhatEachFilterFindsMostCommonFirst() {
        assertEquals(
            listOf(
                LibraryTagCount(TURN_BASED.id, "Turn-Based", 2),
                LibraryTagCount(HORROR.id, "Horror", 1),
                LibraryTagCount(STORY_RICH.id, "Story Rich", 1),
                LibraryTagCount(TACTICS.id, "Turn-Based Tactics", 1),
            ),
            catalog.tags,
        )
        assertEquals(1, catalog.gamesWithoutInformation)
        assertNull(catalog.notice)
        assertEquals(TagSource.STEAM, catalog.source)
        assertNull(libraryTagCatalog(listOf(null, tags()), LibraryTagNotice.NONE_FOUND).source)
        for (tag in catalog.tags) {
            val found = games.filterByLibraryFilters(LibraryFilters().toggleTag(tag.id, tag.label, excluded = false))
            assertEquals(tag.label, tag.games, found.size)
        }
    }

    @Test fun searchKeepsChoicesOutsideItsResults() {
        show()
        openTags()
        compose.onNodeWithContentDescription("Include Story Rich").performClick()
        compose.onNodeWithText("Search tags").performTextInput(" turn-b ")

        compose.onNodeWithText("Turn-Based Tactics").assertIsDisplayed()
        compose.onNodeWithText("Horror").assertDoesNotExist()
        compose.onNodeWithContentDescription("Include Story Rich").assertDoesNotExist()
        compose.onNodeWithContentDescription("Include Turn-Based").performClick()
        compose.onNodeWithText("2 included").assertIsDisplayed()
        assertEquals(setOf(STORY_RICH.id, TURN_BASED.id), visit.filters.value.includedTagIds)

        compose.onNodeWithContentDescription("Clear tag search").performClick()
        compose.onNodeWithContentDescription("Include Story Rich").assertIsOn()
        compose.onNodeWithText("Horror").assertIsDisplayed()
    }

    @Test fun theListSaysWhereItsTagsComeFromAndLeadsToThatChoice() {
        show()
        openTags()
        compose.onNodeWithText("Tags from Steam's players").assertIsDisplayed()
        compose.runOnIdle { shownCatalog.value = catalog.copy(source = TagSource.JEV) }
        compose.onNodeWithText("Tags from Jev, an AI model").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(1, openedGameTags)
        compose.onNodeWithText("Search tags").assertDoesNotExist()
        compose.onNodeWithText("Choose tags").assertDoesNotExist()
    }

    @Test fun aSearchWithoutResultsSaysSo() {
        show()
        openTags()
        compose.onNodeWithText("Search tags").performTextInput("zzz")
        compose.onNodeWithText("No tags match your search.").assertIsDisplayed()
    }

    @Test fun eachTagHasOneStateInWordsAndForAccessibilityServices() {
        show()
        openTags()
        val include = compose.onNodeWithContentDescription("Include Turn-Based")
        val exclude = compose.onNodeWithContentDescription("Exclude Turn-Based")
        include.assertIsOff()
        exclude.assertIsOff()
        compose.onNodeWithText("2 games").assertIsDisplayed()

        include.performClick()
        include.assertIsOn()
        exclude.assertIsOff()
        compose.onNodeWithText("Included · 2 games").assertIsDisplayed()

        exclude.performClick()
        include.assertIsOff()
        exclude.assertIsOn()
        compose.onNodeWithText("Excluded · 2 games").assertIsDisplayed()

        exclude.performClick()
        include.assertIsOff()
        exclude.assertIsOff()
        assertFalse(visit.filters.value.hasActiveFilters)
    }

    @Test fun anyIsStandardAndAllBecomesARemovableFilter() {
        show()
        openTags()
        compose.onNodeWithText("1 game has no tag information.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Match any tag").assertIsSelected()
        compose.onNodeWithText("Match all tags").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Include Turn-Based").performClick()
        compose.onNodeWithContentDescription("Include Horror").performClick()
        assertTrue(visit.filters.value.requiresAllTags)

        compose.onNodeWithText("Clear tags").performClick()
        compose.onNodeWithText("Match any tag").assertIsSelected()
        assertEquals(LibraryFilters(), visit.filters.value)
    }

    @Test fun theFilterSheetSumsUpTheChosenTags() {
        visit.filters.value = LibraryFilters()
            .toggleTag(TURN_BASED.id, "Turn-Based", excluded = false).toggleTag(HORROR.id, "Horror", excluded = true)
        show()
        compose.onNodeWithText("Tactics").assertIsDisplayed()
        compose.onNodeWithText("Dungeon").assertDoesNotExist()
        compose.onNodeWithText("Without Horror").assertIsDisplayed()

        compose.onNodeWithContentDescription("Filters (2)").performClick()
        compose.onNodeWithText("1 included · 1 excluded", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1 game has no tag information.", substring = true).assertIsDisplayed()
    }

    @Test fun tagFiltersLiveAsLongAsTheLibraryVisit() {
        show()
        openTags()
        compose.onNodeWithContentDescription("Exclude Horror").performClick()
        val chosen = visit.filters.value

        visit.routeChanged(false, 1_000)
        visit.routeChanged(true, 1_000 + LibraryVisitState.ABSENCE_TIMEOUT_MS - 1)
        assertEquals(chosen, visit.filters.value)
        assertTrue(chosen.hasActiveFilters)

        visit.routeChanged(false, 1_000)
        visit.routeChanged(true, 1_000 + LibraryVisitState.ABSENCE_TIMEOUT_MS)
        assertEquals(LibraryFilters(), visit.filters.value)
    }

    @Test fun whileTagsAreOffOneLineOpensTheGameTagsPage() {
        shownCatalog.value = LibraryTagCatalog()
        show()
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithText("Choose tags").assertDoesNotExist()
        compose.onNodeWithText("Games can also be filtered by tags, such as Turn-Based or Story Rich.").assertIsDisplayed()

        compose.onNodeWithText("Set up game tags").performClick()

        // Opening the page is all that happens. The choice is made there.
        assertEquals(1, openedGameTags)
        compose.onNodeWithText("Set up game tags").assertDoesNotExist()
        assertFalse(visit.filters.value.hasActiveFilters)
    }

    @Test fun beforeTheFirstTagsTheSheetSaysHowTheLookupIsGoing() {
        val steam = TagLookupStatus(TagSource.STEAM)
        val unreachable = steam.copy(problem = TagLookupResult.STEAM_UNREACHABLE)
        show()
        compose.onNodeWithContentDescription("Filters").performClick()
        for ((lookup, text) in listOf(
            steam.copy(work = TagLookupWork.Waiting) to "are being looked up",
            steam.copy(work = TagLookupWork.Running(0, 3)) to "are being looked up",
            unreachable to "The tag lookup has not finished. The Game tags page says why.",
            unreachable.copy(work = TagLookupWork.Waiting) to "The tag lookup has not finished.",
            TagLookupStatus(TagSource.JEV, isOnHold = true) to "The tag lookup has not finished.",
            unreachable.copy(work = TagLookupWork.Running(1, 3)) to "are being looked up",
            steam to "No tags have been found for your games yet.",
        )) {
            shownCatalog.value = libraryTagCatalog(listOf(null, tags()), lookup.noticeWithoutTags())
            compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Choose tags").assertDoesNotExist()
        }
        compose.onNodeWithText("Open Game tags").performClick()
        assertEquals(1, openedGameTags)
    }

    @Test fun turningTagsOffInSettingsClearsTheFilterWhileLibraryIsClosed() {
        val db = tagTestDatabase()
        val settings = settingsFile.create()
        val store = ViewModelStore()
        val repository = GameTagRepository(
            db.gameTagCacheDao(), settings, TagEnrichmentScheduler(RuntimeEnvironment.getApplication()),
        )
        runBlocking { settings.setTagSource(TagSource.STEAM) }
        store.put("visit", LibraryVisitViewModel(visit, repository))
        // The watch starts with the source at this moment, not with a change.
        repeat(20) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        visit.filters.value = LibraryFilters(query = "dungeon").toggleTag(HORROR.id, "Horror", excluded = true)

        runBlocking { settings.setTagSource(TagSource.OFF) }
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            visit.filters.value == LibraryFilters(query = "dungeon")
        }
        store.clear()
        db.close()
    }

    private fun show() {
        compose.setContent {
            val filters by visit.filters.collectAsState()
            BacklogiumTheme {
                LibraryContent(
                    state = LibraryUiState(
                        loading = false, libraryEmpty = false, filters = filters,
                        backlog = games.filterByLibraryFilters(filters), tagCatalog = shownCatalog.value,
                    ),
                    visit = visit,
                    actions = LibraryContentActions(
                        onToggleTagFilter = { id, label, excluded ->
                            visit.filters.update { it.toggleTag(id, label, excluded) }
                        },
                        onSetMatchAllTags = { all -> visit.filters.update { it.copy(matchAllTags = all) } },
                        onClearTagFilters = { visit.filters.update(LibraryFilters::clearTags) },
                        onOpenGameTags = { openedGameTags++ },
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    private fun openTags() {
        compose.onNodeWithContentDescription("Filters").performClick()
        compose.onNodeWithText("Choose tags").performClick()
        compose.onNodeWithText("Search tags").assertIsDisplayed()
    }

    private companion object {
        val TURN_BASED = GameTag("1677", "Turn-Based")
        val TACTICS = GameTag("14139", "Turn-Based Tactics")
        val STORY_RICH = GameTag("1742", "Story Rich")
        val HORROR = GameTag("1667", "Horror")

        fun game(appId: Long, name: String, tags: GameTags?) =
            BacklogGameUi(appId, name, "", playtimeForever = 0, tags = tags)

        fun tags(vararg reported: GameTag, implied: List<GameTag> = emptyList()) =
            GameTags(TagSource.STEAM, reported.toList(), implied, checkedAt = 1)
    }
}

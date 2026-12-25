package com.example.backlogium.ui.library

import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortKey
import com.example.backlogium.domain.LibrarySortPrefs
import com.example.backlogium.domain.TagSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFiltersTest {
    private val rows = listOf(
        row(1, "Portal", listOf(GameGenre("action", "Action")), HltbMatchState.NOT_COVERED, true),
        row(2, "Celeste", listOf(GameGenre("indie", "Indie")), HltbMatchState.RESOLVED, false),
        row(3, "Hades", listOf(GameGenre("action", "Action")), HltbMatchState.RESOLVED, true),
    )

    @Test
    fun filtersQueryGenreCoverageAndFamilySharedAsOneAndSet() {
        val filters = LibraryFilters(
            query = "por",
            selectedGenreIds = setOf("action"),
            notCoveredOnly = true,
            familySharedOnly = true,
        )

        assertEquals(listOf(1L), rows.filterByLibraryFilters(filters).map { it.appId })
        assertEquals(LibraryEmptyReason.COMBINED, filters.emptyReason())
    }

    @Test
    fun queryAndGenreMatchingRemainCaseInsensitiveAndAnyGenre() {
        val filters = LibraryFilters(query = "IND", selectedGenreIds = setOf("action", "indie"))

        assertEquals(listOf(2L), rows.filterByLibraryFilters(filters).map { it.appId })
    }

    @Test
    fun chipsHaveIndividualGenreRemovalAndClearAll() {
        val filters = LibraryFilters(
            query = "portal",
            selectedGenreIds = setOf("action", "indie"),
            familySharedOnly = true,
        )
        val chips = filters.activeChips(rows.flatMap { it.genres })

        assertEquals(
            listOf(
                LibraryFilterChipKind.QUERY,
                LibraryFilterChipKind.GENRE,
                LibraryFilterChipKind.GENRE,
                LibraryFilterChipKind.FAMILY_SHARED,
            ),
            chips.map(LibraryFilterChip::kind),
        )
        assertEquals(setOf("action"), filters.clearGenre("indie").selectedGenreIds)
        assertFalse(filters.clearAll().hasActiveFilters)
        assertEquals(4, filters.activeFilterCount)
    }

    @Test
    fun emptyReasonNamesEachSingleFilter() {
        assertEquals(LibraryEmptyReason.QUERY, LibraryFilters(query = "missing").emptyReason())
        assertEquals(LibraryEmptyReason.GENRES, LibraryFilters(selectedGenreIds = setOf("rpg")).emptyReason())
        assertEquals(LibraryEmptyReason.NOT_COVERED, LibraryFilters(notCoveredOnly = true).emptyReason())
        assertEquals(LibraryEmptyReason.FAMILY_SHARED, LibraryFilters(familySharedOnly = true).emptyReason())
        assertTrue(LibraryFilters().emptyReason() == null)
    }

    @Test
    fun everyMultipleFilterCombinationUsesRecoverableCombinedReason() {
        val combinations = listOf(
            LibraryFilters(query = "missing", selectedGenreIds = setOf("rpg")),
            LibraryFilters(query = "missing", notCoveredOnly = true),
            LibraryFilters(query = "missing", familySharedOnly = true),
            LibraryFilters(selectedGenreIds = setOf("rpg"), notCoveredOnly = true),
            LibraryFilters(selectedGenreIds = setOf("rpg"), familySharedOnly = true),
            LibraryFilters(notCoveredOnly = true, familySharedOnly = true),
            LibraryFilters(
                query = "missing",
                selectedGenreIds = setOf("rpg"),
                notCoveredOnly = true,
                familySharedOnly = true,
            ),
        )

        combinations.forEach { filters ->
            assertEquals(LibraryEmptyReason.COMBINED, filters.emptyReason())
            assertFalse(filters.clearAll().hasActiveFilters)
        }
    }

    @Test
    fun filtersDoNotOwnOrChangeIndependentSortPreferences() {
        val prefs = LibrarySortPrefs(
            focus = LibrarySortKey.RECENT_ACTIVITY,
            library = LibrarySortKey.XP_CONTRIBUTED,
            focusDirection = LibrarySortDirection.DESCENDING,
            libraryDirection = LibrarySortDirection.ASCENDING,
        )
        val filters = LibraryFilters(selectedGenreIds = setOf("action"), familySharedOnly = true)

        rows.filterByLibraryFilters(filters)

        assertEquals(LibrarySortKey.RECENT_ACTIVITY, prefs.focus)
        assertEquals(LibrarySortKey.XP_CONTRIBUTED, prefs.library)
        assertEquals(LibrarySortDirection.ASCENDING, prefs.libraryDirection)
    }

    @Test
    fun readyToPlayComposesWithSearchAndFiltersWithinEachSortedGroup() {
        val report = InstalledReport("paired", 200, mapOf(1L to 200L, 2L to 400L, 99L to 5L))
        val ready = LibraryFilters(readyToPlayPairingId = report.pairingId)

        assertEquals(
            listOf(2L, 1L),
            rows.filterByLibraryFilters(ready, report)
                .sortedFor(LibrarySortKey.NAME, LibrarySortDirection.ASCENDING, ready.query)
                .map { it.appId },
        )
        assertEquals(
            listOf(1L),
            rows.filterByLibraryFilters(
                ready.copy(query = "por", selectedGenreIds = setOf("action"), familySharedOnly = true, notCoveredOnly = true),
                report,
            ).map { it.appId },
        )
        assertTrue(rows.filterByLibraryFilters(ready.copy(query = "Hades"), report).isEmpty())
        assertTrue(rows.filterByLibraryFilters(ready, report.copy(games = emptyMap())).isEmpty())
        assertEquals(LibraryEmptyReason.READY_TO_PLAY, ready.emptyReason())
        assertEquals(listOf(LibraryFilterChipKind.READY_TO_PLAY), ready.activeChips(emptyList()).map { it.kind })
        assertFalse(ready.forReport(null).hasActiveFilters)
        assertFalse(ready.forReport(report.copy(pairingId = "replacement")).hasActiveFilters)
        assertFalse(ready.clearAll().hasActiveFilters)
    }

    /** Tactics implies Turn-Based, Mystery has unknown tags, and Plain is known to have none. */
    private val taggedRows = listOf(
        tagged(1, "Story", STORY_RICH),
        tagged(2, "Tactics", TACTICS, implied = listOf(TURN_BASED)),
        tagged(3, "Horror", TURN_BASED, STORY_RICH, HORROR),
        row(4, "Mystery", emptyList(), HltbMatchState.RESOLVED, false),
        tagged(5, "Plain"),
    )

    private fun LibraryFilters.include(tag: GameTag) = toggleTag(tag.id, tag.label, excluded = false)
    private fun LibraryFilters.exclude(tag: GameTag) = toggleTag(tag.id, tag.label, excluded = true)
    private fun LibraryFilters.shown() = taggedRows.filterByLibraryFilters(this).map { it.appId }

    @Test
    fun includedTagsNeedAnyTagUntilThePlayerRequiresAll() {
        val both = LibraryFilters().include(TURN_BASED).include(STORY_RICH)

        assertEquals(listOf(1L, 2L, 3L), both.shown())
        assertEquals(listOf(3L), both.copy(matchAllTags = true).shown())
    }

    @Test
    fun anExcludedTagRemovesOnlyGamesKnownToHaveIt() {
        assertEquals(listOf(2L), LibraryFilters().include(TURN_BASED).exclude(HORROR).shown())
        assertEquals(listOf(1L, 2L, 4L, 5L), LibraryFilters().exclude(HORROR).shown())
        // A general tag also excludes its variants.
        assertEquals(listOf(1L, 4L, 5L), LibraryFilters().exclude(TURN_BASED).shown())
    }

    @Test
    fun aGeneralTagMatchesItsVariantsButNotTheReverse() {
        assertEquals(listOf(2L, 3L), LibraryFilters().include(TURN_BASED).shown())
        assertEquals(listOf(2L), LibraryFilters().include(TACTICS).shown())
    }

    @Test
    fun tagsCombineWithEveryOtherFilter() {
        val rows = taggedRows.map { it.copy(genres = listOf(GameGenre(if (it.appId == 2L) "rpg" else "action", ""))) }
        val filters = LibraryFilters(selectedGenreIds = setOf("rpg")).include(TURN_BASED)

        assertEquals(listOf(2L), rows.filterByLibraryFilters(filters).map { it.appId })
        assertTrue(rows.filterByLibraryFilters(filters.copy(query = "horror")).isEmpty())
        assertEquals(LibraryEmptyReason.COMBINED, filters.emptyReason())
        assertEquals(LibraryEmptyReason.TAGS, LibraryFilters().exclude(HORROR).emptyReason())
    }

    @Test
    fun aTagHasOneStateAndChoosingItAgainClearsIt() {
        val excluded = LibraryFilters().include(HORROR).exclude(HORROR)

        assertEquals(setOf(HORROR.id), excluded.excludedTagIds)
        assertTrue(excluded.includedTagIds.isEmpty())
        assertFalse(excluded.exclude(HORROR).hasActiveFilters)
    }

    @Test
    fun matchAllTagsIsAFilterOfItsOwnThatGoesBackToAny() {
        val one = LibraryFilters(matchAllTags = true).include(TURN_BASED)
        assertEquals(listOf(LibraryFilterChipKind.TAG), one.activeChips(emptyList()).map { it.kind })

        val all = one.include(STORY_RICH).exclude(HORROR)
        val chips = all.activeChips(emptyList())
        assertEquals(
            listOf(
                LibraryFilterChip(LibraryFilterChipKind.TAG, STORY_RICH.id, "Story Rich"),
                LibraryFilterChip(LibraryFilterChipKind.TAG, TURN_BASED.id, "Turn-Based"),
                LibraryFilterChip(LibraryFilterChipKind.ALL_TAGS),
                LibraryFilterChip(LibraryFilterChipKind.EXCLUDED_TAG, HORROR.id, "Horror"),
            ),
            chips,
        )
        assertEquals(chips.size, all.activeFilterCount)
        assertTrue(all.shown().isEmpty())

        val any = all.copy(matchAllTags = false)
        assertEquals(listOf(1L, 2L), any.shown())
        assertEquals(chips.size - 1, any.activeFilterCount)
        assertEquals(LibraryFilters(), all.clearAll())
        assertEquals(LibraryFilters(query = "portal"), all.copy(query = "portal").clearTags())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun turningTagsOffOrSwitchingSourceClearsOnlyTagFiltersForGood() = runTest(UnconfinedTestDispatcher()) {
        for (next in listOf(TagSource.OFF, TagSource.JEV)) {
            val visit = LibraryVisitState()
            val source = MutableStateFlow(TagSource.STEAM)
            val watch = launch { visit.clearTagsOnSourceChange(source) }
            val filters = LibraryFilters(query = "portal", matchAllTags = true).include(TURN_BASED).exclude(HORROR)
            visit.filters.value = filters

            source.value = TagSource.STEAM
            assertEquals(filters, visit.filters.value)
            source.value = next
            assertEquals(LibraryFilters(query = "portal"), visit.filters.value)
            source.value = TagSource.STEAM
            assertEquals(LibraryFilters(query = "portal"), visit.filters.value)
            watch.cancel()
        }
    }

    @Test
    fun emptyStateUsesAnyActiveFilterAndSelectionModeCanStartEmpty() {
        val state = LibraryUiState(
            filters = LibraryFilters(familySharedOnly = true),
            selectionMode = true,
        )

        assertTrue(state.noMatches)
        assertTrue(state.selectionMode)
        assertTrue(state.selection.isEmpty())
    }

    private fun row(
        appId: Long,
        name: String,
        genres: List<GameGenre>,
        hltbStatus: HltbMatchState,
        isFamilyShared: Boolean,
    ) = TestRow(appId, name, genres, hltbStatus, isFamilyShared)

    private fun tagged(appId: Long, name: String, vararg reported: GameTag, implied: List<GameTag> = emptyList()) =
        row(appId, name, emptyList(), HltbMatchState.RESOLVED, false)
            .copy(tags = GameTags(TagSource.STEAM, reported.toList(), implied, checkedAt = 1))

    private companion object {
        val TURN_BASED = GameTag("1677", "Turn-Based")
        val TACTICS = GameTag("14139", "Turn-Based Tactics")
        val STORY_RICH = GameTag("1742", "Story Rich")
        val HORROR = GameTag("1667", "Horror")
    }

    private data class TestRow(
        override val appId: Long,
        override val name: String,
        override val genres: List<GameGenre>,
        override val hltbStatus: HltbMatchState,
        override val isFamilyShared: Boolean,
        override val playtimeForever: Int = 0,
        override val playtime2Weeks: Int = 0,
        override val xpContributed: Long = 0L,
        override val tags: GameTags? = null,
    ) : LibraryRow
}

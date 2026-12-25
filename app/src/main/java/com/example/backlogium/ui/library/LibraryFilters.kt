package com.example.backlogium.ui.library

import com.example.backlogium.data.agent.InstalledReport
import com.example.backlogium.data.repo.GameGenre
import com.example.backlogium.data.repo.HltbMatchState

/**
 * The transient discovery filters used by Library.
 *
 * Density and section sorting deliberately do not belong here: they are independent display
 * preferences and remain persisted while this value belongs to the process-local Library visit.
 */
data class LibraryFilters(
    val query: String = "",
    val selectedGenreIds: Set<String> = emptySet(),
    val notCoveredOnly: Boolean = false,
    val familySharedOnly: Boolean = false,
    val readyToPlayPairingId: String? = null,
    /** Included and excluded tags by id, so that a tag can never be both at once. */
    val tagFilters: Map<String, LibraryTagFilter> = emptyMap(),
    /** Whether a game needs every included tag or just one of them. */
    val matchAllTags: Boolean = false,
) {
    val readyToPlayOnly: Boolean get() = readyToPlayPairingId != null

    val includedTagIds: Set<String> get() = tagFilters.filterValues { !it.excluded }.keys

    val excludedTagIds: Set<String> get() = tagFilters.filterValues { it.excluded }.keys

    /** With a single included tag, any and all mean the same, so all is no condition of its own. */
    val requiresAllTags: Boolean get() = matchAllTags && includedTagIds.size > 1

    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || selectedGenreIds.isNotEmpty() || tagFilters.isNotEmpty() ||
            notCoveredOnly || familySharedOnly || readyToPlayOnly

    /** Number of removable chips, with each selected genre and tag represented separately. */
    val activeFilterCount: Int
        get() = (query.isNotBlank()).toInt() + selectedGenreIds.size + tagFilters.size + requiresAllTags.toInt() +
            notCoveredOnly.toInt() + familySharedOnly.toInt() + readyToPlayOnly.toInt()

    /** Number of filter categories, used to choose truthful combined-filter recovery copy. */
    val activeCategoryCount: Int
        get() = listOf(
            query.isNotBlank(),
            selectedGenreIds.isNotEmpty(),
            tagFilters.isNotEmpty(),
            notCoveredOnly,
            familySharedOnly,
            readyToPlayOnly,
        ).count { it }

    fun toggleGenre(id: String): LibraryFilters = copy(
        selectedGenreIds = if (id in selectedGenreIds) selectedGenreIds - id else selectedGenreIds + id,
    )

    fun clearGenre(id: String): LibraryFilters = copy(selectedGenreIds = selectedGenreIds - id)

    /** Includes or excludes a tag. Choosing the state that it already has clears the tag. */
    fun toggleTag(id: String, label: String, excluded: Boolean): LibraryFilters =
        if (tagFilters[id]?.excluded == excluded) {
            clearTag(id)
        } else {
            copy(tagFilters = tagFilters + (id to LibraryTagFilter(label, excluded)))
        }

    fun clearTag(id: String): LibraryFilters = copy(tagFilters = tagFilters - id)

    fun clearTags(): LibraryFilters = copy(tagFilters = emptyMap(), matchAllTags = false)

    fun forReport(report: InstalledReport?): LibraryFilters =
        if (readyToPlayPairingId == report?.pairingId) this else copy(readyToPlayPairingId = null)

    fun clearAll(): LibraryFilters = LibraryFilters()

    /** The category responsible for an empty result, or null when no filter is active. */
    fun emptyReason(): LibraryEmptyReason? = when {
        !hasActiveFilters -> null
        activeCategoryCount > 1 -> LibraryEmptyReason.COMBINED
        query.isNotBlank() -> LibraryEmptyReason.QUERY
        selectedGenreIds.isNotEmpty() -> LibraryEmptyReason.GENRES
        tagFilters.isNotEmpty() -> LibraryEmptyReason.TAGS
        notCoveredOnly -> LibraryEmptyReason.NOT_COVERED
        familySharedOnly -> LibraryEmptyReason.FAMILY_SHARED
        readyToPlayOnly -> LibraryEmptyReason.READY_TO_PLAY
        else -> null
    }

    /** Every active filter becomes a removable chip, including the query. */
    fun activeChips(availableGenres: Iterable<GameGenre>): List<LibraryFilterChip> {
        val labelsById = availableGenres
            .associateBy(GameGenre::id)
        return buildList {
            if (query.isNotBlank()) {
                add(LibraryFilterChip(LibraryFilterChipKind.QUERY, query.trim()))
            }
            selectedGenreIds
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { labelsById[it]?.label ?: it })
                .forEach { id ->
                    add(
                        LibraryFilterChip(
                            kind = LibraryFilterChipKind.GENRE,
                            value = id,
                            label = labelsById[id]?.label ?: id,
                        ),
                    )
                }
            val (excluded, included) = tagFilters.entries
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.value.label })
                .partition { it.value.excluded }
            included.forEach { (id, tag) -> add(LibraryFilterChip(LibraryFilterChipKind.TAG, id, tag.label)) }
            if (requiresAllTags) add(LibraryFilterChip(LibraryFilterChipKind.ALL_TAGS))
            excluded.forEach { (id, tag) -> add(LibraryFilterChip(LibraryFilterChipKind.EXCLUDED_TAG, id, tag.label)) }
            if (notCoveredOnly) {
                add(LibraryFilterChip(LibraryFilterChipKind.NOT_COVERED))
            }
            if (familySharedOnly) {
                add(LibraryFilterChip(LibraryFilterChipKind.FAMILY_SHARED))
            }
            if (readyToPlayOnly) add(LibraryFilterChip(LibraryFilterChipKind.READY_TO_PLAY))
        }
    }
}

/** One tag that games need to have or must not have. */
data class LibraryTagFilter(
    /** Kept with the choice, because the last game with this tag can leave the library meanwhile. */
    val label: String,
    val excluded: Boolean = false,
)

enum class LibraryEmptyReason {
    QUERY,
    GENRES,
    TAGS,
    NOT_COVERED,
    FAMILY_SHARED,
    READY_TO_PLAY,
    COMBINED,
}

enum class LibraryFilterChipKind {
    QUERY,
    GENRE,
    TAG,

    /** Every included tag is required. Removing it goes back to any of them. */
    ALL_TAGS,
    EXCLUDED_TAG,
    NOT_COVERED,
    FAMILY_SHARED,
    READY_TO_PLAY,
}

data class LibraryFilterChip(
    val kind: LibraryFilterChipKind,
    val value: String? = null,
    val label: String? = null,
)

/** Apply the complete immutable filter set in one place, preserving the input order. */
internal fun <T : LibraryRow> List<T>.filterByLibraryFilters(
    filters: LibraryFilters,
    report: InstalledReport? = null,
): List<T> {
    val installed = report?.takeIf { it.pairingId == filters.readyToPlayPairingId }?.games
    return matching(filters.query)
        .filter { game ->
            filters.selectedGenreIds.isEmpty() || game.genres.any { it.id in filters.selectedGenreIds }
        }
        .filterByTags(filters)
        .filter { game -> !filters.notCoveredOnly || game.hltbStatus == HltbMatchState.NOT_COVERED }
        .filter { game -> !filters.familySharedOnly || game.isFamilyShared }
        .filter { game -> installed == null || game.appId in installed }
}

/** A game with unknown tags matches no included tag, and no excluded tag can remove it. */
private fun <T : LibraryRow> List<T>.filterByTags(filters: LibraryFilters): List<T> {
    if (filters.tagFilters.isEmpty()) return this
    val included = filters.includedTagIds
    val excluded = filters.excludedTagIds
    return filter { game ->
        val tags = game.tags?.matching.orEmpty().mapTo(HashSet()) { it.id }
        tags.none { it in excluded } && when {
            included.isEmpty() -> true
            filters.matchAllTags -> tags.containsAll(included)
            else -> tags.any { it in included }
        }
    }
}

private fun Boolean.toInt(): Int = if (this) 1 else 0

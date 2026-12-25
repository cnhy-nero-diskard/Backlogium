package com.example.backlogium.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagLookupWork
import com.example.backlogium.domain.TagSource
import compose.icons.TablerIcons
import compose.icons.tablericons.Ban
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.Minus
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Tag

/** One tag in the visible library. A filter for it finds [games] of them. */
data class LibraryTagCount(val id: String, val label: String, val games: Int)

/** Why there are no tags to choose from. */
enum class LibraryTagNotice { OFF, LOOKING_UP, LOOKUP_UNFINISHED, NONE_FOUND }

/** What the tag filters can offer for the visible library. */
data class LibraryTagCatalog(
    /** Most common first. */
    val tags: List<LibraryTagCount> = emptyList(),
    val gamesWithoutInformation: Int = 0,
    /** Where [tags] come from, or null while there are none. */
    val source: TagSource? = null,
    /** Set only while [tags] is empty. */
    val notice: LibraryTagNotice? = LibraryTagNotice.OFF,
)

/** [games] holds the tags of every visible game, or null for one whose tags are unknown. */
internal fun libraryTagCatalog(games: List<GameTags?>, noticeWithoutTags: LibraryTagNotice): LibraryTagCatalog {
    val tags = games.asSequence().filterNotNull().flatMap { it.matching }
    val labels = tags.associate { it.id to it.label }
    val counts = tags.groupingBy(GameTag::id).eachCount()
        .map { (id, count) -> LibraryTagCount(id, labels.getValue(id), count) }
        .sortedWith(compareByDescending(LibraryTagCount::games).thenBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    return LibraryTagCatalog(
        tags = counts,
        gamesWithoutInformation = games.count { it == null },
        // Only one source is in use at a time.
        source = games.firstNotNullOfOrNull { it?.source }.takeIf { counts.isNotEmpty() },
        notice = noticeWithoutTags.takeIf { counts.isEmpty() },
    )
}

/** A lookup that is running again says so, even if the one before it failed. */
internal fun TagLookupStatus.noticeWithoutTags(): LibraryTagNotice = when {
    source == TagSource.OFF -> LibraryTagNotice.OFF
    work is TagLookupWork.Running -> LibraryTagNotice.LOOKING_UP
    problem != null || isOnHold -> LibraryTagNotice.LOOKUP_UNFINISHED
    work == TagLookupWork.Waiting -> LibraryTagNotice.LOOKING_UP
    else -> LibraryTagNotice.NONE_FOUND
}

/** Opens the tag picker or, while there are no tags to choose from, explains why. */
@Composable
internal fun LibraryTagsEntry(
    catalog: LibraryTagCatalog,
    filters: LibraryFilters,
    onChooseTags: () -> Unit,
    onOpenGameTags: () -> Unit,
) {
    val notice = catalog.notice
    val detail = when (notice) {
        LibraryTagNotice.OFF -> stringResource(R.string.library_tags_set_up_detail)
        LibraryTagNotice.LOOKING_UP -> stringResource(R.string.library_tags_looking_up)
        LibraryTagNotice.LOOKUP_UNFINISHED -> stringResource(R.string.library_tags_lookup_unfinished)
        LibraryTagNotice.NONE_FOUND -> stringResource(R.string.library_tags_none_found)
        null -> chosenTagsText(filters)?.let { chosen ->
            listOfNotNull(chosen, unknownTagsText(catalog)).joinToString("\n")
        }
    }
    LibraryToolAction(
        title = stringResource(
            when (notice) {
                LibraryTagNotice.OFF -> R.string.library_tags_set_up
                null -> R.string.library_tags_choose
                else -> R.string.library_tags_open_settings
            },
        ),
        detail = detail,
        icon = TablerIcons.Tag,
        trailingIcon = TablerIcons.ChevronRight,
        onClick = if (notice == null) onChooseTags else onOpenGameTags,
        // Lines the title up with the checkbox rows above, whose boxes are wider than the icon.
        modifier = Modifier.padding(start = 2.dp),
    )
}

/** Tags have a sheet of their own, because a library can easily have more than 200 of them. */
@Composable
internal fun LibraryTagSheet(
    catalog: LibraryTagCatalog,
    filters: LibraryFilters,
    onToggleTag: (id: String, label: String, excluded: Boolean) -> Unit,
    onSetMatchAll: (Boolean) -> Unit,
    onClearTags: () -> Unit,
    onOpenGameTags: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visibleTags = remember(catalog.tags, query) {
        catalog.tags.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    LibraryControlSheet(
        title = R.string.library_tags,
        onDismiss = onDismiss,
        headerActions = {
            TextButton(onClick = onClearTags, enabled = filters.tagFilters.isNotEmpty() || filters.matchAllTags) {
                Text(stringResource(R.string.library_clear_tags_action))
            }
        },
    ) {
        LazyColumn(
            // Always full height, so the search field stays in place while the results shrink.
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SheetPadding, end = SheetPadding, bottom = 20.dp),
        ) {
            item(key = "tag-controls") {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    catalog.source?.let { LibraryTagOrigin(it, onOpenGameTags) }
                    Text(
                        chosenTagsText(filters) ?: stringResource(R.string.library_tags_none_chosen),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LibraryTagMatchChoice(filters.matchAllTags, onSetMatchAll)
                    unknownTagsText(catalog)?.let { unknown ->
                        Text(
                            unknown + " " + stringResource(R.string.library_tags_unknown_effect),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LibrarySearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onClear = { query = "" },
                        hint = stringResource(R.string.library_tags_search),
                        clearLabel = stringResource(R.string.library_tags_clear_search),
                    )
                }
            }
            if (visibleTags.isEmpty()) {
                item(key = "tag-empty") {
                    Text(
                        stringResource(R.string.library_tags_no_match),
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(visibleTags, key = { "tag-${it.id}" }) { tag ->
                LibraryTagRow(tag, filters.tagFilters[tag.id]) { excluded -> onToggleTag(tag.id, tag.label, excluded) }
            }
        }
    }
}

/** Small, because it only explains the list. It opens the page where the source is chosen. */
@Composable
private fun LibraryTagOrigin(source: TagSource, onOpenGameTags: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.heightIn(min = 48.dp).clickable(
            role = Role.Button, onClickLabel = stringResource(R.string.library_tags_open_settings), onClick = onOpenGameTags,
        ),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tagsFromText(source), color = color, style = MaterialTheme.typography.labelSmall)
        Icon(TablerIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(14.dp), tint = color)
    }
}

/** For places where other text about chosen tags is near, so "Chosen by" could be misread. */
@Composable
internal fun tagsFromText(source: TagSource): String =
    stringResource(if (source == TagSource.JEV) R.string.tags_from_jev else R.string.tags_from_steam)

@Composable
private fun LibraryTagMatchChoice(matchAll: Boolean, onSetMatchAll: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val buttonColors = SegmentedButtonDefaults.colors(
        activeContainerColor = colors.primaryContainer,
        activeContentColor = colors.onPrimaryContainer,
        inactiveContainerColor = colors.surface,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(R.string.library_tags_match_any, R.string.library_tags_match_all).forEachIndexed { index, label ->
            val all = index == 1
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index, 2),
                selected = matchAll == all,
                onClick = { onSetMatchAll(all) },
                colors = buttonColors,
                label = { Text(stringResource(label)) },
            )
        }
    }
}

/** The state is written out and has its own icon, so it never depends on color. */
@Composable
private fun LibraryTagRow(tag: LibraryTagCount, choice: LibraryTagFilter?, onToggle: (excluded: Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val games = pluralStringResource(R.plurals.library_tag_games, tag.games, tag.games)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (choice != null) colors.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(tag.label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    when (choice?.excluded) {
                        null -> games
                        false -> stringResource(R.string.library_tag_included, games)
                        true -> stringResource(R.string.library_tag_excluded, games)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            LibraryTagToggle(
                checked = choice?.excluded == false,
                icon = TablerIcons.Plus,
                checkedIcon = TablerIcons.Check,
                description = stringResource(R.string.library_tag_include, tag.label),
                onToggle = { onToggle(false) },
            )
            LibraryTagToggle(
                checked = choice?.excluded == true,
                icon = TablerIcons.Minus,
                checkedIcon = TablerIcons.Ban,
                description = stringResource(R.string.library_tag_exclude, tag.label),
                onToggle = { onToggle(true) },
            )
        }
    }
}

@Composable
private fun LibraryTagToggle(
    checked: Boolean,
    icon: ImageVector,
    checkedIcon: ImageVector,
    description: String,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilledIconToggleButton(
        checked = checked,
        onCheckedChange = { onToggle() },
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = colors.surfaceVariant.copy(alpha = 0.48f),
            contentColor = colors.onSurface,
            checkedContainerColor = colors.primary,
            checkedContentColor = colors.onPrimary,
        ),
    ) {
        Icon(if (checked) checkedIcon else icon, contentDescription = description, modifier = Modifier.size(20.dp))
    }
}

/** For example "2 included · 1 excluded", or null while no tag is chosen. */
@Composable
private fun chosenTagsText(filters: LibraryFilters): String? {
    val included = filters.includedTagIds.size
    val excluded = filters.excludedTagIds.size
    return listOfNotNull(
        if (included > 0) stringResource(R.string.library_tags_included, included) else null,
        if (excluded > 0) stringResource(R.string.library_tags_excluded, excluded) else null,
    ).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun unknownTagsText(catalog: LibraryTagCatalog): String? =
    catalog.gamesWithoutInformation.takeIf { it > 0 }
        ?.let { pluralStringResource(R.plurals.library_tags_unknown, it, it) }

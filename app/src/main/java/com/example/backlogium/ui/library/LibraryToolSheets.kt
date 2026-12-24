package com.example.backlogium.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.ui.collections.GenreFilterChoice
import com.example.backlogium.ui.components.icon
import com.example.backlogium.ui.components.labelRes
import compose.icons.TablerIcons
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronRight
import compose.icons.tablericons.ListCheck
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Search
import compose.icons.tablericons.X

private val ToolGroupShape = RoundedCornerShape(16.dp)
internal val SheetPadding = 20.dp

@Composable
internal fun LibraryToolsSheet(
    density: GameListDensity,
    allGames: List<LibraryBatchGame>,
    refreshing: Boolean,
    reviewCount: Int,
    matchCenterCount: Int,
    onDensityChange: (GameListDensity) -> Unit,
    onSelectGames: () -> Unit,
    onRefreshUncovered: () -> Unit,
    onForceRefresh: () -> Unit,
    onOpenReview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val uncoveredCount = allGames.count { it.hltbStatus == HltbMatchState.NOT_COVERED }
    LibraryControlSheet(R.string.library_tools, onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState())
                .padding(start = SheetPadding, end = SheetPadding, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryToolHeading(stringResource(R.string.library_display_density))
                LibraryDensityOptions(density, onDensityChange)
            }
            LibraryToolGroup {
                LibraryToolAction(
                    title = stringResource(R.string.library_select_games),
                    detail = stringResource(R.string.library_select_games_detail),
                    icon = TablerIcons.ListCheck,
                    enabled = !refreshing && allGames.isNotEmpty(),
                    onClick = onSelectGames,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryToolHeading(stringResource(R.string.library_hltb_data))
                LibraryToolGroup {
                    // Unmatched entries can need rescue even when the review-only count is zero.
                    if (matchCenterCount > 0) {
                        LibraryToolAction(
                            title = if (reviewCount > 0) {
                                stringResource(R.string.library_open_hltb_review, reviewCount)
                            } else {
                                stringResource(R.string.library_hltb_match_center)
                            },
                            icon = HltbGlyphs.NeedsReview,
                            trailingIcon = TablerIcons.ChevronRight,
                            onClick = onOpenReview,
                        )
                        LibraryToolDivider()
                    }
                    LibraryToolAction(
                        title = stringResource(R.string.library_refresh_uncovered_hltb),
                        detail = if (uncoveredCount > 0) {
                            pluralStringResource(R.plurals.library_uncovered_lookup_count, uncoveredCount, uncoveredCount)
                        } else {
                            stringResource(R.string.library_no_uncovered_games)
                        },
                        icon = TablerIcons.Search,
                        enabled = !refreshing && uncoveredCount > 0,
                        onClick = onRefreshUncovered,
                    )
                    LibraryToolDivider()
                    LibraryToolAction(
                        title = stringResource(R.string.library_force_refresh_hltb),
                        detail = stringResource(R.string.library_force_refresh_detail),
                        icon = TablerIcons.Refresh,
                        enabled = !refreshing && allGames.isNotEmpty(),
                        onClick = onForceRefresh,
                    )
                }
            }
            LibrarySymbolLegend()
        }
    }
}

@Composable
internal fun LibraryFiltersSheet(
    filters: LibraryFilters,
    genreCatalog: List<GenreFilterChoice>,
    tagCatalog: LibraryTagCatalog,
    showReadyToPlay: Boolean,
    onClearFilters: () -> Unit,
    onToggleGenre: (String) -> Unit,
    onSetFamilyShared: (Boolean) -> Unit,
    onSetReadyToPlay: (Boolean) -> Unit,
    onSetNotCovered: (Boolean) -> Unit,
    onChooseTags: () -> Unit,
    onOpenGameTags: () -> Unit,
    onDismiss: () -> Unit,
) {
    var genreQuery by rememberSaveable { mutableStateOf("") }
    val query = genreQuery.trim()
    val visibleGenres = remember(genreCatalog, query) {
        genreCatalog.filter { it.label.contains(query, ignoreCase = true) }
    }
    val selectedCount = filters.selectedGenreIds.size
    LibraryControlSheet(
        title = R.string.library_filters,
        onDismiss = onDismiss,
        headerActions = {
            TextButton(onClick = onClearFilters, enabled = filters.hasActiveFilters) {
                Text(stringResource(R.string.library_clear_all))
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = SheetPadding, end = SheetPadding, top = 8.dp, bottom = 20.dp),
        ) {
            item(key = "game-filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryToolHeading(stringResource(R.string.library_game_filters))
                    LibraryToolGroup {
                        LibraryFilterRow(stringResource(R.string.library_family_shared), filters.familySharedOnly, onSetFamilyShared)
                        LibraryToolDivider()
                        if (showReadyToPlay) {
                            LibraryFilterRow(stringResource(R.string.library_ready_to_play), filters.readyToPlayOnly, onSetReadyToPlay)
                            LibraryToolDivider()
                        }
                        LibraryFilterRow(
                            title = stringResource(R.string.library_not_covered),
                            checked = filters.notCoveredOnly,
                            onCheckedChange = onSetNotCovered,
                            detail = stringResource(R.string.library_not_covered_explanation),
                        )
                        LibraryToolDivider()
                        LibraryTagsEntry(tagCatalog, filters, onChooseTags, onOpenGameTags)
                    }
                }
            }
            item(key = "genre-search") {
                Column(
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LibraryToolHeading(stringResource(R.string.library_genres))
                        if (selectedCount > 0) {
                            Text(
                                pluralStringResource(R.plurals.library_genres_selected, selectedCount, selectedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    LibrarySearchField(
                        query = genreQuery,
                        onQueryChange = { genreQuery = it },
                        onClear = { genreQuery = "" },
                        hint = stringResource(R.string.library_search_genres),
                        clearLabel = stringResource(R.string.library_clear_genre_search),
                    )
                }
            }
            if (visibleGenres.isEmpty()) {
                item(key = "genre-empty") {
                    Text(
                        stringResource(if (genreCatalog.isEmpty()) R.string.library_no_genres_available else R.string.library_no_genres_match),
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(visibleGenres, key = { "genre-${it.id}" }) { genre ->
                val checked = genre.id in filters.selectedGenreIds
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                ) {
                    LibraryFilterRow(genre.label, checked, { onToggleGenre(genre.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryControlSheet(
    title: Int,
    onDismiss: () -> Unit,
    headerActions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = SheetPadding, end = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(title),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            headerActions()
            IconButton(onClick = onDismiss) {
                Icon(TablerIcons.X, contentDescription = stringResource(R.string.library_close_sheet), modifier = Modifier.size(20.dp))
            }
        }
        content()
    }
}

@Composable
private fun LibraryDensityOptions(density: GameListDensity, onDensityChange: (GameListDensity) -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        if (maxWidth >= 252.dp * fontScale) {
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GameListDensity.entries.forEach { option ->
                    LibraryDensityOption(option, density == option, { onDensityChange(option) }, Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GameListDensity.entries.forEach { option ->
                    LibraryDensityOption(option, density == option, { onDensityChange(option) }, Modifier.fillMaxWidth(), stacked = true)
                }
            }
        }
    }
}

@Composable
private fun LibraryDensityOption(
    option: GameListDensity,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    stacked: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(option.labelRes)
    val accent = if (selected) colors.primary else colors.onSurfaceVariant
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.semantics { role = Role.RadioButton },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primaryContainer.copy(alpha = 0.45f) else colors.surfaceVariant.copy(alpha = 0.38f),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.20f)),
    ) {
        if (stacked) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(option.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = accent)
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                if (selected) Icon(TablerIcons.Check, null, Modifier.size(16.dp), tint = accent)
            }
        } else {
            Box {
                Column(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = 88.dp).padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                ) {
                    Icon(option.icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = accent)
                    Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2)
                }
                if (selected) {
                    Icon(TablerIcons.Check, null, Modifier.align(Alignment.TopEnd).padding(7.dp).size(14.dp), tint = accent)
                }
            }
        }
    }
}

@Composable
internal fun LibraryToolHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun LibraryToolGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ToolGroupShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column { content() }
    }
}

@Composable
private fun LibraryToolDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
    )
}

@Composable
internal fun LibraryToolAction(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val opacity = if (enabled) 1f else 0.38f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent,
        contentColor = colors.onSurface.copy(alpha = opacity),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = colors.primary.copy(alpha = opacity))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant.copy(alpha = opacity))
                }
            }
            if (trailingIcon != null) {
                Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant.copy(alpha = opacity))
            }
        }
    }
}

@Composable
private fun LibraryFilterRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    detail: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

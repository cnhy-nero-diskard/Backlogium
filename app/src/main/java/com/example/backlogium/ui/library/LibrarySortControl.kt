package com.example.backlogium.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.LibrarySortDirection
import com.example.backlogium.domain.LibrarySortKey
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown

private val SortShape = RoundedCornerShape(12.dp)

@Composable
internal fun LibrarySortControl(
    sort: LibrarySortKey,
    direction: LibrarySortDirection,
    onSortChange: (LibrarySortKey) -> Unit,
    onDirectionChange: (LibrarySortDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.background(colors.surfaceVariant.copy(alpha = 0.48f), SortShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibrarySortMenu(
            active = sort,
            options = LibrarySortKey.entries,
            controlLabel = stringResource(R.string.library_change_sort_order),
            label = { librarySortLabelText(it) },
            detail = {
                if (it == LibrarySortKey.ADDED_RECENTLY) stringResource(R.string.library_sort_added_explanation) else null
            },
            onChange = onSortChange,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(Modifier.width(1.dp).height(20.dp).background(colors.onSurfaceVariant.copy(alpha = 0.25f)))
        IconButton(onClick = { onDirectionChange(direction.flipped()) }) {
            Icon(
                imageVector = when (direction) {
                    LibrarySortDirection.ASCENDING -> TablerIcons.ArrowUp
                    LibrarySortDirection.DESCENDING -> TablerIcons.ArrowDown
                },
                contentDescription = stringResource(
                    R.string.library_sorted_direction,
                    librarySortDirectionText(sort, direction),
                    librarySortDirectionText(sort, direction.flipped()),
                ),
                modifier = Modifier.size(18.dp),
                tint = colors.primary,
            )
        }
    }
}

@Composable
internal fun WishlistSortControl(mode: WishlistSortMode, onSortChange: (WishlistSortMode) -> Unit) {
    LibrarySortMenu(
        active = mode,
        options = WishlistSortMode.entries,
        controlLabel = stringResource(R.string.wishlist_sort),
        label = { stringResource(it.labelRes) },
        onChange = onSortChange,
        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f), SortShape),
    )
}

@Composable
private fun <T> LibrarySortMenu(
    active: T,
    options: List<T>,
    controlLabel: String,
    label: @Composable (T) -> String,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    detail: @Composable (T) -> String? = { null },
) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = label(active)
    val colors = MaterialTheme.colorScheme
    Box(modifier) {
        TextButton(
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = controlLabel
                stateDescription = currentLabel
            },
            shape = SortShape,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(currentLabel, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(TablerIcons.ChevronDown, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(248.dp),
            offset = DpOffset(0.dp, 4.dp),
            shape = SortShape,
            containerColor = colors.surface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, colors.onSurfaceVariant.copy(alpha = 0.22f)),
        ) {
            Text(
                stringResource(R.string.library_sort_by),
                Modifier.padding(start = 18.dp, top = 6.dp, bottom = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            options.forEach { option ->
                val isSelected = option == active
                val explanation = detail(option)
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(label(option), style = MaterialTheme.typography.bodyMedium)
                            if (explanation != null) {
                                Text(explanation, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onChange(option)
                    },
                    modifier = Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) colors.primaryContainer.copy(alpha = 0.55f) else Color.Transparent)
                        .semantics { selected = isSelected },
                    trailingIcon = if (isSelected) {
                        { Icon(TablerIcons.Check, null, Modifier.size(18.dp), tint = colors.primary) }
                    } else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun librarySortLabelText(key: LibrarySortKey): String = when (key) {
    LibrarySortKey.PLAYTIME -> stringResource(R.string.library_sort_playtime)
    LibrarySortKey.NAME -> stringResource(R.string.library_sort_name)
    LibrarySortKey.RECENT_ACTIVITY -> stringResource(R.string.library_sort_recently_played)
    LibrarySortKey.XP_CONTRIBUTED -> stringResource(R.string.library_sort_xp_contributed)
    LibrarySortKey.ADDED_RECENTLY -> stringResource(R.string.library_sort_added_recently)
}

@Composable
private fun librarySortDirectionText(
    key: LibrarySortKey,
    direction: LibrarySortDirection,
): String = when (key) {
    LibrarySortKey.NAME -> when (direction) {
        LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_a_to_z)
        LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_z_to_a)
    }

    LibrarySortKey.ADDED_RECENTLY -> when (direction) {
        LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_oldest_first)
        LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_newest_first)
    }

    LibrarySortKey.PLAYTIME, LibrarySortKey.RECENT_ACTIVITY, LibrarySortKey.XP_CONTRIBUTED ->
        when (direction) {
            LibrarySortDirection.ASCENDING -> stringResource(R.string.library_sort_lowest_first)
            LibrarySortDirection.DESCENDING -> stringResource(R.string.library_sort_highest_first)
        }
}

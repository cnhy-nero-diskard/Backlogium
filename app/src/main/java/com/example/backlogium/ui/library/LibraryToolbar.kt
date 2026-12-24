package com.example.backlogium.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import compose.icons.TablerIcons
import compose.icons.tablericons.Adjustments
import compose.icons.tablericons.Filter
import compose.icons.tablericons.Search
import compose.icons.tablericons.X

private val ToolbarShape = RoundedCornerShape(14.dp)

@Composable
internal fun LibraryToolbar(
    query: String,
    activeFilterCount: Int,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onFilters: () -> Unit,
    onTools: () -> Unit,
) {
    val filters = stringResource(R.string.library_filters)
    val filterDescription = if (activeFilterCount > 0) {
        stringResource(R.string.library_filters_count, activeFilterCount)
    } else {
        filters
    }
    val filterStyle = MaterialTheme.typography.labelLarge
    val hintStyle = MaterialTheme.typography.bodyLarge
    val fullHint = stringResource(R.string.library_search_games_or_genres)
    val compactHint = stringResource(R.string.library_search_library)
    val shortHint = stringResource(R.string.library_search_short)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelWidth = with(density) { textMeasurer.measure(filters, filterStyle).size.width.toDp() }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val iconActionsWidth = 112.dp // Two 48 dp targets and two 8 dp gaps.
        val labeledActionsWidth = iconActionsWidth + labelWidth + 2.dp
        val showFilterLabel = maxWidth - labeledActionsWidth >= 192.dp
        val fieldWidth = maxWidth - if (showFilterLabel) labeledActionsWidth else iconActionsWidth
        val hintWidth = fieldWidth - 64.dp // Leading icon and padding on the trailing edge.
        val hint = listOf(fullHint, compactHint).firstOrNull {
            with(density) { textMeasurer.measure(it, hintStyle).size.width.toDp() <= hintWidth }
        } ?: shortHint
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibrarySearchField(query, onQueryChange, onClearQuery, Modifier.weight(1f), hint = hint)
            ToolbarAction(
                icon = TablerIcons.Filter,
                description = filterDescription,
                label = filters.takeIf { showFilterLabel },
                active = activeFilterCount > 0,
                onClick = onFilters,
            )
            ToolbarAction(
                icon = TablerIcons.Adjustments,
                description = stringResource(R.string.library_tools),
                onClick = onTools,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    label: String? = null,
    active: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
    ) {
        Surface(
            onClick = onClick,
            shape = ToolbarShape,
            color = if (active) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.48f),
            contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    if (label != null) {
                        Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (active) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp)
                            .background(colors.primary, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String = stringResource(R.string.library_search_games_or_genres),
    clearLabel: String = stringResource(R.string.library_clear_search),
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = ToolbarShape,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = colors.surfaceVariant.copy(alpha = 0.28f),
            focusedContainerColor = colors.surfaceVariant.copy(alpha = 0.28f),
            unfocusedBorderColor = colors.onSurfaceVariant.copy(alpha = 0.33f),
        ),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(TablerIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = onClear) {
                    Icon(TablerIcons.X, contentDescription = clearLabel, modifier = Modifier.size(20.dp))
                }
            }
        },
    )
}

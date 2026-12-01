package com.example.backlogium.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

/** Exact destination routes keep pushed screens and graph routes outside the tab bar. */
internal fun topLevelDestination(route: String?): Destination? =
    Destination.entries.firstOrNull { it.route == route }

internal val LocalNavigationClearance = compositionLocalOf { 0.dp }

/** Scroll content owns the measured capsule clearance. Pushed destinations use ordinary insets. */
@Composable
internal fun NavigationViewport(route: String?, insets: PaddingValues, content: @Composable () -> Unit) {
    val direction = LocalLayoutDirection.current
    val isTab = topLevelDestination(route) != null
    val viewport = PaddingValues(
        start = insets.calculateStartPadding(direction),
        top = insets.calculateTopPadding(),
        end = insets.calculateEndPadding(direction),
        bottom = if (isTab) 0.dp else insets.calculateBottomPadding(),
    )
    CompositionLocalProvider(LocalNavigationClearance provides if (isTab) insets.calculateBottomPadding() else 0.dp) {
        Box(Modifier.padding(viewport).consumeWindowInsets(insets)) { content() }
    }
}

@Composable
internal fun AppBottomNavigation(
    currentRoute: String?,
    onDestinationSelected: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = topLevelDestination(currentRoute) ?: return
    BoxWithConstraints(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.labelMedium
        val longestLabelPx = remember(measurer, labelStyle) {
            Destination.entries.maxOf { measurer.measure(it.label, style = labelStyle, softWrap = false).size.width }
        }
        // Material leaves 8 dp between neighboring items. Use the width left for each label.
        val itemWidth = (maxWidth - 8.dp * (Destination.entries.size - 1)) / Destination.entries.size
        val showLabels = with(LocalDensity.current) { longestLabelPx <= itemWidth.toPx() }
        NavigationBar(
            modifier = modifier.clip(CircleShape),
            windowInsets = WindowInsets(0),
            containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
            tonalElevation = 0.dp,
        ) {
            Destination.entries.forEach { destination ->
                NavigationBarItem(
                    selected = destination == selected,
                    onClick = { onDestinationSelected(destination) },
                    icon = { Icon(destination.icon, contentDescription = if (showLabels) null else destination.label) },
                    label = if (showLabels) {
                        { Text(destination.label, style = labelStyle, maxLines = 1, softWrap = false) }
                    } else null,
                )
            }
        }
    }
}

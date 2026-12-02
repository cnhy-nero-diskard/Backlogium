package com.example.backlogium.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.backlogium.ui.util.rememberReducedMotion

/** Exact destination routes keep pushed screens and graph routes outside the tab bar. */
internal fun topLevelDestination(route: String?): Destination? =
    Destination.entries.firstOrNull { it.route == route }

internal val LocalNavigationClearance = compositionLocalOf { 0.dp }

/** Scroll content owns the measured capsule clearance. Pushed destinations use ordinary insets. */
@Composable
internal fun NavigationViewport(
    route: String?,
    insets: PaddingValues,
    backdrop: NavigationBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val isTab = topLevelDestination(route) != null
    val viewport = PaddingValues(
        start = insets.calculateStartPadding(direction),
        top = insets.calculateTopPadding(),
        end = insets.calculateEndPadding(direction),
        bottom = if (isTab) 0.dp else insets.calculateBottomPadding(),
    )
    CompositionLocalProvider(LocalNavigationClearance provides if (isTab) insets.calculateBottomPadding() else 0.dp) {
        Box(
            Modifier.padding(viewport).consumeWindowInsets(insets)
                .captureNavigationBackdrop(backdrop.takeIf { isTab }),
        ) { content() }
    }
}

private val CapsuleInset = 8.dp
private val TabSpacing = 2.dp
private val TabContentPadding = 4.dp

@Composable
internal fun AppBottomNavigation(
    currentRoute: String?,
    onDestinationSelected: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: NavigationBackdrop? = null,
) {
    val selected = topLevelDestination(currentRoute) ?: return
    BoxWithConstraints(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val colors = MaterialTheme.colorScheme
        val labelStyles = listOf(MaterialTheme.typography.labelMedium, MaterialTheme.typography.labelSmall)
        val measurer = rememberTextMeasurer()
        val widestLabels = remember(measurer, labelStyles) {
            labelStyles.associateWith { style ->
                Destination.entries.maxOf { measurer.measure(it.label, style = style, softWrap = false).size.width }
            }
        }
        val tabWidth = (maxWidth - CapsuleInset * 2 - TabSpacing * (Destination.entries.size - 1)) /
            Destination.entries.size
        val labelWidthPx = with(LocalDensity.current) { (tabWidth - TabContentPadding * 2).toPx() }
        val labelStyle = labelStyles.firstOrNull { widestLabels.getValue(it) <= labelWidthPx }
        val selectedIndex = selected.ordinal.toFloat()
        val indicatorPosition = if (rememberReducedMotion()) {
            rememberUpdatedState(selectedIndex)
        } else {
            animateFloatAsState(selectedIndex, tween(durationMillis = 240), label = "Selected tab")
        }
        val selection = Brush.verticalGradient(
            listOf(colors.primaryContainer.copy(alpha = 0.96f), colors.primaryContainer.copy(alpha = 0.72f)),
        )
        val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        Box(modifier.fillMaxWidth().navigationGlass(backdrop).padding(CapsuleInset)) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.width(tabWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = indicatorPosition.value * (tabWidth + TabSpacing).toPx() * direction
                        }
                        .background(selection, CircleShape)
                        .border(1.dp, colors.primary.copy(alpha = 0.22f), CircleShape)
                        .testTag("app-bottom-indicator"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(TabSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Destination.entries.forEach { destination ->
                    val isSelected = destination == selected
                    val contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                onClick = { onDestinationSelected(destination) },
                                role = Role.Tab,
                            )
                            .padding(TabContentPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = if (labelStyle == null) destination.label else null,
                            modifier = Modifier.size(22.dp),
                            tint = contentColor,
                        )
                        if (labelStyle != null) {
                            Text(destination.label, style = labelStyle, color = contentColor, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

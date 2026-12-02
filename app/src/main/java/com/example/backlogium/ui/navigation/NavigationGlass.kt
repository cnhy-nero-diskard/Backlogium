package com.example.backlogium.ui.navigation

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@Stable
internal class NavigationBackdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Unspecified)
}

internal fun Modifier.captureNavigationBackdrop(backdrop: NavigationBackdrop?): Modifier {
    if (backdrop == null) return this
    return onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                backdrop.layer.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }
}

@Composable
internal fun rememberNavigationBackdrop(): NavigationBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { NavigationBackdrop(layer) }
}

@Composable
internal fun Modifier.navigationGlass(backdrop: NavigationBackdrop?): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.36f else 0.88f),
            colors.outline.copy(alpha = if (dark) 0.18f else 0.28f),
        ),
    )
    val blurLayer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Unspecified) }

    return shadow(8.dp, CircleShape, clip = false)
        .clip(CircleShape)
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawWithCache {
            val radius = 12.dp.toPx()
            val effect = BlurEffect(radius, radius)
            val surface = colors.surface
            val glass = Brush.verticalGradient(
                0f to surface.copy(alpha = 0.86f),
                0.5f to surface.copy(alpha = if (dark) 0.73f else 0.66f),
                1f to surface.copy(alpha = 0.81f),
            )
            val fallback = Brush.verticalGradient(
                listOf(surface.copy(alpha = 0.97f), surface.copy(alpha = 0.90f)),
            )
            blurLayer.renderEffect = effect
            onDrawBehind {
                val blurred = backdrop != null && backdrop.origin.isSpecified && origin.isSpecified &&
                    backdrop.layer.size != IntSize.Zero && effect.isSupported() &&
                    drawContext.canvas.nativeCanvas.isHardwareAccelerated
                if (blurred) {
                    val offset = backdrop.origin - origin
                    // Only the capsule-sized layer is rasterized for the blur.
                    blurLayer.record {
                        drawRect(colors.background)
                        translate(offset.x, offset.y) { drawLayer(backdrop.layer) }
                    }
                    drawLayer(blurLayer)
                }
                drawRect(if (blurred) glass else fallback)
            }
        }
        .border(1.dp, rim, CircleShape)
}

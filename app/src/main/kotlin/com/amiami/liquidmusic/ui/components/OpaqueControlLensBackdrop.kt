package com.amiami.liquidmusic.ui.components

import android.graphics.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import io.github.neoruaa.glasmio.glass.render.Backdrop

/**
 * Public opaque solid-color [Backdrop] that fills the **entire** padded `RenderEffect` clip
 * bounds (`nativeCanvas.getClipBounds`) instead of only `0..size`.
 *
 * Unlike `rememberCanvasBackdrop(color)` (which leaves transparent `(0,0,0,0)` pixels in the
 * AGSL refraction/blur padding zone around thumbs, causing distorted black borders on Light-mode
 * `LiquidSwitch` and `GlasmioSlider`), this provides exact opaque pixels across the full sampling
 * region while keeping zero `LayerBackdrop` / `RenderNode` references (strictly acyclic DAG).
 * Keyed on [fill] so Light ⇄ Dark theme toggles invalidate cached control-lens textures immediately.
 */
@Composable
fun rememberOpaqueControlLensBackdrop(fill: Color): Backdrop {
    val clipBounds = remember { Rect() }
    return remember(fill) {
        object : Backdrop {
            override val isCoordinatesDependent: Boolean = false

            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                if (drawContext.canvas.nativeCanvas.getClipBounds(clipBounds)) {
                    drawRect(
                        color = fill,
                        topLeft = Offset(clipBounds.left.toFloat(), clipBounds.top.toFloat()),
                        size = Size(clipBounds.width().toFloat(), clipBounds.height().toFloat()),
                    )
                } else {
                    drawRect(color = fill)
                }
            }
        }
    }
}

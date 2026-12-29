package com.amiami.liquidmusic.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/**
 * Vector icons ported from legacy-web/index.html SVG symbols.
 * Pure Compose ImageVectors with zero Apple CoreGlyphs dependency.
 */
object LiquidMusicIcons {
    private val Ink = SolidColor(Color.Black)

    private fun icon(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply(block).build()

    private fun ImageVector.Builder.svgPath(
        d: String,
        fill: Boolean = false,
        stroke: Boolean = false,
        strokeWidth: Float = 1.7f,
        fillAlpha: Float = 1f,
        evenOdd: Boolean = false,
    ) {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = if (fill) Ink else null,
            fillAlpha = fillAlpha,
            stroke = if (stroke) Ink else null,
            strokeLineWidth = if (stroke) strokeWidth else 0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            svgPath("M3.9,10.4 a6.5,6.5 0 1,0 13,0 a6.5,6.5 0 1,0 -13,0 Z", stroke = true, strokeWidth = 2.1f)
            svgPath("m15.2 15.2 4.8 4.8", stroke = true, strokeWidth = 2.35f)
        }
    }

    val House: ImageVector by lazy {
        icon("House") {
            svgPath("M4.3 10.7 11.25 4.45a1.15 1.15 0 0 1 1.5 0l6.95 6.25a1.6 1.6 0 0 1 .55 1.2v7.1a1.9 1.9 0 0 1-1.9 1.9H5.65a1.9 1.9 0 0 1-1.9-1.9v-7.1a1.6 1.6 0 0 1 .55-1.2z", stroke = true, strokeWidth = 1.85f)
            svgPath("M9.6 20.9v-5.3a2.4 2.4 0 0 1 4.8 0v5.3", stroke = true, strokeWidth = 1.8f)
        }
    }

    val Pthome: ImageVector by lazy {
        icon("Pthome") {
            svgPath("M11.15 3.65a1.35 1.35 0 0 1 1.7 0l7.45 6.55c.45.4.7.97.7 1.57v7.33A2.1 2.1 0 0 1 18.9 21.2h-4.45v-5.35a2.45 2.45 0 0 0-4.9 0v5.35H5.1A2.1 2.1 0 0 1 3 19.1v-7.33c0-.6.25-1.17.7-1.57z", fill = true, evenOdd = true)
        }
    }

    val Grid: ImageVector by lazy {
        icon("Grid") {
            svgPath("M5.7,3.8 H8.7 A1.9,1.9 0 0,1 10.6,5.7 V8.7 A1.9,1.9 0 0,1 8.7,10.6 H5.7 A1.9,1.9 0 0,1 3.8,8.7 V5.7 A1.9,1.9 0 0,1 5.7,3.8 Z", stroke = true, strokeWidth = 1.8f)
            svgPath("M15.3,3.8 H18.3 A1.9,1.9 0 0,1 20.2,5.7 V8.7 A1.9,1.9 0 0,1 18.3,10.6 H15.3 A1.9,1.9 0 0,1 13.4,8.7 V5.7 A1.9,1.9 0 0,1 15.3,3.8 Z", stroke = true, strokeWidth = 1.8f)
            svgPath("M5.7,13.4 H8.7 A1.9,1.9 0 0,1 10.6,15.3 V18.3 A1.9,1.9 0 0,1 8.7,20.2 H5.7 A1.9,1.9 0 0,1 3.8,18.3 V15.3 A1.9,1.9 0 0,1 5.7,13.4 Z", stroke = true, strokeWidth = 1.8f)
            svgPath("M15.3,13.4 H18.3 A1.9,1.9 0 0,1 20.2,15.3 V18.3 A1.9,1.9 0 0,1 18.3,20.2 H15.3 A1.9,1.9 0 0,1 13.4,18.3 V15.3 A1.9,1.9 0 0,1 15.3,13.4 Z", stroke = true, strokeWidth = 1.8f)
        }
    }

    val Ptgrid: ImageVector by lazy {
        icon("Ptgrid") {
            svgPath("M5.6,3.5 H8.8 A2.1,2.1 0 0,1 10.9,5.6 V8.8 A2.1,2.1 0 0,1 8.8,10.9 H5.6 A2.1,2.1 0 0,1 3.5,8.8 V5.6 A2.1,2.1 0 0,1 5.6,3.5 Z", fill = true)
            svgPath("M15.2,3.5 H18.4 A2.1,2.1 0 0,1 20.5,5.6 V8.8 A2.1,2.1 0 0,1 18.4,10.9 H15.2 A2.1,2.1 0 0,1 13.1,8.8 V5.6 A2.1,2.1 0 0,1 15.2,3.5 Z", fill = true)
            svgPath("M5.6,13.1 H8.8 A2.1,2.1 0 0,1 10.9,15.2 V18.4 A2.1,2.1 0 0,1 8.8,20.5 H5.6 A2.1,2.1 0 0,1 3.5,18.4 V15.2 A2.1,2.1 0 0,1 5.6,13.1 Z", fill = true)
            svgPath("M15.2,13.1 H18.4 A2.1,2.1 0 0,1 20.5,15.2 V18.4 A2.1,2.1 0 0,1 18.4,20.5 H15.2 A2.1,2.1 0 0,1 13.1,18.4 V15.2 A2.1,2.1 0 0,1 15.2,13.1 Z", fill = true)
        }
    }

    val Radio: ImageVector by lazy {
        icon("Radio") {
            svgPath("M10.25,12 a1.75,1.75 0 1,0 3.5,0 a1.75,1.75 0 1,0 -3.5,0 Z", fill = true)
            svgPath("M9.1 8.8a4.7 4.7 0 0 0 0 6.4M14.9 8.8a4.7 4.7 0 0 1 0 6.4M6.6 6.4a8.2 8.2 0 0 0 0 11.2M17.4 6.4a8.2 8.2 0 0 1 0 11.2M4.1 4.1a11.7 11.7 0 0 0 0 15.8M19.9 4.1a11.7 11.7 0 0 1 0 15.8", stroke = true, strokeWidth = 1.65f)
        }
    }

    val Ptradio: ImageVector by lazy {
        icon("Ptradio") {
            svgPath("M10.05,12 a1.95,1.95 0 1,0 3.9,0 a1.95,1.95 0 1,0 -3.9,0 Z", fill = true)
            svgPath("M8.95 8.65a4.85 4.85 0 0 0 0 6.7M15.05 8.65a4.85 4.85 0 0 1 0 6.7M6.35 6.15a8.5 8.5 0 0 0 0 11.7M17.65 6.15a8.5 8.5 0 0 1 0 11.7M3.75 3.75a12.1 12.1 0 0 0 0 16.5M20.25 3.75a12.1 12.1 0 0 1 0 16.5", stroke = true, strokeWidth = 1.9f)
        }
    }

    val Library: ImageVector by lazy {
        icon("Library") {
            svgPath("M8.5 3.2h7M6.9 5.7h10.2", stroke = true, strokeWidth = 1.55f)
            svgPath("M8,8.2 H16 A2.8,2.8 0 0,1 18.8,11 V18.4 A2.8,2.8 0 0,1 16,21.2 H8 A2.8,2.8 0 0,1 5.2,18.4 V11 A2.8,2.8 0 0,1 8,8.2 Z", stroke = true, strokeWidth = 1.85f)
            svgPath("M10.7 17.2v-5.1l4.4-1v5", stroke = true, strokeWidth = 1.6f)
            svgPath("M8.1,17.5 a1.35,1.35 0 1,0 2.7,0 a1.35,1.35 0 1,0 -2.7,0 Z", fill = true)
            svgPath("M12.5,16.4 a1.35,1.35 0 1,0 2.7,0 a1.35,1.35 0 1,0 -2.7,0 Z", fill = true)
        }
    }

    val Ptlib: ImageVector by lazy {
        icon("Ptlib") {
            svgPath("M8.7 2.4h6.6a.72.72 0 0 1 0 1.44H8.7a.72.72 0 0 1 0-1.44zM6.9 5h10.2a.72.72 0 0 1 0 1.44H6.9a.72.72 0 0 1 0-1.44z", fill = true)
            svgPath("M8 7.6h8a2.8 2.8 0 0 1 2.8 2.8v8.1a2.8 2.8 0 0 1-2.8 2.8H8a2.8 2.8 0 0 1-2.8-2.8v-8.1A2.8 2.8 0 0 1 8 7.6zm2.65 4.25v4.3a1.55 1.55 0 1 1-1.35-.75c.18 0 .35.03.5.08v-4.25c0-.42.3-.78.71-.87l4.35-.94c.54-.12 1.04.29 1.04.84v4.7a1.55 1.55 0 1 1-1.35-.75c.18 0 .35.03.5.08v-3.05l-4.4.96z", fill = true, evenOdd = true)
        }
    }

    val Chevd: ImageVector by lazy {
        icon("Chevd") {
            svgPath("m6.5 9.2 5.5 5.6 5.5-5.6", stroke = true, strokeWidth = 2.3f)
        }
    }

    val Chevr: ImageVector by lazy {
        icon("Chevr", autoMirror = true) {
            svgPath("m9.2 6.5 5.6 5.5-5.6 5.5", stroke = true, strokeWidth = 2.3f)
        }
    }

    val Chevl: ImageVector by lazy {
        icon("Chevl", autoMirror = true) {
            svgPath("m14.8 6.5-5.6 5.5 5.6 5.5", stroke = true, strokeWidth = 2.3f)
        }
    }

    val Xmark: ImageVector by lazy {
        icon("Xmark") {
            svgPath("m6.2 6.2 11.6 11.6M17.8 6.2 6.2 17.8", stroke = true, strokeWidth = 2.35f)
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            svgPath("m5.2 12.6 4.4 4.4 9.2-9.8", stroke = true, strokeWidth = 2.4f)
        }
    }

    val Plus: ImageVector by lazy {
        icon("Plus") {
            svgPath("M12 4.8v14.4M4.8 12h14.4", stroke = true, strokeWidth = 2.35f)
        }
    }

    val Ellipsis: ImageVector by lazy {
        icon("Ellipsis") {
            svgPath("M3.35,12 a1.85,1.85 0 1,0 3.7,0 a1.85,1.85 0 1,0 -3.7,0 Z", fill = true)
            svgPath("M10.15,12 a1.85,1.85 0 1,0 3.7,0 a1.85,1.85 0 1,0 -3.7,0 Z", fill = true)
            svgPath("M16.95,12 a1.85,1.85 0 1,0 3.7,0 a1.85,1.85 0 1,0 -3.7,0 Z", fill = true)
        }
    }

    val Next: ImageVector by lazy {
        icon("Next", autoMirror = true) {
            svgPath("M5 12h13.5M13.2 6.5 18.8 12l-5.6 5.5", stroke = true, strokeWidth = 2.1f)
        }
    }

    val Pin: ImageVector by lazy {
        icon("Pin") {
            group(rotate = 42f, pivotX = 12f, pivotY = 12f) {
                svgPath("M8.9 3.6h6.2l-.85 5.5 2.75 2.9v1.5H7v-1.5l2.75-2.9zM12 13.5v7.1", stroke = true, strokeWidth = 1.9f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        icon("Clock") {
            svgPath("M3.4,12 a8.6,8.6 0 1,0 17.2,0 a8.6,8.6 0 1,0 -17.2,0 Z", stroke = true, strokeWidth = 1.95f)
            svgPath("M12 6.8V12l3.8 2.2", stroke = true)
        }
    }

    val Mic: ImageVector by lazy {
        icon("Mic") {
            group(rotate = 38f, pivotX = 12f, pivotY = 12f) {
                svgPath("M8.6,6.8 a3.4,3.4 0 1,0 6.8,0 a3.4,3.4 0 1,0 -6.8,0 Z", stroke = true, strokeWidth = 1.9f)
                svgPath("M8.5 7.4h7", stroke = true, strokeWidth = 1.6f)
                svgPath("M9.6 10.1 10.6 18.2a1.4 1.4 0 0 0 2.8 0l1-8.1", stroke = true, strokeWidth = 1.85f)
                svgPath("M12 19.6v2.1", stroke = true, strokeWidth = 1.8f)
            }
        }
    }

    val Stack: ImageVector by lazy {
        icon("Stack") {
            svgPath("M8.5 3.3h7M6.9 5.8h10.2", stroke = true, strokeWidth = 1.55f)
            svgPath("M8,8.4 H16 A2.7,2.7 0 0,1 18.7,11.1 V18.3 A2.7,2.7 0 0,1 16,21 H8 A2.7,2.7 0 0,1 5.3,18.3 V11.1 A2.7,2.7 0 0,1 8,8.4 Z", stroke = true, strokeWidth = 1.85f)
        }
    }

    val Note: ImageVector by lazy {
        icon("Note") {
            svgPath("M8.6 5.4 18.7 3.3c.6-.13 1.1.32 1.1.94v11.1a3.2 3.2 0 1 1-1.9-2.92V7.45l-7.4 1.55v8.2a3.2 3.2 0 1 1-1.9-2.92V6.34c0-.46.32-.86.78-.94z", fill = true)
        }
    }

    val Note1: ImageVector by lazy {
        icon("Note1") {
            svgPath("M13 3.4c.3-.1.6 0 .85.18l5.15 1.85c.45.16.75.6.75 1.08v2.25c0 .44-.44.75-.86.6l-4.2-1.48v9.1a3.6 3.6 0 1 1-1.9-3.16V4.2c0-.4.24-.7.6-.8z", fill = true)
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            svgPath("M3.4,12 a8.6,8.6 0 1,0 17.2,0 a8.6,8.6 0 1,0 -17.2,0 Z", stroke = true, strokeWidth = 1.95f)
            svgPath("M12 7.3v8.4M8.5 12.3 12 15.8l3.5-3.5", stroke = true)
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            svgPath("M3.4 7a2.1 2.1 0 0 1 2.1-2.1h3.9l2 2.2h7.1A2.1 2.1 0 0 1 20.6 9.2v7.9a2.1 2.1 0 0 1-2.1 2.1h-13a2.1 2.1 0 0 1-2.1-2.1z", stroke = true, strokeWidth = 1.9f)
        }
    }

    val Grid9: ImageVector by lazy {
        icon("Grid9") {
            svgPath("M4.6,3.4 H6.8 A1.2,1.2 0 0,1 8,4.6 V6.8 A1.2,1.2 0 0,1 6.8,8 H4.6 A1.2,1.2 0 0,1 3.4,6.8 V4.6 A1.2,1.2 0 0,1 4.6,3.4 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M10.9,3.4 H13.1 A1.2,1.2 0 0,1 14.3,4.6 V6.8 A1.2,1.2 0 0,1 13.1,8 H10.9 A1.2,1.2 0 0,1 9.7,6.8 V4.6 A1.2,1.2 0 0,1 10.9,3.4 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M17.2,3.4 H19.4 A1.2,1.2 0 0,1 20.6,4.6 V6.8 A1.2,1.2 0 0,1 19.4,8 H17.2 A1.2,1.2 0 0,1 16,6.8 V4.6 A1.2,1.2 0 0,1 17.2,3.4 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M4.6,9.7 H6.8 A1.2,1.2 0 0,1 8,10.9 V13.1 A1.2,1.2 0 0,1 6.8,14.3 H4.6 A1.2,1.2 0 0,1 3.4,13.1 V10.9 A1.2,1.2 0 0,1 4.6,9.7 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M10.9,9.7 H13.1 A1.2,1.2 0 0,1 14.3,10.9 V13.1 A1.2,1.2 0 0,1 13.1,14.3 H10.9 A1.2,1.2 0 0,1 9.7,13.1 V10.9 A1.2,1.2 0 0,1 10.9,9.7 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M17.2,9.7 H19.4 A1.2,1.2 0 0,1 20.6,10.9 V13.1 A1.2,1.2 0 0,1 19.4,14.3 H17.2 A1.2,1.2 0 0,1 16,13.1 V10.9 A1.2,1.2 0 0,1 17.2,9.7 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M4.6,16 H6.8 A1.2,1.2 0 0,1 8,17.2 V19.4 A1.2,1.2 0 0,1 6.8,20.6 H4.6 A1.2,1.2 0 0,1 3.4,19.4 V17.2 A1.2,1.2 0 0,1 4.6,16 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M10.9,16 H13.1 A1.2,1.2 0 0,1 14.3,17.2 V19.4 A1.2,1.2 0 0,1 13.1,20.6 H10.9 A1.2,1.2 0 0,1 9.7,19.4 V17.2 A1.2,1.2 0 0,1 10.9,16 Z", stroke = true, strokeWidth = 1.75f)
            svgPath("M17.2,16 H19.4 A1.2,1.2 0 0,1 20.6,17.2 V19.4 A1.2,1.2 0 0,1 19.4,20.6 H17.2 A1.2,1.2 0 0,1 16,19.4 V17.2 A1.2,1.2 0 0,1 17.2,16 Z", stroke = true, strokeWidth = 1.75f)
        }
    }

    val Favtile: ImageVector by lazy {
        icon("Favtile") {
            svgPath("M7.2,2 H16.8 A5.2,5.2 0 0,1 22,7.2 V16.8 A5.2,5.2 0 0,1 16.8,22 H7.2 A5.2,5.2 0 0,1 2,16.8 V7.2 A5.2,5.2 0 0,1 7.2,2 Z M12 6.3l1.75 3.55 3.92.57-2.84 2.76.67 3.9L12 15.23l-3.5 1.85.67-3.9-2.84-2.76 3.92-.57z", fill = true, evenOdd = true)
        }
    }

    val Sidebar: ImageVector by lazy {
        icon("Sidebar") {
            svgPath("M6.2,4.5 H17.8 A3.4,3.4 0 0,1 21.2,7.9 V16.1 A3.4,3.4 0 0,1 17.8,19.5 H6.2 A3.4,3.4 0 0,1 2.8,16.1 V7.9 A3.4,3.4 0 0,1 6.2,4.5 Z", stroke = true)
            svgPath("M9.7 4.7v14.6", stroke = true)
            svgPath("M5.2 8.9h2.2M5.2 11.9h2.2M5.2 14.9h2.2", stroke = true, strokeWidth = 1.75f)
        }
    }

    val Tabbar: ImageVector by lazy {
        icon("Tabbar") {
            svgPath("M6.4,4.5 H17.6 A3.2,3.2 0 0,1 20.8,7.7 V16.3 A3.2,3.2 0 0,1 17.6,19.5 H6.4 A3.2,3.2 0 0,1 3.2,16.3 V7.7 A3.2,3.2 0 0,1 6.4,4.5 Z", stroke = true, strokeWidth = 1.85f)
            svgPath("M3.6 8.8h16.8", stroke = true, strokeWidth = 1.8f)
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            svgPath("M7.2 5.1c0-1.1 1.2-1.78 2.15-1.22l10.9 6.65c.92.56.92 1.9 0 2.46l-10.9 6.65C8.4 20.2 7.2 19.52 7.2 18.42z", fill = true)
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            svgPath("M7.4,4.5 H8.5 A1.8,1.8 0 0,1 10.3,6.3 V17.7 A1.8,1.8 0 0,1 8.5,19.5 H7.4 A1.8,1.8 0 0,1 5.6,17.7 V6.3 A1.8,1.8 0 0,1 7.4,4.5 Z", fill = true)
            svgPath("M15.5,4.5 H16.6 A1.8,1.8 0 0,1 18.4,6.3 V17.7 A1.8,1.8 0 0,1 16.6,19.5 H15.5 A1.8,1.8 0 0,1 13.7,17.7 V6.3 A1.8,1.8 0 0,1 15.5,4.5 Z", fill = true)
        }
    }

    val Back: ImageVector by lazy {
        icon("Back") {
            svgPath("M11.6 11.25 19.65 6.4c.75-.45 1.7.1 1.7.98v9.24c0 .88-.95 1.43-1.7.98L11.6 12.75a.87.87 0 0 1 0-1.5z", fill = true)
            svgPath("M2.9 11.25 10.95 6.4c.75-.45 1.7.1 1.7.98v9.24c0 .88-.95 1.43-1.7.98L2.9 12.75a.87.87 0 0 1 0-1.5z", fill = true)
        }
    }

    val Fwd: ImageVector by lazy {
        icon("Fwd") {
            svgPath("M12.4 11.25 4.35 6.4c-.75-.45-1.7.1-1.7.98v9.24c0 .88.95 1.43 1.7.98l8.05-4.85a.87.87 0 0 0 0-1.5z", fill = true)
            svgPath("M21.1 11.25 13.05 6.4c-.75-.45-1.7.1-1.7.98v9.24c0 .88.95 1.43 1.7.98l8.05-4.85a.87.87 0 0 0 0-1.5z", fill = true)
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            svgPath("M3 7h2.8c2.6 0 3.9 1.9 6 5s3.4 5 6 5H21M3 17h2.8c1.5 0 2.7-.6 3.7-1.9M14.3 8.8c1-1.2 2.1-1.8 3.5-1.8H21", stroke = true)
            svgPath("M18.4 4.4 21 7l-2.6 2.6M18.4 14.4 21 17l-2.6 2.6", stroke = true)
        }
    }

    val Repeat: ImageVector by lazy {
        icon("Repeat") {
            svgPath("M4.2 11.2V10a3.2 3.2 0 0 1 3.2-3.2h11.8M16.6 4.1 19.5 6.8l-2.9 2.7M19.8 12.8V14a3.2 3.2 0 0 1-3.2 3.2H4.8M7.4 19.9 4.5 17.2l2.9-2.7", stroke = true)
        }
    }

    val Repeat1: ImageVector by lazy {
        icon("Repeat1") {
            svgPath("M4.2 11.2V10a3.2 3.2 0 0 1 3.2-3.2h11.8M16.6 4.1 19.5 6.8l-2.9 2.7M19.8 12.8V14a3.2 3.2 0 0 1-3.2 3.2H4.8M7.4 19.9 4.5 17.2l2.9-2.7", stroke = true)
            svgPath("M10.9 10.6 12.4 9.5v5.1", stroke = true, strokeWidth = 1.95f)
        }
    }

    val Qbub: ImageVector by lazy {
        icon("Qbub") {
            svgPath("M6.2 3.6h11.6a3.4 3.4 0 0 1 3.4 3.4v6.6a3.4 3.4 0 0 1-3.4 3.4h-6.3l-4.2 3.6V17h-1.1a3.4 3.4 0 0 1-3.4-3.4V7a3.4 3.4 0 0 1 3.4-3.4z", stroke = true, strokeWidth = 1.95f)
            svgPath("M7.65,9.4 a1.55,1.55 0 1,0 3.1,0 a1.55,1.55 0 1,0 -3.1,0 Z", fill = true)
            svgPath("M10.5 9.5c0 1.6-.6 2.6-1.8 3.1", stroke = true, strokeWidth = 1.6f)
            svgPath("M13.25,9.4 a1.55,1.55 0 1,0 3.1,0 a1.55,1.55 0 1,0 -3.1,0 Z", fill = true)
            svgPath("M16.1 9.5c0 1.6-.6 2.6-1.8 3.1", stroke = true, strokeWidth = 1.6f)
        }
    }

    val Qbubfill: ImageVector by lazy {
        icon("Qbubfill") {
            svgPath("M6.2 3.5h11.6a3.5 3.5 0 0 1 3.5 3.5v6.6a3.5 3.5 0 0 1-3.5 3.5h-6.3l-4.3 3.7v-3.7h-1A3.5 3.5 0 0 1 2.7 13.6V7a3.5 3.5 0 0 1 3.5-3.5zm2.9 4.3a1.6 1.6 0 1 0 1.6 1.6c0 1.5-.55 2.55-1.75 3.15l.75 1.15c1.8-.85 2.6-2.45 2.6-4.3a1.6 1.6 0 0 0-3.2 0zm5.5 0a1.6 1.6 0 1 0 1.6 1.6c0 1.5-.55 2.55-1.75 3.15l.75 1.15c1.8-.85 2.6-2.45 2.6-4.3a1.6 1.6 0 0 0-3.2 0z", fill = true, evenOdd = true)
        }
    }

    val Quote: ImageVector by lazy {
        icon("Quote") {
            svgPath("M6.2 3.6h11.6a3.4 3.4 0 0 1 3.4 3.4v6.6a3.4 3.4 0 0 1-3.4 3.4h-6.3l-4.2 3.6V17h-1.1a3.4 3.4 0 0 1-3.4-3.4V7a3.4 3.4 0 0 1 3.4-3.4z", stroke = true, strokeWidth = 1.95f)
            svgPath("M7.65,9.4 a1.55,1.55 0 1,0 3.1,0 a1.55,1.55 0 1,0 -3.1,0 Z", fill = true)
            svgPath("M10.5 9.5c0 1.6-.6 2.6-1.8 3.1", stroke = true, strokeWidth = 1.6f)
            svgPath("M13.25,9.4 a1.55,1.55 0 1,0 3.1,0 a1.55,1.55 0 1,0 -3.1,0 Z", fill = true)
            svgPath("M16.1 9.5c0 1.6-.6 2.6-1.8 3.1", stroke = true, strokeWidth = 1.6f)
        }
    }

    val QueueList: ImageVector by lazy {
        icon("QueueList") {
            svgPath("M9.2 6.5h11M9.2 12h11M9.2 17.5h11", stroke = true, strokeWidth = 1.95f)
            svgPath("M3.4,6.5 a1.4,1.4 0 1,0 2.8,0 a1.4,1.4 0 1,0 -2.8,0 Z", fill = true)
            svgPath("M3.4,12 a1.4,1.4 0 1,0 2.8,0 a1.4,1.4 0 1,0 -2.8,0 Z", fill = true)
            svgPath("M3.4,17.5 a1.4,1.4 0 1,0 2.8,0 a1.4,1.4 0 1,0 -2.8,0 Z", fill = true)
        }
    }

    val Plnote: ImageVector by lazy {
        icon("Plnote") {
            svgPath("M3.2 6.6h11.2M3.2 11.7h7.6M3.2 16.8h5.4", stroke = true, strokeWidth = 1.7f)
            svgPath("M13.55,17.2 a2.45,2.45 0 1,0 4.9,0 a2.45,2.45 0 1,0 -4.9,0 Z", fill = true)
            svgPath("M18.45 17.2V6.6l3.4-.9", stroke = true, strokeWidth = 1.7f)
        }
    }

    val Pladd: ImageVector by lazy {
        icon("Pladd") {
            svgPath("M3.3 7h9.4M3.3 12h6.8M3.3 17h9.4", stroke = true, strokeWidth = 1.7f)
            svgPath("M17.5 8.5v7M14 12h7", stroke = true)
        }
    }

    val Playnext: ImageVector by lazy {
        icon("Playnext") {
            svgPath("M10.5 6.8H20.5M3.5 12H20.5M3.5 17.2H20.5", stroke = true, strokeWidth = 1.7f)
            svgPath("M3.5 4.2 8.4 7l-4.9 2.8z", fill = true)
        }
    }

    val Playlast: ImageVector by lazy {
        icon("Playlast") {
            svgPath("M3.5 6.8H20.5M3.5 12H20.5M10.5 17.2H20.5", stroke = true, strokeWidth = 1.7f)
            svgPath("M3.5 14.4 8.4 17.2l-4.9 2.8z", fill = true)
        }
    }

    val Star: ImageVector by lazy {
        icon("Star") {
            svgPath("m12 3.2 2.55 5.45 6 .82-4.38 4.2 1.07 6.03L12 16.8l-5.24 2.9 1.07-6.03-4.38-4.2 6-.82z", stroke = true, strokeWidth = 1.95f)
        }
    }

    val Starfill: ImageVector by lazy {
        icon("Starfill") {
            svgPath("m12 3.1 2.65 5.55 6.1.85-4.45 4.25 1.1 6.1L12 16.9l-5.4 2.95 1.1-6.1-4.45-4.25 6.1-.85z", fill = true, stroke = true, strokeWidth = 1.4f)
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            svgPath("M12 14.8V3.4M8.2 7.2 12 3.4l3.8 3.8M7.2 10.2H6.1A2.1 2.1 0 0 0 4 12.3v6.6A2.1 2.1 0 0 0 6.1 21h11.8a2.1 2.1 0 0 0 2.1-2.1v-6.6a2.1 2.1 0 0 0-2.1-2.1h-1.1", stroke = true, strokeWidth = 1.95f)
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            svgPath("M4.6 6.8h14.8M9.4 6.8V4.9a1.1 1.1 0 0 1 1.1-1.1h3a1.1 1.1 0 0 1 1.1 1.1v1.9M6.8 6.8l.9 12.4a1.6 1.6 0 0 0 1.6 1.5h5.4a1.6 1.6 0 0 0 1.6-1.5l.9-12.4", stroke = true, strokeWidth = 1.9f)
            svgPath("M10.1 10.4v6.6M13.9 10.4v6.6", stroke = true, strokeWidth = 1.7f)
        }
    }

    val Person: ImageVector by lazy {
        icon("Person") {
            svgPath("M7.9,8.2 a4.1,4.1 0 1,0 8.2,0 a4.1,4.1 0 1,0 -8.2,0 Z", fill = true)
            svgPath("M4.2 20.5c.7-3.9 3.9-5.8 7.8-5.8s7.1 1.9 7.8 5.8z", fill = true)
        }
    }

    val Person2: ImageVector by lazy {
        icon("Person2") {
            svgPath("M8.1,8 a3.9,3.9 0 1,0 7.8,0 a3.9,3.9 0 1,0 -7.8,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M4.5 20.4c.7-3.8 3.7-5.5 7.5-5.5s6.8 1.7 7.5 5.5", stroke = true, strokeWidth = 1.9f)
        }
    }

    val Spk: ImageVector by lazy {
        icon("Spk") {
            svgPath("M4.2 9.4h3.3l4.7-4v13.2l-4.7-4H4.2z", fill = true, stroke = true, strokeWidth = 1.4f)
        }
    }

    val Spkw: ImageVector by lazy {
        icon("Spkw") {
            svgPath("M3.2 9.5h3.1l4.5-3.9v12.8l-4.5-3.9H3.2z", fill = true, stroke = true, strokeWidth = 1.4f)
            svgPath("M14.2 9.4a4.2 4.2 0 0 1 0 5.2M16.7 7.1a7.4 7.4 0 0 1 0 9.8M19.2 4.9a10.6 10.6 0 0 1 0 14.2", stroke = true, strokeWidth = 1.85f)
        }
    }

    val Spkbt: ImageVector by lazy {
        icon("Spkbt") {
            svgPath("M2.6 9.3h3.2L10.2 5.6v12.8l-4.4-3.7H2.6z", fill = true, stroke = true, strokeWidth = 1.4f)
            svgPath("m13.3 8.8 6.1 6.4-3.1 3V5.8l3.1 3-6.1 6.4", stroke = true, strokeWidth = 1.75f)
        }
    }

    val Airaudio: ImageVector by lazy {
        icon("Airaudio") {
            svgPath("M4.6 17.8a9.2 9.2 0 1 1 14.8 0", stroke = true, strokeWidth = 1.9f)
            svgPath("M7.6 15a5.6 5.6 0 1 1 8.8 0", stroke = true, strokeWidth = 1.9f)
            svgPath("M10.3,10.8 a1.7,1.7 0 1,0 3.4,0 a1.7,1.7 0 1,0 -3.4,0 Z", fill = true)
            svgPath("M12 14.6 16.4 20.5H7.6z", fill = true, stroke = true, strokeWidth = 1.4f)
        }
    }

    val Airplay: ImageVector by lazy {
        icon("Airplay") {
            svgPath("M7 17H6a2.5 2.5 0 0 1-2.5-2.5v-7A2.5 2.5 0 0 1 6 5h12a2.5 2.5 0 0 1 2.5 2.5v7A2.5 2.5 0 0 1 18 17h-1", stroke = true, strokeWidth = 1.9f)
            svgPath("M12 14.4 17.2 20.6H6.8z", fill = true, stroke = true, strokeWidth = 1.4f)
        }
    }

    val Headphones: ImageVector by lazy {
        icon("Headphones") {
            svgPath("M4 15v-3a8 8 0 0 1 16 0v3", stroke = true, strokeWidth = 1.95f)
            svgPath("M5.3,14 H5.7 A1.8,1.8 0 0,1 7.5,15.8 V18.7 A1.8,1.8 0 0,1 5.7,20.5 H5.3 A1.8,1.8 0 0,1 3.5,18.7 V15.8 A1.8,1.8 0 0,1 5.3,14 Z", fill = true)
            svgPath("M18.3,14 H18.7 A1.8,1.8 0 0,1 20.5,15.8 V18.7 A1.8,1.8 0 0,1 18.7,20.5 H18.3 A1.8,1.8 0 0,1 16.5,18.7 V15.8 A1.8,1.8 0 0,1 18.3,14 Z", fill = true)
        }
    }

    val Infinity: ImageVector by lazy {
        icon("Infinity") {
            svgPath("M12 12c-1.8-2.6-3.4-4.2-5.3-4.2a4.2 4.2 0 0 0 0 8.4c1.9 0 3.5-1.6 5.3-4.2s3.4-4.2 5.3-4.2a4.2 4.2 0 0 1 0 8.4c-1.9 0-3.5-1.6-5.3-4.2z", stroke = true)
        }
    }

    val Xfade: ImageVector by lazy {
        icon("Xfade") {
            svgPath("M3.5 6.5c5.5 0 6 11 17 11M3.5 17.5c5.5 0 6-11 17-11", stroke = true, strokeWidth = 1.75f)
        }
    }

    val Upload: ImageVector by lazy {
        icon("Upload") {
            svgPath("M12 15.2V4.5M8.2 8.2 12 4.4l3.8 3.8M5 14v4a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4", stroke = true, strokeWidth = 1.95f)
        }
    }

    val Link: ImageVector by lazy {
        icon("Link") {
            svgPath("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1", stroke = true, strokeWidth = 1.95f)
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            svgPath("M3.2 7h6.2M14.6 7h6.2M3.2 12h11.2M19.6 12h1.2M3.2 17h2.2M10.6 17h10.2", stroke = true, strokeWidth = 1.9f)
            svgPath("M9.5,7 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M14.5,12 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M5.5,17 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 Z", stroke = true, strokeWidth = 1.9f)
        }
    }

    val Flame: ImageVector by lazy {
        icon("Flame") {
            svgPath("M12.6 2.6c.4 3-1.5 4.4-3 6.1C8 10.4 7 12 7 14.2a5 5 0 0 0 10 0c0-1.6-.7-3-1.6-4 0 1.2-.6 2-1.4 2 .6-3-.1-6.6-1.4-9.6z", fill = true)
        }
    }

    val Gear: ImageVector by lazy {
        icon("Gear") {
            svgPath("M10.25 2.4c.12-.45.54-.75 1-.75h1.5c.46 0 .88.3 1 .75l.48 1.8c.58.18 1.13.43 1.65.74l1.6-.95c.4-.23.92-.16 1.24.16l1.06 1.06c.32.32.39.84.16 1.24l-.95 1.6c.31.52.56 1.07.74 1.65l1.8.48c.45.12.75.54.75 1v1.5c0 .46-.3.88-.75 1l-1.8.48c-.18.58-.43 1.13-.74 1.65l.95 1.6c.23.4.16.92-.16 1.24l-1.06 1.06c-.32.32-.84.39-1.24.16l-1.6-.95c-.52.31-1.07.56-1.65.74l-.48 1.8c-.12.45-.54.75-1 .75h-1.5c-.46 0-.88-.3-1-.75l-.48-1.8a7.4 7.4 0 0 1-1.65-.74l-1.6.95c-.4.23-.92.16-1.24-.16l-1.06-1.06c-.32-.32-.39-.84-.16-1.24l.95-1.6a7.4 7.4 0 0 1-.74-1.65l-1.8-.48c-.45-.12-.75-.54-.75-1v-1.5c0-.46.3-.88.75-1l1.8-.48c.18-.58.43-1.13.74-1.65l-.95-1.6c-.23-.4-.16-.92.16-1.24l1.06-1.06c.32-.32.84-.39 1.24-.16l1.6.95c.52-.31 1.07-.56 1.65-.74zM12 8.75a3.25 3.25 0 1 0 0 6.5 3.25 3.25 0 0 0 0-6.5z", fill = true, evenOdd = true)
        }
    }

    val Globe: ImageVector by lazy {
        icon("Globe") {
            svgPath("M3,12 a9,9 0 1,0 18,0 a9,9 0 1,0 -18,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M7.8,12 a4.2,9 0 1,0 8.4,0 a4.2,9 0 1,0 -8.4,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M3 12h18M4.6 7.5h14.8M4.6 16.5h14.8", stroke = true, strokeWidth = 1.7f)
        }
    }

    val Access: ImageVector by lazy {
        icon("Access") {
            svgPath("M3,12 a9,9 0 1,0 18,0 a9,9 0 1,0 -18,0 Z", stroke = true, strokeWidth = 1.9f)
            svgPath("M10.5,7.6 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0 Z", fill = true)
            svgPath("M7.3 10.3c3 .9 6.4.9 9.4 0M12 11v3.2M12 14.2l-2.2 3.8M12 14.2l2.2 3.8", stroke = true, strokeWidth = 1.9f)
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun") {
            svgPath("M7.8,12 a4.2,4.2 0 1,0 8.4,0 a4.2,4.2 0 1,0 -8.4,0 Z", fill = true)
            svgPath("M12 2.5v2.4M12 19.1v2.4M2.5 12h2.4M19.1 12h2.4M5.3 5.3 7 7M17 17l1.7 1.7M5.3 18.7 7 17M17 7l1.7-1.7", stroke = true)
        }
    }

    val Sunfill: ImageVector by lazy {
        icon("Sunfill") {
            svgPath("M7.2,12 a4.8,4.8 0 1,0 9.6,0 a4.8,4.8 0 1,0 -9.6,0 Z", fill = true)
            svgPath("M12 2.8v2.3M12 18.9v2.3M2.8 12h2.3M18.9 12h2.3M5.5 5.5l1.6 1.6M16.9 16.9l1.6 1.6M5.5 18.5l1.6-1.6M16.9 7.1l1.6-1.6", stroke = true, strokeWidth = 2.2f)
        }
    }

    val Contrast: ImageVector by lazy {
        icon("Contrast") {
            svgPath("M2.6,12 a9.4,9.4 0 1,0 18.8,0 a9.4,9.4 0 1,0 -18.8,0 Z M12 5.4a6.6 6.6 0 0 1 0 13.2z", fill = true, evenOdd = true)
        }
    }

    val Circlehalf: ImageVector by lazy {
        icon("Circlehalf") {
            svgPath("M3.2,12 a8.8,8.8 0 1,0 17.6,0 a8.8,8.8 0 1,0 -17.6,0 Z", stroke = true)
            svgPath("M12 3.2a8.8 8.8 0 0 1 0 17.6z", fill = true)
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            svgPath("M3.2,12 a8.8,8.8 0 1,0 17.6,0 a8.8,8.8 0 1,0 -17.6,0 Z", stroke = true)
            svgPath("M12 11v5.2", stroke = true, strokeWidth = 2.2f)
            svgPath("M10.8,7.8 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z", fill = true)
        }
    }

    val Infoc: ImageVector by lazy {
        icon("Infoc") {
            svgPath("M3.2,12 a8.8,8.8 0 1,0 17.6,0 a8.8,8.8 0 1,0 -17.6,0 Z", stroke = true, strokeWidth = 1.95f)
            svgPath("M12 11v5.2", stroke = true, strokeWidth = 2.2f)
            svgPath("M10.8,7.8 a1.2,1.2 0 1,0 2.4,0 a1.2,1.2 0 1,0 -2.4,0 Z", fill = true)
        }
    }

    val Sort: ImageVector by lazy {
        icon("Sort") {
            svgPath("M4.5 7h15M7 12h10M9.5 17h5", stroke = true)
        }
    }

    val Glclear: ImageVector by lazy {
        icon("Glclear") {
            svgPath("M6.8,7.6 H11.4 A3.2,3.2 0 0,1 14.6,10.8 V15.4 A3.2,3.2 0 0,1 11.4,18.6 H6.8 A3.2,3.2 0 0,1 3.6,15.4 V10.8 A3.2,3.2 0 0,1 6.8,7.6 Z", stroke = true, strokeWidth = 1.85f)
            svgPath("M12.6,4.4 H17.2 A3.2,3.2 0 0,1 20.4,7.6 V12.2 A3.2,3.2 0 0,1 17.2,15.4 H12.6 A3.2,3.2 0 0,1 9.4,12.2 V7.6 A3.2,3.2 0 0,1 12.6,4.4 Z", stroke = true, strokeWidth = 1.85f)
        }
    }

    val Glfill: ImageVector by lazy {
        icon("Glfill") {
            svgPath("M6.8,7.6 H11.4 A3.2,3.2 0 0,1 14.6,10.8 V15.4 A3.2,3.2 0 0,1 11.4,18.6 H6.8 A3.2,3.2 0 0,1 3.6,15.4 V10.8 A3.2,3.2 0 0,1 6.8,7.6 Z", fill = true)
            svgPath("M12.6,4.4 H17.2 A3.2,3.2 0 0,1 20.4,7.6 V12.2 A3.2,3.2 0 0,1 17.2,15.4 H12.6 A3.2,3.2 0 0,1 9.4,12.2 V7.6 A3.2,3.2 0 0,1 12.6,4.4 Z", fill = true, fillAlpha = 0.75f)
        }
    }

    val Thumbd: ImageVector by lazy {
        icon("Thumbd") {
            svgPath("M7.5 3.8H5a1.3 1.3 0 0 0-1.3 1.3v7.2A1.3 1.3 0 0 0 5 13.6h2.5zM7.5 13.6l3.3 6.6c1.7.2 2.6-1 2.3-2.6l-.5-3h5.1a2 2 0 0 0 2-2.4l-1.2-5.7a2.6 2.6 0 0 0-2.5-2.1H7.5", stroke = true, strokeWidth = 1.85f)
        }
    }

    val Xcirc: ImageVector by lazy {
        icon("Xcirc") {
            svgPath("M3.2,12 a8.8,8.8 0 1,0 17.6,0 a8.8,8.8 0 1,0 -17.6,0 Z", stroke = true, strokeWidth = 1.85f)
            svgPath("m8.8 8.8 6.4 6.4M15.2 8.8l-6.4 6.4", stroke = true, strokeWidth = 1.85f)
        }
    }

    val Xcircfill: ImageVector by lazy {
        icon("Xcircfill") {
            svgPath("M12 2.4a9.6 9.6 0 1 0 0 19.2 9.6 9.6 0 0 0 0-19.2zm-2.65 5.65a.9.9 0 0 0-1.3 1.3L10.7 12l-2.65 2.65a.9.9 0 1 0 1.3 1.3L12 13.3l2.65 2.65a.9.9 0 1 0 1.3-1.3L13.3 12l2.65-2.65a.9.9 0 0 0-1.3-1.3L12 10.7z", fill = true, evenOdd = true)
        }
    }

    val Checklist: ImageVector by lazy {
        icon("Checklist") {
            svgPath("M3.55,6.6 a1.25,1.25 0 1,0 2.5,0 a1.25,1.25 0 1,0 -2.5,0 Z", fill = true)
            svgPath("M3.55,12 a1.25,1.25 0 1,0 2.5,0 a1.25,1.25 0 1,0 -2.5,0 Z", fill = true)
            svgPath("M3.55,17.4 a1.25,1.25 0 1,0 2.5,0 a1.25,1.25 0 1,0 -2.5,0 Z", fill = true)
            svgPath("M8.8 6.6h10.8M8.8 12h10.8M8.8 17.4h10.8", stroke = true)
        }
    }

    val Albsq: ImageVector by lazy {
        icon("Albsq") {
            svgPath("M7.6,3.8 H16.4 A3.8,3.8 0 0,1 20.2,7.6 V16.4 A3.8,3.8 0 0,1 16.4,20.2 H7.6 A3.8,3.8 0 0,1 3.8,16.4 V7.6 A3.8,3.8 0 0,1 7.6,3.8 Z", stroke = true, strokeWidth = 1.85f)
            svgPath("M10.8 15.4V8.8l4.2-1v6.6", stroke = true, strokeWidth = 1.75f)
            svgPath("M8.2,15.6 a1.4,1.4 0 1,0 2.8,0 a1.4,1.4 0 1,0 -2.8,0 Z", fill = true)
            svgPath("M12.4,14.6 a1.4,1.4 0 1,0 2.8,0 a1.4,1.4 0 1,0 -2.8,0 Z", fill = true)
        }
    }

    val PlaybackDevice: ImageVector by lazy {
        icon("PlaybackDevice") {
            // 3 concentric open arcs centered at (12, 12.2) surrounding the bottom rounded triangle
            svgPath("M9.2 14.9 A 3.9,3.9 0 1 1 14.8,14.9", stroke = true, strokeWidth = 1.65f)
            svgPath("M7.0 16.9 A 6.8,6.8 0 1 1 17.0,16.9", stroke = true, strokeWidth = 1.65f)
            svgPath("M4.8 18.8 A 9.7,9.7 0 1 1 19.2,18.8", stroke = true, strokeWidth = 1.65f)
            // Softly rounded upward-pointing solid triangle
            svgPath(
                "M11.15 14.25 Q12 13.05 12.85 14.25 L16.95 19.4 Q17.6 20.25 16.55 20.25 L7.45 20.25 Q6.4 20.25 7.05 19.4 Z",
                fill = true,
            )
        }
    }

    val TransportPlay: ImageVector by lazy {
        icon("TransportPlay") {
            svgPath(
                "M6.0 5.65 Q6.0 3.7 7.68 4.68 L19.15 11.02 Q20.82 12.0 19.15 12.98 L7.68 19.32 Q6.0 20.3 6.0 18.35 Z",
                fill = true,
            )
        }
    }

    val TransportPause: ImageVector by lazy {
        icon("TransportPause") {
            svgPath(
                "M7.0 4.2 H8.2 A1.6,1.6 0 0 1 9.8,5.8 V18.2 A1.6,1.6 0 0 1 8.2,19.8 H7.0 A1.6,1.6 0 0 1 5.4,18.2 V5.8 A1.6,1.6 0 0 1 7.0,4.2 Z",
                fill = true,
            )
            svgPath(
                "M15.8 4.2 H17.0 A1.6,1.6 0 0 1 18.6,5.8 V18.2 A1.6,1.6 0 0 1 17.0,19.8 H15.8 A1.6,1.6 0 0 1 14.2,18.2 V5.8 A1.6,1.6 0 0 1 15.8,4.2 Z",
                fill = true,
            )
        }
    }

    val TransportBack: ImageVector by lazy {
        icon("TransportBack") {
            svgPath(
                "M10.8 7.05 Q10.8 5.65 9.6 6.38 L2.25 11.05 Q1.05 12.0 2.25 12.95 L9.6 17.62 Q10.8 18.35 10.8 16.95 Z",
                fill = true,
            )
            svgPath(
                "M21.0 7.05 Q21.0 5.65 19.8 6.38 L12.45 11.05 Q11.25 12.0 12.45 12.95 L19.8 17.62 Q21.0 18.35 21.0 16.95 Z",
                fill = true,
            )
        }
    }

    val TransportForward: ImageVector by lazy {
        icon("TransportForward") {
            svgPath(
                "M3.0 7.05 Q3.0 5.65 4.2 6.38 L11.55 11.05 Q12.75 12.0 11.55 12.95 L4.2 17.62 Q3.0 18.35 3.0 16.95 Z",
                fill = true,
            )
            svgPath(
                "M13.2 7.05 Q13.2 5.65 14.4 6.38 L21.75 11.05 Q22.95 12.0 21.75 12.95 L14.4 17.62 Q13.2 18.35 13.2 16.95 Z",
                fill = true,
            )
        }
    }

    val all: Map<String, ImageVector> by lazy {
        linkedMapOf(
            "i-search" to Search,
            "i-house" to House,
            "i-pthome" to Pthome,
            "i-grid" to Grid,
            "i-ptgrid" to Ptgrid,
            "i-radio" to Radio,
            "i-ptradio" to Ptradio,
            "i-library" to Library,
            "i-ptlib" to Ptlib,
            "i-chevd" to Chevd,
            "i-chevr" to Chevr,
            "i-chevl" to Chevl,
            "i-xmark" to Xmark,
            "i-check" to Check,
            "i-plus" to Plus,
            "i-ellipsis" to Ellipsis,
            "i-next" to Next,
            "i-pin" to Pin,
            "i-clock" to Clock,
            "i-mic" to Mic,
            "i-stack" to Stack,
            "i-note" to Note,
            "i-note1" to Note1,
            "i-download" to Download,
            "i-folder" to Folder,
            "i-grid9" to Grid9,
            "i-favtile" to Favtile,
            "i-sidebar" to Sidebar,
            "i-tabbar" to Tabbar,
            "i-play" to Play,
            "i-pause" to Pause,
            "i-back" to Back,
            "i-fwd" to Fwd,
            "i-shuffle" to Shuffle,
            "i-repeat" to Repeat,
            "i-repeat1" to Repeat1,
            "i-qbub" to Qbub,
            "i-qbubfill" to Qbubfill,
            "i-quote" to Quote,
            "i-list" to QueueList,
            "i-plnote" to Plnote,
            "i-pladd" to Pladd,
            "i-playnext" to Playnext,
            "i-playlast" to Playlast,
            "i-star" to Star,
            "i-starfill" to Starfill,
            "i-share" to Share,
            "i-trash" to Trash,
            "i-person" to Person,
            "i-person2" to Person2,
            "i-spk" to Spk,
            "i-spkw" to Spkw,
            "i-spkbt" to Spkbt,
            "i-airaudio" to Airaudio,
            "i-airplay" to Airplay,
            "i-headphones" to Headphones,
            "i-infinity" to Infinity,
            "i-xfade" to Xfade,
            "i-upload" to Upload,
            "i-link" to Link,
            "i-sliders" to Sliders,
            "i-flame" to Flame,
            "i-gear" to Gear,
            "i-globe" to Globe,
            "i-access" to Access,
            "i-sun" to Sun,
            "i-sunfill" to Sunfill,
            "i-contrast" to Contrast,
            "i-circlehalf" to Circlehalf,
            "i-info" to Info,
            "i-infoc" to Infoc,
            "i-sort" to Sort,
            "i-glclear" to Glclear,
            "i-glfill" to Glfill,
            "i-thumbd" to Thumbd,
            "i-xcirc" to Xcirc,
            "i-xcircfill" to Xcircfill,
            "i-checklist" to Checklist,
            "i-albsq" to Albsq,
            "i-playback-device" to PlaybackDevice,
            "i-transport-play" to TransportPlay,
            "i-transport-pause" to TransportPause,
            "i-transport-back" to TransportBack,
            "i-transport-fwd" to TransportForward,
        )
    }
}

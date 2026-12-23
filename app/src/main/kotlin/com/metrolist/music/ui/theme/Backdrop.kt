/**
 * Vegas: the background of the whole app, tinted with the colours of the current cover, and the
 * see-through panels that sit on it.
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.scale
import com.materialkolor.hct.Hct
import kotlin.math.abs
import kotlin.math.min

/** Hue and chroma of up to three clearly different colours of a cover, most important first. */
data class BackdropHues(val colors: List<Pair<Double, Double>>) {
    init {
        require(colors.isNotEmpty())
    }

    companion object {
        fun of(color: Color): BackdropHues = Hct.fromInt(color.toArgb()).let { BackdropHues(listOf(it.hue to it.chroma)) }
    }
}

/** [base] everywhere, the rest as soft glows. */
data class BackdropColors(val base: Color, val top: Color, val middle: Color, val bottom: Color) {
    companion object {
        val Black = BackdropColors(Color.Black, Color.Black, Color.Black, Color.Black)

        fun from(hues: BackdropHues, dark: Boolean): BackdropColors {
            val first = hues.colors.first()
            fun shifted(degrees: Double) = (first.first + degrees + 360) % 360 to first.second
            val second = hues.colors.getOrNull(1) ?: shifted(-40.0)
            val third = hues.colors.getOrNull(2) ?: shifted(30.0)
            return if (dark) {
                BackdropColors(
                    base = tone(first, 16.0, 9.0),
                    top = tone(first, 44.0, 31.0),
                    middle = tone(second, 34.0, 24.0),
                    bottom = tone(third, 40.0, 32.0),
                )
            } else {
                BackdropColors(
                    base = tone(first, 6.0, 97.0),
                    top = tone(first, 26.0, 88.0),
                    middle = tone(second, 18.0, 92.0),
                    bottom = tone(third, 24.0, 89.0),
                )
            }
        }

        private fun tone(color: Pair<Double, Double>, maxChroma: Double, tone: Double) =
            Color(Hct.from(color.first, min(color.second, maxChroma), tone).toInt())
    }
}

private const val HUE_GROUPS = 24
private const val GREY_CHROMA = 8.0

/** The three most present colours with clearly different hues; greys stay grey. Null without pixels. */
internal fun backdropHuesFromPixels(pixels: IntArray): BackdropHues? {
    if (pixels.isEmpty()) return null
    // One group per 15 degrees of hue, plus a last one for greys.
    val weights = DoubleArray(HUE_GROUPS + 1)
    val hues = DoubleArray(HUE_GROUPS + 1)
    val chromas = DoubleArray(HUE_GROUPS + 1)
    pixels.toList().groupingBy { it }.eachCount().forEach { (argb, count) ->
        val color = Hct.fromInt(argb)
        val group = if (color.chroma < GREY_CHROMA) HUE_GROUPS else (color.hue / 360 * HUE_GROUPS).toInt().coerceIn(0, HUE_GROUPS - 1)
        // A vivid spot tells more about a cover than a large grey or black area.
        val weight = count * (4 + min(color.chroma, 48.0))
        weights[group] += weight
        hues[group] += color.hue * weight
        chromas[group] += color.chroma * weight
    }
    val total = weights.sum()
    val picked = mutableListOf<Pair<Double, Double>>()
    weights.indices.filter { weights[it] > total * 0.03 }.sortedByDescending { weights[it] }.forEach { group ->
        val color = hues[group] / weights[group] to chromas[group] / weights[group]
        val isNew = group != HUE_GROUPS && picked.all { hueDistance(it.first, color.first) > 25 || it.second < GREY_CHROMA }
        if (picked.isEmpty() || (picked.size < 3 && isNew)) picked += color
    }
    return BackdropHues(picked)
}

private fun hueDistance(a: Double, b: Double) = abs(a - b).let { min(it, 360 - it) }

fun Bitmap.extractBackdropHues(): BackdropHues? {
    val small = scale(64, 64)
    val pixels = IntArray(64 * 64)
    small.getPixels(pixels, 0, 64, 0, 0, 64, 64)
    return backdropHuesFromPixels(pixels)
}

/** Colours being shown right now. They are read while drawing, so a change of song does not recompose. */
@Stable
class BackdropState internal constructor(
    private val base: State<Color>,
    private val top: State<Color>,
    private val middle: State<Color>,
    private val bottom: State<Color>,
    val dark: Boolean,
    val pureBlack: Boolean,
    val hues: BackdropHues,
) {
    internal val colors get() = BackdropColors(base.value, top.value, middle.value, bottom.value)

    /** See-through panel over the background (navigation bar, mini player, player tabs). */
    val panel: Color
        get() =
            when {
                pureBlack -> Color.White.copy(alpha = 0.08f)
                dark -> Color.Black.copy(alpha = 0.36f)
                else -> Color.White.copy(alpha = 0.55f)
            }

    /** Tile or secondary button over the background. */
    val tile: Color get() = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
}

/** Outside the main activity there is no song to take colours from: plain dark default. */
val LocalBackdrop =
    staticCompositionLocalOf {
        val hues = BackdropHues.of(DefaultThemeColor)
        val colors = BackdropColors.from(hues, dark = true)
        BackdropState(
            base = mutableStateOf(colors.base),
            top = mutableStateOf(colors.top),
            middle = mutableStateOf(colors.middle),
            bottom = mutableStateOf(colors.bottom),
            dark = true,
            pureBlack = false,
            hues = hues,
        )
    }

@Composable
fun rememberBackdropState(hues: BackdropHues, dark: Boolean, pureBlack: Boolean): BackdropState {
    val target = remember(hues, dark, pureBlack) { if (pureBlack) BackdropColors.Black else BackdropColors.from(hues, dark) }
    val spec = tween<Color>(900)
    val base = animateColorAsState(target.base, spec, label = "backdropBase")
    val top = animateColorAsState(target.top, spec, label = "backdropTop")
    val middle = animateColorAsState(target.middle, spec, label = "backdropMiddle")
    val bottom = animateColorAsState(target.bottom, spec, label = "backdropBottom")
    return remember(base, top, middle, bottom, dark, pureBlack, hues) { BackdropState(base, top, middle, bottom, dark, pureBlack, hues) }
}

/**
 * Paints the part of the app background that falls behind this element. It is opaque, so bars hide
 * what scrolls under them, yet they have no visible edge because the picture is aligned with the window.
 */
fun Modifier.backdrop(): Modifier = composed { backdrop(LocalBackdrop.current) }

/** With [wholePicture] the element shows the entire background in small, for previews. */
fun Modifier.backdrop(state: BackdropState, wholePicture: Boolean = false): Modifier = this then BackdropElement(state, wholePicture)

private data class BackdropElement(val state: BackdropState, val wholePicture: Boolean) : ModifierNodeElement<BackdropNode>() {
    override fun create() = BackdropNode(state, wholePicture)

    override fun update(node: BackdropNode) {
        node.state = state
        node.wholePicture = wholePicture
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "backdrop"
    }
}

private class BackdropNode(var state: BackdropState, var wholePicture: Boolean) :
    Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {
    private var offset = Offset.Zero
    private var window = Size.Zero

    // Shaders are only rebuilt when something they depend on changes.
    private var brushesKey: Triple<BackdropColors, Offset, Size>? = null
    private var brushes: List<Brush> = emptyList()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val root = coordinates.findRootCoordinates()
        val newOffset = root.localPositionOf(coordinates, Offset.Zero)
        val newWindow = root.size.toSize()
        if (newOffset != offset || newWindow != window) {
            offset = newOffset
            window = newWindow
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val colors = state.colors
        drawRect(colors.base)
        if (!state.pureBlack) {
            val area = if (wholePicture || window == Size.Zero) size else window
            val origin = if (wholePicture) Offset.Zero else offset
            val key = Triple(colors, origin, area)
            if (key != brushesKey) {
                brushesKey = key
                brushes =
                    listOf(
                        glow(colors.middle, area, origin, 0.35f, 0.3f, 0.5f),
                        glow(colors.bottom, area, origin, 0.02f, 1f, 0.6f),
                        glow(colors.top, area, origin, 0.85f, 0f, 0.62f),
                    )
            }
            brushes.forEach { drawRect(it) }
        }
        drawContent()
    }

    private fun glow(color: Color, area: Size, origin: Offset, x: Float, y: Float, radius: Float) =
        Brush.radialGradient(
            colors = listOf(color, color.copy(alpha = 0f)),
            center = Offset(area.width * x, area.height * y) - origin,
            radius = (area.maxDimension * radius).coerceAtLeast(1f),
        )
}

/**
 * Vegas desktop: the window's background, tinted with the colours of the current artwork, and the
 * see-through panels that sit on it.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import kotlin.math.abs
import kotlin.math.min

/** Dark versions of the artwork's main colours: [base] everywhere, the rest as soft glows. */
data class BackdropColors(val base: Color, val top: Color, val middle: Color, val bottom: Color) {
    companion object {
        val Black = BackdropColors(Color.Black, Color.Black, Color.Black, Color.Black)
        val Default = fromHues(listOf(Hct.fromInt(DefaultThemeColor.toArgb()).let { it.hue to it.chroma }))

        /** Hue and chroma pairs, most important first; missing ones are derived from the first. */
        internal fun fromHues(colors: List<Pair<Double, Double>>): BackdropColors {
            val (hue, chroma) = colors.first()
            fun shifted(degrees: Double) = (hue + degrees + 360) % 360 to chroma
            val second = colors.getOrNull(1) ?: shifted(-40.0)
            val third = colors.getOrNull(2) ?: shifted(30.0)
            return BackdropColors(
                base = tone(hue to chroma, 16.0, 9.0),
                top = tone(hue to chroma, 44.0, 31.0),
                middle = tone(second, 34.0, 24.0),
                bottom = tone(third, 40.0, 32.0),
            )
        }

        private fun tone(color: Pair<Double, Double>, maxChroma: Double, tone: Double) =
            Color(Hct.from(color.first, min(color.second, maxChroma), tone).toInt())
    }
}

/** The three most present colours with clearly different hues; greys stay grey. */
internal fun backdropFromPixels(pixels: IntArray): BackdropColors {
    val ranked = QuantizerCelebi.quantize(pixels, 24).entries
        .map { (argb, count) -> Hct.fromInt(argb) to count }
        // A vivid spot tells more about a cover than a large grey or black area.
        .sortedByDescending { (hct, count) -> count * (4 + min(hct.chroma, 48.0)) }
        .map { it.first.hue to it.first.chroma }
    if (ranked.isEmpty()) return BackdropColors.Default
    val picked = mutableListOf(ranked.first())
    ranked.drop(1).forEach { c ->
        if (picked.size < 3 && c.second > 8 && picked.all { hueDistance(it.first, c.first) > 25 }) picked += c
    }
    return BackdropColors.fromHues(picked)
}

private fun hueDistance(a: Double, b: Double) = abs(a - b).let { min(it, 360 - it) }

/** See-through panel over the backdrop (side panel, player bar, search field). */
val ColorScheme.panel: Color
    get() = if (background == Color.Black) surfaceContainerLow else Color.Black.copy(alpha = 0.36f)

/** Selected or current row over the backdrop. */
val ColorScheme.highlight: Color get() = onSurface.copy(alpha = 0.12f)

@Composable
fun Backdrop(colors: BackdropColors, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val spec = tween<Color>(900)
    val base by animateColorAsState(colors.base, spec)
    val top by animateColorAsState(colors.top, spec)
    val middle by animateColorAsState(colors.middle, spec)
    val bottom by animateColorAsState(colors.bottom, spec)
    Box(
        modifier.drawBehind {
            fun glow(color: Color, x: Float, y: Float, radius: Float) {
                val center = Offset(size.width * x, size.height * y)
                drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, size.maxDimension * radius))
            }
            drawRect(base)
            glow(middle, 0.35f, 0.3f, 0.5f)
            glow(bottom, 0.02f, 1f, 0.6f)
            glow(top, 0.85f, 0f, 0.62f)
        },
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { content() }
    }
}

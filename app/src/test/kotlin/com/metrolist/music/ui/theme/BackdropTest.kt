package com.metrolist.music.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BackdropTest {
    private fun pixels(vararg parts: Pair<Color, Int>) = parts.flatMap { (color, count) -> List(count) { color.toArgb() } }.toIntArray()

    @Test
    fun `takes the clearly different colours of a cover, most present first`() {
        val hues = backdropHuesFromPixels(pixels(Color.Red to 600, Color.Blue to 300, Color.Green to 100))!!.colors.map { it.first }
        assertEquals(3, hues.size)
        assertEquals(BackdropHues.of(Color.Red).colors.first().first, hues.first(), 5.0)
    }

    @Test
    fun `a vivid spot wins over a large grey area`() {
        val first = backdropHuesFromPixels(pixels(Color(0xFF808080) to 700, Color(0xFFFF6000) to 300))!!.colors.first()
        assertTrue(first.second > 30)
    }

    @Test
    fun `grey covers stay grey`() {
        val colors = BackdropColors.from(backdropHuesFromPixels(pixels(Color(0xFF777777) to 100))!!, dark = true)
        listOf(colors.base, colors.top, colors.middle, colors.bottom).forEach {
            assertTrue(abs(it.red - it.blue) < 0.03f && abs(it.red - it.green) < 0.03f)
        }
    }

    @Test
    fun `no pixels, no colours`() = assertNull(backdropHuesFromPixels(IntArray(0)))

    @Test
    fun `dark stays dark and light stays light for any colour, so text can be read`() {
        listOf(Color.Yellow, Color.White, Color.Black, Color.Red, Color.Blue, Color.Cyan).forEach { color ->
            val dark = BackdropColors.from(BackdropHues.of(color), dark = true)
            val light = BackdropColors.from(BackdropHues.of(color), dark = false)
            // 4.5:1 is the usual minimum contrast for text.
            listOf(dark.base, dark.top, dark.middle, dark.bottom).forEach { assertTrue(1.05f / (it.luminance() + 0.05f) > 4.5f) }
            listOf(light.base, light.top, light.middle, light.bottom).forEach { assertTrue((it.luminance() + 0.05f) / 0.05f > 4.5f) }
        }
    }
}

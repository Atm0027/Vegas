/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.metrolist.music.R

/** Portada de la lista «Vegas Wrapped AAAA», dibujada con el logo de Vegas. */
object WrappedCover {
    private const val SIZE = 1024

    fun render(context: Context, year: Int, dark: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val size = SIZE.toFloat()

        val (top, bottom) = if (dark) 0xFF120F1F.toInt() to 0xFF3A2A7A.toInt() else 0xFFF3EEFF.toInt() to 0xFFC9B6FF.toInt()
        canvas.drawRect(
            0f, 0f, size, size,
            Paint().apply { shader = LinearGradient(0f, 0f, size, size, top, bottom, Shader.TileMode.CLAMP) },
        )

        ContextCompat.getDrawable(context, R.drawable.ic_vegas_foreground)?.let { logo ->
            val logoSize = (SIZE * 0.55f).toInt()
            val left = (SIZE - logoSize) / 2
            val topPx = (SIZE * 0.06f).toInt()
            logo.setBounds(left, topPx, left + logoSize, topPx + logoSize)
            logo.draw(canvas)
        }

        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.bbh_bartle_regular) }.getOrNull()
        val textColor = if (dark) 0xFFFFFFFF.toInt() else 0xFF1A1033.toInt()
        val accent = if (dark) 0xFFB39DFF.toInt() else 0xFF5B2FD6.toInt()
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            color = textColor
            textAlign = Paint.Align.CENTER
            textSize = SIZE * 0.13f
        }
        canvas.drawText("VEGAS", size / 2, size * 0.70f, title)
        canvas.drawText("WRAPPED", size / 2, size * 0.83f, title)
        val yearPaint = Paint(title).apply {
            color = accent
            textSize = SIZE * 0.09f
        }
        canvas.drawText(year.toString(), size / 2, size * 0.94f, yearPaint)
        return bitmap
    }
}

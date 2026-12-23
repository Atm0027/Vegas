/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import com.metrolist.music.R
import com.metrolist.music.db.MusicDatabase
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/** Portada de la lista «Vegas Wrapped AAAA», dibujada con el logo de Vegas. */
object WrappedCover {
    private const val SIZE = 1024

    /** Sube cuando cambia el logo: las portadas guardadas con otra terminación se vuelven a dibujar. */
    private const val DESIGN = "-v2.png"

    fun save(context: Context, playlistId: String, year: Int, dark: Boolean): String {
        val file = File(context.filesDir, "wrapped").apply { mkdirs() }.resolve(playlistId + DESIGN)
        FileOutputStream(file).use { render(context, year, dark).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.toURI().toString()
    }

    /** Las listas de Wrapped ya creadas llevan la portada dibujada con un logo anterior. */
    suspend fun refreshSaved(context: Context, database: MusicDatabase) {
        database.playlistsWithSavedCover(WrappedPeriod.playlistName(null)).forEach { playlist ->
            val year = WrappedPeriod.yearOf(playlist.name) ?: return@forEach
            val old = playlist.thumbnailUrl?.toUri()?.path?.let(::File) ?: return@forEach
            if (!isOwnCover(old.name, playlist.id)) return@forEach
            val url = save(context, playlist.id, year, dark = isDark(old))
            database.withTransaction { update(playlist.copy(thumbnailUrl = url)) }
            old.delete()
        }
    }

    /** Solo las que dibujó Vegas con un diseño anterior; una portada elegida a mano no se toca. */
    internal fun isOwnCover(fileName: String, playlistId: String) = fileName == "$playlistId.png"

    private fun isDark(cover: File): Boolean =
        BitmapFactory.decodeFile(cover.path)?.let { ColorUtils.calculateLuminance(it.getPixel(it.width / 50, it.height / 50)) < 0.5 } ?: true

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
            // El lienzo del icono lleva margen: el dibujo ocupa algo más de la mitad.
            val logoSize = (SIZE * 0.92f).toInt()
            val left = (SIZE - logoSize) / 2
            val topPx = (SIZE * 0.31f).toInt() - logoSize / 2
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
            // La palabra larga marca el tamaño de las dos, para que ninguna se corte en los bordes.
            textSize = min(textSize, textSize * SIZE * 0.88f / measureText("WRAPPED"))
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

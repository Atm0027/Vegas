/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month

/**
 * Qué año resume el Wrapped: el año en curso, salvo en enero, que aún muestra el anterior.
 * La tarjeta de Inicio aparece en diciembre y enero; desde Estadísticas se abre siempre.
 */
object WrappedPeriod {
    fun yearFor(date: LocalDate): Int =
        if (date.month == Month.JANUARY) date.year - 1 else date.year

    fun isCardSeason(date: LocalDate): Boolean =
        date.month == Month.DECEMBER || date.month == Month.JANUARY

    fun from(year: Int): LocalDateTime = LocalDateTime.of(year, 1, 1, 0, 0, 0)

    fun to(year: Int): LocalDateTime = LocalDateTime.of(year, 12, 31, 23, 59, 59)

    private const val PLAYLIST_NAME = "Vegas Wrapped "

    fun playlistName(year: Int?): String = PLAYLIST_NAME + (year ?: "")

    fun yearOf(playlistName: String): Int? = playlistName.removePrefix(PLAYLIST_NAME).toIntOrNull()?.takeIf { playlistName(it) == playlistName }

    val currentYear: Int get() = yearFor(LocalDate.now())
}

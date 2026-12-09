/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import kotlin.math.roundToInt

/** Una canción escuchada en el periodo, con su año de lanzamiento (si se conoce) y el tiempo escuchado. */
data class YearPlay(val songId: String, val year: Int?, val playTimeMs: Long)

/**
 * «Tu edad musical»: el año medio de lo que escuchas, ponderado por tiempo escuchado, convertido en una edad
 * (como si tuvieras 18 años cuando salió esa música). Basado en MetrolistGroup/Metrolist@922a2d8e3.
 */
data class ListeningAge(
    val age: Int,
    val averageYear: Int,
    /** Década con más tiempo escuchado, p. ej. 2010. */
    val decade: Int,
    /** La canción más escuchada de esa década (para la música de la pantalla). */
    val decadeSong: String?,
) {
    companion object {
        const val MIN_YEAR = 1920
        const val MIN_SONGS = 3

        fun validYear(year: Int?, wrappedYear: Int): Int? = year?.takeIf { it in MIN_YEAR..wrappedYear }

        fun from(plays: List<YearPlay>, wrappedYear: Int): ListeningAge? {
            val valid = plays.mapNotNull { play ->
                val year = validYear(play.year, wrappedYear) ?: return@mapNotNull null
                if (play.playTimeMs <= 0) null else play.copy(year = year)
            }
            if (valid.size < MIN_SONGS) return null
            val totalWeight = valid.sumOf { it.playTimeMs.toDouble() }
            if (totalWeight <= 0.0) return null
            val averageYear = (valid.sumOf { it.year!! * it.playTimeMs.toDouble() } / totalWeight)
                .roundToInt()
                .coerceIn(MIN_YEAR, wrappedYear)
            val byDecade = valid.groupBy { it.year!! / 10 * 10 }
            val decade = byDecade.maxWith(
                compareBy<Map.Entry<Int, List<YearPlay>>> { (_, p) -> p.sumOf { it.playTimeMs } }.thenBy { it.key }
            ).key
            val decadeSong = byDecade.getValue(decade).maxByOrNull { it.playTimeMs }?.songId
            return ListeningAge(
                age = (wrappedYear - averageYear + 18).coerceIn(13, 99),
                averageYear = averageYear,
                decade = decade,
                decadeSong = decadeSong,
            )
        }
    }
}

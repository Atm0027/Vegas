/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import java.time.LocalDate
import java.time.LocalDateTime

/** Franjas del día para «Tu reloj». */
enum class DayPart(val hours: IntRange) {
    MADRUGADA(0..5),
    MANANA(6..11),
    TARDE(12..19),
    NOCHE(20..23);

    companion object {
        fun of(hour: Int): DayPart = entries.first { hour in it.hours }
    }
}

/** Una escucha: qué canción, cuándo y cuántos milisegundos. */
data class WrappedPlay(val songId: String, val time: LocalDateTime, val playTimeMs: Long)

data class WrappedInsights(
    val topDay: LocalDate? = null,
    val topDayMinutes: Long = 0,
    /** Minutos por franja, en el orden de [DayPart]. */
    val minutesByDayPart: Map<DayPart, Long> = emptyMap(),
    val topDayPart: DayPart? = null,
    /** Minutos por hora del día, índice 0..23. */
    val minutesByHour: List<Long> = List(24) { 0L },
    /** Hora punta, 0..23. */
    val topHour: Int? = null,
    /** Minutos por mes, índice 0 = enero. */
    val minutesByMonth: List<Long> = List(12) { 0L },
    /** Mes top, 1..12. */
    val topMonth: Int? = null,
    val longestStreakDays: Int = 0,
    val activeDays: Int = 0,
    /** Canción más escuchada en el día top, la franja top, el mes top y la racha más larga (para la música de cada pantalla). */
    val topDaySong: String? = null,
    val topDayPartSong: String? = null,
    val topHourSong: String? = null,
    val topMonthSong: String? = null,
    val streakSong: String? = null,
) {
    companion object {
        /** La canción con más tiempo escuchado entre [plays]. */
        private fun topSong(plays: List<WrappedPlay>): String? =
            plays.groupBy { it.songId }.maxByOrNull { (_, p) -> p.sumOf { it.playTimeMs } }?.key

        /**
         * Horas que se dibujan en «Tu hora punta»: empieza tras el hueco más largo sin escuchas, para que
         * la música pasada la medianoche quede seguida, con al menos una hora vacía a cada lado y 9 horas
         * como mínimo. Si se escuchó a todas horas, las 24.
         */
        fun listeningWindow(minutesByHour: List<Long>): List<Int> {
            require(minutesByHour.size == 24)
            var gapStart = 0
            var gap = 0
            for (start in 0 until 24) {
                if (minutesByHour[start] > 0 || minutesByHour[(start + 23) % 24] == 0L) continue
                var length = 0
                while (length < 24 && minutesByHour[(start + length) % 24] == 0L) length++
                if (length > gap) {
                    gapStart = start
                    gap = length
                }
            }
            if (gap >= 24) return (0 until 24).toList()
            if (gap < 2) return (0 until 24).map { (gapStart + gap + it) % 24 }
            val margin = ((9 - (24 - gap) + 1) / 2).coerceIn(1, gap / 2)
            val first = gapStart + gap - margin
            return (0 until 24 - gap + margin * 2).map { (first + it) % 24 }
        }

        fun from(plays: List<WrappedPlay>): WrappedInsights {
            if (plays.isEmpty()) return WrappedInsights()

            val msByDay = plays.groupBy({ it.time.toLocalDate() }, { it.playTimeMs })
                .mapValues { it.value.sum() }
            val topDayEntry = msByDay.maxWith(compareBy<Map.Entry<LocalDate, Long>> { it.value }.thenBy { it.key })

            val msByPart = plays.groupBy({ DayPart.of(it.time.hour) }, { it.playTimeMs })
                .mapValues { it.value.sum() }
            val byPart = DayPart.entries.associateWith { (msByPart[it] ?: 0L) / 60_000 }
            val topPart = msByPart.maxByOrNull { it.value }?.key

            val msByHour = LongArray(24)
            plays.forEach { msByHour[it.time.hour] += it.playTimeMs }
            val topHour = msByHour.indices.maxBy { msByHour[it] }

            val msByMonth = LongArray(12)
            plays.forEach { msByMonth[it.time.monthValue - 1] += it.playTimeMs }
            val topMonthIndex = msByMonth.indices.maxBy { msByMonth[it] }

            val days = msByDay.keys.sorted()
            var longest = 1
            var current = 1
            var longestEnd = days.first()
            for (i in 1 until days.size) {
                current = if (days[i - 1].plusDays(1) == days[i]) current + 1 else 1
                if (current > longest) {
                    longest = current
                    longestEnd = days[i]
                }
            }
            val streakDays = (0 until longest).map { longestEnd.minusDays(it.toLong()) }.toSet()

            return WrappedInsights(
                topDay = topDayEntry.key,
                topDayMinutes = topDayEntry.value / 60_000,
                minutesByDayPart = byPart,
                topDayPart = topPart,
                minutesByHour = msByHour.map { it / 60_000 },
                topHour = topHour,
                minutesByMonth = msByMonth.map { it / 60_000 },
                topMonth = topMonthIndex + 1,
                longestStreakDays = longest,
                activeDays = days.size,
                topDaySong = topSong(plays.filter { it.time.toLocalDate() == topDayEntry.key }),
                topDayPartSong = topSong(plays.filter { DayPart.of(it.time.hour) == topPart }),
                topHourSong = topSong(plays.filter { it.time.hour == topHour }),
                topMonthSong = topSong(plays.filter { it.time.monthValue == topMonthIndex + 1 }),
                streakSong = topSong(plays.filter { it.time.toLocalDate() in streakDays }),
            )
        }
    }
}

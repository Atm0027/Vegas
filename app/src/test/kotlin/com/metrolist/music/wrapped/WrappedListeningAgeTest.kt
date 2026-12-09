package com.metrolist.music.wrapped

import com.metrolist.music.ui.screens.wrapped.ListeningAge
import com.metrolist.music.ui.screens.wrapped.WrappedInsights
import com.metrolist.music.ui.screens.wrapped.WrappedPlay
import com.metrolist.music.ui.screens.wrapped.YearPlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class WrappedListeningAgeTest {
    private fun min(m: Long) = m * 60_000

    @Test
    fun weightsYearsByListeningTime() {
        val age = ListeningAge.from(
            listOf(
                YearPlay("a", 2000, min(30)),
                YearPlay("b", 2010, min(10)),
                YearPlay("c", 2020, min(60)),
            ),
            wrappedYear = 2026,
        )!!
        // (2000*30 + 2010*10 + 2020*60) / 100 = 2013
        assertEquals(2013, age.averageYear)
        assertEquals(2026 - 2013 + 18, age.age)
        assertEquals(2020, age.decade)
        assertEquals("c", age.decadeSong)
    }

    @Test
    fun ignoresUnknownAndImpossibleYears() {
        val age = ListeningAge.from(
            listOf(
                YearPlay("a", 1990, min(10)),
                YearPlay("b", 1991, min(10)),
                YearPlay("c", 1992, min(10)),
                YearPlay("d", null, min(500)),
                YearPlay("e", 0, min(500)),
                YearPlay("f", 2030, min(500)),
            ),
            wrappedYear = 2026,
        )!!
        assertEquals(1991, age.averageYear)
        assertEquals(1990, age.decade)
    }

    @Test
    fun needsAtLeastThreeSongsWithYear() {
        assertNull(ListeningAge.from(listOf(YearPlay("a", 2000, min(5)), YearPlay("b", 2001, min(5))), 2026))
        assertNull(ListeningAge.from(emptyList(), 2026))
    }

    @Test
    fun ageIsClamped() {
        val young = ListeningAge.from(List(3) { YearPlay("$it", 2026, min(5)) }, 2026)!!
        assertEquals(18, young.age)
        val old = ListeningAge.from(List(3) { YearPlay("$it", 1920, min(5)) }, 2026)!!
        assertEquals(99, old.age)
    }
}

class WrappedPeakHourTest {
    private fun hours(vararg pairs: Pair<Int, Long>): List<Long> =
        LongArray(24).also { a -> pairs.forEach { (h, m) -> a[h] = m } }.toList()

    @Test
    fun peakHourAndItsSong() {
        val insights = WrappedInsights.from(
            listOf(
                WrappedPlay("noche", LocalDateTime.of(2026, 3, 1, 23, 10), min(40)),
                WrappedPlay("tarde", LocalDateTime.of(2026, 3, 2, 17, 0), min(10)),
                WrappedPlay("noche2", LocalDateTime.of(2026, 3, 3, 23, 50), min(5)),
            )
        )
        assertEquals(23, insights.topHour)
        assertEquals(45L, insights.minutesByHour[23])
        assertEquals("noche", insights.topHourSong)
    }

    @Test
    fun windowKeepsLateNightTogether() {
        // Música de 21 a 1: la ventana cruza la medianoche, con margen y al menos 9 horas.
        val window = WrappedInsights.listeningWindow(hours(21 to 5L, 22 to 10L, 23 to 20L, 0 to 8L, 1 to 2L))
        assertEquals(9, window.size)
        assertEquals(listOf(19, 20, 21, 22, 23, 0, 1, 2, 3), window)
    }

    @Test
    fun windowShowsAllHoursWhenAlwaysListening() {
        assertEquals((0 until 24).toList(), WrappedInsights.listeningWindow(List(24) { 1L }))
        assertEquals(24, WrappedInsights.listeningWindow(List(24) { 0L }).size)
    }

    @Test
    fun windowHasAQuietHourEachSide() {
        val window = WrappedInsights.listeningWindow(hours(*(8..20).map { it to 3L }.toTypedArray()))
        assertEquals(7, window.first())
        assertEquals(21, window.last())
    }

    private fun min(m: Long) = m * 60_000
}

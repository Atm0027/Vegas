package com.metrolist.music.wrapped

import com.metrolist.music.ui.screens.wrapped.DayPart
import com.metrolist.music.ui.screens.wrapped.WrappedInsights
import com.metrolist.music.ui.screens.wrapped.WrappedPeriod
import com.metrolist.music.ui.screens.wrapped.WrappedPlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WrappedInsightsTest {
    private fun play(y: Int, m: Int, d: Int, h: Int, minutes: Long, song: String = "s") =
        WrappedPlay(song, LocalDateTime.of(y, m, d, h, 0), minutes * 60_000)

    @Test
    fun emptyHistoryGivesEmptyInsights() {
        val insights = WrappedInsights.from(emptyList())
        assertNull(insights.topDay)
        assertEquals(0, insights.longestStreakDays)
        assertEquals(0, insights.activeDays)
    }

    @Test
    fun computesTopDayPartMonthAndStreak() {
        val plays = listOf(
            play(2026, 10, 1, 23, 10),
            play(2026, 10, 2, 22, 30),
            play(2026, 10, 2, 9, 5),
            play(2026, 10, 3, 1, 4),
            play(2026, 11, 20, 15, 20),
            play(2026, 11, 21, 21, 3),
        )
        val insights = WrappedInsights.from(plays)
        assertEquals(LocalDate.of(2026, 10, 2), insights.topDay)
        assertEquals(35, insights.topDayMinutes)
        assertEquals(DayPart.NOCHE, insights.topDayPart)
        assertEquals(43L, insights.minutesByDayPart[DayPart.NOCHE])
        assertEquals(4L, insights.minutesByDayPart[DayPart.MADRUGADA])
        assertEquals(10, insights.topMonth)
        assertEquals(49L, insights.minutesByMonth[9])
        assertEquals(3, insights.longestStreakDays)
        assertEquals(5, insights.activeDays)
    }

    @Test
    fun picksTheSongOfEachMoment() {
        val plays = listOf(
            play(2026, 10, 1, 23, 10, "noche"),
            play(2026, 10, 2, 22, 30, "dia"),
            play(2026, 10, 2, 9, 5, "manana"),
            play(2026, 10, 3, 1, 4, "madrugada"),
            play(2026, 11, 20, 15, 20, "noviembre"),
        )
        val insights = WrappedInsights.from(plays)
        assertEquals("dia", insights.topDaySong)
        assertEquals("dia", insights.topDayPartSong)
        assertEquals("dia", insights.topMonthSong)
        assertEquals("dia", insights.streakSong)
    }

    @Test
    fun dayPartBoundaries() {
        assertEquals(DayPart.MADRUGADA, DayPart.of(0))
        assertEquals(DayPart.MANANA, DayPart.of(6))
        assertEquals(DayPart.TARDE, DayPart.of(12))
        assertEquals(DayPart.NOCHE, DayPart.of(20))
        assertEquals(DayPart.NOCHE, DayPart.of(23))
    }

    @Test
    fun januaryStillShowsPreviousYear() {
        assertEquals(2026, WrappedPeriod.yearFor(LocalDate.of(2027, 1, 15)))
        assertEquals(2026, WrappedPeriod.yearFor(LocalDate.of(2026, 12, 3)))
        assertEquals(2027, WrappedPeriod.yearFor(LocalDate.of(2027, 2, 1)))
        assertTrue(WrappedPeriod.isCardSeason(LocalDate.of(2026, 12, 1)))
        assertTrue(WrappedPeriod.isCardSeason(LocalDate.of(2027, 1, 31)))
        assertFalse(WrappedPeriod.isCardSeason(LocalDate.of(2027, 2, 1)))
    }
}

class WrappedCrossfadeTest {
    @Test
    fun crossfadeStartsOnOldSongAndEndsOnNewOne() {
        val (outStart, inStart) = com.metrolist.music.ui.screens.wrapped.WrappedAudioService.crossfadeVolumes(0f, 1f, 1f)
        assertEquals(1f, outStart, 0.001f)
        assertEquals(0f, inStart, 0.001f)
        val (outEnd, inEnd) = com.metrolist.music.ui.screens.wrapped.WrappedAudioService.crossfadeVolumes(1f, 1f, 1f)
        assertEquals(0f, outEnd, 0.001f)
        assertEquals(1f, inEnd, 0.001f)
    }

    @Test
    fun crossfadeKeepsPowerConstantHalfway() {
        val (out, `in`) = com.metrolist.music.ui.screens.wrapped.WrappedAudioService.crossfadeVolumes(0.5f, 1f, 1f)
        assertEquals(1f, out * out + `in` * `in`, 0.001f)
    }
}

class WrappedStartPositionTest {
    private fun start(ms: Long) = com.metrolist.music.ui.screens.wrapped.WrappedAudioService.startPositionFor(ms)

    @Test
    fun startsAroundAThirdOfTheSong() {
        assertEquals(70_000L, start(200_000L))
    }

    @Test
    fun neverTooCloseToTheEndNorTooEarly() {
        assertEquals(30_000L, start(80_000L))
        assertEquals(15_000L, start(60_000L))
        assertEquals(30_000L, start(-1L))
    }

    @Test
    fun readsTheYearBackFromThePlaylistName() {
        assertEquals(2026, WrappedPeriod.yearOf(WrappedPeriod.playlistName(2026)))
        assertNull(WrappedPeriod.yearOf("Vegas Wrapped de Ana"))
        assertNull(WrappedPeriod.yearOf("2026"))
    }
}

package dev.alextorres.vegas.desktop.lyrics

import dev.alextorres.vegas.desktop.playback.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class LyricsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val track = Track("abc_-1", "Canción", "Artista", null, null, 200_000)

    @Test
    fun readsTimesWithTwoThreeOrNoDecimals() {
        val lyrics = Lyrics.parse("[00:01.50]uno\n[00:02.250]dos\n[01:03]tres")!!
        assertEquals(listOf(1_500L, 2_250L, 63_000L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("uno", "dos", "tres"), lyrics.lines.map { it.text })
    }

    @Test
    fun repeatedLinesAreSpreadInOrderAndInfoTagsAreDropped() {
        val lyrics = Lyrics.parse("[ar:Artista]\n[length: 03:20]\n[00:10.00][00:30.00]estribillo\n[00:20.00]estrofa")!!
        assertEquals(listOf("estribillo", "estrofa", "estribillo"), lyrics.lines.map { it.text })
    }

    @Test
    fun findsTheLineBeingSung() {
        val lyrics = Lyrics.parse("[00:10.00]uno\n[00:20.00]dos")!!
        assertEquals(-1, lyrics.lineAt(9_999))
        assertEquals(0, lyrics.lineAt(10_000))
        assertEquals(1, lyrics.lineAt(500_000))
    }

    @Test
    fun plainTextHasNoCurrentLine() {
        val lyrics = Lyrics.parse("\nuno\n\ndos\n")!!
        assertFalse(lyrics.synced)
        assertEquals(listOf("uno", "", "dos"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.lineAt(10_000))
    }

    @Test
    fun emptyLyricsAreNoLyrics() {
        assertNull(Lyrics.parse("  \n"))
        assertNull(Lyrics.parse("[00:01.00]\n[00:05.00] "))
    }

    @Test
    fun fallsBackToTheNextSourceAndKeepsTheResult() = runBlocking {
        val dir = tmp.root.toPath().resolve("lyrics")
        var calls = 0
        val repository = LyricsRepository(dir, listOf({ _, _ -> throw IOException("sin red") }, { _, _ -> calls++; "hola" }))
        assertEquals("hola", repository.find(track, 200)?.lines?.single()?.text)
        assertEquals("hola", repository.find(track, 200)?.lines?.single()?.text)
        assertEquals(1, calls)
        // And still there offline, with another repository.
        assertEquals("hola", LyricsRepository(dir, emptyList()).find(track, 200)?.lines?.single()?.text)
    }

    @Test
    fun missesAreAskedAgain() = runBlocking {
        var answer: String? = null
        val repository = LyricsRepository(tmp.root.toPath(), listOf({ _, _ -> answer }))
        assertNull(repository.find(track, 200))
        answer = "[00:01.00]ya"
        assertTrue(repository.find(track, 200)!!.synced)
    }
}

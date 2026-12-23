package com.metrolist.music.ui.player

import com.metrolist.music.db.entities.LyricsEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentLyricLineTest {
    private val lines = syncedLines("[00:10.00]Uno\n[00:20.00]Dos\n[00:30.00] \n[00:40.00]Tres")

    @Test
    fun `follows the position`() {
        assertEquals("Uno", lineAt(lines, 12_000))
        assertEquals("Dos", lineAt(lines, 25_000))
        assertEquals("Tres", lineAt(lines, 90_000))
    }

    @Test
    fun `shows nothing before the first line`() = assertNull(lineAt(lines, 3_000))

    @Test
    fun `lyrics without times or not found are ignored`() {
        assertTrue(syncedLines("Uno\nDos").isEmpty())
        assertTrue(syncedLines(LyricsEntity.LYRICS_NOT_FOUND).isEmpty())
        assertTrue(syncedLines(null).isEmpty())
        assertNull(lineAt(emptyList(), 1_000))
    }
}

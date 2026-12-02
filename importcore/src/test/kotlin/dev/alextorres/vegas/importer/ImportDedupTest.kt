package dev.alextorres.vegas.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDedupTest {
    @Test
    fun `another upload of the same song is a duplicate`() {
        assertTrue(ImportDedup.same(SongRef("a", "Bohemian Rhapsody", "Queen", 355), SongRef("b", "Bohemian Rhapsody (Remastered 2011)", "Queen", 357)))
        assertTrue(ImportDedup.same(SongRef("a", "Despacito", "Luis Fonsi", null), SongRef("b", "Despacito", "Luis Fonsi", 228)))
    }

    @Test
    fun `the music video of the same song is a duplicate`() {
        assertTrue(ImportDedup.same(SongRef("a", "Bad Guy", "Billie Eilish", 194), SongRef("b", "Billie Eilish - bad guy (Official Music Video)", "BillieEilishVEVO", 234)))
        assertTrue(ImportDedup.same(SongRef("a", "Tusa", "KAROL G", 200), SongRef("b", "Tusa", "Karol G - Topic", 201)))
        assertFalse(ImportDedup.same(SongRef("a", "Bad Guy", "Billie Eilish", 194), SongRef("b", "Billie Eilish - bad guy (Live)", "BillieEilishVEVO", 230)))
    }

    @Test
    fun `different version, artist or length is a different song`() {
        assertFalse(ImportDedup.same(SongRef("a", "Hotel California", "Eagles", 391), SongRef("b", "Hotel California (Live)", "Eagles", 391)))
        assertFalse(ImportDedup.same(SongRef("a", "Hurt", "Nine Inch Nails", 373), SongRef("b", "Hurt", "Johnny Cash", 218)))
        assertFalse(ImportDedup.same(SongRef("a", "Intro", "Artist", 60), SongRef("b", "Intro", "Artist", 200)))
    }

    @Test
    fun `only new songs are kept, in order, also against each other`() {
        val existing = listOf(SongRef("x", "Song A", "Band", 200))
        val incoming = listOf(
            SongRef("y", "Song A", "Band", 201), // already in the list as another upload
            SongRef("z", "Song B", "Band", 180),
            SongRef("w", "Song B", "Band", 181), // repeated inside the import
            SongRef("v", "Song C", "Band", 150),
        )
        assertEquals(listOf("z", "v"), ImportDedup.onlyNew(incoming, existing) { it }.map { it.id })
    }
}

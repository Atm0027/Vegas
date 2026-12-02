package dev.alextorres.vegas.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SourcesTest {
    private fun file(name: String, text: String) = ImportFile(name) { text.byteInputStream() }

    @Test
    fun `csv reader handles quotes, doubled quotes, newlines and BOM`() {
        val rows = Csv.parse("﻿a,b,c\r\n\"x, y\",\"he said \"\"hi\"\"\",\"line1\nline2\"\n\n1,2,3")
        assertEquals(listOf("a", "b", "c"), rows[0])
        assertEquals(listOf("x, y", "he said \"hi\"", "line1\nline2"), rows[1])
        assertEquals(listOf("1", "2", "3"), rows[2])
        assertEquals(3, rows.size)
    }

    @Test
    fun `csv reader detects semicolon and tab separators`() {
        assertEquals(listOf("Título", "Artista"), Csv.parse("Título;Artista\nA;B")[0])
        assertEquals(listOf("A", "B"), Csv.parse("Title\tArtist\nA\tB")[1])
    }

    @Test
    fun `exportify csv becomes a spotify playlist named after the file`() {
        val csv = """
            "Track URI","Track Name","Artist URI(s)","Artist Name(s)","Album Name","Track Duration (ms)","ISRC","Added At"
            "spotify:track:1","Bohemian Rhapsody - Remastered 2011","spotify:artist:q","Queen","A Night at the Opera","354320","GBUM71029604","2021-03-04T10:00:00Z"
            "spotify:track:2","Under Pressure","spotify:artist:q,spotify:artist:d","Queen,David Bowie","Hot Space","248440","GBUM71029605","2021-03-05T10:00:00Z"
        """.trimIndent()
        val bundle = ImportReader.read(listOf(file("Road_trip.csv", csv)))
        assertEquals("Spotify", bundle.platform)
        val c = bundle.collections.single()
        assertEquals("Road trip", c.name)
        assertEquals(CollectionKind.PLAYLIST, c.kind)
        assertEquals(2, c.tracks.size)
        val t = c.tracks[1]
        assertEquals("Under Pressure", t.title)
        assertEquals(listOf("Queen", "David Bowie"), t.artists)
        assertEquals(248440L, t.durationMs)
        assertEquals("GBUM71029605", t.isrc)
        assertEquals("spotify:track:2", t.sourceId)
        assertEquals(1614938400000L, t.addedAtMs)
    }

    @Test
    fun `liked songs csv becomes the liked collection`() {
        val csv = "Track Name,Artist Name(s)\nSong,Artist"
        val c = ImportReader.read(listOf(file("Liked_Songs.csv", csv))).collections.single()
        assertEquals(CollectionKind.LIKED, c.kind)
    }

    @Test
    fun `generic spanish csv with m-ss durations and a playlist column`() {
        val csv = "Lista;Título;Artista;Álbum;Duración\nFiesta;Despacito;Luis Fonsi; Vida;3:48\nRelax;Clair de lune;Debussy;;5:02"
        val bundle = ImportReader.read(listOf(file("export.csv", csv)))
        assertEquals("CSV", bundle.platform)
        assertEquals(listOf("Fiesta", "Relax"), bundle.collections.map { it.name })
        val t = bundle.collections[0].tracks.single()
        assertEquals("Despacito", t.title)
        assertEquals(228_000L, t.durationMs)
        assertNull(bundle.collections[1].tracks.single().album)
    }

    @Test
    fun `spotify data export json and zip`() {
        val playlists = """
            {"playlists":[{"name":"Gym","lastModifiedDate":"2024-01-02","items":[
              {"track":{"trackName":"Eye of the Tiger","artistName":"Survivor","albumName":"Eye of the Tiger","trackUri":"spotify:track:a"},"episode":null,"localTrack":null,"addedDate":"2024-01-01"},
              {"track":null,"episode":{"episodeName":"Podcast"},"localTrack":null,"addedDate":"2024-01-01"}
            ]}]}
        """.trimIndent()
        val library = """{"tracks":[{"artist":"Survivor","album":"Eye of the Tiger","track":"Eye of the Tiger","uri":"spotify:track:a"}],"albums":[]}"""
        val zipBytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("Spotify Account Data/Playlist1.json")); z.write(playlists.toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("Spotify Account Data/YourLibrary.json")); z.write(library.toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("Spotify Account Data/StreamingHistory0.json")); z.write("[]".toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        val bundle = ImportReader.read(listOf(ImportFile("my_spotify_data.zip") { zipBytes.inputStream() }))
        assertEquals("Spotify", bundle.platform)
        assertEquals(listOf(CollectionKind.LIKED, CollectionKind.PLAYLIST), bundle.collections.map { it.kind })
        assertEquals(1, bundle.collections[1].tracks.size)
        assertEquals("Survivor", bundle.collections[0].tracks.single().mainArtist)
    }

    @Test
    fun `unknown files give a clear error`() {
        val e = runCatching { ImportReader.read(listOf(file("notes.txt", "hello world"))) }.exceptionOrNull()
        assertTrue(e is ImportFormatException)
    }

    @Test
    fun `durations parse in every common form`() {
        assertEquals(205_000L, CsvSource.parseDuration("3:25"))
        assertEquals(3_723_000L, CsvSource.parseDuration("1:02:03"))
        assertEquals(205_000L, CsvSource.parseDuration("205"))
        assertEquals(205_000L, CsvSource.parseDuration("205000"))
    }
}

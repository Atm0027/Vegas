package dev.alextorres.vegas.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures are invented, shaped like what the web player loads. */
class SpotifyWebParserTest {
    private val liked = """
        {"data":{"me":{"library":{"tracks":{"__typename":"UserLibraryTrackPage","totalCount":2,"items":[
          {"addedAt":{"isoString":"2024-05-01T10:00:00Z"},"track":{"_uri":"spotify:track:1","data":{"__typename":"Track","name":"Song One","uri":"spotify:track:1",
            "artists":{"items":[{"uri":"spotify:artist:a","profile":{"name":"Artist A"}},{"profile":{"name":"Artist B"}}]},
            "albumOfTrack":{"name":"Album X","uri":"spotify:album:x"},"duration":{"totalMilliseconds":201000}}}},
          {"addedAt":{"isoString":"2024-04-01T10:00:00Z"},"track":{"data":{"__typename":"Track","name":"Song Two","uri":"spotify:track:2",
            "artists":{"items":[{"profile":{"name":"Artist C"}}]},"albumOfTrack":{"name":"Album Y"},"trackDuration":{"totalMilliseconds":180500}}}}
        ]}}}}}
    """.trimIndent()

    @Test
    fun `operation name comes from the body or the query`() {
        assertEquals("fetchPlaylist", SpotifyWebParser.operation("https://api-partner.spotify.com/pathfinder/v2/query", """{"variables":{"uri":"spotify:playlist:abc"},"operationName":"fetchPlaylist"}"""))
        assertEquals("libraryV3", SpotifyWebParser.operation("https://api-partner.spotify.com/pathfinder/v1/query?operationName=libraryV3&variables=%7B%7D", null))
        assertTrue(SpotifyWebParser.isPlaylistTracks("fetchPlaylistContents"))
        assertFalse(SpotifyWebParser.isPlaylistTracks("fetchPlaylistRecommendations"))
    }

    @Test
    fun `liked songs are read with artists, album, duration and date`() {
        val chunk = SpotifyWebParser.parse("fetchLibraryTracks", liked)
        assertEquals(2, chunk.totalCount)
        val t = chunk.tracks[0]
        assertEquals("Song One", t.title)
        assertEquals(listOf("Artist A", "Artist B"), t.artists)
        assertEquals("Album X", t.album)
        assertEquals(201_000L, t.durationMs)
        assertEquals("spotify:track:1", t.sourceId)
        assertEquals(1714557600000L, t.addedAtMs)
        assertEquals(180_500L, chunk.tracks[1].durationMs)
    }

    @Test
    fun `library lists playlists once`() {
        val text = """
            {"data":{"me":{"libraryV3":{"totalCount":3,"items":[
              {"item":{"data":{"__typename":"Playlist","uri":"spotify:playlist:p1","name":"Gym","ownerV2":{"data":{"name":"Alex"}},"content":{"totalCount":42}}}},
              {"item":{"data":{"__typename":"Playlist","uri":"spotify:playlist:p2","name":"Chill"}}},
              {"item":{"data":{"__typename":"Playlist","uri":"spotify:playlist:p1","name":"Gym"}}}
            ]}}}}
        """.trimIndent()
        val chunk = SpotifyWebParser.parse("libraryV3", text)
        assertEquals(listOf("p1", "p2"), chunk.playlists.map { it.id })
        assertEquals("Alex", chunk.playlists[0].owner)
        assertEquals(42, chunk.playlists[0].trackCount)
    }

    @Test
    fun `collector keeps only its own list and knows when it is complete`() {
        val liked = SpotifyListCollector(null)
        assertTrue(liked.accept(SpotifyWebParser.parse("fetchLibraryTracks", this.liked), null))
        assertTrue(liked.complete)
        val playlist = SpotifyListCollector("p9")
        assertFalse(playlist.accept(SpotifyWebParser.parse("fetchPlaylist", this.liked), """{"variables":{"uri":"spotify:playlist:other"}}"""))
        assertTrue(playlist.accept(SpotifyWebParser.parse("fetchPlaylist", this.liked), """{"variables":{"uri":"spotify:playlist:p9"}}"""))
        assertFalse(playlist.accept(SpotifyWebParser.parse("fetchPlaylist", this.liked), """{"variables":{"uri":"spotify:playlist:p9"}}"""))
        assertEquals(2, playlist.count)
    }

    @Test
    fun `liked songs whose uri is only on the wrapper are read`() {
        // As the web player sends them: the song object has no "uri", only the wrapper's "_uri".
        val text = """
            {"data":{"me":{"library":{"tracks":{"__typename":"UserLibraryTrackPage","totalCount":2,"items":[
              {"__typename":"UserLibraryTrackResponse","addedAt":{"isoString":"2024-05-01T10:00:00Z"},
               "track":{"_uri":"spotify:track:aaa","data":{"__typename":"Track","name":"Song One",
                 "artists":{"items":[{"uri":"spotify:artist:a","profile":{"name":"Artist A"}}]},
                 "albumOfTrack":{"uri":"spotify:album:x","name":"Album X"},"duration":{"totalMilliseconds":201000}}}},
              {"__typename":"UserLibraryTrackResponse","addedAt":{"isoString":"2024-04-01T10:00:00Z"},
               "track":{"_uri":"spotify:track:bbb","data":{"__typename":"Track","name":"Song Two",
                 "artists":{"items":[{"profile":{"name":"Artist C"}}]},"albumOfTrack":{"name":"Album Y"},"duration":{"totalMilliseconds":180500}}}}
            ],"pagingInfo":{"offset":0,"limit":50}}}}}}
        """.trimIndent()
        val chunk = SpotifyWebParser.parse("fetchLibraryTracks", text)
        assertEquals(listOf("Song One", "Song Two"), chunk.tracks.map { it.title })
        assertEquals(listOf("spotify:track:aaa", "spotify:track:bbb"), chunk.tracks.map { it.sourceId })
        assertEquals(listOf("Artist A"), chunk.tracks[0].artists)
        assertEquals("Album X", chunk.tracks[0].album)
        assertEquals(1714557600000L, chunk.tracks[0].addedAtMs)
        val collector = SpotifyListCollector(null)
        assertTrue(collector.accept(chunk, null))
        assertTrue(collector.complete)
    }

    private fun likedPage(offset: Int, withName: Boolean, vararg ids: String): String {
        val items = ids.joinToString(",") { id ->
            """{"addedAt":{"isoString":"2026-10-10T12:49:48Z"},"addedBy":{"data":{"__typename":"User","name":"Alex","uri":"spotify:user:u"}},
              "itemV2":{"__typename":"TrackResponseWrapper","data":{"__typename":"Track","uri":"spotify:track:$id","name":"Song $id",
                "albumOfTrack":{"name":"Album","uri":"spotify:album:x","artists":{"items":[{"profile":{"name":"Artist"},"uri":"spotify:artist:a"}]}},
                "artists":{"items":[{"profile":{"name":"Artist"},"uri":"spotify:artist:a"}]},"trackDuration":{"totalMilliseconds":200000}}}}"""
        }
        val head = if (withName) """"name":"Canciones que te gustan","uri":"spotify:playlist:37i9dQZF1F5p3rmiWPIYgZ",""" else ""
        return """{"data":{"playlistV2":{"__typename":"Playlist",$head"content":{"__typename":"PlaylistItemsPage","items":[$items],
            "pagingInfo":{"offset":$offset,"limit":25},"totalCount":3}}}}"""
    }

    private fun body(id: String, offset: Int) =
        """{"variables":{"uri":"spotify:playlist:$id","offset":$offset,"limit":25},"operationName":"fetchPlaylist"}"""

    @Test
    fun `liked songs loaded as their own playlist are collected page by page`() {
        val c = SpotifyListCollector(null)
        val liked = "37i9dQZF1F5p3rmiWPIYgZ"
        // Another playlist's later page (no name) is not taken as Me gusta.
        assertFalse(c.accept(SpotifyWebParser.parse("fetchPlaylist", likedPage(25, false, "zz")), body("other", 25)))
        assertTrue(c.accept(SpotifyWebParser.parse("fetchPlaylist", likedPage(0, true, "a", "b")), body(liked, 0)))
        assertFalse(c.accept(SpotifyWebParser.parse("fetchPlaylist", likedPage(0, false, "x")), body("other", 0)))
        assertTrue(c.accept(SpotifyWebParser.parse("fetchPlaylist", likedPage(25, false, "c")), body(liked, 25)))
        assertEquals(listOf("Song a", "Song b", "Song c"), c.tracks.map { it.title })
        assertEquals(1791636588000L, c.tracks[0].addedAtMs)
        assertTrue(c.complete)
    }

    @Test
    fun `liked playlist in an unknown language is taken from its first page`() {
        val c = SpotifyListCollector(null)
        val text = likedPage(0, true, "a").replace("Canciones que te gustan", "Polubione utwory")
        assertTrue(c.accept(SpotifyWebParser.parse("fetchPlaylist", text), body("37i9dQZF1F5p3rmiWPIYgZ", 0)))
        assertEquals(1, c.count)
    }
}

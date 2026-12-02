package dev.alextorres.vegas.importer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MatcherAndSessionTest {
    private fun song(id: String, title: String, artist: String, sec: Int?, isSong: Boolean = true, album: String? = null) =
        Candidate(id, title, listOf(artist), album = album, durationSec = sec, isSong = isSong)

    private fun searchOf(vararg byQuery: Pair<String, List<Candidate>>, videos: List<Candidate> = emptyList()) =
        CandidateSearch { q, kind ->
            if (kind == SearchKind.VIDEOS) videos else byQuery.firstOrNull { q.contains(it.first, true) }?.second.orEmpty()
        }

    @Test
    fun `exact song is found and beats the music video`() = runBlocking<Unit> {
        val t = SourceTrack("Bohemian Rhapsody - Remastered 2011", listOf("Queen"), "A Night at the Opera", 354_320)
        val r = TrackMatcher.match(
            t,
            searchOf(
                "bohemian" to listOf(
                    song("vid", "Bohemian Rhapsody (Official Video Remastered)", "Queen Official", 360, isSong = false),
                    song("atv", "Bohemian Rhapsody", "Queen", 355, album = "A Night At The Opera"),
                ),
            ),
        )
        assertEquals(MatchStatus.FOUND, r.status)
        assertEquals("atv", r.best?.videoId)
    }

    @Test
    fun `live or remix versions are not taken for the studio song`() {
        val t = SourceTrack("Hotel California", listOf("Eagles"), durationMs = 391_000)
        val studio = TrackMatcher.score(t, song("a", "Hotel California", "Eagles", 391))
        val live = TrackMatcher.score(t, song("b", "Hotel California (Live)", "Eagles", 430))
        assertTrue(studio >= TrackMatcher.FOUND_SCORE)
        assertTrue(live < TrackMatcher.DOUBTFUL_SCORE)
    }

    @Test
    fun `same title by another artist is not found`() = runBlocking<Unit> {
        val t = SourceTrack("Hurt", listOf("Nine Inch Nails"), durationMs = 373_000)
        val r = TrackMatcher.match(t, searchOf("hurt" to listOf(song("c", "Hurt", "Johnny Cash", 218))))
        assertTrue(r.status != MatchStatus.FOUND)
    }

    @Test
    fun `without duration a clear title and artist match is still found`() = runBlocking<Unit> {
        val t = SourceTrack("Eye of the Tiger", listOf("Survivor"), "Eye of the Tiger")
        val r = TrackMatcher.match(t, searchOf("eye of the tiger" to listOf(song("e", "Eye of the Tiger", "Survivor", 245, album = "Eye of the Tiger"))))
        assertEquals(MatchStatus.FOUND, r.status)
    }

    @Test
    fun `isrc hit is accepted only when the title agrees`() = runBlocking<Unit> {
        val t = SourceTrack("Under Pressure", listOf("Queen", "David Bowie"), durationMs = 248_000, isrc = "GBUM71029605")
        val wrong = TrackMatcher.match(t, searchOf("GBUM" to listOf(song("x", "Totally Different", "Someone", 100))))
        assertTrue(wrong.best?.videoId != "x" || wrong.status == MatchStatus.NOT_FOUND)
        val right = TrackMatcher.match(t, searchOf("GBUM" to listOf(song("u", "Under Pressure", "Queen", 248))))
        assertEquals(MatchStatus.FOUND, right.status)
        assertEquals("u", right.best?.videoId)
    }

    @Test
    fun `nothing in songs falls back to videos`() = runBlocking<Unit> {
        val t = SourceTrack("Rare Demo Song", listOf("Indie Band"), durationMs = 200_000)
        val r = TrackMatcher.match(t, searchOf(videos = listOf(song("v", "Indie Band - Rare Demo Song", "Indie Band", 201, isSong = false))))
        assertEquals("v", r.best?.videoId)
        assertTrue(r.status != MatchStatus.NOT_FOUND)
    }

    @Test
    fun `session matches, reviews, plans and remembers choices`() = runBlocking<Unit> {
        val dir = Files.createTempDirectory("imp").toFile()
        val cacheFile = File(dir, "match-cache.json")
        val a = SourceTrack("Song A", listOf("Artist"), durationMs = 200_000, sourceId = "s:a")
        val b = SourceTrack("Song B", listOf("Artist"), durationMs = 200_000, sourceId = "s:b")
        val c = SourceTrack("Song C", listOf("Artist"), durationMs = 200_000, sourceId = "s:c")
        val bundle = ImportBundle(
            "Spotify",
            listOf(
                SourceCollection("Me gusta", CollectionKind.LIKED, listOf(a, b)),
                SourceCollection("Mix", CollectionKind.PLAYLIST, listOf(b, c, a)),
            ),
        )
        var searches = 0
        val search = CandidateSearch { q, _ ->
            searches++
            when {
                "Song A" in q -> listOf(song("ya", "Song A", "Artist", 200))
                // Doubtful: right title, unknown artist, duration off by 10 s.
                "Song B" in q -> listOf(song("yb", "Song B", "Other", 210))
                else -> emptyList()
            }
        }
        val session = ImportSession(bundle, MatchCache(cacheFile), retryDelaysMs = emptyList())
        session.match(search)
        val s = session.state.value
        assertEquals(3, s.total)
        assertEquals(ItemStatus.FOUND, s.items.getValue("s:a").status)
        assertEquals(ItemStatus.DOUBTFUL, s.items.getValue("s:b").status)
        assertEquals(ItemStatus.NOT_FOUND, s.items.getValue("s:c").status)
        assertEquals(listOf("s:b"), s.toReview.map { it.key })

        session.acceptAllDoubtful()
        session.choose("s:c", song("yc", "Song C (manual)", "Artist", 200))
        val plan = session.plan()
        assertEquals(listOf("ya", "yb"), plan.collections[0].songs.map { it.second.videoId })
        assertEquals(listOf("yb", "yc", "ya"), plan.collections[1].songs.map { it.second.videoId })
        assertTrue(plan.missing.isEmpty())

        // A new session with the same cache does not search found or manually chosen tracks again.
        searches = 0
        session.saveCache()
        val again = ImportSession(bundle, MatchCache(cacheFile), retryDelaysMs = emptyList())
        again.match(search)
        assertEquals("yc", again.state.value.items.getValue("s:c").chosen?.videoId)
        assertEquals(ItemStatus.FOUND, again.state.value.items.getValue("s:a").status)
        assertTrue(searches > 0) // s:b was only accepted in bulk, not cached
        dir.deleteRecursively()
    }

    @Test
    fun `search errors are retried and end as error, not crash`() = runBlocking<Unit> {
        val bundle = ImportBundle("CSV", listOf(SourceCollection("L", CollectionKind.PLAYLIST, listOf(SourceTrack("X", listOf("Y"))))))
        val session = ImportSession(bundle, retryDelaysMs = listOf(1, 1))
        session.match(CandidateSearch { _, _ -> error("429") })
        val item = session.state.value.items.values.single()
        assertEquals(ItemStatus.ERROR, item.status)
        assertNull(item.chosen)
        assertEquals(1, session.plan().missing.size)
    }
}

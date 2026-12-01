/**
 * Vegas import: finds the YouTube Music song for a track from another platform.
 * Searches by ISRC, then title + main artist, then the title without tags, and only then videos;
 * scores each result on title, artist, duration, album and kind, and sorts the track into Found,
 * Doubtful (the user reviews it) or NotFound.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** A YouTube Music search result. [isSong] is true for album audio (ATV), false for videos. */
@Serializable
data class Candidate(
    val videoId: String,
    val title: String,
    val artists: List<String>,
    /** YouTube channel id of each artist in [artists], when known. */
    val artistIds: List<String?> = emptyList(),
    val album: String? = null,
    val albumId: String? = null,
    val durationSec: Int? = null,
    val isSong: Boolean = true,
    val thumbnailUrl: String? = null,
) {
    fun label(): String = listOfNotNull(artists.joinToString(", ").takeIf { it.isNotBlank() }, title).joinToString(" – ")
}

enum class SearchKind { SONGS, VIDEOS }

/** Searches YouTube Music; each platform implements it with InnerTube. */
fun interface CandidateSearch {
    suspend fun search(query: String, kind: SearchKind): List<Candidate>
}

enum class MatchStatus { FOUND, DOUBTFUL, NOT_FOUND }

data class ScoredCandidate(val candidate: Candidate, val score: Int)

data class MatchResult(val status: MatchStatus, val options: List<ScoredCandidate>) {
    val best: Candidate? get() = options.firstOrNull()?.candidate
}

object TrackMatcher {
    const val FOUND_SCORE = 75
    const val DOUBTFUL_SCORE = 50
    const val CLEAR_LEAD = 8
    private const val MAX_OPTIONS = 5

    suspend fun match(track: SourceTrack, search: CandidateSearch): MatchResult {
        val seen = LinkedHashMap<String, ScoredCandidate>()
        fun add(results: List<Candidate>, isrcSearch: Boolean = false) {
            results.forEach { c ->
                var s = score(track, c)
                // An ISRC hit is the exact recording, as long as the title agrees.
                if (isrcSearch && s >= DOUBTFUL_SCORE) s = maxOf(s, 95)
                val old = seen[c.videoId]
                if (old == null || old.score < s) seen[c.videoId] = ScoredCandidate(c, s)
            }
        }
        fun result(): MatchResult {
            val ranked = seen.values.sortedByDescending { it.score }.take(MAX_OPTIONS)
            return MatchResult(classify(ranked), ranked)
        }

        val artist = track.mainArtist.orEmpty()
        track.isrc?.takeIf { it.isNotBlank() }?.let {
            add(search.search(it, SearchKind.SONGS).take(3), isrcSearch = true)
            if (result().status == MatchStatus.FOUND) return result()
        }
        add(search.search("${track.title} $artist".trim(), SearchKind.SONGS))
        if (result().status == MatchStatus.FOUND) return result()

        val clean = TextNorm.cleanTitle(track.title)
        if (clean != track.title) {
            add(search.search("$clean $artist".trim(), SearchKind.SONGS))
            if (result().status == MatchStatus.FOUND) return result()
        }
        if (result().status == MatchStatus.NOT_FOUND) {
            add(search.search("$clean $artist".trim(), SearchKind.VIDEOS))
        }
        return result()
    }

    fun classify(ranked: List<ScoredCandidate>): MatchStatus {
        val best = ranked.firstOrNull()?.score ?: return MatchStatus.NOT_FOUND
        val second = ranked.getOrNull(1)?.takeIf { it.candidate.videoId != ranked[0].candidate.videoId }?.score ?: 0
        return when {
            best >= FOUND_SCORE && best - second >= CLEAR_LEAD -> MatchStatus.FOUND
            // Two results that tie near the top are usually the same song uploaded twice: take the song.
            best >= FOUND_SCORE && ranked[0].candidate.isSong && sameRecording(ranked[0], ranked.getOrNull(1)) -> MatchStatus.FOUND
            best >= DOUBTFUL_SCORE -> MatchStatus.DOUBTFUL
            else -> MatchStatus.NOT_FOUND
        }
    }

    private fun sameRecording(a: ScoredCandidate, b: ScoredCandidate?): Boolean {
        if (b == null) return true
        val ad = a.candidate.durationSec
        val bd = b.candidate.durationSec
        return TextNorm.normalize(a.candidate.title) == TextNorm.normalize(b.candidate.title) &&
            ad != null && bd != null && abs(ad - bd) <= 3
    }

    /** 0..100 (may go below 0 for clear mismatches). */
    fun score(track: SourceTrack, c: Candidate): Int {
        var s = 0
        val tSrc = TextNorm.normalize(track.title)
        val tCand = TextNorm.normalize(c.title)
        s += when {
            tSrc.isNotEmpty() && tSrc == tCand -> 45
            tSrc.isNotEmpty() && tCand.isNotEmpty() && (tSrc in tCand || tCand in tSrc) -> 30
            else -> (jaccard(TextNorm.tokens(track.title), TextNorm.tokens(c.title)) * 30).toInt()
        }
        if (TextNorm.versionMarks(track.title) != TextNorm.versionMarks(c.title)) s -= 20

        val srcArtists = track.artists.map(TextNorm::normalize).filter { it.isNotEmpty() }
        val candArtists = c.artists.map(TextNorm::normalize).filter { it.isNotEmpty() }
        val candAll = candArtists.joinToString(" ")
        s += when {
            srcArtists.isEmpty() -> 15
            srcArtists.any { it in candArtists } -> 30
            srcArtists.any { a -> candArtists.any { a in it || it in a } } -> 20
            // Videos often carry the artist in the title ("Artist - Song").
            srcArtists.any { it in tCand || (candAll.isNotEmpty() && it in candAll) } -> 15
            else -> 0
        }

        val srcSec = track.durationMs?.takeIf { it > 0 }?.let { (it / 1000).toInt() }
        val candSec = c.durationSec?.takeIf { it > 0 }
        s += if (srcSec == null || candSec == null) {
            10
        } else {
            when (abs(srcSec - candSec)) {
                in 0..3 -> 20
                in 4..8 -> 12
                in 9..15 -> 4
                in 16..30 -> 0
                else -> -25
            }
        }

        val srcAlbum = track.album?.let(TextNorm::normalize)?.takeIf { it.isNotEmpty() }
        if (srcAlbum != null && srcAlbum == c.album?.let(TextNorm::normalize)) s += 5
        s += if (c.isSong) 5 else -5
        return s
    }

    private fun jaccard(a: Set<String>, b: Set<String>): Double =
        if (a.isEmpty() || b.isEmpty()) 0.0 else a.intersect(b).size.toDouble() / a.union(b).size
}

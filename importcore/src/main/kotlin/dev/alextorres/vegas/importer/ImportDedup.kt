/**
 * Vegas import: keeps a playlist free of the same song twice. A song is already there when it has the
 * same YouTube id, or the same title and main artist (normalised, same version: a live or remix is a
 * different song) and a duration within a few seconds when both are known. Another upload of the same
 * track (album audio vs. music video) therefore counts as a duplicate.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlin.math.abs

/** What the check needs from a song already in the library or about to be added. */
data class SongRef(val id: String, val title: String, val mainArtist: String?, val durationSec: Int?)

fun Candidate.toSongRef() = SongRef(videoId, title, artists.firstOrNull(), durationSec)

object ImportDedup {
    private const val DURATION_TOLERANCE_SEC = 3

    fun same(a: SongRef, b: SongRef): Boolean {
        if (a.id == b.id) return true
        val ta = TextNorm.normalize(a.title)
        if (ta.isEmpty() || ta != TextNorm.normalize(b.title)) return false
        if (TextNorm.versionMarks(a.title) != TextNorm.versionMarks(b.title)) return false
        val aa = a.mainArtist?.let(TextNorm::normalize).orEmpty()
        val ab = b.mainArtist?.let(TextNorm::normalize).orEmpty()
        if (aa.isEmpty() || ab.isEmpty() || !(aa == ab || aa in ab || ab in aa)) return false
        val da = a.durationSec?.takeIf { it > 0 }
        val db = b.durationSec?.takeIf { it > 0 }
        return da == null || db == null || abs(da - db) <= DURATION_TOLERANCE_SEC
    }

    /**
     * The items of [incoming] that are neither in [existing] nor repeated earlier in [incoming],
     * in their original order.
     */
    fun <T> onlyNew(incoming: List<T>, existing: List<SongRef>, ref: (T) -> SongRef): List<T> {
        val kept = existing.toMutableList()
        return incoming.filter { item ->
            val r = ref(item)
            if (kept.any { same(it, r) }) {
                false
            } else {
                kept += r
                true
            }
        }
    }
}

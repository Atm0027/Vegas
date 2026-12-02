/**
 * Vegas import: what a playlist or liked-songs export from another platform looks like once read,
 * whatever file it came from.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

/** One track as the other platform describes it. Only [title] is required. */
data class SourceTrack(
    val title: String,
    val artists: List<String>,
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    /** The platform's own id (a Spotify URI, for instance); used as the match-cache key. */
    val sourceId: String? = null,
    /** When it was added on the other platform, in epoch milliseconds. */
    val addedAtMs: Long? = null,
) {
    val mainArtist: String? get() = artists.firstOrNull()

    /** Stable key for remembering the match: platform id, ISRC, or the text of the track. */
    val cacheKey: String
        get() = sourceId?.takeIf { it.isNotBlank() }
            ?: isrc?.takeIf { it.isNotBlank() }?.let { "isrc:${it.uppercase()}" }
            ?: "t:${TextNorm.normalize(title)}|${TextNorm.normalize(mainArtist.orEmpty())}|${(durationMs ?: 0) / 1000}"

    /** "Artist – Title", for lists of songs that were not found. */
    fun label(): String = listOfNotNull(artists.joinToString(", ").takeIf { it.isNotBlank() }, title).joinToString(" – ")
}

enum class CollectionKind { PLAYLIST, LIKED }

data class SourceCollection(
    val name: String,
    val kind: CollectionKind,
    val tracks: List<SourceTrack>,
)

/** Everything read from the chosen files. [platform] is what the user sees ("Spotify", "CSV"). */
data class ImportBundle(
    val platform: String,
    val collections: List<SourceCollection>,
) {
    val trackCount: Int get() = collections.sumOf { it.tracks.size }
}

class ImportFormatException(message: String) : Exception(message)

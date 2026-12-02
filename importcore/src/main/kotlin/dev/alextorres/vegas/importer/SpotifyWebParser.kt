/**
 * Vegas import: reads what Spotify's own web player loads while Vegas browses it (Me gusta and each
 * playlist page), so Vegas never calls Spotify's internal API itself. The shapes are not documented,
 * so the parser walks the JSON looking for track and playlist objects instead of fixed paths.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

data class SpotifyPlaylistRef(val id: String, val name: String, val owner: String? = null, val trackCount: Int? = null)

data class SpotifyChunk(
    val operation: String?,
    val tracks: List<SourceTrack>,
    val playlists: List<SpotifyPlaylistRef>,
    /** Total size of the list being loaded, when the response says it. */
    val totalCount: Int?,
)

object SpotifyWebParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val OPERATION = Regex(""""operationName"\s*:\s*"([A-Za-z0-9_]+)"""")
    private val OPERATION_QUERY = Regex("""operationName=([A-Za-z0-9_]+)""")

    /** Operation name from the request (POST body or GET query), e.g. "fetchPlaylist". */
    fun operation(url: String, requestBody: String?): String? =
        requestBody?.let { OPERATION.find(it)?.groupValues?.get(1) } ?: OPERATION_QUERY.find(url)?.groupValues?.get(1)

    /** Liked songs page. */
    fun isLikedTracks(operation: String?): Boolean = operation == "fetchLibraryTracks"

    /** A playlist's own songs, not its recommendations. */
    fun isPlaylistTracks(operation: String?): Boolean =
        operation != null && operation.startsWith("fetchPlaylist") && !operation.contains("Recommend", ignoreCase = true)

    fun isLibrary(operation: String?): Boolean = operation != null && operation.startsWith("libraryV")

    fun parse(operation: String?, responseText: String): SpotifyChunk {
        val root = runCatching { json.parseToJsonElement(responseText) }.getOrNull()
            ?: return SpotifyChunk(operation, emptyList(), emptyList(), null)
        val tracks = mutableListOf<SourceTrack>()
        val playlists = LinkedHashMap<String, SpotifyPlaylistRef>()
        var total: Int? = null
        // Liked songs come as {"track":{"_uri":"spotify:track:…","data":{"__typename":"Track","name":…}}}:
        // the song's uri sits on the wrapper, not on the song itself, so it is passed down.
        fun walk(node: JsonElement, addedAt: Long?, parentUri: String? = null) {
            when (node) {
                is JsonObject -> {
                    val added = (node["addedAt"] as? JsonObject)?.str("isoString")?.let(::parseDate)
                        ?: (node["added_at"] as? JsonPrimitive)?.contentOrNull?.let(::parseDate)
                        ?: addedAt
                    if (total == null) (node["totalCount"] as? JsonPrimitive)?.longOrNull?.let { total = it.toInt() }
                    val isTrack = node.str("__typename") == "Track"
                    val uri = node.str("uri") ?: node.str("_uri")?.takeIf { isTrack } ?: parentUri?.takeIf { isTrack }
                    when {
                        isTrack && node.str("name") != null && (uri == null || uri.startsWith("spotify:track:")) -> {
                            tracks += toTrack(node, uri, added)
                            return
                        }
                        uri != null && uri.startsWith("spotify:track:") && node.str("name") != null -> {
                            tracks += toTrack(node, uri, added)
                            return
                        }
                        uri != null && uri.startsWith("spotify:playlist:") && node.str("name") != null -> {
                            val id = uri.removePrefix("spotify:playlist:")
                            playlists.putIfAbsent(id, SpotifyPlaylistRef(id, node.str("name")!!, ownerOf(node), countOf(node)))
                        }
                    }
                    val wrapped = node.str("_uri")?.takeIf { it.startsWith("spotify:track:") }
                    node.forEach { (key, child) -> walk(child, added, if (key == "data") wrapped else null) }
                }
                is JsonArray -> node.forEach { walk(it, addedAt) }
                else -> Unit
            }
        }
        walk(root, null)
        return SpotifyChunk(operation, tracks, playlists.values.toList(), total)
    }

    private fun toTrack(o: JsonObject, uri: String?, addedAt: Long?): SourceTrack {
        val artists = ((o["artists"] as? JsonObject)?.get("items") as? JsonArray ?: o["artists"] as? JsonArray)
            ?.mapNotNull { a ->
                val ao = a as? JsonObject ?: return@mapNotNull null
                (ao["profile"] as? JsonObject)?.str("name") ?: ao.str("name")
            }.orEmpty()
        val album = (o["albumOfTrack"] as? JsonObject)?.str("name") ?: (o["album"] as? JsonObject)?.str("name")
        val duration = (o["trackDuration"] as? JsonObject ?: o["duration"] as? JsonObject)?.get("totalMilliseconds")?.let { (it as? JsonPrimitive)?.longOrNull }
            ?: (o["duration_ms"] as? JsonPrimitive)?.longOrNull
        val isrc = ((o["external_ids"] as? JsonObject)?.str("isrc"))
        return SourceTrack(o.str("name")!!, artists, album, duration, isrc, uri, addedAt)
    }

    private fun ownerOf(o: JsonObject): String? =
        ((o["ownerV2"] as? JsonObject)?.get("data") as? JsonObject)?.str("name") ?: (o["owner"] as? JsonObject)?.str("display_name")

    private fun countOf(o: JsonObject): Int? =
        ((o["content"] as? JsonObject)?.get("totalCount") as? JsonPrimitive)?.longOrNull?.toInt()

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Collects the songs of the list Vegas is currently browsing. Chunks arrive as the page scrolls; the
 * list is complete when the reported total is reached or nothing new arrives for a while.
 */
class SpotifyListCollector(val targetId: String?) {
    private val seen = LinkedHashMap<String, SourceTrack>()
    var expected: Int? = null
        private set
    val count: Int get() = seen.size
    val tracks: List<SourceTrack> get() = seen.values.toList()

    /**
     * Liked songs: the web player now loads «Canciones que te gustan» as a playlist of its own
     * (fetchPlaylist with a generated spotify:playlist id; only the first page says its name). The
     * collector locks onto that id on the liked page and then keeps only its pages.
     */
    private var likedPlaylistId: String? = null

    /** True when the chunk belongs to this list and added songs. */
    fun accept(chunk: SpotifyChunk, requestBody: String?): Boolean {
        val ours = if (targetId == null) {
            SpotifyWebParser.isLikedTracks(chunk.operation) || isLikedPlaylist(chunk, requestBody)
        } else {
            SpotifyWebParser.isPlaylistTracks(chunk.operation) && (requestBody == null || targetId in requestBody)
        }
        if (!ours) return false
        chunk.totalCount?.let { expected = maxOf(expected ?: 0, it) }
        val before = seen.size
        chunk.tracks.forEach { t -> seen.putIfAbsent(t.sourceId ?: t.cacheKey, t) }
        return seen.size > before
    }

    val complete: Boolean get() = expected?.let { seen.size >= it } ?: false

    private fun isLikedPlaylist(chunk: SpotifyChunk, requestBody: String?): Boolean {
        if (!SpotifyWebParser.isPlaylistTracks(chunk.operation)) return false
        val id = requestBody?.let { PLAYLIST_ID.find(it)?.groupValues?.get(1) } ?: return false
        likedPlaylistId?.let { return it == id }
        // First page: the response names the list. If the name is in a language Vegas does not know,
        // the first page of a playlist loaded on the liked page is taken as it.
        val named = chunk.playlists.firstOrNull { it.id == id } ?: return false
        if (!ImportReader.isLikedName(named.name) && !FIRST_PAGE.containsMatchIn(requestBody)) return false
        likedPlaylistId = id
        return true
    }

    private companion object {
        val PLAYLIST_ID = Regex("""spotify:playlist:([A-Za-z0-9]+)""")
        val FIRST_PAGE = Regex(""""offset"\s*:\s*0[,}]""")
    }
}

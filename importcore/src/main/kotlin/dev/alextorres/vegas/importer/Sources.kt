/**
 * Vegas import: turns exported files into an [ImportBundle]. Supported now:
 *  - CSV with a title column and usually an artist column: Exportify (Spotify), TuneMyMusic, Soundiiz
 *    or hand-made, in English or Spanish. Columns are found by name, so forks with other headers work.
 *  - Spotify's "Download your data" export: Playlist*.json and YourLibrary.json, loose or in the ZIP.
 * A new platform is one more [ImportSource].
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

/** A file chosen by the user: its name and a way to read it (it may be read more than once). */
class ImportFile(val name: String, val open: () -> InputStream)

interface ImportSource {
    /** Platform name shown to the user. */
    val platform: String

    fun canRead(name: String, text: String): Boolean

    /** Collections in this file; empty when the file holds nothing importable. */
    fun read(name: String, text: String): List<SourceCollection>
}

object ImportReader {
    private val sources: List<ImportSource> = listOf(SpotifyDataExportSource, CsvSource)

    /**
     * Reads every file (ZIPs are opened and their entries read) and merges the result. Collections
     * with the same name and kind are joined; liked songs from several files become one collection.
     */
    fun read(files: List<ImportFile>): ImportBundle {
        val platforms = LinkedHashSet<String>()
        val collections = mutableListOf<SourceCollection>()
        val unreadable = mutableListOf<String>()
        fun readOne(name: String, text: String) {
            val source = sources.firstOrNull { it.canRead(name, text) }
            if (source == null) {
                unreadable += name
                return
            }
            val read = source.read(name, text)
            if (read.isNotEmpty()) platforms += if (source == CsvSource) CsvSource.platformOf(text) else source.platform
            collections += read
        }
        files.forEach { file ->
            if (file.name.endsWith(".zip", ignoreCase = true)) {
                ZipInputStream(file.open()).use { zip ->
                    generateSequence { zip.nextEntry }.forEach { entry ->
                        val entryName = entry.name.substringAfterLast('/')
                        if (!entry.isDirectory && (entryName.endsWith(".json", true) || entryName.endsWith(".csv", true))) {
                            val text = zip.readBytes().toString(Charsets.UTF_8)
                            if (SpotifyDataExportSource.canRead(entryName, text) || entryName.endsWith(".csv", true)) {
                                readOne(entryName, text)
                            }
                        }
                    }
                }
            } else {
                readOne(file.name, file.open().use { it.readBytes().toString(Charsets.UTF_8) })
            }
        }
        if (collections.isEmpty()) {
            throw ImportFormatException(
                if (unreadable.isNotEmpty()) "No se reconoce el formato de: ${unreadable.joinToString()}"
                else "Los archivos no tienen canciones",
            )
        }
        val merged = collections
            .groupBy { it.kind to if (it.kind == CollectionKind.LIKED) "" else it.name }
            .map { (_, same) -> same.first().copy(tracks = same.flatMap { it.tracks }) }
            .filter { it.tracks.isNotEmpty() }
            .sortedWith(compareBy<SourceCollection> { it.kind != CollectionKind.LIKED }.thenBy { it.name.lowercase() })
        return ImportBundle(platforms.joinToString(" + ").ifEmpty { "CSV" }, merged)
    }

    private val LIKED_NAMES = listOf(
        "liked songs", "liked", "me gusta", "canciones que te gustan", "tus me gusta", "favoritos",
        "favorites", "favourites", "loved tracks", "your library", "yourlibrary",
        "titres likes", "titres aimes", "lieblingssongs", "musicas curtidas", "brani che ti piacciono",
    )

    /** Whether a list name means liked songs («Canciones que te gustan», «Liked Songs»…). */
    fun isLikedName(name: String): Boolean = TextNorm.plain(name.trim()) in LIKED_NAMES

    /** "Liked_Songs.csv" → LIKED; "Road_trip.csv" → playlist "Road trip". */
    fun collectionFromFileName(fileName: String): Pair<String, CollectionKind> {
        val name = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            .replace('_', ' ').trim().ifEmpty { "Lista importada" }
        val kind = if (TextNorm.plain(name) in LIKED_NAMES) CollectionKind.LIKED else CollectionKind.PLAYLIST
        return name to kind
    }
}

/** Any CSV with a recognisable title column. Exportify's files are Spotify; others are "CSV". */
object CsvSource : ImportSource {
    override val platform = "CSV"

    private val TITLE = listOf("track name", "title", "track", "song", "song name", "name", "titulo", "cancion", "nombre")
    private val ARTIST = listOf("artist name(s)", "artist names", "artist name", "artists", "artist", "artista", "artistas", "interprete")
    private val ALBUM = listOf("album name", "album", "album title")
    private val DURATION_MS = listOf("track duration (ms)", "duration (ms)", "duration_ms", "duration ms", "duracion (ms)")
    private val DURATION = listOf("duration", "duracion", "length", "time", "tiempo")
    private val ISRC = listOf("isrc", "track isrc")
    private val ID = listOf("track uri", "spotify uri", "spotify id", "uri", "track id", "id")
    private val ADDED = listOf("added at", "added", "date added", "fecha", "anadida", "fecha de adicion")
    private val PLAYLIST = listOf("playlist name", "playlist", "lista")

    override fun canRead(name: String, text: String): Boolean {
        if (!name.endsWith(".csv", true) && !name.endsWith(".tsv", true) && !name.endsWith(".txt", true)) return false
        val header = Csv.parse(text.lineSequence().firstOrNull().orEmpty()).firstOrNull() ?: return false
        return column(header, TITLE) != null
    }

    fun platformOf(text: String): String =
        if ("spotify:track:" in text || "open.spotify.com" in text || text.contains("Artist Name(s)")) "Spotify" else platform

    override fun read(name: String, text: String): List<SourceCollection> {
        val rows = Csv.parse(text)
        val header = rows.firstOrNull() ?: return emptyList()
        val title = column(header, TITLE) ?: throw ImportFormatException("$name: no tiene columna de título")
        val artist = column(header, ARTIST)
        val album = column(header, ALBUM)
        val durationMs = column(header, DURATION_MS)
        val duration = if (durationMs == null) column(header, DURATION) else null
        val isrc = column(header, ISRC)
        val id = column(header, ID)
        val added = column(header, ADDED)
        val playlist = column(header, PLAYLIST)
        val (fileCollection, fileKind) = ImportReader.collectionFromFileName(name)

        val byCollection = LinkedHashMap<String, MutableList<SourceTrack>>()
        rows.drop(1).forEach { row ->
            fun cell(i: Int?) = i?.let { row.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }
            val t = cell(title) ?: return@forEach
            val track = SourceTrack(
                title = t,
                artists = splitArtists(cell(artist)),
                album = cell(album),
                durationMs = cell(durationMs)?.toDoubleOrNull()?.toLong() ?: cell(duration)?.let(::parseDuration),
                isrc = cell(isrc),
                sourceId = cell(id),
                addedAtMs = cell(added)?.let(::parseDate),
            )
            byCollection.getOrPut(cell(playlist) ?: fileCollection) { mutableListOf() } += track
        }
        return byCollection.map { (collection, tracks) ->
            val kind = if (playlist == null) fileKind else ImportReader.collectionFromFileName("$collection.csv").second
            SourceCollection(collection, kind, tracks)
        }
    }

    private fun column(header: List<String>, aliases: List<String>): Int? {
        val names = header.map { TextNorm.plain(it.trim()) }
        aliases.forEach { alias -> names.indexOf(alias).takeIf { it >= 0 }?.let { return it } }
        return null
    }

    fun splitArtists(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val separator = if (';' in text) ";" else ","
        return text.split(separator).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** "3:25", "1:02:03", "205" (seconds) or "205000" (ms). */
    fun parseDuration(text: String): Long? {
        if (':' in text) {
            val parts = text.split(':').map { it.trim().toLongOrNull() ?: return null }
            return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
        }
        val n = text.toDoubleOrNull() ?: return null
        return if (n > 10_000) n.toLong() else (n * 1000).toLong()
    }
}

/** Spotify "Download your data" (account privacy page): Playlist*.json and YourLibrary.json. */
object SpotifyDataExportSource : ImportSource {
    override val platform = "Spotify"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun canRead(name: String, text: String): Boolean {
        if (!name.endsWith(".json", true)) return false
        val head = text.take(2000)
        return ("\"playlists\"" in head && "\"items\"" in text.take(20000)) ||
            (name.startsWith("YourLibrary", true) && "\"tracks\"" in text)
    }

    override fun read(name: String, text: String): List<SourceCollection> {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: throw ImportFormatException("$name: JSON no válido")
        val out = mutableListOf<SourceCollection>()
        (root["playlists"] as? JsonArray)?.forEach { p ->
            val playlist = p as? JsonObject ?: return@forEach
            val tracks = (playlist["items"] as? JsonArray).orEmpty().mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val t = o["track"] as? JsonObject ?: return@mapNotNull null
                val title = t.str("trackName") ?: return@mapNotNull null
                SourceTrack(
                    title = title,
                    artists = listOfNotNull(t.str("artistName")),
                    album = t.str("albumName"),
                    sourceId = t.str("trackUri"),
                    addedAtMs = o.str("addedDate")?.let(::parseDate),
                )
            }
            out += SourceCollection(playlist.str("name") ?: "Lista de Spotify", CollectionKind.PLAYLIST, tracks)
        }
        (root["tracks"] as? JsonArray)?.let { liked ->
            val tracks = liked.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val title = o.str("track") ?: return@mapNotNull null
                SourceTrack(title = title, artists = listOfNotNull(o.str("artist")), album = o.str("album"), sourceId = o.str("uri"))
            }
            out += SourceCollection("Me gusta", CollectionKind.LIKED, tracks)
        }
        return out
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
}

/** ISO instant ("2021-03-04T10:00:00Z") or date ("2021-03-04"); null when unreadable. */
internal fun parseDate(text: String): Long? =
    runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDate.parse(text.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()

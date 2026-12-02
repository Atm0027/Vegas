/**
 * Vegas desktop: importing playlists and liked songs from other platforms (Spotify first).
 * Holds the import while the user moves around the app; searching goes on in the app scope.
 * The PC has no liked songs, so they become the playlist «Me gusta de <plataforma>», which syncs
 * to the phone like any other list.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.importer

import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import dev.alextorres.vegas.desktop.db.Library
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.importer.Candidate
import dev.alextorres.vegas.importer.CandidateSearch
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportDedup
import dev.alextorres.vegas.importer.ImportFile
import dev.alextorres.vegas.importer.ImportReader
import dev.alextorres.vegas.importer.ImportSession
import dev.alextorres.vegas.importer.MatchCache
import dev.alextorres.vegas.importer.SearchKind
import dev.alextorres.vegas.importer.SongRef
import dev.alextorres.vegas.importer.SourceCollection
import dev.alextorres.vegas.importer.SourceTrack
import dev.alextorres.vegas.importer.toSongRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Path

sealed interface ImportPhase {
    data class Pick(val error: String? = null, val loading: Boolean = false) : ImportPhase

    /** Files read: choose collections. [existing] maps collection index → id of a playlist with that name. */
    data class Choose(val session: ImportSession, val existing: Map<Int, String>) : ImportPhase

    data class Matching(val session: ImportSession) : ImportPhase

    data class Review(val session: ImportSession) : ImportPhase

    data object Writing : ImportPhase

    data class Done(val report: ImportReport) : ImportPhase
}

data class ImportReport(val playlists: Int, val songs: Int, val missing: List<SourceTrack>, val error: String? = null, val duplicates: Int = 0)

fun SongItem.toCandidate(): Candidate =
    Candidate(
        videoId = id,
        title = title,
        artists = artists.map { it.name },
        artistIds = artists.map { it.id },
        album = album?.name,
        albumId = album?.id,
        durationSec = duration,
        isSong = !isVideoSong,
        thumbnailUrl = thumbnail,
    )

fun Candidate.toTrack(): Track =
    Track(videoId, title, artists.joinToString(", "), album, thumbnailUrl, durationSec?.let { it * 1000L })

/** YouTube Music search for the matcher and for the manual search in the review. */
val youTubeSearch = CandidateSearch { query, kind ->
    val filter = if (kind == SearchKind.SONGS) YouTube.SearchFilter.FILTER_SONG else YouTube.SearchFilter.FILTER_VIDEO
    YouTube.search(query, filter).getOrThrow().items.filterIsInstance<SongItem>().filterNot { it.isEpisode }.map { it.toCandidate() }
}

class DesktopImport(
    private val library: Library,
    private val scope: CoroutineScope,
    dataDir: Path,
) {
    private val cacheFile: File = dataDir.resolve("import-matches.json").toFile()
    private val _phase = MutableStateFlow<ImportPhase>(ImportPhase.Pick())
    val phase: StateFlow<ImportPhase> = _phase
    private var job: Job? = null

    /** Names of collections the user wants added to the playlist that already has that name. */
    val mergeInto = MutableStateFlow<Set<Int>>(emptySet())

    fun load(files: List<File>) {
        if (files.isEmpty()) return
        _phase.value = ImportPhase.Pick(loading = true)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bundle = ImportReader.read(files.map { f -> ImportFile(f.name) { f.inputStream() } })
                    ImportSession(bundle, MatchCache(cacheFile))
                }
            }
            result.fold(
                onSuccess = { session ->
                    val playlists = library.playlists().first()
                    val existing = session.state.value.bundle.collections.withIndex().mapNotNull { (i, c) ->
                        playlists.firstOrNull { it.name.equals(targetName(c, session.state.value.bundle.platform), ignoreCase = true) }?.let { i to it.id }
                    }.toMap()
                    mergeInto.value = emptySet()
                    _phase.value = ImportPhase.Choose(session, existing)
                },
                onFailure = { _phase.value = ImportPhase.Pick(error = it.message ?: "No se pudieron leer los archivos") },
            )
        }
    }

    fun startMatching() {
        val session = (phase.value as? ImportPhase.Choose)?.session ?: (phase.value as? ImportPhase.Review)?.session ?: return
        _phase.value = ImportPhase.Matching(session)
        job = scope.launch(Dispatchers.IO) {
            runCatching { session.match(youTubeSearch) }
            _phase.value = ImportPhase.Review(session)
        }
    }

    /** Stops searching; what was matched is kept and can be reviewed. */
    fun stopMatching() {
        job?.cancel()
    }

    fun write() {
        val session = (phase.value as? ImportPhase.Review)?.session ?: return
        val platform = session.state.value.bundle.platform
        val merge = mergeInto.value
        _phase.value = ImportPhase.Writing
        scope.launch {
            val report = runCatching {
                val plan = session.plan()
                val existing = library.playlists().first()
                var lists = 0
                var songs = 0
                var duplicates = 0
                plan.collections.forEach { planned ->
                    if (planned.songs.isEmpty()) return@forEach
                    val index = session.state.value.bundle.collections.indexOf(planned.source)
                    val name = targetName(planned.source, platform)
                    val id = if (index in merge) {
                        existing.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
                    } else {
                        null
                    } ?: library.createPlaylist(uniqueName(name, existing.map { it.name }))
                    // Songs already in the list, also as another upload of the same song, are skipped.
                    val present = library.entries(id).first().map { e ->
                        SongRef(e.song.id, e.song.title, e.song.artists.substringBefore(", ").ifBlank { null }, e.song.durationMs?.let { (it / 1000).toInt() })
                    }
                    val fresh = ImportDedup.onlyNew(planned.songs, present) { it.second.toSongRef() }
                    duplicates += planned.songs.size - fresh.size
                    library.addTracks(id, fresh.map { it.second.toTrack() })
                    songs += fresh.size
                    lists++
                }
                ImportReport(lists, songs, plan.missing, duplicates = duplicates)
            }.getOrElse { ImportReport(0, 0, emptyList(), error = it.message ?: it.javaClass.simpleName) }
            session.saveCache()
            _phase.value = ImportPhase.Done(report)
        }
    }

    fun reset() {
        job?.cancel()
        _phase.value = ImportPhase.Pick()
    }

    companion object {
        /** Liked songs become «Me gusta de Spotify»; playlists keep their name. */
        fun targetName(c: SourceCollection, platform: String): String =
            if (c.kind == CollectionKind.LIKED) "Me gusta de ${platform.substringBefore(" +")}" else c.name

        fun uniqueName(name: String, taken: List<String>): String {
            val lower = taken.mapTo(HashSet()) { it.lowercase() }
            if (name.lowercase() !in lower) return name
            var n = 2
            while ("$name ($n)".lowercase() in lower) n++
            return "$name ($n)"
        }
    }
}

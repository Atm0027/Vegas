/**
 * Vegas: phone side of «Importar listas». Searches YouTube Music for the shared matcher and writes
 * the result into the library: one local playlist per collection (original order) and, for liked
 * songs, the Me gusta mark with the other platform's date so the order is kept.
 * Licensed under GPL-3.0
 */

package com.metrolist.music.importer

import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.db.entities.PlaylistSongMap
import com.metrolist.music.db.entities.Song
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.ui.utils.resize
import dev.alextorres.vegas.importer.Candidate
import dev.alextorres.vegas.importer.CandidateSearch
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportDedup
import dev.alextorres.vegas.importer.ImportPlan
import dev.alextorres.vegas.importer.SearchKind
import dev.alextorres.vegas.importer.SongRef
import dev.alextorres.vegas.importer.SourceCollection
import dev.alextorres.vegas.importer.SourceTrack
import dev.alextorres.vegas.importer.toSongRef
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class ImportReport(val playlists: Int, val songs: Int, val liked: Int, val missing: List<SourceTrack>, val duplicates: Int = 0)

object AndroidImporter {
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

    val search = CandidateSearch { query, kind ->
        val filter = if (kind == SearchKind.SONGS) YouTube.SearchFilter.FILTER_SONG else YouTube.SearchFilter.FILTER_VIDEO
        YouTube.search(query, filter).getOrThrow().items.filterIsInstance<SongItem>().filterNot { it.isEpisode }.map { it.toCandidate() }
    }

    fun Candidate.toMediaMetadata(): MediaMetadata =
        MediaMetadata(
            id = videoId,
            title = title,
            artists = artists.mapIndexed { i, name -> MediaMetadata.Artist(id = artistIds.getOrNull(i), name = name) },
            duration = durationSec ?: -1,
            thumbnailUrl = thumbnailUrl?.resize(1080, 1080),
            album = albumId?.let { MediaMetadata.Album(id = it, title = album.orEmpty()) },
            musicVideoType = if (isSong) MUSIC_VIDEO_TYPE_ATV else "MUSIC_VIDEO_TYPE_OMV",
        )

    /** Playlist name in Vegas: liked songs as a list are «Me gusta de Spotify». */
    fun targetName(c: SourceCollection, platform: String, likedPrefix: String): String =
        if (c.kind == CollectionKind.LIKED) "$likedPrefix ${platform.substringBefore(" +")}" else c.name

    /**
     * Writes [plan]. [likedAsPlaylist] turns liked songs into a playlist instead of marking them.
     * Collections whose index is in [mergeInto] are added to the existing playlist with the same name.
     */
    suspend fun write(
        database: MusicDatabase,
        plan: ImportPlan,
        platform: String,
        likedPrefix: String,
        likedAsPlaylist: Boolean,
        mergeInto: Set<String>,
    ): ImportReport {
        val existing = database.playlistsByNameAsc().first().map { it.playlist }
        val takenNames = existing.mapTo(HashSet()) { it.name.lowercase() }
        var playlists = 0
        var songs = 0
        var liked = 0
        var duplicates = 0
        val now = LocalDateTime.now()
        val likedRefs = database.likedSongsByCreateDateAsc().first().map { it.toSongRef() }.toMutableList()
        plan.collections.forEach { planned ->
            if (planned.songs.isEmpty()) return@forEach
            database.withTransaction {
                if (planned.source.kind == CollectionKind.LIKED && !likedAsPlaylist) {
                    // Already liked, also as another upload of the same song: left as it is.
                    val fresh = ImportDedup.onlyNew(planned.songs, likedRefs) { it.second.toSongRef() }
                    duplicates += planned.songs.size - fresh.size
                    fresh.forEachIndexed { i, (track, c) ->
                        insert(c.toMediaMetadata())
                        val song = getSongByIdBlocking(c.videoId)?.song ?: return@forEachIndexed
                        val date = track.addedAtMs?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
                            ?: now.minusSeconds(i.toLong())
                        if (!song.liked) {
                            update(song.copy(liked = true, likedDate = date, inLibrary = song.inLibrary ?: now))
                            likedRefs += c.toSongRef()
                            liked++
                        }
                    }
                    songs += fresh.size
                } else {
                    val name = targetName(planned.source, platform, likedPrefix)
                    val target = existing.firstOrNull { it.name.equals(name, ignoreCase = true) && it.isEditable && name in mergeInto }
                    val playlistId = target?.id ?: PlaylistEntity(
                        name = uniqueName(name, takenNames).also { takenNames += it.lowercase() },
                        bookmarkedAt = now,
                        isEditable = true,
                    ).also { insert(it) }.id
                    // Songs already in the list, also as another upload of the same song, are skipped.
                    val present = if (target != null) playlistSongs(playlistId, Int.MAX_VALUE, 0).map { it.song.toSongRef() } else emptyList()
                    val fresh = ImportDedup.onlyNew(planned.songs, present) { it.second.toSongRef() }
                    duplicates += planned.songs.size - fresh.size
                    var position = nextPlaylistSongPosition(playlistId)
                    fresh.forEach { (_, c) ->
                        insert(c.toMediaMetadata())
                        insert(PlaylistSongMap(songId = c.videoId, playlistId = playlistId, position = position++))
                        if (getSongByIdBlocking(c.videoId)?.song?.inLibrary == null) inLibrary(c.videoId, now)
                    }
                    songs += fresh.size
                    playlists++
                }
            }
        }
        return ImportReport(playlists, songs, liked, plan.missing, duplicates)
    }

    private fun Song.toSongRef() = SongRef(id, song.title, orderedArtists.firstOrNull()?.name, song.duration.takeIf { it > 0 })

    fun uniqueName(name: String, taken: Set<String>): String {
        if (name.lowercase() !in taken) return name
        var n = 2
        while ("$name ($n)".lowercase() in taken) n++
        return "$name ($n)"
    }
}

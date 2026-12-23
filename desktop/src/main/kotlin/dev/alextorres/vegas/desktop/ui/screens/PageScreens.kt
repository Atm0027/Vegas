/**
 * Vegas desktop: album, artist and YouTube playlist pages.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.filterExplicit
import com.metrolist.innertube.models.filterPodcasts
import com.metrolist.innertube.models.filterVideoSongs
import dev.alextorres.vegas.desktop.playback.toTrack
import dev.alextorres.vegas.desktop.recents.PlaySource
import dev.alextorres.vegas.desktop.recents.SourceKind
import dev.alextorres.vegas.desktop.ui.Strings

/** Space around a page; the search field above already leaves room at the top. */
val PagePadding = PaddingValues(start = 26.dp, end = 26.dp, top = 8.dp, bottom = 16.dp)

@Composable
fun AlbumScreen(browseId: String) {
    val deps = LocalVegas.current
    val (load, retry) = rememberLoad(browseId) { YouTube.album(browseId) }
    LoadContent(load, retry) { page ->
        val tracks = page.songs.map { it.toTrack().copy(album = page.album.title, thumbnailUrl = it.thumbnail.ifBlank { page.album.thumbnail }) }
        val artists = page.album.artists?.joinToString(", ") { it.name }
        val source = PlaySource(SourceKind.ALBUM, browseId, page.album.title, artists, page.album.thumbnail)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding) {
            item {
                PageHeader(
                    source = source,
                    tracks = tracks,
                    kind = Strings.ALBUM,
                    subtitle = listOfNotNull(artists, page.album.year?.toString(), Strings.songCount(tracks.size)).joinToString(" · "),
                    actions = { OutlinedButton(onClick = { deps.addToPlaylist(tracks) }) { Text(Strings.ADD_TO_PLAYLIST) } },
                )
                SongTableHeader()
            }
            itemsIndexed(tracks) { i, t -> SongRow(t, number = i + 1, onPlay = { deps.play(tracks, i, source) }) }
        }
    }
}

@Composable
fun ArtistScreen(browseId: String) {
    val deps = LocalVegas.current
    val prefs by deps.settings.flow.collectAsState()
    val (load, retry) = rememberLoad(browseId) { YouTube.artist(browseId) }
    LoadContent(load, retry) { page ->
        val sections = page.sections.map { it.title to it.items.filterPodcasts().filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs) }.filter { it.second.isNotEmpty() }
        val topSongs = sections.firstOrNull { (_, items) -> items.all { it is SongItem } }
        val tracks = topSongs?.second?.filterIsInstance<SongItem>().orEmpty().map { it.toTrack() }
        val source = PlaySource(SourceKind.ARTIST, browseId, page.artist.title, thumbnailUrl = page.artist.thumbnail)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding) {
            item { PageHeader(source, tracks, Strings.ARTIST, page.monthlyListenerCount ?: page.subscriberCountText) }
            sections.forEach { (title, items) ->
                if (items.all { it is SongItem }) {
                    item { SectionTitle(title) }
                    val songTracks = items.filterIsInstance<SongItem>().map { it.toTrack() }
                    itemsIndexed(songTracks) { i, t -> SongRow(t, onPlay = { deps.play(songTracks, i, source) }) }
                } else {
                    item { ItemRow(title, items) }
                }
            }
        }
    }
}

@Composable
fun OnlinePlaylistScreen(id: String) {
    val deps = LocalVegas.current
    val prefs by deps.settings.flow.collectAsState()
    val (load, retry) = rememberLoad(id) { YouTube.playlist(id) }
    LoadContent(load, retry) { page ->
        val tracks = page.songs.filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs).map { it.toTrack() }
        val source = PlaySource(SourceKind.ONLINE_PLAYLIST, id, page.playlist.title, page.playlist.author?.name, page.playlist.thumbnail)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding) {
            item {
                PageHeader(
                    source = source,
                    tracks = tracks,
                    kind = Strings.ONLINE_PLAYLIST,
                    subtitle = listOfNotNull(page.playlist.author?.name, Strings.songCount(tracks.size)).joinToString(" · "),
                    actions = { OutlinedButton(onClick = { deps.addToPlaylist(tracks) }) { Text(Strings.ADD_TO_PLAYLIST) } },
                )
                SongTableHeader()
            }
            itemsIndexed(tracks) { i, t -> SongRow(t, number = i + 1, onPlay = { deps.play(tracks, i, source) }) }
        }
    }
}

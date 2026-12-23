/**
 * Vegas desktop: a greeting, quick access to what gets played most and YouTube Music's home, without
 * podcasts (as on the phone).
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.filterExplicit
import com.metrolist.innertube.models.filterPodcasts
import com.metrolist.innertube.models.filterVideoSongs
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.playback.toTrack
import dev.alextorres.vegas.desktop.recents.PlaySource
import dev.alextorres.vegas.desktop.recents.SourceKind
import dev.alextorres.vegas.desktop.recents.quickAccess
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.LocalWideContent
import dev.alextorres.vegas.desktop.ui.Screen
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.theme.highlight
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
fun HomeScreen() {
    val deps = LocalVegas.current
    val prefs by deps.settings.flow.collectAsState()
    val (load, retry) = rememberLoad(prefs.hideExplicit to prefs.hideVideoSongs) {
        YouTube.home().map { page ->
            page.sections.map { it.title to it.items.filterPodcasts().filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs) }.filter { it.second.isNotEmpty() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PagePadding) {
        item {
            Text(
                remember { Strings.greeting(LocalTime.now().hour) },
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            QuickAccess()
        }
        when (load) {
            is Load.Done -> items(load.value) { (title, items) -> ItemRow(title, items) }
            // The tiles above stay usable while the rest loads, or without a connection.
            else -> item { Box(Modifier.fillMaxWidth().height(280.dp)) { LoadContent(load, retry) {} } }
        }
    }
}

@Composable
private fun QuickAccess() {
    val deps = LocalVegas.current
    val scope = rememberCoroutineScope()
    val playlists by remember { deps.library.playlists() }.collectAsState(null)
    val recents by deps.recents.flow.collectAsState()
    var starting by remember { mutableStateOf<PlaySource?>(null) }
    // Wait for the playlists, so that the tiles do not jump around on start.
    val tiles = quickAccess(recents, playlists ?: return, System.currentTimeMillis())
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        val columns = if (LocalWideContent.current) 3 else 2
        tiles.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { source ->
                    Tile(source, starting == source, Modifier.weight(1f), onOpen = { deps.navigator.open(source.screen()) }) {
                        if (starting == null) {
                            starting = source
                            scope.launch {
                                val tracks = runCatching { deps.tracksOf(source) }.getOrNull()
                                if (tracks.isNullOrEmpty()) deps.controller.notify(Strings.LOAD_ERROR) else deps.play(tracks, 0, source)
                                starting = null
                            }
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(source: PlaySource, starting: Boolean, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.highlight)
            .clickable(onClick = onOpen)
            .padding(8.dp),
    ) {
        Artwork(source.thumbnailUrl, Modifier.size(60.dp), if (source.kind == SourceKind.ARTIST) CircleShape else RoundedCornerShape(10.dp), px = 160)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(source.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(source.kind.label(), source.subtitle).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.padding(end = 4.dp).size(40.dp).clip(CircleShape).background(colors.primary).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            if (starting) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.onPrimary, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.PlayArrow, Strings.playItem(source.title), tint = colors.onPrimary)
            }
        }
    }
}

private fun SourceKind.label() =
    when (this) {
        SourceKind.PLAYLIST, SourceKind.ONLINE_PLAYLIST -> Strings.PLAYLIST
        SourceKind.ALBUM -> Strings.ALBUM
        SourceKind.ARTIST -> Strings.ARTIST
    }

private fun PlaySource.screen(): Screen =
    when (kind) {
        SourceKind.PLAYLIST -> Screen.LocalPlaylist(id)
        SourceKind.ALBUM -> Screen.Album(id)
        SourceKind.ARTIST -> Screen.Artist(id)
        SourceKind.ONLINE_PLAYLIST -> Screen.OnlinePlaylist(id)
    }

/** The songs behind a tile, the same ones that its page would play. */
private suspend fun VegasDeps.tracksOf(source: PlaySource): List<Track> {
    val prefs = settings.flow.value
    fun List<SongItem>.allowed() = filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs).map { it.toTrack() }
    return when (source.kind) {
        SourceKind.PLAYLIST -> library.entries(source.id).first().map { it.song.toTrack() }
        SourceKind.ALBUM -> YouTube.album(source.id).getOrThrow().let { page ->
            page.songs.map { it.toTrack().copy(album = page.album.title, thumbnailUrl = it.thumbnail.ifBlank { page.album.thumbnail }) }
        }
        SourceKind.ARTIST -> YouTube.artist(source.id).getOrThrow().sections
            .firstOrNull { s -> s.items.isNotEmpty() && s.items.all { it is SongItem } }
            ?.items?.filterIsInstance<SongItem>().orEmpty().allowed()
        SourceKind.ONLINE_PLAYLIST -> YouTube.playlist(source.id).getOrThrow().songs.allowed()
    }
}

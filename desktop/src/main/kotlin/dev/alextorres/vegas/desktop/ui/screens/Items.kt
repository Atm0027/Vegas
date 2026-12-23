/**
 * Vegas desktop: building blocks shared by the screens — song rows with their menu, item cards,
 * page headers and the load/error/retry pattern.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import dev.alextorres.vegas.desktop.db.Library
import dev.alextorres.vegas.desktop.offline.DownloadManager
import dev.alextorres.vegas.desktop.offline.OfflineLibrary
import dev.alextorres.vegas.desktop.playback.PlayerController
import dev.alextorres.vegas.desktop.playback.QueueOrigin
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.playback.toTrack
import dev.alextorres.vegas.desktop.recents.PlaySource
import dev.alextorres.vegas.desktop.recents.Recents
import dev.alextorres.vegas.desktop.recents.SourceKind
import dev.alextorres.vegas.desktop.settings.DesktopSettings
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.LocalNowPlaying
import dev.alextorres.vegas.desktop.ui.LocalWideContent
import dev.alextorres.vegas.desktop.ui.Navigator
import dev.alextorres.vegas.desktop.ui.Screen
import dev.alextorres.vegas.desktop.ui.SearchState
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.formatTime
import dev.alextorres.vegas.desktop.ui.theme.highlight
import kotlinx.coroutines.launch

/** Everything a screen needs, provided once from Main. */
class VegasDeps(
    val controller: PlayerController,
    val library: Library,
    val navigator: Navigator,
    val settings: DesktopSettings,
    /** Opens «Añadir a una lista…» for these tracks. */
    val addToPlaylist: (List<Track>) -> Unit,
    /** Home-network sync with the phone; null if the server could not start. */
    val sync: dev.alextorres.vegas.desktop.sync.SyncService? = null,
    val offline: OfflineLibrary,
    val downloads: DownloadManager,
    /** «Importar listas» from Spotify and other platforms. */
    val importer: dev.alextorres.vegas.desktop.importer.DesktopImport,
    /** What gets played most, for the tiles on Inicio. */
    val recents: Recents,
    val search: SearchState = SearchState(),
    val openEqualizer: () -> Unit = {},
)

/** Plays [tracks] as part of [source], which counts for the quick access tiles. */
fun VegasDeps.play(tracks: List<Track>, index: Int, source: PlaySource, shuffle: Boolean = false) {
    if (tracks.isEmpty()) return
    val origin = if (source.kind == SourceKind.PLAYLIST) QueueOrigin(source.id, source.title) else null
    controller.playQueue(tracks, index, shuffle, origin)
    recents.played(source)
}

val LocalVegas = compositionLocalOf<VegasDeps> { error("VegasDeps not provided") }

sealed interface Load<out T> {
    data object Loading : Load<Nothing>

    data class Done<T>(val value: T) : Load<T>

    data object Failed : Load<Nothing>
}

/** Runs [block] for [key]; the returned retry() runs it again. */
@Composable
fun <T> rememberLoad(key: Any?, block: suspend () -> Result<T>): Pair<Load<T>, () -> Unit> {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var state by remember(key) { mutableStateOf<Load<T>>(Load.Loading) }
    LaunchedEffect(key, attempt) {
        state = Load.Loading
        state = block().fold({ Load.Done(it) }, { Load.Failed })
    }
    return state to { attempt++ }
}

@Composable
fun <T> LoadContent(load: Load<T>, retry: () -> Unit, content: @Composable (T) -> Unit) {
    when (load) {
        Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        Load.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Strings.LOAD_ERROR)
                Spacer(Modifier.height(12.dp))
                Button(onClick = retry) { Text(Strings.RETRY) }
            }
        }
        is Load.Done -> content(load.value)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(vertical = 12.dp))
}

/** Column titles for [SongRow]s with a number. */
@Composable
fun SongTableHeader(handle: Boolean = false) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelLarge
    Column(Modifier.padding(top = 12.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", style = style, color = color, textAlign = TextAlign.Center, modifier = Modifier.width(NUMBER_WIDTH))
            Spacer(Modifier.width(12.dp))
            Text(Strings.COLUMN_TITLE, style = style, color = color, modifier = Modifier.weight(1f))
            // The rows have the artwork here.
            Spacer(Modifier.width(ARTWORK_SIZE))
            if (LocalWideContent.current) Text(Strings.COLUMN_ALBUM, style = style, color = color, modifier = Modifier.weight(ALBUM_WEIGHT).padding(end = 12.dp))
            Text(Strings.COLUMN_TIME, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.width(MARK_WIDTH + TIME_WIDTH))
            Spacer(Modifier.width(if (handle) MENU_WIDTH + HANDLE_WIDTH else MENU_WIDTH))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
    }
}

private val NUMBER_WIDTH = 36.dp
private val ARTWORK_SIZE = 46.dp
private val MARK_WIDTH = 40.dp
private val TIME_WIDTH = 56.dp
private val MENU_WIDTH = 48.dp
val HANDLE_WIDTH = 40.dp
private const val ALBUM_WEIGHT = 0.6f

/** One song in a list: click plays, right click or ⋯ opens the menu. The song that plays is highlighted. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    /** Position in the list; with it the row lines up with [SongTableHeader]. */
    number: Int? = null,
    extraMenu: (@Composable (close: () -> Unit) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val deps = LocalVegas.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val downloaded = track.id in deps.offline.downloadedIds.collectAsState().value
    val downloads by deps.downloads.state.collectAsState()
    val current = LocalNowPlaying.current.id == track.id
    val albumColumn = number != null && LocalWideContent.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (current) colors.highlight else Color.Transparent)
            .onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { menu = true }
            .clickable(onClick = onPlay)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        if (number != null) {
            Box(Modifier.width(NUMBER_WIDTH), contentAlignment = Alignment.Center) {
                if (current) {
                    Icon(Icons.Rounded.Equalizer, Strings.NOW_PLAYING, Modifier.size(22.dp), tint = colors.primary)
                } else {
                    Text("$number", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
            Spacer(Modifier.width(12.dp))
        }
        Artwork(track.thumbnailUrl, Modifier.size(ARTWORK_SIZE), px = 120)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (current) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(track.artists.takeIf { it.isNotBlank() }, track.album.takeUnless { albumColumn }).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (albumColumn) {
            Text(
                track.album.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(ALBUM_WEIGHT).padding(end = 12.dp),
            )
        }
        Box(Modifier.width(MARK_WIDTH), contentAlignment = Alignment.Center) {
            DownloadMark(downloaded, downloads.progress[track.id], track.id in downloads.queued)
        }
        Text(
            track.durationMs?.let(::formatTime).orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(TIME_WIDTH),
        )
        trailing?.invoke()
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, Strings.MORE_OPTIONS) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(Strings.PLAY_NEXT) }, onClick = { deps.controller.playNext(track); menu = false })
                DropdownMenuItem(text = { Text(Strings.ADD_TO_QUEUE) }, onClick = { deps.controller.addToQueue(track); menu = false })
                DropdownMenuItem(text = { Text(Strings.ADD_TO_PLAYLIST) }, onClick = { deps.addToPlaylist(listOf(track)); menu = false })
                if (downloaded) {
                    DropdownMenuItem(text = { Text(Strings.DELETE_DOWNLOAD) }, onClick = {
                        menu = false
                        scope.launch { deps.offline.deleteDownload(track.id)?.let { deps.controller.notify(Strings.willRedownload(it)) } }
                    })
                } else if (track.id !in downloads.queued) {
                    DropdownMenuItem(text = { Text(Strings.DOWNLOAD) }, onClick = {
                        menu = false
                        scope.launch { deps.offline.request(listOf(track)) }
                    })
                }
                extraMenu?.invoke { menu = false }
            }
        }
    }
}

/** Downloaded, downloading (with progress) or waiting; nothing for songs that are not offline. */
@Composable
private fun DownloadMark(downloaded: Boolean, progress: Float?, queued: Boolean) {
    val m = Modifier.size(18.dp)
    when {
        downloaded -> Icon(Icons.Rounded.DownloadDone, Strings.DOWNLOADED, m, tint = MaterialTheme.colorScheme.primary)
        progress != null -> CircularProgressIndicator(progress = { progress }, modifier = m, strokeWidth = 2.dp)
        queued -> Icon(Icons.Rounded.Download, Strings.QUEUED, m, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One of a few choices; the chosen one takes the accent colour. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = colors.onSurface,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
        ),
    )
}

/** Square card for albums, playlists and songs; round for artists. */
@Composable
fun ItemCard(item: YTItem, onClick: () -> Unit) {
    val round = item is ArtistItem
    Column(Modifier.width(160.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(bottom = 8.dp)) {
        Artwork(item.thumbnail, Modifier.size(160.dp), if (round) CircleShape else RoundedCornerShape(16.dp), px = 320)
        Spacer(Modifier.height(8.dp))
        Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        subtitleOf(item)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun subtitleOf(item: YTItem): String? =
    when (item) {
        is SongItem -> item.artists.joinToString(", ") { it.name }
        is AlbumItem -> listOfNotNull(item.artists?.joinToString(", ") { it.name }, item.year?.toString()).joinToString(" • ")
        is PlaylistItem -> item.author?.name
        else -> null
    }?.takeIf { it.isNotBlank() }

/** What clicking an item does everywhere: songs play the visible songs from that one, the rest open their page. */
fun VegasDeps.open(item: YTItem, siblings: List<YTItem>) {
    when (item) {
        is SongItem -> {
            val songs = siblings.filterIsInstance<SongItem>()
            controller.playQueue(songs.map { it.toTrack() }, songs.indexOf(item).coerceAtLeast(0))
        }
        is AlbumItem -> navigator.open(Screen.Album(item.browseId))
        is ArtistItem -> navigator.open(Screen.Artist(item.id))
        is PlaylistItem -> navigator.open(Screen.OnlinePlaylist(item.id))
        else -> Unit
    }
}

@Composable
fun ItemRow(title: String, items: List<YTItem>) {
    val deps = LocalVegas.current
    Column {
        SectionTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            items(items, key = { it.id }) { item -> ItemCard(item) { deps.open(item, items) } }
        }
    }
}

/** Large artwork, title, details and Play / Shuffle, as on the phone's album and playlist pages. */
@Composable
fun PageHeader(
    source: PlaySource,
    tracks: List<Track>,
    /** Small text over the title: what this page is. */
    kind: String,
    subtitle: String?,
    actions: @Composable () -> Unit = {},
) {
    val deps = LocalVegas.current
    val art = if (LocalWideContent.current) 204.dp else 148.dp
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Artwork(source.thumbnailUrl, Modifier.size(art), if (source.kind == SourceKind.ARTIST) CircleShape else RoundedCornerShape(24.dp), px = 544)
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            Text(kind, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                source.title,
                style = if (source.title.length > 28) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { deps.play(tracks, 0, source) },
                    enabled = tracks.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.PLAY)
                }
                Button(
                    onClick = { deps.play(tracks, tracks.indices.random(), source, shuffle = true) },
                    enabled = tracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.highlight, MaterialTheme.colorScheme.onSurface),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.SHUFFLE)
                }
                actions()
            }
        }
    }
}

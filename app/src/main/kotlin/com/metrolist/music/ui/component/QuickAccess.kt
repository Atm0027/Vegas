/**
 * Vegas: shortcut tiles at the top of the home screen, each with its own play button.
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.PodcastItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.music.R
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.constants.ArtistSongSortType
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.playback.queues.LocalAlbumRadio
import com.metrolist.music.playback.queues.Queue
import com.metrolist.music.playback.queues.YouTubePlaylistQueue
import com.metrolist.music.playback.queues.YouTubeQueue
import com.metrolist.music.ui.theme.LocalBackdrop
import com.metrolist.music.ui.utils.resize
import kotlinx.coroutines.flow.first

private val TileHeight = 56.dp
private val TileGap = 8.dp
private val TileShape = RoundedCornerShape(14.dp)

/** The random tile closes the second page, or the last one when there are fewer shortcuts. */
internal fun quickAccessSlots(items: Int, perPage: Int): List<Int?> {
    val random = minOf(items, perPage * 2 - 1)
    return List(items) { it }.let { it.take(random) + listOf(null) + it.drop(random) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickAccessGrid(
    items: List<YTItem>,
    columns: Int,
    rows: Int,
    activeIds: List<String?>,
    pinnedIds: Set<String>,
    loadingId: String?,
    isRandomizing: Boolean,
    onOpen: (YTItem) -> Unit,
    onPlay: (YTItem) -> Unit,
    onLongClick: (YTItem) -> Unit,
    onRandom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val perPage = columns * rows
    val slots = quickAccessSlots(items.size, perPage)
    val pages = slots.chunked(perPage)
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val visibleRows = if (pages.size > 1) rows else (slots.size + columns - 1) / columns

    Column(modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 16.dp,
            verticalAlignment = Alignment.Top,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(TileHeight * visibleRows + TileGap * (visibleRows - 1)),
        ) { page ->
            Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
                pages.getOrNull(page).orEmpty().chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                        row.forEach { slot ->
                            Box(Modifier.weight(1f)) {
                                if (slot == null) {
                                    RandomTile(isRandomizing, onRandom)
                                } else {
                                    val item = items[slot]
                                    QuickAccessTile(
                                        item = item,
                                        isActive = item.id in activeIds,
                                        isPinned = item.id in pinnedIds,
                                        isLoading = item.id == loadingId,
                                        onOpen = { onOpen(item) },
                                        onPlay = { onPlay(item) },
                                        onLongClick = { onLongClick(item) },
                                    )
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        if (pages.size > 1) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp),
            ) {
                repeat(pages.size) { index ->
                    val color =
                        if (pagerState.currentPage == index) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        }
                    Box(
                        Modifier
                            .padding(4.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickAccessTile(
    item: YTItem,
    isActive: Boolean,
    isPinned: Boolean,
    isLoading: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(TileHeight)
                .clip(TileShape)
                .background(LocalBackdrop.current.tile)
                .combinedClickable(onClick = onOpen, onLongClick = onLongClick),
    ) {
        Box(Modifier.padding(start = 6.dp)) {
            ItemThumbnail(
                thumbnailUrl = item.thumbnail?.resize(200, 200),
                isActive = false,
                isPlaying = false,
                shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(9.dp),
                modifier = Modifier.size(44.dp),
            )
            if (isPinned) {
                Icon(
                    painter = painterResource(R.drawable.ic_push_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(16.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .padding(3.dp),
                )
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
        )
        // The whole right end of the tile reacts, not only the small circle.
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.play), onClick = onPlay)
                    .padding(start = 4.dp, end = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = stringResource(R.string.play_item, item.title),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RandomTile(
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(TileHeight)
                .clip(TileShape)
                .background(LocalBackdrop.current.tile)
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .padding(start = 6.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            if (isLoading) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.something_random),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/**
 * What to play for an album, artist or playlist, or null when nothing could be loaded.
 * Songs and episodes are left to the caller, who already knows how to play them.
 */
suspend fun quickAccessQueue(
    item: YTItem,
    database: MusicDatabase,
    isLocalPlaylist: Boolean,
): Queue? =
    when (item) {
        is AlbumItem -> {
            var album = database.albumWithSongs(item.id).first()
            if (album?.songs.isNullOrEmpty()) {
                val page = YouTube.album(item.id).getOrThrow()
                database.withTransaction { insert(page) }
                album = database.albumWithSongs(item.id).first()
            }
            album?.takeIf { it.songs.isNotEmpty() }?.let { LocalAlbumRadio(it) }
        }

        is ArtistItem -> {
            val artist = YouTube.artist(item.id).getOrNull()?.artist
            val endpoint = artist?.playEndpoint ?: artist?.shuffleEndpoint ?: artist?.radioEndpoint
            if (endpoint != null) {
                YouTubeQueue(endpoint)
            } else {
                database
                    .artistSongs(item.id, ArtistSongSortType.CREATE_DATE, true)
                    .first()
                    .takeIf { it.isNotEmpty() }
                    ?.let { songs -> ListQueue(title = item.title, items = songs.map { it.toMediaItem() }) }
            }
        }

        is PlaylistItem ->
            if (isLocalPlaylist) {
                database
                    .playlistSongs(item.id)
                    .first()
                    .takeIf { it.isNotEmpty() }
                    ?.let { songs -> ListQueue(title = item.title, items = songs.map { it.song.toMediaItem() }) }
            } else {
                YouTubePlaylistQueue(playlistId = item.id, playlistTitle = item.title)
            }

        is PodcastItem, is SongItem, is EpisodeItem -> null
    }

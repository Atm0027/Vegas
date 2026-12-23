/**
 * Vegas desktop: the full player — large artwork on the left, lyrics or the reorderable queue on the
 * right. The controls are the player bar's, which stays visible below.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.lyrics.LyricsState
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.theme.highlight
import dev.alextorres.vegas.desktop.ui.theme.panel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun FullPlayer(
    state: PlayerUiState,
    actions: PlayerActions,
    tab: PlayerTab,
    onTab: (PlayerTab) -> Unit,
    lyrics: LyricsState,
    onRetryLyrics: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.current ?: return
    Row(
        modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(64.dp),
    ) {
        BoxWithConstraints(Modifier.weight(0.42f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            // The title and artist need about 110 dp under the artwork.
            val side = minOf(maxWidth, maxHeight - 110.dp, 560.dp)
            Column(Modifier.width(side)) {
                Artwork(
                    track.thumbnailUrl,
                    Modifier.size(side).shadow(24.dp, RoundedCornerShape(28.dp)),
                    RoundedCornerShape(28.dp),
                    px = 1080,
                )
                Text(
                    track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 20.dp),
                )
                Text(
                    listOfNotNull(track.artists.takeIf { it.isNotBlank() }, track.album).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(Modifier.weight(0.58f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Tabs(tab, onTab)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.ExpandMore, Strings.CLOSE_PLAYER) }
            }
            when (tab) {
                PlayerTab.LYRICS -> LyricsView(lyrics, state.positionMs, actions.seekTo, onRetryLyrics, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp))
                PlayerTab.QUEUE -> QueueList(state, actions, Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp))
            }
        }
    }
}

@Composable
private fun Tabs(selected: PlayerTab, onSelect: (PlayerTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.background(colors.panel, CircleShape)) {
        PlayerTab.entries.forEach { tab ->
            Text(
                tab.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (tab == selected) colors.onPrimary else colors.onSurface,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (tab == selected) colors.primary else Color.Transparent)
                    .selectable(tab == selected, role = Role.Tab) { onSelect(tab) }
                    .padding(horizontal = 22.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
private fun QueueList(state: PlayerUiState, actions: PlayerActions, modifier: Modifier) {
    val items = remember(state.queue) { state.queue.withKeys() }
    var local by remember(items) { mutableStateOf(items) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragTo by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        local = local.toMutableList().apply { add(to.index, removeAt(from.index)) }
        if (dragFrom == null) dragFrom = from.index
        dragTo = to.index
    }
    LaunchedEffect(reorder.isAnyItemDragging) {
        if (!reorder.isAnyItemDragging) {
            val from = dragFrom
            val to = dragTo
            if (from != null && to != null && from != to) actions.moveInQueue(from, to)
            dragFrom = null
            dragTo = null
        }
    }
    LaunchedEffect(state.index) { if (state.index >= 0) listState.animateScrollToItem(state.index) }

    LazyColumn(state = listState, modifier = modifier) {
        itemsIndexed(local, key = { _, item -> item.first }) { index, (key, track) ->
            ReorderableItem(reorder, key = key) {
                QueueRow(
                    track = track,
                    current = key == items.getOrNull(state.index)?.first,
                    onClick = { actions.playAt(index) },
                    onRemove = { actions.removeFromQueue(index) },
                    handle = Modifier.draggableHandle(),
                )
            }
        }
    }
}

/** Stable keys even when the same song is queued twice. */
private fun List<Track>.withKeys(): List<Pair<String, Track>> {
    val seen = HashMap<String, Int>()
    return map { t ->
        val n = seen.merge(t.id, 1, Int::plus)!!
        "${t.id}#$n" to t
    }
}

@Composable
private fun QueueRow(track: Track, current: Boolean, onClick: () -> Unit, onRemove: () -> Unit, handle: Modifier) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) MaterialTheme.colorScheme.highlight else Color.Transparent),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(onClick = onClick).padding(8.dp),
        ) {
            Artwork(track.thumbnailUrl, Modifier.size(44.dp), px = 120)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    track.artists,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!current) {
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, Strings.REMOVE_FROM_QUEUE) }
            }
            Icon(Icons.Rounded.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = handle.padding(8.dp))
        }
    }
}

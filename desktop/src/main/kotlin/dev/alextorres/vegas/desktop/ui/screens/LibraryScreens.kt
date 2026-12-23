/**
 * Vegas desktop: the library (own playlists, pinned first, drag to reorder, grid or list) and a
 * playlist's page (play, shuffle, drag to reorder with Ctrl+Z, «Quitar de la lista», download, rename,
 * pin, delete).
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.db.EntryWithSong
import dev.alextorres.vegas.desktop.db.PlaylistSummary
import dev.alextorres.vegas.desktop.recents.PlaySource
import dev.alextorres.vegas.desktop.recents.SourceKind
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.Screen
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.dialogs.TextInputDialog
import dev.alextorres.vegas.desktop.ui.formatLength
import dev.alextorres.vegas.desktop.ui.matches
import dev.alextorres.vegas.desktop.ui.typingField
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun LibraryScreen() {
    val deps = LocalVegas.current
    val scope = rememberCoroutineScope()
    val playlists by remember { deps.library.playlists() }.collectAsState(null)
    var grid by rememberSaveable { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(PagePadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.PLAYLISTS, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { deps.navigator.open(Screen.Import) }) { Text(Strings.IMPORT_PLAYLISTS) }
                IconButton(onClick = { grid = !grid }) {
                    Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (grid) Strings.LIST else Strings.GRID)
                }
            }
            val list = playlists ?: return@Column
            if (list.isEmpty()) {
                Text(Strings.EMPTY_LIBRARY, modifier = Modifier.padding(vertical = 24.dp))
            } else {
                ReorderablePlaylists(list, grid, onOpen = { deps.navigator.open(Screen.LocalPlaylist(it.id)) }) { ordered ->
                    scope.launch { deps.library.reorderPlaylists(ordered.map { it.id }) }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text(Strings.NEW_PLAYLIST) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
        )
    }
    if (creating) {
        TextInputDialog(Strings.NEW_PLAYLIST, "", Strings.CREATE, onDismiss = { creating = false }) { name ->
            scope.launch { deps.library.createPlaylist(name) }
            creating = false
        }
    }
}

/** Pinned playlists stay on top: dragging only reorders within the pinned or the unpinned group. */
@Composable
private fun ReorderablePlaylists(
    playlists: List<PlaylistSummary>,
    grid: Boolean,
    onOpen: (PlaylistSummary) -> Unit,
    onReordered: (List<PlaylistSummary>) -> Unit,
) {
    var local by remember(playlists) { mutableStateOf(playlists) }
    var dragged by remember { mutableStateOf(false) }
    val move: (Int, Int) -> Unit = { from, to ->
        if (local[from].pinned == local[to].pinned) {
            local = local.toMutableList().apply { add(to, removeAt(from)) }
            dragged = true
        }
    }
    if (grid) {
        val state = rememberLazyGridState()
        val reorder = rememberReorderableLazyGridState(state) { from, to -> move(from.index, to.index) }
        LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && dragged) { dragged = false; onReordered(local) } }
        LazyVerticalGrid(GridCells.Adaptive(176.dp), state = state, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(local, key = { it.id }) { p ->
                ReorderableItem(reorder, key = p.id) {
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).longPressDraggableHandle().clickable { onOpen(p) }.padding(8.dp),
                    ) {
                        Artwork(p.thumbnailUrl, Modifier.size(160.dp), RoundedCornerShape(12.dp), px = 320)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            if (p.pinned) Icon(Icons.Rounded.PushPin, null, Modifier.size(14.dp).padding(end = 2.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(Strings.songCount(p.songCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    } else {
        val state = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(state) { from, to -> move(from.index, to.index) }
        LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && dragged) { dragged = false; onReordered(local) } }
        LazyColumn(state = state, contentPadding = PaddingValues(bottom = 96.dp)) {
            itemsIndexed(local, key = { _, p -> p.id }) { _, p ->
                ReorderableItem(reorder, key = p.id) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(p) }.padding(8.dp),
                    ) {
                        Artwork(p.thumbnailUrl, Modifier.size(56.dp), px = 160)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge)
                            Text(Strings.songCount(p.songCount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (p.pinned) Icon(Icons.Rounded.PushPin, Strings.PIN, tint = MaterialTheme.colorScheme.primary)
                        Icon(Icons.Rounded.DragHandle, null, Modifier.draggableHandle().padding(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun LocalPlaylistScreen(id: String) {
    val deps = LocalVegas.current
    val scope = rememberCoroutineScope()
    val playlist by remember { deps.library.playlists() }.collectAsState(null)
    val summary = playlist?.firstOrNull { it.id == id }
    val entries by remember(id) { deps.library.entries(id) }.collectAsState(null)
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var unmarking by remember { mutableStateOf(false) }
    val offline by deps.offline.offlinePlaylists.collectAsState()
    val downloadedIds by deps.offline.downloadedIds.collectAsState()
    /** Last drag: (entry, index it came from) — Ctrl+Z puts it back. */
    var lastMove by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    if (playlist != null && summary == null) {
        LaunchedEffect(Unit) { deps.navigator.back() }
        return
    }
    val rows = entries ?: return
    val name = summary?.name ?: return
    val tracks = remember(rows) { rows.map { it.song.toTrack() } }
    val source = PlaySource(SourceKind.PLAYLIST, id, name, Strings.songCount(rows.size), summary.thumbnailUrl ?: rows.firstOrNull()?.song?.thumbnailUrl)
    /** Null while the filter is closed. */
    var filter by remember { mutableStateOf<String?>(null) }

    var local by remember(rows) { mutableStateOf(rows) }
    var dragFrom by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var dragTo by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        // Index 0 is the header; entries start at 1.
        val f = from.index - 1
        val t = to.index - 1
        if (f < 0 || t < 0) return@rememberReorderableLazyListState
        if (dragFrom == null) dragFrom = local[f].entryId to f
        local = local.toMutableList().apply { add(t, removeAt(f)) }
        dragTo = t
    }
    LaunchedEffect(reorder.isAnyItemDragging) {
        if (!reorder.isAnyItemDragging) {
            val from = dragFrom
            val to = dragTo
            if (from != null && to != null && from.second != to) {
                deps.library.moveEntry(id, from.first, to)
                lastMove = from
            }
            dragFrom = null
            dragTo = null
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PagePadding,
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                val undo = lastMove
                if (e.type == KeyEventType.KeyDown && e.isCtrlPressed && e.key == Key.Z && undo != null) {
                    scope.launch { deps.library.moveEntry(id, undo.first, undo.second) }
                    lastMove = null
                    true
                } else {
                    false
                }
            },
    ) {
        item {
            val marked = id in offline
            val songIds = remember(rows) { rows.mapTo(HashSet()) { it.song.id } }
            val done = songIds.count { it in downloadedIds }
            val length = tracks.takeIf { t -> t.isNotEmpty() && t.all { it.durationMs != null } }?.sumOf { it.durationMs!! }
            val download = when {
                !marked -> null
                done < songIds.size -> Strings.downloading(done, songIds.size)
                else -> Strings.DOWNLOADED
            }
            PageHeader(
                source = source,
                tracks = tracks,
                kind = if (summary.pinned) Strings.PINNED_PLAYLIST else Strings.PLAYLIST,
                subtitle = listOfNotNull(Strings.songCount(rows.size), length?.let(::formatLength), download).joinToString(" · "),
            ) {
                IconButton(onClick = { filter = if (filter == null) "" else null }, enabled = rows.isNotEmpty()) {
                    Icon(Icons.Rounded.Search, Strings.FILTER_PLAYLIST)
                }
                PlaylistMenu(
                    marked = marked,
                    pinned = summary.pinned,
                    onDownload = { if (marked) unmarking = true else scope.launch { deps.offline.markPlaylist(id) } },
                    onPin = { scope.launch { deps.library.setPinned(id, !summary.pinned) } },
                    onRename = { renaming = true },
                    onDelete = { deleting = true },
                )
            }
            filter?.let { FilterField(it, onChange = { q -> filter = q }, onClose = { filter = null; focus.requestFocus() }) }
            if (rows.isEmpty()) Text(Strings.EMPTY_PLAYLIST, Modifier.padding(vertical = 16.dp)) else SongTableHeader(handle = true)
        }
        val query = filter?.trim().orEmpty()
        if (query.isEmpty()) {
            itemsIndexed(local, key = { _, e -> e.entryId }) { index, entry ->
                ReorderableItem(reorder, key = entry.entryId) {
                    PlaylistEntryRow(
                        entry = entry,
                        number = index + 1,
                        onPlay = { deps.play(local.map { it.song.toTrack() }, index, source) },
                        onRemove = { scope.launch { deps.library.removeEntries(listOf(entry.entryId)) } },
                        handle = Modifier.draggableHandle(),
                    )
                }
            }
        } else {
            // Filtered songs keep their number and play the whole playlist from there; they cannot be dragged.
            val found = rows.withIndex().filter { (i, _) -> tracks[i].matches(query) }
            if (found.isEmpty()) item { Text(Strings.NO_RESULTS, Modifier.padding(16.dp)) }
            items(found, key = { it.value.entryId }) { (index, entry) ->
                PlaylistEntryRow(
                    entry = entry,
                    number = index + 1,
                    onPlay = { deps.play(tracks, index, source) },
                    onRemove = { scope.launch { deps.library.removeEntries(listOf(entry.entryId)) } },
                    handle = null,
                )
            }
        }
    }

    if (renaming) {
        TextInputDialog(Strings.RENAME, name, Strings.SAVE, onDismiss = { renaming = false }) { newName ->
            scope.launch { deps.library.rename(id, newName) }
            renaming = false
        }
    }
    if (unmarking) {
        var deleteFiles by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { unmarking = false },
            title = { Text(Strings.removeDownloadTitle(name)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { deleteFiles = !deleteFiles }) {
                        Checkbox(deleteFiles, onCheckedChange = null)
                        Text(Strings.DELETE_FILES_TOO, Modifier.padding(start = 8.dp))
                    }
                    Text(
                        Strings.DELETE_FILES_EXPLAIN,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    unmarking = false
                    scope.launch { deps.offline.unmarkPlaylist(id, deleteFiles) }
                }) { Text(Strings.REMOVE_DOWNLOAD) }
            },
            dismissButton = { TextButton(onClick = { unmarking = false }) { Text(Strings.CANCEL) } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(Strings.deleteConfirm(name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch { deps.library.delete(id) }
                }) { Text(Strings.DELETE, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(Strings.CANCEL) } },
        )
    }
}

@Composable
private fun PlaylistMenu(
    marked: Boolean,
    pinned: Boolean,
    onDownload: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(label: String, icon: ImageVector, color: Color = MaterialTheme.colorScheme.onSurface, action: () -> Unit) {
        DropdownMenuItem(
            text = { Text(label, color = color) },
            leadingIcon = { Icon(icon, null, tint = color) },
            onClick = {
                open = false
                action()
            },
        )
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreHoriz, Strings.MORE_OPTIONS) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Item(if (marked) Strings.REMOVE_DOWNLOAD else Strings.DOWNLOAD, if (marked) Icons.Rounded.DownloadDone else Icons.Rounded.Download, action = onDownload)
            Item(if (pinned) Strings.UNPIN else Strings.PIN, Icons.Rounded.PushPin, action = onPin)
            Item(Strings.RENAME, Icons.Rounded.Edit, action = onRename)
            Item(Strings.DELETE, Icons.Rounded.Delete, MaterialTheme.colorScheme.error, onDelete)
        }
    }
}

@Composable
private fun FilterField(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(Strings.FILTER_PLAYLIST) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, Strings.CLEAR) } },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .padding(top = 8.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .focusRequester(focus)
            .typingField()
            .onPreviewKeyEvent { e -> (e.key == Key.Escape && e.type == KeyEventType.KeyDown).also { if (it) onClose() } },
    )
}

@Composable
private fun PlaylistEntryRow(entry: EntryWithSong, number: Int, onPlay: () -> Unit, onRemove: () -> Unit, handle: Modifier?) {
    SongRow(
        track = entry.song.toTrack(),
        number = number,
        onPlay = onPlay,
        extraMenu = { close ->
            DropdownMenuItem(text = { Text(Strings.REMOVE_FROM_PLAYLIST) }, onClick = { onRemove(); close() })
        },
        trailing = {
            Box(Modifier.width(HANDLE_WIDTH), contentAlignment = Alignment.CenterEnd) {
                handle?.let { Icon(Icons.Rounded.DragHandle, null, it.padding(8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) }
            }
        },
    )
}

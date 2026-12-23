/**
 * Vegas desktop: the side panel — sections, the user's playlists and settings. Folded, it keeps only
 * the icons and the playlists' artwork.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.db.PlaylistSummary
import dev.alextorres.vegas.desktop.ui.theme.highlight
import dev.alextorres.vegas.desktop.ui.theme.panel

@Composable
fun Sidebar(
    destination: Destination,
    screen: Screen,
    playlists: List<PlaylistSummary>,
    collapsed: Boolean,
    /** Null when the window is too narrow to unfold it. */
    onToggle: (() -> Unit)?,
    onDestination: (Destination) -> Unit,
    onPlaylist: (PlaylistSummary) -> Unit,
    onNewPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val width by animateDpAsState(if (collapsed) 72.dp else 252.dp)
    val openPlaylist = (screen as? Screen.LocalPlaylist)?.id
    val selected = if (screen == Screen.Search) Destination.SEARCH else destination.takeIf { openPlaylist == null }
    Column(
        modifier.width(width).fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(colors.panel).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf(Destination.HOME, Destination.SEARCH, Destination.LIBRARY).forEach { d ->
            NavItem(d, d == selected, collapsed, Modifier.fillMaxWidth()) { onDestination(d) }
        }
        HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 6.dp), color = colors.onSurface.copy(alpha = 0.12f))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(40.dp)) {
            if (!collapsed) {
                Text(
                    Strings.YOUR_PLAYLISTS,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 14.dp),
                )
            }
            Box(if (collapsed) Modifier.fillMaxWidth() else Modifier, contentAlignment = Alignment.Center) {
                IconButton(onClick = onNewPlaylist, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, Strings.NEW_PLAYLIST) }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(playlists, key = { it.id }) { p -> PlaylistItem(p, p.id == openPlaylist, collapsed) { onPlaylist(p) } }
        }
        if (collapsed) {
            NavItem(Destination.SETTINGS, selected == Destination.SETTINGS, true, Modifier.fillMaxWidth()) { onDestination(Destination.SETTINGS) }
            onToggle?.let { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { FoldButton(true, it) } }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NavItem(Destination.SETTINGS, selected == Destination.SETTINGS, false, Modifier.weight(1f)) { onDestination(Destination.SETTINGS) }
                onToggle?.let { FoldButton(false, it) }
            }
        }
    }
}

@Composable
private fun FoldButton(collapsed: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        // The icon draws the panel on the right; ours is on the left.
        Icon(Icons.Outlined.ViewSidebar, if (collapsed) Strings.EXPAND_SIDEBAR else Strings.COLLAPSE_SIDEBAR, Modifier.size(20.dp).scale(-1f, 1f))
    }
}

@Composable
private fun NavItem(d: Destination, selected: Boolean, collapsed: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(14.dp),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) colors.highlight else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = if (collapsed) 0.dp else 14.dp),
    ) {
        Icon(if (selected) d.selectedIcon else d.icon, d.label.takeIf { collapsed }, Modifier.size(22.dp), tint = tint)
        if (!collapsed) Text(d.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = tint, maxLines = 1)
    }
}

@Composable
private fun PlaylistItem(p: PlaylistSummary, selected: Boolean, collapsed: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.highlight else Color.Transparent)
            .clickable(onClickLabel = p.name, onClick = onClick)
            .padding(horizontal = if (collapsed) 4.dp else 8.dp, vertical = 5.dp),
    ) {
        Artwork(p.thumbnailUrl, Modifier.size(40.dp), px = 120)
        if (!collapsed) {
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    p.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (selected) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(Strings.songCount(p.songCount), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
            if (p.pinned) Icon(Icons.Outlined.PushPin, Strings.PINNED_PLAYLIST, Modifier.padding(start = 6.dp).size(15.dp), tint = colors.onSurfaceVariant)
        }
    }
}

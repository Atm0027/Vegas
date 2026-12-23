/**
 * Vegas desktop: the bottom player — the song, transport controls with a draggable timeline, and
 * lyrics, queue, mini player, full screen and volume.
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.playback.RepeatMode
import dev.alextorres.vegas.desktop.playback.SleepState
import dev.alextorres.vegas.desktop.playback.Track
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.theme.highlight
import dev.alextorres.vegas.desktop.ui.theme.panel

enum class PlayerTab(val label: String) { LYRICS(Strings.LYRICS), QUEUE(Strings.QUEUE) }

/** What the bar can do besides controlling playback. */
class BarActions(
    val setVolume: (Float) -> Unit,
    val toggleMute: () -> Unit,
    /** Opens the full player on a tab, or closes it when that tab is already showing. Null: just open or close it. */
    val togglePlayer: (PlayerTab?) -> Unit,
    val openMini: () -> Unit,
    val toggleFullScreen: () -> Unit,
    val openSleepTimer: () -> Unit,
    val openEqualizer: () -> Unit,
)

@Composable
fun PlayerBar(
    state: PlayerUiState,
    actions: PlayerActions,
    bar: BarActions,
    volume: Float,
    /** The tab on screen; null when the full player is closed. */
    openTab: PlayerTab?,
    fullScreen: Boolean,
    sleep: SleepState,
    modifier: Modifier = Modifier,
) {
    val track = state.current ?: return
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.panel),
    ) {
        val narrow = maxWidth < 1080.dp
        // Without room for every button, the mini player and full screen go into «Más».
        val compact = maxWidth < 1240.dp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (narrow) 12.dp else 20.dp),
            modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 18.dp),
        ) {
            Song(track, Modifier.weight(1f)) { bar.togglePlayer(null) }
            Column(Modifier.width(if (narrow) 340.dp else 440.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Transport(state, actions)
                Timeline(state, actions.seekTo, Modifier.fillMaxWidth())
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                BarButton(Icons.Rounded.Lyrics, Strings.LYRICS, active = openTab == PlayerTab.LYRICS) { bar.togglePlayer(PlayerTab.LYRICS) }
                BarButton(Icons.AutoMirrored.Rounded.QueueMusic, Strings.QUEUE, active = openTab == PlayerTab.QUEUE) { bar.togglePlayer(PlayerTab.QUEUE) }
                val fullScreenIcon = if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen
                val fullScreenLabel = if (fullScreen) Strings.EXIT_FULL_SCREEN else Strings.FULL_SCREEN
                if (!compact) {
                    BarButton(Icons.Rounded.PictureInPictureAlt, Strings.MINI_PLAYER, onClick = bar.openMini)
                    BarButton(fullScreenIcon, fullScreenLabel, onClick = bar.toggleFullScreen)
                }
                MoreMenu(sleep) { item ->
                    item(Icons.Rounded.Bedtime, Strings.SLEEP_TIMER, Strings.sleepStatus(sleep), bar.openSleepTimer)
                    item(Icons.Rounded.Equalizer, Strings.EQUALIZER, null, bar.openEqualizer)
                    if (compact) {
                        item(Icons.Rounded.PictureInPictureAlt, Strings.MINI_PLAYER, null, bar.openMini)
                        item(fullScreenIcon, fullScreenLabel, null, bar.toggleFullScreen)
                    }
                }
                BarButton(
                    if (volume == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    if (volume == 0f) Strings.UNMUTE else Strings.MUTE,
                    onClick = bar.toggleMute,
                )
                SlimSlider(
                    value = volume,
                    onValueChange = bar.setVolume,
                    label = Strings.VOLUME,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(if (narrow) 60.dp else 96.dp),
                )
            }
        }
    }
}

/** Shows a moon while the sleep timer is running. */
@Composable
private fun MoreMenu(
    sleep: SleepState,
    items: @Composable (item: @Composable (icon: ImageVector, label: String, note: String?, onClick: () -> Unit) -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val sleeping = sleep != SleepState.Off
    Box {
        BarButton(if (sleeping) Icons.Rounded.Bedtime else Icons.Rounded.MoreHoriz, Strings.sleepStatus(sleep) ?: Strings.MORE, tinted = sleeping) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            items { icon, label, note, onClick ->
                DropdownMenuItem(
                    leadingIcon = { Icon(icon, null) },
                    text = {
                        Column {
                            Text(label)
                            note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        }
                    },
                    onClick = {
                        open = false
                        onClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun Song(track: Track, modifier: Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = Strings.OPEN_PLAYER, onClick = onClick),
    ) {
        Artwork(track.thumbnailUrl, Modifier.size(64.dp), RoundedCornerShape(12.dp), px = 160)
        Column(Modifier.padding(horizontal = 14.dp)) {
            Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                track.artists,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Transport(state: PlayerUiState, actions: PlayerActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BarButton(Icons.Rounded.Shuffle, Strings.SHUFFLE, tinted = state.shuffle) { actions.setShuffle(!state.shuffle) }
        BarButton(Icons.Rounded.SkipPrevious, Strings.PREVIOUS, iconSize = 28.dp, onClick = actions.previous)
        PlayPill(state.isPlaying, actions.togglePlay)
        BarButton(Icons.Rounded.SkipNext, Strings.NEXT, iconSize = 28.dp, onClick = actions.next)
        BarButton(
            if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            Strings.REPEAT,
            tinted = state.repeat != RepeatMode.OFF,
            onClick = actions.cycleRepeat,
        )
    }
}

/** [tinted] is an option that is on; [active] is a view that is open. */
@Composable
private fun BarButton(
    icon: ImageVector,
    label: String,
    tinted: Boolean = false,
    active: Boolean = false,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.background(if (active) colors.highlight else Color.Transparent, CircleShape)) {
        IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
            Icon(icon, label, Modifier.size(iconSize), tint = if (tinted || active) colors.primary else colors.onSurface)
        }
    }
}

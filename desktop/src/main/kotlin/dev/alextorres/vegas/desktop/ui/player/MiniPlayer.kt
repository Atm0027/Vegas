/**
 * Vegas desktop: the contents of the small window that stays above other apps.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.lyrics.LyricsState
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.theme.Backdrop
import dev.alextorres.vegas.desktop.ui.theme.BackdropColors

val MiniPlayerSize = DpSize(400.dp, 180.dp)

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    actions: PlayerActions,
    lyrics: LyricsState,
    backdrop: BackdropColors,
    onRestore: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val track = state.current
    Backdrop(backdrop, modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(Modifier.height(92.dp)) {
                Artwork(track?.thumbnailUrl, Modifier.size(92.dp), RoundedCornerShape(16.dp), px = 226)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                track?.title ?: Strings.NOTHING_PLAYING,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                track?.artists.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onRestore, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, Strings.BACK_TO_VEGAS, Modifier.size(18.dp))
                        }
                        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, Strings.CLOSE_MINI, Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = actions.previous, modifier = Modifier.size(38.dp)) { Icon(Icons.Rounded.SkipPrevious, Strings.PREVIOUS) }
                        PlayPill(state.isPlaying, actions.togglePlay, width = 54.dp, height = 38.dp)
                        IconButton(onClick = actions.next, modifier = Modifier.size(38.dp)) { Icon(Icons.Rounded.SkipNext, Strings.NEXT) }
                    }
                }
            }
            Text(
                (lyrics as? LyricsState.Found)?.lyrics?.let { l -> l.lines.getOrNull(l.lineAt(state.positionMs + LYRICS_LEAD_MS))?.text }.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(24.dp),
            )
            Timeline(state, actions.seekTo, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Vegas desktop: pieces shared by the player bar, the full player and the mini player.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.formatTime

class PlayerActions(
    val togglePlay: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val seekTo: (Long) -> Unit,
    val setShuffle: (Boolean) -> Unit,
    val cycleRepeat: () -> Unit,
    val playAt: (Int) -> Unit,
    val removeFromQueue: (Int) -> Unit,
    val moveInQueue: (Int, Int) -> Unit,
)

/** Thin line with a round handle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val rest = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val interaction = remember { MutableInteractionSource() }
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interaction,
        thumb = { Box(Modifier.size(14.dp).background(color, CircleShape)) },
        track = {
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(rest, cornerRadius = radius)
                drawRoundRect(color, size = Size(size.width * value.coerceIn(0f, 1f), size.height), cornerRadius = radius)
            }
        },
        modifier = modifier.height(20.dp).semantics { contentDescription = label },
    )
}

/** Time played, the draggable timeline and the length; it seeks when the handle is released. */
@Composable
fun Timeline(player: PlayerUiState, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    // A drag belongs to the song it started on.
    var dragging by remember(player.current?.id) { mutableStateOf<Float?>(null) }
    val duration = player.durationMs.takeIf { it > 0 } ?: player.current?.durationMs ?: 0
    val shown = dragging?.let { (it * duration).toLong() } ?: player.positionMs
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TimeText(shown, TextAlign.End)
        SlimSlider(
            value = if (duration > 0) (shown.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            onValueChange = { if (duration > 0) dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek((it * duration).toLong()) }
                dragging = null
            },
            label = Strings.POSITION,
            modifier = Modifier.weight(1f),
        )
        TimeText(duration, TextAlign.Start)
    }
}

@Composable
private fun TimeText(ms: Long, align: TextAlign) {
    Text(
        formatTime(ms),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier.widthIn(min = 34.dp),
    )
}

/** The phone's wide play/pause pill. */
@Composable
fun PlayPill(isPlaying: Boolean, onClick: () -> Unit, width: Dp = 68.dp, height: Dp = 46.dp) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width, height)
            .clip(RoundedCornerShape(height / 2))
            .background(colors.primary)
            .clickable(onClick = onClick),
    ) {
        Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (isPlaying) Strings.PAUSE else Strings.PLAY,
            tint = colors.onPrimary,
            modifier = Modifier.size(26.dp),
        )
    }
}

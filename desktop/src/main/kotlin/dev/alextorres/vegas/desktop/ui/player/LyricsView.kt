/**
 * Vegas desktop: the lyrics of the current song. Synced lyrics follow the music and a click on a line
 * jumps to it; scrolling by hand stops the following for a few seconds.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.alextorres.vegas.desktop.lyrics.Lyrics
import dev.alextorres.vegas.desktop.lyrics.LyricsState
import dev.alextorres.vegas.desktop.ui.Strings
import kotlinx.coroutines.delay

/** How long scrolling by hand keeps the lyrics where the reader left them. */
private const val READING_PAUSE_MS = 4_000L

/** Lines light up slightly early, so that they can be read when they are sung. */
const val LYRICS_LEAD_MS = 250L

@Composable
fun LyricsView(state: LyricsState, positionMs: Long, onSeek: (Long) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    when (state) {
        LyricsState.Loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        LyricsState.Missing -> Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Strings.NO_LYRICS, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) { Text(Strings.RETRY) }
            }
        }
        is LyricsState.Found -> if (state.lyrics.synced) {
            SyncedLyrics(state.lyrics, positionMs, onSeek, modifier)
        } else {
            PlainLyrics(state.lyrics, modifier)
        }
    }
}

@Composable
private fun PlainLyrics(lyrics: Lyrics, modifier: Modifier) {
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 24.dp)) {
            itemsIndexed(lyrics.lines) { _, line -> Text(line.text, fontSize = 20.sp, lineHeight = 32.sp, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SyncedLyrics(lyrics: Lyrics, positionMs: Long, onSeek: (Long) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val current = lyrics.lineAt(positionMs + LYRICS_LEAD_MS)
    val list = rememberLazyListState()
    var lastScroll by remember { mutableLongStateOf(0L) }

    LaunchedEffect(lyrics, current, lastScroll) {
        val wait = lastScroll + READING_PAUSE_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        // Half a screen of padding above and below makes offset 0 the middle of the view.
        val target = current.coerceAtLeast(0)
        val visible = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (visible != null) list.animateScrollBy(visible.offset.toFloat()) else list.scrollToItem(target)
    }

    BoxWithConstraints(modifier.onPointerEvent(PointerEventType.Scroll) { lastScroll = System.currentTimeMillis() }) {
        LazyColumn(state = list, contentPadding = PaddingValues(vertical = maxHeight * 0.42f), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(lyrics.lines) { i, line ->
                val isCurrent = i == current
                Text(
                    line.text.ifEmpty { "♪" },
                    fontSize = if (isCurrent) 32.sp else 24.sp,
                    lineHeight = if (isCurrent) 40.sp else 32.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) colors.primary else colors.onSurface.copy(alpha = 0.62f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            lastScroll = 0
                            onSeek(line.timeMs ?: 0)
                        }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}

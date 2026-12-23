/**
 * Vegas desktop: small UI helpers shared by every screen.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.alextorres.vegas.desktop.playback.Track
import java.text.Normalizer

/** The song the player is on, so that lists can mark it without following every position change. */
data class NowPlaying(val id: String? = null, val isPlaying: Boolean = false)

val LocalNowPlaying = compositionLocalOf { NowPlaying() }

/** Whether the content area has room for extra columns. */
val LocalWideContent = compositionLocalOf { true }

private val sizedGoogleImage = Regex("=w\\d+-h\\d+.*$")

/** Asks YouTube's image servers for a size close to what is drawn, like resize() on the phone. */
fun thumbnail(url: String?, px: Int): String? =
    when {
        url == null -> null
        url.contains("googleusercontent.com") && sizedGoogleImage.containsMatchIn(url) ->
            url.replace(sizedGoogleImage, "=w$px-h$px-l90-rj")
        url.contains("googleusercontent.com") && !url.contains('=') -> "$url=w$px-h$px-l90-rj"
        else -> url
    }

@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    px: Int = 226,
) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        AsyncImage(
            model = thumbnail(url, px),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    }
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Length of a whole playlist: «5 h 12 min», «48 min». */
fun formatLength(ms: Long): String {
    val minutes = (ms + 30_000) / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "${minutes.coerceAtLeast(1)} min"
}

private val accents = Regex("\\p{M}+")

private fun String.plain() = Normalizer.normalize(this, Normalizer.Form.NFD).replace(accents, "").lowercase()

/** Every word of the query has to be in the title, artists or album; accents and case do not matter. */
fun Track.matches(query: String): Boolean {
    val text = listOfNotNull(title, artists, album).joinToString(" ").plain()
    return query.plain().split(' ').all { it in text }
}

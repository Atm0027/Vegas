/**
 * Vegas desktop: finds the lyrics of a song — LRCLIB first (synced), then YouTube Music (no times) —
 * and keeps what it finds in %APPDATA%\Vegas\lyrics so they also work offline.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.lrclib.LrcLib
import dev.alextorres.vegas.desktop.playback.PlayerUiState
import dev.alextorres.vegas.desktop.playback.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path

/** Raw lyrics text for a song, or null. [durationSec] is -1 when unknown. */
typealias LyricsSource = suspend (track: Track, durationSec: Int) -> String?

class LyricsRepository(private val dir: Path, private val sources: List<LyricsSource>) {
    /** Misses are not remembered on disk: the song may get lyrics later, or the network may have failed. */
    suspend fun find(track: Track, durationSec: Int): Lyrics? =
        withContext(Dispatchers.IO) {
            val file = track.id.takeIf(safeId::matches)?.let { dir.resolve("$it.lrc") }
            file?.let { f -> runCatching { Files.readString(f) }.getOrNull()?.let(Lyrics::parse)?.let { return@withContext it } }
            for (source in sources) {
                val text = try {
                    source(track, durationSec)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } ?: continue
                val lyrics = Lyrics.parse(text) ?: continue
                file?.let { f ->
                    runCatching {
                        Files.createDirectories(dir)
                        Files.writeString(f, text)
                    }
                }
                return@withContext lyrics
            }
            null
        }

    companion object {
        private val safeId = Regex("[A-Za-z0-9_-]+")

        fun live(dir: Path) = LyricsRepository(
            dir,
            listOf(
                { track, seconds -> LrcLib.getLyrics(track.title, track.artists, seconds, track.album).getOrNull() },
                { track, _ ->
                    YouTube.next(WatchEndpoint(videoId = track.id)).getOrNull()?.lyricsEndpoint
                        ?.let { YouTube.lyrics(it).getOrNull() }
                },
            ),
        )
    }
}

sealed interface LyricsState {
    data object Loading : LyricsState

    data object Missing : LyricsState

    data class Found(val lyrics: Lyrics) : LyricsState
}

/** Lyrics of the current song, looked up only while something on screen [wanted] them. */
@Composable
fun rememberLyrics(repository: LyricsRepository, player: PlayerUiState, wanted: Boolean): Pair<LyricsState, () -> Unit> {
    val track = player.current
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(track?.id) { mutableStateOf<LyricsState>(LyricsState.Loading) }
    val seconds = ((track?.durationMs ?: player.durationMs) / 1000).toInt()
    LaunchedEffect(track?.id, seconds > 0, wanted, attempt) {
        if (track == null || !wanted || state is LyricsState.Found) return@LaunchedEffect
        state = LyricsState.Loading
        // The length tells versions of a song apart; give the stream a moment to report it.
        if (seconds <= 0) delay(LENGTH_WAIT_MS)
        state = repository.find(track, if (seconds > 0) seconds else -1)?.let(LyricsState::Found) ?: LyricsState.Missing
    }
    return state to { attempt++ }
}

private const val LENGTH_WAIT_MS = 4_000L

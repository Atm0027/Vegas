/**
 * Vegas: the line of the lyrics being sung right now, for the mini player.
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.di.LyricsHelperEntryPoint
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsUtils
import com.metrolist.music.models.MediaMetadata
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Lines with a time, without backing vocals; empty when the lyrics are not synced. */
internal fun syncedLines(lyrics: String?): List<LyricsEntry> {
    if (lyrics == null || lyrics == LyricsEntity.LYRICS_NOT_FOUND || !LyricsUtils.isLineSynced(lyrics)) return emptyList()
    return LyricsUtils.parseLyrics(lyrics).filterNot { it.isBackground }
}

/** The line being sung at [position], or null before the first one and during instrumental breaks. */
internal fun lineAt(lines: List<LyricsEntry>, position: Long): String? =
    lines.getOrNull(LyricsUtils.findCurrentLineIndex(lines, position))?.text?.trim()?.takeIf { it.isNotEmpty() }

/** Songs whose lyrics were already looked for without luck since the app started. */
private val searchedWithoutLuck = mutableSetOf<String>()

@Composable
fun rememberCurrentLyricLine(mediaMetadata: MediaMetadata?, position: LongState): State<String?> {
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val context = LocalContext.current
    val songId = mediaMetadata?.id
    val stored by (playerConnection?.currentLyrics ?: return remember { derivedStateOf { null } })
        .collectAsStateWithLifecycle(initialValue = null)
    val song by playerConnection.currentSong.collectAsStateWithLifecycle(initialValue = null)
    val lyrics = stored?.takeIf { it.id == songId }?.lyrics

    LaunchedEffect(songId, lyrics == null) {
        if (mediaMetadata == null || lyrics != null || mediaMetadata.id in searchedWithoutLuck) return@LaunchedEffect
        // Leaves time for the stored lyrics to load and skips songs that are only passed over.
        delay(1500)
        try {
            withContext(Dispatchers.IO) {
                val helper =
                    EntryPointAccessors
                        .fromApplication(context.applicationContext, LyricsHelperEntryPoint::class.java)
                        .lyricsHelper()
                if (!helper.isOnline()) return@withContext
                val found = helper.getLyrics(mediaMetadata)
                // A failed search is not stored, so opening the lyrics later tries again.
                if (found.lyrics == LyricsEntity.LYRICS_NOT_FOUND) {
                    withContext(Dispatchers.Main) { searchedWithoutLuck += mediaMetadata.id }
                } else {
                    database.query { upsert(LyricsEntity(mediaMetadata.id, found.lyrics, found.provider)) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag("MiniPlayer").w(e, "Could not get the lyrics")
        }
    }

    val lines by produceState(emptyList<LyricsEntry>(), lyrics) {
        value = emptyList()
        value = withContext(Dispatchers.Default) { syncedLines(lyrics) }
    }
    val offset by rememberUpdatedState(song?.song?.takeIf { it.id == songId }?.lyricsOffset ?: 0)
    // Follows the position, but only recomposes its readers when the line changes.
    return remember(position) { derivedStateOf { lineAt(lines, position.longValue + offset) } }
}

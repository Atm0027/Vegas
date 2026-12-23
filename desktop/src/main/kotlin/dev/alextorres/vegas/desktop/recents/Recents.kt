/**
 * Vegas desktop: which playlists, albums and artists get played most (recents.json), for the quick
 * access tiles on Inicio. Each play adds a point and points halve every two weeks.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.recents

import dev.alextorres.vegas.desktop.db.PlaylistSummary
import dev.alextorres.vegas.desktop.ui.Strings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.math.pow

enum class SourceKind { PLAYLIST, ALBUM, ARTIST, ONLINE_PLAYLIST }

/** Something that can be played as a whole. */
@Serializable
data class PlaySource(
    val kind: SourceKind,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
)

@Serializable
data class RecentEntry(val source: PlaySource, val score: Double, val lastPlayed: Long) {
    fun scoreAt(now: Long): Double = score * 0.5.pow((now - lastPlayed).coerceAtLeast(0).toDouble() / HALF_LIFE_MS)
}

private const val HALF_LIFE_MS = 14L * 24 * 60 * 60 * 1000

class Recents(private val file: Path, private val now: () -> Long = System::currentTimeMillis) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(load())
    val flow: StateFlow<List<RecentEntry>> = state.asStateFlow()

    @Synchronized
    fun played(source: PlaySource) {
        val t = now()
        val (same, others) = state.value.partition { it.source.kind == source.kind && it.source.id == source.id }
        val entry = RecentEntry(source, (same.firstOrNull()?.scoreAt(t) ?: 0.0) + 1, t)
        state.value = (others + entry).sortedByDescending { it.scoreAt(t) }.take(MAX_ENTRIES)
        save()
    }

    private fun save() {
        runCatching {
            Files.createDirectories(file.toAbsolutePath().parent)
            val tmp = file.resolveSibling(file.fileName.toString() + ".tmp")
            Files.writeString(tmp, json.encodeToString(ListSerializer(RecentEntry.serializer()), state.value))
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
    }

    private fun load(): List<RecentEntry> =
        runCatching { json.decodeFromString(ListSerializer(RecentEntry.serializer()), Files.readString(file)) }.getOrDefault(emptyList())

    private companion object {
        const val MAX_ENTRIES = 40
    }
}

/**
 * The tiles for Inicio: the most played first, then the user's own playlists in their order. Own
 * playlists always show their current name and artwork, and deleted ones disappear.
 */
fun quickAccess(recents: List<RecentEntry>, playlists: List<PlaylistSummary>, now: Long, limit: Int = 6): List<PlaySource> {
    val own = playlists.associate { it.id to it.toSource() }
    val played = recents.sortedByDescending { it.scoreAt(now) }.mapNotNull { e ->
        if (e.source.kind == SourceKind.PLAYLIST) own[e.source.id] else e.source
    }
    val rest = playlists.filter { it.songCount > 0 }.map { it.toSource() }
    return (played + rest).distinctBy { it.kind to it.id }.take(limit)
}

private fun PlaylistSummary.toSource() = PlaySource(SourceKind.PLAYLIST, id, name, Strings.songCount(songCount), thumbnailUrl)

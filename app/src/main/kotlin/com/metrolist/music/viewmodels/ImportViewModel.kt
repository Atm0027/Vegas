/**
 * Vegas: state of «Importar listas» on the phone (files → choose → search → review → done).
 * The matching itself lives in the shared :importcore module, like on the PC.
 * Licensed under GPL-3.0
 */

package com.metrolist.music.viewmodels

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.music.R
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.importer.AndroidImporter
import com.metrolist.music.importer.ImportReport
import com.metrolist.music.importer.SpotifyWebImport
import dev.alextorres.vegas.importer.ImportBundle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportFile
import dev.alextorres.vegas.importer.ImportReader
import dev.alextorres.vegas.importer.ImportSession
import dev.alextorres.vegas.importer.MatchCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject

sealed interface ImportPhase {
    data class Pick(val error: String? = null, val loading: Boolean = false) : ImportPhase

    /** Reading the library straight from Spotify's web player. */
    data object Spotify : ImportPhase

    /** [existing] = indexes of collections whose name matches one of the user's playlists. */
    data class Choose(val session: ImportSession, val existing: Set<Int>) : ImportPhase

    data class Matching(val session: ImportSession) : ImportPhase

    data class Review(val session: ImportSession) : ImportPhase

    data object Writing : ImportPhase

    data class Done(val report: ImportReport?, val error: String? = null) : ImportPhase
}

@HiltViewModel
class ImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) : ViewModel() {
    private val cacheFile = File(context.filesDir, "import-matches.json")
    private val _phase = MutableStateFlow<ImportPhase>(ImportPhase.Pick())
    val phase: StateFlow<ImportPhase> = _phase
    private var job: Job? = null

    val mergeInto = MutableStateFlow<Set<Int>>(emptySet())
    val likedAsPlaylist = MutableStateFlow(false)

    private val likedPrefix get() = context.getString(R.string.import_liked_prefix)

    fun targetName(session: ImportSession, index: Int): String {
        val bundle = session.state.value.bundle
        val c = bundle.collections[index]
        return if (c.kind == CollectionKind.LIKED && !likedAsPlaylist.value) {
            context.getString(R.string.liked)
        } else {
            AndroidImporter.targetName(c, bundle.platform, likedPrefix)
        }
    }

    val spotify = SpotifyWebImport(viewModelScope) { bundle -> open(Result.success(bundle)) }

    fun connectSpotify() {
        _phase.value = ImportPhase.Spotify
    }

    fun load(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _phase.value = ImportPhase.Pick(loading = true)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val files = uris.map { uri ->
                        ImportFile(displayName(uri)) { resolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString()) }
                    }
                    ImportReader.read(files)
                }
            }
            open(result)
        }
    }

    private fun open(bundle: Result<ImportBundle>) {
        viewModelScope.launch {
            val result = bundle.map { ImportSession(it, MatchCache(cacheFile)) }
            result.fold(
                onSuccess = { session ->
                    val bundle = session.state.value.bundle
                    val names = database.playlistsByNameAsc().first().filter { it.playlist.isEditable }.mapTo(HashSet()) { it.playlist.name.lowercase() }
                    val existing = bundle.collections.indices.filterTo(HashSet()) { i ->
                        bundle.collections[i].kind == CollectionKind.PLAYLIST && bundle.collections[i].name.lowercase() in names
                    }
                    mergeInto.value = emptySet()
                    _phase.value = ImportPhase.Choose(session, existing)
                },
                onFailure = { _phase.value = ImportPhase.Pick(error = it.message ?: context.getString(R.string.import_read_error)) },
            )
        }
    }

    private fun displayName(uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "import.csv"

    fun startMatching() {
        val session = when (val p = phase.value) {
            is ImportPhase.Choose -> p.session
            is ImportPhase.Review -> p.session
            else -> return
        }
        _phase.value = ImportPhase.Matching(session)
        job = viewModelScope.launch(Dispatchers.IO) {
            runCatching { session.match(AndroidImporter.search) }
            _phase.value = ImportPhase.Review(session)
        }
    }

    fun stopMatching() {
        job?.cancel()
    }

    fun write() {
        val session = (phase.value as? ImportPhase.Review)?.session ?: return
        val bundle = session.state.value.bundle
        val merge = mergeInto.value.map { bundle.collections[it].name }.toSet()
        _phase.value = ImportPhase.Writing
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                AndroidImporter.write(database, session.plan(), bundle.platform, likedPrefix, likedAsPlaylist.value, merge)
            }
            session.saveCache()
            _phase.value = result.fold(
                { ImportPhase.Done(it) },
                { ImportPhase.Done(null, it.message ?: it.javaClass.simpleName) },
            )
        }
    }

    fun reset() {
        job?.cancel()
        _phase.value = ImportPhase.Pick()
    }

    override fun onCleared() {
        spotify.detach()
    }
}

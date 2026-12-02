/**
 * Vegas import: the state of one import, shared by the phone and the PC screens.
 * Files are read into a bundle, the user picks collections, every distinct track is matched once
 * (in parallel, with retries, cancellable), the user reviews doubtful and missing tracks, and
 * [plan] says what to write into the library.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class ItemStatus { PENDING, FOUND, DOUBTFUL, NOT_FOUND, ERROR }

data class TrackItem(
    val key: String,
    val track: SourceTrack,
    val status: ItemStatus = ItemStatus.PENDING,
    val options: List<ScoredCandidate> = emptyList(),
    /** What will be imported: the automatic best for FOUND, or what the user accepted or picked. */
    val chosen: Candidate? = null,
    val skipped: Boolean = false,
) {
    /** Needs the user: doubtful and not decided yet. */
    val needsReview: Boolean get() = status == ItemStatus.DOUBTFUL && chosen == null && !skipped
    val willImport: Boolean get() = chosen != null && !skipped
}

data class SessionState(
    val bundle: ImportBundle,
    /** Indexes into bundle.collections. */
    val selected: Set<Int>,
    val items: Map<String, TrackItem> = emptyMap(),
    val running: Boolean = false,
    val matched: Int = 0,
) {
    val total: Int get() = items.size
    fun count(status: ItemStatus): Int = items.values.count { it.status == status }
    val toReview: List<TrackItem> get() = items.values.filter { it.needsReview }
    val missing: List<TrackItem> get() = items.values.filter { !it.willImport && !it.needsReview }
}

data class PlannedCollection(val source: SourceCollection, val songs: List<Pair<SourceTrack, Candidate>>, val missing: List<SourceTrack>)

data class ImportPlan(val collections: List<PlannedCollection>) {
    val songCount: Int get() = collections.sumOf { it.songs.size }
    val missing: List<SourceTrack> get() = collections.flatMap { it.missing }.distinctBy { it.cacheKey }
}

class ImportSession(
    bundle: ImportBundle,
    private val cache: MatchCache = MatchCache(null),
    private val retryDelaysMs: List<Long> = listOf(1_000, 4_000, 10_000),
) {
    private val _state = MutableStateFlow(SessionState(bundle, bundle.collections.indices.toSet()))
    val state: StateFlow<SessionState> = _state

    fun setSelected(index: Int, selected: Boolean) {
        _state.update { it.copy(selected = if (selected) it.selected + index else it.selected - index) }
    }

    private fun selectedTracks(s: SessionState): List<SourceTrack> =
        s.selected.sorted().flatMap { s.bundle.collections[it].tracks }

    /**
     * Matches every selected track not matched yet. Tracks seen before come from the cache.
     * Cancelling the calling coroutine stops it; matched tracks are kept.
     */
    suspend fun match(search: CandidateSearch, concurrency: Int = 3) {
        val start = _state.value
        val items = LinkedHashMap(start.items)
        selectedTracks(start).forEach { t ->
            val key = t.cacheKey
            if (key !in items) {
                val cached = cache[key]
                items[key] = when {
                    cached == null -> TrackItem(key, t)
                    cached.skipped -> TrackItem(key, t, ItemStatus.NOT_FOUND, skipped = true)
                    cached.candidate != null -> TrackItem(key, t, ItemStatus.FOUND, listOf(ScoredCandidate(cached.candidate, 100)), cached.candidate)
                    else -> TrackItem(key, t)
                }
            }
        }
        _state.update { it.copy(items = items, running = true, matched = items.values.count { i -> i.status != ItemStatus.PENDING && i.status != ItemStatus.ERROR }) }
        val pending = items.values.filter { it.status == ItemStatus.PENDING || it.status == ItemStatus.ERROR }
        try {
            val gate = Semaphore(concurrency)
            coroutineScope {
                pending.forEach { item ->
                    launch {
                        gate.withPermit {
                            val updated = matchOne(item, search)
                            if (updated.status == ItemStatus.FOUND) updated.chosen?.let { cache.put(item.key, CachedMatch(it)) }
                            _state.update { s -> s.copy(items = s.items + (item.key to updated), matched = s.matched + 1) }
                        }
                    }
                }
            }
        } finally {
            cache.save()
            _state.update { it.copy(running = false) }
        }
    }

    private suspend fun matchOne(item: TrackItem, search: CandidateSearch): TrackItem {
        var attempt = 0
        while (true) {
            try {
                val r = TrackMatcher.match(item.track, search)
                val status = when (r.status) {
                    MatchStatus.FOUND -> ItemStatus.FOUND
                    MatchStatus.DOUBTFUL -> ItemStatus.DOUBTFUL
                    MatchStatus.NOT_FOUND -> ItemStatus.NOT_FOUND
                }
                return item.copy(status = status, options = r.options, chosen = if (status == ItemStatus.FOUND) r.best else null, skipped = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt >= retryDelaysMs.size) return item.copy(status = ItemStatus.ERROR)
                delay(retryDelaysMs[attempt++])
            }
        }
    }

    /** The user picked [candidate] (one of the options or a manual search result). Remembered. */
    fun choose(key: String, candidate: Candidate) {
        cache.put(key, CachedMatch(candidate, manual = true))
        _state.update { s ->
            val item = s.items[key] ?: return@update s
            s.copy(items = s.items + (key to item.copy(chosen = candidate, skipped = false)))
        }
    }

    /** The user does not want this track. Remembered so it is not searched again. */
    fun skip(key: String) {
        cache.put(key, CachedMatch(skipped = true, manual = true))
        _state.update { s ->
            val item = s.items[key] ?: return@update s
            s.copy(items = s.items + (key to item.copy(chosen = null, skipped = true)))
        }
    }

    /** Takes the best option of every doubtful track still waiting for review. */
    fun acceptAllDoubtful() {
        _state.update { s ->
            val changed = s.items.mapValues { (_, i) ->
                if (i.needsReview && i.options.isNotEmpty()) i.copy(chosen = i.options.first().candidate) else i
            }
            s.copy(items = changed)
        }
    }

    fun saveCache() = cache.save()

    /** What to write, collection by collection, in the original order. Duplicates inside a collection are dropped. */
    fun plan(): ImportPlan {
        val s = _state.value
        return ImportPlan(
            s.selected.sorted().map { index ->
                val collection = s.bundle.collections[index]
                val found = mutableListOf<Pair<SourceTrack, Candidate>>()
                val missing = mutableListOf<SourceTrack>()
                collection.tracks.forEach { t ->
                    val item = s.items[t.cacheKey]
                    val c = item?.chosen?.takeIf { item.willImport }
                    if (c == null) missing += t else found += t to c
                }
                // The same song twice in one list (also as two different uploads) is kept once.
                val songs = ImportDedup.onlyNew(found, emptyList()) { it.second.toSongRef() }
                PlannedCollection(collection, songs, missing)
            },
        )
    }
}

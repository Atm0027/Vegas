/**
 * Vegas desktop: search results with the phone's filters (no podcasts); the field is in the bar above.
 * Playing a song from the results plays just that song; the radio carries on after it.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.YTItem
import com.metrolist.innertube.models.filterExplicit
import com.metrolist.innertube.models.filterPodcasts
import com.metrolist.innertube.models.filterVideoSongs
import dev.alextorres.vegas.desktop.playback.toTrack
import dev.alextorres.vegas.desktop.ui.Strings

private enum class SearchFilterChip(val label: String, val filter: YouTube.SearchFilter?) {
    ALL(Strings.ALL, null),
    SONGS(Strings.SONGS, YouTube.SearchFilter.FILTER_SONG),
    ALBUMS(Strings.ALBUMS, YouTube.SearchFilter.FILTER_ALBUM),
    ARTISTS(Strings.ARTISTS, YouTube.SearchFilter.FILTER_ARTIST),
    PLAYLISTS(Strings.PLAYLISTS, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST),
}

@Composable
fun SearchScreen() {
    val search = LocalVegas.current.search
    var chip by rememberSaveable { mutableStateOf(SearchFilterChip.ALL) }

    LaunchedEffect(Unit) { if (search.submitted.isEmpty()) search.requestFocus() }

    if (search.submitted.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.SEARCH_EMPTY, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(PagePadding)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            SearchFilterChip.entries.forEach { c ->
                ChoiceChip(c.label, selected = chip == c) { chip = c }
            }
        }
        Results(search.submitted, chip)
    }
}

@Composable
private fun Results(query: String, chip: SearchFilterChip) {
    val deps = LocalVegas.current
    val prefs by deps.settings.flow.collectAsState()
    val (load, retry) = rememberLoad(listOf(query, chip, prefs.hideExplicit, prefs.hideVideoSongs)) {
        val filter = chip.filter
        if (filter == null) {
            YouTube.searchSummary(query).map { page ->
                page.summaries.map { Strings.searchSection(it.title) to it.items.filterPodcasts().filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs) }.filter { it.second.isNotEmpty() }
            }
        } else {
            YouTube.search(query, filter).map { listOf(chip.label to it.items.filterPodcasts().filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs)) }
        }
    }
    LoadContent(load, retry) { groups ->
        if (groups.all { it.second.isEmpty() }) {
            Text(Strings.NO_RESULTS, modifier = Modifier.padding(16.dp))
            return@LoadContent
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            groups.forEach { (title, items) ->
                val songs = items.filterIsInstance<SongItem>()
                val others = items.filterNot { it is SongItem }
                if (songs.isNotEmpty()) {
                    item { SectionTitle(title) }
                    items(songs) { song -> SongRow(song.toTrack(), onPlay = { deps.controller.playQueue(listOf(song.toTrack()), 0) }) }
                }
                if (others.isNotEmpty()) item { ItemRow(if (songs.isEmpty()) title else "", others as List<YTItem>) }
            }
        }
    }
}

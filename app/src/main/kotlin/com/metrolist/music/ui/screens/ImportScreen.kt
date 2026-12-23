/**
 * Vegas: «Importar listas» on the phone. Choose exported files (Exportify CSV, Spotify data ZIP or
 * any CSV), pick what to bring, let Vegas find each song in YouTube Music, review the doubtful ones
 * and create the playlists and Me gusta.
 * Licensed under GPL-3.0
 */

package com.metrolist.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.importer.AndroidImporter
import com.metrolist.music.importer.ImportReport
import com.metrolist.music.importer.SpotifyState
import com.metrolist.music.ui.component.TopAppBar
import com.metrolist.music.ui.theme.backdrop
import com.metrolist.music.utils.makeTimeString
import com.metrolist.music.viewmodels.ImportPhase
import com.metrolist.music.viewmodels.ImportViewModel
import dev.alextorres.vegas.importer.Candidate
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportSession
import dev.alextorres.vegas.importer.ItemStatus
import dev.alextorres.vegas.importer.SearchKind
import dev.alextorres.vegas.importer.SpotifyPlaylistRef
import dev.alextorres.vegas.importer.TrackItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(navController: NavController, viewModel: ImportViewModel = hiltViewModel()) {
    val phase by viewModel.phase.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)),
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.import_playlists)) },
            navigationIcon = { IconButton(onClick = { navController.navigateUp() }) { Icon(painterResource(R.drawable.arrow_back), null) } },
        )
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            when (val p = phase) {
                is ImportPhase.Pick -> PickFiles(p, viewModel)
                ImportPhase.Spotify -> SpotifyConnect(viewModel)
                is ImportPhase.Choose -> ChooseCollections(p, viewModel)
                is ImportPhase.Matching -> Matching(p.session, viewModel)
                is ImportPhase.Review -> Review(p.session, viewModel)
                ImportPhase.Writing -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(stringResource(R.string.import_writing), modifier = Modifier.padding(start = 12.dp))
                }
                is ImportPhase.Done -> Done(p.report, p.error, viewModel, onLibrary = { navController.navigateUp() })
            }
        }
    }
}

@Composable
private fun PickFiles(p: ImportPhase.Pick, viewModel: ImportViewModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> viewModel.load(uris) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.import_intro))
        Button(onClick = viewModel::connectSpotify, enabled = !p.loading) { Text(stringResource(R.string.import_spotify_connect)) }
        Text(stringResource(R.string.import_spotify_connect_explain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.import_from_files), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.import_how_exportify))
        Text(stringResource(R.string.import_how_data))
        Text(stringResource(R.string.import_how_other), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(enabled = !p.loading, onClick = {
                launcher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain", "application/zip", "application/json", "application/octet-stream"))
            }) { Text(stringResource(R.string.import_choose_files)) }
            if (p.loading) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp))
        }
        p.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ColumnScope.ChooseCollections(p: ImportPhase.Choose, viewModel: ImportViewModel) {
    val state by p.session.state.collectAsState()
    val merge by viewModel.mergeInto.collectAsState()
    val likedAsPlaylist by viewModel.likedAsPlaylist.collectAsState()
    val bundle = state.bundle
    val hasLiked = bundle.collections.any { it.kind == CollectionKind.LIKED }
    Text(
        stringResource(R.string.import_summary, bundle.platform, bundle.collections.size, bundle.trackCount),
        style = MaterialTheme.typography.titleMedium,
    )
    if (hasLiked) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            Text(stringResource(R.string.import_liked_as_playlist), modifier = Modifier.weight(1f))
            Switch(likedAsPlaylist, onCheckedChange = { viewModel.likedAsPlaylist.value = it })
        }
    }
    LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(bundle.collections) { i, c ->
            Column(Modifier.fillMaxWidth().clickable { p.session.setSelected(i, i !in state.selected) }.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(i in state.selected, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(viewModel.targetName(p.session, i), style = MaterialTheme.typography.bodyLarge)
                        Text(pluralStringResource(R.plurals.n_song, c.tracks.size, c.tracks.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (i in p.existing) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 48.dp)) {
                        Text(stringResource(R.string.import_merge_existing), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(i in merge, onCheckedChange = { on -> viewModel.mergeInto.value = if (on) merge + i else merge - i })
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) {
        OutlinedButton(onClick = viewModel::reset) { Text(stringResource(android.R.string.cancel)) }
        Button(enabled = state.selected.isNotEmpty(), onClick = viewModel::startMatching) { Text(stringResource(R.string.import_search)) }
    }
}

@Composable
private fun Matching(session: ImportSession, viewModel: ImportViewModel) {
    val state by session.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.import_searching, state.matched, state.total))
        LinearProgressIndicator(progress = { if (state.total == 0) 0f else state.matched.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
        Text(
            stringResource(
                R.string.import_counts,
                state.count(ItemStatus.FOUND),
                state.count(ItemStatus.DOUBTFUL),
                state.count(ItemStatus.NOT_FOUND) + state.count(ItemStatus.ERROR),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.import_keep_open), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = viewModel::stopMatching) { Text(stringResource(R.string.import_stop)) }
    }
}

private enum class ReviewTab(val label: Int) { DOUBTFUL(R.string.import_tab_doubtful), MISSING(R.string.import_tab_missing), FOUND(R.string.import_tab_found) }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Review(session: ImportSession, viewModel: ImportViewModel) {
    val state by session.state.collectAsState()
    var tab by remember { mutableStateOf(if (state.toReview.isNotEmpty()) ReviewTab.DOUBTFUL else ReviewTab.MISSING) }
    var searching by remember { mutableStateOf<TrackItem?>(null) }
    val items = state.items.values.toList()
    val byTab = mapOf(
        ReviewTab.DOUBTFUL to items.filter { it.status == ItemStatus.DOUBTFUL },
        ReviewTab.MISSING to items.filter { it.status == ItemStatus.NOT_FOUND || it.status == ItemStatus.ERROR },
        ReviewTab.FOUND to items.filter { it.status == ItemStatus.FOUND },
    )
    val pending = items.count { it.status == ItemStatus.PENDING || it.status == ItemStatus.ERROR }
    Text(stringResource(R.string.import_will_import, items.count { it.willImport }, items.size), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Button(onClick = viewModel::write, enabled = items.any { it.willImport }) { Text(stringResource(R.string.import_do_import)) }
        if (state.toReview.isNotEmpty()) OutlinedButton(onClick = session::acceptAllDoubtful) { Text(stringResource(R.string.import_accept_all)) }
        if (pending > 0) OutlinedButton(onClick = viewModel::startMatching) { Text(stringResource(R.string.import_continue, pending)) }
        OutlinedButton(onClick = viewModel::reset) { Text(stringResource(android.R.string.cancel)) }
    }
    PrimaryTabRow(selectedTabIndex = tab.ordinal) {
        ReviewTab.entries.forEach { t ->
            Tab(selected = tab == t, onClick = { tab = t }, text = { Text("${stringResource(t.label)} (${byTab.getValue(t).size})", maxLines = 1) })
        }
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
        items(byTab.getValue(tab), key = { it.key }) { item ->
            ReviewRow(item, session, onSearch = { searching = item })
            HorizontalDivider()
        }
    }
    searching?.let { item ->
        ManualSearchDialog(item, onDismiss = { searching = null }) { c ->
            session.choose(item.key, c)
            searching = null
        }
    }
}

@Composable
private fun ReviewRow(item: TrackItem, session: ImportSession, onSearch: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(item.track.label(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val detail = listOfNotNull(item.track.album, item.track.durationMs?.let { makeTimeString(it) }).joinToString(" · ")
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        item.options.filter { it.score > 0 || it.candidate == item.chosen }.take(3).forEach { option ->
            CandidateRow(option.candidate, selected = option.candidate == item.chosen && !item.skipped) { session.choose(item.key, option.candidate) }
        }
        item.chosen?.takeIf { c -> item.options.none { it.candidate == c } }?.let { CandidateRow(it, selected = !item.skipped) {} }
        Row {
            TextButton(onClick = onSearch) { Text(stringResource(R.string.import_search_manual)) }
            if (item.skipped) {
                Text(stringResource(R.string.import_skipped), style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterVertically))
            } else {
                TextButton(onClick = { session.skip(item.key) }) { Text(stringResource(R.string.import_skip)) }
            }
        }
    }
}

@Composable
private fun CandidateRow(c: Candidate, selected: Boolean, onPick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(vertical = 4.dp)) {
        RadioButton(selected, onClick = onPick)
        AsyncImage(
            model = c.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
        )
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    c.artists.joinToString(", "),
                    c.album,
                    c.durationSec?.let { makeTimeString(it * 1000L) },
                    if (c.isSong) null else stringResource(R.string.import_video),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ManualSearchDialog(item: TrackItem, onDismiss: () -> Unit, onPick: (Candidate) -> Unit) {
    var query by remember { mutableStateOf("${item.track.title} ${item.track.mainArtist.orEmpty()}".trim()) }
    var submitted by remember { mutableStateOf(query) }
    var results by remember { mutableStateOf<List<Candidate>?>(null) }
    LaunchedEffect(submitted) {
        results = null
        results = runCatching {
            AndroidImporter.search.search(submitted, SearchKind.SONGS) + AndroidImporter.search.search(submitted, SearchKind.VIDEOS).take(5)
        }.getOrDefault(emptyList()).distinctBy { it.videoId }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.track.label(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), trailingIcon = {
                    IconButton(onClick = { submitted = query }) { Icon(painterResource(R.drawable.search), null) }
                })
                Spacer(Modifier.height(8.dp))
                val r = results
                when {
                    r == null -> CircularProgressIndicator(Modifier.size(24.dp))
                    r.isEmpty() -> Text(stringResource(R.string.import_no_results))
                    else -> LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(r, key = { it.videoId }) { c -> CandidateRow(c, selected = false) { onPick(c) } }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun ColumnScope.Done(report: ImportReport?, error: String?, viewModel: ImportViewModel, onLibrary: () -> Unit) {
    val context = LocalContext.current
    if (report == null) {
        Text(stringResource(R.string.import_failed, error.orEmpty()), color = MaterialTheme.colorScheme.error)
    } else {
        Text(stringResource(R.string.import_done, report.playlists, report.songs, report.liked), style = MaterialTheme.typography.titleMedium)
        if (report.duplicates > 0) Text(stringResource(R.string.import_done_duplicates, report.duplicates), modifier = Modifier.padding(top = 4.dp))
        if (report.missing.isNotEmpty()) {
            Text(stringResource(R.string.import_done_missing, report.missing.size), modifier = Modifier.padding(top = 4.dp))
            OutlinedButton(modifier = Modifier.padding(vertical = 8.dp), onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Vegas", report.missing.joinToString("\n") { it.label() }))
            }) { Text(stringResource(R.string.import_copy_missing)) }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(report.missing) { Text(it.label(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) {
        OutlinedButton(onClick = viewModel::reset) { Text(stringResource(R.string.import_more)) }
        Button(onClick = onLibrary) { Text(stringResource(R.string.import_go_library)) }
    }
}

@Composable
private fun ColumnScope.SpotifyConnect(viewModel: ImportViewModel) {
    val spotify = viewModel.spotify
    val state by spotify.state.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { spotify.detach() } }

    if (state is SpotifyState.SignIn) {
        Text(stringResource(R.string.import_spotify_sign_in), modifier = Modifier.padding(vertical = 8.dp))
    }
    // The web player is only shown for signing in. Afterwards it keeps its full size (Spotify's pages size
    // themselves to the screen) but stays covered, so the user only sees Vegas' own progress and lists.
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().weight(1f)) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                android.webkit.WebView(ctx).also {
                    // AndroidView defaults to WRAP_CONTENT, which makes Chromium resolve 100vh to 0: Spotify's
                    // pages size themselves with vh and would be clipped to nothing.
                    it.layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    spotify.attach(it)
                }
            },
        )
        if (state !is SpotifyState.SignIn) {
            Column(
                Modifier
                    .matchParentSize()
                    .backdrop()
                    // Touches stay on Vegas' screen and never reach the hidden page.
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            ) {
                when (val st = state) {
                    SpotifyState.SignIn -> Unit
                    is SpotifyState.Library -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.import_spotify_reading_library, st.found), modifier = Modifier.padding(start = 12.dp))
                    }
                    is SpotifyState.Reading -> Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.import_spotify_reading_list, st.name, st.index, st.of), style = MaterialTheme.typography.titleSmall)
                        val expected = st.expected
                        if (expected != null && expected > 0) {
                            LinearProgressIndicator(progress = { (st.songs.toFloat() / expected).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
                            Text(stringResource(R.string.import_spotify_songs_of, st.songs, expected), style = MaterialTheme.typography.bodySmall)
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(pluralStringResource(R.plurals.n_song, st.songs, st.songs), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(stringResource(R.string.import_spotify_reading_explain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is SpotifyState.Pick -> SpotifyPick(st.playlists, onRead = spotify::read, onSignOut = { scope.launch { spotify.signOut() } })
                    is SpotifyState.Failed -> Column(Modifier.padding(vertical = 8.dp)) {
                        Text(st.message, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = spotify::backToPick) { Text(stringResource(R.string.import_spotify_retry)) }
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        OutlinedButton(onClick = viewModel::reset) { Text(stringResource(android.R.string.cancel)) }
    }
}

@Composable
private fun ColumnScope.SpotifyPick(
    playlists: List<SpotifyPlaylistRef>,
    onRead: (Boolean, List<SpotifyPlaylistRef>) -> Unit,
    onSignOut: () -> Unit,
) {
    var liked by remember { mutableStateOf(true) }
    var chosen by remember(playlists) { mutableStateOf(playlists.map { it.id }.toSet()) }
    Text(stringResource(R.string.import_spotify_pick), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { chosen = playlists.map { it.id }.toSet(); liked = true }) { Text(stringResource(R.string.import_spotify_all)) }
        TextButton(onClick = { chosen = emptySet(); liked = false }) { Text(stringResource(R.string.import_spotify_none)) }
        TextButton(onClick = onSignOut) { Text(stringResource(R.string.import_spotify_sign_out)) }
    }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { liked = !liked }.padding(vertical = 6.dp)) {
                Checkbox(liked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                Text(stringResource(R.string.import_spotify_liked), style = MaterialTheme.typography.bodyLarge)
            }
        }
        items(playlists, key = { it.id }) { p ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { chosen = if (p.id in chosen) chosen - p.id else chosen + p.id }.padding(vertical = 6.dp),
            ) {
                Checkbox(p.id in chosen, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val detail = listOfNotNull(p.owner, p.trackCount?.let { pluralStringResource(R.plurals.n_song, it, it) }).joinToString(" · ")
                    if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    Button(
        enabled = liked || chosen.isNotEmpty(),
        onClick = { onRead(liked, playlists.filter { it.id in chosen }) },
        modifier = Modifier.padding(vertical = 8.dp),
    ) { Text(stringResource(R.string.import_spotify_read)) }
}

/**
 * Vegas desktop: «Importar listas» — choose exported files (Exportify CSV, Spotify data ZIP or any
 * CSV), pick what to bring, let Vegas find each song in YouTube Music, review the doubtful ones and
 * create the playlists.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.importer.DesktopImport
import dev.alextorres.vegas.desktop.importer.ImportPhase
import dev.alextorres.vegas.desktop.importer.ImportReport
import dev.alextorres.vegas.desktop.importer.youTubeSearch
import dev.alextorres.vegas.desktop.ui.Artwork
import dev.alextorres.vegas.desktop.ui.formatTime
import dev.alextorres.vegas.desktop.ui.typingField
import dev.alextorres.vegas.importer.Candidate
import dev.alextorres.vegas.importer.CollectionKind
import dev.alextorres.vegas.importer.ImportSession
import dev.alextorres.vegas.importer.ItemStatus
import dev.alextorres.vegas.importer.SearchKind
import dev.alextorres.vegas.importer.TrackItem
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

@Composable
fun ImportScreen() {
    val deps = LocalVegas.current
    val importer = deps.importer
    val phase by importer.phase.collectAsState()
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text("Importar listas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        when (val p = phase) {
            is ImportPhase.Pick -> PickFiles(p, importer)
            is ImportPhase.Choose -> ChooseCollections(p, importer)
            is ImportPhase.Matching -> Matching(p.session, importer)
            is ImportPhase.Review -> Review(p.session, importer)
            ImportPhase.Writing -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("Creando las listas…", modifier = Modifier.padding(start = 12.dp))
            }
            is ImportPhase.Done -> Done(p.report, importer, onLibrary = { deps.navigator.select(dev.alextorres.vegas.desktop.ui.Destination.LIBRARY) })
        }
    }
}

@Composable
private fun PickFiles(p: ImportPhase.Pick, importer: DesktopImport) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(640.dp)) {
        Text("Trae a Vegas tus listas y tus Me gusta de Spotify (u otra plataforma). Vegas busca cada canción en YouTube Music y te enseña las dudosas antes de crear nada.")
        Text("Cómo sacar tus datos de Spotify", style = MaterialTheme.typography.titleMedium)
        Text("• Rápido: entra en exportify.net con tu cuenta de Spotify y exporta las listas que quieras (o «Export All») y «Liked Songs». Elige aquí los CSV o el ZIP.")
        Text("• Sin webs externas: en spotify.com → Cuenta → Privacidad → «Descargar tus datos» (Datos de la cuenta). Spotify te manda un ZIP en unos días; elígelo aquí tal cual.")
        Text("También vale cualquier CSV con columnas de título y artista (TuneMyMusic, Soundiiz, hecho a mano…).", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !p.loading, onClick = { importer.load(chooseFiles()) }) { Text("Elegir archivos…") }
            if (p.loading) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp))
        }
        p.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private fun chooseFiles(): List<File> {
    val dialog = FileDialog(null as Frame?, "Elegir archivos exportados", FileDialog.LOAD).apply {
        isMultipleMode = true
        setFilenameFilter { _, name -> name.lowercase().let { it.endsWith(".csv") || it.endsWith(".zip") || it.endsWith(".json") || it.endsWith(".tsv") || it.endsWith(".txt") } }
        file = "*.csv;*.zip;*.json"
        isVisible = true
    }
    return dialog.files.orEmpty().toList()
}

@Composable
private fun ChooseCollections(p: ImportPhase.Choose, importer: DesktopImport) {
    val state by p.session.state.collectAsState()
    val merge by importer.mergeInto.collectAsState()
    val bundle = state.bundle
    val liked = bundle.collections.filter { it.kind == CollectionKind.LIKED }.sumOf { it.tracks.size }
    Text(
        "${bundle.platform} · ${bundle.collections.count { it.kind == CollectionKind.PLAYLIST }} listas · ${bundle.trackCount} canciones" +
            if (liked > 0) " · Me gusta: $liked" else "",
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(Modifier.height(8.dp))
    LazyColumn(Modifier.heightIn(max = 520.dp)) {
        itemsIndexed(bundle.collections) { i, c ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { p.session.setSelected(i, i !in state.selected) }.padding(vertical = 4.dp),
            ) {
                Checkbox(i in state.selected, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(DesktopImport.targetName(c, bundle.platform), style = MaterialTheme.typography.bodyLarge)
                    Text("${c.tracks.size} canciones", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (i in p.existing) {
                    Text(if (i in merge) "Añadir a la lista que ya tienes" else "Crear otra lista", style = MaterialTheme.typography.bodySmall)
                    Switch(i in merge, onCheckedChange = { on -> importer.mergeInto.value = if (on) merge + i else merge - i }, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = importer::reset) { Text("Cancelar") }
        Button(enabled = state.selected.isNotEmpty(), onClick = importer::startMatching) { Text("Buscar en YouTube Music") }
    }
}

@Composable
private fun Matching(session: ImportSession, importer: DesktopImport) {
    val state by session.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(560.dp)) {
        Text("Buscando ${state.matched} de ${state.total}…")
        LinearProgressIndicator(progress = { if (state.total == 0) 0f else state.matched.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
        Text(
            "Encontradas ${state.count(ItemStatus.FOUND)} · Dudosas ${state.count(ItemStatus.DOUBTFUL)} · No encontradas ${state.count(ItemStatus.NOT_FOUND) + state.count(ItemStatus.ERROR)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Puedes seguir usando Vegas mientras tanto.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = importer::stopMatching) { Text("Parar y revisar lo encontrado") }
    }
}

private enum class ReviewTab(val label: String) { DOUBTFUL("Dudosas"), MISSING("No encontradas"), FOUND("Encontradas") }

@Composable
private fun Review(session: ImportSession, importer: DesktopImport) {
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Se importarán ${items.count { it.willImport }} de ${items.size} canciones", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (state.toReview.isNotEmpty()) OutlinedButton(onClick = session::acceptAllDoubtful) { Text("Aceptar todas las dudosas") }
        if (pending > 0) OutlinedButton(onClick = importer::startMatching) { Text("Seguir buscando ($pending)") }
        OutlinedButton(onClick = importer::reset) { Text("Cancelar") }
        Button(onClick = importer::write, enabled = items.any { it.willImport }) { Text("Importar") }
    }
    Spacer(Modifier.height(8.dp))
    PrimaryTabRow(selectedTabIndex = tab.ordinal) {
        ReviewTab.entries.forEach { t ->
            Tab(selected = tab == t, onClick = { tab = t }, text = { Text("${t.label} (${byTab.getValue(t).size})") })
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.track.label(), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = listOfNotNull(item.track.album, item.track.durationMs?.let(::formatTime)).joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onSearch) { Text("Buscar…") }
            if (!item.skipped) TextButton(onClick = { session.skip(item.key) }) { Text("Omitir") } else Text("Omitida", style = MaterialTheme.typography.bodySmall)
        }
        item.options.filter { it.score > 0 || it.candidate == item.chosen }.take(3).forEach { option ->
            CandidateRow(option.candidate, selected = option.candidate == item.chosen && !item.skipped) { session.choose(item.key, option.candidate) }
        }
        item.chosen?.takeIf { c -> item.options.none { it.candidate == c } }?.let { CandidateRow(it, selected = !item.skipped) {} }
    }
}

@Composable
private fun CandidateRow(c: Candidate, selected: Boolean, onPick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPick).padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
    ) {
        androidx.compose.material3.RadioButton(selected, onClick = onPick)
        Artwork(c.thumbnailUrl, Modifier.size(36.dp), px = 96)
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(c.artists.joinToString(", "), c.album, c.durationSec?.let { formatTime(it * 1000L) }, if (c.isSong) null else "vídeo").joinToString(" · "),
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
        results = runCatching { youTubeSearch.search(submitted, SearchKind.SONGS) + youTubeSearch.search(submitted, SearchKind.VIDEOS).take(5) }.getOrDefault(emptyList())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.track.label(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth().typingField(), trailingIcon = {
                    TextButton(onClick = { submitted = query }) { Text("Buscar") }
                })
                Spacer(Modifier.height(8.dp))
                val r = results
                when {
                    r == null -> CircularProgressIndicator(Modifier.size(24.dp))
                    r.isEmpty() -> Text("Sin resultados")
                    else -> LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(r, key = { it.videoId }) { c -> CandidateRow(c, selected = false) { onPick(c) } }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Done(report: ImportReport, importer: DesktopImport, onLibrary: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(640.dp)) {
        if (report.error != null) {
            Text("No se pudo terminar la importación: ${report.error}", color = MaterialTheme.colorScheme.error)
        } else {
            Text(
                "Listo: ${if (report.playlists == 1) "1 lista" else "${report.playlists} listas"} con ${report.songs} canciones." +
                    (if (report.duplicates > 0) " ${report.duplicates} ya estaban en la lista y no se repitieron." else "") +
                    if (report.missing.isNotEmpty()) " ${report.missing.size} no se importaron." else "",
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Las listas nuevas llegarán al móvil en la próxima sincronización.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (report.missing.isNotEmpty()) {
            OutlinedButton(onClick = {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(report.missing.joinToString("\n") { it.label() }), null)
            }) { Text("Copiar las que faltan") }
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(report.missing) { Text(it.label(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = importer::reset) { Text("Importar más") }
            Button(onClick = { importer.reset(); onLibrary() }) { Text("Ir a la biblioteca") }
        }
    }
}

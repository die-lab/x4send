package dev.diegocarli.x4send

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

const val TAB_LIBRARY = 0
const val TAB_SENDS = 1
const val TAB_DEVICE = 2

fun fmtSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun JobState.active() = this == JobState.Queued || this == JobState.Converting || this == JobState.Uploading

private val Ink: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Rule: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
private val Track: Color @Composable get() = MaterialTheme.colorScheme.surfaceVariant
private val Paper: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
private val Mid: Color @Composable get() = MaterialTheme.colorScheme.secondary

@Composable
private fun rememberPicker(onPicked: (List<android.net.Uri>) -> Unit) =
    LocalContext.current.let { ctx ->
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            uris.forEach {
                try {
                    ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {
                }
            }
            if (uris.isNotEmpty()) onPicked(uris)
        }
    }

// ---------------------------------------------------------------- struttura

@Composable
fun App(vm: MainViewModel, dark: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(TAB_LIBRARY) }
    val request by vm.tabRequest.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val showGuide by vm.showGuide.collectAsStateWithLifecycle()

    LaunchedEffect(request) {
        request?.let {
            tab = it
            vm.tabRequest.value = null
        }
    }
    LaunchedEffect(Unit) { vm.refreshLib() }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding(),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                TAB_LIBRARY -> LibraryScreen(vm, dark, onOpenDevice = { tab = TAB_DEVICE })
                TAB_SENDS -> SendScreen(vm, onOpenDevice = { tab = TAB_DEVICE })
                else -> DeviceScreen(vm)
            }
        }
        val active = jobs.count { it.state.active() }
        BottomNav(
            selected = tab,
            sendsLabel = if (active > 0) "Invii · $active" else "Invii",
            onSelect = {
                if (it == TAB_LIBRARY && tab != TAB_LIBRARY) vm.refreshLib()
                tab = it
            },
        )
    }

    if (showGuide) GuideDialog(onDismiss = vm::closeGuide)
}

@Composable
private fun BottomNav(selected: Int, sendsLabel: String, onSelect: (Int) -> Unit) {
    Column {
        HorizontalDivider(thickness = 1.dp, color = Ink)
        Row(Modifier.fillMaxWidth().height(60.dp)) {
            listOf("Libreria", sendsLabel, "Dispositivo").forEachIndexed { i, label ->
                if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Rule))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = 14.sp,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == selected) Ink else Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenHeader(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Riga di stato col filetto in inchiostro sopra, come nel design "Carta". */
@Composable
private fun StatusLine(vm: MainViewModel, onOpenDevice: () -> Unit) {
    val host by vm.host.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val ok = connection.startsWith("OK") || connection.startsWith("Trovato")
    Column {
        HorizontalDivider(thickness = 1.dp, color = Ink)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
            Box(
                Modifier
                    .size(8.dp)
                    .then(if (ok) Modifier.background(Ink, CircleShape) else Modifier.border(1.dp, Ink, CircleShape)),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (ok) "Collegato a $host" else host,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenDevice) { Text("Cambia", fontSize = 13.sp, color = Ink) }
        }
        HorizontalDivider(thickness = 1.dp, color = Rule)
    }
}

// ---------------------------------------------------------------- icone disegnate (nessuna dipendenza)

@Composable
private fun PlusIcon(color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val s = 1.8.dp.toPx()
        drawLine(color, Offset(w * 0.2f, w / 2), Offset(w * 0.8f, w / 2), s, StrokeCap.Round)
        drawLine(color, Offset(w / 2, w * 0.2f), Offset(w / 2, w * 0.8f), s, StrokeCap.Round)
    }
}

@Composable
private fun ThemeIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val r = size.minDimension / 2 - 1.dp.toPx()
        drawCircle(color, r, style = Stroke(1.5.dp.toPx()))
        drawArc(color, -90f, 180f, true, topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2))
    }
}

@Composable
private fun RefreshIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val r = size.minDimension / 2 - 2.dp.toPx()
        val s = 1.5.dp.toPx()
        drawArc(color, -60f, 300f, false, topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2, r * 2), style = Stroke(s, cap = StrokeCap.Round))
        val tip = Offset(center.x + r * 0.5f, center.y - r * 0.866f)
        drawLine(color, tip, Offset(tip.x + r * 0.45f, tip.y - r * 0.05f), s, StrokeCap.Round)
        drawLine(color, tip, Offset(tip.x + r * 0.05f, tip.y + r * 0.45f), s, StrokeCap.Round)
    }
}

@Composable
private fun FolderIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.1f, w * 0.25f)
            lineTo(w * 0.4f, w * 0.25f)
            lineTo(w * 0.5f, w * 0.35f)
            lineTo(w * 0.9f, w * 0.35f)
            lineTo(w * 0.9f, w * 0.8f)
            lineTo(w * 0.1f, w * 0.8f)
            close()
        }
        drawPath(p, color, style = Stroke(1.4.dp.toPx()))
    }
}

@Composable
private fun CheckIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val p = Path().apply {
            moveTo(w * 0.2f, w * 0.52f)
            lineTo(w * 0.42f, w * 0.72f)
            lineTo(w * 0.8f, w * 0.3f)
        }
        drawPath(p, color, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------- Libreria (schermata principale)

private enum class Tone { Ink, Paper, Mid }

private fun toneFor(name: String) = Tone.entries[(name.hashCode() and 0x7fffffff) % 3]

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: MainViewModel, dark: Boolean, onOpenDevice: () -> Unit) {
    val path by vm.libPath.collectAsStateWithLifecycle()
    val entries by vm.libItems.collectAsStateWithLifecycle()
    val busy by vm.libBusy.collectAsStateWithLifecycle()
    val error by vm.libError.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val moveItem by vm.moveItem.collectAsStateWithLifecycle()

    var actionsFor by remember { mutableStateOf<RemoteFile?>(null) }
    var toDelete by remember { mutableStateOf<RemoteFile?>(null) }
    var toRename by remember { mutableStateOf<RemoteFile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showMkdir by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val uploadHere = rememberPicker { vm.enqueue(it, folder = path) }

    val dirs = entries.filter { it.isDir }
    val files = entries.filter { !it.isDir }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        ScreenHeader("Libreria") {
            IconButton(onClick = vm::refreshLib, modifier = Modifier.semantics { contentDescription = "Aggiorna" }) { RefreshIcon(Ink) }
            IconButton(
                onClick = { vm.setTheme(if (dark) 1 else 2) },
                modifier = Modifier.semantics { contentDescription = if (dark) "Tema chiaro" else "Tema scuro" },
            ) { ThemeIcon(Ink) }
        }
        StatusLine(vm, onOpenDevice)

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            if (path != "/") {
                TextButton(onClick = vm::upDir, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                    Text("‹ Su", color = Ink, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
            }
            Breadcrumb(path, Modifier.weight(1f))
            TextButton(onClick = { showMkdir = true }) { Text("Nuova cartella", color = Ink, fontSize = 13.sp) }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = Ink, trackColor = Track)
        } else {
            Spacer(Modifier.height(2.dp))
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!busy && error == null && entries.isEmpty()) {
                Text(
                    "Cartella vuota.\nTocca + per aggiungere libri qui.",
                    color = Muted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().padding(top = 8.dp),
            ) {
                items(dirs, key = { "d/" + it.name }, span = { GridItemSpan(maxLineSpan) }) { d ->
                    FolderRow(
                        d,
                        onOpen = { vm.openDir(d.name) },
                        onMore = { actionsFor = d },
                    )
                }
                items(files, key = { "f/" + it.name }) { f ->
                    Column(
                        Modifier.combinedClickable(onClick = { actionsFor = f }, onLongClick = { actionsFor = f }),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Cover(f.name, toneFor(f.name))
                        Text(
                            "${f.name.substringAfterLast('.', "").uppercase()} · ${fmtSize(f.size)}",
                            fontSize = 11.sp,
                            color = Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
            }
        }

        // Invio in corso + pulsante "aggiungi qui"
        val current = jobs.firstOrNull { it.state == JobState.Uploading || it.state == JobState.Converting }
            ?: jobs.firstOrNull { it.state == JobState.Queued }
        val active = jobs.count { it.state.active() }
        HorizontalDivider(thickness = 1.dp, color = Ink)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Column(Modifier.weight(1f)) {
                if (current != null) {
                    val p = if (current.size > 0) current.sent.toFloat() / current.size else 0f
                    Row {
                        Text(
                            "Invio di ${current.name}",
                            fontFamily = FontFamily.Serif,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (current.state == JobState.Uploading) {
                            Text("${(p * 100).toInt()}%", fontSize = 13.sp, color = Muted)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (current.state == JobState.Uploading) {
                        LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(3.dp), color = Ink, trackColor = Track)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp), color = Ink, trackColor = Track)
                    }
                    Text(
                        if (current.state == JobState.Converting) "Conversione in corso · $active in coda" else "$active in coda",
                        fontSize = 11.sp,
                        color = Muted,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                } else {
                    Text("Aggiungi libri in", fontSize = 12.sp, color = Muted)
                    Text(path, fontFamily = FontFamily.Serif, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(14.dp))
            Box(
                Modifier
                    .size(56.dp)
                    .background(Ink, RoundedCornerShape(4.dp))
                    .clickable { uploadHere.launch(arrayOf("*/*")) }
                    .semantics { contentDescription = "Aggiungi libri in questa cartella" },
                contentAlignment = Alignment.Center,
            ) { PlusIcon(MaterialTheme.colorScheme.onPrimary, 26.dp) }
        }
    }

    actionsFor?.let { f ->
        AlertDialog(
            onDismissRequest = { actionsFor = null },
            title = { Text(f.name, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (f.isDir) {
                        TextButton(onClick = {
                            actionsFor = null
                            vm.openDir(f.name)
                        }) { Text("Apri", color = Ink) }
                    } else {
                        Text(fmtSize(f.size), color = Muted, fontSize = 13.sp)
                        TextButton(onClick = {
                            actionsFor = null
                            renameText = f.name
                            toRename = f
                        }) { Text("Rinomina", color = Ink) }
                        TextButton(onClick = {
                            actionsFor = null
                            vm.startMove(f)
                        }) { Text("Sposta in un'altra cartella", color = Ink) }
                    }
                    TextButton(onClick = {
                        actionsFor = null
                        toDelete = f
                    }) { Text(if (f.isDir) "Elimina (solo se vuota)" else "Elimina", color = MaterialTheme.colorScheme.error) }
                    if (f.isDir) {
                        Text(
                            "Il firmware CrossPoint non permette di rinominare o spostare le cartelle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionsFor = null }) { Text("Chiudi", color = Ink) } },
        )
    }

    toRename?.let { f ->
        AlertDialog(
            onDismissRequest = { toRename = null },
            title = { Text("Rinomina", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Nuovo nome") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank() && renameText.trim() != f.name,
                    onClick = {
                        vm.renameRemote(f, renameText)
                        toRename = null
                    },
                ) { Text("Rinomina") }
            },
            dismissButton = { TextButton(onClick = { toRename = null }) { Text("Annulla") } },
        )
    }

    moveItem?.let { f -> MoveDialog(vm, f) }

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminare?", style = MaterialTheme.typography.titleMedium) },
            text = { Text(f.name) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteRemote(f)
                    toDelete = null
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annulla") } },
        )
    }

    if (showMkdir) {
        AlertDialog(
            onDismissRequest = { showMkdir = false },
            title = { Text("Nuova cartella", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Nome") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        vm.makeDir(newName)
                        newName = ""
                        showMkdir = false
                    },
                ) { Text("Crea") }
            },
            dismissButton = { TextButton(onClick = { showMkdir = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun Breadcrumb(path: String, modifier: Modifier = Modifier) {
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (parts.isEmpty()) {
            Text("/", fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium)
        } else {
            Text(
                "/ " + parts.dropLast(1).joinToString("") { "$it / " },
                fontSize = 13.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(parts.last(), fontSize = 13.sp, color = Ink, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(d: RemoteFile, onOpen: () -> Unit, onMore: () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .combinedClickable(onClick = onOpen, onLongClick = onMore),
        ) {
            FolderIcon(Ink)
            Spacer(Modifier.width(12.dp))
            Text(d.name, fontFamily = FontFamily.Serif, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextButton(onClick = onMore) { Text("⋮", color = Ink) }
        }
        HorizontalDivider(thickness = 1.dp, color = Rule)
    }
}

/** Copertina tipografica: il firmware non fornisce miniature, quindi titolo e formato su tre toni. */
@Composable
private fun Cover(fileName: String, tone: Tone) {
    val (bg, fg, border) = when (tone) {
        Tone.Ink -> Triple(Ink, MaterialTheme.colorScheme.onPrimary, Ink)
        Tone.Paper -> Triple(Paper, Ink, Ink)
        Tone.Mid -> Triple(Mid, MaterialTheme.colorScheme.onSecondary, Mid)
    }
    val title = fileName.substringBeforeLast('.').replace('_', ' ')
    val ext = fileName.substringAfterLast('.', "").uppercase()
    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4.3f)
            .background(bg, RoundedCornerShape(2.dp))
            .border(1.dp, border, RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = fg, fontFamily = FontFamily.Serif, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
        Text(ext, color = fg, fontSize = 9.sp, letterSpacing = 0.8.sp)
    }
}

/** Selettore della cartella di destinazione: si naviga tra le cartelle e si conferma "Sposta qui". */
@Composable
private fun MoveDialog(vm: MainViewModel, f: RemoteFile) {
    val path by vm.movePath.collectAsStateWithLifecycle()
    val dirs by vm.moveDirs.collectAsStateWithLifecycle()
    val busy by vm.moveBusy.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = vm::cancelMove,
        title = { Text("Sposta \"${f.name}\"", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text("Destinazione: $path", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = vm::moveUp,
                    enabled = path != "/",
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.padding(vertical = 6.dp),
                ) { Text("‹ Su", color = Ink) }
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Ink, trackColor = Track)
                if (!busy && dirs.isEmpty()) Text("Nessuna sottocartella", style = MaterialTheme.typography.bodySmall, color = Muted)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(dirs, key = { it }) { d ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { vm.moveOpen(d) }.padding(vertical = 10.dp),
                        ) {
                            FolderIcon(Ink)
                            Spacer(Modifier.width(10.dp))
                            Text(d, fontFamily = FontFamily.Serif)
                        }
                        HorizontalDivider(color = Rule)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = vm::confirmMove, enabled = !busy) { Text("Sposta qui") } },
        dismissButton = { TextButton(onClick = vm::cancelMove) { Text("Annulla") } },
    )
}

// ---------------------------------------------------------------- Invii (scelta file e coda)

@Composable
fun SendScreen(vm: MainViewModel, onOpenDevice: () -> Unit) {
    val folder by vm.folder.collectAsStateWithLifecycle()
    val autoSort by vm.autoSort.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()

    val picker = rememberPicker { vm.enqueue(it) }
    val ink = Ink

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
    ) {
        item { ScreenHeader("Invii") }
        item { StatusLine(vm, onOpenDevice) }
        item {
            Column(
                Modifier
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Paper, RoundedCornerShape(4.dp))
                    .drawBehind {
                        drawRoundRect(
                            color = ink,
                            cornerRadius = CornerRadius(4.dp.toPx()),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                        )
                    }
                    .clickable { picker.launch(arrayOf("*/*")) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PlusIcon(Ink, 40.dp)
                Spacer(Modifier.height(12.dp))
                Text("Scegli libri da inviare", fontFamily = FontFamily.Serif, fontSize = 22.sp)
                Spacer(Modifier.height(6.dp))
                Text("oppure Condividi → X4 Send da qualsiasi app", fontSize = 13.sp, color = Muted)
            }
        }
        item {
            Text(
                "Destinazione $folder" + if (autoSort) " · ordinati per autore" else "",
                fontSize = 12.sp,
                color = Muted,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        item {
            Text(
                "EPUB, TXT, XTC e BMP partono cosi' come sono. DOCX, ODT, PDF, RTF, FB2, HTML e Markdown " +
                    "diventano EPUB, le immagini BMP.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        item {
            Column(Modifier.padding(top = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Coda", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (jobs.isNotEmpty()) TextButton(onClick = vm::clearFinished) { Text("Svuota completati", color = Ink, fontSize = 13.sp) }
                }
                HorizontalDivider(thickness = 1.dp, color = Ink)
                if (jobs.isEmpty()) {
                    Text("Nessun invio per ora.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
                }
            }
        }
        items(jobs, key = { it.id }) { job -> JobRow(job, onRetry = { vm.retry(job.id) }) }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun JobRow(job: UploadJob, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(job.name, fontFamily = FontFamily.Serif, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (job.state == JobState.Done) CheckIcon(Ink)
        }
        when (job.state) {
            JobState.Queued -> Text("In coda", fontSize = 12.sp, color = Muted)
            JobState.Converting -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp), color = Ink, trackColor = Track)
                Text("Conversione in corso…", fontSize = 12.sp, color = Muted)
            }
            JobState.Uploading -> {
                val p = if (job.size > 0) job.sent.toFloat() / job.size else 0f
                LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(3.dp), color = Ink, trackColor = Track)
                Text("${fmtSize(job.sent)} di ${fmtSize(job.size)}", fontSize = 12.sp, color = Muted)
            }
            JobState.Done -> {
                val secs = job.millis / 1000.0
                val speed = if (job.millis > 0) job.size / 1024.0 / secs else 0.0
                Text(
                    String.format(
                        Locale.US,
                        "Inviato in %s%s · %s · %.1f s · %.0f KB/s",
                        job.dest ?: "/",
                        job.converted?.let { " ($it)" } ?: "",
                        fmtSize(job.size),
                        secs,
                        speed,
                    ),
                    fontSize = 12.sp,
                    color = Muted,
                )
            }
            JobState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Errore: ${job.error ?: "sconosciuto"}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) { Text("Riprova", color = Ink) }
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = Rule)
}

// ---------------------------------------------------------------- Dispositivo (collegamento e opzioni)

@Composable
fun DeviceScreen(vm: MainViewModel) {
    val host by vm.host.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    val fast by vm.fast.collectAsStateWithLifecycle()
    val autoSort by vm.autoSort.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Dispositivo") {
            TextButton(onClick = vm::openGuide) { Text("Come collegarsi", color = Ink, fontSize = 13.sp) }
        }
        HorizontalDivider(thickness = 1.dp, color = Ink)

        OutlinedTextField(
            value = host,
            onValueChange = vm::setHost,
            label = { Text("Indirizzo dell'X4") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { vm.setHost("crosspoint.local") }) { Text("crosspoint.local", color = Ink, fontSize = 13.sp) }
            TextButton(onClick = { vm.setHost("192.168.4.1") }) { Text("192.168.4.1 (hotspot X4)", color = Ink, fontSize = 13.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = vm::discover, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f)) { Text("Cerca X4") }
            OutlinedButton(onClick = vm::testConnection, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f)) { Text("Prova connessione", color = Ink) }
        }
        Text(connection, fontSize = 13.sp, color = Muted)

        SectionTitle("Invio")
        OutlinedTextField(
            value = folder,
            onValueChange = vm::setFolder,
            label = { Text("Cartella base sull'X4") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SwitchRow("Organizza per autore", "Cartella \"Cognome, Nome\" letta dall'EPUB, creata se manca", autoSort, vm::setAutoSort)
        SwitchRow("Upload veloce (WebSocket)", "Se fallisce ripiega sull'upload HTTP", fast, vm::setFast)

        SectionTitle("Aspetto")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Sistema", "Chiaro", "Scuro").forEachIndexed { i, label ->
                val sel = theme == i
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .then(if (sel) Modifier.background(Ink, RoundedCornerShape(4.dp)) else Modifier.border(1.dp, Rule, RoundedCornerShape(4.dp)))
                        .clickable { vm.setTheme(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 14.sp, color = if (sel) MaterialTheme.colorScheme.onPrimary else Ink)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(thickness = 1.dp, color = Ink)
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(subtitle, fontSize = 12.sp, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun GuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Come collegare l'X4", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Ovunque: hotspot del telefono (consigliato)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "1. Sul telefono attiva l'hotspot personale.\n" +
                        "2. Sull'X4 apri File Transfer e scegli di collegarti a una rete WiFi (non \"Create Hotspot\").\n" +
                        "3. Seleziona l'hotspot del telefono e inserisci la password: solo la prima volta, poi l'X4 lo ricorda.\n" +
                        "4. In Dispositivo premi \"Cerca X4\", oppure scrivi l'IP che compare sullo schermo dell'X4.\n" +
                        "5. Torna in Libreria e tocca + per aggiungere libri.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("A casa", style = MaterialTheme.typography.titleSmall)
                Text(
                    "X4 e telefono sullo stesso WiFi di casa: in File Transfer scegli la rete di casa, " +
                        "poi usa crosspoint.local o l'IP mostrato.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Hotspot dell'X4", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Sull'X4 \"Create Hotspot\", collega il telefono alla rete CrossPoint-Reader e usa 192.168.4.1. " +
                        "Se Android avvisa che la rete non ha internet, scegli di restare connesso.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("Se non si collega", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Con una VPN attiva escludi X4 Send dalla VPN (split tunneling). " +
                        "Controlla che sull'X4 sia ancora aperta la schermata File Transfer.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Ho capito", color = Ink) } },
    )
}

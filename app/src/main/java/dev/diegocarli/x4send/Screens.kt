package dev.diegocarli.x4send

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

/*
 * Struttura dell'app: UNA schermata, la Libreria dell'X4.
 * - Riga di stato in alto: tocco -> pannello "Collegamento" (indirizzo, Cerca X4, guida).
 * - Ingranaggio: pannello "Impostazioni" (cartella base, autore, upload veloce, tema).
 * - Barra in basso: invio in corso (tocco -> pannello "Invii") e pulsante + per aggiungere libri.
 * Se l'X4 non risponde, al posto della griglia compare la scheda "Collega l'X4".
 */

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

private fun isConnected(connection: String) = connection.startsWith("OK") || connection.startsWith("Trovato")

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

private enum class Sheet { None, Connection, Queue, Settings, Wallpapers }

// ---------------------------------------------------------------- struttura

@Composable
fun App(vm: MainViewModel, dark: Boolean) {
    var sheet by remember { mutableStateOf(Sheet.None) }
    val openQueue by vm.openQueue.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val showGuide by vm.showGuide.collectAsStateWithLifecycle()

    LaunchedEffect(openQueue) {
        if (openQueue) {
            sheet = Sheet.Queue
            vm.openQueue.value = false
        }
    }

    // Surface imposta anche il colore del testo (onBackground): senza, il testo resta nero nel tema scuro.
    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            LibraryScreen(
                vm,
                dark,
                onOpenConnection = { sheet = Sheet.Connection },
                onOpenQueue = { sheet = Sheet.Queue },
                onOpenSettings = { sheet = Sheet.Settings },
                onOpenWallpapers = {
                    vm.loadWallpapers()
                    sheet = Sheet.Wallpapers
                },
            )
        }
    }

    when (sheet) {
        Sheet.Connection -> CartaSheet(onDismiss = { sheet = Sheet.None }) { ConnectionSheet(vm) }
        Sheet.Queue -> CartaSheet(onDismiss = { sheet = Sheet.None }) { QueueSheet(vm) }
        Sheet.Settings -> CartaSheet(onDismiss = { sheet = Sheet.None }) { SettingsSheet(vm) }
        Sheet.Wallpapers -> CartaSheet(onDismiss = { sheet = Sheet.None }) { WallpapersSheet(vm) }
        Sheet.None -> {}
    }

    if (showGuide) GuideDialog(onDismiss = vm::closeGuide)

    val share by vm.pendingShare.collectAsStateWithLifecycle()
    share?.let { uris ->
        val n = uris.size
        AlertDialog(
            onDismissRequest = { vm.pendingShare.value = null },
            title = { Text(if (n == 1) "Dove mando la foto?" else "Dove mando le $n foto?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            vm.pendingShare.value = null
                            vm.addWallpapers(uris)
                            sheet = Sheet.Queue
                        },
                        shape = RoundedCornerShape(0.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Sfondo del riposo", fontWeight = FontWeight.SemiBold) }
                    Text("A tutto schermo 480×800, nella cartella degli sfondi dell'X4.", fontSize = 12.sp, color = Muted)
                    OutlinedButton(
                        onClick = {
                            vm.pendingShare.value = null
                            vm.enqueue(uris)
                            sheet = Sheet.Queue
                        },
                        shape = RoundedCornerShape(0.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Ink),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Libreria", color = Ink) }
                    Text("Come immagine da guardare sull'X4, nella cartella base.", fontSize = 12.sp, color = Muted)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { vm.pendingShare.value = null }) { Text("Annulla", color = Ink) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CartaSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Composable
private fun SheetTitle(text: String, action: @Composable () -> Unit = {}) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            action()
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = Ink)
    }
}

// ---------------------------------------------------------------- pannelli

@Composable
private fun ConnectionSheet(vm: MainViewModel) {
    val host by vm.host.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    SheetTitle("Collegamento") {
        TextButton(onClick = vm::openGuide) { Text("Come collegarsi", color = Ink, fontSize = 13.sp) }
    }
    Text(
        "Sull'X4 apri File Transfer. Poi premi Cerca X4, oppure scrivi l'indirizzo che l'X4 mostra sullo schermo.",
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Muted,
    )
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
        Button(onClick = vm::discover, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f).height(48.dp)) { Text("Cerca X4") }
        OutlinedButton(onClick = vm::testConnection, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f).height(48.dp)) { Text("Prova", color = Ink) }
    }
    Text(connection, fontSize = 13.sp, color = if (isConnected(connection)) Ink else Muted)
}

@Composable
private fun QueueSheet(vm: MainViewModel) {
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    SheetTitle("Invii") {
        if (jobs.any { !it.state.active() }) TextButton(onClick = vm::clearFinished) { Text("Svuota completati", color = Ink, fontSize = 13.sp) }
    }
    if (jobs.isEmpty()) {
        Text("Nessun invio per ora. Tocca + nella libreria, oppure condividi un file da un'altra app scegliendo X4 Send.", color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
    Column { jobs.forEach { job -> JobRow(job, onRetry = { vm.retry(job.id) }) } }
}

@Composable
private fun SettingsSheet(vm: MainViewModel) {
    val folder by vm.folder.collectAsStateWithLifecycle()
    val fast by vm.fast.collectAsStateWithLifecycle()
    val autoSort by vm.autoSort.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    SheetTitle("Impostazioni")
    Text("Dove vanno i libri aggiunti dalla cartella principale o condivisi da altre app.", fontSize = 13.sp, color = Muted, lineHeight = 18.sp)
    OutlinedTextField(
        value = folder,
        onValueChange = vm::setFolder,
        label = { Text("Cartella base sull'X4") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    SwitchRow("Organizza per autore", "Sottocartella \"Cognome, Nome\" letta dall'EPUB", autoSort, vm::setAutoSort)
    SwitchRow("Upload veloce (WebSocket)", "Se fallisce ripiega sull'upload HTTP", fast, vm::setFast)
    Text("Tema", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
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
}

// ---------------------------------------------------------------- Libreria (unica schermata)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    vm: MainViewModel,
    dark: Boolean,
    onOpenConnection: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWallpapers: () -> Unit,
) {
    val host by vm.host.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val path by vm.libPath.collectAsStateWithLifecycle()
    val entries by vm.libItems.collectAsStateWithLifecycle()
    val busy by vm.libBusy.collectAsStateWithLifecycle()
    val error by vm.libError.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val folder by vm.folder.collectAsStateWithLifecycle()
    val autoSort by vm.autoSort.collectAsStateWithLifecycle()
    val moveItem by vm.moveItem.collectAsStateWithLifecycle()
    val opening by vm.opening.collectAsStateWithLifecycle()
    val openReady by vm.openReady.collectAsStateWithLifecycle()
    val openError by vm.openError.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    LaunchedEffect(openReady) {
        openReady?.let { file ->
            vm.openReady.value = null
            val msg = launchReader(ctx, file)
            if (msg != null) vm.openError.value = msg
        }
    }

    var actionsFor by remember { mutableStateOf<RemoteFile?>(null) }
    var toDelete by remember { mutableStateOf<RemoteFile?>(null) }
    var toRename by remember { mutableStateOf<RemoteFile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showMkdir by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    // Dalla cartella principale valgono cartella base e ordinamento per autore; altrove si carica nella cartella aperta.
    val atRoot = path == "/"
    val picker = rememberPicker { vm.enqueue(it, folder = if (atRoot) null else path) }

    // La libreria ha risposto almeno una volta: allora l'X4 e' raggiungibile.
    val conn by vm.conn.collectAsStateWithLifecycle()
    val reachable = conn == Conn.Connected
    val dirs = entries.filter { it.isDir }
    val files = entries.filter { !it.isDir }

    val accent = MaterialTheme.colorScheme.tertiary
    val latest = jobs.lastOrNull { it.state == JobState.Done && it.dest != null }
    val folderName = path.trim('/').substringAfterLast('/')

    Column(Modifier.fillMaxSize()) {
        // Riga di stato e icone: tocco sulla riga -> pannello Collegamento.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).clickable(onClick = onOpenConnection),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .then(if (reachable) Modifier.background(accent, CircleShape) else Modifier.border(1.dp, Muted, CircleShape)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when (conn) {
                        Conn.Connected -> "X4 collegato"
                        Conn.Connecting, Conn.Unknown -> "Collegamento…"
                        Conn.Searching -> "Cerco l'X4…"
                        Conn.Offline -> "X4 non trovato · riprovo"
                    },
                    fontSize = 12.sp,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = vm::refreshLib, modifier = Modifier.semantics { contentDescription = "Aggiorna" }) { RefreshIcon(Ink) }
            IconButton(
                onClick = { vm.setTheme(if (dark) 1 else 2) },
                modifier = Modifier.semantics { contentDescription = if (dark) "Tema chiaro" else "Tema scuro" },
            ) { ThemeIcon(Ink) }
            IconButton(onClick = onOpenSettings, modifier = Modifier.semantics { contentDescription = "Impostazioni" }) { GearIcon(Ink) }
        }
        if (busy || conn == Conn.Connecting || conn == Conn.Searching) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(1.dp), color = accent, trackColor = Color.Transparent)
        } else {
            Spacer(Modifier.height(1.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Titolo editoriale
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = 4.dp)) {
                        if (!atRoot) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = vm::upDir, contentPadding = PaddingValues(horizontal = 0.dp)) {
                                    Text("‹ Su", color = Ink, fontSize = 13.sp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Breadcrumb(path, Modifier.weight(1f))
                            }
                        }
                        Text(
                            if (atRoot) "La tua\nlibreria" else folderName,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = if (atRoot) 6.dp else 0.dp),
                        )
                    }
                }

                // Appena arrivato: l'ultimo libro inviato in questa sessione.
                if (latest != null) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val shown = latest.sentName ?: latest.name
                        val title = shown.substringBeforeLast('.').replace('_', ' ')
                        val where = latest.dest!!.trim('/').substringAfterLast('/').ifEmpty { "/" }
                        Column {
                            HorizontalDivider(thickness = 1.dp, color = Ink)
                            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Box(
                                    Modifier
                                        .width(88.dp)
                                        .aspectRatio(3f / 4.4f)
                                        .background(accent)
                                        .padding(10.dp),
                                ) {
                                    Text(title, color = MaterialTheme.colorScheme.onTertiary, fontFamily = FontFamily.Serif, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("APPENA ARRIVATO", color = accent, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(6.dp))
                                    Text(title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 25.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    Text(where, fontFamily = FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontSize = 15.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (canOpenOnPhone(shown)) {
                                        TextButton(
                                            onClick = { vm.openRemote(vm.join(latest.dest!!, shown), shown) },
                                            contentPadding = PaddingValues(horizontal = 0.dp),
                                        ) { Text("Apri sul telefono →", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = Rule)
                        }
                    }
                }

                // Senza X4: spiega cosa fare al posto degli scaffali.
                if (entries.isEmpty() && (conn == Conn.Offline || conn == Conn.Searching || (!busy && error != null))) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ConnectPanel(
                            if (conn == Conn.Searching) "Sto cercando l'X4 sulla rete…" else error ?: connection,
                            searching = conn == Conn.Searching,
                            onSearch = vm::discover,
                            onOpenConnection = onOpenConnection,
                            onGuide = vm::openGuide,
                        )
                    }
                } else {
                    error?.let { e ->
                        item(span = { GridItemSpan(maxLineSpan) }) { Text(e, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                    }
                    if (atRoot && reachable) {
                        item(span = { GridItemSpan(maxLineSpan) }) { WallpapersEntry(onOpenWallpapers) }
                    }
                    if (dirs.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader("Cartelle", "${dirs.size}") }
                        items(dirs, key = { "d/" + it.name }, span = { GridItemSpan(maxLineSpan) }) { d ->
                            FolderRow(d, onOpen = { vm.openDir(d.name) }, onMore = { actionsFor = d })
                        }
                    }
                    if (files.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SectionHeader(if (atRoot) "Libri" else folderName, if (files.size == 1) "1 libro" else "${files.size} libri")
                        }
                        items(files, key = { "f/" + it.name }) { f ->
                            Column(
                                Modifier.combinedClickable(
                                    onClick = { if (canOpenOnPhone(f.name)) vm.openOnPhone(f) else actionsFor = f },
                                    onLongClick = { actionsFor = f },
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Cover(f.name, toneFor(f.name))
                                Text(
                                    "${f.name.substringAfterLast('.', "").uppercase()} · ${fmtSize(f.size)}",
                                    fontSize = 10.sp,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (!busy && error == null && entries.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                "Questa cartella e' vuota. Aggiungi il primo libro qui sotto.",
                                fontFamily = FontFamily.Serif,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                fontSize = 16.sp,
                                color = Muted,
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                }
            }
        }

        // Invio in corso: riga sottile, tocco -> pannello Invii.
        val current = jobs.firstOrNull { it.state == JobState.Uploading || it.state == JobState.Converting }
            ?: jobs.firstOrNull { it.state == JobState.Queued }
        val active = jobs.count { it.state.active() }
        val failed = jobs.count { it.state == JobState.Failed }
        if (current != null || failed > 0) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenQueue)
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                if (current != null) {
                    val p = if (current.size > 0) current.sent.toFloat() / current.size else 0f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(current.name, fontFamily = FontFamily.Serif, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            if (current.state == JobState.Converting) "conversione" else if (current.state == JobState.Uploading) "${(p * 100).toInt()}%" else "in coda",
                            fontSize = 12.sp,
                            color = Muted,
                        )
                        if (active > 1) Text(" · +${active - 1}", fontSize = 12.sp, color = Muted)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (current.state == JobState.Uploading) {
                        LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = Track)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = Track)
                    }
                } else {
                    Text("$failed non inviati · tocca per riprovare", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Due pulsanti: Nuova cartella e Aggiungi libri.
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        ) {
            OutlinedButton(
                onClick = { showMkdir = true },
                shape = RoundedCornerShape(0.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Ink),
                modifier = Modifier.weight(1f).height(54.dp),
            ) { Text("Cartella", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            Button(
                onClick = { picker.launch(arrayOf("*/*")) },
                shape = RoundedCornerShape(0.dp),
                modifier = Modifier.weight(2f).height(54.dp),
            ) {
                PlusIcon(MaterialTheme.colorScheme.onPrimary, 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("Aggiungi libri", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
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
                        if (canOpenOnPhone(f.name)) {
                            TextButton(onClick = {
                                actionsFor = null
                                vm.openOnPhone(f)
                            }) { Text("Apri sul telefono", color = Ink, fontWeight = FontWeight.SemiBold) }
                        } else {
                            Text("I file XTC sono impaginati per l'X4 e non si aprono sul telefono.", fontSize = 12.sp, color = Muted)
                        }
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
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text("Nuovo nome") })
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank() && renameText.trim() != f.name,
                    onClick = {
                        vm.renameRemote(f, renameText)
                        toRename = null
                    },
                ) { Text("Rinomina", color = Ink) }
            },
            dismissButton = { TextButton(onClick = { toRename = null }) { Text("Annulla", color = Ink) } },
        )
    }

    moveItem?.let { f -> MoveDialog(vm, f) }

    opening?.let { (name, bytes) ->
        val total = entries.firstOrNull { it.name == name }?.size ?: 0L
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Apro sul telefono", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(name, fontFamily = FontFamily.Serif)
                    if (total > 0) {
                        LinearProgressIndicator(progress = { (bytes.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Ink, trackColor = Track)
                        Text("${fmtSize(bytes)} di ${fmtSize(total)}", fontSize = 12.sp, color = Muted)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Ink, trackColor = Track)
                    }
                }
            },
            confirmButton = { TextButton(onClick = vm::cancelOpen) { Text("Annulla", color = Ink) } },
        )
    }

    openError?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.openError.value = null },
            title = { Text("Non riesco ad aprirlo", style = MaterialTheme.typography.titleMedium) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { vm.openError.value = null }) { Text("Ok", color = Ink) } },
        )
    }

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
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annulla", color = Ink) } },
        )
    }

    if (showMkdir) {
        AlertDialog(
            onDismissRequest = { showMkdir = false },
            title = { Text("Nuova cartella", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, label = { Text("Nome") })
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        vm.makeDir(newName)
                        newName = ""
                        showMkdir = false
                    },
                ) { Text("Crea", color = Ink) }
            },
            dismissButton = { TextButton(onClick = { showMkdir = false }) { Text("Annulla", color = Ink) } },
        )
    }
}

@Composable
private fun PictureIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val st = 1.4.dp.toPx()
        drawRect(color, topLeft = Offset(w * 0.12f, w * 0.18f), size = Size(w * 0.76f, w * 0.64f), style = Stroke(st))
        val p = Path().apply {
            moveTo(w * 0.18f, w * 0.74f)
            lineTo(w * 0.42f, w * 0.48f)
            lineTo(w * 0.58f, w * 0.62f)
            lineTo(w * 0.68f, w * 0.54f)
            lineTo(w * 0.82f, w * 0.74f)
        }
        drawPath(p, color, style = Stroke(st))
        drawCircle(color, w * 0.06f, center = Offset(w * 0.66f, w * 0.34f))
    }
}

/** Voce in cima alla libreria che apre gli sfondi del riposo. */
@Composable
private fun WallpapersEntry(onOpen: () -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        HorizontalDivider(thickness = 1.dp, color = Ink)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onOpen),
        ) {
            PictureIcon(MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Sfondi del riposo", fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("Le immagini che l'X4 mostra quando dorme", fontSize = 12.sp, color = Muted)
            }
            Text("›", fontSize = 20.sp, color = Ink)
        }
        HorizontalDivider(thickness = 1.dp, color = Rule)
    }
}

@Composable
private fun WallpapersSheet(vm: MainViewModel) {
    val walls by vm.wallpapers.collectAsStateWithLifecycle()
    val thumbs by vm.wallThumbs.collectAsStateWithLifecycle()
    val busy by vm.wallBusy.collectAsStateWithLifecycle()
    val error by vm.wallError.collectAsStateWithLifecycle()
    val folder by vm.wallFolder.collectAsStateWithLifecycle()
    var viewing by remember { mutableStateOf<Wallpaper?>(null) }
    var toDelete by remember { mutableStateOf<Wallpaper?>(null) }
    val picker = rememberPicker { vm.addWallpapers(it) }
    val priority = walls.firstOrNull { it.folder == "/" }

    SheetTitle("Sfondi") {
        TextButton(onClick = vm::loadWallpapers) { Text("Aggiorna", color = Ink, fontSize = 13.sp) }
    }
    Text(
        if (priority != null) {
            "C'e' sleep.bmp nella radice: l'X4 mostra sempre quella, le altre restano inutilizzate finche' non la elimini."
        } else {
            "Ogni volta che va in riposo l'X4 ne sceglie una a caso" + (folder?.let { " dalla cartella $it" } ?: "") +
                ". Sull'X4: Impostazioni › Display › Sleep Screen › Custom."
        },
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Muted,
    )
    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = MaterialTheme.colorScheme.tertiary, trackColor = Track)
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    if (!busy && error == null && walls.isEmpty()) {
        Text(
            "Nessuno sfondo sull'X4. Aggiungi una foto, o condividila da Galleria scegliendo X4 Send: diventa un BMP 480×800 in scala di grigi, il formato che serve al firmware.",
            fontFamily = FontFamily.Serif,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            fontSize = 15.sp,
        )
    }
    walls.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEach { w ->
                Column(Modifier.weight(1f).clickable { viewing = w }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WallpaperThumb(thumbs[w.path], Modifier.fillMaxWidth())
                    Text(
                        if (w.folder == "/") "sleep.bmp · priorita'" else w.name.substringBeforeLast('.'),
                        fontSize = 11.sp,
                        color = if (w.folder == "/") MaterialTheme.colorScheme.tertiary else Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Button(
        onClick = { picker.launch(arrayOf("image/*")) },
        shape = RoundedCornerShape(0.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 4.dp),
    ) {
        PlusIcon(MaterialTheme.colorScheme.onPrimary, 18.dp)
        Spacer(Modifier.width(8.dp))
        Text("Aggiungi sfondi", fontWeight = FontWeight.SemiBold)
    }

    viewing?.let { w ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(w.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperThumb(thumbs[w.path], Modifier.width(210.dp))
                    Text("${w.path} · ${fmtSize(w.size)}", fontSize = 12.sp, color = Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewing = null
                    vm.openRemote(w.path, w.name)
                }) { Text("Apri sul telefono", color = Ink) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewing = null
                    toDelete = w
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
        )
    }
    toDelete?.let { w ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminare lo sfondo?", style = MaterialTheme.typography.titleMedium) },
            text = { Text(w.name) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteWallpaper(w)
                    toDelete = null
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Annulla", color = Ink) } },
        )
    }
}

/** Miniatura in proporzione 480×800; finche' non arriva mostra un riquadro vuoto. */
@Composable
private fun WallpaperThumb(bitmap: android.graphics.Bitmap?, modifier: Modifier) {
    Box(
        modifier
            .aspectRatio(480f / 800f)
            .background(Paper)
            .border(1.dp, Rule),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.width(32.dp).height(2.dp), color = Muted, trackColor = Color.Transparent)
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: String) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(count, fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = Ink)
    }
}

/** Al posto della griglia quando l'X4 non risponde: spiega cosa fare, senza mandare l'utente altrove. */
@Composable
private fun ConnectPanel(error: String, searching: Boolean, onSearch: () -> Unit, onOpenConnection: () -> Unit, onGuide: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Collega l'X4", style = MaterialTheme.typography.headlineSmall)
        Text(
            "1. Sull'X4 apri File Transfer.\n" +
                "2. Collegalo all'hotspot del telefono o al WiFi di casa.\n" +
                "3. Premi Cerca X4.",
            fontSize = 15.sp,
            lineHeight = 24.sp,
        )
        Button(onClick = onSearch, enabled = !searching, shape = RoundedCornerShape(4.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (searching) "Ricerca in corso…" else "Cerca X4", fontSize = 16.sp)
        }
        Text("Riprovo anche da solo per un paio di minuti, e appena il telefono si collega a un WiFi.", fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onOpenConnection, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f)) { Text("Scrivi indirizzo", color = Ink) }
            OutlinedButton(onClick = onGuide, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f)) { Text("Guida", color = Ink) }
        }
        Text(error, fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
    }
}

@Composable
private fun GearIcon(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val c = center
        val r = size.minDimension / 2
        val s = 1.5.dp.toPx()
        drawCircle(color, r * 0.32f, style = Stroke(s))
        drawCircle(color, r * 0.68f, style = Stroke(s))
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val cos = Math.cos(a).toFloat()
            val sin = Math.sin(a).toFloat()
            drawLine(color, Offset(c.x + cos * r * 0.68f, c.y + sin * r * 0.68f), Offset(c.x + cos * r * 0.95f, c.y + sin * r * 0.95f), s * 1.4f, StrokeCap.Round)
        }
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

private enum class Tone { Ink, Paper, Mid }

private fun toneFor(name: String) = Tone.entries[(name.hashCode() and 0x7fffffff) % 3]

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
        Tone.Paper -> Triple(Paper, Ink, Paper)
        Tone.Mid -> Triple(Mid, MaterialTheme.colorScheme.onSecondary, Mid)
    }
    val title = fileName.substringBeforeLast('.').replace('_', ' ')
    val ext = fileName.substringAfterLast('.', "").uppercase()
    Column(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4.3f)
            .background(bg)
            .border(1.dp, border)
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
                        "4. In app tocca la riga di stato in alto e premi \"Cerca X4\", oppure scrivi l'IP che compare sullo schermo dell'X4.\n" +
                        "5. Tocca + per aggiungere libri.",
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

private fun canOpenOnPhone(name: String) = name.substringAfterLast('.', "").lowercase() !in setOf("xtc", "xtch")

/** Tipo MIME per le app di lettura, dall'estensione del file. */
private fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "epub" -> "application/epub+zip"
    "txt" -> "text/plain"
    "md" -> "text/markdown"
    "html", "htm" -> "text/html"
    "pdf" -> "application/pdf"
    "bmp" -> "image/bmp"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    else -> "application/octet-stream"
}

/**
 * Passa il file scaricato a un'app di lettura installata (Play Libri, ReadEra, Librera...).
 * Ritorna un messaggio d'errore da mostrare, oppure null se un'app si e' aperta.
 */
private fun launchReader(ctx: android.content.Context, file: File): String? {
    val ext = file.extension.lowercase()
    if (ext == "xtc" || ext == "xtch") {
        return "I file XTC/XTCH sono pagine gia' impaginate per lo schermo dell'X4: nessuna app del telefono sa aprirli."
    }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeFor(file.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        ctx.startActivity(view)
        null
    } catch (e: ActivityNotFoundException) {
        if (ext == "epub") {
            "Sul telefono non c'e' un'app che legge gli EPUB. Installane una (per esempio Google Play Libri, ReadEra o Librera) e riprova."
        } else {
            "Sul telefono non c'e' un'app che apre i file .$ext."
        }
    }
}

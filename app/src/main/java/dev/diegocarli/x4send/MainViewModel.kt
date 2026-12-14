package dev.diegocarli.x4send

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Immagine di sfondo per il riposo dell'X4 (Sleep Screen "Custom"). */
data class Wallpaper(val path: String, val name: String, val size: Long, val folder: String)

/** Stato del collegamento con l'X4, mostrato nella riga in alto. */
enum class Conn { Unknown, Connecting, Searching, Connected, Offline }

enum class JobState { Queued, Converting, Uploading, Done, Failed }

data class UploadJob(
    val id: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
    val state: JobState = JobState.Queued,
    val sent: Long = 0,
    val error: String? = null,
    val millis: Long = 0,
    val dest: String? = null,
    /** Es. "DOCX → EPUB" se il file e' stato convertito prima dell'invio. */
    val converted: String? = null,
    /** Cartella scelta dalla Libreria ("Carica qui"): vince su cartella base e ordinamento per autore. */
    val folder: String? = null,
    /** Nome con cui il file e' finito sull'X4 (dopo l'eventuale conversione). */
    val sentName: String? = null,
    /** Sfondo del riposo: l'immagine viene convertita a tutto schermo 480x800. */
    val wallpaper: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    private val prefs = Prefs(ctx)
    private val client = X4Client(ctx)

    val host = MutableStateFlow(prefs.host)
    val folder = MutableStateFlow(prefs.folder)
    val fast = MutableStateFlow(prefs.fast)
    val autoSort = MutableStateFlow(prefs.autoSort)
    val connection = MutableStateFlow("Non verificata")
    val conn = MutableStateFlow(Conn.Unknown)
    val showGuide = MutableStateFlow(!prefs.guideSeen)
    val jobs = MutableStateFlow<List<UploadJob>>(emptyList())

    /** Tema: 0 = sistema, 1 = chiaro, 2 = scuro. */
    val theme = MutableStateFlow(prefs.theme)

    /** Foto condivise da un'altra app: l'utente sceglie se sono sfondi del riposo o vanno in libreria. */
    val pendingShare = MutableStateFlow<List<Uri>?>(null)

    /** Apre il pannello della coda (es. dopo una condivisione da un'altra app). */
    val openQueue = MutableStateFlow(false)

    val libPath = MutableStateFlow("/")
    val libItems = MutableStateFlow<List<RemoteFile>>(emptyList())
    val libBusy = MutableStateFlow(false)
    val libError = MutableStateFlow<String?>(null)

    /** Libro da aprire sul telefono: nome del file e byte scaricati (null = nessun download in corso). */
    val opening = MutableStateFlow<Pair<String, Long>?>(null)

    /** File scaricato e pronto da passare a un'app di lettura. */
    val openReady = MutableStateFlow<File?>(null)

    /** Errore dell'ultima apertura sul telefono. */
    val openError = MutableStateFlow<String?>(null)

    /** true se l'ultimo caricamento della libreria e' riuscito (l'X4 risponde). */
    val libOk = MutableStateFlow(false)

    /** Selettore della cartella di destinazione per "Sposta". */
    val moveItem = MutableStateFlow<RemoteFile?>(null)
    private var moveFrom = "/"
    val movePath = MutableStateFlow("/")
    val moveDirs = MutableStateFlow<List<String>>(emptyList())
    val moveBusy = MutableStateFlow(false)

    private var nextId = 1L
    private var worker: Job? = null

    fun setHost(v: String) {
        host.value = v
        prefs.host = v
    }

    fun setFolder(v: String) {
        folder.value = v
        prefs.folder = v
    }

    fun setFast(v: Boolean) {
        fast.value = v
        prefs.fast = v
    }

    fun setAutoSort(v: Boolean) {
        autoSort.value = v
        prefs.autoSort = v
    }

    fun setTheme(v: Int) {
        theme.value = v
        prefs.theme = v
    }

    fun openGuide() {
        showGuide.value = true
    }

    fun closeGuide() {
        showGuide.value = false
        prefs.guideSeen = true
    }

    private var lastOk = 0L
    private var connectJob: Job? = null

    private fun markOk(h: String) {
        conn.value = Conn.Connected
        lastOk = System.currentTimeMillis()
        prefs.knownHosts = listOf(h) + prefs.knownHosts
    }

    /**
     * Si assicura che l'X4 risponda: prova l'indirizzo salvato e, se non va, lo cerca sulla rete
     * (gli IP dell'hotspot cambiano spesso) e aggiorna l'indirizzo. Ritorna true se l'ha trovato.
     */
    private suspend fun ensureConnected(force: Boolean = false): Boolean {
        if (!force && conn.value == Conn.Connected && System.currentTimeMillis() - lastOk < 20_000) return true
        conn.value = Conn.Connecting
        val h = host.value
        val direct = try {
            client.status(h)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (direct != null) {
            connection.value = "OK - firmware ${direct.version} - ${direct.mode} - ${direct.ip}"
            markOk(h)
            return true
        }
        conn.value = Conn.Searching
        connection.value = "Ricerca dell'X4 sulla rete..."
        val found = try {
            client.discover(known = prefs.knownHosts.filter { it != h })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return if (found != null) {
            setHost(found.first)
            connection.value = "Trovato: ${found.first} - firmware ${found.second.version} - ${found.second.mode}"
            markOk(found.first)
            true
        } else {
            conn.value = Conn.Offline
            connection.value = "X4 non trovato: sull'X4 e' aperto File Transfer? Altrimenti scrivi l'IP che mostra"
            false
        }
    }

    /**
     * Collegamento automatico: all'avvio e quando l'app torna in primo piano. Se l'X4 non c'e',
     * riprova da solo per un paio di minuti (il tempo di accendere hotspot o File Transfer).
     */
    private var lastAuto = 0L

    fun autoConnect() {
        if (connectJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (now - lastAuto < 15_000 && conn.value == Conn.Offline) return
        lastAuto = now
        connectJob = viewModelScope.launch {
            var tries = 0
            while (true) {
                if (ensureConnected(force = true)) {
                    refreshLib()
                    return@launch
                }
                tries++
                if (tries >= 12) return@launch
                kotlinx.coroutines.delay(if (tries < 4) 5_000L else 10_000L)
            }
        }
    }

    /** L'app torna in primo piano: ricollega se e' passato del tempo o non c'era l'X4. */
    fun onResume() {
        if (conn.value != Conn.Connected || System.currentTimeMillis() - lastOk > 60_000) {
            lastAuto = 0
            autoConnect()
        }
    }

    /** Quando compare un WiFi (o si riaggancia), riprova subito se l'X4 mancava. */
    private val netCallback = object : android.net.ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: android.net.Network) {
            if (conn.value != Conn.Connected) {
                lastAuto = 0
                viewModelScope.launch {
                    kotlinx.coroutines.delay(1_500)
                    autoConnect()
                }
            }
        }
    }

    init {
        try {
            val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
            val req = android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm?.registerNetworkCallback(req, netCallback)
        } catch (_: Exception) {
        }
    }

    override fun onCleared() {
        try {
            ctx.getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(netCallback)
        } catch (_: Exception) {
        }
        super.onCleared()
    }

    /** "Cerca X4": ricerca subito, interrompendo l'attesa del collegamento automatico. */
    fun discover() {
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            if (ensureConnected(force = true)) refreshLib()
        }
    }

    fun testConnection() {
        viewModelScope.launch {
            connection.value = "Connessione..."
            connection.value = try {
                val s = client.status(host.value)
                markOk(host.value)
                refreshLib()
                buildString {
                    append("OK - firmware ${s.version} - ${s.mode} - ${s.ip}")
                    if (s.mode == "STA") append(" - ${s.rssi} dBm")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                conn.value = Conn.Offline
                "Errore: ${describe(e)}"
            }
        }
    }

    // ---------------------------------------------------------------- coda di upload

    fun enqueue(uris: List<Uri>, folder: String? = null, wallpaper: Boolean = false) {
        val added = uris.map { uri ->
            val (name, size) = describeUri(uri)
            UploadJob(nextId++, uri, name, size, folder = folder, wallpaper = wallpaper)
        }
        if (added.isEmpty()) return
        jobs.update { it + added }
        pump()
    }

    fun retry(id: Long) {
        patch(id) { it.copy(state = JobState.Queued, sent = 0, error = null) }
        pump()
    }

    fun clearFinished() {
        jobs.update { list ->
            list.filter { it.state == JobState.Queued || it.state == JobState.Converting || it.state == JobState.Uploading }
        }
    }

    private fun pump() {
        if (worker?.isActive == true) return
        worker = viewModelScope.launch {
            while (true) {
                val next = jobs.value.firstOrNull { it.state == JobState.Queued } ?: break
                runJob(next)
            }
        }
    }

    private fun patch(id: Long, f: (UploadJob) -> UploadJob) {
        jobs.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private suspend fun runJob(job: UploadJob) {
        patch(job.id) { it.copy(state = JobState.Uploading, sent = 0, error = null, converted = null) }
        ensureConnected()
        var temp: File? = null
        val started = System.currentTimeMillis()
        try {
            var size = job.size
            var sendName = job.name
            var opener: () -> InputStream = {
                ctx.contentResolver.openInputStream(job.uri) ?: throw IOException("File non leggibile")
            }
            if (!Formats.isNative(job.name)) {
                // L'X4 legge solo EPUB, TXT, XTC e BMP: il resto viene convertito sul telefono.
                if (!Formats.isConvertible(job.name)) throw IOException(Formats.unsupported(job.name))
                patch(job.id) { it.copy(state = JobState.Converting) }
                val source = opener
                val conv = withContext(Dispatchers.IO) { Converter.convert(ctx, job.name, source, ctx.cacheDir, fillScreen = job.wallpaper) }
                temp = conv.file
                sendName = conv.name
                size = conv.file.length()
                opener = { conv.file.inputStream() }
                val label = "${Formats.ext(job.name).uppercase()} → ${Formats.ext(conv.name).uppercase()}"
                patch(job.id) { it.copy(state = JobState.Uploading, converted = label) }
            }
            if (size <= 0) {
                // Dimensione sconosciuta: serve per Content-Length / START, quindi copia in cache.
                val f = File.createTempFile("x4", ".tmp", ctx.cacheDir)
                temp = f
                val source = opener
                withContext(Dispatchers.IO) {
                    source().use { input -> f.outputStream().use { out -> input.copyTo(out) } }
                }
                size = f.length()
                opener = { f.inputStream() }
            }
            val finalSize = size
            val finalOpener = opener
            val base = job.folder ?: normFolder(folder.value)
            var chosen = base
            if (job.folder == null && autoSort.value && sendName.endsWith(".epub", ignoreCase = true)) {
                // Cartella "Cognome, Nome" ricavata dai metadati dell'EPUB; senza autore resta la cartella base.
                val meta = try {
                    withContext(Dispatchers.IO) { EpubMeta.read(finalOpener) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                val authorDir = meta?.authorFolder
                if (authorDir != null) {
                    client.ensureDir(host.value, base, authorDir)
                    chosen = join(base, authorDir)
                }
            }
            val target = chosen
            patch(job.id) { it.copy(dest = target) }

            var last = 0L
            val progress: (Long) -> Unit = { sent ->
                if (sent - last >= 64 * 1024 || sent >= finalSize) {
                    last = sent
                    patch(job.id) { it.copy(sent = sent, size = finalSize) }
                }
            }

            suspend fun send() {
                if (fast.value) {
                    try {
                        client.uploadWs(host.value, target, sendName, finalSize, finalOpener, progress)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Il WebSocket non ha funzionato: ripiega sull'upload HTTP classico.
                        last = 0
                        client.uploadHttp(host.value, target, sendName, finalSize, finalOpener, progress)
                    }
                } else {
                    client.uploadHttp(host.value, target, sendName, finalSize, finalOpener, progress)
                }
            }
            try {
                send()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Rete caduta o IP cambiato: ritrova l'X4 e riprova una volta da capo.
                if (!isNetworkError(e) || !ensureConnected(force = true)) throw e
                last = 0
                patch(job.id) { it.copy(sent = 0) }
                send()
            }
            val elapsed = System.currentTimeMillis() - started
            patch(job.id) { it.copy(state = JobState.Done, sent = finalSize, size = finalSize, millis = elapsed, sentName = sendName) }
            if (job.folder != null && job.folder == libPath.value) refreshLib()
            if (job.folder != null && job.folder == wallFolder.value) loadWallpapers()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            patch(job.id) { it.copy(state = JobState.Failed, error = describe(e)) }
        } catch (e: OutOfMemoryError) {
            patch(job.id) { it.copy(state = JobState.Failed, error = describe(e)) }
        } finally {
            temp?.delete()
        }
    }

    private fun describeUri(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var size = -1L
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (_: Exception) {
        }
        var n = name ?: uri.lastPathSegment ?: "libro.epub"
        // ':' e' il separatore del protocollo WebSocket, '/' e '\' non sono ammessi nei nomi.
        n = n.replace(Regex("[:/\\\\]"), "-")
        if (!n.contains('.')) {
            // Nome senza estensione (succede con alcune condivisioni): la ricava dal tipo MIME.
            val mime = ctx.contentResolver.getType(uri)
            val ext = if (mime == "application/epub+zip") "epub" else mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            if (ext != null) n += ".$ext"
        }
        return n to size
    }

    // ---------------------------------------------------------------- libreria sul dispositivo

    fun refreshLib() {
        viewModelScope.launch {
            libBusy.value = true
            libError.value = null
            try {
                libItems.value = client.list(host.value, libPath.value)
                    .sortedWith(compareByDescending<RemoteFile> { it.isDir }.thenBy { it.name.lowercase() })
                libOk.value = true
                markOk(host.value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                libItems.value = emptyList()
                libOk.value = false
                libError.value = describe(e)
                if (isNetworkError(e)) {
                    conn.value = Conn.Offline
                    autoConnect()
                }
            } finally {
                libBusy.value = false
            }
        }
    }

    fun openDir(name: String) {
        libPath.value = join(libPath.value, name)
        refreshLib()
    }

    fun upDir() {
        val p = libPath.value
        if (p == "/") return
        libPath.value = p.substringBeforeLast('/').ifEmpty { "/" }
        refreshLib()
    }

    private var openJob: Job? = null

    /** Scarica il file dall'X4 nella cache e lo prepara per un'app di lettura sul telefono. */
    fun openOnPhone(f: RemoteFile) = openRemote(join(libPath.value, f.name), f.name)

    /** Apre sul telefono un file dell'X4 dato il suo percorso completo (es. dal riquadro "Appena arrivato"). */
    fun openRemote(fullPath: String, name: String) {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            opening.value = name to 0L
            openError.value = null
            val dir = File(ctx.cacheDir, "aperti").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val dest = File(dir, name.replace('/', '_'))
            try {
                client.download(host.value, fullPath, dest) { n -> opening.value = name to n }
                openReady.value = dest
            } catch (e: CancellationException) {
                dest.delete()
                throw e
            } catch (e: Exception) {
                dest.delete()
                openError.value = describe(e)
            } finally {
                opening.value = null
            }
        }
    }

    fun cancelOpen() {
        openJob?.cancel()
        opening.value = null
    }

    fun deleteRemote(f: RemoteFile) {
        viewModelScope.launch {
            try {
                client.delete(host.value, join(libPath.value, f.name), f.isDir)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                libError.value = describe(e)
            }
            refreshLib()
        }
    }

    fun renameRemote(f: RemoteFile, newName: String) {
        val name = newName.trim().replace(Regex("[/\\\\]"), "-")
        if (name.isEmpty() || name == f.name) return
        viewModelScope.launch {
            try {
                client.rename(host.value, join(libPath.value, f.name), name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                libError.value = describe(e)
            }
            refreshLib()
        }
    }

    fun startMove(f: RemoteFile) {
        moveFrom = libPath.value
        moveItem.value = f
        loadMoveDirs(libPath.value)
    }

    fun cancelMove() {
        moveItem.value = null
    }

    fun moveOpen(name: String) = loadMoveDirs(join(movePath.value, name))

    fun moveUp() {
        val p = movePath.value
        if (p != "/") loadMoveDirs(p.substringBeforeLast('/').ifEmpty { "/" })
    }

    private fun loadMoveDirs(path: String) {
        movePath.value = path
        viewModelScope.launch {
            moveBusy.value = true
            try {
                moveDirs.value = client.list(host.value, path).filter { it.isDir }.map { it.name }.sortedBy { it.lowercase() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                moveDirs.value = emptyList()
                libError.value = describe(e)
            } finally {
                moveBusy.value = false
            }
        }
    }

    /** Sposta il file scelto nella cartella aperta nel selettore. */
    fun confirmMove() {
        val f = moveItem.value ?: return
        val dest = movePath.value
        moveItem.value = null
        if (dest == moveFrom) return
        viewModelScope.launch {
            try {
                client.move(host.value, join(moveFrom, f.name), dest)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                libError.value = describe(e)
            }
            refreshLib()
        }
    }

    fun makeDir(name: String) {
        viewModelScope.launch {
            try {
                client.mkdir(host.value, libPath.value, name.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                libError.value = describe(e)
            }
            refreshLib()
        }
    }

    // ---------------------------------------------------------------- sfondi del riposo

    /**
     * CrossPoint (Sleep Screen = Custom) sceglie a caso un BMP da /.sleep (o /sleep) quando l'X4 va in
     * riposo; un /sleep.bmp nella radice ha la priorita' su tutto. Vedi USER_GUIDE.md del firmware.
     */
    val wallpapers = MutableStateFlow<List<Wallpaper>>(emptyList())
    val wallThumbs = MutableStateFlow<Map<String, android.graphics.Bitmap>>(emptyMap())
    val wallBusy = MutableStateFlow(false)
    val wallError = MutableStateFlow<String?>(null)

    /** Cartella degli sfondi che esiste sull'X4 (null = ancora nessuna). */
    val wallFolder = MutableStateFlow<String?>(null)
    private var wallJob: Job? = null

    fun loadWallpapers() {
        wallJob?.cancel()
        wallJob = viewModelScope.launch {
            wallBusy.value = true
            wallError.value = null
            try {
                val h = host.value
                val root = client.list(h, "/")
                val found = mutableListOf<Wallpaper>()
                root.firstOrNull { !it.isDir && it.name.equals("sleep.bmp", ignoreCase = true) }?.let {
                    found += Wallpaper("/" + it.name, it.name, it.size, "/")
                }
                // Il firmware puo' nascondere le cartelle che iniziano col punto: proviamo comunque ad aprirle.
                val dirs = mutableListOf<String>()
                for (d in listOf(".sleep", "sleep")) {
                    val listed = root.any { it.isDir && it.name == d }
                    val items = try {
                        client.list(h, "/$d")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    if (items == null || (!listed && items.isEmpty())) continue
                    dirs += d
                    items.filter { !it.isDir && it.name.endsWith(".bmp", ignoreCase = true) }
                        .sortedBy { it.name.lowercase() }
                        .forEach { found += Wallpaper("/$d/${it.name}", it.name, it.size, "/$d") }
                }
                wallFolder.value = dirs.firstOrNull()?.let { "/$it" }
                wallpapers.value = found
                wallBusy.value = false
                // Miniature una alla volta (l'ESP32 regge una richiesta per volta), salvate in cache.
                for (w in found) {
                    if (wallThumbs.value.containsKey(w.path)) continue
                    thumbFor(w)?.let { b -> wallThumbs.update { it + (w.path to b) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                wallError.value = describe(e)
            } finally {
                wallBusy.value = false
            }
        }
    }

    private suspend fun thumbFor(w: Wallpaper): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "sfondi").apply { mkdirs() }
        val key = (w.path + ":" + w.size).hashCode().toUInt().toString(16)
        val cached = File(dir, "$key.png")
        if (cached.exists()) {
            android.graphics.BitmapFactory.decodeFile(cached.path)?.let { return@withContext it }
        }
        val tmp = File(dir, "$key.bmp")
        try {
            client.download(host.value, w.path, tmp) {}
            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
            val b = android.graphics.BitmapFactory.decodeFile(tmp.path, opts) ?: return@withContext null
            cached.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            b
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            tmp.delete()
        }
    }

    fun deleteWallpaper(w: Wallpaper) {
        viewModelScope.launch {
            try {
                client.delete(host.value, w.path, false)
                wallThumbs.update { it - w.path }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                wallError.value = describe(e)
            }
            loadWallpapers()
        }
    }

    /** Carica nuove immagini come sfondi: le foto diventano BMP 24 bit (formato richiesto dal firmware). */
    fun addWallpapers(uris: List<Uri>) {
        viewModelScope.launch {
            var target = wallFolder.value ?: detectWallFolder()
            if (target == null) {
                try {
                    client.mkdir(host.value, "/", "sleep")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Gia' esistente o non creabile: l'upload dira' se qualcosa non va.
                }
                target = "/sleep"
                wallFolder.value = target
            }
            enqueue(uris, folder = target, wallpaper = true)
        }
    }

    /** Cerca /.sleep o /sleep sull'X4 senza caricare le miniature. */
    private suspend fun detectWallFolder(): String? {
        val h = host.value
        val root = try {
            client.list(h, "/")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        for (d in listOf(".sleep", "sleep")) {
            if (root.any { it.isDir && it.name == d }) return "/$d".also { wallFolder.value = it }
            val items = try {
                client.list(h, "/$d")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (!items.isNullOrEmpty()) return "/$d".also { wallFolder.value = it }
        }
        return null
    }

    // ---------------------------------------------------------------- utilita'

    fun join(parent: String, name: String) = if (parent == "/") "/$name" else "$parent/$name"

    private fun normFolder(f: String): String {
        var s = f.trim()
        if (!s.startsWith("/")) s = "/$s"
        if (s.length > 1) s = s.trimEnd('/')
        return s.ifEmpty { "/" }
    }

    /** Errori di rete (non risposte dell'X4): conviene ritrovare l'X4 e riprovare. */
    private fun isNetworkError(e: Throwable): Boolean =
        e !is HttpError && (e is IOException || e.cause is IOException)

    private fun describe(e: Throwable): String = when (e) {
        is UnknownHostException -> "indirizzo non trovato: usa l'IP mostrato sullo schermo dell'X4"
        is SocketTimeoutException -> "timeout: l'X4 e' in modalita' File Transfer e sullo stesso WiFi?"
        is ConnectException ->
            if (e.message.orEmpty().contains("ECONNREFUSED")) "l'X4 c'e' ma non accetta connessioni: riapri File Transfer sull'X4"
            else "X4 non raggiungibile: controlla WiFi/hotspot e che sull'X4 sia aperto File Transfer"
        is NoRouteToHostException -> "X4 non raggiungibile: il telefono non e' sulla stessa rete dell'X4"
        is SecurityException -> "permesso di lettura scaduto: riseleziona il file"
        is OutOfMemoryError -> "file troppo grande da convertire sul telefono"
        else -> translate(e.message ?: e.javaClass.simpleName)
    }

    /** Messaggi del web server CrossPoint resi in italiano. */
    private fun translate(m: String): String = when {
        m.contains("Target already exists") -> "esiste gia' un file con questo nome"
        m.contains("Folder already exists") -> "la cartella esiste gia'"
        m.contains("Only files can be renamed") -> "il firmware puo' rinominare solo i file, non le cartelle"
        m.contains("Only files can be moved") -> "il firmware puo' spostare solo i file, non le cartelle"
        m.contains("folder not empty") -> "la cartella non e' vuota: svuotala prima di eliminarla"
        m.contains("protected", ignoreCase = true) -> "elemento protetto dal firmware"
        m.contains("Destination not found") -> "cartella di destinazione non trovata"
        m.contains("Item not found") || m.contains("not found)") -> "file non trovato: aggiorna la libreria"
        m == "HTTP 404" || m.contains("Not found", ignoreCase = true) -> "funzione non disponibile: aggiorna il firmware CrossPoint"
        else -> m
    }
}

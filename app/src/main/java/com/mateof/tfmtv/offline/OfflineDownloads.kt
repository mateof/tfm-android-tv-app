package com.mateof.tfmtv.offline

import android.content.Context
import android.util.Log
import com.mateof.tfmtv.core.ApiException
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.core.apiCall
import com.mateof.tfmtv.core.apiCallNullable
import com.mateof.tfmtv.data.api.LibraryApi
import com.mateof.tfmtv.data.model.LibraryFileDto
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.data.model.WatchUpdateRequest
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.data.repo.Feature
import com.mateof.tfmtv.data.repo.MediaUrls
import com.mateof.tfmtv.data.repo.ServerFeatures
import com.mateof.tfmtv.data.repo.SessionUser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/** A file of the library to download, with what the list of downloads shows of it. */
data class DownloadRequest(val file: LibraryFileDto, val season: Int? = null, val episode: Int? = null, val episodeTitle: String? = null)

/**
 * Movies and episodes kept on this device to watch without a connection.
 *
 * The bytes come from `files/{id}/content?disposition=attachment`, the
 * original file, a split one already joined by the server, resumed with
 * `Range` after a cut. One download at a time, run by
 * [OfflineDownloadService] so it goes on with the app in the background.
 * Each download belongs to the user of the server that made it: others on the
 * same device do not see it.
 */
@Singleton
class OfflineDownloads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: OfflineStore,
    private val storage: OfflineStorage,
    private val prefs: ServerPreferences,
    private val features: ServerFeatures,
    private val api: LibraryApi,
    private val mediaUrls: MediaUrls,
    okHttp: OkHttpClient
) {
    private val client = okHttp.newBuilder().retryOnConnectionFailure(true).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runLock = Mutex()
    private val syncLock = Mutex()

    val data: StateFlow<OfflineData> get() = store.data

    /** The user whose downloads are shown: the one signed in, or offline the last one seen. */
    private val _owner = MutableStateFlow(store.data.value.lastOwner)
    val owner: StateFlow<String?> = _owner.asStateFlow()

    /** False until the server has been reached in this run of the app. */
    private val _online = MutableStateFlow(false)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    fun ownerOf(user: SessionUser): String = "${prefs.current.normalizedBaseUrl}|${user.id}"

    /** The server keeps the permission and progress sent later (`library.offline`) and this user may download. */
    fun allowed(user: SessionUser): Boolean = user.canDownload && features.known(Feature.LIBRARY_OFFLINE)

    fun mine(data: OfflineData, owner: String? = _owner.value): List<OfflineFile> =
        if (owner == null) emptyList() else data.files.filter { it.owner == owner }

    fun titlesOf(data: OfflineData, owner: String? = _owner.value): List<OfflineTitle> =
        if (owner == null) emptyList() else data.titles.filter { it.owner == owner }

    fun entry(channelId: Long, fileId: String): OfflineFile? {
        val owner = _owner.value ?: return null
        return store.data.value.files.firstOrNull { it.owner == owner && it.channelId == channelId && it.fileId == fileId }
    }

    /** The downloaded copy of a file, ready to play; null when it is not complete or not there. */
    fun localFile(fileId: String): File? {
        val owner = _owner.value ?: return null
        val entry = store.data.value.files.firstOrNull { it.owner == owner && it.fileId == fileId && it.isDone } ?: return null
        return File(entry.path).takeIf { it.exists() }
    }

    /** The saved page of a downloaded title. */
    fun title(itemId: String): LibraryItemDetailDto? {
        val owner = _owner.value ?: return null
        return store.data.value.titles.firstOrNull { it.owner == owner && it.itemId == itemId }?.detail
    }

    /** The saved title a downloaded file belongs to. */
    fun titleOfFile(channelId: Long, fileId: String): LibraryItemDetailDto? =
        entry(channelId, fileId)?.let { title(it.itemId) }

    // ----- what the user asks for -----

    /**
     * Queues the files of [item] that are not downloaded yet. Fails, without
     * queueing anything, when the folder does not have room for all of them.
     * @return what to tell the user.
     */
    suspend fun download(item: LibraryItemDetailDto, requests: List<DownloadRequest>, user: SessionUser): String = withContext(Dispatchers.IO) {
        if (!allowed(user)) return@withContext "Este usuario no puede descargar"
        val owner = ownerOf(user)
        remember(owner)
        val current = store.data.value
        val todo = requests.distinctBy { it.file.fileId }
            .filter { r -> current.files.none { it.owner == owner && it.channelId == r.file.channelId && it.fileId == r.file.fileId && it.state != DownloadState.MISSING } }
        if (todo.isEmpty()) return@withContext if (requests.size == 1) "Ya está en descargas" else "Ya está todo en descargas"

        val folder = storage.folder(current.settings.folder)
        val needed = todo.sumOf { it.file.size }
        // What is still to come of the downloads already queued counts too.
        val pendingBytes = current.files.filter { it.state != DownloadState.DONE && it.path.startsWith(folder.path) }.sumOf { (it.size - it.downloaded).coerceAtLeast(0) }
        if (needed + pendingBytes + SPACE_MARGIN > folder.freeBytes) {
            return@withContext "No hay espacio en ${folder.label}: hacen falta ${Format.bytes(needed + pendingBytes)} y quedan ${Format.bytes(folder.freeBytes)}"
        }

        val dir = File(folder.path, safeName(item.title) + "-" + item.id.takeLast(6)).apply { mkdirs() }
        val entries = todo.map { r ->
            OfflineFile(
                owner = owner,
                channelId = r.file.channelId,
                fileId = r.file.fileId,
                fileName = r.file.fileName,
                size = r.file.size,
                itemId = item.id,
                season = r.season ?: r.file.season,
                episode = r.episode ?: r.file.episode,
                episodeTitle = r.episodeTitle,
                path = File(dir, uniqueName(r.file)).absolutePath
            )
        }
        store.update { d ->
            val keys = entries.map { it.key }.toSet()
            d.copy(files = d.files.filterNot { it.key in keys } + entries)
        }
        saveTitle(owner, item)
        OfflineDownloadService.start(context)
        val size = Format.bytes(needed)
        if (entries.size == 1) "Descargando ${entries[0].label(item)} ($size)" else "Descargando ${entries.size} ficheros ($size)"
    }

    suspend fun pause(key: String) = setState(key, DownloadState.PAUSED, onlyIf = setOf(DownloadState.QUEUED, DownloadState.DOWNLOADING))

    suspend fun resume(key: String) {
        setState(key, DownloadState.QUEUED, onlyIf = setOf(DownloadState.PAUSED, DownloadState.FAILED, DownloadState.MISSING))
        OfflineDownloadService.start(context)
    }

    /** Deletes the download, its partial bytes, and its title once nothing of it is left. */
    suspend fun delete(key: String) {
        var removed: OfflineFile? = null
        store.update { d ->
            removed = d.files.firstOrNull { it.key == key }
            d.copy(files = d.files.filterNot { it.key == key })
        }
        removed?.let { deleteBytes(it) }
        dropOrphanTitles()
    }

    suspend fun deleteTitle(itemId: String) {
        val owner = _owner.value ?: return
        mine(store.data.value, owner).filter { it.itemId == itemId }.forEach { delete(it.key) }
    }

    suspend fun setFolder(path: String) = store.update { it.copy(settings = it.settings.copy(folder = path)) }

    suspend fun setDeleteWatched(on: Boolean) {
        store.update { it.copy(settings = it.settings.copy(deleteWatched = on)) }
        if (on) sweepWatched()
    }

    // ----- progress -----

    /** Progress watched on this device: kept with the download so it resumes offline too. */
    suspend fun recordProgress(channelId: Long, fileId: String, positionMs: Long, durationMs: Long, completed: Boolean?) {
        val owner = _owner.value ?: return
        val key = OfflineFile.keyOf(owner, channelId, fileId)
        if (store.data.value.files.none { it.key == key }) return
        val done = completed ?: (durationMs > 0 && positionMs.toDouble() / durationMs >= WATCHED_THRESHOLD)
        store.update { d ->
            d.copy(files = d.files.map {
                if (it.key == key) it.copy(positionMs = positionMs, durationMs = if (durationMs > 0) durationMs else it.durationMs, completed = it.completed || done) else it
            })
        }
    }

    /** Saved position of a downloaded file, for resuming without the server. */
    fun localPosition(channelId: Long, fileId: String): Long? =
        entry(channelId, fileId)?.takeIf { !it.completed }?.positionMs

    /** Progress the server did not get: sent by [sync] with the time it was played. */
    suspend fun queueProgress(channelId: Long, fileId: String, positionMs: Long, durationMs: Long, completed: Boolean?) {
        val owner = _owner.value ?: return
        val pending = PendingProgress(owner, channelId, fileId, positionMs, durationMs, completed, nowIso())
        store.update { d ->
            // Only the last position of a file matters, but a "watched" is never lost.
            val before = d.pending.firstOrNull { it.owner == owner && it.channelId == channelId && it.fileId == fileId }
            val merged = if (before?.completed == true && completed != true) pending.copy(completed = true) else pending
            d.copy(pending = d.pending.filterNot { it === before } + merged)
        }
    }

    /** Deletes what was watched, when the user asked for it. Never what is playing: the player calls this once closed. */
    suspend fun sweepWatched() {
        val data = store.data.value
        if (!data.settings.deleteWatched) return
        val owner = _owner.value ?: return
        mine(data, owner).filter { it.completed && it.isDone }.forEach { delete(it.key) }
    }

    // ----- with the server -----

    /**
     * The app reached the server as [user]: its downloads are the ones shown,
     * the progress watched offline is sent, the titles are checked against
     * what the user may still see, and the queue goes on.
     */
    fun onConnected(user: SessionUser) {
        val owner = ownerOf(user)
        _online.value = true
        scope.launch {
            remember(owner)
            sync(user)
        }
    }

    /** The server could not be reached: the last user's downloads stay available. */
    fun onOffline() {
        _online.value = false
    }

    /** The app signed out: nobody's downloads are shown until someone signs in. */
    fun onSignedOut() {
        _owner.value = null
        scope.launch { store.update { it.copy(lastOwner = null) } }
    }

    private suspend fun remember(owner: String) {
        _owner.value = owner
        if (store.data.value.lastOwner != owner) store.update { it.copy(lastOwner = owner) }
    }

    suspend fun sync(user: SessionUser) = syncLock.withLock {
        val owner = ownerOf(user)
        checkFiles(owner)
        sendPending(owner)
        if (features.has(Feature.LIBRARY_OFFLINE) && !user.canDownload) {
            // The administrator took the permission away: what was downloaded goes too.
            mine(store.data.value, owner).forEach { delete(it.key) }
            return@withLock
        }
        revalidate(owner)
        sweepWatched()
        if (mine(store.data.value, owner).any { it.state == DownloadState.QUEUED || it.state == DownloadState.DOWNLOADING || (it.state == DownloadState.FAILED && it.error == NO_CONNECTION) }) {
            store.update { d -> d.copy(files = d.files.map { if (it.owner == owner && it.state == DownloadState.FAILED && it.error == NO_CONNECTION) it.copy(state = DownloadState.QUEUED, error = null) else it }) }
            OfflineDownloadService.start(context)
        }
    }

    /** A finished download whose file is gone (USB drive removed) is marked; one that came back is fine again. */
    private suspend fun checkFiles(owner: String) {
        store.update { d ->
            d.copy(files = d.files.map { f ->
                if (f.owner != owner) f
                else when {
                    f.state == DownloadState.DONE && !File(f.path).exists() -> f.copy(state = DownloadState.MISSING)
                    f.state == DownloadState.MISSING && File(f.path).exists() -> f.copy(state = DownloadState.DONE)
                    f.state == DownloadState.DOWNLOADING && !runLock.isLocked -> f.copy(state = DownloadState.QUEUED)
                    else -> f
                }
            })
        }
    }

    private suspend fun sendPending(owner: String) {
        for (p in store.data.value.pending.filter { it.owner == owner }) {
            val sent = runCatching {
                apiCallNullable { api.updateWatch(p.channelId, p.fileId, WatchUpdateRequest(p.positionMs, p.durationMs, p.completed, p.playedAt)) }
            }
            val error = sent.exceptionOrNull()
            // Not reachable: try again next time. Refused (gone, no access): it never will be.
            if (error != null && error !is ApiException) return
            if (error != null && (error as ApiException).httpStatus.let { it == null || it >= 500 }) return
            store.update { d -> d.copy(pending = d.pending.filterNot { it == p }) }
        }
    }

    /** Fresh page of every title (progress from other devices); one the user can no longer see is deleted. */
    private suspend fun revalidate(owner: String) {
        for (title in titlesOf(store.data.value, owner)) {
            val result = runCatching { apiCall { api.item(title.itemId) } }
            val error = result.exceptionOrNull()
            if (error is ApiException && (error.httpStatus == 404 || error.httpStatus == 403)) {
                Log.i(TAG, "${title.detail.title} is no longer available to this user: its downloads are deleted")
                deleteTitle(title.itemId)
                continue
            }
            val detail = result.getOrNull() ?: return
            val watched = completedFiles(detail)
            store.update { d ->
                d.copy(
                    titles = d.titles.map { if (it.key == title.key) it.copy(detail = detail, savedAt = System.currentTimeMillis()) else it },
                    files = d.files.map { f ->
                        if (f.owner == owner && f.itemId == title.itemId && "${f.channelId}:${f.fileId}" in watched) f.copy(completed = true) else f
                    }
                )
            }
        }
    }

    private fun completedFiles(detail: LibraryItemDetailDto): Set<String> {
        val files = detail.files + detail.seasons.flatMap { s -> s.episodes.flatMap { e -> e.files } }
        return files.filter { it.watch?.completed == true }.map { "${it.channelId}:${it.fileId}" }.toSet()
    }

    // ----- the queue -----

    /**
     * Downloads what is queued, one at a time, until nothing is left. Called
     * by the service; a second call while one runs returns at once.
     */
    suspend fun runQueue(onChange: () -> Unit) {
        if (!runLock.tryLock()) return
        try {
            while (true) {
                // Only the user signed in: the request goes with its key and its permissions.
                val next = store.data.value.files.firstOrNull { it.state == DownloadState.QUEUED && it.owner == _owner.value }
                    ?: break
                downloadOne(next, onChange)
                onChange()
            }
        } finally {
            runLock.unlock()
        }
    }

    /** What the notification says: the file downloading and how many wait. */
    fun activity(): Pair<OfflineFile?, Int> {
        val files = store.data.value.files
        return files.firstOrNull { it.state == DownloadState.DOWNLOADING } to files.count { it.state == DownloadState.QUEUED && it.owner == _owner.value }
    }

    fun titleName(itemId: String): String =
        store.data.value.titles.firstOrNull { it.itemId == itemId }?.detail?.title.orEmpty()

    private suspend fun downloadOne(entry: OfflineFile, onChange: () -> Unit) {
        val key = entry.key
        setState(key, DownloadState.DOWNLOADING)
        onChange()
        val target = File(entry.path)
        val part = File(entry.path + ".part")
        var attempt = 0
        while (true) {
            val outcome = runCatching { transfer(entry, part, onChange) }
            val current = store.data.value.files.firstOrNull { it.key == key } ?: return // deleted meanwhile
            if (current.state != DownloadState.DOWNLOADING) return // paused meanwhile
            val error = outcome.exceptionOrNull()
            if (error == null) {
                target.delete()
                if (!part.renameTo(target)) {
                    fail(key, "No se pudo guardar el fichero")
                    return
                }
                store.update { d -> d.copy(files = d.files.map { if (it.key == key) it.copy(state = DownloadState.DONE, downloaded = it.size, error = null) else it }) }
                return
            }
            if (error is DownloadRefused) {
                fail(key, error.message ?: "El servidor no da el fichero")
                return
            }
            val noSpace = error.message?.contains("ENOSPC") == true || error.message?.contains("No space", ignoreCase = true) == true
            if (noSpace) {
                fail(key, "No queda espacio en el almacenamiento")
                return
            }
            attempt++
            if (attempt > RETRIES) {
                Log.w(TAG, "Download of ${entry.fileName} stopped: ${error.message}")
                fail(key, NO_CONNECTION)
                return
            }
            delay(RETRY_DELAYS_MS[(attempt - 1).coerceAtMost(RETRY_DELAYS_MS.lastIndex)])
        }
    }

    private class DownloadRefused(message: String) : IOException(message)

    /** Downloads what is missing of [part]; returns when it is complete. */
    private fun transfer(entry: OfflineFile, part: File, onChange: () -> Unit) {
        part.parentFile?.mkdirs()
        var have = if (part.exists()) part.length() else 0L
        if (entry.size in 1..have) return
        val url = mediaUrls.absolute("/api/v1/channels/${entry.channelId}/files/${entry.fileId}/content?disposition=attachment")
            ?: throw DownloadRefused("No hay servidor configurado")
        val request = Request.Builder().url(url)
            .header("Accept-Encoding", "identity")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.code == 416 && entry.size in 1..have -> return
                response.code == 403 -> throw DownloadRefused("Este usuario no puede descargar")
                response.code == 404 -> throw DownloadRefused("El fichero ya no está en el servidor")
                response.code == 200 -> have = 0 // the server sent it whole: start over
                response.code == 206 -> Unit
                response.code >= 500 -> throw IOException("HTTP ${response.code}")
                else -> throw DownloadRefused("El servidor respondió ${response.code}")
            }
            val body = response.body ?: throw IOException("Respuesta vacía")
            FileOutputStream(part, have > 0).use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER)
                    var lastTick = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        have += n
                        val now = System.currentTimeMillis()
                        if (now - lastTick > TICK_MS) {
                            lastTick = now
                            val state = store.data.value.files.firstOrNull { it.key == entry.key }?.state
                            if (state != DownloadState.DOWNLOADING) return // paused or deleted
                            store.setDownloaded(entry.key, have)
                            onChange()
                        }
                    }
                }
            }
            store.setDownloaded(entry.key, have)
            if (entry.size > 0 && have < entry.size) throw IOException("Se cortó en ${have} de ${entry.size}")
        }
    }

    private suspend fun fail(key: String, message: String) {
        store.update { d -> d.copy(files = d.files.map { if (it.key == key) it.copy(state = DownloadState.FAILED, error = message) else it }) }
    }

    private suspend fun setState(key: String, state: String, onlyIf: Set<String>? = null) {
        store.update { d ->
            d.copy(files = d.files.map {
                if (it.key == key && (onlyIf == null || it.state in onlyIf)) it.copy(state = state, error = null) else it
            })
        }
    }

    private fun deleteBytes(file: OfflineFile) {
        runCatching {
            File(file.path).delete()
            File(file.path + ".part").delete()
            File(file.path).parentFile?.takeIf { it.isDirectory && it.list()?.isEmpty() == true }?.delete()
        }
    }

    /** A title with nothing downloaded left goes, with its pictures. */
    private suspend fun dropOrphanTitles() {
        var dropped: List<OfflineTitle> = emptyList()
        store.update { d ->
            val used = d.files.map { "${it.owner}|${it.itemId}" }.toSet()
            dropped = d.titles.filter { it.key !in used }
            d.copy(titles = d.titles.filter { it.key in used })
        }
        val stillUsed = store.data.value.titles.flatMap { it.images.values }.toSet()
        dropped.flatMap { it.images.values }.filter { it !in stillUsed }.forEach { runCatching { File(it).delete() } }
    }

    /** Keeps the page of the title and its pictures, so it shows offline. */
    private suspend fun saveTitle(owner: String, item: LibraryItemDetailDto) {
        store.update { d ->
            val existing = d.titles.firstOrNull { it.owner == owner && it.itemId == item.id }
            val title = existing?.copy(detail = item, savedAt = System.currentTimeMillis()) ?: OfflineTitle(owner, item.id, item)
            d.copy(titles = d.titles.filterNot { it.owner == owner && it.itemId == item.id } + title)
        }
        scope.launch {
            val wanted = buildList {
                item.posterUrl?.let { add(it to "w342") }
                item.backdropUrl?.let { add(it to "w1280") }
                item.seasons.flatMap { it.episodes }.mapNotNull { it.stillUrl }.forEach { add(it to "w300") }
            }
            val images = mutableMapOf<String, String>()
            for ((url, size) in wanted) {
                val local = File(store.imagesDir, sha1(url) + ".jpg")
                if (!local.exists()) {
                    val remote = mediaUrls.libraryImage(url, size) ?: continue
                    runCatching {
                        client.newCall(Request.Builder().url(remote).build()).execute().use { r ->
                            if (!r.isSuccessful) return@use
                            val tmp = File(local.path + ".tmp")
                            r.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                            tmp.renameTo(local)
                        }
                    }
                }
                if (local.exists()) images[url] = local.absolutePath
            }
            store.update { d -> d.copy(titles = d.titles.map { if (it.owner == owner && it.itemId == item.id) it.copy(images = it.images + images) else it }) }
        }
    }

    companion object {
        private const val TAG = "OfflineDownloads"
        /** What is left free on top of the downloads, for the system and the app. */
        private const val SPACE_MARGIN = 300L * 1024 * 1024
        private const val BUFFER = 256 * 1024
        private const val TICK_MS = 700L
        private const val RETRIES = 4
        private val RETRY_DELAYS_MS = longArrayOf(3_000, 10_000, 30_000, 60_000)
        /** Same default as the server (libraryWatchedThreshold). */
        const val WATCHED_THRESHOLD = 0.92
        const val NO_CONNECTION = "Sin conexión con el servidor"

        private fun safeName(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(60).ifBlank { "titulo" }

        private fun uniqueName(file: LibraryFileDto): String {
            val name = safeName(file.fileName)
            return file.fileId.takeLast(6) + "-" + name
        }

        private fun sha1(text: String): String =
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

        fun nowIso(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())
    }
}

/** "Película" or "T1 E3 · Título", for the list of downloads. */
fun OfflineFile.label(item: LibraryItemDetailDto?): String = when {
    episode != null -> "T${season ?: 1} E$episode" + (episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
    else -> item?.title ?: fileName
}

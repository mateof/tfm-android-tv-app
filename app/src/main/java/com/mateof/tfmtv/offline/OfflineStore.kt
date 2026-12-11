package com.mateof.tfmtv.offline

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The downloads of this device, their titles and the progress still to send,
 * in one JSON file. Reads are from memory ([data]); every change is written to
 * disk (atomically: a temporary file renamed over the old one).
 */
@Singleton
class OfflineStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val file = File(context.filesDir, "offline.json")
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _data = MutableStateFlow(read())
    val data: StateFlow<OfflineData> = _data.asStateFlow()

    /** Where the pictures of the downloaded titles are kept (always internal: they are small). */
    val imagesDir: File get() = File(context.filesDir, "offline-images").apply { mkdirs() }

    /** The local copy of a picture of a downloaded title, as a `file:` URI. */
    fun localImage(url: String): String? {
        for (title in _data.value.titles) {
            val path = title.images[url] ?: continue
            val local = File(path)
            if (local.exists()) return local.toURI().toString()
        }
        return null
    }

    private fun read(): OfflineData = runCatching {
        if (file.exists()) json.decodeFromString(OfflineData.serializer(), file.readText()) else OfflineData()
    }.getOrElse {
        Log.w(TAG, "Could not read the downloads: ${it.message}")
        OfflineData()
    }

    /** Applies [change] and saves it. */
    suspend fun update(change: (OfflineData) -> OfflineData): OfflineData = lock.withLock {
        val before = _data.value
        val next = _data.updateAndGet(change)
        if (next != before) write(next)
        next
    }

    /**
     * Progress of a download, many times a second: kept in memory and written
     * at most every few seconds (a crash loses that much, the `.part` file is
     * the truth on resume).
     */
    fun setDownloaded(key: String, bytes: Long) {
        // Atomic: a pause or a delete made meanwhile is never undone by a progress tick.
        _data.update { d -> d.copy(files = d.files.map { if (it.key == key) it.copy(downloaded = bytes) else it }) }
        val now = System.currentTimeMillis()
        if (now - lastProgressWrite > PROGRESS_WRITE_MS) {
            lastProgressWrite = now
            scope.launch { lock.withLock { write(_data.value) } }
        }
    }

    @Volatile
    private var lastProgressWrite = 0L

    private fun write(value: OfflineData) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(OfflineData.serializer(), value))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }.onFailure { Log.w(TAG, "Could not save the downloads: ${it.message}") }
    }

    companion object {
        private const val TAG = "OfflineStore"
        private const val PROGRESS_WRITE_MS = 5_000L
    }
}

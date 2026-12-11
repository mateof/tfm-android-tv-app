package com.mateof.tfmtv.data.repo

import android.util.Log
import com.mateof.tfmtv.core.apiCallNullable
import com.mateof.tfmtv.data.api.LibraryApi
import com.mateof.tfmtv.data.model.WatchStateDto
import com.mateof.tfmtv.data.model.WatchUpdateRequest
import com.mateof.tfmtv.offline.OfflineDownloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Playback progress kept on the server. Every call swallows its errors:
 * playing a video must never depend on the progress being saved.
 */
@Singleton
class WatchRepository @Inject constructor(
    private val api: LibraryApi,
    private val offline: OfflineDownloads
) {
    suspend fun get(channelId: Long, fileId: String): WatchStateDto? = withContext(Dispatchers.IO) {
        if (fileId.isBlank()) return@withContext null
        runCatching { apiCallNullable { api.watch(channelId, fileId) } }
            .onFailure { Log.w(TAG, "Could not read progress of $channelId/$fileId: ${it.message}") }
            .getOrNull()
    }

    /** Position to start from, or 0 when the file was finished or barely started. */
    suspend fun resumePosition(channelId: Long, fileId: String): Long {
        // Without the server, a downloaded file resumes where it was left on this device.
        val state = get(channelId, fileId) ?: return offline.localPosition(channelId, fileId)?.takeIf { it > RESUME_MIN_MS } ?: 0
        return if (!state.completed && state.positionMs > RESUME_MIN_MS) state.positionMs else 0
    }

    /** False when the server did not take it, so the player can say so once. */
    suspend fun save(channelId: Long, fileId: String, positionMs: Long, durationMs: Long, completed: Boolean? = null): Boolean =
        withContext(Dispatchers.IO) {
            // An attachment that is not indexed has no progress to keep.
            if (fileId.isBlank()) return@withContext true
            offline.recordProgress(channelId, fileId, positionMs, durationMs, completed)
            val sent = runCatching {
                apiCallNullable {
                    api.updateWatch(channelId, fileId, WatchUpdateRequest(positionMs, durationMs, completed))
                }
            }.onFailure { Log.w(TAG, "Could not save progress of $channelId/$fileId: ${it.message}") }
            // A downloaded file watched offline: the server gets it once it can be reached.
            if (sent.exceptionOrNull() is java.io.IOException && offline.entry(channelId, fileId) != null) {
                offline.queueProgress(channelId, fileId, positionMs, durationMs, completed)
                return@withContext true
            }
            sent.isSuccess
        }

    /** These two are asked for by the user, so they do throw. */
    suspend fun setWatched(channelId: Long, fileId: String, watched: Boolean) {
        withContext(Dispatchers.IO) {
            apiCallNullable { if (watched) api.markWatched(channelId, fileId) else api.markUnwatched(channelId, fileId) }
        }
    }

    suspend fun forget(channelId: Long, fileId: String) {
        withContext(Dispatchers.IO) { apiCallNullable { api.deleteWatch(channelId, fileId) } }
    }

    companion object {
        private const val TAG = "WatchRepository"
        const val RESUME_MIN_MS = 30_000L
    }
}

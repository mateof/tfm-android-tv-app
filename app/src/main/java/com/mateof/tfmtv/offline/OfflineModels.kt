package com.mateof.tfmtv.offline

import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import kotlinx.serialization.Serializable

/** Where a download is. */
object DownloadState {
    /** Waiting its turn. */
    const val QUEUED = "queued"
    const val DOWNLOADING = "downloading"
    /** Stopped by the user; it goes on from where it was. */
    const val PAUSED = "paused"
    /** Stopped by an error; [OfflineFile.error] says which. */
    const val FAILED = "failed"
    const val DONE = "done"
    /** Downloaded, but the file is no longer there (the USB drive was removed, or it was deleted). */
    const val MISSING = "missing"
}

/**
 * A file kept on this device: a movie or an episode. It belongs to one user of
 * one server ([owner]) and is only shown to it.
 */
@Serializable
data class OfflineFile(
    val owner: String,
    val channelId: Long,
    val fileId: String,
    val fileName: String,
    val size: Long,
    val itemId: String,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    /** Absolute path of the file once complete; while downloading the bytes go to `path.part`. */
    val path: String,
    val state: String = DownloadState.QUEUED,
    val downloaded: Long = 0,
    val error: String? = null,
    /** Progress watched on this device, also offline. */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val completed: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
) {
    val key: String get() = keyOf(owner, channelId, fileId)
    val isDone: Boolean get() = state == DownloadState.DONE
    val progress: Float get() = if (size > 0) (downloaded.toFloat() / size).coerceIn(0f, 1f) else 0f

    companion object {
        fun keyOf(owner: String, channelId: Long, fileId: String) = "$owner|$channelId:$fileId"
    }
}

/** The page of a downloaded title, so it can be shown without the server. */
@Serializable
data class OfflineTitle(
    val owner: String,
    val itemId: String,
    val detail: LibraryItemDetailDto,
    /** Local copies of the pictures: remote URL → file path. */
    val images: Map<String, String> = emptyMap(),
    val savedAt: Long = System.currentTimeMillis()
) {
    val key: String get() = "$owner|$itemId"
}

/** Progress watched while the server could not be reached; sent when it can. */
@Serializable
data class PendingProgress(
    val owner: String,
    val channelId: Long,
    val fileId: String,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean? = null,
    /** ISO 8601, UTC. */
    val playedAt: String
)

/** What the user chose about downloads on this device. */
@Serializable
data class OfflineSettings(
    /** Folder the downloads go to; null: the first one the device offers (internal). */
    val folder: String? = null,
    /** Delete a movie or an episode once watched. */
    val deleteWatched: Boolean = false
)

/** Everything kept in `offline.json`. */
@Serializable
data class OfflineData(
    val files: List<OfflineFile> = emptyList(),
    val titles: List<OfflineTitle> = emptyList(),
    val pending: List<PendingProgress> = emptyList(),
    val settings: OfflineSettings = OfflineSettings(),
    /** Who used the app the last time it reached the server: offline, its downloads are the ones shown. */
    val lastOwner: String? = null
)

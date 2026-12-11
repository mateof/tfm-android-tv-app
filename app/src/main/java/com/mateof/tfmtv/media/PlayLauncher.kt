package com.mateof.tfmtv.media

import com.mateof.tfmtv.data.model.ApiFileDto
import com.mateof.tfmtv.data.repo.MediaUrls
import com.mateof.tfmtv.data.repo.WatchRepository
import com.mateof.tfmtv.offline.OfflineDownloads
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PlayEvent {
    /** Play with the built-in player; [startMs] > 0 resumes. */
    data class Internal(
        val url: String,
        val title: String,
        val channelId: Long,
        /** Blank for an attachment that is not indexed: there is nowhere to keep its progress. */
        val fileId: String,
        val startMs: Long
    ) : PlayEvent

    /** An external player took the URL. */
    data object Handed : PlayEvent

    data class Failed(val message: String) : PlayEvent
}

/**
 * Turns a file into a playback event: external player when configured,
 * otherwise the internal player with the server-side resume position.
 */
@Singleton
class PlayLauncher @Inject constructor(
    private val mediaUrls: MediaUrls,
    private val players: VideoPlayers,
    private val watch: WatchRepository,
    private val offline: OfflineDownloads
) {
    /**
     * @param startMs explicit start position; null asks the server for the
     * saved one (and resumes automatically when there is one worth resuming).
     */
    suspend fun resolve(file: ApiFileDto, channelId: Long, title: String, startMs: Long?): PlayEvent {
        val url = internalUrl(file)
            ?: return PlayEvent.Failed("Este vídeo no tiene URL de reproducción")
        // A downloaded copy always plays inside: other apps cannot read the folder of this one.
        val local = offline.localFile(file.id) != null
        if (!local && players.launchExternal(url, title)) return PlayEvent.Handed
        val start = startMs ?: watch.resumePosition(channelId, file.id)
        return PlayEvent.Internal(url, title, channelId, file.id, start)
    }

    /** The URL of a file for the built-in player, whatever the player setting says. */
    fun internalUrl(file: ApiFileDto): String? =
        offline.localFile(file.id)?.toURI()?.toString() ?: mediaUrls.withKey(file.streamUrl ?: file.downloadUrl)
}

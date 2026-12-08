package com.mateof.tfmtv.media

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * How far ahead the players download. ExoPlayer's default wants 50 s ahead and tops
 * it up all the time, a little every second. Here it fills up to [MAX_MS], waits until
 * less than [MIN_MS] is left and then downloads the next block in one go, so the server
 * (which reads from Telegram) and the network rest in between.
 */
object Buffering {
    /** Under this much ahead it downloads again. */
    const val MIN_MS = 30_000

    /** It downloads up to this much ahead. */
    const val MAX_MS = 60_000

    @OptIn(UnstableApi::class)
    fun loadControl(): LoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_MS,
            MAX_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        .build()
}

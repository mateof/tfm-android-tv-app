package com.mateof.tfmtv.playback.segments

interface SegmentSource {
    val id: String

    suspend fun find(media: MediaIdentity, durationMs: Long): SourceSegments?
}

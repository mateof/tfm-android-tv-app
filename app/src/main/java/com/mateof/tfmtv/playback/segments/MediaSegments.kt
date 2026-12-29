package com.mateof.tfmtv.playback.segments

import com.mateof.tfmtv.data.model.LibraryFileDto
import com.mateof.tfmtv.data.model.LibraryFileStatus
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import kotlinx.serialization.Serializable
import kotlin.math.abs

enum class SegmentType { INTRO, CREDITS }

enum class SkipAction { INTRO, CREDITS, NEXT_EPISODE }

data class Segment(val type: SegmentType, val startMs: Long, val endMs: Long)

@Serializable
data class SourceSegment(
    val type: SegmentType,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val confidence: Double? = null
)

@Serializable
data class SourceSegments(
    val versionDurationMs: Long? = null,
    val segments: List<SourceSegment> = emptyList()
)

data class MediaIdentity(
    val tmdbId: String? = null,
    val imdbId: String? = null,
    val season: Int? = null,
    val episode: Int? = null
) {
    companion object {
        private val imdbFormat = Regex("tt\\d{7,8}")

        fun of(file: LibraryFileDto, item: LibraryItemDetailDto, season: Int? = null, episode: Int? = null): MediaIdentity? {
            if (file.status != LibraryFileStatus.MATCHED) return null
            if (item.isSeries && (season == null || episode == null)) return null
            val tmdb = (item.externalIds["tmdb"] ?: item.providerId.takeIf { item.provider == "tmdb" })
                ?.takeIf { (it.toLongOrNull() ?: 0) > 0 }
            val imdb = (item.externalIds["imdb"] ?: item.imdbId)?.takeIf { it.matches(imdbFormat) }
            if (tmdb == null && imdb == null) return null
            val numberedByImdb = item.isSeries && item.provider == "omdb" && imdb != null
            return MediaIdentity(
                tmdbId = tmdb.takeUnless { numberedByImdb },
                imdbId = imdb,
                season = season.takeIf { item.isSeries },
                episode = episode.takeIf { item.isSeries }
            )
        }
    }
}

data class MediaSegments(val durationMs: Long = 0, val all: List<Segment> = emptyList()) {

    fun at(positionMs: Long): Segment? = all.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

    fun actionFor(segment: Segment, hasNext: Boolean): SkipAction? = when {
        segment.type == SegmentType.INTRO -> SkipAction.INTRO
        hasNext -> SkipAction.NEXT_EPISODE
        contentAfter(segment) >= MIN_CONTENT_AFTER_MS -> SkipAction.CREDITS
        else -> null
    }

    fun reachedCredits(positionMs: Long): Boolean =
        all.any { it.type == SegmentType.CREDITS && positionMs >= it.startMs }

    private fun contentAfter(segment: Segment): Long {
        val laterCredits = all.filter { it.type == SegmentType.CREDITS && it.startMs >= segment.endMs }
        return durationMs - segment.endMs - laterCredits.sumOf { it.endMs - it.startMs }
    }

    companion object {
        const val MAX_DURATION_GAP_MS = 30_000L
        const val MIN_CONFIDENCE = 0.3
        private const val MIN_LENGTH_MS = 2_000L
        private const val MIN_CONTENT_AFTER_MS = 5_000L

        fun of(source: SourceSegments, durationMs: Long): MediaSegments {
            val version = source.versionDurationMs ?: 0
            if (durationMs <= 0 || version <= 0 || abs(version - durationMs) > MAX_DURATION_GAP_MS) return MediaSegments()
            val usable = source.segments
                .filter { it.confidence == null || it.confidence >= MIN_CONFIDENCE }
                .mapNotNull { it.within(durationMs, version) }
                .sortedBy { it.startMs }
            return MediaSegments(durationMs, merged(usable))
        }

        private fun SourceSegment.within(durationMs: Long, versionMs: Long): Segment? {
            val start = when (type) {
                SegmentType.INTRO -> startMs ?: 0
                SegmentType.CREDITS -> startMs ?: return null
            }.coerceIn(0, durationMs)
            val end = when (type) {
                SegmentType.INTRO -> endMs ?: return null
                SegmentType.CREDITS -> endMs?.takeIf { versionMs - it >= MIN_CONTENT_AFTER_MS } ?: durationMs
            }.coerceIn(0, durationMs)
            if (end - start < MIN_LENGTH_MS) return null
            if (type == SegmentType.CREDITS && start < durationMs / 2) return null
            return Segment(type, start, end)
        }

        private fun merged(sorted: List<Segment>): List<Segment> = sorted.fold(emptyList()) { done, next ->
            val last = done.lastOrNull { it.type == next.type }
            if (last == null || next.startMs > last.endMs) done + next
            else done - last + last.copy(endMs = maxOf(last.endMs, next.endMs))
        }
    }
}

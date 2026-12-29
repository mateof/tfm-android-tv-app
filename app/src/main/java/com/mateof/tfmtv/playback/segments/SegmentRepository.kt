package com.mateof.tfmtv.playback.segments

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
data class CachedSegments(val savedAt: Long, val found: SourceSegments? = null)

@Serializable
data class SegmentCache(val entries: Map<String, CachedSegments> = emptyMap())

class SegmentRepository(
    private val source: SegmentSource,
    private val file: File,
    private val json: Json,
    private val now: () -> Long = System::currentTimeMillis,
    private val onFailure: (Throwable) -> Unit = {}
) {
    private val lock = Mutex()
    private var loaded: SegmentCache? = null

    suspend fun segments(media: MediaIdentity, durationMs: Long): MediaSegments = withContext(Dispatchers.IO) {
        try {
            val key = keyOf(media, durationMs)
            val cached = lock.withLock { read().entries[key] }?.takeIf(::fresh)
            val found = if (cached != null) cached.found else source.find(media, durationMs).also { remember(key, it) }
            found?.let { MediaSegments.of(it, durationMs) } ?: MediaSegments()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(e)
            MediaSegments()
        }
    }

    private fun keyOf(media: MediaIdentity, durationMs: Long) =
        listOf(source.id, media.tmdbId, media.imdbId, media.season, media.episode, durationMs / 1000).joinToString("|")

    private fun fresh(entry: CachedSegments): Boolean {
        val life = if (entry.found?.segments.isNullOrEmpty()) EMPTY_LIFE_MS else LIFE_MS
        return now() - entry.savedAt in 0 until life
    }

    private suspend fun remember(key: String, found: SourceSegments?) = lock.withLock {
        val entries = (read().entries.filterValues(::fresh) + (key to CachedSegments(now(), found)))
            .entries.sortedByDescending { it.value.savedAt }
            .take(MAX_ENTRIES)
            .associate { it.key to it.value }
        val next = SegmentCache(entries)
        loaded = next
        write(next)
    }

    private fun read(): SegmentCache = loaded ?: runCatching {
        if (file.exists()) json.decodeFromString(SegmentCache.serializer(), file.readText()) else SegmentCache()
    }.getOrDefault(SegmentCache()).also { loaded = it }

    private fun write(value: SegmentCache) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(SegmentCache.serializer(), value))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }.onFailure(onFailure)
    }

    companion object {
        const val MAX_ENTRIES = 200
        val LIFE_MS = TimeUnit.DAYS.toMillis(7)
        val EMPTY_LIFE_MS = TimeUnit.DAYS.toMillis(1)
    }
}

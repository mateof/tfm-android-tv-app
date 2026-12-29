package com.mateof.tfmtv.playback.segments

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SegmentRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val file by lazy { folder.root.resolve("segments.json") }
    private val media = MediaIdentity("1396", null, 1, 2)
    private val duration = 2_901_000L
    private val data = SourceSegments(duration, listOf(SourceSegment(SegmentType.INTRO, 314_499, 331_126, 0.85)))
    private var time = 1_000_000L
    private var asked = 0

    private fun repository(answer: () -> SourceSegments?) = SegmentRepository(
        object : SegmentSource {
            override val id = "fake"
            override suspend fun find(media: MediaIdentity, durationMs: Long): SourceSegments? {
                asked++
                return answer()
            }
        },
        file, json, now = { time }
    )

    private fun SegmentRepository.ask(media: MediaIdentity = this@SegmentRepositoryTest.media, durationMs: Long = duration) =
        runBlocking { segments(media, durationMs) }

    @Test
    fun `the second time comes from the cache, also after restarting the app`() {
        val first = repository { data }.ask()
        assertEquals(1, first.all.size)
        assertEquals(first, repository { throw IOException() }.ask())
        assertEquals(1, asked)
    }

    @Test
    fun `segments are asked for again after seven days`() {
        val r = repository { data }
        r.ask()
        time += SegmentRepository.LIFE_MS - 1
        r.ask()
        assertEquals(1, asked)
        time += 1
        r.ask()
        assertEquals(2, asked)
    }

    @Test
    fun `a title without data is asked for again after one day`() {
        listOf<SourceSegments?>(null, SourceSegments(duration)).forEachIndexed { i, answer ->
            asked = 0
            val r = repository { answer }
            val title = MediaIdentity("$i")
            r.ask(title)
            time += SegmentRepository.EMPTY_LIFE_MS - 1
            assertTrue(r.ask(title).all.isEmpty())
            assertEquals(1, asked)
            time += 1
            r.ask(title)
            assertEquals(2, asked)
        }
    }

    @Test
    fun `a failure is silent and is not remembered`() {
        var broken = true
        val r = repository { if (broken) throw IOException("offline") else data }
        assertTrue(r.ask().all.isEmpty())
        broken = false
        assertEquals(1, r.ask().all.size)
    }

    @Test
    fun `leaving the video cancels the request instead of taking it for no data`() {
        assertThrows(CancellationException::class.java) { repository { throw CancellationException("closed") }.ask() }
        assertEquals(1, repository { data }.ask().all.size)
    }

    @Test
    fun `each episode and each duration has its own answer`() {
        val r = repository { data }
        r.ask()
        r.ask(media.copy(episode = 3))
        r.ask(durationMs = duration + 5_000)
        assertEquals(3, asked)
    }

    @Test
    fun `only the most recent videos are kept`() {
        val r = repository { data }
        repeat(SegmentRepository.MAX_ENTRIES + 1) {
            time++
            r.ask(media.copy(episode = it))
        }
        assertEquals(SegmentRepository.MAX_ENTRIES, json.decodeFromString<SegmentCache>(file.readText()).entries.size)
        asked = 0
        r.ask(media.copy(episode = SegmentRepository.MAX_ENTRIES))
        assertEquals(0, asked)
        r.ask(media.copy(episode = 0))
        assertEquals(1, asked)
    }

    @Test
    fun `a damaged cache file is as good as none`() {
        file.writeText("{not json")
        assertEquals(1, repository { data }.ask().all.size)
    }

    @Test
    fun `a clock moved back does not keep an answer forever`() {
        val r = repository { data }
        r.ask()
        time -= 500_000
        r.ask()
        assertEquals(2, asked)
    }
}

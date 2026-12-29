package com.mateof.tfmtv.playback.segments

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import retrofit2.HttpException

class TheIntroDbSourceTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    private var asked: Request? = null

    private fun source(code: Int, body: String): TheIntroDbSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            asked = chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return TheIntroDbSource.create(json, "TFM-TV/test", client)
    }

    @Test
    fun `an episode answer keeps its intro, its credits and the duration of its version`() = runBlocking {
        val found = source(
            200,
            """{"tvdb_id":81189,"type":"tv","season":1,"episode":2,"group_duration_ms":2901000,
               "intro":[{"start_ms":314499,"end_ms":331126,"confidence":0.85,"submission_count":31}],
               "recap":[{"start_ms":0,"end_ms":0,"confidence":0.9}],
               "credits":[{"start_ms":2848809,"end_ms":null,"confidence":0.7}]}"""
        ).find(MediaIdentity("1396", "tt0903747", 1, 2), 2_900_000)
        assertEquals(
            SourceSegments(
                2_901_000,
                listOf(
                    SourceSegment(SegmentType.INTRO, 314_499, 331_126, 0.85),
                    SourceSegment(SegmentType.CREDITS, 2_848_809, null, 0.7)
                )
            ),
            found
        )
    }

    @Test
    fun `the tmdb id goes alone with the episode and the real duration`() {
        runBlocking { source(200, "{}").find(MediaIdentity("1396", "tt0903747", 1, 2), 2_900_123) }
        val url = asked!!.url
        assertEquals("api.theintrodb.org", url.host)
        assertEquals("/v4/media", url.encodedPath)
        assertEquals(
            mapOf("tmdb_id" to "1396", "season" to "1", "episode" to "2", "duration_ms" to "2900123", "details" to "true"),
            url.queryParameterNames.associateWith { url.queryParameter(it) }
        )
    }

    @Test
    fun `the imdb id is used when there is no tmdb one`() {
        runBlocking { source(200, "{}").find(MediaIdentity(null, "tt0133093"), 8_178_688) }
        assertEquals(setOf("imdb_id", "duration_ms", "details"), asked!!.url.queryParameterNames)
    }

    @Test
    fun `a title nobody has submitted is no data and not a failure`() = runBlocking {
        assertNull(source(404, """{"error":"No submissions","code":"no_submissions"}""").find(MediaIdentity("1"), 1000))
    }

    @Test
    fun `too many requests and server errors are failures`() {
        listOf(429, 500).forEach { code ->
            assertThrows(HttpException::class.java) { runBlocking { source(code, "{}").find(MediaIdentity("1"), 1000) } }
        }
    }

    @Test
    fun `the app says who it is`() {
        runBlocking { source(200, "{}").find(MediaIdentity("1"), 1000) }
        assertEquals("TFM-TV/test", asked!!.header("User-Agent"))
    }
}

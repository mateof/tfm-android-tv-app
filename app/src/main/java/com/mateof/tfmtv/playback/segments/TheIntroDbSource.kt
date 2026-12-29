package com.mateof.tfmtv.playback.segments

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Serializable
data class IntroDbSegmentDto(
    @SerialName("start_ms") val startMs: Long? = null,
    @SerialName("end_ms") val endMs: Long? = null,
    val confidence: Double? = null
)

@Serializable
data class IntroDbMediaDto(
    @SerialName("group_duration_ms") val groupDurationMs: Long? = null,
    val intro: List<IntroDbSegmentDto> = emptyList(),
    val credits: List<IntroDbSegmentDto> = emptyList()
)

interface TheIntroDbApi {
    @GET("v4/media")
    suspend fun media(
        @Query("tmdb_id") tmdbId: String?,
        @Query("imdb_id") imdbId: String?,
        @Query("season") season: Int?,
        @Query("episode") episode: Int?,
        @Query("duration_ms") durationMs: Long?,
        @Query("details") details: Boolean = true
    ): Response<IntroDbMediaDto>
}

class TheIntroDbSource(private val api: TheIntroDbApi) : SegmentSource {

    override val id = "theintrodb"

    override suspend fun find(media: MediaIdentity, durationMs: Long): SourceSegments? {
        val response = api.media(
            tmdbId = media.tmdbId,
            imdbId = media.imdbId.takeIf { media.tmdbId == null },
            season = media.season,
            episode = media.episode,
            durationMs = durationMs.takeIf { it > 0 }
        )
        if (response.code() == NOT_FOUND) return null
        if (!response.isSuccessful) throw HttpException(response)
        val body = response.body() ?: return null
        return SourceSegments(
            versionDurationMs = body.groupDurationMs,
            segments = body.intro.map { it.toSegment(SegmentType.INTRO) } + body.credits.map { it.toSegment(SegmentType.CREDITS) }
        )
    }

    private fun IntroDbSegmentDto.toSegment(type: SegmentType) = SourceSegment(type, startMs, endMs, confidence)

    companion object {
        private const val BASE_URL = "https://api.theintrodb.org/"
        private const val NOT_FOUND = 404

        fun create(json: Json, userAgent: String, client: OkHttpClient = OkHttpClient()): TheIntroDbSource {
            val own = client.newBuilder()
                .apply {
                    interceptors().add(0) { chain ->
                        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
                    }
                }
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
            val retrofit = Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(own)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
            return TheIntroDbSource(retrofit.create(TheIntroDbApi::class.java))
        }
    }
}

package com.mateof.tfmtv.media

import com.mateof.tfmtv.data.model.VideoDto
import org.junit.Assert.assertEquals
import org.junit.Test

class TrailersTest {

    private fun video(key: String, language: String?, type: String = "Trailer", official: Boolean = true, published: String? = null) =
        VideoDto(key = key, site = "YouTube", type = type, language = language, official = official, publishedAt = published)

    private fun keys(list: List<VideoDto>) = list.map { it.key }

    @Test fun `Spanish first, then English, then any`() {
        assertEquals(listOf("es"), keys(Trailers.pick(listOf(video("en", "en"), video("es", "es"), video("fr", "fr")))))
        assertEquals(listOf("en"), keys(Trailers.pick(listOf(video("en", "en"), video("fr", "fr")))))
        assertEquals(listOf("fr"), keys(Trailers.pick(listOf(video("fr", "fr")))))
        assertEquals(emptyList<String>(), keys(Trailers.pick(emptyList())))
    }

    @Test fun `official trailers first, then teasers, newest first, no clips`() {
        val videos = listOf(
            video("teaser", "es", type = "Teaser"),
            video("old", "es", published = "2020-01-01"),
            video("fan", "es", official = false),
            video("new", "es", published = "2021-01-01"),
            video("clip", "es", type = "Clip")
        )
        assertEquals(listOf("new", "old", "teaser", "fan"), keys(Trailers.pick(videos)))
    }

    @Test fun `labels say what each one is`() {
        assertEquals("Tráiler 1 · Oficial · Español", Trailers.label(video("a", "es"), 0))
        assertEquals("Avance 2 · Inglés", Trailers.label(video("b", "en", type = "Teaser", official = false), 1))
    }
}

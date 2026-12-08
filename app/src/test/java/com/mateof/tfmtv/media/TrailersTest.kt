package com.mateof.tfmtv.media

import com.mateof.tfmtv.data.model.VideoDto
import com.mateof.tfmtv.data.prefs.TrailerPlayer
import com.mateof.tfmtv.media.Trailers.Step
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

    @Test fun `automatic tries SmartTube, then YouTube, then the embedded player`() {
        val plan = Trailers.plan(video("abc", "es"), TrailerPlayer.AUTO)
        val apps = plan.filterIsInstance<Step.App>()
        assertEquals(Step.App("https://www.youtube.com/watch?v=abc", "org.smarttube.stable"), plan.first())
        assertEquals(true, apps.all { it.packageName != null })
        val firstYouTube = apps.indexOfFirst { it.packageName in Trailers.YOUTUBE_PACKAGES }
        assertEquals(true, apps.take(firstYouTube).all { it.packageName in Trailers.SMARTTUBE_PACKAGES })
        assertEquals(Step.Internal, plan.last())
    }

    @Test fun `each setting keeps to its app, and falls back to the embedded player`() {
        val smartTube = Trailers.plan(video("abc", "es"), TrailerPlayer.SMARTTUBE)
        assertEquals(true, smartTube.dropLast(1).all { it is Step.App && it.packageName in Trailers.SMARTTUBE_PACKAGES })
        assertEquals(Step.Internal, smartTube.last())

        val youTube = Trailers.plan(video("abc", "es"), TrailerPlayer.YOUTUBE)
        assertEquals(false, youTube.any { it is Step.App && it.packageName in Trailers.SMARTTUBE_PACKAGES })
        assertEquals(Step.Internal, youTube.last())

        assertEquals(listOf<Step>(Step.Internal), Trailers.plan(video("abc", "es"), TrailerPlayer.INTERNAL))
    }

    @Test fun `Vimeo opens its link, never the YouTube player`() {
        val vimeo = VideoDto(key = "123", site = "Vimeo", type = "Trailer", watchUrl = "https://vimeo.com/123")
        TrailerPlayer.entries.forEach {
            assertEquals(listOf<Step>(Step.App("https://vimeo.com/123")), Trailers.plan(vimeo, it))
        }
    }
}

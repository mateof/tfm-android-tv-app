package com.mateof.tfmtv.playback.segments

import com.mateof.tfmtv.data.model.LibraryFileDto
import com.mateof.tfmtv.data.model.LibraryFileStatus
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.data.model.LibraryKind
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaIdentityTest {

    private val matched = LibraryFileDto(status = LibraryFileStatus.MATCHED)
    private val movie = LibraryItemDetailDto(kind = LibraryKind.MOVIE, provider = "tmdb", providerId = "603", imdbId = "tt0133093")
    private val series = movie.copy(kind = LibraryKind.SERIES, providerId = "1396", imdbId = "tt0903747")

    @Test
    fun `a movie has ids and no episode`() {
        assertEquals(MediaIdentity("603", "tt0133093"), MediaIdentity.of(matched, movie, season = 1, episode = 1))
    }

    @Test
    fun `a series needs its season and episode`() {
        assertEquals(MediaIdentity("1396", "tt0903747", 1, 2), MediaIdentity.of(matched, series, 1, 2))
        assertNull(MediaIdentity.of(matched, series, 1, null))
        assertNull(MediaIdentity.of(matched, series))
    }

    @Test
    fun `specials are season zero`() {
        assertEquals(0, MediaIdentity.of(matched, series, 0, 3)?.season)
    }

    @Test
    fun `a doubtful match has no identity`() {
        listOf(LibraryFileStatus.REVIEW, LibraryFileStatus.UNMATCHED, LibraryFileStatus.IGNORED).forEach {
            assertNull(MediaIdentity.of(matched.copy(status = it), movie))
        }
    }

    @Test
    fun `an item of another provider is not taken for a tmdb one`() {
        val omdb = movie.copy(provider = "omdb", providerId = "tt0133093")
        assertEquals(MediaIdentity(null, "tt0133093"), MediaIdentity.of(matched, omdb))
        assertEquals(MediaIdentity("603", "tt0133093"), MediaIdentity.of(matched, omdb.copy(externalIds = mapOf("tmdb" to "603"))))
    }

    @Test
    fun `a series numbered by omdb is asked for by its imdb id`() {
        val omdb = series.copy(provider = "omdb", providerId = "tt0903747", externalIds = mapOf("tmdb" to "1396"))
        assertEquals(MediaIdentity(null, "tt0903747", 1, 2), MediaIdentity.of(matched, omdb, 1, 2))
    }

    @Test
    fun `malformed ids are not sent`() {
        assertNull(MediaIdentity.of(matched, movie.copy(providerId = "movie1", imdbId = "133093")))
    }

    @Test
    fun `external ids of the server are read and older servers do not send them`() {
        val json = Json { ignoreUnknownKeys = true }
        val now = json.decodeFromString<LibraryItemDetailDto>("""{"id":"a","externalIds":{"tmdb":"603","tvdb":"169"}}""")
        assertEquals("603", now.externalIds["tmdb"])
        assertEquals(emptyMap<String, String>(), json.decodeFromString<LibraryItemDetailDto>("""{"id":"a"}""").externalIds)
    }
}

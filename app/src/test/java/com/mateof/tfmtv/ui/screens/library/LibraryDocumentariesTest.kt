package com.mateof.tfmtv.ui.screens.library

import com.mateof.tfmtv.data.model.LibraryItemDto
import com.mateof.tfmtv.data.model.LibraryKind
import com.mateof.tfmtv.data.model.LibraryStatsDto
import com.mateof.tfmtv.data.repo.Feature
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDocumentariesTest {

    // As the app reads the server (AppModule).
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

    @Test
    fun aDocumentaryIsStillAMovieOrASeries() {
        val movie = json.decodeFromString<LibraryItemDto>("""{"id":"a","kind":"movie","title":"Planeta","isDocumentary":true}""")
        assertEquals(LibraryKind.MOVIE, movie.kind)
        assertTrue(movie.isDocumentary)
        val series = json.decodeFromString<LibraryItemDto>("""{"id":"b","kind":"series","title":"Océanos","isDocumentary":true}""")
        assertEquals(LibraryKind.SERIES, series.kind)
        assertTrue(series.isDocumentary)
    }

    @Test
    fun anOlderServerSendsNoDocumentaries() {
        val item = json.decodeFromString<LibraryItemDto>("""{"id":"a","kind":"movie","title":"Película"}""")
        assertFalse(item.isDocumentary)
        val stats = json.decodeFromString<LibraryStatsDto>("""{"enabled":true,"movies":10,"series":3}""")
        assertNull(stats.documentaries)
        assertEquals(10, stats.movies)
    }

    @Test
    fun statsCountTheDocumentariesApart() {
        val stats = json.decodeFromString<LibraryStatsDto>("""{"enabled":true,"movies":10,"series":3,"documentaries":4}""")
        assertEquals(4, stats.documentaries)
        assertEquals(10, stats.movies)
        assertEquals(3, stats.series)
    }

    @Test
    fun theSectionIsAskedForWithItsOwnKindAndCapability() {
        assertEquals("documentary", LibraryKind.DOCUMENTARY)
        assertEquals("library.documentaries", Feature.LIBRARY_DOCUMENTARIES)
    }

    @Test
    fun theTabIsShownOnlyWhenTheServerHasDocumentaries() {
        assertFalse(LibraryTab.DOCUMENTARIES in libraryTabs(isAdmin = true, sagas = true, documentaries = false))
        val tabs = libraryTabs(isAdmin = false, sagas = false, documentaries = true)
        assertTrue(LibraryTab.DOCUMENTARIES in tabs)
        // Right after Series, so the D-pad goes Películas, Series, Documentales.
        assertEquals(tabs.indexOf(LibraryTab.SERIES) + 1, tabs.indexOf(LibraryTab.DOCUMENTARIES))
        assertFalse(LibraryTab.REVIEW in tabs)
        assertFalse(LibraryTab.SAGAS in tabs)
    }

    @Test
    fun theDocumentariesTabHasItsOwnListAndFilters() {
        val docs = listOf(LibraryItemDto(id = "d", title = "Planeta", isDocumentary = true))
        val state = LibraryState(
            tab = LibraryTab.DOCUMENTARIES,
            movies = listOf(LibraryItemDto(id = "m", title = "Película")),
            documentaries = docs,
            documentaryFilters = ItemFilters(sort = LibrarySort.TITLE)
        )
        assertEquals(docs, state.tabItems)
        assertEquals(LibrarySort.TITLE, state.itemFilters.sort)
        assertTrue(LibraryTab.DOCUMENTARIES.isItemGrid)
        assertFalse(LibraryTab.SAGAS.isItemGrid)
    }
}

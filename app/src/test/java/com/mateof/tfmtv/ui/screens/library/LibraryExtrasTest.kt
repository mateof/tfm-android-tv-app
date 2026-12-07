package com.mateof.tfmtv.ui.screens.library

import com.mateof.tfmtv.data.model.CreditDto
import com.mateof.tfmtv.data.model.CreditRole
import com.mateof.tfmtv.data.model.LibraryItemDto
import com.mateof.tfmtv.data.model.WatchSummaryDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class LibraryExtrasTest {

    private val old = LibraryItemDto(id = "old", title = "Old", year = 1994, rating = 8.1, runtime = 90)
    private val mid = LibraryItemDto(id = "mid", title = "Mid", year = 2005, rating = 6.0, runtime = 150)
    private val seen = LibraryItemDto(id = "seen", title = "Seen", year = 2015, rating = 7.5, runtime = 100, watch = WatchSummaryDto(completed = true))
    private val all = listOf(old, mid, seen)

    private fun ids(filters: ItemFilters) = filters.apply(all).map { it.id }.sorted()

    @Test fun `decade, rating and duration narrow the list`() {
        assertEquals(listOf("mid"), ids(ItemFilters(decade = 2000)))
        assertEquals(listOf("old", "seen"), ids(ItemFilters(minRating = 7)))
        assertEquals(listOf("old", "seen"), ids(ItemFilters(maxRuntime = 120)))
        assertEquals(listOf(2010, 2000, 1990), decades(all))
    }

    @Test fun `clearing keeps the order only`() {
        val filters = ItemFilters(LibrarySort.TITLE, WatchFilter.WATCHED, "Drama", 1990, 7, 90)
        assertEquals(ItemFilters(LibrarySort.TITLE), filters.cleared())
        assertEquals(false, filters.cleared().narrowed)
    }

    @Test fun `surprise me picks an unwatched title, not the one shown before`() {
        repeat(20) { seed ->
            val pick = pickSurprise(all, ItemFilters(), exclude = "old", random = Random(seed))
            assertEquals("mid", pick?.id)
        }
        // It gets the grid already filtered; with a watch filter set, that filter decides
        val watched = ItemFilters(watch = WatchFilter.WATCHED)
        assertEquals("seen", pickSurprise(watched.apply(all), watched, exclude = "seen")?.id)
        assertNull(pickSurprise(listOf(seen), ItemFilters()))
    }

    @Test fun `crew line by role`() {
        val crew = listOf(
            CreditDto(personId = "1", name = "Lana Wachowski", role = CreditRole.DIRECTOR),
            CreditDto(personId = "2", name = "Lilly Wachowski", role = CreditRole.DIRECTOR),
            CreditDto(personId = "1", name = "Lana Wachowski", role = CreditRole.WRITER)
        )
        assertEquals("Dirección: Lana Wachowski, Lilly Wachowski   ·   Guion: Lana Wachowski", crewText(crew))
        assertNull(crewText(emptyList()))
        assertEquals("Neo · 3 episodios", creditCaption(CreditDto(character = "Neo", episodeCount = 3)))
    }

    @Test fun `ages at death or today`() {
        assertEquals(61, ageOf("1964-09-02T00:00:00Z", null, LocalDate.of(2026, 9, 1)))
        assertEquals(62, ageOf("1964-09-02", null, LocalDate.of(2026, 9, 2)))
        assertEquals(81, ageOf("1928-04-04", "2010-03-14"))
        assertNull(ageOf(null, null))
    }
}

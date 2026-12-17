package com.mateof.tfmtv.data.model

import com.mateof.tfmtv.ui.screens.home.HomeState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumTopicsTest {

    // As the app reads the server (AppModule).
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

    @Test
    fun aChannelIsAForumOnlyWhenTheServerSaysSo() {
        val forum = json.decodeFromString<ChannelDto>("""{"id":7,"name":"Pelis","type":"group","isForum":true}""")
        assertTrue(forum.isForum)
        val plain = json.decodeFromString<ChannelDto>("""{"id":8,"name":"Canal","type":"channel","isForum":false}""")
        assertFalse(plain.isForum)
        // An older server does not send it.
        val old = json.decodeFromString<ChannelDto>("""{"id":9,"name":"Viejo","type":"channel"}""")
        assertFalse(old.isForum)
    }

    @Test
    fun topicsAreReadAsTheServerSendsThem() {
        val topics = json.decodeFromString<List<ChatTopicDto>>(
            """[{"id":7,"title":"Películas","color":"#ff93b2","lastMessageDate":"2026-12-01T10:00:00Z","isPinned":true,"isClosed":false},
               {"id":1,"title":"General","color":"#6fb9f0","lastMessageDate":"2026-11-01T10:00:00Z","isPinned":false,"isClosed":true}]"""
        )
        assertEquals(listOf(7, 1), topics.map { it.id })
        assertTrue(topics[0].isPinned)
        assertTrue(topics[1].isClosed)
        assertEquals("2026-12-01T10:00:00Z", topics[0].lastMessageDate)
    }

    @Test
    fun generalIsMarkedWithAHashAndTheOthersWithTheirFirstLetter() {
        assertEquals("#", ChatTopicDto(id = 1, title = "General").initial)
        assertEquals("P", ChatTopicDto(id = 7, title = " películas").initial)
        assertEquals("#", ChatTopicDto(id = 8, title = "").initial)
        assertTrue(ChatTopicDto(id = 1).isGeneral)
    }

    @Test
    fun theColourIsReadOrFallsBackToTelegramBlue() {
        assertEquals(0xFFFF93B2, ChatTopicDto.parseTopicColor("#ff93b2"))
        assertEquals(0xFF00FF00, ChatTopicDto.parseTopicColor("00ff00"))
        assertEquals(ChatTopicDto.DEFAULT_COLOR, ChatTopicDto.parseTopicColor(null))
        assertEquals(ChatTopicDto.DEFAULT_COLOR, ChatTopicDto.parseTopicColor("#fff"))
        assertEquals(ChatTopicDto.DEFAULT_COLOR, ChatTopicDto.parseTopicColor("#zzzzzz"))
    }

    @Test
    fun theHomeKnowsAForumFromTheListOrFromAChatFolder() {
        val state = HomeState(
            channels = listOf(ChannelDto(id = 1, isForum = true), ChannelDto(id = 2)),
            folders = listOf(ChatFolderDto(id = 10, channels = listOf(ChannelDto(id = 3, isForum = true))))
        )
        assertTrue(state.isForum(1))
        assertFalse(state.isForum(2))
        assertTrue(state.isForum(3))
        assertFalse(state.isForum(99))
    }
}

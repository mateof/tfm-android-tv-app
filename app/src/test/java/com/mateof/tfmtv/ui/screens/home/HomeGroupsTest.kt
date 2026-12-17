package com.mateof.tfmtv.ui.screens.home

import com.mateof.tfmtv.data.model.ChannelDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGroupsTest {

    @Test
    fun onlyGroupsAreGroups() {
        assertTrue(ChannelDto(type = "group").isGroup)
        assertTrue(ChannelDto(type = "group", isForum = true).isGroup)
        assertFalse(ChannelDto(type = "channel").isGroup)
        assertFalse(ChannelDto(type = "chat").isGroup)
        assertFalse(ChannelDto(type = null).isGroup)
    }

    @Test
    fun theGroupsSectionListsTheVisibleGroupsAndAnswersTheSearch() {
        val state = HomeState(
            channels = listOf(
                ChannelDto(id = 1, name = "Cine", type = "group", isForum = true),
                ChannelDto(id = 2, name = "Series", type = "group"),
                ChannelDto(id = 3, name = "Noticias", type = "channel"),
                ChannelDto(id = 4, name = "Ana", type = "chat"),
                ChannelDto(id = 5, name = "Oculto", type = "group", isHidden = true)
            )
        )
        assertEquals(listOf(1L, 2L), state.visibleChannels(HomeSection.GROUPS).map { it.id })
        assertEquals(listOf(1L, 2L, 5L), state.copy(showHidden = true).visibleChannels(HomeSection.GROUPS).map { it.id })
        assertEquals(listOf(2L), state.copy(search = "ser").visibleChannels(HomeSection.GROUPS).map { it.id })
    }
}

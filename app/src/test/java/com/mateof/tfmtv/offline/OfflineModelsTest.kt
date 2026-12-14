package com.mateof.tfmtv.offline

import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.data.model.LibraryKind
import com.mateof.tfmtv.data.model.UserPermissionsDto
import com.mateof.tfmtv.data.model.WebAuthStatusDto
import com.mateof.tfmtv.data.model.WebAuthUserDto
import com.mateof.tfmtv.data.repo.SessionUser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineModelsTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    private fun file(episode: Int? = null, downloaded: Long = 0, size: Long = 1000) = OfflineFile(
        owner = "http://tfm|ana", channelId = 5, fileId = "f1", fileName = "a.mkv", size = size,
        itemId = "i1", season = episode?.let { 2 }, episode = episode, episodeTitle = episode?.let { "Piloto" },
        path = "/x/a.mkv", downloaded = downloaded
    )

    @Test
    fun onlyTheAdministratorAndUsersGivenThePermissionMayDownload() {
        assertTrue(SessionUser.of(null).canDownload)
        assertTrue(SessionUser.of(WebAuthUserDto(id = "default", name = "admin", isAdmin = true)).canDownload)
        assertFalse(SessionUser.of(WebAuthUserDto(id = "u1", name = "ana", isAdmin = false, permissions = UserPermissionsDto())).canDownload)
        val given = SessionUser.of(WebAuthUserDto(id = "u1", name = "ana", isAdmin = false, canDownload = true))
        assertTrue(given.canDownload)
        assertEquals("u1", given.id)
        // A server that says it only in the permissions
        assertTrue(SessionUser.of(WebAuthUserDto(id = "u1", name = "ana", isAdmin = false, permissions = UserPermissionsDto(canDownload = true))).canDownload)
    }

    @Test
    fun allChannelsOpensTheChannelsSection() {
        assertFalse(SessionUser.of(WebAuthUserDto(id = "u1", name = "ana", isAdmin = false, permissions = UserPermissionsDto())).hasChannels)
        assertTrue(SessionUser.of(WebAuthUserDto(id = "u1", name = "ana", isAdmin = false, permissions = UserPermissionsDto(allChannels = true))).hasChannels)
    }

    @Test
    fun aProfileIsAUserAndAnAppThatMustChooseSeesNothing() {
        val leo = SessionUser.of(WebAuthStatusDto(user = WebAuthUserDto(id = "p1", name = "Leo", isAdmin = false, isProfile = true,
            permissions = UserPermissionsDto(sections = listOf("library"), maxAge = 7)), hasProfiles = true, profileId = "p1"))
        assertEquals("p1", leo.id)
        assertFalse(leo.isAdmin)
        assertTrue(leo.library)
        // Its profile was deleted: never the administrator.
        val nobody = SessionUser.of(WebAuthStatusDto(user = null, hasProfiles = true, profileId = null))
        assertFalse(nobody.isAdmin)
        assertFalse(nobody.library)
        assertFalse(nobody.hasChannels)
        // A server without users is still the administrator.
        assertTrue(SessionUser.of(WebAuthStatusDto(user = null)).isAdmin)
    }

    @Test
    fun aWrongPinIsSaidPlainly() {
        assertEquals("PIN incorrecto", com.mateof.tfmtv.ui.screens.profiles.profileError(com.mateof.tfmtv.core.ApiException("invalid_pin", "Wrong PIN", httpStatus = 401)))
        assertTrue(com.mateof.tfmtv.ui.screens.profiles.profileError(com.mateof.tfmtv.core.ApiException("too_many_attempts", "x", httpStatus = 429)).startsWith("Demasiados"))
    }

    @Test
    fun aDownloadIsKnownByItsUserItsChannelAndItsFile() {
        assertEquals("http://tfm|ana|5:f1", file().key)
        assertEquals(0.5f, file(downloaded = 500).progress)
        assertEquals(1f, file(downloaded = 5000).progress)
        assertEquals(0f, file(size = 0).progress)
    }

    @Test
    fun theListSaysWhichEpisodeItIs() {
        val movie = LibraryItemDetailDto(id = "i1", title = "Dune", kind = LibraryKind.MOVIE)
        assertEquals("Dune", file().label(movie))
        assertEquals("T2 E3 · Piloto", file(episode = 3).label(movie))
        assertEquals("a.mkv", file().label(null))
    }

    @Test
    fun whatIsKeptSurvivesARestart() {
        val data = OfflineData(
            files = listOf(file(episode = 1, downloaded = 10).copy(state = DownloadState.DONE, completed = true)),
            titles = listOf(OfflineTitle("http://tfm|ana", "i1", LibraryItemDetailDto(id = "i1", title = "Serie", kind = LibraryKind.SERIES), mapOf("/img" to "/local.jpg"))),
            pending = listOf(PendingProgress("http://tfm|ana", 5, "f1", 1000, 2000, true, "2026-12-11T20:00:00Z")),
            settings = OfflineSettings(folder = "/usb", deleteWatched = true),
            lastOwner = "http://tfm|ana"
        )
        val back = json.decodeFromString(OfflineData.serializer(), json.encodeToString(OfflineData.serializer(), data))
        assertEquals(data, back)
    }
}

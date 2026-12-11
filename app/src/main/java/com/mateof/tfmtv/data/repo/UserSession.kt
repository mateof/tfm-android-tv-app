package com.mateof.tfmtv.data.repo

import android.os.Build
import com.mateof.tfmtv.core.ApiException
import com.mateof.tfmtv.core.apiCall
import com.mateof.tfmtv.core.apiCallNullable
import com.mateof.tfmtv.data.api.WebAuthApi
import com.mateof.tfmtv.data.model.DeviceSignInRequest
import com.mateof.tfmtv.data.model.WebAuthUserDto
import com.mateof.tfmtv.data.prefs.ServerPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the person using the app may see. The administrator (or a server without users) sees everything. */
data class SessionUser(
    /** `default` for the administrator. */
    val id: String = ADMIN_ID,
    val name: String = "",
    val isAdmin: Boolean = true,
    val library: Boolean = true,
    val channels: Set<Long> = emptySet(),
    /** Every channel that is not hidden (the server filters the list). */
    val allChannels: Boolean = false,
    /** May keep movies and episodes on this device to watch offline. */
    val canDownload: Boolean = true
) {
    /** Channels it may browse: all of them for the administrator. */
    val hasChannels: Boolean get() = isAdmin || allChannels || channels.isNotEmpty()

    companion object {
        const val ADMIN_ID = "default"

        fun of(user: WebAuthUserDto?): SessionUser =
            if (user == null || user.isAdmin) SessionUser(name = user?.name.orEmpty())
            else SessionUser(
                id = user.id.ifBlank { user.name },
                name = user.name,
                isAdmin = false,
                library = user.permissions?.sections?.contains("library") == true,
                channels = user.permissions?.channels.orEmpty().toSet(),
                allChannels = user.permissions?.allChannels == true,
                canDownload = user.canDownload ?: user.permissions?.canDownload ?: false
            )
    }
}

/**
 * The user the app is signed in as. With the server API key (or on a server
 * without users) it is the administrator; with a user key, what the
 * administrator gave that user.
 */
@Singleton
class UserSession @Inject constructor(
    private val api: WebAuthApi,
    private val prefs: ServerPreferences,
    private val offline: com.mateof.tfmtv.offline.OfflineDownloads
) {
    private val _user = MutableStateFlow(SessionUser())
    val user: StateFlow<SessionUser> = _user.asStateFlow()

    /** The app signed in with a name and password (its key is its own). */
    val signedInAsUser: Boolean get() = prefs.current.apiKey.startsWith(USER_KEY_PREFIX)

    /** Asks the server who this app is. A server too old to say is the administrator's. */
    suspend fun load() = withContext(Dispatchers.IO) {
        runCatching { apiCall { api.status() } }
            .onSuccess { _user.value = SessionUser.of(it.user) }
            .onFailure { e -> if (e is ApiException && e.httpStatus == 404) _user.value = SessionUser() }
        // Its downloads are the ones shown, and what was watched offline goes to the server.
        offline.onConnected(_user.value)
    }

    /** Signs in with a name and password and keeps the key the server gives this device. */
    suspend fun signIn(baseUrl: String, username: String, password: String) = withContext(Dispatchers.IO) {
        // The key of before must not travel with the sign-in
        prefs.save(baseUrl, "")
        val token = apiCall {
            api.signIn(DeviceSignInRequest(username.trim(), password, deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()))
        }
        prefs.save(baseUrl, token.token)
        _user.value = SessionUser.of(token.user)
        offline.onConnected(_user.value)
    }

    /** Revokes the key of this device (best effort) and forgets it. */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        if (signedInAsUser) runCatching { apiCallNullable { api.signOut() } }
        prefs.save(prefs.current.baseUrl, "")
        _user.value = SessionUser()
        offline.onSignedOut()
    }

    companion object {
        const val USER_KEY_PREFIX = "tfmu_"
    }
}

package com.mateof.tfmtv.data.model

import kotlinx.serialization.Serializable

/** `GET /api/v1/web-auth/status`: who this app is (a server without users sends no `user`). */
@Serializable
data class WebAuthStatusDto(
    val passwordSet: Boolean = false,
    val user: WebAuthUserDto? = null,
    /** The administrator's account has profiles: the app shows "¿Quién está viendo?". */
    val hasProfiles: Boolean = false,
    /** The profile in use: `default` for the administrator; null when one has to be chosen. */
    val profileId: String? = null
)

/** A profile to choose: the administrator (`default`) or one of its profiles. */
@Serializable
data class ProfileDto(
    val id: String = "",
    val name: String = "",
    val isAdmin: Boolean = false,
    /** Choosing it asks for its PIN. */
    val hasPin: Boolean = false
)

@Serializable
data class ProfilesDto(
    val profiles: List<ProfileDto> = emptyList(),
    val activeId: String? = null
)

@Serializable
data class SelectProfileRequest(
    val profileId: String,
    val pin: String? = null
)

@Serializable
data class WebAuthUserDto(
    val id: String = "",
    val name: String = "",
    val isAdmin: Boolean = true,
    /** A profile of the administrator (no password of its own). */
    val isProfile: Boolean = false,
    /** May download files to watch them offline (always the administrator). Null on servers without it. */
    val canDownload: Boolean? = null,
    /** Null for the administrator, who sees everything. */
    val permissions: UserPermissionsDto? = null
)

@Serializable
data class UserPermissionsDto(
    val sections: List<String> = emptyList(),
    val channels: List<Long> = emptyList(),
    /** Every channel that is not hidden, also those added later. */
    val allChannels: Boolean = false,
    val maxAge: Int? = null,
    val canDownload: Boolean = false
)

@Serializable
data class DeviceSignInRequest(
    val username: String,
    val password: String,
    val deviceName: String
)

@Serializable
data class DeviceTokenDto(
    val token: String = "",
    val user: WebAuthUserDto = WebAuthUserDto()
)

package com.mateof.tfmtv.data.model

import kotlinx.serialization.Serializable

/** `GET /api/v1/web-auth/status`: who this app is (a server without users sends no `user`). */
@Serializable
data class WebAuthStatusDto(
    val passwordSet: Boolean = false,
    val user: WebAuthUserDto? = null
)

@Serializable
data class WebAuthUserDto(
    val id: String = "",
    val name: String = "",
    val isAdmin: Boolean = true,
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

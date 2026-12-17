package com.mateof.tfmtv.data.model

import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// System / auth
// ---------------------------------------------------------------------------

@Serializable
data class SystemInfoDto(
    val product: String? = null,
    val version: String? = null,
    val apiVersion: String? = null,
    val mongoConnected: Boolean = false,
    val telegramConfigured: Boolean = false,
    val telegramAuthenticated: Boolean = false,
    val setupComplete: Boolean = false,
    val requiresApiKey: Boolean = false
)

/** `GET /api/mobile/capabilities`. */
@Serializable
data class CapabilitiesDto(
    val serverVersion: String? = null,
    val features: List<String> = emptyList()
)

@Serializable
data class TelegramUserDto(
    val id: Long = 0,
    val username: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val isPremium: Boolean = false
)

@Serializable
data class AuthStatusDto(
    val step: String? = null,
    val isAuthenticated: Boolean = false,
    val isConfigured: Boolean = false,
    val user: TelegramUserDto? = null
)

// ---------------------------------------------------------------------------
// Channels
// ---------------------------------------------------------------------------

@Serializable
data class ChannelDto(
    val id: Long = 0,
    val name: String? = null,
    val type: String? = null,
    val isOwner: Boolean = false,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val imageUrl: String? = null,
    val hasDatabase: Boolean = false,
    val fileCount: Long? = null,
    val folderCount: Long? = null,
    val totalSize: Long? = null,
    val totalSizeText: String? = null,
    val videoCount: Long? = null,
    /** A group with topics (`messages.topics`); missing on older servers. */
    val isForum: Boolean = false
)

/** A topic of a group with topics: `GET /api/v1/channels/{id}/topics`. */
@Serializable
data class ChatTopicDto(
    /** What `topicId` takes; "General" is [GENERAL_ID]. */
    val id: Int = 0,
    val title: String = "",
    /** `#rrggbb`. */
    val color: String? = null,
    val lastMessageDate: String? = null,
    val isPinned: Boolean = false,
    val isClosed: Boolean = false
) {
    val isGeneral: Boolean get() = id == GENERAL_ID

    /** What its circle shows: Telegram marks "General" with a `#`. */
    val initial: String get() = if (isGeneral) "#" else title.trim().take(1).uppercase().ifBlank { "#" }

    /** Opaque ARGB of [color], or Telegram's default blue when it cannot be read. */
    val colorArgb: Long get() = parseTopicColor(color)

    companion object {
        const val GENERAL_ID = 1
        const val DEFAULT_COLOR = 0xFF6FB9F0

        fun parseTopicColor(hex: String?): Long {
            val digits = hex?.trim()?.removePrefix("#") ?: return DEFAULT_COLOR
            if (digits.length != 6) return DEFAULT_COLOR
            return digits.toLongOrNull(16)?.let { 0xFF000000 or it } ?: DEFAULT_COLOR
        }
    }
}

@Serializable
data class ChatFolderDto(
    val id: Long = 0,
    val title: String? = null,
    val iconEmoji: String? = null,
    val channels: List<ChannelDto> = emptyList(),
    val channelCount: Int = 0
)

@Serializable
data class ChannelFoldersDto(
    val folders: List<ChatFolderDto> = emptyList(),
    val ungrouped: List<ChannelDto> = emptyList(),
    val totalChannels: Int = 0
)

@Serializable
data class ChannelMessageDto(
    val id: Long = 0,
    val date: String? = null,
    val text: String? = null,
    val hasMedia: Boolean = false,
    val mediaType: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val mimeType: String? = null,
    val from: String? = null,
    /** Seconds, for videos and audio. */
    val duration: Int? = null
)

@Serializable
data class ChatSearchDto(
    val items: List<ChannelMessageDto> = emptyList(),
    val total: Int = 0,
    val nextOffsetId: Long? = null
)

// ---------------------------------------------------------------------------
// Files
// ---------------------------------------------------------------------------

@Serializable
data class ApiFileDto(
    val id: String = "",
    val name: String = "",
    val path: String? = null,
    val parentId: String? = null,
    val isFile: Boolean = false,
    val hasChildren: Boolean = false,
    val size: Long? = null,
    val sizeText: String? = null,
    val type: String? = null,
    val category: String? = null,
    val dateCreated: String? = null,
    val dateModified: String? = null,
    val messageId: Long? = null,
    val isSplit: Boolean = false,
    val streamUrl: String? = null,
    val downloadUrl: String? = null,
    /** Small JPEG preview embedded in the Telegram message; null when split or on an old server. */
    val thumbnailUrl: String? = null
)

/** `GET /api/v1/search`. */
@Serializable
data class GlobalSearchDto(
    val channels: List<SearchChannelGroupDto> = emptyList(),
    val truncated: Boolean = false
)

@Serializable
data class SearchChannelGroupDto(
    val channelId: String = "",
    val channelName: String = "",
    val files: List<ApiFileDto> = emptyList()
)

@Serializable
data class FolderStatsDto(
    val folderCount: Long = 0,
    val fileCount: Long = 0,
    val videoCount: Long = 0,
    val totalSize: Long = 0,
    val totalSizeText: String? = null
)

@Serializable
data class BreadcrumbDto(
    val name: String = "",
    val path: String = "/",
    val folderId: String? = null
)

@Serializable
data class FolderContentsDto(
    val channelId: String? = null,
    val currentPath: String? = null,
    val currentFolderId: String? = null,
    val parentFolderId: String? = null,
    val parentPath: String? = null,
    val folderName: String? = null,
    val items: List<ApiFileDto> = emptyList(),
    val stats: FolderStatsDto? = null,
    val breadcrumbs: List<BreadcrumbDto> = emptyList()
)

/** Empty body: the server defaults to every media type and only adds what is new. */
@Serializable
data class ChannelRefreshRequest(val force: Boolean = false)

@Serializable
data class ChannelRefreshProgressDto(
    val running: Boolean = false,
    /** `searching`, `indexing` or `done`. */
    val phase: String? = null,
    val filters: List<RefreshFilterDto> = emptyList(),
    val newFiles: Int = 0,
    val indexed: Int = 0,
    val cancelRequested: Boolean = false
)

@Serializable
data class RefreshFilterDto(
    val type: String = "",
    val fetched: Int = 0,
    val total: Int? = null,
    val done: Boolean = false,
    val pending: Boolean = false,
    /** When Telegram lets it go on, while it is holding the search back (FLOOD_WAIT). */
    val waitUntil: String? = null
)

@Serializable
data class ChannelRefreshResultDto(
    val channelId: String = "",
    val startedAt: String? = null,
    val finishedAt: String? = null,
    val failed: Boolean = false,
    val canceled: Boolean = false,
    val error: String? = null,
    val photos: Int = 0,
    val videos: Int = 0,
    val audios: Int = 0,
    val documents: Int = 0,
    val total: Int = 0
)

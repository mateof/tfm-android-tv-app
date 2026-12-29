package com.mateof.tfmtv.data.model

import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// Media library (/api/v1/library)
// ---------------------------------------------------------------------------

object LibraryKind {
    const val MOVIE = "movie"
    const val SERIES = "series"
    /**
     * Only a section of the library (`kind=documentary` on items, recent, random
     * and genres, `library.documentaries`): an item itself is still a movie or a
     * series, with [LibraryItemDto.isDocumentary].
     */
    const val DOCUMENTARY = "documentary"
}

object LibraryFileStatus {
    const val MATCHED = "matched"
    const val REVIEW = "review"
    const val UNMATCHED = "unmatched"
    const val IGNORED = "ignored"
}

@Serializable
data class WatchStateDto(
    val channelId: Long = 0,
    val fileId: String = "",
    val fileName: String? = null,
    val itemId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val progress: Double = 0.0,
    val completed: Boolean = false,
    val playCount: Int = 0,
    val firstPlayedAt: String? = null,
    val lastPlayedAt: String? = null
) {
    val inProgress: Boolean get() = !completed && positionMs > 0
}

@Serializable
data class WatchSummaryDto(
    val completed: Boolean = false,
    val inProgress: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val progress: Double = 0.0,
    val episodesTotal: Int = 0,
    val episodesWatched: Int = 0,
    val lastPlayedAt: String? = null
)

@Serializable
data class ParsedNameDto(
    val title: String = "",
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val isSeries: Boolean = false,
    val source: String? = null
)

@Serializable
data class LibraryItemDto(
    val id: String = "",
    val kind: String = LibraryKind.MOVIE,
    val title: String = "",
    val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Double? = null,
    val voteCount: Int? = null,
    val runtime: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val provider: String? = null,
    val providerId: String? = null,
    val imdbId: String? = null,
    val locked: Boolean = false,
    val fileCount: Int = 0,
    val channelIds: List<Long> = emptyList(),
    val seasonCount: Int = 0,
    val addedAt: String? = null,
    val watch: WatchSummaryDto = WatchSummaryDto(),
    /** A documentary movie or series (`library.documentaries`); older servers do not send it. */
    val isDocumentary: Boolean = false
)

@Serializable
data class LibraryFileDto(
    val channelId: Long = 0,
    val fileId: String = "",
    val fileName: String = "",
    val folderPath: String? = null,
    val size: Long = 0,
    val sizeText: String? = null,
    val status: String = LibraryFileStatus.UNMATCHED,
    val confidence: Double = 0.0,
    val matchSource: String? = null,
    val locked: Boolean = false,
    val parsed: ParsedNameDto = ParsedNameDto(),
    val itemId: String? = null,
    val kind: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val file: ApiFileDto = ApiFileDto(),
    val watch: WatchStateDto? = null,
    val item: LibraryItemDto? = null,
    val scannedAt: String? = null,
    val error: String? = null
)

@Serializable
data class LibraryEpisodeDto(
    val season: Int = 0,
    val number: Int = 0,
    val title: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val airDate: String? = null,
    val runtime: Int? = null,
    val rating: Double? = null,
    val files: List<LibraryFileDto> = emptyList(),
    val watch: WatchStateDto? = null,
    val completed: Boolean = false
)

@Serializable
data class LibrarySeasonDto(
    val number: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val episodeCount: Int? = null,
    val episodes: List<LibraryEpisodeDto> = emptyList(),
    val episodesWatched: Int = 0,
    /** Aired episodes without a file; empty when the server does not know (feature library.extras). */
    val missingEpisodes: List<MissingEpisodeDto> = emptyList(),
    val airedEpisodeCount: Int? = null
)

@Serializable
data class LibraryItemDetailDto(
    val id: String = "",
    /** It is in "Mi lista" of the user (`library.lists`). */
    val inWatchlist: Boolean = false,
    /** The manual lists of the user that have it. */
    val inLists: List<String>? = null,
    val kind: String = LibraryKind.MOVIE,
    val title: String = "",
    val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Double? = null,
    val voteCount: Int? = null,
    val runtime: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val provider: String? = null,
    val providerId: String? = null,
    val imdbId: String? = null,
    val externalIds: Map<String, String> = emptyMap(),
    val locked: Boolean = false,
    val fileCount: Int = 0,
    val channelIds: List<Long> = emptyList(),
    val seasonCount: Int = 0,
    val addedAt: String? = null,
    val watch: WatchSummaryDto = WatchSummaryDto(),
    val tagline: String? = null,
    val status: String? = null,
    val files: List<LibraryFileDto> = emptyList(),
    val seasons: List<LibrarySeasonDto> = emptyList(),
    val nextUp: LibraryEpisodeDto? = null,
    val resume: LibraryFileDto? = null,
    // Feature library.extras: empty on older servers or titles TMDB does not know
    val cast: List<CreditDto> = emptyList(),
    val crew: List<CreditDto> = emptyList(),
    val videos: List<VideoDto> = emptyList(),
    val collection: CollectionRefDto? = null,
    val recommendations: List<LibraryItemDto> = emptyList(),
    val certification: String? = null,
    val certificationCountry: String? = null,
    val missingSeasons: List<MissingSeasonDto> = emptyList(),
    val missingEpisodeCount: Int = 0
) {
    val isSeries: Boolean get() = kind == LibraryKind.SERIES
}

object CreditRole {
    const val ACTOR = "actor"
    const val DIRECTOR = "director"
    const val WRITER = "writer"
    const val CREATOR = "creator"
}

/** A person of the cast or the crew; [personId] is the TMDB id of `library/people/{id}`. */
@Serializable
data class CreditDto(
    val personId: String = "",
    val name: String = "",
    val role: String = CreditRole.ACTOR,
    val character: String? = null,
    val job: String? = null,
    val profileUrl: String? = null,
    val episodeCount: Int? = null
)

/** A trailer or teaser at YouTube or Vimeo. */
@Serializable
data class VideoDto(
    val key: String = "",
    val site: String = "",
    val name: String? = null,
    val type: String = "",
    val language: String? = null,
    val country: String? = null,
    val official: Boolean = false,
    val publishedAt: String? = null,
    val watchUrl: String = "",
    val embedUrl: String = ""
)

@Serializable
data class CollectionRefDto(
    val id: String = "",
    val name: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val owned: Int = 0
)

@Serializable
data class MissingSeasonDto(
    val number: Int = 0,
    val name: String? = null,
    val episodeCount: Int? = null,
    val airDate: String? = null,
    val posterUrl: String? = null
)

@Serializable
data class MissingEpisodeDto(
    val season: Int = 0,
    val number: Int = 0,
    val title: String? = null,
    val airDate: String? = null
)

@Serializable
data class PersonDto(
    val id: String = "",
    val name: String = "",
    val profileUrl: String? = null,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    val placeOfBirth: String? = null,
    val knownForDepartment: String? = null,
    val credits: List<PersonCreditDto> = emptyList()
)

@Serializable
data class PersonCreditDto(
    val item: LibraryItemDto = LibraryItemDto(),
    val roles: List<String> = emptyList(),
    val character: String? = null,
    val job: String? = null,
    val episodeCount: Int? = null
)

@Serializable
data class CollectionDto(
    val id: String = "",
    val name: String = "",
    val overview: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val total: Int = 0,
    val owned: Int = 0,
    val parts: List<CollectionPartDto> = emptyList()
)

@Serializable
data class CollectionPartDto(
    val providerId: String = "",
    val title: String = "",
    val year: Int? = null,
    val releaseDate: String? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    /** The movie in the library; null when it is not. */
    val item: LibraryItemDto? = null
)

@Serializable
data class ProviderCandidateDto(
    val provider: String = "",
    val providerId: String = "",
    val kind: String = LibraryKind.MOVIE,
    val title: String = "",
    val originalTitle: String? = null,
    val year: Int? = null,
    val overview: String? = null,
    val posterUrl: String? = null,
    val imdbId: String? = null
)

@Serializable
data class LibraryProviderDto(
    val id: String = "",
    val name: String = "",
    val enabled: Boolean = false,
    val hasKey: Boolean = false,
    val priority: Int = 0
)

@Serializable
data class LibraryScanStateDto(
    val running: Boolean = false,
    val cancelled: Boolean = false,
    val startedAt: String? = null,
    val finishedAt: String? = null,
    val scope: String? = null,
    val channelsTotal: Int = 0,
    val channelsScanned: Int = 0,
    val currentChannel: String? = null,
    val filesSeen: Int = 0,
    /** 0 until the indexes are compared; from then on this is the progress of the scan. */
    val filesToProcess: Int = 0,
    val filesProcessed: Int = 0,
    val filesNew: Int = 0,
    val matched: Int = 0,
    val review: Int = 0,
    val unmatched: Int = 0,
    val failed: Int = 0,
    val error: String? = null
)

@Serializable
data class LibraryStatsDto(
    val enabled: Boolean = false,
    val language: String? = null,
    val autoScan: Boolean = false,
    val watchedThreshold: Double = 0.0,
    val providers: List<LibraryProviderDto> = emptyList(),
    val ready: Boolean = false,
    /** Without the documentaries on servers with `library.documentaries`. */
    val movies: Int = 0,
    val series: Int = 0,
    /** Documentary movies and series; null on older servers. */
    val documentaries: Int? = null,
    val files: Map<String, Int> = emptyMap(),
    val inProgress: Int = 0,
    val scan: LibraryScanStateDto? = null
)

// ----- request bodies -----

@Serializable
data class WatchUpdateRequest(
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean? = null,
    /** When it was played, for progress saved offline and sent later (ISO 8601, UTC). */
    val playedAt: String? = null
)

@Serializable
data class MatchFileRequest(
    val provider: String,
    val providerId: String,
    val kind: String,
    val season: Int? = null,
    val episode: Int? = null
)

@Serializable
data class IdentifyItemRequest(
    val provider: String,
    val providerId: String,
    val kind: String? = null
)

@Serializable
data class ItemWatchedRequest(val season: Int? = null)

@Serializable
data class LibraryScanRequest(val channelId: String? = null, val force: Boolean = false)

/** A list of the user: "Mi lista" (`isWatchlist`), its own, or a smart one (`library.lists`). */
@kotlinx.serialization.Serializable
data class LibraryListDto(
    val id: String = "",
    val name: String = "",
    /** `manual` or `smart`. */
    val kind: String = "manual",
    val isWatchlist: Boolean = false,
    val count: Int = 0,
    val posters: List<String> = emptyList(),
    /** Only in the list endpoint. */
    val items: List<LibraryItemDto>? = null
) {
    val title: String get() = if (isWatchlist) "Mi lista" else name
    val manual: Boolean get() = kind == "manual"
}

/** A saga of the library: a TMDB collection with movies in it (`library.sagas`). */
@kotlinx.serialization.Serializable
data class SagaDto(
    val id: String = "",
    val name: String = "",
    val posterUrl: String? = null,
    val owned: Int = 0,
    val watched: Int = 0,
    val firstYear: Int? = null,
    val lastYear: Int? = null
) {
    val years: String?
        get() = firstYear?.let { first -> if (lastYear != null && lastYear != first) "$first–$lastYear" else "$first" }
}


package com.mateof.tfmtv.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.model.LibraryEpisodeDto
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.data.prefs.TrailerPlayer
import com.mateof.tfmtv.data.model.LibraryFileDto
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.data.repo.LibraryActions
import com.mateof.tfmtv.data.repo.LibraryRepository
import com.mateof.tfmtv.media.PlayEvent
import com.mateof.tfmtv.media.PlayLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryItemState(
    val loading: Boolean = true,
    val error: String? = null,
    val item: LibraryItemDetailDto? = null,
    val season: Int? = null,
    val busy: Boolean = false,
    val message: String? = null,
    /** The manual lists of the user, to put the title in (`library.lists`). */
    val lists: List<com.mateof.tfmtv.data.model.LibraryListDto> = emptyList()
) {
    val episodes: List<LibraryEpisodeDto>
        get() = item?.seasons?.firstOrNull { it.number == season }?.episodes.orEmpty()
}

@HiltViewModel
class LibraryItemViewModel @Inject constructor(
    private val repo: LibraryRepository,
    private val actions: LibraryActions,
    private val launcher: PlayLauncher,
    private val prefs: ServerPreferences,
    private val offline: com.mateof.tfmtv.offline.OfflineDownloads,
    private val session: com.mateof.tfmtv.data.repo.UserSession
) : ViewModel() {

    /** Where trailers play, from the settings. */
    val trailerPlayer: TrailerPlayer get() = prefs.trailerPlayer.value

    /** The episode or version the screen was left through. */
    var lastFocus: String? = null

    private var itemId: String = ""

    private val _state = MutableStateFlow(LibraryItemState())
    val state: StateFlow<LibraryItemState> = _state.asStateFlow()

    private val _events = Channel<PlayEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun load(id: String) {
        itemId = id
        _state.update { it.copy(loading = it.item == null, error = null) }
        viewModelScope.launch {
            runCatching { repo.item(id) }
                .onSuccess { detail ->
                    _state.update { s ->
                        val season = s.season?.takeIf { n -> detail.seasons.any { it.number == n } }
                            ?: detail.nextUp?.season
                            ?: detail.seasons.firstOrNull()?.number
                        s.copy(loading = false, item = detail, season = season)
                    }
                    // A server with lists says where the title is
                    if (detail.inLists != null) runCatching { repo.lists() }.onSuccess { all ->
                        _state.update { it.copy(lists = all.filter { l -> l.manual && !l.isWatchlist }) }
                    }
                }
                .onFailure { e ->
                    // Without the server, the page saved with its downloads.
                    val saved = if (_state.value.item == null) offline.title(id) else null
                    _state.update {
                        when {
                            saved != null -> it.copy(
                                loading = false,
                                item = saved,
                                season = it.season ?: saved.nextUp?.season ?: saved.seasons.firstOrNull()?.number,
                                message = "Sin conexión: solo se puede ver lo descargado"
                            )
                            // With the item on screen a failed reload is only a notice.
                            it.item == null -> it.copy(loading = false, error = e.userMessage())
                            else -> it.copy(loading = false, message = e.userMessage())
                        }
                    }
                }
        }
    }

    fun selectSeason(number: Int) = _state.update { it.copy(season = number) }

    /** The file "Reproducir" would start: what is half watched, else the first thing to see. */
    fun primaryFile(): Pair<LibraryFileDto, Long>? {
        val item = _state.value.item ?: return null
        item.resume?.let { return it to (it.watch?.positionMs ?: 0L) }
        if (item.isSeries) {
            val episode = item.nextUp ?: item.seasons.firstOrNull()?.episodes?.firstOrNull() ?: return null
            return episodeFile(episode)
        }
        val file = item.files.firstOrNull() ?: return null
        return file to 0L
    }

    fun episodeFile(episode: LibraryEpisodeDto): Pair<LibraryFileDto, Long>? {
        val file = episode.files.firstOrNull() ?: return null
        val start = episode.watch?.takeIf { it.inProgress && it.fileId == file.fileId }?.positionMs
            ?: file.watch?.takeIf { it.inProgress }?.positionMs
            ?: 0L
        return file to start
    }

    fun titleFor(file: LibraryFileDto): String {
        val item = _state.value.item
        return when {
            item == null -> file.fileName
            item.isSeries && file.episode != null -> "${item.title} · T${file.season ?: 1} E${file.episode}"
            else -> item.title
        }
    }

    fun play(file: LibraryFileDto, startMs: Long) {
        viewModelScope.launch {
            _events.send(launcher.resolve(file.file, file.channelId, titleFor(file), startMs))
        }
    }

    /** Puts the title in "Mi lista" or takes it out. */
    fun toggleWatchlist() {
        val item = _state.value.item ?: return
        setInList("watchlist", !item.inWatchlist, if (item.inWatchlist) "Quitado de Mi lista" else "Añadido a Mi lista")
    }

    /** Puts the title in one of the user's lists or takes it out. */
    fun toggleList(list: com.mateof.tfmtv.data.model.LibraryListDto) {
        val item = _state.value.item ?: return
        val inside = item.inLists.orEmpty().contains(list.id)
        setInList(list.id, !inside, if (inside) "Quitado de ${list.title}" else "Añadido a ${list.title}")
    }

    private fun setInList(listId: String, inList: Boolean, done: String) {
        val item = _state.value.item ?: return
        viewModelScope.launch {
            runCatching { repo.setInList(listId, item.id, inList) }
                .onSuccess {
                    _state.update { it.copy(message = done) }
                    load(item.id)
                }
                .onFailure { e -> _state.update { it.copy(message = e.userMessage()) } }
        }
    }

    fun toggleWatched() {
        val item = _state.value.item ?: return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            runCatching { repo.setItemWatched(item.id, !item.watch.completed) }
                .onSuccess { updated ->
                    _state.update { it.copy(busy = false, item = updated ?: it.item) }
                    if (updated == null) load(item.id)
                }
                .onFailure { e -> _state.update { it.copy(busy = false, message = e.userMessage()) } }
        }
    }

    fun setSeasonWatched(season: Int, watched: Boolean) {
        val item = _state.value.item ?: return
        viewModelScope.launch {
            runCatching { repo.setItemWatched(item.id, watched, season) }
                .onSuccess { updated ->
                    _state.update {
                        it.copy(item = updated ?: it.item, message = "Temporada $season marcada como ${if (watched) "vista" else "no vista"}")
                    }
                    if (updated == null) load(item.id)
                }
                .onFailure { e -> say("No se pudo: ${e.userMessage()}") }
        }
    }

    fun setWatched(file: LibraryFileDto, watched: Boolean) {
        viewModelScope.launch {
            val result = actions.setWatched(file, watched)
            say(result.getOrElse { it.message.orEmpty() })
            if (result.isSuccess) load(itemId)
        }
    }

    /** Asks the provider for the metadata and the episodes again. */
    fun refreshMetadata() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = "Actualizando los datos…") }
        viewModelScope.launch {
            runCatching { repo.refreshItem(itemId) }
                .onSuccess {
                    _state.update { it.copy(busy = false, message = "Datos actualizados") }
                    load(itemId)
                }
                .onFailure { e -> _state.update { it.copy(busy = false, message = "No se pudo: ${e.userMessage()}") } }
        }
    }

    // ----- downloads -----

    /** The copy of an episode that is downloaded: the lightest one. */
    private fun lightest(files: List<LibraryFileDto>): LibraryFileDto? = files.minByOrNull { if (it.size > 0) it.size else Long.MAX_VALUE }

    fun episodeRequest(episode: LibraryEpisodeDto): com.mateof.tfmtv.offline.DownloadRequest? =
        lightest(episode.files)?.let { com.mateof.tfmtv.offline.DownloadRequest(it, episode.season, episode.number, episode.title) }

    fun seasonRequests(number: Int): List<com.mateof.tfmtv.offline.DownloadRequest> =
        _state.value.item?.seasons?.firstOrNull { it.number == number }?.episodes.orEmpty().mapNotNull(::episodeRequest)

    fun seriesRequests(): List<com.mateof.tfmtv.offline.DownloadRequest> =
        _state.value.item?.seasons.orEmpty().filter { it.number > 0 }.flatMap { s -> s.episodes.mapNotNull(::episodeRequest) }

    /** The next [count] episodes not watched yet, from the one to watch next. */
    fun nextRequests(count: Int): List<com.mateof.tfmtv.offline.DownloadRequest> {
        val item = _state.value.item ?: return emptyList()
        val episodes = item.seasons.filter { it.number > 0 }.sortedBy { it.number }.flatMap { s -> s.episodes.sortedBy { it.number } }
        val from = item.nextUp?.let { n -> episodes.indexOfFirst { it.season == n.season && it.number == n.number } }?.takeIf { it >= 0 }
            ?: episodes.indexOfFirst { !it.completed }.takeIf { it >= 0 } ?: return emptyList()
        return episodes.drop(from).filter { !it.completed }.take(count).mapNotNull(::episodeRequest)
    }

    fun download(requests: List<com.mateof.tfmtv.offline.DownloadRequest>) {
        val item = _state.value.item ?: return
        if (requests.isEmpty()) {
            say("No hay nada que descargar")
            return
        }
        viewModelScope.launch { say(offline.download(item, requests, session.user.value)) }
    }

    fun deleteDownload(key: String) {
        viewModelScope.launch {
            offline.delete(key)
            say("Descarga borrada")
        }
    }

    fun deleteDownloads() {
        val item = _state.value.item ?: return
        viewModelScope.launch {
            offline.deleteTitle(item.id)
            say("Descargas borradas")
        }
    }

    fun pauseDownload(key: String) = viewModelScope.launch { offline.pause(key) }
    fun resumeDownload(key: String) = viewModelScope.launch { offline.resume(key) }

    fun say(text: String) = _state.update { it.copy(message = text) }
    fun messageShown() = _state.update { it.copy(message = null) }
}

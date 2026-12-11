package com.mateof.tfmtv.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mateof.tfmtv.data.model.ApiFileDto
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.media.PlayEvent
import com.mateof.tfmtv.media.PlayLauncher
import com.mateof.tfmtv.offline.DownloadState
import com.mateof.tfmtv.offline.OfflineDownloads
import com.mateof.tfmtv.offline.OfflineFile
import com.mateof.tfmtv.offline.OfflineSettings
import com.mateof.tfmtv.offline.OfflineStorage
import com.mateof.tfmtv.offline.StorageFolder
import com.mateof.tfmtv.offline.label
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** A downloaded title and its files (one for a movie, the episodes of a series). */
data class DownloadGroup(
    val itemId: String,
    val title: String,
    val detail: LibraryItemDetailDto?,
    val files: List<OfflineFile>
) {
    val bytes: Long get() = files.sumOf { if (it.isDone) it.size else it.downloaded }
    val isSeries: Boolean get() = detail?.isSeries == true || files.any { it.episode != null }
}

data class DownloadsState(
    val groups: List<DownloadGroup> = emptyList(),
    val settings: OfflineSettings = OfflineSettings(),
    val online: Boolean = false
) {
    val usedBytes: Long get() = groups.sumOf { it.bytes }
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val offline: OfflineDownloads,
    private val storage: OfflineStorage,
    private val launcher: PlayLauncher
) : ViewModel() {

    val state: StateFlow<DownloadsState> = combine(offline.data, offline.owner, offline.online) { data, owner, online ->
        val titles = offline.titlesOf(data, owner).associateBy { it.itemId }
        val groups = offline.mine(data, owner)
            .groupBy { it.itemId }
            .map { (itemId, files) ->
                val detail = titles[itemId]?.detail
                DownloadGroup(
                    itemId = itemId,
                    title = detail?.title ?: files.first().fileName,
                    detail = detail,
                    files = files.sortedWith(compareBy({ it.season ?: 0 }, { it.episode ?: 0 }, { it.fileName }))
                )
            }
            .sortedByDescending { g -> g.files.maxOf { it.addedAt } }
        DownloadsState(groups, data.settings, online)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsState())

    private val _folders = MutableStateFlow<List<StorageFolder>>(emptyList())
    val folders: StateFlow<List<StorageFolder>> = _folders.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _events = Channel<PlayEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        loadFolders()
        // What was watched since the screen was last open.
        viewModelScope.launch { offline.sweepWatched() }
    }

    fun loadFolders() {
        viewModelScope.launch { _folders.value = withContext(Dispatchers.IO) { storage.folders() } }
    }

    /** The folder the next downloads go to (the chosen one, or the first if it is not mounted). */
    fun currentFolder(settings: OfflineSettings): StorageFolder? =
        _folders.value.firstOrNull { it.path == settings.folder } ?: _folders.value.firstOrNull()

    fun play(group: DownloadGroup, file: OfflineFile) {
        viewModelScope.launch {
            val title = if (file.episode != null) "${group.title} · T${file.season ?: 1} E${file.episode}" else group.title
            // A file watched to the end starts again from the beginning.
            val start = if (file.completed) 0L else null
            _events.send(launcher.resolve(ApiFileDto(id = file.fileId, name = file.fileName, isFile = true), file.channelId, title, start))
        }
    }

    /** The main action of a row: play what is downloaded, stop what is going, go on with what is stopped. */
    fun primary(group: DownloadGroup, file: OfflineFile) {
        when (file.state) {
            DownloadState.DONE -> play(group, file)
            DownloadState.QUEUED, DownloadState.DOWNLOADING -> pause(file)
            else -> resume(file)
        }
    }

    fun pause(file: OfflineFile) = viewModelScope.launch { offline.pause(file.key) }

    fun resume(file: OfflineFile) {
        viewModelScope.launch {
            if (!offline.online.value) {
                _message.value = "Sin conexión: la descarga sigue cuando vuelva el servidor"
            }
            offline.resume(file.key)
        }
    }

    fun delete(file: OfflineFile, group: DownloadGroup) {
        viewModelScope.launch {
            offline.delete(file.key)
            _message.value = "Borrado: ${file.label(group.detail)}"
        }
    }

    fun deleteGroup(group: DownloadGroup) {
        viewModelScope.launch {
            offline.deleteTitle(group.itemId)
            _message.value = "Borradas las descargas de ${group.title}"
        }
    }

    fun setFolder(path: String) {
        viewModelScope.launch {
            offline.setFolder(path)
            _message.value = "Las próximas descargas se guardan ahí. Las que ya tienes se quedan donde están."
        }
    }

    fun toggleDeleteWatched() {
        viewModelScope.launch { offline.setDeleteWatched(!state.value.settings.deleteWatched) }
    }

    fun messageShown() = _message.update { null }
}

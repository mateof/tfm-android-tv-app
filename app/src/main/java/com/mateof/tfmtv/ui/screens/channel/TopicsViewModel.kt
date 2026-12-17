package com.mateof.tfmtv.ui.screens.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.model.ChatTopicDto
import com.mateof.tfmtv.data.repo.ChannelsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TopicsState(
    val loading: Boolean = true,
    val error: String? = null,
    val topics: List<ChatTopicDto> = emptyList()
)

/** The topics of a group with topics (`messages.topics`), before going into one of them. */
@HiltViewModel
class TopicsViewModel @Inject constructor(
    private val channels: ChannelsRepository
) : ViewModel() {

    private var channelId: Long = 0
    private var job: Job? = null

    private val _state = MutableStateFlow(TopicsState())
    val state: StateFlow<TopicsState> = _state.asStateFlow()

    /** The card the screen was left through, to give it the focus back. */
    var lastFocus: String? = null

    fun start(id: Long) {
        if (channelId == id) return
        channelId = id
        load()
    }

    fun load() {
        job?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            runCatching { channels.topics(channelId) }
                .onSuccess { topics -> _state.update { it.copy(loading = false, topics = topics) } }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _state.update { it.copy(loading = false, error = e.userMessage()) }
                }
        }
    }
}


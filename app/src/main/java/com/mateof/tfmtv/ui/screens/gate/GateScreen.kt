package com.mateof.tfmtv.ui.screens.gate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.api.SystemApi
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.ui.components.ErrorState
import com.mateof.tfmtv.ui.components.Loading
import com.mateof.tfmtv.ui.components.Logo
import com.mateof.tfmtv.ui.components.PillButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GateState(
    val checking: Boolean = true,
    val needsSetup: Boolean = false,
    val ready: Boolean = false,
    /** The administrator's account has profiles and none was remembered: "¿Quién está viendo?". */
    val chooseProfile: Boolean = false,
    val error: String? = null,
    /** Without the server, how many downloads of the last user can still be watched. */
    val downloads: Int = 0
)

@HiltViewModel
class GateViewModel @Inject constructor(
    private val prefs: ServerPreferences,
    private val system: SystemApi,
    private val session: com.mateof.tfmtv.data.repo.UserSession,
    private val offline: com.mateof.tfmtv.offline.OfflineDownloads
) : ViewModel() {

    private val _state = MutableStateFlow(GateState())
    val state: StateFlow<GateState> = _state.asStateFlow()

    init { check() }

    fun check() {
        _state.update { GateState(checking = true) }
        viewModelScope.launch {
            val config = prefs.awaitLoaded()
            if (!config.configured || config.baseUrl.isBlank()) {
                _state.update { GateState(checking = false, needsSetup = true) }
                return@launch
            }
            runCatching { system.ping() }
                .onSuccess {
                    // What this app may show (everything for the administrator)
                    // Also tells the downloads who is using the app.
                    session.load()
                    val choose = session.mustChooseProfile()
                    _state.update { GateState(checking = false, ready = !choose, chooseProfile = choose) }
                }
                .onFailure { e ->
                    offline.onOffline()
                    val downloads = offline.mine(offline.data.value).count { it.isDone }
                    _state.update { GateState(checking = false, error = e.userMessage(), downloads = downloads) }
                }
        }
    }
}

@Composable
fun GateScreen(onSetup: () -> Unit, onReady: () -> Unit, onDownloads: () -> Unit = {}, onProfiles: () -> Unit = onReady) {
    val vm: GateViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.needsSetup, state.ready, state.chooseProfile) {
        when {
            state.needsSetup -> onSetup()
            state.chooseProfile -> onProfiles()
            state.ready -> onReady()
        }
    }

    when {
        state.error != null -> ErrorState(
            message = "No se puede conectar con el servidor: ${state.error!!}" +
                if (state.downloads > 0) ". Lo descargado se puede ver sin conexión." else "",
            onRetry = vm::check
        ) {
            if (state.downloads > 0) PillButton("Ver descargas (${state.downloads})", Icons.Outlined.DownloadDone, onDownloads, primary = true)
            PillButton("Cambiar servidor", Icons.Outlined.Dns, onSetup)
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Logo(84)
                Text("TFM TV", style = MaterialTheme.typography.headlineMedium)
                Loading(Modifier.size(60.dp))
            }
        }
    }
}

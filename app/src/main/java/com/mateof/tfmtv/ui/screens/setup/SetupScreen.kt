package com.mateof.tfmtv.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.api.SystemApi
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.data.repo.UserSession
import com.mateof.tfmtv.ui.components.TabChip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.mateof.tfmtv.ui.components.ClickToEdit
import com.mateof.tfmtv.ui.components.clickToEditColors
import com.mateof.tfmtv.ui.components.Logo
import com.mateof.tfmtv.ui.components.PillButton
import com.mateof.tfmtv.ui.theme.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.ui.draw.clip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SetupState(
    val baseUrl: String = "",
    /** Sign in with a name and password (a key of its own) instead of the server API key. */
    val asUser: Boolean = true,
    val username: String = "",
    val password: String = "",
    val apiKey: String = "",
    val testing: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val prefs: ServerPreferences,
    private val system: SystemApi,
    private val session: UserSession
) : ViewModel() {

    private val _state = MutableStateFlow(SetupState(baseUrl = prefs.current.baseUrl).withKey(prefs.current.apiKey))
    val state: StateFlow<SetupState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val config = prefs.awaitLoaded()
            _state.update { it.copy(baseUrl = config.baseUrl).withKey(config.apiKey) }
        }
    }

    /** A server API key opens the key form; a user key is never shown (it is renewed by signing in). */
    private fun SetupState.withKey(key: String): SetupState =
        if (key.isNotBlank() && !key.startsWith(UserSession.USER_KEY_PREFIX)) copy(asUser = false, apiKey = key) else copy(apiKey = "")

    fun setUrl(value: String) = _state.update { it.copy(baseUrl = value, error = null) }
    fun setKey(value: String) = _state.update { it.copy(apiKey = value, error = null) }
    fun setUsername(value: String) = _state.update { it.copy(username = value, error = null) }
    fun setPassword(value: String) = _state.update { it.copy(password = value, error = null) }
    fun setAsUser(value: Boolean) = _state.update { it.copy(asUser = value, error = null) }

    fun connect() {
        val url = normalize(_state.value.baseUrl)
        if (url.isBlank()) {
            _state.update { it.copy(error = "Introduce la dirección del servidor") }
            return
        }
        val s = _state.value
        if (s.asUser && s.password.isBlank()) {
            _state.update { it.copy(error = "Introduce la contraseña") }
            return
        }
        _state.update { it.copy(testing = true, error = null, baseUrl = url) }
        viewModelScope.launch {
            if (s.asUser) {
                runCatching { session.signIn(url, s.username, s.password) }
                    .onSuccess { _state.update { st -> st.copy(testing = false, saved = true, password = "") } }
                    .onFailure { e -> _state.update { st -> st.copy(testing = false, error = signInError(e)) } }
                return@launch
            }
            prefs.save(url, s.apiKey.trim())
            runCatching { system.info() }
                .onSuccess {
                    // Who the key is (the administrator, or the user of a device key): its downloads.
                    session.load()
                    _state.update { s -> s.copy(testing = false, saved = true) }
                }
                .onFailure { e ->
                    _state.update { s -> s.copy(testing = false, error = e.userMessage()) }
                }
        }
    }

    private fun signInError(e: Throwable): String {
        val api = e as? com.mateof.tfmtv.core.ApiException
        return when {
            api?.httpStatus == 401 -> "Usuario o contraseña incorrectos"
            api?.httpStatus == 404 -> "Este servidor no tiene usuarios: entra con la API key"
            api?.httpStatus == 409 -> "El servidor no tiene contraseña: entra con la API key"
            api?.httpStatus == 429 -> "Demasiados intentos. Espera un poco"
            else -> e.userMessage()
        }
    }

    /** Typing a scheme on a D-pad keyboard is painful, so plain host:port is accepted. */
    private fun normalize(raw: String): String {
        val value = raw.trim().trimEnd('/')
        if (value.isBlank()) return ""
        return if (value.startsWith("http://") || value.startsWith("https://")) value
        else "http://$value"
    }
}

@Composable
fun SetupScreen(onDone: () -> Unit) {
    val vm: SetupViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val firstField = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.saved) { if (state.saved) onDone() }
    LaunchedEffect(Unit) { runCatching { firstField.requestFocus() } }

    // On a phone (or a small screen) the form is taller than the screen, more so
    // with the keyboard open: it scrolls, so "Conectar" can always be reached.
    Box(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Surface.copy(alpha = 0.85f))
                .padding(horizontal = 40.dp, vertical = 34.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Logo(52)
                Column {
                    Text("TFM TV", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Conecta con tu servidor de Telegram File Manager.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ClickToEdit(Modifier.fillMaxWidth().focusRequester(firstField)) { fieldModifier, _ ->
                OutlinedTextField(
                    value = state.baseUrl,
                    onValueChange = vm::setUrl,
                    label = { androidx.compose.material3.Text("Servidor (ej. 192.168.1.10:5257)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    colors = clickToEditColors(),
                    modifier = fieldModifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TabChip("Usuario y contraseña", selected = state.asUser, onClick = { vm.setAsUser(true) })
                TabChip("API key", selected = !state.asUser, onClick = { vm.setAsUser(false) })
            }

            if (state.asUser) {
                ClickToEdit(Modifier.fillMaxWidth()) { fieldModifier, _ ->
                    OutlinedTextField(
                        value = state.username,
                        onValueChange = vm::setUsername,
                        label = { androidx.compose.material3.Text("Usuario (vacío o admin: el administrador)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        colors = clickToEditColors(),
                        modifier = fieldModifier.fillMaxWidth()
                    )
                }
                ClickToEdit(Modifier.fillMaxWidth()) { fieldModifier, done ->
                    OutlinedTextField(
                        value = state.password,
                        onValueChange = vm::setPassword,
                        label = { androidx.compose.material3.Text("Contraseña") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { done(); vm.connect() }),
                        colors = clickToEditColors(),
                        modifier = fieldModifier.fillMaxWidth()
                    )
                }
            } else ClickToEdit(Modifier.fillMaxWidth()) { fieldModifier, done ->
                OutlinedTextField(
                    value = state.apiKey,
                    onValueChange = vm::setKey,
                    label = { androidx.compose.material3.Text("API key (si el servidor la pide)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { done(); vm.connect() }),
                    colors = clickToEditColors(),
                    modifier = fieldModifier.fillMaxWidth()
                )
            }

            if (state.error != null) {
                Text(
                    state.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            PillButton(
                label = if (state.testing) "Conectando…" else "Conectar",
                icon = Icons.Outlined.Link,
                onClick = vm::connect,
                enabled = !state.testing,
                primary = true
            )
        }
    }
}

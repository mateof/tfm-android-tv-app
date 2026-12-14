package com.mateof.tfmtv.ui.screens.profiles

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.ApiException
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.model.ProfileDto
import com.mateof.tfmtv.data.prefs.ServerPreferences
import com.mateof.tfmtv.data.repo.UserSession
import com.mateof.tfmtv.ui.components.FocusCard
import com.mateof.tfmtv.ui.components.Loading
import com.mateof.tfmtv.ui.components.Logo
import com.mateof.tfmtv.ui.components.PillButton
import com.mateof.tfmtv.ui.components.requestSoon
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.seedBrush
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

const val PIN_MIN = 4
const val PIN_MAX = 8

data class ProfilesState(
    val loading: Boolean = true,
    val profiles: List<ProfileDto> = emptyList(),
    val activeId: String? = null,
    /** The profile whose PIN is being typed. */
    val chosen: ProfileDto? = null,
    val pin: String = "",
    val remember: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val done: Boolean = false
)

/** What the picker says when the server refuses a PIN. */
fun profileError(e: Throwable): String = when ((e as? ApiException)?.code) {
    "invalid_pin" -> "PIN incorrecto"
    "too_many_attempts" -> "Demasiados PIN incorrectos. Espera unos minutos y vuelve a intentarlo."
    else -> e.userMessage()
}

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val session: UserSession,
    prefs: ServerPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(ProfilesState(remember = prefs.rememberProfile.value))
    val state: StateFlow<ProfilesState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { session.listProfiles() }
                .onSuccess { list -> _state.update { it.copy(loading = false, profiles = list.profiles, activeId = list.activeId) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.userMessage()) } }
        }
    }

    fun choose(profile: ProfileDto) {
        if (_state.value.busy) return
        if (profile.hasPin) _state.update { it.copy(chosen = profile, pin = "", error = null) }
        else select(profile, null)
    }

    fun digit(d: Int) {
        if (_state.value.busy) return
        _state.update { if (it.pin.length >= PIN_MAX) it else it.copy(pin = it.pin + d, error = null) }
    }

    fun deleteDigit() = _state.update { it.copy(pin = it.pin.dropLast(1)) }

    /** From the PIN back to the list. */
    fun back() = _state.update { it.copy(chosen = null, pin = "", error = null) }

    fun toggleRemember() = _state.update { it.copy(remember = !it.remember) }

    fun submit() {
        val s = _state.value
        val profile = s.chosen ?: return
        if (s.pin.length >= PIN_MIN) select(profile, s.pin)
    }

    private fun select(profile: ProfileDto, pin: String?) {
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            runCatching { session.selectProfile(profile.id, pin, _state.value.remember) }
                .onSuccess { _state.update { it.copy(busy = false, done = true) } }
                .onFailure { e -> _state.update { it.copy(busy = false, pin = "", error = profileError(e)) } }
        }
    }

    fun signOut(then: () -> Unit) {
        viewModelScope.launch {
            session.signOut()
            then()
        }
    }
}

private fun ProfileDto.label(): String = if (isAdmin) "Administrador" else name

/**
 * "¿Quién está viendo?": the administrator and its profiles. One with a PIN
 * asks for it with a keypad the remote can use (its number keys work too).
 * [onCancel] is there when it was opened from the app, to go back unchanged.
 */
@Composable
fun ProfilesScreen(onDone: () -> Unit, onSignOut: () -> Unit, onCancel: (() -> Unit)? = null) {
    val vm: ProfilesViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.done) { if (state.done) onDone() }
    BackHandler(enabled = state.chosen != null) { vm.back() }
    if (onCancel != null) BackHandler(enabled = state.chosen == null) { onCancel() }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            state.loading -> Loading(Modifier.size(60.dp))
            state.chosen != null -> PinPad(state, vm)
            else -> Chooser(state, vm, onSignOut, onCancel)
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(seedBrush(name)),
        contentAlignment = Alignment.Center
    ) {
        Text(name.trim().take(1).uppercase(), style = MaterialTheme.typography.displaySmall, color = Color.White.copy(alpha = 0.9f))
    }
}

@Composable
private fun RememberToggle(state: ProfilesState, vm: ProfilesViewModel) {
    PillButton(
        "Recordar este perfil en este dispositivo",
        if (state.remember) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
        vm::toggleRemember
    )
}

@Composable
private fun Chooser(state: ProfilesState, vm: ProfilesViewModel, onSignOut: () -> Unit, onCancel: (() -> Unit)?) {
    val first = remember { FocusRequester() }
    LaunchedEffect(state.profiles.size) { if (state.profiles.isNotEmpty()) first.requestSoon() }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Logo(56)
        Text("¿Quién está viendo?", style = MaterialTheme.typography.headlineMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            itemsIndexed(state.profiles, key = { _, p -> p.id }) { index, p ->
                val active = p.id == state.activeId
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(150.dp)) {
                    FocusCard(
                        onClick = { vm.choose(p) },
                        corner = 75.dp,
                        modifier = Modifier.size(132.dp).then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Avatar(p.label(), 132) }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            p.label(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (active) MaterialTheme.colorScheme.onSurface else OnSurfaceMuted
                        )
                        if (p.hasPin) Icon(Icons.Outlined.Lock, contentDescription = "Con PIN", modifier = Modifier.size(16.dp), tint = OnSurfaceMuted)
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        RememberToggle(state, vm)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onCancel != null) PillButton("Volver", Icons.Outlined.ArrowBack, onCancel)
            PillButton("Cerrar sesión", Icons.AutoMirrored.Outlined.Logout, { vm.signOut(onSignOut) })
        }
    }
}

@Composable
private fun PinPad(state: ProfilesState, vm: ProfilesViewModel) {
    val profile = state.chosen ?: return
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(profile.id) { firstKey.requestSoon() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        // The number keys of the remote type the PIN too.
        modifier = Modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (val code = event.nativeKeyEvent.keyCode) {
                in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> { vm.digit(code - AndroidKeyEvent.KEYCODE_0); true }
                in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 -> { vm.digit(code - AndroidKeyEvent.KEYCODE_NUMPAD_0); true }
                AndroidKeyEvent.KEYCODE_DEL -> { vm.deleteDigit(); true }
                else -> false
            }
        }
    ) {
        Avatar(profile.label(), 96)
        Text(profile.label(), style = MaterialTheme.typography.headlineSmall)
        Text("Escribe el PIN de este perfil", color = OnSurfaceMuted)
        // One dot per digit typed.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(20.dp)) {
            repeat(maxOf(PIN_MIN, state.pin.length)) { i ->
                Box(
                    Modifier.size(16.dp).clip(CircleShape).background(
                        if (i < state.pin.length) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.18f)
                    )
                )
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEachIndexed { c, d ->
                        PillButton(
                            "$d", null, { vm.digit(d) },
                            modifier = Modifier.width(76.dp).then(if (r == 0 && c == 0) Modifier.focusRequester(firstKey) else Modifier)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Borrar", null, vm::deleteDigit, modifier = Modifier.width(76.dp))
                PillButton("0", null, { vm.digit(0) }, modifier = Modifier.width(76.dp))
                PillButton("OK", null, vm::submit, enabled = state.pin.length >= PIN_MIN && !state.busy, primary = true, modifier = Modifier.width(76.dp))
            }
        }
        RememberToggle(state, vm)
        PillButton("Volver", Icons.Outlined.ArrowBack, vm::back)
    }
}

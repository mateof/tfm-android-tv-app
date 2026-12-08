package com.mateof.tfmtv.ui.screens.trailer

import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.data.model.VideoDto
import com.mateof.tfmtv.media.Trailers
import com.mateof.tfmtv.ui.components.Loading
import com.mateof.tfmtv.ui.components.PillButton
import com.mateof.tfmtv.ui.components.ProgressBar
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerError
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants.PlayerState
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

/** Seconds a left or right press moves the trailer. */
internal const val TRAILER_STEP_SECONDS = 10f

/** How long YouTube gets to start playing before the screen gives up on it. */
private const val START_TIMEOUT_MS = 25_000L

/** Where a jump of [delta] seconds lands, within the trailer. */
internal fun seekTarget(position: Float, duration: Float, delta: Float): Float {
    val target = (position + delta).coerceAtLeast(0f)
    return if (duration > 0f) target.coerceAtMost((duration - 1f).coerceAtLeast(0f)) else target
}

/** What to tell when YouTube refuses to play the trailer here. */
internal fun trailerErrorText(error: PlayerError): String = when (error) {
    PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER -> "Este tráiler sólo se puede ver en YouTube."
    PlayerError.VIDEO_NOT_FOUND -> "Este tráiler ya no está en YouTube o es privado."
    else -> "YouTube no ha dejado reproducir el tráiler dentro de la app."
}

/**
 * A YouTube trailer in the IFrame player, inside a WebView. YouTube's own
 * controls are hidden: the WebView never takes the focus, and the remote
 * drives the player from here. OK pauses, left and right move 10 s, Back leaves.
 */
@Composable
fun TrailerScreen(videoKey: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val video = remember(videoKey) { VideoDto(key = videoKey, site = "YouTube") }
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var playerState by remember { mutableStateOf(PlayerState.UNSTARTED) }
    var started by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableIntStateOf(0) }
    var controls by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    // The player's listener names its parameters like these states
    val setDuration: (Float) -> Unit = { duration = it }
    val setError: (String) -> Unit = { error = it }

    // Made once for the screen: AndroidView only shows it, and leaving the screen releases it
    val playerView = remember(videoKey) {
        try {
            YouTubePlayerView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                enableAutomaticInitialization = false
                // The remote talks to this screen, never to the page in the WebView
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                val options = IFramePlayerOptions.Builder(context)
                    .controls(0)
                    .rel(0)
                    .ivLoadPolicy(3)
                    .fullscreen(0)
                    .langPref("es")
                    .build()
                initialize(object : AbstractYouTubePlayerListener() {
                    override fun onReady(youTubePlayer: YouTubePlayer) {
                        if (player != null) return
                        player = youTubePlayer
                        youTubePlayer.loadVideo(videoKey, 0f)
                    }

                    override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerState) {
                        playerState = state
                        if (state == PlayerState.PLAYING) started = true
                        if (state == PlayerState.ENDED) onBack()
                    }

                    override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                        position = second
                    }

                    override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                        if (duration > 0f) setDuration(duration)
                    }

                    override fun onError(youTubePlayer: YouTubePlayer, error: PlayerError) {
                        setError(trailerErrorText(error))
                    }
                }, false, options)
            }
        } catch (e: Exception) {
            // No WebView on this device (some Android TV builds ship without it)
            null
        }
    }

    // Out of sight it pauses; leaving the screen releases the WebView
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, playerView) {
        playerView?.let(lifecycle::addObserver)
        onDispose {
            playerView?.let(lifecycle::removeObserver)
            playerView?.release()
        }
    }

    LaunchedEffect(playerView) {
        if (playerView == null) error = "Esta tele no tiene WebView, el componente que hace falta para ver el tráiler dentro de la app."
    }

    LaunchedEffect(Unit) {
        delay(START_TIMEOUT_MS)
        if (!started && error == null) error = "YouTube no ha respondido. Comprueba la conexión o ábrelo fuera."
    }

    LaunchedEffect(touched, playerState) {
        controls = true
        if (playerState == PlayerState.PLAYING) {
            delay(4_000)
            controls = false
        }
    }

    LaunchedEffect(error) { if (error == null) focus.requestFocus() }

    fun seek(delta: Float) {
        val p = player ?: return
        val target = seekTarget(position, duration, delta)
        position = target
        p.seekTo(target)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (error != null || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                touched++
                val p = player
                when (event.key.nativeKeyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                    android.view.KeyEvent.KEYCODE_SPACE,
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        // While it loads it is about to play, so OK stops it too
                        if (playerState == PlayerState.PLAYING || playerState == PlayerState.BUFFERING) p?.pause() else p?.play()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> { p?.play(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { p?.pause(); true }
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> { seek(-TRAILER_STEP_SECONDS); true }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seek(TRAILER_STEP_SECONDS); true }
                    android.view.KeyEvent.KEYCODE_DPAD_UP,
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> true
                    else -> false
                }
            }
            .focusable()
    ) {
        if (error == null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> playerView ?: View(ctx) }
            )

            if (!started) Loading(label = "Cargando el tráiler…")

            AnimatedVisibility(
                visible = controls && started,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Controls(title, position, duration)
            }

            if (started && playerState == PlayerState.PAUSED) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Pause, contentDescription = "En pausa", tint = Color.White, modifier = Modifier.size(48.dp))
                }
            }
        } else {
            ErrorPanel(
                message = error.orEmpty(),
                onOutside = {
                    if (Trailers.openOutside(context, video)) onBack()
                    else error = "No hay ninguna aplicación que abra el tráiler fuera de TFM TV."
                },
                onBack = onBack
            )
        }
    }
}

@Composable
private fun Controls(title: String, position: Float, duration: Float) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
            .padding(start = 48.dp, end = 48.dp, top = 60.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title.ifBlank { "Tráiler" }, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        ProgressBar(if (duration > 0f) (position / duration).coerceIn(0f, 1f) else 0f, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "${Format.duration((position * 1000).toLong())} / ${Format.duration((duration * 1000).toLong())}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
            Text("OK pausa  ·  ◀ ▶ 10 s  ·  Atrás salir", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceMuted)
        }
    }
}

@Composable
private fun ErrorPanel(message: String, onOutside: () -> Unit, onBack: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(message) { runCatching { first.requestFocus() } }
    Column(
        Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)
    ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = OnSurfaceMuted, modifier = Modifier.size(48.dp))
        Text(message, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Abrir fuera", Icons.AutoMirrored.Outlined.OpenInNew, onOutside, primary = true, modifier = Modifier.focusRequester(first))
            PillButton("Volver", Icons.AutoMirrored.Outlined.ArrowBack, onBack)
        }
    }
}

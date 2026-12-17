package com.mateof.tfmtv.ui.screens.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.data.model.ChatTopicDto
import com.mateof.tfmtv.ui.components.ChannelAvatar
import com.mateof.tfmtv.ui.components.ErrorState
import com.mateof.tfmtv.ui.components.FocusCard
import com.mateof.tfmtv.ui.components.SkeletonGrid
import com.mateof.tfmtv.ui.components.rememberFocusReturn
import com.mateof.tfmtv.ui.components.requestSoon
import com.mateof.tfmtv.ui.components.returnFocus
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.palette
import kotlinx.coroutines.delay

/**
 * A group with topics opens on its topics: each one leads to the messages of
 * that topic, and the last card to the whole group as any other channel.
 */
@Composable
fun TopicsScreen(
    channelId: Long,
    channelName: String,
    onTopic: (ChatTopicDto) -> Unit,
    onWholeGroup: () -> Unit
) {
    val vm: TopicsViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(channelId) { vm.start(channelId) }

    val first = remember { FocusRequester() }
    // Coming back from a topic the card left through takes the focus (returnFocus);
    // otherwise the first card does, as soon as there is one.
    LaunchedEffect(state.loading, state.error) {
        if (state.loading || state.error != null || vm.lastFocus != null) return@LaunchedEffect
        delay(140)
        first.requestSoon(times = 20)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE, top = 22.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelAvatar(channelId, channelName, 46.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    text = channelName.ifBlank { "Grupo" },
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val count = state.topics.size
                Text(
                    text = if (state.loading) "Grupo con temas" else if (count == 1) "1 tema" else "$count temas",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted,
                    maxLines = 1
                )
            }
        }

        when {
            state.loading -> SkeletonGrid(columns = 3, ratio = 3.1f, modifier = Modifier.padding(start = 12.dp), rows = 3)
            state.error != null -> ErrorState(state.error!!, onRetry = vm::load)
            else -> {
                val gridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
                val back = rememberFocusReturn(vm.lastFocus)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(260.dp),
                    state = gridState,
                    contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 8.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(state.topics, key = { _, t -> "t-${t.id}" }) { index, topic ->
                        TopicTile(
                            title = topic.title,
                            subtitle = Format.day(topic.lastMessageDate).takeIf { it.isNotBlank() }?.let { "Último mensaje: $it" }.orEmpty(),
                            pinned = topic.isPinned,
                            closed = topic.isClosed,
                            onClick = {
                                vm.lastFocus = "t-${topic.id}"
                                onTopic(topic)
                            },
                            modifier = (if (index == 0) Modifier.focusRequester(first) else Modifier).returnFocus(back, "t-${topic.id}")
                        ) { TopicAvatar(topic, 54.dp) }
                    }
                    item(key = ALL) {
                        TopicTile(
                            title = "Todos los mensajes del grupo",
                            subtitle = if (state.topics.isEmpty()) "No se han encontrado temas" else "Carpetas, vídeos y mensajes de todos los temas",
                            onClick = {
                                vm.lastFocus = ALL
                                onWholeGroup()
                            },
                            modifier = (if (state.topics.isEmpty()) Modifier.focusRequester(first) else Modifier).returnFocus(back, ALL)
                        ) { RoundIcon(Icons.Outlined.Forum, palette.accent, 54.dp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    closed: Boolean = false,
    icon: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    FocusCard(
        onClick = onClick,
        corner = 16.dp,
        focusedScale = 1.04f,
        modifier = modifier.fillMaxWidth().height(86.dp).onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            icon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).then(
                            if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 900) else Modifier
                        )
                    )
                    if (pinned) Icon(Icons.Outlined.PushPin, contentDescription = "Fijado", tint = OnSurfaceMuted, modifier = Modifier.size(15.dp))
                    if (closed) Icon(Icons.Outlined.Lock, contentDescription = "Cerrado", tint = OnSurfaceMuted, modifier = Modifier.size(15.dp))
                }
                if (subtitle.isNotBlank()) Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (focused) palette.accent else OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The circle of a topic in its own colour, with its first letter (`#` for "General"), as Telegram draws it. */
@Composable
fun TopicAvatar(topic: ChatTopicDto, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color(topic.colorArgb)),
        contentAlignment = Alignment.Center
    ) {
        Text(topic.initial, style = MaterialTheme.typography.titleLarge, color = Color.White)
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, tint: Color, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

private const val ALL = "all"
private val SIDE = 48.dp

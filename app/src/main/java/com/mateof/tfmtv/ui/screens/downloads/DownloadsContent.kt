package com.mateof.tfmtv.ui.screens.downloads

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.media.PlayEvent
import com.mateof.tfmtv.offline.DownloadState
import com.mateof.tfmtv.offline.OfflineFile
import com.mateof.tfmtv.offline.label
import com.mateof.tfmtv.ui.components.ActionMenu
import com.mateof.tfmtv.ui.components.Art
import com.mateof.tfmtv.ui.components.ContentEnd
import com.mateof.tfmtv.ui.components.ContentStart
import com.mateof.tfmtv.ui.components.EmptyState
import com.mateof.tfmtv.ui.components.MenuAction
import com.mateof.tfmtv.ui.components.MessageBar
import com.mateof.tfmtv.ui.components.OptionPicker
import com.mateof.tfmtv.ui.components.PickerOption
import com.mateof.tfmtv.ui.components.PillButton
import com.mateof.tfmtv.ui.components.ProgressBar
import com.mateof.tfmtv.ui.components.ScreenHeader
import com.mateof.tfmtv.ui.components.entryFocus
import com.mateof.tfmtv.ui.components.listRowBorder
import com.mateof.tfmtv.ui.components.listRowColors
import com.mateof.tfmtv.ui.components.rememberMediaUrls
import com.mateof.tfmtv.ui.components.tapClick
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.palette

/**
 * The movies and episodes kept on this device: watch them (also without a
 * connection), stop, go on or delete their downloads, and where they go.
 */
@Composable
fun DownloadsContent(
    onPlayInternal: (PlayEvent.Internal) -> Unit,
    onOpenItem: (String) -> Unit
) {
    val vm: DownloadsViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val urls = rememberMediaUrls()
    var menu by remember { mutableStateOf<Pair<DownloadGroup, OfflineFile?>?>(null) }
    var pickFolder by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is PlayEvent.Internal -> onPlayInternal(event)
                else -> Unit
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val folder = vm.currentFolder(state.settings)
            ScreenHeader(
                "Descargas",
                detail = listOfNotNull(
                    if (state.groups.size == 1) "1 título" else "${state.groups.size} títulos",
                    Format.bytes(state.usedBytes),
                    folder?.let { "${Format.bytes(it.freeBytes)} libres" }
                ).joinToString(" · ")
            )
            Row(
                Modifier.padding(start = ContentStart - 6.dp, end = ContentEnd).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillButton(
                    "Guardar en: ${folder?.label ?: "este aparato"}",
                    Icons.Outlined.SdStorage,
                    {
                        vm.loadFolders()
                        pickFolder = true
                    },
                    modifier = Modifier.entryFocus(state.groups.isEmpty())
                )
                PillButton(
                    if (state.settings.deleteWatched) "Borrar lo visto: sí" else "Borrar lo visto: no",
                    Icons.Outlined.DeleteSweep,
                    vm::toggleDeleteWatched
                )
                if (!state.online) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp), tint = OnSurfaceMuted)
                        Text("Sin conexión: solo lo descargado", style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted)
                    }
                }
            }
            if (state.groups.isEmpty()) {
                EmptyState(
                    "Aún no hay nada descargado. En la ficha de una película o una serie, «Descargar» la guarda en este aparato para verla sin conexión.",
                    icon = Icons.Outlined.Download
                )
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(start = ContentStart, end = ContentEnd, top = 14.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.groups.forEachIndexed { groupIndex, group ->
                    item(key = "title-${group.itemId}") {
                        TitleHeader(
                            group = group,
                            posterUrl = urls.libraryImage(group.detail?.posterUrl, "w342"),
                            onClick = { menu = group to null },
                            modifier = Modifier.padding(top = if (groupIndex == 0) 0.dp else 14.dp).entryFocus(groupIndex == 0)
                        )
                    }
                    items(group.files, key = { it.key }) { file ->
                        FileRow(
                            file = file,
                            label = file.label(group.detail).let { if (group.isSeries) it else "Película" },
                            onClick = { vm.primary(group, file) },
                            onLongClick = { menu = group to file }
                        )
                    }
                }
            }
        }
        MessageBar(message, vm::messageShown)
    }

    menu?.let { (group, file) ->
        ActionMenu(
            title = if (file == null) group.title else file.label(group.detail),
            subtitle = if (file == null) "${group.files.size} ${if (group.files.size == 1) "fichero" else "ficheros"} · ${Format.bytes(group.bytes)}" else file.fileName,
            onDismiss = { menu = null },
            actions = buildList {
                if (file == null) {
                    if (state.online || group.detail != null) add(MenuAction("Abrir la ficha", Icons.Outlined.Info) { onOpenItem(group.itemId) })
                    group.files.firstOrNull { it.isDone && !it.completed }?.let { next ->
                        add(MenuAction("Reproducir ${next.label(group.detail).takeIf { group.isSeries } ?: ""}".trim(), Icons.Filled.PlayArrow) { vm.play(group, next) })
                    }
                    add(MenuAction("Borrar todas sus descargas", Icons.Outlined.Delete) { vm.deleteGroup(group) })
                } else {
                    when (file.state) {
                        DownloadState.DONE -> add(MenuAction(if (file.completed) "Ver otra vez" else "Reproducir", Icons.Filled.PlayArrow) { vm.play(group, file) })
                        DownloadState.QUEUED, DownloadState.DOWNLOADING -> add(MenuAction("Pausar", Icons.Outlined.Pause) { vm.pause(file) })
                        else -> add(MenuAction(if (file.state == DownloadState.MISSING) "Descargar otra vez" else "Reanudar", Icons.Outlined.Download) { vm.resume(file) })
                    }
                    add(MenuAction("Borrar la descarga", Icons.Outlined.Delete) { vm.delete(file, group) })
                }
            }
        )
    }

    if (pickFolder && folders.isNotEmpty()) {
        OptionPicker(
            title = "Guardar las descargas en",
            options = folders.map { PickerOption(it.path, it.label, "${Format.bytes(it.freeBytes)} libres de ${Format.bytes(it.totalBytes)}") },
            selected = vm.currentFolder(state.settings)?.path ?: folders.first().path,
            onSelect = vm::setFolder,
            onDismiss = { pickFolder = false }
        )
    }
}

@Composable
private fun TitleHeader(group: DownloadGroup, posterUrl: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().tapClick(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        border = listRowBorder(),
        colors = listRowColors(highlighted = true)
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(46.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) {
                Art(posterUrl, group.title, Icons.Outlined.Movie, iconSize = 20.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val done = group.files.count { it.isDone }
                Text(
                    listOfNotNull(
                        if (group.isSeries) (if (group.files.size == 1) "1 episodio" else "${group.files.size} episodios") else "Película",
                        if (done < group.files.size) "$done de ${group.files.size} descargados" else null,
                        Format.bytes(group.bytes)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted
                )
            }
        }
    }
}

@Composable
private fun FileRow(file: OfflineFile, label: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp).tapClick(onClick, onLongClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        border = listRowBorder(12.dp),
        colors = listRowColors()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(stateIcon(file), contentDescription = null, modifier = Modifier.size(20.dp), tint = if (file.state == DownloadState.FAILED) palette.accent else androidx.tv.material3.LocalContentColor.current)
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(stateText(file), style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted, maxLines = 1)
                if (file.completed) Icon(Icons.Filled.Check, contentDescription = "Visto", modifier = Modifier.size(18.dp))
            }
            if (file.state == DownloadState.DOWNLOADING || (file.state != DownloadState.DONE && file.downloaded > 0)) {
                Spacer(Modifier.height(7.dp))
                ProgressBar(file.progress)
            } else if (file.isDone && !file.completed && file.positionMs > 0 && file.durationMs > 0) {
                Spacer(Modifier.height(7.dp))
                ProgressBar((file.positionMs.toFloat() / file.durationMs).coerceIn(0f, 1f), height = 3.dp)
            }
        }
    }
}

private fun stateIcon(file: OfflineFile) = when (file.state) {
    DownloadState.DONE -> if (file.completed) Icons.Outlined.DownloadDone else Icons.Outlined.PlayCircle
    DownloadState.DOWNLOADING -> Icons.Outlined.Download
    DownloadState.QUEUED -> Icons.Outlined.Schedule
    DownloadState.PAUSED -> Icons.Outlined.Pause
    else -> Icons.Outlined.ErrorOutline
}

private fun stateText(file: OfflineFile): String = when (file.state) {
    DownloadState.DONE -> Format.bytes(file.size)
    DownloadState.DOWNLOADING -> "${(file.progress * 100).toInt()} % · ${Format.bytes(file.downloaded)} de ${Format.bytes(file.size)}"
    DownloadState.QUEUED -> "En cola · ${Format.bytes(file.size)}"
    DownloadState.PAUSED -> "Pausada · ${(file.progress * 100).toInt()} %"
    DownloadState.MISSING -> "El fichero ya no está (¿se quitó el USB?)"
    else -> file.error ?: "Error"
}

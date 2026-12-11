package com.mateof.tfmtv.ui.screens.library

import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkAdd
import com.mateof.tfmtv.ui.components.listRowBorder
import com.mateof.tfmtv.ui.components.listRowColors
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.offline.DownloadRequest
import com.mateof.tfmtv.offline.DownloadState
import com.mateof.tfmtv.offline.OfflineFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Pause
import com.mateof.tfmtv.data.model.CreditRole
import com.mateof.tfmtv.data.model.LibraryEpisodeDto
import com.mateof.tfmtv.data.model.LibraryFileDto
import com.mateof.tfmtv.data.model.LibraryItemDetailDto
import com.mateof.tfmtv.data.model.LibrarySeasonDto
import com.mateof.tfmtv.data.model.VideoDto
import com.mateof.tfmtv.media.PlayEvent
import com.mateof.tfmtv.media.Trailers
import com.mateof.tfmtv.ui.cast.CastSheet
import com.mateof.tfmtv.ui.cast.CastTarget
import com.mateof.tfmtv.ui.cast.CastViewModel
import com.mateof.tfmtv.ui.components.ActionMenu
import com.mateof.tfmtv.ui.components.Art
import com.mateof.tfmtv.ui.components.Badge
import com.mateof.tfmtv.ui.components.ErrorState
import com.mateof.tfmtv.ui.components.HeroBackdrop
import com.mateof.tfmtv.ui.components.IconPill
import com.mateof.tfmtv.ui.components.Loading
import com.mateof.tfmtv.ui.components.MenuAction
import com.mateof.tfmtv.ui.components.MessageBar
import com.mateof.tfmtv.ui.components.PillButton
import com.mateof.tfmtv.ui.components.ProgressBar
import com.mateof.tfmtv.ui.components.TabChip
import com.mateof.tfmtv.ui.components.rememberFocusReturn
import com.mateof.tfmtv.ui.components.rememberMediaUrls
import com.mateof.tfmtv.ui.components.requestSoon
import com.mateof.tfmtv.ui.components.returnFocus
import com.mateof.tfmtv.ui.components.tapClick
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.Star
import com.mateof.tfmtv.ui.theme.palette
import kotlinx.coroutines.delay

@Composable
fun LibraryItemScreen(
    itemId: String,
    onIdentify: (IdentifyTarget) -> Unit,
    onPlayInternal: (PlayEvent.Internal) -> Unit,
    onOpenCastPanel: () -> Unit,
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit = {},
    onPerson: (String) -> Unit = {},
    onCollection: (String) -> Unit = {},
    onTrailer: (key: String, title: String) -> Unit = { _, _ -> }
) {
    val isAdmin = com.mateof.tfmtv.ui.LocalSessionUser.current.isAdmin
    val vm: LibraryItemViewModel = hiltViewModel()
    val castVm: CastViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var episodeMenu by remember { mutableStateOf<LibraryEpisodeDto?>(null) }
    var fileMenu by remember { mutableStateOf<LibraryFileDto?>(null) }
    var seasonMenu by remember { mutableStateOf<LibrarySeasonDto?>(null) }
    var trailerMenu by remember { mutableStateOf<List<VideoDto>?>(null) }
    var listsMenu by remember { mutableStateOf(false) }
    var downloadMenu by remember { mutableStateOf(false) }
    val canDownload = com.mateof.tfmtv.ui.components.rememberCanDownload()
    val offline = com.mateof.tfmtv.ui.components.rememberOfflineDownloads()
    val offlineData by offline.data.collectAsStateWithLifecycle()
    val owner by offline.owner.collectAsStateWithLifecycle()
    val myDownloads = remember(offlineData, owner) { offline.mine(offlineData, owner) }
    val downloadOf: (LibraryFileDto) -> OfflineFile? = { f -> myDownloads.firstOrNull { it.channelId == f.channelId && it.fileId == f.fileId } }
    val context = LocalContext.current
    val openTrailer: (VideoDto) -> Unit = { video ->
        when (Trailers.open(context, video, vm.trailerPlayer)) {
            Trailers.Outcome.OPENED -> Unit
            Trailers.Outcome.INTERNAL -> onTrailer(video.key, state.item?.title.orEmpty())
            Trailers.Outcome.NONE -> vm.say("No hay ninguna aplicación que abra este tráiler.")
        }
    }

    // Reloads on every entry so progress recorded by the player shows up
    LaunchedEffect(itemId) { vm.load(itemId) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is PlayEvent.Internal -> onPlayInternal(event)
                is PlayEvent.Failed -> vm.say(event.message)
                PlayEvent.Handed -> Unit
            }
        }
    }

    val item = state.item
    when {
        state.loading && item == null -> { Loading(); return }
        state.error != null && item == null -> { ErrorState(state.error!!, onRetry = { vm.load(itemId) }); return }
        item == null -> { LaunchedEffect(Unit) { onBack() }; return }
    }

    val urls = rememberMediaUrls()
    val playFocus = remember { FocusRequester() }
    val back = rememberFocusReturn(vm.lastFocus)
    val listState = rememberLazyListState()
    LaunchedEffect(item.id) {
        if (vm.lastFocus != null) return@LaunchedEffect
        playFocus.requestSoon()
        // Focusing scrolls the button into view; put the header back on screen
        delay(60)
        listState.scrollToItem(0)
    }
    val cast: (LibraryFileDto, Long) -> Unit = { file, start ->
        castVm.open(CastTarget(file.file, file.channelId, vm.titleFor(file), start))
    }
    val itemDownloads = myDownloads.filter { it.itemId == item.id }

    Box(Modifier.fillMaxSize()) {
        HeroBackdrop(urls.libraryImage(item.backdropUrl, "w1280"), height = 0.86f, settleMs = 0)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 38.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header and buttons share one item so focusing a button keeps the title in view
            item {
                Column(Modifier.heightIn(min = 250.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Header(item)
                    Spacer(Modifier.height(4.dp))
                    ActionRow(
                        item = item,
                        vm = vm,
                        playFocus = playFocus,
                        onCast = cast,
                        onIdentify = { onIdentify(IdentifyTarget(itemId = item.id, kind = item.kind, query = item.title)) },
                        onLists = { listsMenu = true },
                        hasLists = state.lists.isNotEmpty(),
                        download = if (canDownload || itemDownloads.isNotEmpty()) DownloadPill(item, itemDownloads) else null,
                        onDownload = {
                            val only = item.files.singleOrNull()
                            if (!item.isSeries && itemDownloads.isEmpty() && only != null) vm.download(listOf(DownloadRequest(only)))
                            else downloadMenu = true
                        },
                        onTrailer = {
                            val trailers = Trailers.pick(item.videos)
                            if (trailers.size == 1) openTrailer(trailers.first()) else trailerMenu = trailers
                        }
                    )
                }
            }
            if (item.isSeries) {
                if (item.seasons.size > 1) {
                    item {
                        Row(
                            modifier = Modifier.offset(x = (-6).dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp).focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item.seasons.forEach { season ->
                                TabChip(
                                    label = season.name ?: "Temporada ${season.number}",
                                    selected = state.season == season.number,
                                    onClick = { vm.selectSeason(season.number) }
                                )
                            }
                        }
                    }
                }
                item.seasons.firstOrNull { it.number == state.season }?.let { season ->
                    item(key = "season-${season.number}") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                (if (item.seasons.size == 1) "Episodios" else season.name ?: "Temporada ${season.number}"),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                "${season.episodesWatched} de ${season.episodes.size} vistos",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceMuted
                            )
                            Spacer(Modifier.weight(1f))
                            IconPill(Icons.Outlined.Visibility, "Temporada vista o no vista", { seasonMenu = season })
                        }
                    }
                }
                items(state.episodes, key = { "${it.season}-${it.number}" }) { episode ->
                    val key = "${episode.season}-${episode.number}"
                    EpisodeRow(
                        episode = episode,
                        download = episode.files.firstNotNullOfOrNull(downloadOf),
                        stillUrl = urls.libraryImage(episode.stillUrl, "w300"),
                        isNext = item.nextUp?.let { it.season == episode.season && it.number == episode.number } == true,
                        onClick = {
                            vm.episodeFile(episode)?.let { (file, start) ->
                                vm.lastFocus = key
                                vm.play(file, start)
                            } ?: vm.say("Este episodio no tiene ningún fichero")
                        },
                        onLongClick = {
                            vm.lastFocus = key
                            episodeMenu = episode
                        },
                        modifier = Modifier.returnFocus(back, key)
                    )
                }
                if (item.missingSeasons.isNotEmpty() || item.seasons.firstOrNull { it.number == state.season }?.missingEpisodes?.isNotEmpty() == true) {
                    item(key = "missing-${state.season}") {
                        MissingEpisodes(item.seasons.firstOrNull { it.number == state.season }, item.missingSeasons)
                    }
                }
            } else if (item.files.size > 1) {
                item { Text("Versiones", style = MaterialTheme.typography.titleLarge) }
                items(item.files, key = { "${it.channelId}-${it.fileId}" }) { file ->
                    val key = "${file.channelId}-${file.fileId}"
                    VersionRow(
                        file = file,
                        onClick = {
                            vm.lastFocus = key
                            vm.play(file, file.watch?.takeIf { it.inProgress }?.positionMs ?: 0L)
                        },
                        onLongClick = { fileMenu = file },
                        modifier = Modifier.returnFocus(back, key)
                    )
                }
            }
            item.collection?.let { saga ->
                item(key = "saga") {
                    SagaCard(
                        collection = saga,
                        urls = urls,
                        onClick = {
                            vm.lastFocus = "saga"
                            onCollection(saga.id)
                        },
                        modifier = Modifier.padding(top = 8.dp).returnFocus(back, "saga")
                    )
                }
            }
            if (item.cast.isNotEmpty() || item.crew.isNotEmpty()) {
                item(key = "cast-title") { SectionTitle("Reparto") }
                item(key = "cast") {
                    // Directors and creators go last: the cast is what people look for
                    CreditsRow(item.cast + item.crew.filter { it.role != CreditRole.WRITER }.distinctBy { it.personId }, urls, back) { credit ->
                        vm.lastFocus = "person/${credit.personId}"
                        onPerson(credit.personId)
                    }
                }
            }
            if (item.recommendations.isNotEmpty()) {
                item(key = "recs-title") { SectionTitle(if (item.isSeries) "Más series como esta" else "Más películas como esta", "en tu servidor") }
                item(key = "recs") {
                    ItemsRow(item.recommendations, urls, back, "rec") { rec ->
                        vm.lastFocus = "rec/${rec.id}"
                        onOpenItem(rec.id)
                    }
                }
            }
        }
        MessageBar(state.message, vm::messageShown)
    }

    episodeMenu?.let { episode ->
        val (file, start) = vm.episodeFile(episode) ?: (null to 0L)
        ActionMenu(
            title = "T${episode.season} E${episode.number}" + (episode.title?.let { " · $it" } ?: ""),
            subtitle = file?.fileName,
            onDismiss = { episodeMenu = null },
            actions = buildList {
                if (file != null) {
                    if (start > 0) add(MenuAction("Continuar (${Format.duration(start)})", Icons.Filled.PlayArrow) { vm.play(file, start) })
                    add(MenuAction(if (start > 0) "Ver desde el principio" else "Reproducir", if (start > 0) Icons.Outlined.Replay else Icons.Filled.PlayArrow) { vm.play(file, 0L) })
                    add(watchedAction(episode.completed) { vm.setWatched(file, it) })
                    val downloaded = episode.files.firstNotNullOfOrNull(downloadOf)
                    when {
                        downloaded != null -> add(MenuAction("Borrar la descarga", Icons.Outlined.Delete) { vm.deleteDownload(downloaded.key) })
                        canDownload -> vm.episodeRequest(episode)?.let { r ->
                            add(MenuAction("Descargar (${Format.bytes(r.file.size)})", Icons.Outlined.Download) { vm.download(listOf(r)) })
                        }
                    }
                    add(MenuAction("Enviar a la tele", Icons.Outlined.Cast) { cast(file, start) })
                    // Several copies of the same episode: the first is the one played by default.
                    episode.files.drop(1).forEach { other ->
                        add(MenuAction("Otra copia: ${other.fileName}", Icons.Outlined.Movie) { vm.play(other, other.watch?.takeIf { it.inProgress }?.positionMs ?: 0L) })
                    }
                    if (isAdmin) add(MenuAction("Corregir identificación", Icons.Outlined.Edit) {
                        onIdentify(file.identifyTarget().copy(kind = item.kind, query = item.title, season = episode.season, episode = episode.number))
                    })
                }
            }
        )
    }
    fileMenu?.let { file ->
        LibraryMenu(
            target = LibraryMenuTarget.File(file),
            onDismiss = { fileMenu = null },
            onPlay = { f, start -> vm.play(f, start) },
            onCast = { f -> cast(f, f.watch?.takeIf { it.inProgress }?.positionMs ?: 0L) },
            onFileWatched = vm::setWatched,
            onIdentify = onIdentify
        )
    }
    seasonMenu?.let { season ->
        ActionMenu(
            title = season.name ?: "Temporada ${season.number}",
            subtitle = "${season.episodesWatched} de ${season.episodes.size} vistos",
            onDismiss = { seasonMenu = null },
            actions = listOf(
                MenuAction("Marcar la temporada como vista", Icons.Outlined.Visibility) { vm.setSeasonWatched(season.number, true) },
                MenuAction("Marcar la temporada como no vista", Icons.Outlined.VisibilityOff) { vm.setSeasonWatched(season.number, false) }
            )
        )
    }
    if (listsMenu) state.item?.let { item ->
        ActionMenu(
            title = "Añadir a una lista",
            subtitle = item.title,
            onDismiss = { listsMenu = false },
            actions = state.lists.map { list ->
                val inside = item.inLists.orEmpty().contains(list.id)
                MenuAction(if (inside) "Quitar de ${list.title}" else list.title, if (inside) Icons.Outlined.CheckCircle else Icons.Outlined.PlaylistAdd) { vm.toggleList(list) }
            }
        )
    }

    if (downloadMenu) {
        ActionMenu(
            title = "Descargar para ver sin conexión",
            subtitle = item.title,
            onDismiss = { downloadMenu = false },
            actions = buildList {
                if (canDownload) {
                    if (item.isSeries) {
                        fun describe(requests: List<DownloadRequest>) =
                            "${if (requests.size == 1) "1 episodio" else "${requests.size} episodios"} · ${Format.bytes(requests.sumOf { it.file.size })}"
                        state.season?.let { n ->
                            val season = vm.seasonRequests(n)
                            if (season.isNotEmpty()) add(MenuAction("Temporada $n (${describe(season)})", Icons.Outlined.Download) { vm.download(season) })
                        }
                        val next = vm.nextRequests(3)
                        if (next.isNotEmpty()) add(MenuAction("Los siguientes sin ver (${describe(next)})", Icons.Outlined.Download) { vm.download(next) })
                        val all = vm.seriesRequests()
                        if (all.isNotEmpty() && item.seasons.count { it.number > 0 } > 1) {
                            add(MenuAction("Toda la serie (${describe(all)})", Icons.Outlined.Download) { vm.download(all) })
                        }
                    } else if (itemDownloads.isEmpty()) {
                        item.files.forEach { f ->
                            add(MenuAction("${f.fileName} (${f.sizeText ?: Format.bytes(f.size)})", Icons.Outlined.Download) { vm.download(listOf(DownloadRequest(f))) })
                        }
                    }
                }
                if (!item.isSeries) itemDownloads.firstOrNull()?.let { d ->
                    when (d.state) {
                        DownloadState.QUEUED, DownloadState.DOWNLOADING -> add(MenuAction("Pausar la descarga", Icons.Outlined.Pause) { vm.pauseDownload(d.key) })
                        DownloadState.PAUSED, DownloadState.FAILED, DownloadState.MISSING -> add(MenuAction("Reanudar la descarga", Icons.Outlined.Download) { vm.resumeDownload(d.key) })
                    }
                }
                if (itemDownloads.isNotEmpty()) {
                    add(MenuAction(
                        if (item.isSeries) "Borrar sus descargas (${itemDownloads.size})" else "Borrar la descarga",
                        Icons.Outlined.Delete
                    ) { vm.deleteDownloads() })
                }
            }
        )
    }

    trailerMenu?.let { trailers ->
        ActionMenu(
            title = "Tráileres",
            subtitle = item.title,
            onDismiss = { trailerMenu = null },
            actions = trailers.mapIndexed { index, video ->
                MenuAction(Trailers.label(video, index), Icons.Outlined.Theaters) { openTrailer(video) }
            }
        )
    }
    CastSheet(castVm, onOpenPanel = onOpenCastPanel)
}

private fun watchedAction(watched: Boolean, set: (Boolean) -> Unit) = MenuAction(
    if (watched) "Marcar como no visto" else "Marcar como visto",
    if (watched) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility
) { set(!watched) }

@Composable
private fun Header(item: LibraryItemDetailDto) {
    Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            if (item.isSeries) "SERIE" else "PELÍCULA",
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent
        )
        Text(item.title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!item.originalTitle.isNullOrBlank() && !item.originalTitle.equals(item.title, ignoreCase = true)) {
            Text(item.originalTitle, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item.rating?.takeIf { it > 0 }?.let { rating ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = Star, modifier = Modifier.size(16.dp))
                    Text("%.1f".format(rating), style = MaterialTheme.typography.titleSmall)
                }
            }
            val meta = listOfNotNull(
                item.year?.toString(),
                item.runtime?.takeIf { it > 0 }?.let { Format.minutes(it) },
                if (item.isSeries && item.seasonCount > 0) (if (item.seasonCount == 1) "1 temporada" else "${item.seasonCount} temporadas") else null,
                if (item.isSeries && item.watch.episodesTotal > 0) "${item.watch.episodesWatched} de ${item.watch.episodesTotal} vistos" else null
            ).joinToString("  ·  ")
            Text(meta, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceMuted)
            item.certification?.takeIf { it.isNotBlank() }?.let { Badge(it) }
            if (item.watch.completed) Badge("Vista", strong = true)
        }
        if (item.genres.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item.genres.take(4).forEach { genre ->
                    Text(
                        genre,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.1f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        item.tagline?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.titleSmall, color = palette.accentEnd, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        item.overview?.takeIf { it.isNotBlank() }?.let { Overview(it) }
        crewText(item.crew)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (item.isSeries && item.missingEpisodeCount > 0) {
            Text(
                if (item.missingEpisodeCount == 1) "Falta 1 episodio ya emitido" else "Faltan ${item.missingEpisodeCount} episodios ya emitidos",
                style = MaterialTheme.typography.bodySmall,
                color = palette.accent
            )
        }
        item.resume?.watch?.takeIf { it.inProgress }?.let { watch ->
            Row(
                Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProgressBar(watch.progress.toFloat(), Modifier.width(200.dp))
                Format.remaining(watch.positionMs, watch.durationMs)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted)
                }
            }
        }
    }
}

/** The synopsis is focusable so a long one can be expanded with the D-pad. */
@Composable
internal fun Overview(text: String) {
    var expanded by remember { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    val body: @Composable () -> Unit = {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = Modifier.animateContentSize()
        )
    }
    // One that fits is not worth a stop of the D-pad.
    if (!overflows && !expanded) {
        Box(Modifier.padding(vertical = 2.dp)) { body() }
        return
    }
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.tapClick { expanded = !expanded },
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = Color.White.copy(alpha = 0.12f),
            focusedContentColor = Color.White
        )
    ) {
        Box(Modifier.padding(vertical = 2.dp)) { body() }
    }
}

@Composable
private fun ActionRow(
    item: LibraryItemDetailDto,
    vm: LibraryItemViewModel,
    playFocus: FocusRequester,
    onCast: (LibraryFileDto, Long) -> Unit,
    onIdentify: () -> Unit,
    onLists: () -> Unit,
    hasLists: Boolean,
    download: DownloadPill?,
    onDownload: () -> Unit,
    onTrailer: () -> Unit
) {
    val primary = vm.primaryFile()
    val resume = item.resume
    Row(
        modifier = Modifier.offset(x = (-6).dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp).focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val resuming = resume != null && (resume.watch?.positionMs ?: 0L) > 0
        val playLabel = when {
            resuming && item.isSeries && resume?.episode != null -> "Continuar T${resume.season ?: 1} E${resume.episode}"
            resuming -> "Continuar (${Format.duration(resume!!.watch!!.positionMs)})"
            item.isSeries && item.nextUp != null -> "Reproducir T${item.nextUp.season} E${item.nextUp.number}"
            else -> "Reproducir"
        }
        PillButton(
            label = playLabel,
            icon = Icons.Filled.PlayArrow,
            enabled = primary != null,
            primary = true,
            onClick = {
                vm.lastFocus = null
                primary?.let { (file, start) -> vm.play(file, start) }
            },
            modifier = Modifier.focusRequester(playFocus)
        )
        if (resuming) {
            IconPill(Icons.Outlined.Replay, "Desde el principio", {
                vm.lastFocus = null
                primary?.let { (file, _) -> vm.play(file, 0L) }
            })
        }
        if (Trailers.pick(item.videos).isNotEmpty()) {
            PillButton(label = "Tráiler", icon = Icons.Outlined.Theaters, onClick = onTrailer)
        }
        val watched = item.watch.completed
        IconPill(
            icon = if (watched) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            label = if (watched) "Marcar como no vista" else "Marcar como vista",
            onClick = vm::toggleWatched
        )
        // Lists of the user (servers with `library.lists` say where the title is)
        if (item.inLists != null) {
            IconPill(
                if (item.inWatchlist) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                if (item.inWatchlist) "En Mi lista" else "Mi lista",
                vm::toggleWatchlist,
                selected = item.inWatchlist
            )
            if (hasLists) IconPill(Icons.Outlined.PlaylistAdd, "Añadir a una lista", onLists)
        }
        download?.let { d -> IconPill(d.icon, d.label, onDownload, selected = d.done) }
        IconPill(Icons.Outlined.Cast, "Enviar a la tele", { primary?.let { (file, start) -> onCast(file, start) } }, enabled = primary != null)
        if (com.mateof.tfmtv.ui.LocalSessionUser.current.isAdmin) {
            IconPill(Icons.Outlined.Edit, "Corregir identificación", onIdentify)
            IconPill(Icons.Outlined.Sync, "Actualizar datos", vm::refreshMetadata)
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: LibraryEpisodeDto,
    download: OfflineFile?,
    stillUrl: String?,
    isNext: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = episode.watch?.takeIf { it.inProgress }?.progress?.toFloat()
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().tapClick(onClick, onLongClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f),
        border = listRowBorder(16.dp),
        colors = listRowColors(isNext)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(9.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(150.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                Art(stillUrl, "${episode.season}x${episode.number} ${episode.title}", Icons.Outlined.Tv, iconSize = 26.dp)
                episode.runtime?.takeIf { it > 0 }?.let {
                    Badge("$it min", Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = if (progress != null) 14.dp else 6.dp))
                }
                if (progress != null) {
                    ProgressBar(progress, Modifier.align(Alignment.BottomCenter).padding(6.dp), height = 3.dp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${episode.number}. ${episode.title?.takeIf { it.isNotBlank() } ?: "Episodio ${episode.number}"}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isNext) Badge("Siguiente")
                }
                val meta = listOfNotNull(
                    episode.airDate?.let { Format.day(it) }?.takeIf { it.isNotBlank() },
                    episode.watch?.takeIf { it.inProgress }?.let { Format.remaining(it.positionMs, it.durationMs) },
                    episode.files.size.takeIf { it > 1 }?.let { "$it copias" },
                    download?.let { d ->
                        when (d.state) {
                            DownloadState.DONE -> "Descargado"
                            DownloadState.DOWNLOADING -> "Descargando ${(d.progress * 100).toInt()} %"
                            DownloadState.QUEUED -> "En cola para descargar"
                            DownloadState.PAUSED -> "Descarga pausada"
                            else -> "Descarga con error"
                        }
                    },
                    if (episode.files.isEmpty()) "Sin fichero" else null
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.7f), maxLines = 1)
                }
                episode.overview?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (episode.completed) {
                Icon(Icons.Filled.Check, contentDescription = "Visto", modifier = Modifier.padding(end = 8.dp).size(20.dp))
            }
        }
    }
}

@Composable
private fun VersionRow(file: LibraryFileDto, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().tapClick(onClick, onLongClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f),
        border = listRowBorder(),
        colors = listRowColors()
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    file.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(file.sizeText ?: Format.bytes(file.size), style = MaterialTheme.typography.bodySmall)
                if (file.watch?.completed == true) Icon(Icons.Filled.Check, contentDescription = "Vista", modifier = Modifier.size(18.dp))
            }
            file.watch?.takeIf { it.inProgress }?.let {
                Spacer(Modifier.height(7.dp))
                ProgressBar(it.progress.toFloat())
            }
        }
    }
}

private val SIDE = 56.dp

/** What the download button of a title says. */
private data class DownloadPill(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val done: Boolean)

private fun DownloadPill(item: LibraryItemDetailDto, downloads: List<OfflineFile>): DownloadPill {
    val done = downloads.isNotEmpty() && downloads.all { it.isDone }
    val going = downloads.firstOrNull { it.state == DownloadState.DOWNLOADING }
    val label = when {
        downloads.isEmpty() -> "Descargar"
        going != null && !item.isSeries -> "Descargando ${(going.progress * 100).toInt()} %"
        item.isSeries && done -> "${downloads.size} descargados"
        item.isSeries -> "Descargando ${downloads.count { it.isDone }} de ${downloads.size}"
        done -> "Descargada"
        downloads.first().state == DownloadState.QUEUED -> "En cola para descargar"
        downloads.first().state == DownloadState.PAUSED -> "Descarga pausada"
        else -> "Descarga con error"
    }
    return DownloadPill(label, if (done) Icons.Outlined.DownloadDone else Icons.Outlined.Download, done)
}

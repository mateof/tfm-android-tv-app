package com.mateof.tfmtv.ui.screens.library

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.Format
import com.mateof.tfmtv.data.model.CollectionRefDto
import com.mateof.tfmtv.data.model.CreditDto
import com.mateof.tfmtv.data.model.CreditRole
import com.mateof.tfmtv.data.model.LibraryItemDto
import com.mateof.tfmtv.data.model.LibraryKind
import com.mateof.tfmtv.data.model.LibrarySeasonDto
import com.mateof.tfmtv.data.model.MissingSeasonDto
import com.mateof.tfmtv.data.repo.MediaUrls
import com.mateof.tfmtv.ui.components.Art
import com.mateof.tfmtv.ui.components.CardCaption
import com.mateof.tfmtv.ui.components.FocusCard
import com.mateof.tfmtv.ui.components.FocusReturn
import com.mateof.tfmtv.ui.components.PosterTile
import com.mateof.tfmtv.ui.components.listRowBorder
import com.mateof.tfmtv.ui.components.listRowColors
import com.mateof.tfmtv.ui.components.returnFocus
import com.mateof.tfmtv.ui.components.tapClick
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.palette

/** "Dirección: X, Y · Guion: Z" (movies) or "Creada por: X" (series). */
fun crewText(crew: List<CreditDto>): String? {
    val groups = listOf(CreditRole.DIRECTOR to "Dirección", CreditRole.CREATOR to "Creada por", CreditRole.WRITER to "Guion")
        .mapNotNull { (role, label) ->
            crew.filter { it.role == role }.map { it.name }.distinct().takeIf { it.isNotEmpty() }
                ?.let { "$label: ${it.joinToString(", ")}" }
        }
    return groups.takeIf { it.isNotEmpty() }?.joinToString("   ·   ")
}

/** What a person did in a title: the character, or the job. */
fun creditCaption(credit: CreditDto): String = when (credit.role) {
    CreditRole.ACTOR -> listOfNotNull(credit.character, credit.episodeCount?.let { "$it episodios" }).joinToString(" · ")
    CreditRole.DIRECTOR -> "Dirección"
    CreditRole.CREATOR -> "Creación"
    CreditRole.WRITER -> "Guion"
    else -> credit.role
}

/** The title of a row inside the detail list. */
@Composable
fun SectionTitle(text: String, detail: String? = null) {
    Row(
        Modifier.padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge)
        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted) }
    }
}

/** The cast (and crew) of a title as photo cards; each opens the person. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CreditsRow(
    credits: List<CreditDto>,
    urls: MediaUrls,
    back: FocusReturn,
    onPerson: (CreditDto) -> Unit
) {
    LazyRow(
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(credits, key = { "${it.personId}-${it.role}" }) { credit ->
            PersonTile(
                name = credit.name,
                caption = creditCaption(credit),
                imageUrl = urls.libraryImage(credit.profileUrl, "w185"),
                onClick = { onPerson(credit) },
                modifier = Modifier.width(112.dp).returnFocus(back, "person/${credit.personId}")
            )
        }
    }
}

@Composable
fun PersonTile(name: String, caption: String?, imageUrl: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).onFocusChanged { focused = it.isFocused }
        ) {
            Art(imageUrl, name, Icons.Outlined.Person)
        }
        CardCaption(name, caption, focused)
    }
}

/** A row of library titles (recommendations, the titles of a person). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ItemsRow(
    items: List<LibraryItemDto>,
    urls: MediaUrls,
    back: FocusReturn,
    focusPrefix: String,
    onOpen: (LibraryItemDto) -> Unit
) {
    LazyRow(
        modifier = Modifier.focusRestorer(),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(items, key = { it.id }) { item ->
            val series = item.kind == LibraryKind.SERIES
            PosterTile(
                title = item.title,
                subtitle = item.year?.toString(),
                imageUrl = urls.libraryImage(item.posterUrl, "w342"),
                progress = if (item.watch.inProgress) item.watch.progress.toFloat() else null,
                completed = item.watch.completed,
                rating = item.rating,
                placeholder = if (series) Icons.Outlined.Tv else Icons.Outlined.Movie,
                onClick = { onOpen(item) },
                modifier = Modifier.width(120.dp).returnFocus(back, "$focusPrefix/${item.id}")
            )
        }
    }
}

/** The saga of a movie: how many of its movies the library has; it opens the saga. */
@Composable
fun SagaCard(collection: CollectionRefDto, urls: MediaUrls, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.widthIn(max = 520.dp).tapClick(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = listRowBorder(16.dp),
        colors = listRowColors()
    ) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.width(60.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) {
                Art(urls.libraryImage(collection.posterUrl, "w185"), collection.name, Icons.Outlined.Collections, iconSize = 22.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("PARTE DE UNA SAGA", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                Text(collection.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (collection.owned == 1) "Tienes 1 de sus películas" else "Tienes ${collection.owned} de sus películas",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * The aired episodes of the season without a file, and the aired seasons of
 * the series with none. Focusable, so the D-pad reaches it at the end of the
 * list; OK opens the list of what is missing.
 */
@Composable
fun MissingEpisodes(season: LibrarySeasonDto?, missingSeasons: List<MissingSeasonDto>, modifier: Modifier = Modifier) {
    val episodes = season?.missingEpisodes.orEmpty()
    if (episodes.isEmpty() && missingSeasons.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val summary = buildList {
        if (episodes.isNotEmpty()) {
            val aired = season?.airedEpisodeCount ?: 0
            add(
                (if (episodes.size == 1) "Falta 1 episodio de esta temporada" else "Faltan ${episodes.size} episodios de esta temporada") +
                    if (aired > 0) " (tienes ${aired - episodes.size} de $aired emitidos)" else ""
            )
        }
        if (missingSeasons.isNotEmpty()) {
            add(if (missingSeasons.size == 1) "1 temporada sin ningún episodio" else "${missingSeasons.size} temporadas sin ningún episodio")
        }
    }.joinToString(" · ")
    Surface(
        onClick = { open = !open },
        modifier = modifier.fillMaxWidth().tapClick { open = !open },
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        border = listRowBorder(),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.04f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = Color.White.copy(alpha = 0.12f),
            focusedContentColor = Color.White
        )
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.ReportProblem, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Text(summary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(if (open) "Ocultar" else "Ver cuáles", style = MaterialTheme.typography.labelMedium, color = OnSurfaceMuted)
            }
            if (open) {
                episodes.forEach { e ->
                    Text(
                        listOfNotNull(
                            "T${e.season} E${e.number}",
                            e.title?.takeIf { it.isNotBlank() },
                            e.airDate?.let { Format.day(it) }?.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                missingSeasons.forEach { s ->
                    Text(
                        listOfNotNull(
                            s.name ?: "Temporada ${s.number}",
                            s.episodeCount?.let { "$it episodios" },
                            "no tienes ninguno"
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

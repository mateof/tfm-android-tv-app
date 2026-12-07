package com.mateof.tfmtv.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.mateof.tfmtv.core.userMessage
import com.mateof.tfmtv.data.model.CollectionDto
import com.mateof.tfmtv.data.model.CreditRole
import com.mateof.tfmtv.data.model.LibraryKind
import com.mateof.tfmtv.data.model.PersonCreditDto
import com.mateof.tfmtv.data.model.PersonDto
import com.mateof.tfmtv.data.repo.LibraryRepository
import com.mateof.tfmtv.ui.components.Art
import com.mateof.tfmtv.ui.components.EmptyState
import com.mateof.tfmtv.ui.components.ErrorState
import com.mateof.tfmtv.ui.components.HeroBackdrop
import com.mateof.tfmtv.ui.components.Loading
import com.mateof.tfmtv.ui.components.MessageBar
import com.mateof.tfmtv.ui.components.PosterTile
import com.mateof.tfmtv.ui.components.rememberFocusReturn
import com.mateof.tfmtv.ui.components.rememberMediaUrls
import com.mateof.tfmtv.ui.components.requestSoon
import com.mateof.tfmtv.ui.components.returnFocus
import com.mateof.tfmtv.ui.theme.OnSurfaceMuted
import com.mateof.tfmtv.ui.theme.palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class LoadState<T>(val loading: Boolean = true, val error: String? = null, val data: T? = null, val message: String? = null)

/** A person of the cast or the crew and the titles of the library they are in. */
@HiltViewModel
class LibraryPersonViewModel @Inject constructor(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoadState<PersonDto>())
    val state: StateFlow<LoadState<PersonDto>> = _state.asStateFlow()

    /** The title the screen was left through. */
    var lastFocus: String? = null

    fun load(id: String) {
        _state.update { it.copy(loading = it.data == null, error = null) }
        viewModelScope.launch {
            runCatching { repo.person(id) }
                .onSuccess { p -> _state.update { it.copy(loading = false, data = p) } }
                .onFailure { e -> _state.update { if (it.data == null) it.copy(loading = false, error = e.userMessage()) else it.copy(loading = false) } }
        }
    }
}

/** A saga: every movie of it, owned or not. */
@HiltViewModel
class LibraryCollectionViewModel @Inject constructor(private val repo: LibraryRepository) : ViewModel() {
    private val _state = MutableStateFlow(LoadState<CollectionDto>())
    val state: StateFlow<LoadState<CollectionDto>> = _state.asStateFlow()

    var lastFocus: String? = null

    fun load(id: String) {
        _state.update { it.copy(loading = it.data == null, error = null) }
        viewModelScope.launch {
            runCatching { repo.collection(id) }
                .onSuccess { c -> _state.update { it.copy(loading = false, data = c) } }
                .onFailure { e -> _state.update { if (it.data == null) it.copy(loading = false, error = e.userMessage()) else it.copy(loading = false) } }
        }
    }

    fun say(text: String) = _state.update { it.copy(message = text) }
    fun messageShown() = _state.update { it.copy(message = null) }
}

private val SIDE = 56.dp
private val birthFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale("es"))

/** A date of TMDB ("1964-09-02T00:00:00Z") as a day, without moving it to another time zone. */
private fun dayOf(iso: String?): LocalDate? = iso?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

/** Age in years at [deathday], or today. */
fun ageOf(birthday: String?, deathday: String?, today: LocalDate = LocalDate.now()): Int? {
    val born = dayOf(birthday) ?: return null
    return Period.between(born, dayOf(deathday) ?: today).years
}

/** "Interpretación", "Dirección"... for TMDB's department of a person. */
private fun departmentLabel(department: String?): String? = when (department) {
    "Acting" -> "Interpretación"
    "Directing" -> "Dirección"
    "Writing" -> "Guion"
    "Production" -> "Producción"
    else -> department
}

/** What the person did in a title: the character, or the jobs. */
fun personCaption(credit: PersonCreditDto): String = listOfNotNull(
    credit.character?.takeIf { it.isNotBlank() },
    credit.roles.filter { it != CreditRole.ACTOR }.joinToString(", ") {
        when (it) {
            CreditRole.DIRECTOR -> "Dirección"
            CreditRole.WRITER -> "Guion"
            CreditRole.CREATOR -> "Creación"
            else -> it
        }
    }.takeIf { it.isNotBlank() },
    credit.item.year?.toString()
).joinToString(" · ")

@Composable
fun LibraryPersonScreen(personId: String, onOpenItem: (String) -> Unit) {
    val vm: LibraryPersonViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(personId) { vm.load(personId) }

    val person = state.data
    when {
        state.loading && person == null -> { Loading(); return }
        state.error != null && person == null -> { ErrorState(state.error!!, onRetry = { vm.load(personId) }); return }
        person == null -> return
    }

    val urls = rememberMediaUrls()
    val back = rememberFocusReturn(vm.lastFocus)
    val first = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    LaunchedEffect(person.id) { if (vm.lastFocus == null && person.credits.isNotEmpty()) focusKeepingHeader(first, grid) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(124.dp),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 38.dp, bottom = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Box(Modifier.width(150.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp))) {
                    Art(urls.libraryImage(person.profileUrl, "w342"), person.name, Icons.Outlined.Person)
                }
                Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(departmentLabel(person.knownForDepartment)?.uppercase() ?: "PERSONA", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    Text(person.name, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val age = ageOf(person.birthday, person.deathday)
                    dayOf(person.birthday)?.let { born ->
                        Text(
                            "Nació el ${born.format(birthFormatter)}" +
                                (if (person.deathday == null && age != null) " ($age años)" else "") +
                                (person.placeOfBirth?.let { " en $it" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnSurfaceMuted
                        )
                    }
                    dayOf(person.deathday)?.let { died ->
                        Text("Murió el ${died.format(birthFormatter)}" + (age?.let { " ($it años)" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = OnSurfaceMuted)
                    }
                    person.biography?.takeIf { it.isNotBlank() }?.let { Overview(it) }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionTitle("En tu biblioteca", if (person.credits.size == 1) "1 título" else "${person.credits.size} títulos")
        }
        if (person.credits.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState("No hay nada suyo en tu biblioteca.", Modifier.padding(top = 20.dp))
            }
        }
        items(person.credits, key = { it.item.id }) { credit ->
            val item = credit.item
            val index = person.credits.indexOf(credit)
            PosterTile(
                title = item.title,
                subtitle = personCaption(credit),
                imageUrl = urls.libraryImage(item.posterUrl, "w342"),
                progress = if (item.watch.inProgress) item.watch.progress.toFloat() else null,
                completed = item.watch.completed,
                rating = item.rating,
                placeholder = if (item.kind == LibraryKind.SERIES) Icons.Outlined.Tv else Icons.Outlined.Movie,
                onClick = {
                    vm.lastFocus = item.id
                    onOpenItem(item.id)
                },
                modifier = Modifier
                    .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                    .returnFocus(back, item.id)
            )
        }
    }
}

@Composable
fun LibraryCollectionScreen(collectionId: String, onOpenItem: (String) -> Unit) {
    val vm: LibraryCollectionViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(collectionId) { vm.load(collectionId) }

    val saga = state.data
    when {
        state.loading && saga == null -> { Loading(); return }
        state.error != null && saga == null -> { ErrorState(state.error!!, onRetry = { vm.load(collectionId) }); return }
        saga == null -> return
    }

    val urls = rememberMediaUrls()
    val back = rememberFocusReturn(vm.lastFocus)
    val first = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    LaunchedEffect(saga.id) { if (vm.lastFocus == null && saga.parts.isNotEmpty()) focusKeepingHeader(first, grid) }

    Box(Modifier.fillMaxSize()) {
        HeroBackdrop(urls.libraryImage(saga.backdropUrl, "w1280"), height = 0.7f, settleMs = 0)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(124.dp),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 38.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.widthIn(max = 640.dp).padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SAGA", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                    Text(saga.name, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Tienes ${saga.owned} de ${saga.total} películas", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceMuted)
                    saga.overview?.takeIf { it.isNotBlank() }?.let { Overview(it) }
                }
            }
            items(saga.parts, key = { it.providerId }) { part ->
                val owned = part.item
                val index = saga.parts.indexOf(part)
                var focused by remember { mutableStateOf(false) }
                val release = dayOf(part.releaseDate)
                val upcoming = if (release != null) release.isAfter(LocalDate.now()) else part.year == null
                PosterTile(
                    title = part.title,
                    subtitle = when {
                        owned != null -> part.year?.toString()
                        upcoming -> "Aún sin estrenar"
                        else -> listOfNotNull(part.year?.toString(), "No la tienes").joinToString(" · ")
                    },
                    imageUrl = urls.libraryImage(owned?.posterUrl ?: part.posterUrl, "w342"),
                    progress = owned?.watch?.takeIf { it.inProgress }?.progress?.toFloat(),
                    completed = owned?.watch?.completed == true,
                    rating = owned?.rating,
                    placeholder = if (owned == null) Icons.Outlined.Collections else Icons.Outlined.Movie,
                    onClick = {
                        if (owned != null) {
                            vm.lastFocus = part.providerId
                            onOpenItem(owned.id)
                        } else vm.say("«${part.title}» no está en tu biblioteca")
                    },
                    modifier = Modifier
                        .onFocusChanged { focused = it.hasFocus }
                        // Not owned: dimmed, but lit while it has the focus so the ring shows
                        .then(if (owned == null && !focused) Modifier.dimmed() else Modifier)
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                        .returnFocus(back, part.providerId)
                )
            }
        }
        MessageBar(state.message, vm::messageShown)
    }
}

/** Focuses the first card; focusing scrolls it into view, so the header is put back on screen. */
private suspend fun focusKeepingHeader(first: FocusRequester, grid: LazyGridState) {
    first.requestSoon()
    delay(60)
    grid.scrollToItem(0)
}

/** A movie of the saga that is not in the library. */
private fun Modifier.dimmed(): Modifier = this.alpha(0.45f)

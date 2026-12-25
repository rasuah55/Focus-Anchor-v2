package dev.oneapp.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.daysIn
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.keysSet
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.useOf
import dev.oneapp.core.dayOf
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.query.NoteRow
import dev.oneapp.data.query.NoteShow
import dev.oneapp.data.query.PlaceChoice
import dev.oneapp.data.query.list
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import dev.oneapp.core.text.Urls
import dev.oneapp.data.query.PageTitle
import dev.oneapp.data.query.named
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The chips over the list, in their order. Under Ideas for posts the list is the notes I kept from ideas. */
enum class NotesChip(val label: String, val show: NoteShow) {
    ALL("All", NoteShow.ALL), UNSURE("Not sure where", NoteShow.UNSURE), IDEAS("Ideas for posts", NoteShow.KEPT),
    PHOTOS("With photos", NoteShow.PHOTOS), SENSITIVE("Sensitive", NoteShow.SENSITIVE),
}

/** Everything the screen shows, ready to draw: words are made here, not in the composable. */
data class NotesState(
    val loading: Boolean = true, val months: List<NoteMonth> = emptyList(), val chip: NotesChip = NotesChip.ALL, val more: Boolean = false,
    val filter: Filter = Filter(), val places: FilterPlaces = FilterPlaces(), val use: Map<FilterKey, Int> = emptyMap(),
    val today: LocalDate = LocalDate.of(1970, 1, 1),
)
data class NoteMonth(val name: String, val notes: List<NoteItem>)
/** photo = the file of the first picture, if it has one. */
data class NoteItem(val id: String, val line: String, val muted: String, val unsure: Boolean, val photo: File? = null)

sealed interface NotesEvent {
    data class Show(val chip: NotesChip) : NotesEvent
    data class SetFilter(val filter: Filter) : NotesEvent
    /** A tap on a row: the screen's host goes to the note. */
    data class Open(val id: String) : NotesEvent
    /** Bring in my Keep notes: the host goes to Bring things in. */
    data object Import : NotesEvent
    data object ReachedEnd : NotesEvent
}

/** The example for every screen's model: one StateFlow out, one on(event) in. It never writes a note. */
class NotesModel(private val graph: AppGraph, start: NotesChip = NotesChip.ALL) : ViewModel() {
    private data class Pick(val chip: NotesChip, val filter: Filter = Filter(), val pages: Int = 1)
    private class Listed(val pick: Pick, val rows: List<NoteRow>, val pages: Map<String, List<PageTitle>>)

    private val pick = MutableStateFlow(Pick(start))

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val rows = pick.flatMapLatest { p ->
        graph.db.noteQueries().list(p.chip.show, p.filter, graph.clock.today(), graph.clock.zone(), p.pages * PAGE)
            .combine(graph.db.noteQueries().pageTitles()) { rows, titles -> Listed(p, rows, titles.groupBy { it.noteId }) }
    }

    val state: StateFlow<NotesState> = combine(rows, graph.db.noteQueries().places(), graph.status.all()) { listed, places, statuses ->
        val p = listed.pick
        NotesState(
            loading = false, months = groups(p.chip, listed.rows, listed.pages), chip = p.chip, more = listed.rows.size == p.pages * PAGE, filter = p.filter,
            places = filterPlaces(places), use = useOf(statuses, graph.clock.today()), today = graph.clock.today(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesState(chip = start))

    fun on(event: NotesEvent) {
        when (event) {
            // The kept notes have no filter row of their own, so nothing narrows them unseen.
            is NotesEvent.Show -> pick.value = Pick(event.chip, if (event.chip == NotesChip.IDEAS) Filter() else pick.value.filter)
            is NotesEvent.SetFilter -> setFilter(event.filter)
            NotesEvent.ReachedEnd -> if (state.value.more) pick.value = pick.value.let { it.copy(pages = state.value.months.sumOf { m -> m.notes.size } / PAGE + 1) }
            is NotesEvent.Open, NotesEvent.Import -> Unit
        }
    }

    /** Each key that becomes set is used once today, so that the chips in view follow what I use ("filter:<key>"). */
    private fun setFilter(new: Filter) {
        val started = keysSet(new) - keysSet(pick.value.filter)
        pick.value = pick.value.copy(filter = new, pages = 1)
        viewModelScope.launch {
            val today = graph.clock.today()
            started.forEach { key ->
                val id = "filter:${key.name.lowercase()}"
                graph.status.ok(id, (daysIn(graph.status.get(id), today) + today).joinToString(","))
            }
        }
    }

    private fun filterPlaces(all: List<PlaceChoice>): FilterPlaces {
        fun of(kind: Kind) = all.filter { it.kind == kind }.map { FilterPlace(it.id, it.title) }
        return FilterPlaces(topics = of(Kind.TOPIC), projects = of(Kind.PROJECT))
    }

    /** By month, "January", with the year only when it isn't this one; the kept notes stand under one heading. */
    private fun groups(chip: NotesChip, rows: List<NoteRow>, pages: Map<String, List<PageTitle>>): List<NoteMonth> {
        if (chip == NotesChip.IDEAS) return if (rows.isEmpty()) emptyList() else listOf(NoteMonth("Kept", rows.map { item(it, pages) }))
        return rows.groupBy {
            val day = graph.clock.dayOf(it.createdAt)
            day.format(if (day.year == graph.clock.today().year) MONTH else MONTH_YEAR)
        }.map { (name, notes) -> NoteMonth(name, notes.map { item(it, pages) }) }
    }

    private fun item(n: NoteRow, pages: Map<String, List<PageTitle>>): NoteItem {
        // A note that is only an address goes by its page's title, with the site beside where it is filed.
        val page = if (n.title == null) pages[n.id]?.named(n.text) else null
        val line = n.title ?: page?.title ?: n.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ') ?: "A photo"
        val muted = listOfNotNull(page?.let { Urls.site(it.url) }, n.places ?: "Not filed", ageWords(n.createdAt, graph.clock.now(), graph.clock.zone()))
        return NoteItem(n.id, line.take(140), muted.joinToString(" · "), unsure = n.filing == Filing.UNSURE, photo = n.photo?.let { File(graph.context.filesDir, "photos/$it") })
    }

    private companion object { const val PAGE = 50; val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH); val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH) }
}

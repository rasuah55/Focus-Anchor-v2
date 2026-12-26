package dev.oneapp.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.note.FilingState
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.notes.NoteTags
import dev.oneapp.data.query.allIds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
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
import dev.oneapp.data.query.TagRow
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
    /** There only when a note is archived. */
    ARCHIVED("Archived", NoteShow.ARCHIVED),
}

/** Everything the screen shows, ready to draw: words are made here, not in the composable. */
data class NotesState(
    val loading: Boolean = true, val months: List<NoteMonth> = emptyList(), val chip: NotesChip = NotesChip.ALL, val more: Boolean = false,
    val filter: Filter = Filter(), val places: FilterPlaces = FilterPlaces(), val use: Map<FilterKey, Int> = emptyMap(),
    val today: LocalDate = LocalDate.of(1970, 1, 1), val archived: Boolean = false,
    /** The notes I chose with a long press; empty = not choosing. */
    val chosen: Set<String> = emptySet(), val filing: FilingState? = null, val chosenMore: Boolean = false, val undo: UndoState? = null,
)
data class NoteMonth(val name: String, val notes: List<NoteItem>)
/** photo = the file of the first picture, if it has one. */
data class NoteItem(val id: String, val line: String, val muted: String, val unsure: Boolean, val photo: File? = null, val pinned: Boolean = false)

sealed interface NotesEvent {
    data class Show(val chip: NotesChip) : NotesEvent
    data class SetFilter(val filter: Filter) : NotesEvent
    /** A tap on a row: the screen's host goes to the note. */
    data class Open(val id: String) : NotesEvent
    /** Bring in my Keep notes: the host goes to Bring things in. */
    data object Import : NotesEvent
    /** New note: the host opens the box for one. */
    data object New : NotesEvent
    data object ReachedEnd : NotesEvent
    /** A long press, or a tap while choosing: chooses the note or lets it go. */
    data class Toggle(val id: String) : NotesEvent
    data object ChooseAll : NotesEvent
    data object LetGo : NotesEvent
    data object FileChosen : NotesEvent
    /** What is tapped on the filing sheet, the one a single note has. */
    data class Filing(val event: NoteEvent) : NotesEvent
    data object SensitiveChosen : NotesEvent
    data class ChosenMore(val on: Boolean) : NotesEvent
    data object PinChosen : NotesEvent
    data object ArchiveChosen : NotesEvent
    data object DeleteChosen : NotesEvent
    data object Undo : NotesEvent
}

/** The example for every screen's model: one StateFlow out, one on(event) in. It never writes a note. */
class NotesModel(private val graph: AppGraph, start: NotesChip = NotesChip.ALL) : ViewModel() {
    private data class Pick(val chip: NotesChip, val filter: Filter = Filter(), val pages: Int = 1)
    private class Listed(val pick: Pick, val rows: List<NoteRow>, val pages: Map<String, List<PageTitle>>)

    private data class Chosen(val ids: Set<String> = emptySet(), val filing: Boolean = false, val another: Boolean = false, val query: String = "",
        val ticked: Set<PlaceChip> = emptySet(), val more: Boolean = false)

    private val pick = MutableStateFlow(Pick(start))
    private val chosen = MutableStateFlow(Chosen())
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }
    private val queries get() = graph.db.noteQueries()
    private val places = graph.db.noteQueries().places()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val rows = pick.flatMapLatest { p ->
        graph.db.noteQueries().list(p.chip.show, p.filter, graph.clock.today(), graph.clock.zone(), p.pages * PAGE)
            .combine(graph.db.noteQueries().pageTitles()) { rows, titles -> Listed(p, rows, titles.groupBy { it.noteId }) }
    }

    private val listState = combine(rows, places, graph.status.all(), queries.tagLists(), queries.anyArchived()) { listed, places, statuses, tags, archived ->
        val p = listed.pick
        NotesState(
            loading = false, months = groups(p.chip, listed.rows, listed.pages), chip = p.chip, more = listed.rows.size == p.pages * PAGE, filter = p.filter,
            places = filterPlaces(places).copy(labels = labels(tags)), use = useOf(statuses, graph.clock.today()), today = graph.clock.today(), archived = archived,
        )
    }

    val state: StateFlow<NotesState> = combine(listState, places, chosen, undoing.line) { list, places, c, undo ->
        list.copy(chosen = c.ids, filing = if (c.filing) filingState(places, c) else null, chosenMore = c.more, undo = undo)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesState(chip = start))

    fun on(event: NotesEvent) {
        when (event) {
            // The kept notes have no filter row of their own, so nothing narrows them unseen.
            // Nothing stays chosen that the new list may not show.
            is NotesEvent.Show -> { chosen.value = Chosen(); pick.value = Pick(event.chip, if (event.chip == NotesChip.IDEAS) Filter() else pick.value.filter) }
            is NotesEvent.SetFilter -> { chosen.value = Chosen(); setFilter(event.filter) }
            is NotesEvent.Toggle -> chosen.update { it.copy(ids = if (event.id in it.ids) it.ids - event.id else it.ids + event.id) }
            NotesEvent.ChooseAll -> chooseAll()
            NotesEvent.LetGo -> chosen.value = Chosen()
            NotesEvent.FileChosen -> chosen.update { it.copy(filing = true) }
            is NotesEvent.Filing -> filing(event.event)
            NotesEvent.SensitiveChosen -> act { Action.MarkNotes(it, sensitive = true) }
            is NotesEvent.ChosenMore -> chosen.update { it.copy(more = event.on) }
            NotesEvent.PinChosen -> act { Action.MarkNotes(it, pinned = true) }
            NotesEvent.ArchiveChosen -> act { Action.MarkNotes(it, archived = true) }
            NotesEvent.DeleteChosen -> act { Action.DeleteNotes(it) }
            NotesEvent.Undo -> undoing.line.value?.logId?.let { id -> send(Action.UndoEntry(id)) }
            NotesEvent.ReachedEnd -> if (state.value.more) pick.value = pick.value.let { it.copy(pages = state.value.months.sumOf { m -> m.notes.size } / PAGE + 1) }
            is NotesEvent.Open, NotesEvent.Import, NotesEvent.New -> Unit
        }
    }

    private fun chooseAll() {
        val p = pick.value
        viewModelScope.launch {
            val all = queries.allIds(p.chip.show, p.filter, graph.clock.today(), graph.clock.zone())
            chosen.update { if (it.ids.isEmpty()) it else it.copy(ids = all.toSet()) }
        }
    }

    /** Lets go of the chosen notes and does it to them. */
    private fun act(make: (List<String>) -> Action) {
        val ids = chosen.value.ids.toList()
        if (ids.isEmpty()) return
        chosen.value = Chosen()
        send(make(ids))
    }

    /** Thousands of notes take a while: it goes on to the end also when I leave the screen. */
    private fun send(action: Action) {
        viewModelScope.launch { withContext(NonCancellable) { undoing.run(action) } }
    }

    private fun filing(event: NoteEvent) {
        fun file(places: Collection<PlaceChip>) = act { ids ->
            Action.FileNotes(ids, places.filter { it.kind == Kind.PROJECT }.map { it.id }, places.filter { it.kind == Kind.TOPIC }.map { it.id })
        }
        when (event) {
            is NoteEvent.FileTo -> file(listOf(event.place))
            NoteEvent.FileNowhere -> file(emptyList())
            NoteEvent.FileTicked -> file(chosen.value.ticked)
            is NoteEvent.ShowFiling -> chosen.update { it.copy(filing = event.on, another = false, query = "", ticked = emptySet()) }
            is NoteEvent.Search -> chosen.update { it.copy(query = event.query) }
            is NoteEvent.Tick -> chosen.update { it.copy(ticked = if (event.on) it.ticked + event.place else it.ticked - event.place) }
            is NoteEvent.Another -> chosen.update { it.copy(another = event.on) }
            else -> Unit
        }
    }

    /** For many notes there is no guess from the words: the three worked on last stand first. */
    private fun filingState(places: List<PlaceChoice>, c: Chosen): FilingState {
        val all = places.map { PlaceChip(it.kind, it.id, it.title) }
        val query = c.query.trim()
        return FilingState(all.take(3), all.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }, c.query, c.another, c.ticked)
    }

    /** Every label there is, the most used first; Keep's own marks are none. */
    private fun labels(tags: List<TagRow>): List<String> = tags.flatMap { NoteTags.labels(it.tags) }
        .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() }).map { it.key }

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

    /**
     * By month, "January", with the year only when it isn't this one; the kept notes stand under one heading. The pinned notes
     * stand above, under no heading: each says "Pinned".
     */
    private fun groups(chip: NotesChip, rows: List<NoteRow>, pages: Map<String, List<PageTitle>>): List<NoteMonth> {
        if (chip == NotesChip.IDEAS) return if (rows.isEmpty()) emptyList() else listOf(NoteMonth("Kept", rows.map { item(it, pages) }))
        val (pinned, others) = rows.partition { it.pinned }
        val top = if (pinned.isEmpty()) emptyList() else listOf(NoteMonth("", pinned.map { item(it, pages) }))
        return top + others.groupBy {
            val day = graph.clock.dayOf(it.createdAt)
            day.format(if (day.year == graph.clock.today().year) MONTH else MONTH_YEAR)
        }.map { (name, notes) -> NoteMonth(name, notes.map { item(it, pages) }) }
    }

    private fun item(n: NoteRow, pages: Map<String, List<PageTitle>>): NoteItem {
        // A note that is only an address goes by its page's title, with the site beside where it is filed.
        val page = if (n.title == null) pages[n.id]?.named(n.text) else null
        val line = n.title ?: page?.title ?: n.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ') ?: "A photo"
        val muted = listOfNotNull(page?.let { Urls.site(it.url) }, n.places ?: "Not filed", ageWords(n.createdAt, graph.clock.now(), graph.clock.zone()))
        return NoteItem(n.id, line.take(140), muted.joinToString(" · "), unsure = n.filing == Filing.UNSURE, photo = n.photo?.let { File(graph.context.filesDir, "photos/$it") }, pinned = n.pinned)
    }

    private companion object { const val PAGE = 50; val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH); val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH) }
}

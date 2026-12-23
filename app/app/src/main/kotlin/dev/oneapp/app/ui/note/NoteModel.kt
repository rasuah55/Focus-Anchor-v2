package dev.oneapp.app.ui.note

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.notes.scores
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.NoteAsk
import dev.oneapp.data.query.NoteDetail
import dev.oneapp.data.query.NoteLine
import dev.oneapp.data.query.PageLine
import dev.oneapp.data.query.PlaceChoice
import dev.oneapp.data.query.PlaceLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A project or topic shown as a chip, a guess or a tick box. */
data class PlaceChip(val kind: Kind, val id: String, val title: String)

data class TaskAsk(val id: String, val title: String, val why: String)
data class LineItem(val id: String, val text: String, val muted: String)
data class PageView(val title: String?, val text: String?, val why: String?)
data class NoteUndo(val line: String, val logId: String?)

/** The filing sheet: three guesses, then every place, folded under "Another place, or several". */
data class FilingState(val guesses: List<PlaceChip>, val places: List<PlaceChip>, val query: String, val another: Boolean, val ticked: Set<PlaceChip>)

/** Everything the note screen shows, ready to draw. */
data class NoteState(
    val loading: Boolean = true, val gone: Boolean = false, val deleted: Boolean = false,
    val day: String = "", val text: String = "", val sensitive: Boolean = false, val unsure: Boolean = false,
    val filed: List<PlaceChip> = emptyList(), val nearby: List<PlaceChip> = emptyList(), val photos: Int = 0,
    val page: PageView? = null, val summary: String? = null, val asks: List<TaskAsk> = emptyList(), val lines: List<LineItem> = emptyList(),
    val filing: FilingState? = null, val more: Boolean = false, val undo: NoteUndo? = null,
)

sealed interface NoteEvent {
    /** What I typed so far. It is kept until I leave the text. */
    data class Typed(val text: String) : NoteEvent
    /** I left the text: what was typed is saved as one change. */
    data object Done : NoteEvent
    /** A guess or a chip: files the note there, by me. */
    data class FileTo(val place: PlaceChip) : NoteEvent
    data object FileNowhere : NoteEvent
    data class ShowFiling(val on: Boolean) : NoteEvent
    data class Search(val query: String) : NoteEvent
    data class Tick(val place: PlaceChip, val on: Boolean) : NoteEvent
    data class Another(val on: Boolean) : NoteEvent
    /** Done in the list of every place: files the note under all ticked ones. */
    data object FileTicked : NoteEvent
    data class Answer(val askId: String, val yes: Boolean) : NoteEvent
    data class More(val on: Boolean) : NoteEvent
    data class Sensitive(val on: Boolean) : NoteEvent
    data object MakeTask : NoteEvent
    data object MakeProject : NoteEvent
    data object CheckBack : NoteEvent
    data object Delete : NoteEvent
    data object Undo : NoteEvent
}

/** The note screen's model: one StateFlow out, one on(event) in. It runs actions and holds no logic of the screen. */
class NoteModel(private val graph: AppGraph, private val noteId: String) : ViewModel() {
    private data class Ui(val draft: String? = null, val filing: Boolean = false, val another: Boolean = false, val query: String = "",
        val ticked: Set<PlaceChip> = emptySet(), val more: Boolean = false, val undo: NoteUndo? = null, val deleted: Boolean = false)
    private data class Core(val detail: NoteDetail?, val filed: List<PlaceLink>, val guesses: List<PlaceChip>, val ui: Ui)
    private data class Extra(val photos: Int, val page: PageLine?, val asks: List<NoteAsk>, val lines: List<NoteLine>, val places: List<PlaceChoice>)

    private val ui = MutableStateFlow(Ui())
    private var fading: Job? = null
    private val queries get() = graph.db.noteQueries()

    private val detail = queries.detail(noteId)
    private val guesses = detail.map { d -> d?.let { guessesFor(it.text) }.orEmpty() }
    private val core = combine(detail, queries.filedUnder(noteId), guesses, ui) { d, filed, g, u -> Core(d, filed, g, u) }
    private val extra = combine(queries.photos(noteId), queries.page(noteId), queries.asks(noteId), queries.linesAbout(noteId), queries.places()) { p, pg, a, l, pl ->
        Extra(p.size, pg, a, l, pl)
    }

    val state: StateFlow<NoteState> = combine(core, extra) { c, e -> build(c, e) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteState())

    fun on(event: NoteEvent) {
        when (event) {
            is NoteEvent.Typed -> ui.update { it.copy(draft = event.text) }
            NoteEvent.Done -> viewModelScope.launch { saveDraft() }
            is NoteEvent.FileTo -> file(if (event.place.kind == Kind.PROJECT) listOf(event.place.id) else emptyList(), if (event.place.kind == Kind.TOPIC) listOf(event.place.id) else emptyList())
            NoteEvent.FileNowhere -> file(emptyList(), emptyList())
            is NoteEvent.ShowFiling -> ui.update { if (event.on) it.copy(filing = true) else it.copy(filing = false, another = false, query = "", ticked = emptySet()) }
            is NoteEvent.Search -> ui.update { it.copy(query = event.query) }
            is NoteEvent.Tick -> ui.update { it.copy(ticked = if (event.on) it.ticked + event.place else it.ticked - event.place) }
            is NoteEvent.Another -> ui.update { it.copy(another = event.on) }
            NoteEvent.FileTicked -> ui.value.ticked.let { t -> file(t.filter { it.kind == Kind.PROJECT }.map { it.id }, t.filter { it.kind == Kind.TOPIC }.map { it.id }) }
            is NoteEvent.Answer -> run(Action.AnswerAsk(listOf(event.askId), event.yes))
            is NoteEvent.More -> ui.update { it.copy(more = event.on) }
            is NoteEvent.Sensitive -> run(Action.TagSensitive(Kind.NOTE, noteId, event.on))
            NoteEvent.MakeTask -> run(Action.AddTask(firstLine(state.value.text), fromKind = Kind.NOTE, fromId = noteId))
            NoteEvent.MakeProject -> run(Action.AddProject(firstLine(state.value.text), madeFromKind = Kind.NOTE, madeFromId = noteId))
            NoteEvent.CheckBack -> run(Action.CheckBack(graph.clock.today().plusDays(CHECK_BACK_DAYS).toString(), Kind.NOTE, noteId))
            NoteEvent.Delete -> viewModelScope.launch {
                run(Action.Delete(Kind.NOTE, noteId))
                ui.update { it.copy(deleted = true) }
            }
            NoteEvent.Undo -> ui.value.undo?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    /** Files the note by me: a tapped guess, Nowhere, or the ticked places. Then the note's own update is applied. */
    private fun file(projects: List<String>, topics: List<String>) {
        viewModelScope.launch {
            val line = try {
                graph.runner.run(Action.FileNote(noteId, projects, topics, Filing.BY_ME)).let { NoteUndo(it.line, it.logId) }
            } catch (e: CantDo) {
                NoteUndo(e.message!!, null)
            }
            graph.updateEffects.applyUpdate(noteId)
            ui.update { it.copy(filing = false, another = false, query = "", ticked = emptySet(), undo = line) }
            showUndo()
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { NoteUndo(it.line, it.logId) } } catch (e: CantDo) { NoteUndo(e.message!!, null) }
            ui.update { it.copy(undo = line) }
            showUndo()
        }
    }

    private fun showUndo() {
        fading?.cancel()
        fading = viewModelScope.launch { delay(UNDO_MS); ui.update { it.copy(undo = null) } }
    }

    /** Saves the typed text as one change, when it differs from what is saved. */
    private suspend fun saveDraft() {
        val draft = ui.value.draft ?: return
        ui.update { it.copy(draft = null) }
        val saved = queries.detail(noteId).first()?.text
        if (draft != saved) run(Action.EditNote(noteId, draft))
    }

    /** The three best guesses by the rules, then the last worked-on projects to fill up. */
    private suspend fun guessesFor(text: String): List<PlaceChip> {
        val rows = graph.places.all()
        val byId = rows.associateBy { it.place.id }
        val ranked = scores(text, Urls.inText(text), rows.map { it.place }, graph.clock.now()).map { it.id }
        val recent = rows.filter { it.place.kind == Kind.PROJECT }.sortedByDescending { it.place.lastWorkAt }.map { it.place.id }
        return (ranked + recent).distinct().mapNotNull { id -> byId[id]?.place?.let { PlaceChip(it.kind, it.id, it.title) } }
    }

    private fun build(c: Core, e: Extra): NoteState {
        val d = c.detail ?: return NoteState(loading = false, gone = true, deleted = c.ui.deleted)
        val filed = c.filed.map { PlaceChip(it.kind, it.id, it.title) }
        val unsure = d.filing == Filing.UNSURE
        val u = c.ui
        val query = u.query.trim()
        val shown = e.places.map { PlaceChip(it.kind, it.id, it.title) }.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
        return NoteState(
            loading = false, deleted = u.deleted, day = day(d.createdAt), text = u.draft ?: d.text, sensitive = d.sensitive, unsure = unsure,
            filed = filed, nearby = if (unsure) c.guesses.filterNot { it in filed }.take(NEARBY) else emptyList(), photos = e.photos,
            page = e.page?.let { PageView(it.title, it.text, it.why) }, summary = d.summary?.takeIf { it.isNotBlank() },
            asks = e.asks.map { TaskAsk(it.id, it.title, it.why) },
            lines = e.lines.map { LineItem(it.id, firstLine(it.text), ageWords(it.createdAt, graph.clock.now(), graph.clock.zone())) },
            filing = if (u.filing) FilingState(c.guesses.take(GUESSES), shown, u.query, u.another, u.ticked) else null,
            more = u.more, undo = u.undo,
        )
    }

    /** "3 January", with the year only when it isn't this one. */
    private fun day(at: Long): String {
        val date = graph.clock.dayOf(at)
        val pattern = if (date.year == graph.clock.today().year) DAY else DAY_YEAR
        return date.format(pattern)
    }

    private companion object {
        const val GUESSES = 3
        const val NEARBY = 2
        const val CHECK_BACK_DAYS = 7L
        const val UNDO_MS = 6_000L
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    }
}

/** The first line of a note, without its heading marks: what a task or a project is called. */
fun firstLine(text: String): String = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ')?.take(140) ?: "A note"

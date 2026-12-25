package dev.oneapp.app.ui.note

import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.LogChange
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.PageState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.notes.scores
import dev.oneapp.core.notes.tick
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
import dev.oneapp.data.query.PhotoRow
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import dev.oneapp.data.query.Sensitivity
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import dev.oneapp.core.notes.NoteTags
import java.io.File
import java.io.InputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A project or topic shown as a chip, a guess or a tick box. */
data class PlaceChip(val kind: Kind, val id: String, val title: String)

data class TaskAsk(val id: String, val title: String, val why: String)
data class LineItem(val id: String, val text: String, val muted: String)
data class PageView(val id: String, val title: String?, val url: String, val text: String?, val state: PageState)
/** words = what was read in the photo, if anything was. */
data class PhotoView(val id: String, val file: File, val words: String? = null)
data class NoteUndo(val line: String, val logId: String?)

/** One earlier wording of the note: its text, its first line and how long ago it was. */
data class EarlierItem(val text: String, val firstLine: String, val muted: String)

/** The filing sheet: three guesses, then every place, folded under "Another place, or several". */
data class FilingState(val guesses: List<PlaceChip>, val places: List<PlaceChip>, val query: String, val another: Boolean, val ticked: Set<PlaceChip>,
    val open: List<PlaceChip> = emptyList())   // where the note is filed, to go there

/** The plan sheet over the note. sentence = null: the note is sensitive, so I'm asked for words of my own first. */
data class NotePlan(val sentence: String?, val opportunities: Boolean, val ownWords: Boolean = false)

/** Everything the note screen shows, ready to draw. */
data class NoteState(
    val loading: Boolean = true, val gone: Boolean = false, val deleted: Boolean = false, val id: String = "",
    val day: String = "", val text: String = "", val sensitive: Boolean = false, val unsure: Boolean = false,
    /** Not null when the note counts as sensitive, by its own switch or by where it is filed. */
    val marked: Sensitivity.Why? = null,
    val filed: List<PlaceChip> = emptyList(), val nearby: List<PlaceChip> = emptyList(), val photos: List<PhotoView> = emptyList(),
    val pages: List<PageView> = emptyList(), val online: Boolean = true, val summary: String? = null, val asks: List<TaskAsk> = emptyList(), val lines: List<LineItem> = emptyList(),
    val filing: FilingState? = null, val more: Boolean = false, val earlier: List<EarlierItem>? = null, val undo: NoteUndo? = null,
    val checkBackFrom: LocalDate? = null,   // the Check back sheet is open, counting from this day
    val askFirst: Boolean = false,          // tagged itself, or filed under something that is: Share asks first
    val idea: String? = null,               // the idea for a post this note was kept from
    val labels: List<String> = emptyList(), val pinned: Boolean = false, val archived: Boolean = false,
    val plan: NotePlan? = null, val plans: Int = 0,
)

sealed interface NoteEvent {
    /** What I typed so far. It is kept in a draft file after 800 ms, and saved as one change when I leave the text. */
    data class Typed(val text: String) : NoteEvent
    /** I left the text: what was typed is saved as one change. */
    data object Done : NoteEvent
    /** A tap on a box in the reading view: flips that line's checkbox. */
    data class ToggleBox(val line: Int) : NoteEvent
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
    /** "Open Photo book": the screen's host goes there. */
    data class OpenPlace(val place: PlaceChip) : NoteEvent
    /** Try again on a page that couldn't be read. */
    data class RetryPage(val pageId: String) : NoteEvent
    /** The photos I picked, to go after the ones the note has. */
    data class AddPhotos(val uris: List<Uri>) : NoteEvent
    data class RemovePhoto(val photoId: String) : NoteEvent
    data class More(val on: Boolean) : NoteEvent
    data class ShowEarlier(val on: Boolean) : NoteEvent
    /** Bring this back: that earlier text becomes the note's text. */
    data class BringBack(val text: String) : NoteEvent
    data class Sensitive(val on: Boolean) : NoteEvent
    data class Pin(val on: Boolean) : NoteEvent
    data class Archive(val on: Boolean) : NoteEvent
    data object MakeTask : NoteEvent
    data object MakeProject : NoteEvent
    data object MakeGoal : NoteEvent
    /** Make it a topic, or Look for opportunities: the plan sheet shows what would be searched. */
    data class Plan(val opportunities: Boolean) : NoteEvent
    /** The words I gave for a sensitive note. */
    data class LookFor(val words: String) : NoteEvent
    /** The question for those words was closed; it changes nothing once they are given. */
    data object NoWords : NoteEvent
    data class PlanClosed(val undo: NoteUndo?) : NoteEvent
    /** A tap on "The idea for a post": the screen's host goes to its card. */
    data class OpenIdea(val id: String) : NoteEvent
    /** Check back: opens the choice of days. */
    data object CheckBack : NoteEvent
    data class CheckBackOn(val day: LocalDate) : NoteEvent
    data object CloseCheckBack : NoteEvent
    data object Delete : NoteEvent
    data object Undo : NoteEvent
}

/** The note screen's model: one StateFlow out, one on(event) in. It runs actions and holds no logic of the screen. */
class NoteModel(
    private val graph: AppGraph, private val noteId: String,
    private val open: (Uri) -> InputStream? = { graph.context.contentResolver.openInputStream(it) },
) : ViewModel() {
    private data class Ui(val draft: String? = null, val filing: Boolean = false, val another: Boolean = false, val query: String = "",
        val ticked: Set<PlaceChip> = emptySet(), val more: Boolean = false, val earlier: List<EarlierItem>? = null, val undo: NoteUndo? = null, val deletedBy: String? = null, val checkBackFrom: LocalDate? = null,
        val plan: NotePlan? = null, val plans: Int = 0)
    private data class Core(val detail: NoteDetail?, val filed: List<PlaceLink>, val guesses: List<PlaceChip>, val ui: Ui)
    private data class Extra(val photos: List<PhotoRow>, val pages: List<PageLine>, val asks: List<NoteAsk>, val lines: List<NoteLine>, val places: List<PlaceChoice>, val idea: String? = null)

    private val ui = MutableStateFlow(Ui())
    private var fading: Job? = null
    private var draftJob: Job? = null
    private val drafts = drafts(graph.context)
    private val queries get() = graph.db.noteQueries()

    private val detail = queries.detail(noteId)
    private val guesses = detail.map { d -> d?.let { guessesFor(graph, it.text) }.orEmpty() }
    private val core = combine(detail, queries.filedUnder(noteId), guesses, ui) { d, filed, g, u -> Core(d, filed, g, u) }
    private val extra = combine(queries.photos(noteId), queries.pages(noteId), queries.asks(noteId), queries.linesAbout(noteId), queries.places()) { p, pg, a, l, pl ->
        Extra(p, pg, a, l, pl)
    }.combine(queries.ideaOf(noteId)) { e, idea -> e.copy(idea = idea) }

    val state: StateFlow<NoteState> = combine(core, extra) { c, e -> build(c, e) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteState())

    fun on(event: NoteEvent) {
        when (event) {
            is NoteEvent.Typed -> {
                ui.update { it.copy(draft = event.text) }
                // Not restarted by every key: what is typed is never more than 800 ms from the file.
                if (draftJob?.isActive != true) draftJob = viewModelScope.launch { delay(DRAFT_MS); ui.value.draft?.let { drafts.write(noteId, it) } }
            }
            NoteEvent.Done -> viewModelScope.launch { saveDraft(ui.value.draft) }
            is NoteEvent.ToggleBox -> viewModelScope.launch {
                val current = ui.value.draft ?: queries.detail(noteId).first()?.text ?: return@launch
                val next = tick(current, event.line)
                if (next != current) saveDraft(next)
            }
            is NoteEvent.FileTo -> file(if (event.place.kind == Kind.PROJECT) listOf(event.place.id) else emptyList(), if (event.place.kind == Kind.TOPIC) listOf(event.place.id) else emptyList())
            NoteEvent.FileNowhere -> file(emptyList(), emptyList())
            // The list of every place starts with where the note is now ticked, so adding one doesn't take the others away.
            is NoteEvent.ShowFiling -> ui.update { if (event.on) it.copy(filing = true, ticked = state.value.filed.toSet()) else it.copy(filing = false, another = false, query = "", ticked = emptySet()) }
            is NoteEvent.Search -> ui.update { it.copy(query = event.query) }
            is NoteEvent.Tick -> ui.update { it.copy(ticked = if (event.on) it.ticked + event.place else it.ticked - event.place) }
            is NoteEvent.Another -> ui.update { it.copy(another = event.on) }
            NoteEvent.FileTicked -> ui.value.ticked.let { t -> file(t.filter { it.kind == Kind.PROJECT }.map { it.id }, t.filter { it.kind == Kind.TOPIC }.map { it.id }) }
            is NoteEvent.Answer -> run(Action.AnswerAsk(listOf(event.askId), event.yes))
            is NoteEvent.More -> ui.update { it.copy(more = event.on) }
            is NoteEvent.ShowEarlier -> viewModelScope.launch {
                val earlier = if (event.on) earlierWording() else null
                ui.update { it.copy(earlier = earlier, more = it.more && !event.on) }
            }
            is NoteEvent.BringBack -> {
                ui.update { it.copy(earlier = null) }
                viewModelScope.launch { saveDraft(event.text) }
            }
            is NoteEvent.Sensitive -> run(Action.TagSensitive(Kind.NOTE, noteId, event.on))
            is NoteEvent.Pin -> run(Action.MarkNotes(listOf(noteId), pinned = event.on))
            is NoteEvent.Archive -> run(Action.MarkNotes(listOf(noteId), archived = event.on))
            NoteEvent.MakeTask -> run(Action.AddTask(firstLine(state.value.text), fromKind = Kind.NOTE, fromId = noteId))
            NoteEvent.MakeProject -> run(Action.AddProject(firstLine(state.value.text), madeFromKind = Kind.NOTE, madeFromId = noteId))
            NoteEvent.MakeGoal -> run(Action.AddGoal(firstLine(state.value.text), madeFromKind = Kind.NOTE, madeFromId = noteId))
            is NoteEvent.Plan -> ui.update {
                // Nothing of a sensitive note goes into a plan or a search; a note of photos alone has no words to give.
                val sentence = if (state.value.askFirst || state.value.text.isBlank()) null else firstLine(state.value.text)
                it.copy(plan = NotePlan(sentence, event.opportunities), plans = it.plans + 1, more = false)
            }
            is NoteEvent.LookFor -> ui.update { it.copy(plan = it.plan?.copy(sentence = event.words.trim(), ownWords = true), plans = it.plans + 1) }
            NoteEvent.NoWords -> ui.update { if (it.plan?.sentence == null) it.copy(plan = null) else it }
            is NoteEvent.PlanClosed -> {
                ui.update { it.copy(plan = null, undo = event.undo ?: it.undo) }
                if (event.undo != null) showUndo()
            }
            is NoteEvent.OpenIdea, is NoteEvent.OpenPlace -> Unit
            // Back to waiting, as never tried: the page work starts when the table changes.
            is NoteEvent.RetryPage -> viewModelScope.launch {
                graph.store.quiet { get(Tables.page, event.pageId)?.let { put(Tables.page, it.copy(state = PageState.WAITING, why = null, fetchedAt = null)) } }
            }
            is NoteEvent.AddPhotos -> addPhotos(event.uris)
            is NoteEvent.RemovePhoto -> removePhoto(event.photoId)
            NoteEvent.CheckBack -> ui.update { it.copy(checkBackFrom = graph.clock.today(), more = false) }
            is NoteEvent.CheckBackOn -> run(Action.CheckBack(event.day.toString(), Kind.NOTE, noteId, label = firstLine(state.value.text)))
            NoteEvent.CloseCheckBack -> ui.update { it.copy(checkBackFrom = null) }
            NoteEvent.Delete -> delete()
            NoteEvent.Undo -> (ui.value.undo?.logId ?: ui.value.deletedBy)?.let { run(Action.UndoEntry(it)) }
        }
    }

    /** Puts the note in the bin and stays: the screen says so and keeps Undo for as long as I am there. */
    private fun delete() {
        viewModelScope.launch {
            try {
                val log = graph.runner.run(Action.Delete(Kind.NOTE, noteId)).logId
                fading?.cancel()
                ui.update { it.copy(deletedBy = log, undo = null, more = false) }
            } catch (e: CantDo) {
                ui.update { it.copy(undo = NoteUndo(e.message!!, null), more = false) }
                showUndo()
            }
        }
    }

    /** Copies the picked photos in, then adds those that could be read as one change. */
    private fun addPhotos(uris: List<Uri>) {
        ui.update { it.copy(more = false) }
        viewModelScope.launch {
            val shas = mutableListOf<String>()
            var trouble: String? = null
            for (uri in uris) {
                try {
                    // Only what Android hands over properly: a file address could point at this app's own files.
                    val kept = withContext(Dispatchers.IO) { if (uri.scheme == "content") open(uri)?.let { graph.photoFiles.keep(it) } else null }
                    if (kept == null) trouble = UNREAD else shas += "${kept.sha}.${kept.ext}"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    trouble = if (phoneFull(e)) "Not saved. The phone is full." else UNREAD
                }
            }
            val line = try {
                if (shas.isEmpty()) NoteUndo(trouble ?: return@launch, null)
                else graph.runner.run(Action.AddPhotos(noteId, shas)).let { NoteUndo(trouble ?: it.line, it.logId) }
            } catch (e: CantDo) {
                NoteUndo(e.message!!, null)
            }
            ui.update { it.copy(undo = line) }
            showUndo()
        }
    }

    private fun phoneFull(fault: Throwable) = generateSequence(fault) { it.cause }.any { e ->
        e is SQLiteFullException || listOf("ENOSPC", "No space left", "disk is full").any { e.message?.contains(it) == true }
    }

    /** A note that had nothing else goes with its photo, and the screen then says it was deleted. */
    private fun removePhoto(photoId: String) {
        viewModelScope.launch {
            try {
                val done = graph.runner.run(Action.Delete(Kind.PHOTO, photoId))
                if (graph.store.get(Tables.note, noteId) == null) {
                    fading?.cancel()
                    ui.update { it.copy(deletedBy = done.logId, undo = null) }
                } else {
                    ui.update { it.copy(undo = NoteUndo(done.line, done.logId)) }
                    showUndo()
                }
            } catch (e: CantDo) {
                ui.update { it.copy(undo = NoteUndo(e.message!!, null)) }
                showUndo()
            }
        }
    }

    /** Saves the text of this note, as in [saveText]. */
    private suspend fun saveDraft(text: String?) {
        draftJob?.cancel()
        ui.update { it.copy(draft = null) }
        saveText(text)
    }

    /**
     * Saves [text] as one change when it differs from what is saved. Nothing is written when nothing changed.
     * The text is in its draft file until it is saved, so a kill, or a note that can't take it, loses nothing.
     */
    private suspend fun saveText(text: String?) {
        val draft = text ?: return
        // Written before anything waits: leaving the screen can end this at the first wait.
        drafts.write(noteId, draft)
        val saved = queries.detail(noteId).first() ?: return
        if (draft == saved.text) return drafts.delete(noteId)
        val line = try {
            graph.runner.run(Action.EditNote(noteId, draft)).let { drafts.delete(noteId); NoteUndo("Edited a note", it.logId) }
        } catch (e: CantDo) {
            NoteUndo(e.message!!, null)
        }
        ui.update { it.copy(undo = line) }
        showUndo()
    }

    /** Files the note by me: a tapped guess, Nowhere, or the ticked places. Then the note's own update is applied. */
    private fun file(projects: List<String>, topics: List<String>) {
        viewModelScope.launch {
            val line = try {
                graph.updateEffects.together {
                    val filed = graph.runner.run(Action.FileNote(noteId, projects, topics, Filing.BY_ME))
                    graph.updateEffects.applyUpdate(noteId)
                    NoteUndo(filed.line, filed.logId)
                }
            } catch (e: CantDo) {
                NoteUndo(e.message!!, null)
            }
            ui.update { it.copy(filing = false, another = false, query = "", ticked = emptySet(), undo = line) }
            showUndo()
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { NoteUndo(it.line, it.logId) } } catch (e: CantDo) { NoteUndo(e.message!!, null) }
            // The More sheet lies over the Undo line, so it closes; Sensitive stays, its switch shows what happened.
            ui.update { it.copy(undo = line, more = it.more && action is Action.TagSensitive, earlier = if (action is Action.EditNote) null else it.earlier, deletedBy = if (action is Action.UndoEntry) null else it.deletedBy) }
            showUndo()
        }
    }

    private fun showUndo() {
        fading?.cancel()
        fading = viewModelScope.launch { delay(UNDO_MS); ui.update { it.copy(undo = null) } }
    }

    /** The texts this note had in the last 30 days, newest first, that differ from the one it has now. */
    private suspend fun earlierWording(): List<EarlierItem> {
        val now = graph.clock.now()
        val current = state.value.text
        val changes = graph.db.daoOf(Tables.logChange).many(RoomRawQuery(
            "SELECT c.* FROM log_change c JOIN log l ON l.id = c.logId WHERE c.\"table\" = 'note' AND c.rowId = ? AND c.before IS NOT NULL AND c.deletedAt IS NULL AND l.at >= ? ORDER BY l.at DESC, c.position") {
            it.bindText(1, noteId)
            it.bindLong(2, now - EARLIER_DAYS * DAY_MS)
        })
        return changes.mapNotNull { c -> earlierOf(c, now) }.filter { it.text != current }.distinctBy { it.text }
    }

    private suspend fun earlierOf(change: LogChange, now: Long): EarlierItem? {
        val text = change.before?.let { Json.parseToJsonElement(it).jsonObject["text"]?.jsonPrimitive?.contentOrNull } ?: return null
        val entry = graph.db.daoOf(Tables.log).one(RoomRawQuery("SELECT * FROM log WHERE id = ?") { it.bindText(1, change.logId) }) ?: return null
        return EarlierItem(text, firstLine(text), ageWords(entry.at, now, graph.clock.zone()))
    }

    private suspend fun build(c: Core, e: Extra): NoteState {
        val d = c.detail ?: return NoteState(loading = false, gone = true, deleted = c.ui.deletedBy != null, undo = c.ui.undo)
        val filed = c.filed.map { PlaceChip(it.kind, it.id, it.title) }
        val unsure = d.filing == Filing.UNSURE
        val u = c.ui
        val query = u.query.trim()
        val shown = e.places.map { PlaceChip(it.kind, it.id, it.title) }.filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
        return NoteState(
            loading = false, id = noteId, day = day(d.createdAt), text = u.draft ?: d.text, sensitive = d.sensitive, unsure = unsure,
            filed = filed, nearby = if (unsure) c.guesses.filterNot { it in filed }.take(NEARBY) else emptyList(), photos = e.photos.map { PhotoView(it.id, File(graph.context.filesDir, "photos/${it.sha}.${it.ext}"), it.words?.takeIf(String::isNotBlank)) },
            pages = Urls.inOrder(e.pages, d.text) { it.url }.map { PageView(it.id, it.title?.takeIf(String::isNotBlank), it.url, it.text?.takeIf(String::isNotBlank), it.state) },
            online = graph.connected(), summary = d.summary?.takeIf { it.isNotBlank() },
            asks = e.asks.map { TaskAsk(it.id, it.title, it.why) },
            lines = e.lines.map { LineItem(it.id, firstLine(it.text), ageWords(it.createdAt, graph.clock.now(), graph.clock.zone())) },
            filing = if (u.filing) FilingState(c.guesses.take(GUESSES), shown, u.query, u.another, u.ticked, filed) else null,
            more = u.more, earlier = u.earlier, undo = u.undo, checkBackFrom = u.checkBackFrom, askFirst = Sensitivity(graph.db).of(Kind.NOTE, noteId), marked = Sensitivity(graph.db).why(Kind.NOTE, noteId),
            labels = NoteTags.labels(d.tags), pinned = NoteTags.PINNED in d.tags, archived = NoteTags.ARCHIVED in d.tags,
            idea = e.idea, plan = u.plan, plans = u.plans,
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
        const val UNDO_MS = 6_000L
        const val DRAFT_MS = 800L
        const val EARLIER_DAYS = 30L
        const val UNREAD = "Couldn't read that photo. The rest is saved."
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    }
}

/** Where a note with this text most likely goes: the places the rules score, best first, then the last worked-on projects to fill up. */
suspend fun guessesFor(graph: AppGraph, text: String): List<PlaceChip> {
    val rows = graph.places.all()
    val byId = rows.associateBy { it.place.id }
    val ranked = scores(text, Urls.inText(text), rows.map { it.place }, graph.clock.now()).map { it.id }
    val recent = rows.filter { it.place.kind == Kind.PROJECT }.sortedByDescending { it.place.lastWorkAt }.map { it.place.id }
    return (ranked + recent).distinct().mapNotNull { id -> byId[id]?.place?.let { PlaceChip(it.kind, it.id, it.title) } }
}

/** The first line of a text, without its heading marks: what a task or a project is called. */
fun firstLine(text: String): String = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ')?.take(140) ?: "A note"

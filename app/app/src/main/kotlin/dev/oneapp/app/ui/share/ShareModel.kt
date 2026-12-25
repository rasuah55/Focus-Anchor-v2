package dev.oneapp.app.ui.share

import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.note.FilingState
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.note.guessesFor
import dev.oneapp.app.ui.tasks.addTyped
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.guess
import dev.oneapp.core.notes.noteKind
import dev.oneapp.core.notes.taskLines
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.action.inWords
import dev.oneapp.data.action.splitForNotes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the other app handed over. */
data class Shared(val text: String?, val subject: String?, val photos: List<Uri>)

/** What the window was opened for: something sent here, a new note, or a new task (K1.3). */
enum class ShareMode { SHARED, NEW_NOTE, NEW_TASK }

/**
 * The share sheet's model. The note is saved as soon as this is made; everything after that changes the saved note.
 * The work runs in [writes], one at a time and in the order asked, so closing the sheet cuts nothing off.
 */
class ShareModel(
    private val graph: AppGraph,
    val noteId: String,
    private val shared: Shared,
    private val open: (Uri) -> InputStream?,
    private val talkBack: () -> Boolean,
    madeTask: String? = null,
    private val mode: ShareMode = ShareMode.SHARED,
) : ViewModel() {
    /** The task made on this sheet. Kept in the saved state like the note's id. */
    var taskId = madeTask
        private set
    private var sensitivePlaces = emptySet<PlaceChip>()
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    // An empty window is there at once; after something was sent, only once it is saved.
    private val _state = MutableStateFlow(ShareState(loading = mode == ShareMode.SHARED, mode = mode, fresh = mode != ShareMode.SHARED))
    val state: StateFlow<ShareState> = _state

    private var ids = listOf(noteId)
    /** The note the line goes to: the new one, or the one that already holds the link I sent. */
    private var target = noteId
    private var saved = false
    private var guesses = emptyList<PlaceChip>()
    private var places = emptyList<PlaceChip>()
    private var sure = emptySet<PlaceChip>()
    private var chosen: Set<PlaceChip>? = null
    /** The note without my line, and the line as it is in the note now. */
    private var base = ""
    private var kept = ""
    private var fading: Job? = null
    private var touched = false
    private var closing = false

    init {
        // Held before it exists: no small job, and so no AI, sees it before Sensitive can be set.
        graph.smallJobs.held.add(noteId)
        viewModelScope.launch { graph.store.shut.collect { shut -> _state.update { it.copy(waiting = shut) } } }
        // save() takes the gate itself, after the photos are copied.
        if (mode == ShareMode.SHARED) inOrder(gated = false) { save() } else inOrder { restore() }
    }

    fun on(event: ShareEvent) {
        if (event != ShareEvent.Close) touch()
        when (event) {
            is ShareEvent.Line -> _state.update { it.copy(line = event.text) }
            ShareEvent.Touched -> Unit
            is ShareEvent.Place -> if (event.place in own()) showFiling() else file(setOf(event.place))
            ShareEvent.Somewhere -> showFiling()
            is ShareEvent.Filing -> filing(event.event)
            is ShareEvent.Sensitive -> {
                _state.update { it.copy(sensitive = event.on) }
                inOrder { if (saved) ids.forEach { graph.runner.run(Action.TagSensitive(Kind.NOTE, it, event.on)) } }
            }
            ShareEvent.Follow -> follow()
            ShareEvent.Undo -> takeBack()
            ShareEvent.OpenIt -> close(open = true)
            ShareEvent.MakeTask -> makeTask()
            is ShareEvent.Day -> moveTask(event.day)
            ShareEvent.LookUp -> lookUp()
            ShareEvent.Save -> inOrder { saveNew() }
            is ShareEvent.Paste -> _state.update {
                it.copy(line = listOf(it.line, event.text).filter(String::isNotEmpty).joinToString(if (mode == ShareMode.NEW_TASK) " " else "\n"))
            }
            ShareEvent.Close -> close()
        }
    }

    override fun onCleared() = close()

    /** [gated] = what [block] reads and saves stays on one side of a restore. */
    private fun inOrder(gated: Boolean = true, block: suspend () -> Unit) {
        // Undispatched: each takes its place in the queue at once, so they run in the order they were asked.
        writes.launch(start = CoroutineStart.UNDISPATCHED) {
            lock.withLock {
                withContext(Dispatchers.IO) {
                    try {
                        if (gated) graph.store.saving { block() } else block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!e.phoneFull()) throw e
                        trouble(FULL)
                    }
                }
            }
        }
    }

    private suspend fun save() {
        // A very long text becomes several notes; all of them are held, and all get what I do on the sheet.
        ids = splitForNotes(noteText(shared.text, shared.subject)).indices.map { if (it == 0) noteId else Ids.from("$noteId|${it + 1}") }
        graph.smallJobs.held.addAll(ids)
        // Copied while the other app still lets us read them: a restore can keep the saving waiting until the sheet is gone.
        // A sheet restored after a kill finds its note saved, and reads no photo again.
        val photos = if (graph.store.get(Tables.note, noteId) != null) null else copyPhotos()
        graph.store.saving {
            if (graph.store.get(Tables.note, noteId) != null) {
                show(emptyList())
                showTask()
            } else {
                val had = heldAlready()
                if (had == null) add(photos ?: copyPhotos()) else showOld(had)
            }
        }
    }

    /** A window that was empty, put back after a kill: what it had saved, if anything. */
    private suspend fun restore() {
        if (graph.store.get(Tables.note, noteId) != null) {
            _state.update { it.copy(fresh = false) }
            show(emptyList())
            showTask()
        } else if (taskId != null) {
            _state.update { it.copy(fresh = false) }
            showTask()
        }
    }

    /** What I typed into the empty window becomes a note in my words, or a task as the box reads it. An empty one saves nothing. */
    private suspend fun saveNew() {
        val typed = _state.value.line
        if (!_state.value.fresh || typed.isBlank()) return
        if (mode == ShareMode.NEW_TASK) {
            val projects = graph.db.taskQueries().projects().first().map { ProjectName(it.id, it.title) }
            taskId = addTyped(graph, typed, projects, { tried(it) }) ?: return
            showTask()
        } else {
            val parts = splitForNotes(typed).indices.map { if (it == 0) noteId else Ids.from("$noteId|${it + 1}") }
            graph.smallJobs.held.addAll(parts)
            ids = graph.runner.run(Action.AddNote(typed, origin = NoteOrigin.TYPED, id = noteId)).ids
        }
        // What I typed while it was being saved stays in the field, for the line.
        _state.update { it.copy(fresh = false, trouble = null, line = it.line.removePrefix(typed)) }
        if (mode == ShareMode.NEW_NOTE) show(emptyList())
    }

    /** The newest note that already holds the link, when a link by itself is all that was sent. */
    private suspend fun heldAlready(): Note? {
        if (shared.photos.isNotEmpty()) return null
        val page = Urls.canonical(loneLink(shared.text, shared.subject) ?: return null)
        val sql = "SELECT n.* FROM note n JOIN link l ON l.fromId = n.id WHERE l.toId = ? AND l.role = 'HAS_PAGE' " +
            "AND l.deletedAt IS NULL AND n.deletedAt IS NULL ORDER BY n.createdAt DESC, n.id"
        val notes = graph.db.daoOf(Tables.note).many(RoomRawQuery(sql) { it.bindText(1, Ids.from("page|$page")) })
        // The page stays linked when the link was edited out of a note: such a note doesn't hold it any more.
        return notes.firstOrNull { note -> Urls.inText(note.text).any { Urls.canonical(it) == page } }
    }

    /** Nothing new is written: the sheet is on the old note, and only my line joins it. */
    private fun showOld(note: Note) {
        target = note.id
        ids = listOf(note.id)
        saved = true
        base = note.text
        val day = graph.clock.dayOf(note.createdAt)
        val words = day.format(if (day.year == graph.clock.today().year) DAY else DAY_YEAR)
        fade()
        _state.update { it.copy(loading = false, savedOn = words) }
    }

    /** Undo beside "Saved": the note goes to the bin, so the log can bring it back. My line goes into it first. */
    private fun takeBack() = inOrder {
        if (!saved) return@inOrder
        saveLine()
        ids.forEach { graph.runner.run(Action.Delete(Kind.NOTE, it)) }
        saved = false
        _state.update { it.copy(undone = true) }
    }

    /** The names of the photos that were kept, and whether one couldn't be read. */
    private suspend fun copyPhotos(): Pair<List<String>, Boolean> {
        val kept = shared.photos.take(MAX_PHOTOS).map { keep(it) }
        return kept.filterNotNull() to (null in kept)
    }

    private suspend fun add(photos: Pair<List<String>, Boolean>) {
        val (shas, unread) = photos
        val text = noteText(shared.text, shared.subject)
        if (text.isBlank() && shas.isEmpty()) return trouble("There's nothing here I can keep.")
        ids = graph.runner.run(Action.AddNote(text, photoShas = shas, origin = NoteOrigin.SHARED, id = noteId)).ids
        show(listOfNotNull(
            "I kept the first 10 photos.".takeIf { shared.photos.size > MAX_PHOTOS },
            "Couldn't read that photo. The rest is saved.".takeIf { unread },
        ))
    }

    /** Copies one photo while the sharing app still lets us read it. Null when it can't be read. */
    private suspend fun keep(uri: Uri): String? = try {
        // Only what another app hands over properly: a file address could point at this app's own files.
        val input = if (uri.scheme == "content") open(uri) else null
        input?.let { graph.photoFiles.keep(it) }?.let { "${it.sha}.${it.ext}" }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e.phoneFull()) throw e
        null
    }

    private suspend fun show(notices: List<String>) {
        val note = graph.store.get(Tables.note, noteId) ?: return trouble("There's nothing here I can keep.")
        saved = true
        base = note.text
        val rows = graph.places.all()
        val rules = guess(note.text, Urls.inText(note.text), rows.map { it.place }, graph.clock.now())
        places = graph.db.noteQueries().places().first().map { PlaceChip(it.kind, it.id, it.title) }
        guesses = guessesFor(graph, note.text).take(GUESSES)
        sensitivePlaces = places.filter { graph.sensitivity.of(it.kind, it.id) }.toSet()
        if (rules.filing == Filing.SURE && graph.settings.get(Settings.aloneFile) != "off") {
            sure = rules.targets.mapNotNull { t -> places.firstOrNull { it.id == t.id } }.toSet()
        }
        val link = Urls.inText(note.text).singleOrNull()?.takeIf { canFollow(it) }
        _state.update {
            it.copy(filed = sure.takeIf { s -> s.isNotEmpty() }?.let { s -> "Filed under " + inWords(s.map { p -> p.title }) },
                about = about(note.text), notices = notices, sensitive = it.sensitive || note.sensitive,
                follow = link?.let { if (graph.connected()) FollowOffer.READY else FollowOffer.OFFLINE })
        }
        chips()
        // Set going before the sheet shows, so its four seconds start when it does.
        fade()
        _state.update { it.copy(loading = false) }
    }

    private fun trouble(words: String) {
        fade()
        _state.update { it.copy(loading = false, trouble = words) }
    }

    /** Where the note is now: where I put it, else where the rules are sure it goes. A tap on such a chip asks where instead. */
    private fun own(): Set<PlaceChip> = chosen ?: sure

    private fun chips() {
        val mine = chosen
        val shown = mine.orEmpty().filterNot { it in guesses } + guesses
        // Marked = where the note is. A first guess the rules aren't sure of isn't marked: nothing is there yet.
        _state.update { it.copy(chips = shown, chosen = own(), inSensitive = own().any { place -> place in sensitivePlaces }) }
    }

    private fun showFiling() = _state.update { it.copy(filing = FilingState(guesses, places, "", false, own())) }

    private fun filing(event: NoteEvent) {
        val open = _state.value.filing ?: return
        fun change(next: FilingState) = _state.update { it.copy(filing = next) }
        when (event) {
            is NoteEvent.ShowFiling -> if (!event.on) _state.update { it.copy(filing = null) }
            is NoteEvent.FileTo -> file(setOf(event.place))
            NoteEvent.FileNowhere -> file(emptySet())
            NoteEvent.FileTicked -> file(open.ticked)
            is NoteEvent.Another -> change(open.copy(another = event.on))
            is NoteEvent.Tick -> change(open.copy(ticked = if (event.on) open.ticked + event.place else open.ticked - event.place))
            is NoteEvent.Search -> change(open.copy(query = event.query, places = places.filter { it.title.contains(event.query.trim(), ignoreCase = true) }))
            else -> Unit
        }
    }

    /** I put the filing right: filed by me at once, and the note's own update is applied. */
    private fun file(to: Set<PlaceChip>) {
        chosen = to
        _state.update { it.copy(filing = null) }
        chips()
        inOrder {
            val projects = to.filter { it.kind == Kind.PROJECT }.map { it.id }
            val topics = to.filter { it.kind == Kind.TOPIC }.map { it.id }
            for (id in ids) {
                val text = graph.store.get(Tables.note, id)?.text ?: continue
                try {
                    val done = graph.runner.run(Action.FileNote(id, projects, topics, Filing.BY_ME, noteKind(text)))
                    _state.update { it.copy(filed = done.line) }
                } catch (e: CantDo) {
                    _state.update { it.copy(filed = e.message) }
                }
                graph.updateEffects.applyUpdate(id)
            }
        }
    }

    /** Follows the link instead of keeping it. The note goes to the bin only once the following worked. */
    private fun follow() {
        _state.update { it.copy(follow = null, followWhy = null) }
        inOrder {
            val link = Urls.inText(base).singleOrNull() ?: return@inOrder
            try {
                // My line goes into the note first, so it is in the bin with it and not dropped.
                saveLine()
                val done = graph.runner.run(Action.FollowSource(link))
                // Also what I typed while the feed was looked for.
                saveLine()
                ids.forEach { graph.runner.run(Action.Delete(Kind.NOTE, it)) }
                saved = false
                _state.update { it.copy(followed = done.line) }
                graph.readNew()
            } catch (e: CantDo) {
                _state.update { it.copy(follow = FollowOffer.READY, followWhy = e.message) }
            }
        }
    }

    /** "Make it a task": the note's first line, in the note's project, on the day my words name. The note stays. */
    private fun makeTask() = inOrder {
        saveLine()
        val line = noteLine() ?: return@inOrder
        val project = own().firstOrNull { it.kind == Kind.PROJECT }?.id
        taskId = if (line.mine) {
            addTyped(graph, line.text, emptyList(), { tried(it) }, project, noteId)
        } else {
            tried(Action.AddTask(line.text, projectId = project, fromKind = Kind.NOTE, fromId = noteId))?.ids?.firstOrNull()
        }
        showTask()
    }

    private fun moveTask(day: String) = inOrder {
        taskId?.let { tried(Action.EditTask(it, doOn = day)) }
        showTask()
    }

    /** "Look into it": nothing of a sensitive note is ever searched for. */
    private fun lookUp() = inOrder {
        saveLine()
        if (_state.value.sensitive || _state.value.inSensitive || ids.any { graph.sensitivity.of(Kind.NOTE, it) }) return@inOrder
        val line = noteLine() ?: return@inOrder
        val words = try { graph.runner.run(Action.LookUpOnce(line.text)).line } catch (e: CantDo) { e.message }
        _state.update { it.copy(looked = words) }
    }

    private suspend fun noteLine(): FirstLine? =
        if (saved) graph.store.get(Tables.note, noteId)?.let { firstLine(graph, it.text) } else null

    private suspend fun tried(action: Action): Outcome? = try { graph.runner.run(action) } catch (e: CantDo) { null }

    /** The task as it is now. Deleted meanwhile: the chip that makes one is back. */
    private suspend fun showTask() {
        val task = taskId?.let { graph.store.get(Tables.task, it) }
        if (task == null) taskId = null
        val day = task?.doOn ?: task?.dueOn
        // The chips stay as they were first shown, so the day from my words can be chosen again.
        _state.update { s -> s.copy(made = task?.let { MadeTask(s.made?.days ?: dayChips(graph.clock.today(), day), day) }) }
    }

    /** Joins my line below the note. Saving the same line twice changes nothing. */
    private suspend fun saveLine() {
        val line = _state.value.line.trim()
        if (!saved || line == kept) return
        val now = graph.store.get(Tables.note, target)?.text
        // Changed elsewhere meanwhile: the line goes below what is there now.
        if (now != null && now != joined(base, kept)) {
            base = now
            kept = ""
        }
        try {
            graph.runner.run(Action.EditNote(target, joined(base, line)))
            kept = line
        } catch (e: CantDo) {
            // The note is gone or full: the line becomes a note of its own rather than being lost.
            // Where the note was an old one, what I just sent goes with the line.
            val alone = if (target == noteId) line else joined(noteText(shared.text, shared.subject), line)
            if (line.isNotEmpty()) graph.runner.run(Action.AddNote(alone, origin = NoteOrigin.SHARED, id = Ids.from("share|$noteId|$line")))
        }
    }

    private fun joined(text: String, line: String) = listOf(text, line).filter { it.isNotEmpty() }.joinToString("\n")

    private fun close(open: Boolean = false) {
        if (closing) return
        closing = true
        fading?.cancel()
        inOrder {
            var lost: String? = null
            try {
                saveNew()
                saveLine()
                // Filed by me, so the filing job will not look at it: the tasks in it are picked up here.
                if (saved && chosen != null) for (id in ids) {
                    val text = graph.store.get(Tables.note, id)?.text ?: continue
                    graph.taskFromNote.run(id, taskLines(text))
                    graph.updateEffects.applyUpdate(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!e.phoneFull()) throw e
                // The sheet is gone by now: the activity says it on its way out.
                lost = FULL
            } finally {
                (ids + noteId).distinct().forEach { graph.smallJobs.release(it) }
                _state.update { it.copy(closed = true, lost = lost, opened = target.takeIf { open }) }
            }
        }
    }

    /** An untouched sheet closes by itself, never while TalkBack is on. */
    private fun fade() {
        viewModelScope.launch {
            if (touched || closing || talkBack()) return@launch
            fading = launch { delay(UNTOUCHED_MS); close() }
        }
    }

    private fun touch() {
        touched = true
        fading?.cancel()
    }

    private companion object {
        const val MAX_PHOTOS = 10
        const val GUESSES = 3
        const val UNTOUCHED_MS = 4_000L
        const val FULL = "Not saved. The phone is full."
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    }
}

/** The note's text for what was shared: a lone link gets the shared subject above it. */
internal fun noteText(text: String?, subject: String?): String {
    val body = text.orEmpty()
    val title = subject?.trim().orEmpty()
    if (body.isBlank()) return title
    val link = Urls.inText(body).singleOrNull()
    return if (link != null && link == body.trim() && title.isNotEmpty() && title != link) "$title\n$link" else body
}

/** The link, when what was sent is one link and nothing else but, perhaps, its title. */
internal fun loneLink(text: String?, subject: String?): String? {
    val title = subject?.trim().orEmpty()
    val body = text.orEmpty().trim().ifEmpty { title }
    val rest = if (body == title) body else body.removePrefix(title).trim()
    return Urls.inText(rest).singleOrNull()?.takeIf { it == rest }
}

/** "Printing guide · example.com/a": the first lines of the note, a link without its "https://". Null for photos alone. */
internal fun about(text: String): String? = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2)
    .map { it.replace(SCHEME, "") }.joinToString(" · ").takeIf { it.isNotEmpty() }

/** A channel, a podcast or a blog, told by its address alone, so it works without a connection. A single video or article isn't one. */
internal fun canFollow(link: String): Boolean {
    val address = Urls.canonical(link).removePrefix("https://")
    return FOLLOWABLE.any { it.containsMatchIn(address) }
}

private val SCHEME = Regex("^https?://(www\\.)?")

private val FOLLOWABLE = listOf(
    """^youtube\.com/(@[^/?]+|c/[^/?]+|user/[^/?]+|channel/[^/?]+)(/(videos|featured|streams|podcasts))?$""",
    """^youtube\.com/playlist\?(.*&)?list=""",
    """^youtube\.com/watch\?(.*&)?v=[\w-]{11}""",
    // A forum, a repository and any site's home page.
    """^news\.ycombinator\.com(/(news|newest|front|best)?)?$""",
    """^lobste\.rs(/(newest|t/[^/?]+))?$""",
    """^(stackoverflow\.com|[^/]+\.stackexchange\.com)/questions/tagged/[^/?]+$""",
    """^[^/]+/(latest|c/[^?]+)$""",
    """^github\.com/[^/?]+/[^/?]+$""",
    """^[^/?]+\.[^/?]+/?$""",
    """^open\.spotify\.com/(intl-[^/]+/)?show/""",
    """^podcasts\.apple\.com/.*/id\d+$""",
    """^medium\.com/@?[^/?]+$""",
    """^bsky\.app/profile/[^/?]+$""",
    """^[^/]+\.(substack\.com|blogspot\.com|wordpress\.com|medium\.com)$""",
    """^blog\.[^/]+$""",
    """^[^/]+/blog$""",
    """(/feed|/rss|\.rss|\.atom|/(atom|rss|feed|index)\.xml)$""",
).map { Regex(it) }

private fun Throwable.phoneFull(): Boolean = generateSequence(this) { it.cause }.any { e ->
    e is SQLiteFullException || listOf("ENOSPC", "No space left", "disk is full").any { e.message?.contains(it) == true }
}

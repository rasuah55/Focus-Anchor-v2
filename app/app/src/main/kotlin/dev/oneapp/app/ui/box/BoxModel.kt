package dev.oneapp.app.ui.box

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.log.ProjectDelete
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.status.settingsGroup
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.LineKind
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.search.settingsFor
import dev.oneapp.core.search.spotsFor
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.AnswerState
import dev.oneapp.data.BoxReply
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The box's model. here = the thing on the screen under the box, which "this" means and where a note or a task goes. line and photos are
 * what was half done when Android closed the app. one = a single earlier answer, shown on its own.
 */
class BoxModel(
    private val graph: AppGraph,
    private val here: Pair<Kind, String>?,
    line: String = "",
    photos: List<String> = emptyList(),
    menu: Boolean = false,
    private val one: String? = null,
    private val open: (Uri) -> InputStream? = { graph.context.contentResolver.openInputStream(it) },
) : ViewModel() {
    private val _state = MutableStateFlow(BoxState(line = line, menu = menu, photos = photos.map { BoxPhoto(it) }))
    val state: StateFlow<BoxState> = _state.asStateFlow()

    private var chosen: LineKind? = null
    /** The line the found rows belong to. */
    private var searched: String? = null
    private var placeTitle: String? = null
    private var looking: Job? = null
    private var reading: Job? = null
    private var fading: Job? = null
    private val limit = MutableStateFlow(SHOWN_ANSWERS)
    /** The answers the next line follows on from: the first of the thread and the last. */
    private var thread = emptyList<String>()
    /** The same, for a line that waits for "Go ahead". */
    private var pending = emptyList<String>()
    private var deleteSaid = ""

    init {
        viewModelScope.launch {
            placeTitle = here?.let { placeTitle(graph, it) }
            _state.update { it.copy(hint = it.adding?.hint ?: hintFor(placeTitle)) }
            if (one != null) showAnswer(one)
            _state.update { it.copy(photos = it.photos.map { p -> p.copy(picture = picture(p.name)) }) }
            read()
            find(0)
        }
        viewModelScope.launch {
            limit.collectLatest { most ->
                graph.db.appQueries().answers(if (most == SHOWN_ANSWERS) most + 1 else most).collect { turns ->
                    val rows = turns.take(most).map { Earlier(it.id, it.question, age(it.askedAt)) }
                    _state.update { it.copy(earlier = rows, moreEarlier = turns.size > most) }
                }
            }
        }
    }

    fun on(event: BoxEvent) {
        when (event) {
            is BoxEvent.Type -> type(event.text)
            BoxEvent.Go -> go()
            BoxEvent.Kinds -> _state.update { it.copy(kindsOpen = !it.kindsOpen) }
            is BoxEvent.Kind -> {
                chosen = event.kind
                _state.update { it.copy(kind = event.kind, kindsOpen = false) }
                read()
            }
            BoxEvent.Sensitive -> _state.update { it.copy(sensitive = !it.sensitive) }
            BoxEvent.Plus -> _state.update { it.copy(menu = !it.menu) }
            is BoxEvent.Add -> add(event.what)
            BoxEvent.TakePhoto, BoxEvent.ChoosePhotos, is BoxEvent.Open -> Unit      // the screen's host does these
            is BoxEvent.RemovePhoto -> {
                _state.update { it.copy(photos = it.photos.filterNot { p -> p.name == event.name }) }
                read()
            }
            is BoxEvent.Yes -> (_state.value.card as? BoxCard.Check)?.let { c -> busy { show(graph.assistant.confirm(c.id, event.yes), c.said) } }
            is BoxEvent.Pick -> (_state.value.card as? BoxCard.Which)?.let { c -> busy { show(graph.assistant.pick(c.asked, event.choice), c.asked.line) } }
            is BoxEvent.UndoResult -> busy { undoResult(event.logId) }
            BoxEvent.MoreFound -> { wanted += FOUND_PAGE; find(0) }
            BoxEvent.Undo -> _state.value.undo?.logId?.let { id -> busy { say(graph.runner.run(Action.UndoEntry(id)).line, null) } }
            // A second tap while the first is being saved would make a second note.
            BoxEvent.SaveAsNote -> if (!_state.value.busy) busy { saveAsNote() }
            is BoxEvent.ShowAnswer -> busy { showAnswer(event.turnId) }
            BoxEvent.AllAnswers -> limit.value = EVERY_ANSWER
            is BoxEvent.SaveAnswer -> busy {
                val out = graph.runner.run(Action.SaveAnswer(event.turnId))
                say(if (out.logId == null) out.line else "Saved as a note", out.logId)
            }
            is BoxEvent.DeleteAnswer -> busy {
                val out = graph.runner.run(Action.Delete(Kind.CHAT_TURN, event.turnId))
                _state.update { it.copy(card = null) }
                say(out.line, out.logId)
            }
            is BoxEvent.LookUp -> busy { say(graph.runner.run(Action.LookUpOnce(event.question)).line, null) }
            is BoxEvent.Allow -> (_state.value.card as? BoxCard.AskSensitive)?.let { c -> busy { answer(c.line, event.yes, pending) } }
            BoxEvent.NewQuestion -> {
                thread = emptyList()
                _state.update { it.copy(card = null) }
            }
            is BoxEvent.Relieve -> if (!_state.value.busy) busy { relieve(event.relief) }
            is BoxEvent.SetDeleteNotes -> _state.update { it.copy(delete = it.delete?.copy(deleteNotes = event.on)) }
            BoxEvent.CancelDelete -> _state.update { it.copy(delete = null) }
            BoxEvent.ConfirmDelete -> _state.value.delete?.let { sheet ->
                _state.update { it.copy(delete = null) }
                busy { delete(sheet) }
            }
            BoxEvent.Went -> _state.update { it.copy(go = null) }
            is BoxEvent.PlanClosed -> {
                _state.update { it.copy(plan = null) }
                event.undo?.let { say(it.line, it.logId) }
            }
            BoxEvent.Leave -> leave()
        }
    }

    private fun add(what: Adding?) {
        chosen = null
        _state.update { it.copy(adding = what, menu = false, kindsOpen = false, hint = what?.hint ?: hintFor(placeTitle), found = emptyList(), total = 0, nothing = false) }
        read()
        find(0)
    }

    /** The line as the rules read it: with what I picked under + in front. */
    private fun asked(s: BoxState) = s.adding?.start.orEmpty() + s.line.trim()

    /** Photos from the picker or the camera: kept at once, saved with the note. */
    fun add(uris: List<Uri>) = busy {
        val room = MOST_PHOTOS - _state.value.photos.size
        var unread = false
        for (uri in uris.take(room)) {
            val name = keep(uri)
            if (name == null) unread = true
            else if (_state.value.photos.none { it.name == name }) {
                val drawn = picture(name)
                _state.update { it.copy(photos = it.photos + BoxPhoto(name, drawn)) }
            }
        }
        if (uris.size > room) say("I kept the first 10 photos.", null)
        if (unread) say("Couldn't read that photo. The rest is saved.", null)
        read()
    }

    fun cameraMissing() = say("There's no camera app to take it with.", null)

    private fun type(text: String) {
        if (text.isBlank()) chosen = null
        _state.update { it.copy(line = text, kindsOpen = false, card = it.card.takeUnless { c -> c is BoxCard.Cant }, nothing = false) }
        read()
        find(PAUSE_MS)
    }

    /** The chips under my line: what it is taken for, where it would go and on which day. */
    private fun read() {
        reading?.cancel()
        reading = viewModelScope.launch {
            val now = _state.value
            val photos = now.photos.isNotEmpty()
            val routed = if (photos || now.line.isBlank()) null else graph.assistant.preview(asked(now), here, if (now.adding == Adding.NOTE) LineKind.NOTE else chosen)
            // "more" under an answer is asked, not kept.
            val more = now.card is BoxCard.Answer && chosen == null && MORE.matches(now.line.trim())
            val kind = when {
                photos -> LineKind.NOTE
                more -> LineKind.QUESTION
                else -> routed?.kind
            }
            val day = routed?.actions?.filterIsInstance<Action.AddTask>()?.firstOrNull()?.let { t ->
                val day = t.dueOn?.let { "by ${dayWords(it)}" } ?: t.doOn?.let(::dayWords)
                if (day != null && t.dueAt != null) "$day at ${t.dueAt}" else day
            } ?: routed?.actions?.filterIsInstance<Action.SetReminder>()?.firstOrNull()?.let { r ->
                val at = Instant.ofEpochMilli(r.at).atZone(graph.clock.zone())
                "${dayWords(at.toLocalDate().toString())} at ${at.format(TIME)}"
            }
            val task = routed?.actions?.filterIsInstance<Action.AddTask>()?.firstOrNull()
            // A task goes to a project: the one it names, else the one on screen. A topic holds no tasks.
            val place = when (kind) {
                LineKind.NOTE, LineKind.LINK -> placeTitle
                LineKind.TASK -> task?.projectId?.let { id -> if (id == here?.second) placeTitle else placeTitle?.let { graph.store.get(Tables.project, id)?.title } }
                else -> null
            }
            _state.update {
                it.copy(kind = kind, place = place, day = day?.replaceFirstChar(Char::uppercase), nothing = nothing(kind, it.line, it.found))
            }
        }
    }

    /** As I type: what of mine holds these words. */
    private fun find(pause: Long) {
        looking?.cancel()
        looking = viewModelScope.launch {
            delay(pause)
            // Something new is being added: nothing is looked for.
            if (_state.value.adding != null) return@launch
            val line = _state.value.line.trim()
            val words = line.replace(SEARCH_START, "")
            // A new line starts at the first page again.
            if (line != searched) wanted = FOUND_PAGE
            val finds = if (words.isBlank()) null else graph.searchBook.page(words, wanted)
            val things = if (finds == null) emptyList() else foundGroups(graph, words, finds.hits)
            // Screens and settings that the line may mean: their rows are on top.
            val places = spotsFor(words).map { FoundRow(it.title, null, null, routeOf(it, graph.clock.today())) } +
                settingsFor(words).map { FoundRow(it.label, null, null, if (it.where == Where.FINE) Route.FineTuning else Route.LogStatus(settingsGroup(it.key))) }
            val spot = FoundGroup(GO_TO, places).takeIf { places.isNotEmpty() }
            val found = listOfNotNull(spot) + things
            if (_state.value.line.trim() != line) return@launch
            searched = line
            _state.update { it.copy(found = found, total = finds?.total ?: 0, nothing = nothing(it.kind, it.line, found)) }
        }
    }

    /** How many finds the list shows at most; Show more raises it. */
    private var wanted = FOUND_PAGE

    /** A search that has been run for this very line and found none. */
    private fun nothing(kind: LineKind?, line: String, found: List<FoundGroup>) =
        kind == LineKind.SEARCH && found.isEmpty() && line.isNotBlank() && searched == line.trim()

    private fun go() {
        val now = _state.value
        if (now.busy || (now.line.isBlank() && now.photos.isEmpty())) return
        leaveCheck()
        looking?.cancel()
        val shown = (now.card as? BoxCard.Answer)?.takeIf { it.follows }
        busy {
            if (now.photos.isNotEmpty()) return@busy savePhotos()
            // Picked under +, so it says nothing about these words another time.
            if (now.adding == Adding.NOTE) return@busy saveNote(now)
            if (now.adding != null) return@busy show(graph.assistant.submit(asked(now), here), now.line.trim())
            if (shown != null && chosen == null && followsOn(now.line.trim())) {
                return@busy answer(now.line.trim(), null, thread.takeIf { shown.turnId in it } ?: listOf(shown.turnId))
            }
            val kept = now.sensitive && (now.kind == LineKind.NOTE || now.kind == LineKind.LINK)
            show(graph.assistant.submit(now.line, here, chosen, kept), now.line.trim())
        }
    }

    /** A question under an answer is asked together with it. Anything else is what it always is. */
    private suspend fun followsOn(line: String): Boolean =
        MORE.matches(line) || graph.assistant.preview(line, here).let { it.kind == LineKind.QUESTION && it.about == null }

    private suspend fun show(reply: BoxReply, said: String) {
        when (reply) {
            is BoxReply.Saved -> {
                clear(null)
                say(reply.outcome.line, reply.outcome.logId)
            }
            is BoxReply.Did -> did(reply, said)
            is BoxReply.Confirm -> clear(BoxCard.Check(reply.id, reply.question, reply.yes, reply.no, reply.say, said))
            is BoxReply.Choose -> clear(BoxCard.Which(reply))
            is BoxReply.Listed -> clear(BoxCard.Listed(reply.answer.title,
                reply.answer.rows.map { FoundRow(it.title, it.line, null, opens(graph, it.kind, it.id)) }, reply.answer.empty))
            is BoxReply.Help -> clear(BoxCard.Help(reply.groups))
            is BoxReply.TooMuch -> clear(BoxCard.Less(listOfNotNull(
                LessChoice(Relief.DIGEST, "Fewer things in the digest (top 3)"),
                LessChoice(Relief.TODAY, "Only what's next on Today"),
                reply.unread.takeIf { it.isNotEmpty() }?.let { LessChoice(Relief.PAUSE, "Pause what I haven't read for a month", it.joinToString(", ")) },
            )))
            is BoxReply.Go -> {
                clear(null)
                val to = reply.spot?.let { routeOf(it, graph.clock.today()) } ?: reply.thing?.let { routeTo(it.first, it.second) }
                _state.update { it.copy(go = to) }
            }
            is BoxReply.DeleteProject -> {
                clear(null)
                deleteSaid = said
                val notes = graph.db.projectQueries().notes(reply.projectId).map { it.id }
                val only = notes.filter { graph.db.logQueries().otherPlaces(it, reply.projectId) == 0 }
                _state.update { it.copy(delete = ProjectDelete(reply.projectId, reply.title, notes.size, only, deleteNotes = false)) }
            }
            is BoxReply.Answer -> if (reply.kind == LineKind.QUESTION) answer(reply.line, null) else {
                _state.update { it.copy(card = null) }
                find(0)
            }
            is BoxReply.Cant -> {
                // Without AI: what was found, and a way to keep the line after all.
                val keep = reply.found.isNotEmpty() || reply.message.startsWith(NO_THOUGHT)
                val found = foundGroups(graph, said, reply.found)
                _state.update { it.copy(card = BoxCard.Cant(reply.message, said.takeIf { keep }), found = found, total = 0) }
            }
        }
    }

    private suspend fun did(reply: BoxReply.Did, said: String) {
        val words = reply.recentlyDeleted
        val card = when {
            words != null -> BoxCard.Deleted(words)
            reply.results.isEmpty() && reply.say.isEmpty() -> null
            else -> BoxCard.Done(
                reply.results.map { DoneLine(it.line, said, it.logId) }, reply.say,
                reply.results.flatMap { it.ids }.filter { it.startsWith("post:") },
            )
        }
        clear(card)
        val planned = planned(reply.results)
        if (planned != null) _state.update { it.copy(plan = planned, plans = it.plans + 1) }
    }

    private suspend fun planned(results: List<Outcome>) =
        results.flatMap { it.ids }.firstNotNullOfOrNull { id -> graph.store.get(Tables.topic, id)?.takeIf { it.state == TopicState.PLANNED } }

    /** An empty field again, with what came of the line above it. */
    private fun clear(card: BoxCard?) {
        chosen = null
        looking?.cancel()
        reading?.cancel()
        _state.update {
            it.copy(line = "", kind = null, place = null, day = null, sensitive = false, kindsOpen = false, menu = false, adding = null, hint = hintFor(placeTitle), photos = emptyList(),
                found = emptyList(), nothing = false, card = card)
        }
    }

    private suspend fun answer(line: String, allow: Boolean?, after: List<String> = emptyList()) {
        pending = after
        when (val got = graph.answers.answer(line, here, allow, after)) {
            AnswerState.AskSensitive -> clear(BoxCard.AskSensitive(line))
            is AnswerState.Shown -> {
                val turn = graph.store.get(Tables.chatTurn, got.turnId) ?: return
                thread = (after.take(1) + got.turnId).distinct()
                clear(answerCard(graph, turn, got).copy(follows = true).also { _state.update { it.copy(connected = graph.connected()) } })
            }
        }
    }

    private suspend fun showAnswer(turnId: String) {
        val turn = graph.store.get(Tables.chatTurn, turnId) ?: return say("That answer is gone.", null)
        thread = listOf(turnId)
        val card = answerCard(graph, turn, null).copy(follows = one == null)
        _state.update { it.copy(card = card, connected = graph.connected()) }
    }

    private fun under() = Action.AddNote("", projectId = here?.second?.takeIf { here.first == Kind.PROJECT }, topicId = here?.second?.takeIf { here.first == Kind.TOPIC })

    private suspend fun saveAsNote() {
        val line = (_state.value.card as? BoxCard.Cant)?.saveLine ?: _state.value.line
        if (line.isBlank()) return
        // Added straight away: going through the box's rules would remember "Note" as my correction of this wording.
        val out = graph.runner.run(under().copy(text = line.trim()))
        clear(null)
        say(out.line, out.logId)
    }

    private suspend fun saveNote(now: BoxState) {
        val text = now.line.trim()
        val out = graph.runner.run(under().copy(text = text, url = Urls.inText(text).firstOrNull(), sensitive = now.sensitive))
        clear(null)
        say(out.line, out.logId)
    }

    private suspend fun savePhotos() {
        val now = _state.value
        val out = graph.runner.run(under().copy(text = now.line.trim(), photoShas = now.photos.map { it.name }, sensitive = now.sensitive))
        clear(null)
        say(out.line, out.logId)
    }

    private suspend fun undoResult(logId: String) {
        val also = (_state.value.card as? BoxCard.Done)?.results?.firstOrNull { it.logId == logId }?.also.orEmpty()
        val out = graph.runner.run(Action.UndoEntry(logId))
        also.asReversed().forEach { graph.runner.run(Action.UndoEntry(it)) }
        fun undone(line: DoneLine) = if (line.logId == logId) line.copy(line = out.line, logId = null) else line
        _state.update { s ->
            when (val card = s.card) {
                is BoxCard.Done -> s.copy(card = card.copy(results = card.results.map(::undone)))
                is BoxCard.Less -> s.copy(card = card.copy(choices = card.choices.map { it.copy(done = it.done?.let(::undone)) }))
                else -> s
            }
        }
    }

    /** One tap, one change, with its own Undo under it. */
    private suspend fun relieve(relief: Relief) {
        val out = when (relief) {
            Relief.DIGEST -> graph.runner.run(Action.ChangeSetting(Settings.digestTop.key, "3"))
            Relief.TODAY -> graph.runner.run(Action.ChangeSetting(Settings.todayBlocks.key, Json.encodeToString(ListSerializer(String.serializer()), listOf("next"))))
            Relief.PAUSE -> graph.assistant.pauseUnread()
        }
        _state.update { s ->
            val card = s.card as? BoxCard.Less ?: return@update s
            s.copy(card = card.copy(choices = card.choices.map { if (it.relief == relief) it.copy(done = DoneLine(out.line, "", out.logId)) else it }))
        }
    }

    /** The sheet's yes: the project, and with the switch on its notes that are nowhere else. */
    private suspend fun delete(sheet: ProjectDelete) {
        val gone = graph.runner.run(Action.Delete(Kind.PROJECT, sheet.projectId))
        val notes = if (sheet.deleteNotes) sheet.onlyHere.mapNotNull { graph.runner.run(Action.Delete(Kind.NOTE, it)).logId } else emptyList()
        _state.update { it.copy(card = BoxCard.Done(listOf(DoneLine(gone.line, deleteSaid, gone.logId, notes)), emptyList())) }
    }

    /** A check I walk away from waits with the other questions; what a command said is over. */
    private fun leave() {
        leaveCheck()
        _state.update {
            val over = it.card is BoxCard.Done || it.card is BoxCard.Cant || it.card is BoxCard.Which || it.card is BoxCard.Deleted ||
                it.card is BoxCard.Listed || it.card is BoxCard.Help || it.card is BoxCard.Less
            it.copy(card = it.card.takeUnless { over }, menu = false, kindsOpen = false, undo = null, delete = null, go = null,
                adding = it.adding.takeIf { _ -> it.line.isNotBlank() }, hint = if (it.line.isNotBlank()) it.hint else hintFor(placeTitle))
        }
    }

    private fun leaveCheck() {
        val check = _state.value.card as? BoxCard.Check ?: return
        _state.update { it.copy(card = null) }
        viewModelScope.launch { graph.assistant.leave(check.id) }
    }

    /** One thing at a time: the button is off while a line runs. */
    private fun busy(block: suspend () -> Unit): Job {
        _state.update { it.copy(busy = true) }
        return viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CantDo) {
                say(e.message.orEmpty(), null)
            } catch (e: Exception) {
                say("That didn't work. Nothing was lost.", null)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun say(line: String, logId: String?) {
        _state.update { it.copy(undo = UndoState(line, logId)) }
        fading?.cancel()
        fading = viewModelScope.launch {
            delay(UNDO_MS)
            _state.update { it.copy(undo = null) }
        }
    }

    /** Only what Android hands over properly: a file address could point at this app's own files. */
    private suspend fun keep(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val input = if (uri.scheme == "content") open(uri) else null
            val name = input?.let { graph.photoFiles.keep(it) }?.let { "${it.sha}.${it.ext}" }
            // The camera's copy has done its work.
            if (uri.authority == "${graph.context.packageName}.photos") graph.context.contentResolver.delete(uri, null, null)
            name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** A small picture of a kept photo; one that can't be drawn is still saved. */
    private suspend fun picture(name: String) = withContext(Dispatchers.IO) { runCatching { drawn(name) }.getOrNull() }

    private fun drawn(name: String): ImageBitmap? {
        val file = File(graph.context.filesDir, "photos/$name")
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= THUMB_PIXELS) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    private fun age(at: Long) = ageWords(at, graph.clock.now(), graph.clock.zone())

    private fun dayWords(iso: String): String {
        val day = LocalDate.parse(iso)
        val today = graph.clock.today()
        return when (day) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> day.format(if (day.year == today.year) DAY else DAY_YEAR)
        }
    }

    private companion object {
        const val SHOWN_ANSWERS = 10
        const val EVERY_ANSWER = 100_000
        const val MOST_PHOTOS = 10
        const val THUMB_PIXELS = 300
        const val PAUSE_MS = 150L
        const val FOUND_PAGE = 50
        const val UNDO_MS = 6_000L
        const val NO_THOUGHT = "I can't think that through right now"
        val MORE = Regex("""^(?:more|tell me more|why|go on)[\s.!?]*$""", RegexOption.IGNORE_CASE)
        val SEARCH_START = Regex("""^(find|search|show me|look for)\s+""", RegexOption.IGNORE_CASE)
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    }
}

package dev.oneapp.app.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.Answers
import dev.oneapp.app.ui.parts.answersFor
import dev.oneapp.core.model.Tables
import dev.oneapp.core.search.searchEntryOf
import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.asks.Waiting
import dev.oneapp.core.asks.WaitingGroup
import dev.oneapp.core.log.Diary
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.Undo
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.action.CantDo
import dev.oneapp.core.today
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The chips above the diary: All, or one of who did it. */
enum class LogFilter(val label: String, val by: By?) { ALL("All", null), MINE("Mine", By.ME), BY_APP("By the app", By.APP), IN_APP_AI("In-app AI", By.AI) }

/** One line of the diary: its words, why, who when not me, and what Undo does. ids = the entries it covers, newest first. */
data class DiaryLine(val text: String, val why: String?, val by: String?, val canUndo: Boolean, val never: Boolean, val done: Boolean, val ids: List<String>, val group: Boolean)
data class DiaryDayBlock(val title: String, val lines: List<DiaryLine>)

/** A thing deleted and still in the bin. */
data class DeletedLine(val logId: String, val kind: Kind, val id: String, val name: String, val muted: String)

/** The project sheet: what goes with the project, and whether its own notes go too. */
data class ProjectDelete(val projectId: String, val title: String, val notes: Int, val onlyHere: List<String>, val deleteNotes: Boolean)

/** One question or one list of questions of a kind. items: one each, or the links of one project. */
data class WaitingItem(val id: String, val title: String, val why: String?, val answers: Answers? = null, val taskId: String? = null)
data class WaitingGroupView(val kind: AskKind, val headline: String, val items: List<WaitingItem>, val yes: String, val no: String, val yesToAll: Boolean)
data class WaitingState(val shown: List<WaitingGroupView> = emptyList(), val folded: List<WaitingGroupView> = emptyList())

data class LogState(
    val loading: Boolean = true,
    val search: String = "",
    val filter: LogFilter = LogFilter.ALL,
    val days: List<DiaryDayBlock> = emptyList(),
    val deleted: List<DeletedLine> = emptyList(),
    val projectDelete: ProjectDelete? = null,
    val waiting: WaitingState = WaitingState(),
    /** There are older entries than the ones shown. */
    val more: Boolean = false,
    /** Why the last tap did nothing, for a few seconds. */
    val said: String? = null,
)

sealed interface LogEvent {
    data class Search(val text: String) : LogEvent
    data class Filter(val filter: LogFilter) : LogEvent
    data class UndoLine(val ids: List<String>) : LogEvent
    data class BringBack(val kind: Kind, val id: String) : LogEvent
    data class AskDeleteProject(val projectId: String, val title: String) : LogEvent
    data class SetDeleteNotes(val on: Boolean) : LogEvent
    data object ConfirmDeleteProject : LogEvent
    data object CancelDeleteProject : LogEvent
    data class Answer(val ids: List<String>, val yes: Boolean) : LogEvent
    data object ShowOlder : LogEvent
    /** A slipping question's "Make it smaller" and "Pick a day" go on at the task. */
    data class OpenTask(val taskId: String) : LogEvent
}

/** The Log and status blocks: the diary, what was deleted, and the questions that wait. It reads and sends; it decides nothing. */
class LogModel(private val graph: AppGraph) : ViewModel() {
    private val clock: AppClock get() = graph.clock
    private val query = MutableStateFlow(Query())
    private val projectDelete = MutableStateFlow<ProjectDelete?>(null)
    private val said = MutableStateFlow<String?>(null)
    private var fading: Job? = null

    private data class Query(val search: String = "", val filter: LogFilter = LogFilter.ALL, val limit: Int = LIMIT)

    private val diary: Flow<Pair<List<DiaryDayBlock>, Boolean>> = query.flatMapLatest { q ->
        graph.db.logQueries().page(q.search, q.filter.by, q.limit).map { days(it) to (it.size >= q.limit) }
    }

    private val deleted: Flow<List<DeletedLine>> = graph.settings.flow(Settings.binDays).flatMapLatest { days ->
        graph.db.logQueries().deleted(clock.now() - days * DAY_MS).map { entries -> entries.distinctBy { it.aboutId }.mapNotNull { deletedLine(it) } }
    }

    private val waiting: Flow<WaitingState> = combine(
        graph.db.waitingQueries().asks(), graph.db.waitingQueries().links(), graph.settings.flow(Settings.asksShown),
    ) { asks, links, shown -> waitingOf(asks, links, shown) }

    private data class Content(val diary: Pair<List<DiaryDayBlock>, Boolean>, val deleted: List<DeletedLine>, val waiting: WaitingState)

    private val content = combine(diary, deleted, waiting) { d, del, w -> Content(d, del, w) }

    val state: StateFlow<LogState> = combine(content, projectDelete, query, said) { c, pd, q, words ->
        LogState(false, q.search, q.filter, c.diary.first, c.deleted, pd, c.waiting, c.diary.second, words)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogState())

    fun on(event: LogEvent) {
        when (event) {
            is LogEvent.Search -> query.value = Query(event.text, query.value.filter)
            is LogEvent.Filter -> query.value = Query(query.value.search, event.filter)
            LogEvent.ShowOlder -> query.value = query.value.copy(limit = query.value.limit + LIMIT)
            is LogEvent.UndoLine -> act { event.ids.forEach { graph.runner.run(Action.UndoEntry(it)) } }
            is LogEvent.BringBack -> act { graph.runner.run(Action.BringBack(event.kind, event.id)) }
            is LogEvent.AskDeleteProject -> viewModelScope.launch {
                val notes = graph.db.projectQueries().notes(event.projectId).map { it.id }
                val only = notes.filter { graph.db.logQueries().otherPlaces(it, event.projectId) == 0 }
                projectDelete.value = ProjectDelete(event.projectId, event.title, notes.size, only, deleteNotes = false)
            }
            is LogEvent.SetDeleteNotes -> projectDelete.value = projectDelete.value?.copy(deleteNotes = event.on)
            LogEvent.CancelDeleteProject -> projectDelete.value = null
            LogEvent.ConfirmDeleteProject -> act {
                val sheet = projectDelete.value ?: return@act
                projectDelete.value = null
                graph.runner.run(Action.Delete(Kind.PROJECT, sheet.projectId))
                if (sheet.deleteNotes) sheet.onlyHere.forEach { graph.runner.run(Action.Delete(Kind.NOTE, it)) }
            }
            // The line also carries a refusal ("That task is gone."), which fades the question instead of throwing.
            is LogEvent.Answer -> act { say(graph.runner.run(Action.AnswerAsk(event.ids, event.yes)).line) }
            is LogEvent.OpenTask -> {}   // the screen goes there
        }
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CantDo) {
                say(e.message)
            }
        }
    }

    private fun say(line: String?) {
        said.value = line
        fading?.cancel()
        fading = viewModelScope.launch { delay(6_000); said.value = null }
    }

    private fun days(entries: List<LogEntry>): List<DiaryDayBlock> = Diary.days(entries, clock.zone()).map { day ->
        DiaryDayBlock(dayTitle(day.day), day.rows.map { row ->
            val first = row.entries.first()
            DiaryLine(row.line, first.why, byWords(first.by),
                canUndo = row.canUndo, never = !row.canUndo && row.entries.any { it.undo == Undo.NEVER },
                done = row.entries.all { it.undo == Undo.DONE }, ids = row.entries.map { it.id }, group = row.entries.size > 1)
        })
    }

    private fun dayTitle(day: LocalDate): String {
        val today = clock.today()
        return when (day) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", Locale.ENGLISH))
        }
    }

    private fun byWords(by: By): String? = when (by) {
        By.ME -> null
        By.APP -> "by the app"
        By.AI -> "in-app AI"
    }

    private suspend fun deletedLine(e: LogEntry): DeletedLine? {
        val kind = e.aboutKind ?: return null
        val id = e.aboutId ?: return null
        val name = graph.store.any(Tables.of(kind), id)?.let { searchEntryOf(it)?.title }?.takeIf { it.isNotBlank() } ?: e.did
        return DeletedLine(e.id, kind, id, name, "Deleted ${ageWords(e.at, clock.now(), clock.zone())}")
    }

    private fun waitingOf(asks: List<Ask>, links: List<Link>, shown: Int): WaitingState {
        val w = Waiting.group(asks, links, shown)
        fun view(g: WaitingGroup): WaitingGroupView {
            val items = g.ids.map { id ->
                val ask = asks.firstOrNull { it.id == id }
                // The words come from the one place that knows them: what a yes runs differs within a kind.
                if (ask == null) WaitingItem(id, "A suggested link", null, Answers("Link", "Not this"))
                else WaitingItem(id, ask.title, ask.why, answersFor(ask), ask.aboutId.takeIf { ask.aboutKind == Kind.TASK })
            }
            val words = items.first().answers!!
            val n = items.size
            val headline = when {
                g.kind == AskKind.LINK && n == 1 -> "One link is waiting for a yes"
                g.kind == AskKind.LINK -> "${word(n)} links are waiting for a yes"
                n == 1 -> items[0].title
                else -> "${word(n)} questions are waiting for a yes"
            }
            // Never for a delete, and not for a slipping task, where yes lets it go.
            val all = n > 1 && g.kind != AskKind.AI_CHECK && g.kind != AskKind.SLIPPING_TASK
            return WaitingGroupView(g.kind, headline.replaceFirstChar { it.uppercase() }, items, words.yes, words.no, yesToAll = all)
        }
        return WaitingState(w.shown.map(::view), w.folded.map(::view))
    }

    private fun word(n: Int): String = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine").getOrNull(n) ?: n.toString()

    companion object {
        /** The diary shows this many, and this many more on each Show older. */
        const val LIMIT = 50
    }
}

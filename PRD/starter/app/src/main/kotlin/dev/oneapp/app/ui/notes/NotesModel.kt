package dev.oneapp.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Filing
import dev.oneapp.core.model.Kind
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.NoteRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything the screen shows, ready to draw: words are made here, not in the composable. */
data class NotesState(val loading: Boolean = true, val months: List<NoteMonth> = emptyList(), val unsureOnly: Boolean = false, val more: Boolean = false, val undo: UndoState? = null)
data class NoteMonth(val name: String, val notes: List<NoteItem>)
data class NoteItem(val id: String, val line: String, val muted: String, val unsure: Boolean)
data class UndoState(val line: String, val logId: String?)

sealed interface NotesEvent {
    data class ShowUnsure(val on: Boolean) : NotesEvent
    data class Delete(val id: String) : NotesEvent
    data object Undo : NotesEvent
    data object ReachedEnd : NotesEvent
}

/** The example for every screen's model: one StateFlow out, one on(event) in. It never writes by itself; it runs actions. */
class NotesModel(private val graph: AppGraph) : ViewModel() {
    private val unsure = MutableStateFlow(false)
    private val pages = MutableStateFlow(1)
    private val undo = MutableStateFlow<UndoState?>(null)
    private var fading: Job? = null

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val rows = combine(unsure, pages) { u, p -> u to p * PAGE }.flatMapLatest { (u, limit) -> graph.db.noteQueries().list(u, limit) }

    val state: StateFlow<NotesState> = combine(rows, unsure, pages, undo) { rows, u, p, undo -> NotesState(false, months(rows), u, rows.size == p * PAGE, undo) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesState())

    fun on(event: NotesEvent) {
        when (event) {
            is NotesEvent.ShowUnsure -> { pages.value = 1; unsure.value = event.on }
            is NotesEvent.Delete -> run(Action.Delete(Kind.NOTE, event.id))
            NotesEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it)) }
            NotesEvent.ReachedEnd -> if (state.value.more) pages.value++
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            val line = try { graph.runner.run(action).let { UndoState(it.line, it.logId) } } catch (e: CantDo) { UndoState(e.message!!, null) }
            undo.value = line
            fading?.cancel()
            fading = launch { delay(6_000); undo.value = null }
        }
    }

    private fun months(rows: List<NoteRow>) = rows.groupBy { graph.clock.dayOf(it.createdAt).format(MONTH) }.map { (name, notes) -> NoteMonth(name, notes.map(::item)) }

    private fun item(n: NoteRow) = NoteItem(n.id, line = (n.title ?: n.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ') ?: "A photo").take(140),
        muted = listOfNotNull(n.places ?: "Not filed anywhere", ageWords(n.createdAt, graph.clock.now(), graph.clock.zone())).joinToString(" · "), unsure = n.filing == Filing.UNSURE)

    private companion object { const val PAGE = 50; val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH) }
}

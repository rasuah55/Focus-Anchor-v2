package dev.oneapp.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Filing
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.query.NoteRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything the screen shows, ready to draw: words are made here, not in the composable. */
data class NotesState(val loading: Boolean = true, val months: List<NoteMonth> = emptyList(), val unsureOnly: Boolean = false, val more: Boolean = false,
    /** What I'm looking for; null = no search field. */
    val search: String? = null)
data class NoteMonth(val name: String, val notes: List<NoteItem>)
data class NoteItem(val id: String, val line: String, val muted: String, val unsure: Boolean)

sealed interface NotesEvent {
    data class ShowUnsure(val on: Boolean) : NotesEvent
    /** A tap on a row: the screen's host goes to the note. */
    data class Open(val id: String) : NotesEvent
    data object ReachedEnd : NotesEvent
    data class Search(val text: String) : NotesEvent
}

/** The example for every screen's model: one StateFlow out, one on(event) in. It never writes. */
class NotesModel(private val graph: AppGraph, find: String? = null) : ViewModel() {
    private val search = MutableStateFlow(find)
    private val unsure = MutableStateFlow(false)
    private val pages = MutableStateFlow(1)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val rows = combine(unsure, pages, search) { u, p, s -> Triple(u, p * PAGE, s.orEmpty().trim()) }
        .flatMapLatest { (u, limit, words) -> graph.db.noteQueries().list(u, limit, words) }

    val state: StateFlow<NotesState> = combine(rows, unsure, pages, search) { rows, u, p, s -> NotesState(false, months(rows), u, rows.size == p * PAGE, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesState(search = find))

    fun on(event: NotesEvent) {
        when (event) {
            is NotesEvent.ShowUnsure -> { pages.value = 1; unsure.value = event.on }
            is NotesEvent.Open -> Unit
            is NotesEvent.Search -> { pages.value = 1; search.value = event.text }
            NotesEvent.ReachedEnd -> if (state.value.more) pages.value++
        }
    }

    /** "January", with the year only when it isn't this one. */
    private fun months(rows: List<NoteRow>) = rows.groupBy {
        val day = graph.clock.dayOf(it.createdAt)
        day.format(if (day.year == graph.clock.today().year) MONTH else MONTH_YEAR)
    }.map { (name, notes) -> NoteMonth(name, notes.map(::item)) }

    private fun item(n: NoteRow) = NoteItem(n.id, line = (n.title ?: n.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ') ?: "A photo").take(140),
        muted = listOfNotNull(n.places ?: "Not filed", ageWords(n.createdAt, graph.clock.now(), graph.clock.zone())).joinToString(" · "), unsure = n.filing == Filing.UNSURE)

    private companion object { const val PAGE = 50; val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH); val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH) }
}

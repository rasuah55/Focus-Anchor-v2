package dev.oneapp.app.ui.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.Past
import dev.oneapp.core.projects.Similar
import dev.oneapp.data.action.linkId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What one other project taught, three lines at most over all of them. linked = this project learns from it already. */
data class Taught(val projectId: String, val project: String, val lines: List<String>, val linked: Boolean)

/** watch = the offer of a watch shows. plan = the planned watch whose sheet is open; plans counts the sheets opened. */
data class OffersState(
    val watch: Boolean = false, val taught: List<Taught> = emptyList(), val plan: Topic? = null, val plans: Int = 0, val undo: UndoState? = null,
)

sealed interface OffersEvent {
    data object OpenWatch : OffersEvent
    data class PlanClosed(val undo: UndoState?) : OffersEvent
    data class LearnFrom(val projectId: String) : OffersEvent
    data object Undo : OffersEvent
}

private const val OFFERED_DAYS = 14L

/** The offers of a project's page (P1.1), for 14 days after it is made or woken: a watch (I1.1) and what other projects taught (X2.1). */
class OffersModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val acts = Undoing(viewModelScope) { graph.runner.run(it) }
    private val sheet = MutableStateFlow(OffersState())

    val state: StateFlow<OffersState> = combine(graph.store.changed.onSubscription { emit(emptySet()) }.map { build() }, sheet, acts.line) { s, open, u ->
        s.copy(plan = open.plan, plans = open.plans, undo = u ?: open.undo)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OffersState())

    fun on(event: OffersEvent) {
        when (event) {
            OffersEvent.OpenWatch -> viewModelScope.launch {
                val topic = graph.topicCare.offerWatch(id)?.let { graph.store.get(Tables.topic, it) } ?: return@launch
                sheet.update { it.copy(plan = topic, plans = it.plans + 1) }
            }
            is OffersEvent.PlanClosed -> closed(event.undo)
            is OffersEvent.LearnFrom -> viewModelScope.launch { acts.run(Action.LinkProjects(event.projectId, id)) }
            OffersEvent.Undo -> (acts.line.value ?: sheet.value.undo)?.logId?.let { logId ->
                sheet.update { it.copy(undo = null) }
                viewModelScope.launch { acts.run(Action.UndoEntry(logId)) }
            }
        }
    }

    /** The sheet is gone; what it did stays on screen with Undo, for as long as any other line. */
    private fun closed(undo: UndoState?) {
        sheet.update { it.copy(plan = null, undo = undo) }
        if (undo != null) viewModelScope.launch {
            delay(6_000)
            sheet.update { if (it.undo == undo) it.copy(undo = null) else it }
        }
    }

    private suspend fun build(): OffersState {
        val project = graph.store.get(Tables.project, id) ?: return OffersState()
        val fresh = project.state == ProjectState.ACTIVE && graph.clock.now() - project.stateSince < OFFERED_DAYS * DAY_MS
        return if (fresh) OffersState(watch = offersWatch(), taught = taught()) else OffersState()
    }

    private suspend fun offersWatch(): Boolean {
        if (graph.sensitivity.of(Kind.PROJECT, id)) return false
        val running = graph.db.daoOf(Tables.topic).many(RoomRawQuery(
            "SELECT t.* FROM topic t JOIN link l ON l.fromId = t.id WHERE l.toId = ? AND l.role = 'FOR' AND l.deletedAt IS NULL " +
                "AND t.deletedAt IS NULL AND t.kind = 'PROJECT_WATCH' AND t.state NOT IN ('PLANNED', 'ENDED')",
        ) { it.bindText(1, id) })
        return running.isEmpty() && graph.topicCare.canWatch(id)
    }

    private suspend fun taught(): List<Taught> {
        val dao = graph.db.projectQueries()
        val places = graph.places.all(withDropped = true).map { it.place }.filter { it.kind == Kind.PROJECT }.associateBy { it.id }
        val mine = places[id] ?: return emptyList()
        val past = places.values.filter { it.id != id }.mapNotNull { place ->
            graph.store.get(Tables.project, place.id)?.let { Past(it, place, dao.decisions(place.id), dao.notes(place.id)) }
        }
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        // No two projects have the same name, so the name says which one taught.
        return Similar.lessons(mine, past, now, zone).groupBy { it.projectTitle }.map { (title, lessons) ->
            val teacher = past.first { it.project.title == title }.project.id
            val linked = graph.store.get(Tables.link, linkId(teacher, id, LinkRole.TEACHES))?.state == LinkState.ACTIVE
            Taught(teacher, title, lessons.map { Similar.line(it, now, zone) }, linked)
        }
    }
}

/** The folded offers. title = the project's name, for the words of the watch. */
@Composable fun OffersPart(title: String, state: OffersState, on: (OffersEvent) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        if (state.watch) Line("Watch for things that help $title?", { on(OffersEvent.OpenWatch) })
        if (state.taught.isEmpty()) return@Column
        Line("What your other projects taught you", { open = !open }, open = open)
        if (open) state.taught.forEach { t ->
            Framed {
                t.lines.forEach { Text(it, style = Look.type.body, color = Look.colors.ink) }
                if (t.linked) Text("Linked: learns from ${t.project}.", style = Look.type.caption, color = Look.colors.inkMuted)
                else PlainButton("Link to ${t.project}", { on(OffersEvent.LearnFrom(t.projectId)) })
            }
        }
    }
}

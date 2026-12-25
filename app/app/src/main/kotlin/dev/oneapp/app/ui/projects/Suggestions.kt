package dev.oneapp.app.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.LINK_ANSWERS
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.MainButton
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Waiting
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.LinkGuess
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.query.SuggestedLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A link that waits for my yes, as a row shows it. detail = the fact that matched, else what happened. */
data class SuggestionRow(val findingId: String, val projectId: String, val project: String, val why: String, val detail: String)

/** rows = best first, project by project. projects = the ones a finding can be linked to: id and name. */
data class SuggestionsState(val rows: List<SuggestionRow> = emptyList(), val projects: List<Pair<String, String>> = emptyList(), val undo: UndoState? = null)

sealed interface SuggestionsEvent {
    data class Yes(val row: SuggestionRow) : SuggestionsEvent
    data class No(val row: SuggestionRow) : SuggestionsEvent
    data object YesToAll : SuggestionsEvent
    data class Link(val findingId: String, val projectIds: List<String>) : SuggestionsEvent
    data object Undo : SuggestionsEvent
}

/** The finding card's line about a waiting link: "Might help Photo book: mentions photo sorting." */
fun waitingLine(row: SuggestionRow) = Waiting("Might help ${row.project}", row.why.replaceFirstChar(Char::lowercase).trimEnd('.') + ".")

/** The links that wait for a yes (X1.1): of one project, or of all with null. One Undo takes back everything the last tap did. */
class SuggestionsModel(private val graph: AppGraph, private val projectId: String?) : ViewModel() {
    private val dao = graph.db.projectQueries()
    private val undo = MutableStateFlow<UndoState?>(null)
    private var taken = emptyList<String>()
    private var fading: Job? = null

    val state: StateFlow<SuggestionsState> = combine(graph.store.changed.onSubscription { emit(emptySet()) }.map { build() }, undo) { s, u -> s.copy(undo = u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SuggestionsState())

    fun on(event: SuggestionsEvent) {
        when (event) {
            is SuggestionsEvent.Yes -> run(listOf(Action.LinkFinding(event.row.findingId, listOf(event.row.projectId))))
            is SuggestionsEvent.No -> run(listOf(Action.UnlinkFinding(event.row.findingId, event.row.projectId)))
            SuggestionsEvent.YesToAll -> {
                val all = state.value.rows.groupBy { it.findingId }.map { (id, rows) -> Action.LinkFinding(id, rows.map { it.projectId }) }
                run(all, "Linked ${state.value.rows.size} findings")
            }
            is SuggestionsEvent.Link -> if (event.projectIds.isNotEmpty()) run(listOf(Action.LinkFinding(event.findingId, event.projectIds)))
            SuggestionsEvent.Undo -> takeBack()
        }
    }

    private fun run(actions: List<Action>, several: String? = null) {
        viewModelScope.launch {
            val done = mutableListOf<Outcome>()
            var fault: String? = null
            for (action in actions) try { done += graph.runner.run(action) } catch (e: CantDo) { fault = e.message }
            taken = done.mapNotNull { it.logId }
            (fault ?: if (done.size == 1) done.single().line else several)?.let { show(UndoState(it, taken.lastOrNull())) }
        }
    }

    private fun takeBack() {
        val ids = taken
        taken = emptyList()
        viewModelScope.launch {
            var line: String? = null
            for (id in ids.asReversed()) line = graph.runner.run(Action.UndoEntry(id)).line
            line?.let { show(UndoState(it, null)) }
        }
    }

    private fun show(new: UndoState) {
        undo.value = new
        fading?.cancel()
        fading = viewModelScope.launch { delay(6_000); undo.value = null }
    }

    private suspend fun build(): SuggestionsState {
        val open = dao.list(Int.MAX_VALUE).first().filter { it.state == ProjectState.ACTIVE || it.state == ProjectState.ASLEEP }
        return SuggestionsState(dao.suggestions(projectId).first().map { row(it) }, open.map { it.id to it.title })
    }

    private suspend fun row(link: SuggestedLink): SuggestionRow {
        val finding = graph.store.get(Tables.finding, link.findingId)
        val project = graph.store.get(Tables.project, link.projectId)
        val names = listOfNotNull(project?.title) + project?.names.orEmpty() + dao.decisions(link.projectId).filter { it.state == DecisionState.STANDS }.flatMap { it.leansOn }
        val fact = finding?.let { LinkGuess.matchedFact(it.facts, names) }
        return SuggestionRow(link.findingId, link.projectId, link.project, link.why.orEmpty(), fact ?: link.what)
    }
}

/** "2 things might help", folded, on a project's page. Opened it shows the best three, then "4 more". */
@Composable fun SuggestionsPart(state: SuggestionsState, go: (Route) -> Unit, on: (SuggestionsEvent) -> Unit) {
    val count = state.rows.size
    if (count == 0) return
    var open by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Line(if (count == 1) "1 thing might help" else "$count things might help", { open = !open }, open = open)
        if (open) {
            state.rows.take(if (all) count else SHOWN).forEach { Suggested(it, go, on) }
            if (!all && count > SHOWN) PlainButton("${count - SHOWN} more", { all = true })
        }
    }
}

/** What "Two links are waiting for a yes" shows (today-question.png): one card, each link with its two answers, listed by project, **Yes to all** last. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun SuggestionGroups(title: String, state: SuggestionsState, go: (Route) -> Unit, filled: Boolean = true, on: (SuggestionsEvent) -> Unit) {
    if (state.rows.isEmpty()) return
    Column(
        Modifier.testTag("question").fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Text(title, Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        state.rows.groupBy { it.projectId }.values.flatten().forEach { row ->
            // "Touches your choice of …" is a sentence of its own; the other reasons follow "Might help <project>:".
            val why = if (row.why.startsWith("Touches")) row.why else waitingLine(row).let { "${it.text}: ${it.why}" }
            Text(row.project, style = Look.type.caption, color = Look.colors.inkMuted)
            Text(why, Modifier.fillMaxWidth().clickable(role = Role.Button) { go(Route.OneThing(Kind.FINDING, row.findingId)) }, style = Look.type.body, color = Look.colors.ink)
            Text(row.detail, style = Look.type.caption, color = Look.colors.inkMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
                PlainButton(LINK_ANSWERS.yes, { on(SuggestionsEvent.Yes(row)) })
                PlainButton(LINK_ANSWERS.no, { on(SuggestionsEvent.No(row)) })
            }
        }
        // filled = false under a running timer: the screen then has no filled button of its own.
        if (filled) MainButton("Yes to all", { on(SuggestionsEvent.YesToAll) }) else PlainButton("Yes to all", { on(SuggestionsEvent.YesToAll) })
    }
}

@Composable private fun Suggested(row: SuggestionRow, go: (Route) -> Unit, on: (SuggestionsEvent) -> Unit) = Framed {
    Line(row.why, { go(Route.OneThing(Kind.FINDING, row.findingId)) })
    Text(row.detail, style = Look.type.caption, color = Look.colors.inkMuted)
    Row(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) {
        PlainButton("Yes", { on(SuggestionsEvent.Yes(row)) })
        PlainButton("No", { on(SuggestionsEvent.No(row)) })
    }
}

private const val SHOWN = 3

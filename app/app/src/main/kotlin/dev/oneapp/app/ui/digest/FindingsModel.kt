package dev.oneapp.app.ui.digest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.CardView
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.parts.FindingDeck
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.daysIn
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.keysSet
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.useOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Row
import dev.oneapp.core.digest.Sort
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.today
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.query.FindingRow
import dev.oneapp.data.query.findingsQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val PAGE = 50

/** A card of the list and whether it is open. */
data class Shown(val id: String, val view: CardView, val open: Boolean)

data class FindingsState(
    val loading: Boolean = true, val title: String = "All findings", val today: LocalDate = LocalDate.of(1970, 1, 1), val filter: Filter = Filter(),
    val filterUse: Map<FilterKey, Int> = emptyMap(), val sort: Sort = Sort.BEST, val places: FilterPlaces = FilterPlaces(),
    val cards: List<Shown> = emptyList(), val more: Boolean = false,
    val opportunity: Boolean = false,               // the one thing asked for has a card of its own
    val undo: UndoState? = null,
)

sealed interface FindingsEvent {
    data class SetFilter(val filter: Filter) : FindingsEvent
    data class SetSort(val sort: Sort) : FindingsEvent
    data object ReachedEnd : FindingsEvent
    data class Card(val id: String, val event: FindingEvent) : FindingsEvent
    data class Remind(val id: String, val day: LocalDate) : FindingsEvent
    data object Undo : FindingsEvent
}

/**
 * All findings: of a topic or an area (scope), of what I picked or everything else (section), or all of them.
 * With [one] it is that finding's card alone, already open.
 */
class FindingsModel(
    private val graph: AppGraph, private val scope: String = "", private val section: String = "", private val one: String? = null,
    run: suspend (Action) -> Outcome = { graph.runner.run(it) },
) : ViewModel() {
    private data class View(val filter: Filter = Filter(), val sort: Sort = Sort.BEST, val pages: Int = 1)

    private val undoing = Undoing(viewModelScope, run)
    private val deck = FindingDeck(graph, viewModelScope, undoing)
    private val view = MutableStateFlow(View())
    private val _state = MutableStateFlow(FindingsState())
    val state: StateFlow<FindingsState> = _state

    init {
        val changes: List<Flow<Any>> = listOf(
            graph.db.invalidationTracker.createFlow("finding", "finding_source", "link", "note", "opportunity", "source", "topic", "project", "status"),
            graph.researchStarter.running(), deck.marks, view,
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build().copy(undo = undoing.line.value) } }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
        one?.let { deck.on(it, FindingEvent.Tap) }
    }

    fun on(event: FindingsEvent) {
        when (event) {
            is FindingsEvent.SetFilter -> setFilter(event.filter)
            is FindingsEvent.SetSort -> view.value = view.value.copy(sort = event.sort, pages = 1)
            FindingsEvent.ReachedEnd -> if (_state.value.more) view.value = view.value.copy(pages = _state.value.cards.size / PAGE + 1)
            is FindingsEvent.Card -> deck.on(event.id, event.event)
            is FindingsEvent.Remind -> deck.remind(event.id, event.day)
            FindingsEvent.Undo -> undoing.line.value?.logId?.let { id -> viewModelScope.launch { undoing.run(Action.UndoEntry(id)) } }
        }
    }

    /** Each key that becomes set is used once today, so that the chips in view follow what I use ("filter:<key>", the days in the detail). */
    private fun setFilter(new: Filter) {
        val started = keysSet(new) - keysSet(view.value.filter)
        view.value = view.value.copy(filter = new, pages = 1)
        viewModelScope.launch {
            val today = graph.clock.today()
            started.forEach { key ->
                val id = "filter:${key.name.lowercase()}"
                graph.status.ok(id, (daysIn(graph.status.get(id), today) + today).joinToString(","))
            }
        }
    }

    private suspend fun build(): FindingsState {
        val today = graph.clock.today()
        if (one != null) {
            val finding = graph.store.get(Tables.finding, one)
            return FindingsState(
                loading = false, today = today, cards = listOfNotNull(finding?.let { shown(it) }),
                opportunity = graph.store.get(Tables.opportunity, one) != null,
            )
        }
        val now = view.value
        val topics = graph.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL"))
        val found = graph.db.findingQueries().filteredFindings(findingsQuery(now.filter, today, graph.clock.zone(), Int.MAX_VALUE)).first()
        val ids = order(inScope(found, topics), now.sort)
        val cards = ids.take(now.pages * PAGE).mapNotNull { id -> graph.store.get(Tables.finding, id)?.let { shown(it) } }
        val title = when {
            scope.isNotEmpty() -> topics.firstOrNull { it.id == scope }?.title ?: "All findings"
            section == "picked" -> "Picked by you"
            section == "other" -> "Everything else"
            else -> "All findings"
        }
        val places = graph.db.opportunityQueries().places().first()
        fun of(type: String) = places.filter { it.type == type }.map { FilterPlace(it.id, it.name) }
        return FindingsState(
            loading = false, title = title, today = today, filter = now.filter, sort = now.sort,
            filterUse = useOf(graph.status.all().first(), today), places = FilterPlaces(of("TOPIC"), of("PROJECT"), of("SOURCE")),
            cards = cards, more = ids.size > now.pages * PAGE,
        )
    }

    private suspend fun shown(f: Finding) = Shown(f.id, deck.view(f), f.id in deck.marks.value.open)

    private suspend fun mainSources(): Map<String, String> = graph.db.daoOf(Tables.findingSource)
        .many(RoomRawQuery("SELECT * FROM finding_source WHERE role = 'MAIN' AND deletedAt IS NULL"))
        .mapNotNull { s -> s.sourceId?.let { s.findingId to it } }.toMap()

    /** What I dismissed is left out. A topic holds its own; an area holds its topics'; picked and the rest are what has no topic. */
    private suspend fun inScope(rows: List<FindingRow>, topics: List<Topic>): List<FindingRow> {
        val kept = rows.filter { it.state != FindingState.DISMISSED }
        if (scope.isNotEmpty()) {
            val within = topics.filter { it.parentId == scope }.map { it.id }.toSet() + scope
            return kept.filter { it.topicId in within }
        }
        if (section != "picked" && section != "other") return kept
        val picked = graph.db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE deletedAt IS NULL AND picked = 1")).map { it.id }.toSet()
        val main = mainSources()
        return kept.filter { it.topicId == null && (main[it.id] in picked) == (section == "picked") }
    }

    private suspend fun order(rows: List<FindingRow>, sort: Sort): List<String> {
        val tastes = graph.db.appQueries().tastes().first().associate { it.id to it.weight }
        val main = mainSources()
        val light = rows.map { r ->
            val liked = listOf("topic:${r.topicId}", "source:${main[r.id]}", "kind:${r.kind.name}").map { tastes[it] ?: 0.0 }
            Row(r.id, r.relevance, r.importance, Weigh.engagement(liked), r.foundAt)
        }
        return Filters.sort(light, sort, graph.clock.now())
    }
}

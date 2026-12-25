package dev.oneapp.app.ui.digest

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.daysIn
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.keysSet
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.useOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.query.digestsQuery
import dev.oneapp.data.query.findingsQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A finding of a day that matches the filter. */
data class FoundLine(val id: String, val title: String)

/** "Monday, 4 January · 14 things · A fellowship closed", or "Catch-up · 27 January". id = the digest. */
data class DayLine(val day: String, val line: String, val id: String = day, val found: List<FoundLine> = emptyList())

/** days are there only while the month is open. */
data class MonthView(val month: String, val name: String, val open: Boolean, val days: List<DayLine>)

/** How far back "Clear digests older than …" keeps. */
enum class ClearSpan(val label: String, val months: Long) { HALF_YEAR("6 months", 6), YEAR("1 year", 12), TWO_YEARS("2 years", 24) }

/** What would be cleared: every digest of a day before `before`. */
data class ClearAsk(val before: String, val count: Int)

data class DigestsState(
    val loading: Boolean = true, val today: LocalDate = LocalDate.of(1970, 1, 1), val filter: Filter = Filter(),
    val filterUse: Map<FilterKey, Int> = emptyMap(), val places: FilterPlaces = FilterPlaces(),
    val months: List<MonthView> = emptyList(), val any: Boolean = false,     // there is a digest at all, whatever the filter
    val ask: ClearAsk? = null, val undo: UndoState? = null,
)

sealed interface DigestsEvent {
    data class SetFilter(val filter: Filter) : DigestsEvent
    data class Fold(val month: String) : DigestsEvent
    data class Ask(val span: ClearSpan) : DigestsEvent
    data object Clear : DigestsEvent
    data object Keep : DigestsEvent
    data object Undo : DigestsEvent
}

private const val FOLDS = "folds"

/** Words an opportunity may call itself by, for "A fellowship closed"; else its kind names it. */
private val CALLED = listOf("fellowship", "scholarship", "internship", "grant", "hackathon", "competition", "conference", "job")

/** "Catch-up · 27 January", with the year when it isn't this one. */
internal fun catchUpName(day: String, today: LocalDate): String {
    val date = LocalDate.parse(day)
    return "Catch-up · " + date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}

/** Older digests, by month. Only an open month's digests are read, so three years back stay quick. */
class DigestsModel(
    private val graph: AppGraph, private val saved: SavedStateHandle = SavedStateHandle(),
    run: suspend (Action) -> Outcome = { graph.runner.run(it) },
) : ViewModel() {
    private data class View(val filter: Filter = Filter(), val folds: Map<String, Boolean> = emptyMap(), val ask: ClearAsk? = null)

    private val undoing = Undoing(viewModelScope, run)
    // What I unfolded is kept, so that my place in the list is still there when the app opens again.
    private val view = MutableStateFlow(View(folds = saved.get<HashMap<String, Boolean>>(FOLDS).orEmpty()))
    private val _state = MutableStateFlow(DigestsState())
    val state: StateFlow<DigestsState> = _state

    init {
        val changes: List<Flow<Any>> = listOf(
            graph.db.invalidationTracker.createFlow("digest", "finding", "finding_source", "opportunity", "link", "source", "topic", "project", "status"),
            view,
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build().copy(undo = undoing.line.value) } }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: DigestsEvent) {
        when (event) {
            is DigestsEvent.SetFilter -> setFilter(event.filter)
            is DigestsEvent.Fold -> fold(event.month)
            is DigestsEvent.Ask -> ask(event.span)
            DigestsEvent.Clear -> view.value.ask?.let { ask ->
                view.value = view.value.copy(ask = null)
                viewModelScope.launch { undoing.run(Action.ClearDigests(ask.before)) }
            }
            DigestsEvent.Keep -> view.value = view.value.copy(ask = null)
            DigestsEvent.Undo -> undoing.line.value?.logId?.let { id -> viewModelScope.launch { undoing.run(Action.UndoEntry(id)) } }
        }
    }

    private fun fold(month: String) {
        val open = _state.value.months.firstOrNull { it.month == month }?.open ?: return
        val folds = view.value.folds + (month to !open)
        saved[FOLDS] = HashMap(folds)
        view.value = view.value.copy(folds = folds)
    }

    /** Counts what ClearDigests would bin, so the question and the log line say the same number. */
    private fun ask(span: ClearSpan) {
        viewModelScope.launch {
            val before = graph.clock.today().minusMonths(span.months).toString()
            val count = graph.db.daoOf(Tables.digest)
                .many(RoomRawQuery("SELECT * FROM digest WHERE day < ? AND deletedAt IS NULL") { it.bindText(1, before) }).size
            view.value = view.value.copy(ask = ClearAsk(before, count))
        }
    }

    /** Each key that becomes set is used once today, as for All findings ("filter:<key>", the days in the detail). */
    private fun setFilter(new: Filter) {
        val started = keysSet(new) - keysSet(view.value.filter)
        view.value = view.value.copy(filter = new)
        viewModelScope.launch {
            val today = graph.clock.today()
            started.forEach { key ->
                val id = "filter:${key.name.lowercase()}"
                graph.status.ok(id, (daysIn(graph.status.get(id), today) + today).joinToString(","))
            }
        }
    }

    private suspend fun build(): DigestsState {
        val today = graph.clock.today()
        val now = view.value
        val queries = graph.db.findingQueries()
        val all = queries.digestMonths().first().map { it.month }
        val matching = if (now.filter.any) {
            queries.filteredDigests(digestsQuery(now.filter, today, graph.clock.zone())).first().groupBy { it.day.take(7) }
        } else null
        // The date and "Opened" are the digest's own; anything else picks findings, and those are listed under their day.
        val within = now.filter.copy(from = null, to = null, opened = null)
        val hits = if (!within.any) emptySet() else
            queries.filteredFindings(findingsQuery(within, today, graph.clock.zone(), Int.MAX_VALUE)).first().map { it.id }.toSet()
        val closed = closed(today)
        val months = (matching?.keys?.toList() ?: all).map { month ->
            val open = now.folds[month] ?: (matching != null || month == all.firstOrNull())
            val digests = if (!open) emptyList() else matching?.get(month) ?: queries.digestsIn(month).first()
            val days = digests.map {
                val line = if (it.kind == DigestKind.CATCH_UP) catchUpName(it.day, today) else dayLine(it, today, closed)
                DayLine(it.day, line, it.id, found(it, hits))
            }
            MonthView(month, monthName(month, today), open, days)
        }
        val places = graph.db.findingQueries().places().first()
        fun of(type: String) = places.filter { it.type == type }.map { FilterPlace(it.id, it.name) }
        return DigestsState(
            loading = false, today = today, filter = now.filter, filterUse = useOf(graph.status.all().first(), today),
            places = FilterPlaces(of("TOPIC"), of("PROJECT"), of("SOURCE")), months = months, any = all.isNotEmpty(), ask = now.ask,
        )
    }

    private suspend fun found(digest: Digest, hits: Set<String>): List<FoundLine> {
        if (hits.isEmpty()) return emptyList()
        return digest.parts.flatMap { it.entries }.filter { it.kind == Kind.FINDING }.flatMap { listOf(it.id) + it.groupIds }.distinct()
            .filter { it in hits }.mapNotNull { id -> graph.store.get(Tables.finding, id)?.let { FoundLine(id, it.title) } }
    }

    /** Every finding whose deadline is over, with what to call it. */
    private suspend fun closed(today: LocalDate): Map<String, String> {
        val over = graph.db.daoOf(Tables.finding)
            .many(RoomRawQuery("SELECT * FROM finding WHERE deadline < ? AND deletedAt IS NULL") { it.bindText(1, today.toString()) })
        val kinds = graph.db.daoOf(Tables.opportunity).many(RoomRawQuery("SELECT * FROM opportunity WHERE deletedAt IS NULL")).associate { it.id to it.oppKind }
        return over.associate { it.id to called(it.title, kinds[it.id]) }
    }

    private fun called(title: String, kind: OppKind?): String {
        val word = CALLED.firstOrNull { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(title) } ?: when (kind) {
            OppKind.WORK -> "job"
            OppKind.FUNDING -> "grant"
            OppKind.EVENT -> "event"
            OppKind.GAP, null -> "deadline"
        }
        return (if (word.first() in "aeiou") "An " else "A ") + word + if (word == "deadline") " passed" else " closed"
    }

    /** My own day ("today") isn't counted: things are what the digest brought. */
    private fun dayLine(digest: Digest, today: LocalDate, closed: Map<String, String>): String {
        val entries = digest.parts.filter { it.key != "today" }.flatMap { it.entries }
        val count = entries.sumOf { 1 + it.groupIds.size }
        val end = entries.flatMap { listOf(it.id) + it.groupIds }.firstNotNullOfOrNull { closed[it] }
        val date = LocalDate.parse(digest.day)
        val name = date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", Locale.ENGLISH))
        return listOfNotNull(name, "$count ${if (count == 1) "thing" else "things"}", end).joinToString(" · ")
    }

    private fun monthName(month: String, today: LocalDate): String {
        val m = YearMonth.parse(month)
        return m.format(DateTimeFormatter.ofPattern(if (m.year == today.year) "MMMM" else "MMMM yyyy", Locale.ENGLISH))
    }
}

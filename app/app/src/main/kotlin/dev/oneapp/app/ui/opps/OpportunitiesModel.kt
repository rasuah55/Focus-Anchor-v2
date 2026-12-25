package dev.oneapp.app.ui.opps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.FilterPlace
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.daysIn
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.keysSet
import dev.oneapp.app.ui.projects.ProjectsModel.Companion.useOf
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Row
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.digest.Sort
import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Verdict
import dev.oneapp.core.opps.Conditions
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Trust
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.GapQuote
import dev.oneapp.data.query.OppPlace
import dev.oneapp.data.query.OppRow
import dev.oneapp.data.query.opportunitiesQuery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The chips over the list: one kind, or the ones I'm interested in. */
enum class OppChip(val label: String) { INTERESTED("Interested"), WORK("Work"), FUNDING("Funding"), BUILD("To build for"), EVENTS("Events") }

/** The words of the sort chip. BEST is this list's own order: what closes within 30 days first, then by fit. */
val Sort.label: String
    get() = when (this) {
        Sort.BEST -> "Best first"
        Sort.FITS -> "Fits best"
        Sort.MATTERS -> "Matters most"
        Sort.LIKED -> "Like what I use"
        Sort.NEWEST -> "Newest"
    }

/** One condition on an open card: the verdict in words with what is asked, and why. */
data class Asked(val line: String, val why: String?)

/**
 * One card, its words made. Closed: title, line (pay or place, close date), urgent (a close date within three days), muted (what I qualify for and
 * its state). The rest shows only when open. What isn't known has no words here; missing says what couldn't be found out.
 */
data class OppItem(
    val id: String, val title: String, val kind: OppKind, val state: OppState, val line: String? = null, val muted: String? = null,
    val urgent: String? = null, val what: String? = null, val facts: List<String> = emptyList(), val asked: List<Asked> = emptyList(),
    val needed: List<String> = emptyList(), val missing: String? = null, val url: String? = null, val mine: List<String> = emptyList(),
    /** A gap's quotes, each where it was said. */
    val quotes: List<Said> = emptyList(),
)

/** One quote of a gap: the words in their marks, the name of the site and the address. */
data class Said(val words: String, val site: String, val url: String)

/** What the screen shows. The groups are in order: open, not for me as far as I can tell, done and closed, you said no. */
data class OppsState(
    val loading: Boolean = true, val today: LocalDate = LocalDate.of(1970, 1, 1), val chip: OppChip? = null, val filter: Filter = Filter(),
    val filterUse: Map<FilterKey, Int> = emptyMap(), val sort: Sort = Sort.BEST, val places: FilterPlaces = FilterPlaces(), val searching: Boolean = false,
    val open: List<OppItem> = emptyList(), val notForMe: List<OppItem> = emptyList(), val done: List<OppItem> = emptyList(),
    val declined: List<OppItem> = emptyList(), val undo: OppUndo? = null,
    /** The words the plan sheet was opened with; plans counts the sheets. */
    val planning: String? = null, val plans: Int = 0,
) {
    val all: List<OppItem> get() = open + notForMe + done + declined
}

/** A line that Undo can take back: logId null = nothing to take back (a message only). */
data class OppUndo(val line: String, val logId: String?)

sealed interface OppEvent {
    data class Chip(val chip: OppChip?) : OppEvent
    data class SetFilter(val filter: Filter) : OppEvent
    data class SetSort(val sort: Sort) : OppEvent
    /** why = the reason given under "Why not?", when this is Not for me. */
    data class Set(val id: String, val state: OppState, val why: String? = null) : OppEvent
    data class AddLine(val id: String, val text: String) : OppEvent
    data class OpenPage(val url: String) : OppEvent
    data class MakeProject(val id: String, val title: String) : OppEvent
    data class MakeGoal(val id: String, val title: String) : OppEvent
    /** Follow this: the site the opportunity is from. */
    data class Follow(val url: String) : OppEvent
    /** Look for opportunities, with my words: the plan sheet shows what would be searched. */
    data class LookFor(val words: String) : OppEvent
    data class PlanClosed(val undo: OppUndo?) : OppEvent
    data object Undo : OppEvent
}

/** The list of opportunities: groups, chips, filter and sort. It holds no logic beyond the order and the words; actions go through the runner. */
@OptIn(ExperimentalCoroutinesApi::class)
class OpportunitiesModel(private val graph: AppGraph) : ViewModel() {
    private data class View(val chip: OppChip? = null, val filter: Filter = Filter(), val sort: Sort = Sort.BEST)

    private val view = MutableStateFlow(View())
    private val undo = MutableStateFlow<OppUndo?>(null)
    private var fading: Job? = null
    private val plan = MutableStateFlow<Pair<String?, Int>>(null to 0)
    private val queries = graph.db.opportunityQueries()

    private val rows = view.map { it.filter }.distinctUntilChanged()
        .flatMapLatest { queries.matching(opportunitiesQuery(it, graph.clock.today(), graph.clock.zone())) }
    private val around = combine(queries.lines(), queries.places(), queries.searches()) { lines, places, searches -> Triple(lines, places, searches) }

    private val use = graph.status.all().map { useOf(it, graph.clock.today()) }

    val state: StateFlow<OppsState> = combine(rows, around, view, undo) { found, (lines, places, searches), v, u ->
        build(found, lines.groupBy({ it.findingId }, { it.text }), v).copy(places = places(places), searching = searches > 0, undo = u)
    }.combine(use) { s, u -> s.copy(filterUse = u) }
        .combine(plan) { s, (words, count) -> s.copy(planning = words, plans = count) }
        .combine(queries.quotes()) { s, quotes -> withQuotes(s, quotes) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OppsState())

    /** Under a gap with quotes, they stand one by one, each with its link, and no longer in the text. */
    private fun withQuotes(state: OppsState, quotes: List<GapQuote>): OppsState {
        val of = quotes.groupBy { it.findingId }
        fun put(items: List<OppItem>) = items.map { item ->
            val said = of[item.id]?.map { Said("“${it.words}”", First.known[Trust.bare(it.site)]?.name ?: it.site, it.url) } ?: return@map item
            item.copy(what = item.what?.lines()?.filterNot { it.startsWith("“") }?.joinToString("\n")?.takeIf { it.isNotBlank() }, quotes = said)
        }
        return state.copy(open = put(state.open), notForMe = put(state.notForMe), done = put(state.done), declined = put(state.declined))
    }

    fun on(event: OppEvent) {
        when (event) {
            is OppEvent.Chip -> view.value = view.value.copy(chip = event.chip)
            is OppEvent.SetFilter -> setFilter(event.filter)
            is OppEvent.SetSort -> view.value = view.value.copy(sort = event.sort)
            is OppEvent.Set -> run(Action.SetOpportunity(event.id, event.state), event.why)
            is OppEvent.AddLine -> run(Action.AddNote(event.text, aboutKind = Kind.FINDING, aboutId = event.id), null, say = "Saved")
            is OppEvent.OpenPage -> Unit
            is OppEvent.MakeProject -> run(Action.AddProject(event.title, madeFromKind = Kind.FINDING, madeFromId = event.id), null)
            is OppEvent.MakeGoal -> run(Action.AddGoal(event.title, madeFromKind = Kind.FINDING, madeFromId = event.id), null)
            is OppEvent.Follow -> run(Action.FollowSource("https://${Urls.site(event.url)}"), null)
            is OppEvent.LookFor -> plan.value = event.words.trim() to plan.value.second + 1
            is OppEvent.PlanClosed -> {
                plan.value = null to plan.value.second
                event.undo?.let(::say)
            }
            OppEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it), null) }
        }
    }

    /** Each key that becomes set is used once today, so that the chips in view follow what I use ("filter:<key>", the days in the detail). */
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

    private fun run(action: Action, why: String?, say: String? = null) {
        viewModelScope.launch {
            val result = try {
                graph.runner.run(action, why = why).let { OppUndo(say ?: it.line, it.logId) }
            } catch (e: CantDo) {
                OppUndo(e.message!!, null)
            }
            say(result)
        }
    }

    private fun say(line: OppUndo) {
        undo.value = line
        fading?.cancel()
        fading = viewModelScope.launch { delay(UNDO_SECONDS * 1_000); undo.value = null }
    }

    private fun places(all: List<OppPlace>): FilterPlaces {
        fun of(type: String) = all.filter { it.type == type }.map { FilterPlace(it.id, it.name) }
        return FilterPlaces(of("TOPIC"), of("PROJECT"), of("SOURCE"))
    }

    private fun build(rows: List<OppRow>, lines: Map<String, List<String>>, view: View): OppsState {
        val today = graph.clock.today()
        val shown = order(rows.filter { matches(it, view.chip) }, view.sort, today)
        val (live, over) = shown.partition { it.state != OppState.DONE && it.state != OppState.CLOSED && it.state != OppState.NOT_FOR_ME }
        val (notFit, open) = live.partition { Conditions.cantBeDone(it.conditions) }
        fun items(list: List<OppRow>) = list.map { item(it, today, lines[it.id].orEmpty()) }
        return OppsState(
            loading = false, today = today, chip = view.chip, filter = view.filter, sort = view.sort, open = items(open), notForMe = items(notFit),
            done = items(over.filter { it.state != OppState.NOT_FOR_ME }), declined = items(over.filter { it.state == OppState.NOT_FOR_ME }),
        )
    }

    private fun order(rows: List<OppRow>, sort: Sort, today: LocalDate): List<OppRow> {
        if (sort == Sort.BEST) {
            return rows.sortedWith(compareBy<OppRow> { if (soon(it, today)) 0 else 1 }
                .thenBy(nullsLast()) { if (soon(it, today)) it.deadline else null }.thenByDescending { it.fit })
        }
        val light = rows.map { Row(it.id, it.fit, it.importance, Weigh.engagement(listOf(it.topicTaste, it.sourceTaste, it.kindTaste)), it.foundAt) }
        val byId = rows.associateBy { it.id }
        return Filters.sort(light, sort, graph.clock.now()).mapNotNull { byId[it] }
    }

    private fun matches(r: OppRow, chip: OppChip?): Boolean = when (chip) {
        null -> true
        OppChip.INTERESTED -> r.state == OppState.INTERESTED || r.state == OppState.IN_PROGRESS
        OppChip.WORK -> r.oppKind == OppKind.WORK
        OppChip.FUNDING -> r.oppKind == OppKind.FUNDING
        OppChip.BUILD -> r.oppKind == OppKind.GAP
        OppChip.EVENTS -> r.oppKind == OppKind.EVENT
    }

    /** Days from today to [day]; null when there is no day. */
    private fun days(day: String?, today: LocalDate): Long? = day?.let { runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }.getOrNull() }

    /** Closes within 30 days, so it goes first. */
    private fun soon(r: OppRow, today: LocalDate): Boolean = days(r.deadline, today)?.let { it in 0..SOON_DAYS } == true

    /** "Friday", "1 February", "tomorrow". */
    private fun dayText(day: String, today: LocalDate): String = Shorten.dayWords(day, today).removePrefix("on ")

    private fun item(r: OppRow, today: LocalDate, mine: List<String>): OppItem {
        val left = days(r.deadline, today)?.takeIf { it >= 0 }
        // The deadline's words, stored when the page was read, also carry its time.
        val closes = if (left == null) null else r.deadlineWords ?: ("closes " + dayText(r.deadline!!, today))
        val red = left != null && left <= RED_DAYS
        val place = r.where ?: if (r.remote == true) "Online" else null
        // Work that wants money to apply is a warning, whatever else it says.
        val careful = if (r.oppKind == OppKind.WORK && r.cost != null) "Be careful: it asks for a fee to apply." else null
        val stateWord = when (r.state) { OppState.INTERESTED -> "Interested"; OppState.IN_PROGRESS -> "On it"; else -> null }
        val kindWord = if (r.oppKind == OppKind.GAP) "To build for" else null
        return OppItem(
            id = r.id, title = r.title, kind = r.oppKind, state = r.state,
            line = listOfNotNull(r.payInr ?: r.pay ?: place, closes.takeIf { !red }).joinToString(" · ").takeIf { it.isNotEmpty() },
            muted = listOfNotNull(careful ?: qualify(r.conditions), stateWord, kindWord).joinToString(" · ").takeIf { it.isNotEmpty() },
            urgent = closes.takeIf { red },
            what = r.what.takeIf { it.isNotBlank() }, facts = facts(r, today, place) + listOfNotNull(r.whyMe),
            asked = r.conditions.map { Asked("${verdictWords(it.verdict)}: ${it.text}", it.why) },
            needed = r.needs.map { need -> need.text + need.by?.let { " · by " + dayText(it, today) }.orEmpty() },
            missing = missing(r.unknown), url = r.url, mine = mine,
        )
    }

    /** The lines of an open card that depend on its kind; only what is known. */
    private fun facts(r: OppRow, today: LocalDate, place: String?): List<String> = listOfNotNull(
        if (r.oppKind == OppKind.EVENT) listOfNotNull(r.startsOn?.let { dayText(it, today) }, place).joinToString(", ").takeIf { it.isNotEmpty() } else null,
        r.deadline?.takeIf { r.oppKind == OppKind.FUNDING && (days(it, today) ?: -1) >= 0 }?.let { "Apply by " + dayText(it, today) },
        (r.payInr ?: r.pay)?.let { "Pays $it" },
        (r.costInr ?: r.cost)?.let { "Costs $it" },
        if (r.oppKind == OppKind.WORK && r.conditions.isNotEmpty()) meets(r.conditions) else null,
    )

    private fun meets(conditions: List<Condition>): String {
        val short = conditions.filter { it.verdict == Verdict.SHORT }
        val met = "You meet ${conditions.count { it.verdict == Verdict.MET }} of ${conditions.size}."
        return if (short.isEmpty()) met else "$met Short of: ${short.joinToString { it.text }}."
    }

    private fun verdictWords(verdict: Verdict) = when (verdict) {
        Verdict.MET -> "You meet this"
        Verdict.SHORT -> "Short of this"
        Verdict.UNKNOWN -> "Not sure"
    }

    /** "Couldn't find out: pay, cost and deadline." */
    private fun missing(unknown: List<String>): String? {
        if (unknown.isEmpty()) return null
        val list = if (unknown.size == 1) unknown[0] else unknown.dropLast(1).joinToString() + " and " + unknown.last()
        return "Couldn't find out: $list."
    }

    /** "You qualify", "Check: 2 things", or "Short of: …" from the verdicts. null when no condition is known. */
    private fun qualify(conditions: List<Condition>): String? {
        val short = conditions.filter { it.verdict == Verdict.SHORT }
        val unknown = conditions.count { it.verdict == Verdict.UNKNOWN }
        return when {
            conditions.isEmpty() -> null
            short.isNotEmpty() -> "Short of: " + short.joinToString { it.text }
            unknown == 0 -> "You qualify"
            else -> "Check: $unknown ${if (unknown == 1) "thing" else "things"}"
        }
    }

    private companion object {
        const val SOON_DAYS = 30L
        const val RED_DAYS = 3L
        const val UNDO_SECONDS = 6L
    }
}

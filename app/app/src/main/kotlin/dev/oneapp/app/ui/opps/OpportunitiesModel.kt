package dev.oneapp.app.ui.opps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import dev.oneapp.core.model.Verdict
import dev.oneapp.core.opps.Conditions
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.OppRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The chips over the list: one kind, or the interested ones. null on the state = all of them. */
enum class OppChip(val label: String) { INTERESTED("Interested"), WORK("Work"), FUNDING("Funding"), BUILD("To build for"), EVENTS("Events") }

/** One card, its words made: title, what it is, the line of pay, cost and place, a close date in its own colour, and a muted line: what I qualify for and its state. */
data class OppItem(val id: String, val title: String, val kind: OppKind, val state: OppState, val what: String?, val line: String?, val muted: String?,
    val urgent: String?, val qualify: String?, val url: String?)

/** What the screen shows. The groups are in order: open, not for me as far as I can tell, done and closed, you said no. */
data class OppsState(
    val loading: Boolean = true, val today: LocalDate = LocalDate.of(1970, 1, 1), val chip: OppChip? = null, val filter: Filter = Filter(),
    val open: List<OppItem> = emptyList(), val notForMe: List<OppItem> = emptyList(), val done: List<OppItem> = emptyList(),
    val declined: List<OppItem> = emptyList(), val undo: OppUndo? = null,
)

/** A line that Undo can take back: logId null = nothing to take back (a message only). */
data class OppUndo(val line: String, val logId: String?)

sealed interface OppEvent {
    data class Chip(val chip: OppChip?) : OppEvent
    data class SetFilter(val filter: Filter) : OppEvent
    /** why = the reason given under "Why not?", when this is Not for me. */
    data class Set(val id: String, val state: OppState, val why: String? = null) : OppEvent
    data class OpenPage(val url: String) : OppEvent
    data object Undo : OppEvent
    data object Look : OppEvent
}

/** The list of opportunities: groups, chips and the filter. It holds no logic of its own beyond the order and the words; actions go through the runner. */
class OpportunitiesModel(private val graph: AppGraph) : ViewModel() {
    private val chip = MutableStateFlow<OppChip?>(null)
    private val filter = MutableStateFlow(Filter())
    private val undo = MutableStateFlow<OppUndo?>(null)
    private var fading: Job? = null

    val state: StateFlow<OppsState> = combine(graph.db.opportunityQueries().list(), chip, filter, undo) { rows, c, f, u -> build(rows, c, f, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OppsState())

    fun on(event: OppEvent) {
        when (event) {
            is OppEvent.Chip -> chip.value = event.chip
            is OppEvent.SetFilter -> { remember(event.filter); filter.value = event.filter }
            is OppEvent.Set -> run(Action.SetOpportunity(event.id, event.state), event.why)
            is OppEvent.OpenPage -> Unit
            OppEvent.Undo -> undo.value?.logId?.let { run(Action.UndoEntry(it), null) }
            OppEvent.Look -> run(Action.CheckNow(), null)
        }
    }

    /** Each filter that is set counts as used once: the chips at the top move up when I use them most. */
    private fun remember(next: Filter) {
        val before = filter.value
        val used = buildList {
            if (next.topicId != before.topicId && next.topicId != null) add(FilterKey.TOPIC)
            if (next.kinds != before.kinds && next.kinds.isNotEmpty()) add(FilterKey.KIND)
            if (next.deadline != before.deadline && next.deadline != null) add(FilterKey.DEADLINE)
        }
        viewModelScope.launch { used.forEach { graph.status.ok("filter:${it.name.lowercase()}") } }
    }

    private fun run(action: Action, why: String?) {
        viewModelScope.launch {
            val result = try {
                graph.runner.run(action, why = why).let { OppUndo(it.line, it.logId) }
            } catch (e: CantDo) {
                OppUndo(e.message!!, null)
            }
            undo.value = result
            fading?.cancel()
            fading = launch { delay(UNDO_SECONDS * 1_000); undo.value = null }
        }
    }

    private fun build(rows: List<OppRow>, chip: OppChip?, filter: Filter, undo: OppUndo?): OppsState {
        val today = graph.clock.today()
        val shown = rows.filter { matches(it, chip, filter, today) }.sortedWith(
            compareBy<OppRow> { if (soon(it, today)) 0 else 1 }.thenBy(nullsLast()) { if (soon(it, today)) it.deadline else null }.thenByDescending { it.fit })
        val (live, done) = shown.partition { it.state != OppState.DONE && it.state != OppState.CLOSED && it.state != OppState.NOT_FOR_ME }
        val (notFit, open) = live.partition { Conditions.cantBeDone(it.conditions) }
        return OppsState(
            loading = false, today = today, chip = chip, filter = filter,
            open = open.map { item(it, today) }, notForMe = notFit.map { item(it, today) },
            done = done.filter { it.state != OppState.NOT_FOR_ME }.map { item(it, today) }, declined = shown.filter { it.state == OppState.NOT_FOR_ME }.map { item(it, today) },
            undo = undo,
        )
    }

    private fun matches(r: OppRow, chip: OppChip?, filter: Filter, today: LocalDate): Boolean {
        val chipOk = when (chip) {
            null -> true
            OppChip.INTERESTED -> r.state == OppState.INTERESTED
            OppChip.WORK -> r.oppKind == OppKind.WORK
            OppChip.FUNDING -> r.oppKind == OppKind.FUNDING
            OppChip.BUILD -> r.oppKind == OppKind.GAP
            OppChip.EVENTS -> r.oppKind == OppKind.EVENT
        }
        val kindOk = filter.kinds.isEmpty() || r.oppKind.name in filter.kinds
        val topicOk = filter.topicId == null || r.topicId == filter.topicId
        val deadlineOk = filter.deadline == null || r.deadline?.let { days(it, today) in 0..filter.deadline!!.toLong() } == true
        return chipOk && kindOk && topicOk && deadlineOk
    }

    private fun days(deadline: String, today: LocalDate): Long = runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(deadline)) }.getOrDefault(-1L)

    /** Closes within 30 days, so it goes first and shows its date. */
    private fun soon(r: OppRow, today: LocalDate): Boolean = r.deadline?.let { days(it, today) in 0..SOON_DAYS } == true

    private fun item(r: OppRow, today: LocalDate): OppItem {
        val pay = r.pay?.let { "Pays $it" }
        val cost = r.cost?.let { "Costs $it" }
        val place = r.where ?: if (r.remote == true) "Online" else null
        val urgent = r.deadline?.takeIf { soon(r, today) }?.let { "Closes ${DATE.format(LocalDate.parse(it))}" }
        val qualify = qualify(r.conditions)
        val stateWord = when (r.state) { OppState.INTERESTED -> "Interested"; OppState.IN_PROGRESS -> "On it"; else -> null }
        return OppItem(r.id, r.title, r.oppKind, r.state, r.what.takeIf { it.isNotBlank() }, listOfNotNull(pay, cost, place).joinToString(" · ").takeIf { it.isNotEmpty() },
            listOfNotNull(qualify, stateWord).joinToString(" · ").takeIf { it.isNotEmpty() }, urgent, qualify, r.url)
    }

    /** "You qualify", "Check: 2 things", or "Short of: …" from the verdicts. Empty when nothing is known yet. */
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
        const val UNDO_SECONDS = 6L
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}

package dev.oneapp.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.Item
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.tasks.TimeWords
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The one thing to do now. step = a written next step with no task yet; Start on it counts the time on its project. */
data class NextCardView(val taskId: String?, val projectId: String?, val text: String, val project: String?, val minutes: Int?, val reason: String)

/**
 * Next card: the card, its chips when they are on, and the closing words once nothing more fits. closing is derived from the stored swaps,
 * so it holds after a restart too: the sixth swap key is the one that says that's all.
 */
data class NextCardState(
    val loading: Boolean = true,
    val card: NextCardView? = null,
    val chipsShown: Boolean = false,
    val chosen: Set<ChipKind> = emptySet(),
    val closing: Boolean = false,
)

sealed interface NextEvent {
    data object Start : NextEvent
    data object SomethingElse : NextEvent
    data class ToggleChip(val chip: ChipKind) : NextEvent
}

/** The two time chips exclude each other, and so do the two energy chips. */
private val TIME_CHIPS = setOf(ChipKind.FIFTEEN, ChipKind.HOUR)
private val ENERGY_CHIPS = setOf(ChipKind.LOW, ChipKind.HIGH)

/**
 * The Next card (H4.1). Next.list gives the items, Next.pick chooses the one with the best score that fits the chips and was not swapped away today.
 * The swaps are kept in status "next:skipped" as "day|key,key", the chips in "next:chips" as "time|CHIP,CHIP" (three hours).
 */
class NextModel(private val graph: AppGraph, private val run: suspend (Action) -> Unit = { graph.runner.run(it) }) : ViewModel() {
    private val _state = MutableStateFlow(NextCardState())
    val state: StateFlow<NextCardState> = _state

    /** One tap at a time: each one reads what is stored and writes it back. */
    private val taps = Mutex()

    init {
        val db = graph.db
        val changes: List<Flow<Unit>> = listOf(
            db.taskQueries().open().map { },
            db.taskQueries().projects().map { },
            db.appQueries().statuses().map { },
            flow { while (true) { emit(Unit); delay(30_000) } },
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build() } }
    }

    private suspend fun build(): NextCardState {
        val now = graph.clock.now()
        val today = graph.clock.today()
        val tasks = graph.db.taskQueries().open().first()
        val projects = graph.db.taskQueries().projects().first()
        val list = Next.list(tasks.map { it.toNext(graph.clock::dayOf) }, projects.map { it.toNext(graph.clock::dayOf) }, today, graph.settings.get(Settings.taskListShort))
        val items = list.shown + list.more
        val chips = readNextChips(graph, now)
        val skipped = readNextSkipped(graph, today)
        val closed = skipped.size >= CLOSED_AT
        val pick = if (closed) null else Next.pick(items, minutesOf(chips), energyOf(chips), skipped)
        val byId = projects.associateBy { it.id }
        val card = pick?.let { view(it, byId[it.projectId]?.title, chips) }
        val closing = closed || (card == null && items.isNotEmpty())
        return NextCardState(
            loading = false,
            card = card,
            chipsShown = skipped.isNotEmpty() || closing || chips.isNotEmpty(),
            chosen = chips,
            closing = closing,
        )
    }

    fun on(event: NextEvent) {
        viewModelScope.launch {
            taps.withLock {
                when (event) {
                    NextEvent.SomethingElse -> somethingElse()
                    is NextEvent.ToggleChip -> toggleChip(event.chip)
                    NextEvent.Start -> start()
                }
                _state.value = build()
            }
        }
    }

    /** A swap is kept for the day. Five swaps leave a sixth card; the sixth swap is kept too, and that makes it closed. */
    private suspend fun somethingElse() {
        val card = _state.value.card ?: return
        val today = graph.clock.today()
        val skipped = readNextSkipped(graph, today)
        if (skipped.size >= CLOSED_AT) return
        graph.status.ok("next:skipped", "$today|${(skipped + itemKey(card)).joinToString(",")}")
    }

    /** A time chip replaces the other time chip, and an energy chip the other energy chip. Tapping the one on again turns it off. */
    private suspend fun toggleChip(chip: ChipKind) {
        val now = graph.clock.now()
        val chosen = readNextChips(graph, now)
        val group = if (chip in TIME_CHIPS) TIME_CHIPS else ENERGY_CHIPS
        val next = if (chip in chosen) chosen - chip else (chosen - group) + chip
        graph.status.ok("next:chips", "$now|${next.joinToString(",") { it.name }}")
    }

    /** Start: the same actions as a task's Start on its row (see startActions). */
    private suspend fun start() {
        val card = _state.value.card ?: return
        try {
            for (a in startActions(graph, card.taskId, card.projectId, card.text, card.minutes)) run(a)
        } catch (e: CantDo) { /* the action did not happen; the card stays */ }
    }

    private fun itemKey(c: NextCardView): String = c.taskId ?: "step:${c.projectId}"

    /** "Next in Photo book · fits 15 minutes": the reason, plus the fit when a chip of minutes is on and the item's length is known. */
    private fun view(item: Item, project: String?, chips: Set<ChipKind>): NextCardView {
        val chipMinutes = minutesOf(chips)
        val length = item.minutes
        val fit = if (chipMinutes != null && length != null && length <= chipMinutes) " · fits $chipMinutes minutes" else ""
        return NextCardView(taskId = item.taskId, projectId = item.projectId, text = item.text, project = project, minutes = item.minutes, reason = item.reason + fit)
    }
}

/** One line of the Time section: a day and its minutes. */
data class TimeLine(val id: String, val line: String, val minutes: Int = 0, val day: LocalDate? = null)

/** The Time section of a project: what was counted this month and in all, the entries, and how to add time. */
data class TimeState(val loading: Boolean = true, val totals: String? = null, val entries: List<TimeLine> = emptyList(),
    val today: LocalDate? = null, val undo: UndoState? = null)

/** The Time section (T2.2): the totals come from TimeWords; Start timing is one WORK timer on the project; Add time is one entry by hand. */
class TimeModel(private val graph: AppGraph, private val projectId: String, run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val _state = MutableStateFlow(TimeState())
    val state: StateFlow<TimeState> = _state

    init {
        viewModelScope.launch {
            graph.db.taskQueries().times(projectId).map { }.conflate().collect { _state.value = build() }
        }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    private suspend fun build(): TimeState {
        val rows = graph.db.taskQueries().times(projectId).first()
        val month = graph.clock.today().toString().take(7)
        val inMonth = rows.filter { it.day.startsWith(month) }.sumOf { it.minutes }
        return TimeState(
            loading = false,
            totals = if (rows.isEmpty()) null else TimeWords.spent(inMonth, rows.sumOf { it.minutes }),
            entries = rows.map { TimeLine(it.id, line(it), it.minutes, LocalDate.parse(it.day)) },
            today = graph.clock.today(),
            undo = undoing.line.value,
        )
    }

    private fun line(e: TimeEntry): String {
        val day = LocalDate.parse(e.day).format(DAY)
        return "$day · ${e.minutes} min"
    }

    fun on(event: TimeEvent) {
        viewModelScope.launch {
            val action = when (event) {
                TimeEvent.StartTiming -> Action.StartWork(projectId)
                is TimeEvent.AddTime -> Action.AddTime(projectId, event.minutes, (event.day ?: graph.clock.today()).toString(), null)
                is TimeEvent.Change -> Action.EditTime(event.entryId, event.minutes, event.day?.toString())
                is TimeEvent.Delete -> Action.Delete(Kind.TIME_ENTRY, event.entryId)
                TimeEvent.Undo -> undoing.line.value?.logId?.let { Action.UndoEntry(it) } ?: return@launch
            }
            undoing.run(action)
            _state.value = build()
        }
    }

    private companion object { val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH) }
}

sealed interface TimeEvent {
    data object StartTiming : TimeEvent
    /** By hand; day = null is today. */
    data class AddTime(val minutes: Int, val day: LocalDate? = null) : TimeEvent
    data object Undo : TimeEvent
    /** Change an entry's minutes (EditTime; 1 to 1440) and its day; no day = it keeps the one it has. */
    data class Change(val entryId: String, val minutes: Int, val day: LocalDate? = null) : TimeEvent
    /** Delete an entry: it goes to the bin. */
    data class Delete(val entryId: String) : TimeEvent
}

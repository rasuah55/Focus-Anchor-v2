package dev.oneapp.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Energy
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.Item
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.tasks.TimeWords
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The chips under the Next card. Two are about the time a thing takes, two about the energy it needs. */
enum class ChipKind(val label: String) { FIFTEEN("15 minutes"), HOUR("An hour"), LOW("Low energy"), HIGH("Lots of energy") }

/** The one thing to do now. step = a written next step with no task yet; Start on it counts the time on its project. */
data class NextCardView(val taskId: String?, val projectId: String?, val text: String, val project: String?, val minutes: Int?, val reason: String)

/** Next card: the card, its chips when they are on, and the closing words after the last swap. */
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

/** How many times "Something else" may swap in a day; the sixth press says that's all that fits. */
const val SWAPS_A_DAY = 5

/** A chip is kept for three hours; swaps are kept for the day. */
private const val CHIPS_HOURS = 3L

/**
 * The Next card (H4.1). Next.list gives the items, Next.pick chooses the one with the best score that fits the chips and was not swapped away today.
 * The swaps are kept in status "next:skipped" as "day|key,key", the chips in "next:chips" as "time|CHIP,CHIP".
 */
class NextModel(private val graph: AppGraph, private val run: suspend (Action) -> Unit = { graph.runner.run(it) }) : ViewModel() {
    private val _state = MutableStateFlow(NextCardState())
    val state: StateFlow<NextCardState> = _state
    private var closed = false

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
        val chips = readChips(now)
        val skipped = readSkipped(today)
        val pick = Next.pick(items, minutesOf(chips), energyOf(chips), skipped)
        val byId = projects.associateBy { it.id }
        val card = if (closed) null else pick?.let { view(it, byId[it.projectId]?.title, chips) }
        return NextCardState(
            loading = false,
            card = card,
            chipsShown = chipsOn(now),
            chosen = chips,
            closing = closed || (card == null && items.isNotEmpty() && skipped.isNotEmpty()),
        )
    }

    fun on(event: NextEvent) {
        viewModelScope.launch {
            when (event) {
                NextEvent.SomethingElse -> somethingElse()
                is NextEvent.ToggleChip -> {
                    val now = graph.clock.now()
                    val chosen = _state.value.chosen.let { if (event.chip in it) it - event.chip else it + event.chip }
                    graph.status.ok("next:chips", "$now|${chosen.joinToString(",") { it.name }}")
                }
                NextEvent.Start -> start()
            }
            _state.value = build()
        }
    }

    /** The first press also brings the chips, and keeps them for three hours. The swap itself is not logged. */
    private suspend fun somethingElse() {
        val card = _state.value.card ?: return
        val today = graph.clock.today()
        val skipped = readSkipped(today)
        if (skipped.size >= SWAPS_A_DAY) { closed = true; return }
        val key = itemKey(card)
        graph.status.ok("next:skipped", "$today|${(skipped + key).joinToString(",")}")
        if (!chipsOn(graph.clock.now())) graph.status.ok("next:chips", "${graph.clock.now()}|")
    }

    /** Start: a countdown of the task's minutes (else the usual length), and the task is started. A step counts its time on its project. */
    private suspend fun start() {
        val card = _state.value.card ?: return
        try {
            val id = card.taskId
            if (id != null) {
                run(Action.StartCountdown(minutes = card.minutes ?: graph.settings.get(Settings.countdownMinutes), label = card.text,
                    targetKind = dev.oneapp.core.model.Kind.TASK, targetId = id))
                run(Action.SetTaskState(id, TaskState.STARTED))
            } else card.projectId?.let { run(Action.StartWork(it)) }
        } catch (e: CantDo) { /* the action did not happen; the card stays */ }
    }

    private suspend fun readChips(now: Long): Set<ChipKind> {
        val row = graph.status.get("next:chips")?.detail ?: return emptySet()
        if (!chipsOn(now)) return emptySet()
        return row.substringAfter('|').split(',').filter { it.isNotBlank() }.mapNotNull { runCatching { ChipKind.valueOf(it) }.getOrNull() }.toSet()
    }

    private suspend fun chipsOn(now: Long): Boolean {
        val row = graph.status.get("next:chips")?.detail ?: return false
        val at = row.substringBefore('|').toLongOrNull() ?: return false
        return now - at < CHIPS_HOURS * 3_600_000L
    }

    private suspend fun readSkipped(today: LocalDate): Set<String> {
        val row = graph.status.get("next:skipped")?.detail ?: return emptySet()
        if (row.substringBefore('|') != today.toString()) return emptySet()
        return row.substringAfter('|').split(',').filter { it.isNotBlank() }.toSet()
    }

    private fun minutesOf(chips: Set<ChipKind>): Int? = when {
        ChipKind.FIFTEEN in chips -> 15
        ChipKind.HOUR in chips -> 60
        else -> null
    }

    private fun energyOf(chips: Set<ChipKind>): Energy? = when {
        ChipKind.LOW in chips -> Energy.LOW
        ChipKind.HIGH in chips -> Energy.HIGH
        else -> null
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
data class TimeLine(val id: String, val line: String)

/** The Time section of a project: what was counted this month and in all, the entries, and how to add time. */
data class TimeState(val loading: Boolean = true, val totals: String? = null, val entries: List<TimeLine> = emptyList())

/** The Time section (T2.2): the totals come from TimeWords; Start timing is one WORK timer on the project; Add time is one entry by hand. */
class TimeModel(private val graph: AppGraph, private val projectId: String, private val run: suspend (Action) -> Unit = { graph.runner.run(it) }) : ViewModel() {
    private val _state = MutableStateFlow(TimeState())
    val state: StateFlow<TimeState> = _state

    init {
        viewModelScope.launch {
            graph.db.taskQueries().times(projectId).map { }.conflate().collect { _state.value = build() }
        }
    }

    private suspend fun build(): TimeState {
        val rows = graph.db.taskQueries().times(projectId).first()
        val month = graph.clock.today().toString().take(7)
        val inMonth = rows.filter { it.day.startsWith(month) }.sumOf { it.minutes }
        return TimeState(
            loading = false,
            totals = if (rows.isEmpty()) null else TimeWords.spent(inMonth, rows.sumOf { it.minutes }),
            entries = rows.map { TimeLine(it.id, line(it)) },
        )
    }

    private fun line(e: TimeEntry): String {
        val day = LocalDate.parse(e.day).format(DAY)
        return "$day · ${e.minutes} min"
    }

    fun on(event: TimeEvent) {
        viewModelScope.launch {
            try {
                when (event) {
                    TimeEvent.StartTiming -> run(Action.StartWork(projectId))
                    is TimeEvent.AddTime -> run(Action.AddTime(projectId, event.minutes, graph.clock.today().toString(), null))
                }
            } catch (e: CantDo) { /* the action did not happen */ }
            _state.value = build()
        }
    }

    private companion object { val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH) }
}

sealed interface TimeEvent {
    data object StartTiming : TimeEvent
    data class AddTime(val minutes: Int) : TimeEvent
}

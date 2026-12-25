package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.tasks.CheckBackSheet
import dev.oneapp.app.ui.tasks.RemindSheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.tasks.ReminderWords
import dev.oneapp.core.today
import dev.oneapp.data.Store
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** A reminder or check back that waits. [label] = what it is for. */
data class ReminderView(val timerId: String, val checkBack: Boolean, val line: String, val label: String, val at: Long)

/**
 * Whether a timer still has something to be about. One whose thing is binned, gone, done or dropped says nothing, and neither does a check
 * back on a finding I dismissed since; the row stays, so Undo brings it back (T2.1).
 */
suspend fun stands(store: Store, t: Timer): Boolean {
    val id = t.targetId ?: return true
    suspend fun <T : KeptRow> there(table: Table<T>): T? = store.get(table, id)?.takeIf { it.deletedAt == null }
    suspend fun projectThere(pid: String) = store.get(Tables.project, pid)?.takeIf { it.deletedAt == null }
        ?.let { it.state != ProjectState.FINISHED && it.state != ProjectState.DROPPED } == true
    return when (t.targetKind) {
        Kind.TASK -> there(Tables.task)?.let { task ->
            task.state != TaskState.DONE && task.state != TaskState.DROPPED && task.projectId?.let { projectThere(it) } != false
        } == true
        Kind.PROJECT -> projectThere(id)
        Kind.NOTE -> there(Tables.note) != null
        Kind.TOPIC -> there(Tables.topic) != null
        Kind.DECISION -> there(Tables.decision) != null
        Kind.GOAL -> there(Tables.goal) != null
        Kind.FINDING -> {
            val finding = there(Tables.finding)
            val opp = store.get(Tables.opportunity, id)?.state
            finding != null && opp != OppState.DONE && opp != OppState.NOT_FOR_ME &&
                !(t.kind == TimerKind.CHECK_BACK && finding.state == FindingState.DISMISSED)
        }
        else -> true
    }
}

/** The reminders and check backs that wait, soonest first. */
suspend fun reminderViews(graph: AppGraph, timers: List<Timer>): List<ReminderView> {
    val today = graph.clock.today()
    return timers.filter { (it.kind == TimerKind.REMINDER || it.kind == TimerKind.CHECK_BACK) && it.state == TimerState.WAITING && it.fireAt != null }
        .filter { stands(graph.store, it) }
        .sortedBy { it.fireAt }
        .map {
            val checkBack = it.kind == TimerKind.CHECK_BACK
            ReminderView(it.id, checkBack, ReminderWords.line(checkBack, it.fireAt!!, today, graph.clock.zone()), it.label, it.fireAt!!)
        }
}

/** A check back is for a day; it keeps noon of it. */
fun checkBackAt(day: LocalDate, zone: ZoneId): Long = day.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

/** One line for one reminder. A tap opens **Move it** (the sheet it was set with) and **Take it away**. [about] stands above the line. */
@Composable fun ReminderRow(r: ReminderView, nowMs: Long, zone: ZoneId, onMove: (Long) -> Unit, onTakeAway: () -> Unit, about: String? = null) {
    var choosing by rememberSaveable(r.timerId) { mutableStateOf(false) }
    var moving by rememberSaveable(r.timerId) { mutableStateOf(false) }
    Line(about?.takeIf { it.isNotBlank() } ?: r.line, { choosing = true }, leads = false, under = r.line.takeIf { !about.isNullOrBlank() })
    if (choosing) Sheet({ choosing = false }) {
        Text(r.line, Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        Line("Move it", { choosing = false; moving = true }, leads = false)
        Line("Take it away", { choosing = false; onTakeAway() }, leads = false)
    }
    if (!moving) return
    if (r.checkBack) CheckBackSheet(Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate(), onPick = { onMove(checkBackAt(it, zone)) }) { moving = false }
    else RemindSheet(nowMs, zone, at = r.at, onPick = { day, time -> onMove(day.atTime(time).atZone(zone).toInstant().toEpochMilli()) }) { moving = false }
}

/** The reminders of one thing, on its card or page, with the line and Undo after a change. */
data class RemindersState(val rows: List<ReminderView> = emptyList(), val nowMs: Long = 0, val zone: ZoneId = ZoneId.systemDefault(), val undo: UndoState? = null)

sealed interface ReminderEvent {
    data class Move(val timerId: String, val at: Long) : ReminderEvent
    data class TakeAway(val timerId: String) : ReminderEvent
    data class RemindAt(val label: String, val at: Long) : ReminderEvent
    data class CheckBack(val label: String, val day: LocalDate) : ReminderEvent
    data object Undo : ReminderEvent
}

/** **Remind me** and **Check back** for the thing [kind] [id], and what of them waits. */
class RemindersModel(private val graph: AppGraph, private val kind: Kind, private val id: String,
    run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val _state = MutableStateFlow(RemindersState(nowMs = graph.clock.now(), zone = graph.clock.zone()))
    val state: StateFlow<RemindersState> = _state

    init {
        viewModelScope.launch {
            // Every half minute too, so that "today" and the line's weekday stay right.
            merge(graph.db.taskQueries().timers().map { }, undoing.line.map { }, flow { while (true) { emit(Unit); delay(30_000) } }).conflate().collect {
                val mine = graph.db.taskQueries().timersOf(kind, id)
                _state.value = RemindersState(reminderViews(graph, mine), graph.clock.now(), graph.clock.zone(), undoing.line.value)
            }
        }
    }

    fun on(event: ReminderEvent) {
        viewModelScope.launch {
            val action = when (event) {
                is ReminderEvent.Move -> Action.MoveReminder(event.timerId, event.at)
                is ReminderEvent.TakeAway -> Action.Delete(Kind.TIMER, event.timerId)
                is ReminderEvent.RemindAt -> Action.SetReminder(event.at, event.label, kind, id)
                is ReminderEvent.CheckBack -> Action.CheckBack(event.day.toString(), kind, id, event.label)
                ReminderEvent.Undo -> undoing.line.value?.logId?.let { Action.UndoEntry(it) } ?: return@launch
            }
            undoing.run(action)
        }
    }
}

@Composable fun ThingReminders(state: RemindersState, on: (ReminderEvent) -> Unit) {
    if (state.rows.isEmpty() && state.undo == null) return
    Column {
        state.rows.forEach { r ->
            ReminderRow(r, state.nowMs, state.zone, { on(ReminderEvent.Move(r.timerId, it)) }, { on(ReminderEvent.TakeAway(r.timerId)) })
        }
        state.undo?.let { u -> UndoLine(u.line, u.logId?.let { { on(ReminderEvent.Undo) } }) }
    }
}

/** The model of one thing's reminders. The app gives it; without it a card shows none. */
val LocalReminders = staticCompositionLocalOf<(@Composable (Kind, String) -> RemindersModel)?> { null }

/** The thing's reminder lines. */
@Composable fun Reminded(kind: Kind, id: String) {
    val model = LocalReminders.current?.invoke(kind, id) ?: return
    val state by model.state.collectAsStateWithLifecycle()
    ThingReminders(state, model::on)
}

/** **Remind me**: day and time, and it rings. */
@Composable fun RemindAsk(kind: Kind, id: String, label: String, onDone: () -> Unit) {
    val model = LocalReminders.current?.invoke(kind, id) ?: return
    val state by model.state.collectAsStateWithLifecycle()
    val now = remember { state.nowMs }
    RemindSheet(now, state.zone, onPick = { day, time -> model.on(ReminderEvent.RemindAt(label, day.atTime(time).atZone(state.zone).toInstant().toEpochMilli())) },
        onDismiss = onDone)
}

/** **Check back**: quiet, it shows on Today from that day. */
@Composable fun CheckBackAsk(kind: Kind, id: String, label: String, onDone: () -> Unit) {
    val model = LocalReminders.current?.invoke(kind, id) ?: return
    val state by model.state.collectAsStateWithLifecycle()
    CheckBackSheet(Instant.ofEpochMilli(state.nowMs).atZone(state.zone).toLocalDate(),
        onPick = { model.on(ReminderEvent.CheckBack(label, it)) }, onDismiss = onDone)
}

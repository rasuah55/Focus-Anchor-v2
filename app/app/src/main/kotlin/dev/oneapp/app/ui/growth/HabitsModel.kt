package dev.oneapp.app.ui.growth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.growth.HabitNow
import dev.oneapp.core.model.Kind
import dev.oneapp.core.today
import dev.oneapp.data.query.HabitRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One of the last 21 days: ticked, paused by a break, and whether a tap may change it (today and the 7 before). */
data class DayDot(val day: LocalDate, val ticked: Boolean, val paused: Boolean, val tappable: Boolean)

/** One habit as the sheet and Today show it. strength is only for ordering: it is never written on screen. */
data class HabitLine(
    val id: String, val title: String, val times: Int, val windowDays: Int, val line: String,
    val doneToday: Boolean, val dueToday: Boolean, val strength: Int, val dots: List<DayDot>, val remindAt: String? = null,
)

/** habits = every habit that isn't binned; due = the ones due today, weakest first. */
data class HabitsState(val loading: Boolean = true, val habits: List<HabitLine> = emptyList(), val due: List<HabitLine> = emptyList(), val undo: UndoState? = null)

sealed interface HabitsEvent {
    data class Tick(val habitId: String, val day: LocalDate, val done: Boolean) : HabitsEvent
    /** A break, offered as today to three days on. */
    data class Break(val habitId: String, val from: String, val until: String) : HabitsEvent
    data class Add(val title: String, val times: Int, val windowDays: Int, val remindAt: String = "") : HabitsEvent
    data class Change(val habitId: String, val title: String, val times: Int, val windowDays: Int, val remindAt: String = "") : HabitsEvent
    data class Delete(val habitId: String) : HabitsEvent
    data object Undo : HabitsEvent
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
/** The habits of Goals, habits and study (H2.1). Counts come from Habits.of; the screen only shows them. */
class HabitsModel(private val graph: AppGraph) : ViewModel() {
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }

    /** The habits with the day they are counted for; asked again when the day changes. */
    private val habits = halfMinute().map { graph.clock.today() }.distinctUntilChanged()
        .flatMapLatest { today -> graph.db.growthQueries().habits(since(today)).map { today to it } }

    val state: StateFlow<HabitsState> = combine(habits, undoing.line) { (today, rows), u ->
        val lines = rows.map { line(it, today) }
        HabitsState(false, lines, lines.filter { it.dueToday }.sortedBy { it.strength }, u)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitsState())

    fun on(event: HabitsEvent) {
        when (event) {
            is HabitsEvent.Tick -> run(Action.TickHabit(event.habitId, event.day.toString(), event.done))
            is HabitsEvent.Break -> run(Action.BreakHabit(event.habitId, event.from, event.until))
            is HabitsEvent.Add -> run(Action.AddHabit(event.title, event.times, event.windowDays, event.remindAt))
            is HabitsEvent.Change -> run(Action.EditHabit(event.habitId, title = event.title, times = event.times, windowDays = event.windowDays, remindAt = event.remindAt))
            is HabitsEvent.Delete -> run(Action.Delete(Kind.HABIT, event.habitId))
            HabitsEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun run(action: Action) { viewModelScope.launch { undoing.run(action) } }

    private fun line(row: HabitRow, today: LocalDate): HabitLine {
        val now: HabitNow = row.now(today)
        val ticked = row.tickedDays()
        val breaks = row.breakRanges()
        val dots = (0 until DOTS).map { back ->
            val day = today.minusDays(back.toLong())
            DayDot(day, day in ticked, paused = breaks.any { day in it }, tappable = back <= EDITABLE_BACK)
        }.reversed()
        return HabitLine(
            id = row.id, title = row.title, times = row.times, windowDays = row.windowDays, line = habitWords(now, row.windowDays),
            doneToday = today in ticked, dueToday = now.dueToday, strength = now.strength, dots = dots, remindAt = row.remindAt,
        )
    }

    companion object {
        const val DOTS = 21
        const val EDITABLE_BACK = 7
        const val BREAK_DAYS = 3L
        private val BREAK_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

        /** The ticks and breaks the sums need: 34 days back is the longest look the strength takes. */
        fun since(today: LocalDate): String = today.minusDays(34).toString()

        /** "4 of the last 7 days. On track." and the other lines of a habit; a break says when it ends. */
        fun habitWords(now: HabitNow, windowDays: Int, until: LocalDate? = now.onBreakUntil): String = when {
            until != null -> "On a break until ${until.format(BREAK_DAY)}."
            now.done >= now.need -> "${now.done} of the last $windowDays days. On track."
            now.dueToday -> "${now.done} of the last $windowDays days. Today keeps it on track."
            else -> "${now.done} of the last $windowDays days."
        }
    }
}

package dev.oneapp.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerState
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.Item
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.tasks.NextProject
import dev.oneapp.core.tasks.NextTask
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.QuickLine
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One row of the short list. step = a written next step that is not a task yet: it shows "Make it a task" instead of a box. */
data class TaskRow(
    val key: String, val taskId: String?, val projectId: String?, val text: String, val reason: String, val minutes: String?,
    val step: Boolean, val red: Boolean,
)

/** The question about a task that keeps being put off. Its three buttons are the three things it can do. */
data class SlippingView(val askId: String, val taskId: String, val title: String, val why: String)

/** The "Smaller steps" sheet: its steps as the rules or the AI gave them. aiMayRun = "Use AI for this" is offered. */
data class SmallerView(val taskId: String, val title: String, val steps: List<String>, val sensitive: Boolean)

/** Tasks: what needs doing. Soon, Started, Next steps, then the rest folded behind a count. */
data class TasksState(
    val loading: Boolean = true,
    val timer: TimerView? = null,
    val slipping: SlippingView? = null,
    val soon: List<TaskRow> = emptyList(),
    val started: List<TaskRow> = emptyList(),
    val next: List<TaskRow> = emptyList(),
    val more: Int = 0,
    val smaller: SmallerView? = null,
    val moving: String? = null,                 // the task whose "Move" choices are open
    val aiOn: Boolean = true,
) {
    val empty: Boolean get() = soon.isEmpty() && started.isEmpty() && next.isEmpty() && more == 0 && timer == null
}

/** Where a task moves to from "Move". */
enum class MoveTo { TOMORROW, THIS_WEEKEND, NEXT_WEEK }

/** The three answers to the slipping question: Make it smaller and Pick a day act and then answer no; Let it go answers yes. */
enum class SlipChoice { SMALLER, DAY, LET_GO }

sealed interface TasksEvent {
    data class Tick(val taskId: String) : TasksEvent
    data class Start(val taskId: String) : TasksEvent
    data class Add(val line: String) : TasksEvent
    data class MakeTask(val text: String, val projectId: String?) : TasksEvent
    data class OpenMove(val taskId: String) : TasksEvent
    data class MoveTask(val taskId: String, val to: MoveTo) : TasksEvent
    data object CloseMove : TasksEvent
    data class OpenSmaller(val taskId: String) : TasksEvent
    data object CloseSmaller : TasksEvent
    data class AddSteps(val taskId: String, val steps: List<String>) : TasksEvent
    data class UseAi(val taskId: String) : TasksEvent
    data class Answer(val askId: String, val taskId: String, val choice: SlipChoice) : TasksEvent
    data class Pause(val timerId: String) : TasksEvent
    data class Resume(val timerId: String) : TasksEvent
    data class Stop(val timerId: String) : TasksEvent
}

/** The fixed three steps for a task when the AI is off, or for a sensitive one before "Use AI for this". */
val THREE_STEPS = listOf("Open what you need for it", "Do the first ten minutes", "Write down what's next")

/**
 * Tasks as one list. The short list comes from Next.list; the groups and the words are worked out here. Every change is one action through the runner,
 * so the handlers (and their undo) are the real ones. Only the clock, the AI and the phone are pretended in tests.
 */
class TasksModel(private val graph: AppGraph, private val run: suspend (Action) -> Unit = { graph.runner.run(it) }) : ViewModel() {
    private val _state = MutableStateFlow(TasksState())
    val state: StateFlow<TasksState> = _state

    init {
        val db = graph.db
        val changes: List<Flow<Unit>> = listOf(
            db.taskQueries().open().map { },
            db.taskQueries().projects().map { },
            db.taskQueries().timers().map { },
            db.waitingQueries().asks().map { },
            graph.settings.flow(Settings.aiOn).map { },
            graph.settings.flow(Settings.taskListShort).map { },
            flow { while (true) { emit(Unit); delay(30_000) } },
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build(_state.value) } }
    }

    private suspend fun build(old: TasksState): TasksState {
        val clock = graph.clock
        val now = clock.now()
        val today = clock.today()
        val tasks = graph.db.taskQueries().open().first()
        val projects = graph.db.taskQueries().projects().first()
        val timers = graph.db.taskQueries().timers().first()
        val asks = graph.db.waitingQueries().asks().first()
        val short = graph.settings.get(Settings.taskListShort)
        val list = Next.list(tasks.map { it.toNext(clock::dayOf) }, projects.map { it.toNext(clock::dayOf) }, today, short)
        val byId = tasks.associateBy { it.id }
        val projectTitles = projects.associateBy { it.id }
        val rows = list.shown.map { row(it, byId) }
        val soon = rows.filter { it.group == Group.SOON }
        val started = rows.filter { it.group == Group.STARTED }
        val next = rows.filter { it.group == Group.NEXT }
        val running = timers.firstOrNull { it.state == TimerState.RUNNING || it.state == TimerState.PAUSED }
        val slip = asks.firstOrNull { it.kind == AskKind.SLIPPING_TASK }?.let { ask ->
            val task = ask.aboutId?.let { byId[it] }
            SlippingView(ask.id, ask.aboutId.orEmpty(), ask.title, ask.why).takeIf { task != null }
        }
        return TasksState(
            loading = false,
            timer = running?.let { timerView(it, projectTitles[it.projectId]?.title, now) },
            slipping = slip,
            soon = soon.map { it.row }, started = started.map { it.row }, next = next.map { it.row },
            more = list.more.size,
            smaller = old.smaller,
            moving = old.moving,
            aiOn = graph.settings.get(Settings.aiOn),
        )
    }

    fun on(event: TasksEvent) {
        when (event) {
            TasksEvent.CloseSmaller -> _state.value = _state.value.copy(smaller = null)
            TasksEvent.CloseMove -> _state.value = _state.value.copy(moving = null)
            is TasksEvent.OpenMove -> _state.value = _state.value.copy(moving = event.taskId)
            is TasksEvent.OpenSmaller -> viewModelScope.launch { openSmaller(event.taskId, aiMayRun = true) }
            is TasksEvent.UseAi -> viewModelScope.launch { openSmaller(event.taskId, aiMayRun = true, sensitiveOk = true) }
            is TasksEvent.Answer -> viewModelScope.launch {
                when (event.choice) {
                    SlipChoice.LET_GO -> send(Action.AnswerAsk(listOf(event.askId), true))
                    SlipChoice.SMALLER -> { send(Action.AnswerAsk(listOf(event.askId), false)); openSmaller(event.taskId, aiMayRun = true) }
                    SlipChoice.DAY -> { send(Action.AnswerAsk(listOf(event.askId), false)); _state.value = _state.value.copy(moving = event.taskId) }
                }
            }
            else -> viewModelScope.launch { send(actionFor(event)) }
        }
    }

    private suspend fun actionFor(event: TasksEvent): Action = when (event) {
        is TasksEvent.Tick -> Action.SetTaskState(event.taskId, TaskState.DONE)
        is TasksEvent.Start -> Action.SetTaskState(event.taskId, TaskState.STARTED)
        is TasksEvent.Add -> quickAction(event.line)
        is TasksEvent.MakeTask -> Action.AddTask(text = event.text, projectId = event.projectId)
        is TasksEvent.MoveTask -> Action.EditTask(event.taskId, doOn = moveDay(event.to).toString())
        is TasksEvent.AddSteps -> Action.SplitTask(event.taskId, event.steps)
        is TasksEvent.Pause -> Action.PauseTimer(event.timerId)
        is TasksEvent.Resume -> Action.ResumeTimer(event.timerId)
        is TasksEvent.Stop -> Action.StopTimer(event.timerId)
        else -> error("handled above: $event")
    }

    private suspend fun send(action: Action) {
        try { run(action) } catch (e: CantDo) { /* the action did not happen; nothing is shown yet */ }
    }

    /** One typed line becomes one task: the words, its project, its days, its length and its repeat (QuickLine.parse does the reading). */
    private suspend fun quickAction(line: String): Action {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(graph.clock.now()), graph.clock.zone())
        val projects = graph.db.taskQueries().projects().first().map { ProjectName(it.id, it.title) }
        val q = QuickLine.parse(line, now, projects)
        return Action.AddTask(text = q.text, projectId = q.projectId, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes, repeat = q.repeat)
    }

    /** "Make it smaller": the AI splits it when it may (AI on, and not sensitive, or I said so); otherwise the three fixed steps. */
    private suspend fun openSmaller(taskId: String, aiMayRun: Boolean, sensitiveOk: Boolean = false) {
        val task = graph.db.taskQueries().task(taskId).first() ?: return
        val projects = graph.db.taskQueries().projects().first()
        val project = projects.firstOrNull { it.id == task.projectId }
        val sensitive = project?.sensitive == true
        val aiSteps = if (aiMayRun && graph.settings.get(Settings.aiOn) && (!sensitive || sensitiveOk)) splitWithAi(task, project, sensitive) else null
        _state.value = _state.value.copy(smaller = SmallerView(task.id, task.text, aiSteps ?: THREE_STEPS, sensitive = sensitive && aiSteps == null))
    }

    /** The AI's steps, or null when it gave none that fit (2 to 5). A sensitive task's project name is never sent. */
    private suspend fun splitWithAi(task: Task, project: Project?, sensitive: Boolean): List<String>? {
        val input = "Task: ${task.text}" + (project?.takeIf { !it.sensitive }?.let { "\nProject: ${it.title}" } ?: "")
        return graph.aiDesk.ask(Jobs.splitTask, input, group = "task:${task.id}", sensitive = sensitive)?.lines?.takeIf { it.size in 2..5 }
    }

    private fun moveDay(to: MoveTo): LocalDate {
        val today = graph.clock.today()
        return when (to) {
            MoveTo.TOMORROW -> today.plusDays(1)
            MoveTo.THIS_WEEKEND -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
            MoveTo.NEXT_WEEK -> today.plusDays(7)
        }
    }

    private enum class Group { SOON, STARTED, NEXT }
    private class Placed(val group: Group, val row: TaskRow)

    /** Which group an item of the short list is in: Soon (due within 7 days, or planned for today or earlier), then Started, then Next steps. */
    private fun row(item: Item, byId: Map<String, Task>): Placed {
        val task = item.taskId?.let { byId[it] }
        val today = graph.clock.today()
        val dueIn = task?.dueOn?.let { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }
        val soon = dueIn != null && dueIn <= 7 || task?.doOn?.let { !LocalDate.parse(it).isAfter(today) } == true
        val group = when {
            task == null -> Group.NEXT
            soon -> Group.SOON
            task.state == TaskState.STARTED -> Group.STARTED
            else -> Group.NEXT
        }
        val row = TaskRow(item.key, item.taskId, item.projectId, item.text, item.reason, item.minutes?.let { minutesWords(it) },
            step = item.taskId == null, red = dueIn != null && dueIn in 0..3)
        return Placed(group, row)
    }

    private fun minutesWords(m: Int): String = if (m == 60) "1 hour" else "$m min"

    private fun timerView(t: Timer, project: String?, now: Long): TimerView {
        val left = when (t.state) {
            TimerState.RUNNING -> (t.fireAt ?: now) - now
            else -> t.leftMs ?: 0L
        }
        val minutes = (left + 59_999L) / 60_000L
        val countdown = if (t.kind == dev.oneapp.core.model.TimerKind.COUNTDOWN) "$minutes ${if (minutes == 1L) "minute" else "minutes"} left" else null
        return TimerView(t.id, t.label, listOfNotNull(project, countdown).joinToString(" · "), paused = t.state == TimerState.PAUSED)
    }
}

internal fun Task.toNext(day: (Long) -> LocalDate): NextTask = NextTask(
    id = id, text = text, projectId = projectId, parentId = parentId, position = position, state = state,
    doOn = doOn?.let(LocalDate::parse), dueOn = dueOn?.let(LocalDate::parse), minutes = minutes, energy = energy,
    startedOn = startedAt?.let(day), createdOn = day(createdAt), createdAt = createdAt,
)

internal fun Project.toNext(day: (Long) -> LocalDate): NextProject = NextProject(
    id = id, title = title, state = state, nextStep = nextStep, nextStepOn = nextStepAt?.let(day), nextStepAt = nextStepAt ?: lastWorkAt,
)

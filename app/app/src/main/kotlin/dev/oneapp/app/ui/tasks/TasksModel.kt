package dev.oneapp.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.CalendarEvent
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.ProjectChoice
import dev.oneapp.app.ui.parts.ReminderView
import dev.oneapp.app.ui.parts.projectChoices
import dev.oneapp.app.ui.parts.reminderViews
import dev.oneapp.core.model.Tables
import dev.oneapp.app.ui.parts.calendarEvent
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.app.ui.today.runningTimers
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.data.action.Outcome
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.Energy
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Repeat
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.Item
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.tasks.NextProject
import dev.oneapp.core.tasks.NextTask
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.Quick
import dev.oneapp.core.tasks.QuickLine
import dev.oneapp.core.today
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** One row of the short list. step = a written next step that is not a task yet: it shows "Make it a task" instead of a box. */
data class TaskRow(
    val key: String, val taskId: String?, val projectId: String?, val text: String, val reason: String, val minutes: String?,
    val step: Boolean, val red: Boolean,
)

/** The question about a task that keeps being put off. Its three buttons are the three things it can do. */
data class SlippingView(val askId: String, val taskId: String, val title: String, val why: String)

/** The "Smaller steps" sheet: its steps as the rules or the AI gave them. sensitive = "Use AI for this" is offered. */
data class SmallerView(val taskId: String, val title: String, val steps: List<String>, val sensitive: Boolean)

/** The fields of a task that its chips change: each one is one EditTask. */
enum class TaskField { TEXT, PROJECT, DAY, DEADLINE, LENGTH, ENERGY, REPEAT }

/** One chip of an opened task: the field it changes, and its words ("No day" when empty). */
data class DetailChip(val field: TaskField, val label: String)

/** A sub-step of an opened task, with its own box. */
data class StepView(val id: String, val text: String, val done: Boolean)

/** The opened task: its chips, its sub-steps, and whether it is itself a step (a small step cannot be made smaller). */
data class TaskDetail(val taskId: String, val text: String, val isStep: Boolean, val chips: List<DetailChip>, val steps: List<StepView>,
    val calendar: CalendarEvent? = null,     // for "Put it in my calendar"; null without a day
    val from: TaskLink? = null,              // "From your note of 2 June"
    val project: TaskLink? = null)           // the project's name

/** A muted line on an open task that opens what it names. */
data class TaskLink(val text: String, val kind: Kind, val id: String)

/** The sheet that is open over Tasks. Each one is closed by its own button or by swiping it away, and changes nothing by that. */
sealed interface TaskSheet {
    data class Move(val taskId: String) : TaskSheet
    data class Field(val taskId: String, val field: TaskField) : TaskSheet
    data class Remind(val taskId: String) : TaskSheet
    data class CheckBack(val taskId: String) : TaskSheet
}

/** Tasks: what needs doing. Soon, Started, Next steps, then the rest folded behind a count (or shown in full after the tap). */
data class TasksState(
    val loading: Boolean = true,
    val timers: List<TimerView> = emptyList(),
    val undo: UndoState? = null,
    val slipping: SlippingView? = null,
    val soon: List<TaskRow> = emptyList(),
    val started: List<TaskRow> = emptyList(),
    val next: List<TaskRow> = emptyList(),
    val more: Int = 0,
    val moreRows: List<TaskRow> = emptyList(),
    val showMore: Boolean = false,
    val open: String? = null,                   // the task whose row is open
    val detail: TaskDetail? = null,             // the open task's chips and steps
    val focus: TaskRow? = null,                 // OneThing: the one task, shown alone
    val smaller: SmallerView? = null,
    val sheet: TaskSheet? = null,
    val projects: List<ProjectChoice> = emptyList(),
    val reminders: List<ReminderView> = emptyList(),    // every reminder and check back that waits, soonest first
    val nowMs: Long = 0L,
    val zone: ZoneId = ZoneId.systemDefault(),
    val aiOn: Boolean = true,
    val settings: List<SettingItem> = emptyList(),
) {
    val empty: Boolean get() = soon.isEmpty() && started.isEmpty() && next.isEmpty() && more == 0 && timers.isEmpty()
}

/** Where a task moves to from "Move". */
enum class MoveTo { TOMORROW, THIS_WEEKEND, NEXT_WEEK }

/** The three answers to the slipping question: Make it smaller and Pick a day act and then answer no; Let it go answers yes. */
enum class SlipChoice { SMALLER, DAY, LET_GO }

sealed interface TasksEvent {
    data object Undo : TasksEvent
    data class Tick(val taskId: String) : TasksEvent
    data class Start(val taskId: String) : TasksEvent
    data class Add(val line: String) : TasksEvent
    data class MakeTask(val text: String, val projectId: String?) : TasksEvent
    data object ShowMore : TasksEvent
    data class OpenRow(val taskId: String) : TasksEvent
    data object CloseRow : TasksEvent
    data class OpenSheet(val sheet: TaskSheet) : TasksEvent
    data object CloseSheet : TasksEvent
    data class MoveTask(val taskId: String, val to: MoveTo) : TasksEvent
    /** A field's new value: "" clears a day, a deadline or a project; a date is yyyy-mm-dd. */
    data class Save(val taskId: String, val field: TaskField, val value: String) : TasksEvent
    data class Remind(val taskId: String, val day: LocalDate, val time: LocalTime) : TasksEvent
    data class CheckBackOn(val taskId: String, val day: LocalDate) : TasksEvent
    data class LetGo(val taskId: String) : TasksEvent
    data class Delete(val taskId: String) : TasksEvent
    data class OpenSmaller(val taskId: String) : TasksEvent
    data object CloseSmaller : TasksEvent
    data class AddSteps(val taskId: String, val steps: List<String>) : TasksEvent
    data class UseAi(val taskId: String) : TasksEvent
    data class Answer(val askId: String, val taskId: String, val choice: SlipChoice) : TasksEvent
    data class Pause(val timerId: String) : TasksEvent
    data class Resume(val timerId: String) : TasksEvent
    data class Stop(val timerId: String) : TasksEvent
    data class Change(val action: Action.ChangeSetting) : TasksEvent
    data class MoveReminder(val timerId: String, val at: Long) : TasksEvent
    data class TakeAway(val timerId: String) : TasksEvent
}

/** The fixed three steps for a task when the AI is off, or for a sensitive one before "Use AI for this". */
val THREE_STEPS = Next.threeSteps()

/**
 * A typed task line as T1.3 reads it: the task, its steps and its reminder, each sent with [send]. noteId = the note it comes from, and
 * projectId that note's project. Returns the task's id, or null when it couldn't be made.
 */
internal suspend fun addTyped(
    graph: AppGraph, line: String, projects: List<ProjectName>, send: suspend (Action) -> Outcome?, projectId: String? = null, noteId: String? = null,
): String? {
    val q = QuickLine.parse(line, LocalDateTime.ofInstant(Instant.ofEpochMilli(graph.clock.now()), graph.clock.zone()), projects)
    // Steps that can't be made (one, or more than five) stay in the task's words, and so does what is past the reader's end: nothing typed is lost.
    val split = q.steps.size in 2..5
    val text = if ((split || q.steps.isEmpty()) && line.trim().length <= READ) q.text else line.trim()
    val add = Action.AddTask(text = text, projectId = projectId ?: q.projectId, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes,
        repeat = q.repeat, fromKind = noteId?.let { Kind.NOTE }, fromId = noteId)
    val id = send(add)?.ids?.firstOrNull() ?: return null
    if (split) send(Action.SplitTask(id, q.steps))
    // A day with a time brings its own reminder.
    q.remindAt?.takeIf { q.doOn == null || q.dueAt == null }?.let { time ->
        val day = q.doOn?.let(LocalDate::parse) ?: graph.clock.today()
        send(Action.SetReminder(day.atTime(LocalTime.parse(time)).atZone(graph.clock.zone()).toInstant().toEpochMilli(), label = text, targetKind = Kind.TASK, targetId = id))
    }
    return id
}

/** The words a typed line will set, shown as chips while it is typed: project, day, deadline, time, length, repeat. */
internal fun quickChips(line: String, now: LocalDateTime, today: LocalDate, projects: List<ProjectName>): List<String> {
    if (line.isBlank()) return emptyList()
    val q: Quick = QuickLine.parse(line.trim(), now, projects)
    return listOfNotNull(
        q.projectId?.let { id -> projects.firstOrNull { it.id == id }?.title },
        q.doOn?.let { dayWords(it, today) },
        q.dueOn?.let { "Due ${dayWords(it, today)}" },
        q.dueAt?.let { "at $it" },
        q.minutes?.let(::minutesWords),
        q.repeat.takeIf { it != Repeat.NONE }?.let(::repeatWords),
        q.steps.size.takeIf { it in 2..5 }?.let { "$it steps" },
        (q.remindAt ?: q.dueAt?.takeIf { q.doOn != null })?.let { "Reminder" },
    )
}

/** How much of a line the reader of typed tasks looks at. */
private const val READ = 500

/**
 * Tasks as one list. The short list comes from Next.list; the groups and the words are worked out here. Every change is one action through the runner,
 * so the handlers (and their undo) are the real ones. Only the clock, the AI and the phone are pretended in tests.
 * focus = a task opened on its own (OneThing); askAi = the AI's split, which a test may replace.
 */
class TasksModel(
    private val graph: AppGraph,
    focus: String? = null,
    private val askAi: (suspend (input: String, sensitive: Boolean, group: String) -> List<String>?)? = null,
    run: suspend (Action) -> Outcome = { graph.runner.run(it) },
) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val _state = MutableStateFlow(TasksState(open = focus, focus = null))
    val state: StateFlow<TasksState> = _state
    private val focusId = focus

    /** What I opened here. Apart from the state: a list that is loading just then would close it again. */
    private val openRow = MutableStateFlow(focus)
    private val showMore = MutableStateFlow(false)
    private var projectList: List<Project> = emptyList()

    init {
        val db = graph.db
        val changes: List<Flow<Unit>> = listOf(
            db.taskQueries().open().map { },
            db.taskQueries().projects().map { },
            db.taskQueries().timers().map { },
            db.waitingQueries().asks().map { },
            graph.settings.flow(Settings.aiOn).map { },
            graph.settings.flow(Settings.taskListShort).map { },
            graph.settings.flow(Settings.countdownMinutes).map { },
            flow { while (true) { emit(Unit); delay(30_000) } },
            openRow.map { },
            showMore.map { },
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build() } }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    /** The state from what is stored and what I opened. */
    private suspend fun build(): TasksState {
        val clock = graph.clock
        val now = clock.now()
        val today = clock.today()
        val tasks = graph.db.taskQueries().open().first()
        val projects = graph.db.taskQueries().projects().first()
        projectList = projects
        val timers = graph.db.taskQueries().timers().first()
        val asks = graph.db.waitingQueries().asks().first()
        val short = graph.settings.get(Settings.taskListShort)
        val list = Next.list(tasks.map { it.toNext(clock::dayOf) }, projects.map { it.toNext(clock::dayOf) }, today, short)
        val byId = tasks.associateBy { it.id }
        val rows = list.shown.map { row(it, byId, today) }
        val soon = rows.filter { it.group == Group.SOON }
        val started = rows.filter { it.group == Group.STARTED }
        val next = rows.filter { it.group == Group.NEXT }
        val slip = asks.firstOrNull { it.kind == AskKind.SLIPPING_TASK }?.let { ask ->
            val task = ask.aboutId?.let { byId[it] }
            SlippingView(ask.id, ask.aboutId.orEmpty(), ask.title, ask.why).takeIf { task != null }
        }
        val focusTask = focusId?.let { graph.db.taskQueries().task(it).first() }
        val focusRow = focusTask?.let { t ->
            TaskRow(t.id, t.id, t.projectId, t.text, "", t.minutes?.let(::minutesWords), step = false, red = false)
        }
        val open = openRow.value?.takeIf { id -> taskOf(id) != null }
        val detail = open?.let { detailOf(it, projects, today) }
        val showMore = showMore.value
        val moreRows = if (showMore) list.more.map { row(it, byId, today).row } else emptyList()
        val running = runningTimers(graph, timers, projects, now)
        val aiOn = graph.settings.get(Settings.aiOn)
        val countdown = graph.settings.get(Settings.countdownMinutes)
        val reminders = reminderViews(graph, timers)
        val cur = _state.value   // last, with nothing to wait for after it: a sheet I opened or closed meanwhile stays so
        return TasksState(
            loading = false,
            timers = running,
            undo = undoing.line.value,
            slipping = slip,
            soon = soon.map { it.row }, started = started.map { it.row }, next = next.map { it.row },
            more = list.more.size,
            moreRows = moreRows,
            showMore = showMore,
            open = open,
            detail = detail,
            focus = focusRow,
            smaller = cur.smaller,
            sheet = cur.sheet,
            projects = projectChoices(projects),
            reminders = reminders,
            nowMs = now,
            zone = clock.zone(),
            aiOn = aiOn,
            settings = listOf(SettingItem(Settings.taskListShort, short), SettingItem(Settings.countdownMinutes, countdown)),
        )
    }

    fun on(event: TasksEvent) {
        when (event) {
            TasksEvent.Undo -> viewModelScope.launch { undoing.line.value?.logId?.let { send(Action.UndoEntry(it)) } }
            is TasksEvent.Add -> viewModelScope.launch { addLine(event.line) }
            is TasksEvent.Change -> viewModelScope.launch { send(event.action) }
            TasksEvent.CloseSmaller -> _state.value = _state.value.copy(smaller = null)
            TasksEvent.CloseSheet -> _state.value = _state.value.copy(sheet = null)
            TasksEvent.ShowMore -> showMore.value = !showMore.value
            TasksEvent.CloseRow -> openRow.value = null
            is TasksEvent.OpenRow -> openRow.value = event.taskId
            is TasksEvent.OpenSheet -> _state.value = _state.value.copy(sheet = event.sheet)
            is TasksEvent.OpenSmaller -> viewModelScope.launch { openSmaller(event.taskId, aiMayRun = true) }
            is TasksEvent.UseAi -> viewModelScope.launch { openSmaller(event.taskId, aiMayRun = true, sensitiveOk = true) }
            is TasksEvent.AddSteps -> viewModelScope.launch { send(Action.SplitTask(event.taskId, event.steps)) }
            is TasksEvent.Start -> viewModelScope.launch {
                taskOf(event.taskId)?.let { t -> startActions(graph, t.id, t.projectId, t.text, t.minutes).forEach { send(it) } }
            }
            is TasksEvent.Answer -> viewModelScope.launch {
                when (event.choice) {
                    SlipChoice.LET_GO -> send(Action.AnswerAsk(listOf(event.askId), true))
                    SlipChoice.SMALLER -> { send(Action.AnswerAsk(listOf(event.askId), false)); openSmaller(event.taskId, aiMayRun = true) }
                    SlipChoice.DAY -> { send(Action.AnswerAsk(listOf(event.askId), false)); _state.value = _state.value.copy(sheet = TaskSheet.Move(event.taskId)) }
                }
            }
            is TasksEvent.Remind -> viewModelScope.launch {
                val t = taskOf(event.taskId) ?: return@launch
                val at = event.day.atTime(event.time).atZone(graph.clock.zone()).toInstant().toEpochMilli()
                send(Action.SetReminder(at, label = t.text, targetKind = Kind.TASK, targetId = t.id))
                _state.value = _state.value.copy(sheet = null)
            }
            is TasksEvent.CheckBackOn -> viewModelScope.launch {
                val t = taskOf(event.taskId) ?: return@launch
                send(Action.CheckBack(event.day.toString(), Kind.TASK, t.id, label = t.text))
            }
            is TasksEvent.Save -> viewModelScope.launch { send(saveAction(event)) }
            else -> viewModelScope.launch { send(actionFor(event)) }
        }
    }

    private suspend fun actionFor(event: TasksEvent): Action = when (event) {
        is TasksEvent.Tick -> Action.SetTaskState(event.taskId, TaskState.DONE)
        is TasksEvent.MakeTask -> Action.AddTask(text = event.text, projectId = event.projectId)
        is TasksEvent.MoveTask -> Action.EditTask(event.taskId, doOn = moveDay(event.to).toString())
        is TasksEvent.LetGo -> Action.SetTaskState(event.taskId, TaskState.DROPPED)
        is TasksEvent.Delete -> Action.Delete(Kind.TASK, event.taskId)
        is TasksEvent.Pause -> Action.PauseTimer(event.timerId)
        is TasksEvent.Resume -> Action.ResumeTimer(event.timerId)
        is TasksEvent.Stop -> Action.StopTimer(event.timerId)
        is TasksEvent.MoveReminder -> Action.MoveReminder(event.timerId, event.at)
        is TasksEvent.TakeAway -> Action.Delete(Kind.TIMER, event.timerId)
        else -> error("handled elsewhere: $event")
    }

    /** One field of a task, saved through EditTask. An empty value clears a day, a deadline or a project. */
    private suspend fun saveAction(e: TasksEvent.Save): Action = when (e.field) {
        TaskField.TEXT -> Action.EditTask(e.taskId, text = e.value)
        TaskField.PROJECT -> Action.EditTask(e.taskId, projectId = e.value)
        TaskField.DAY -> Action.EditTask(e.taskId, doOn = e.value)
        TaskField.DEADLINE -> Action.EditTask(e.taskId, dueOn = e.value)
        TaskField.LENGTH -> Action.EditTask(e.taskId, minutes = e.value.toIntOrNull())
        TaskField.ENERGY -> Action.EditTask(e.taskId, energy = Energy.valueOf(e.value))
        TaskField.REPEAT -> Action.EditTask(e.taskId, repeat = Repeat.valueOf(e.value))
    }

    private suspend fun send(action: Action): Outcome? = undoing.run(action)

    private suspend fun taskOf(id: String): Task? = graph.db.taskQueries().task(id).first()

    /** One typed line becomes one task (QuickLine does the reading), with its sub-steps and its reminder when the line has them. */
    private suspend fun addLine(line: String) {
        addTyped(graph, line, projectList.map { ProjectName(it.id, it.title) }, { send(it) })
    }

    /** The words a typed line will set, shown as chips while it is typed: project, day, deadline, time, length, repeat. */
    fun chipsFor(line: String): List<String> = quickChips(line, nowLocal(), graph.clock.today(), projectList.map { ProjectName(it.id, it.title) })

    private fun nowLocal(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(graph.clock.now()), graph.clock.zone())

    /** "Make it smaller": the AI splits it when it may (AI on, and not sensitive, or I said so); otherwise the three fixed steps. A step is already small. */
    private suspend fun openSmaller(taskId: String, aiMayRun: Boolean, sensitiveOk: Boolean = false) {
        val task = taskOf(taskId) ?: return
        if (task.parentId != null) return
        val project = projectList.firstOrNull { it.id == task.projectId }
        val sensitive = Sensitivity(graph.db).of(Kind.TASK, task.id)
        val aiOn = graph.settings.get(Settings.aiOn)
        val aiSteps = if (aiMayRun && aiOn && (!sensitive || sensitiveOk)) splitWithAi(task, project, sensitive) else null
        _state.value = _state.value.copy(smaller = SmallerView(task.id, task.text, aiSteps ?: THREE_STEPS, sensitive = sensitive && aiSteps == null && aiOn))
    }

    /** The AI's steps, or null when it gave none that fit (2 to 5). A sensitive task's project name is never sent. */
    private suspend fun splitWithAi(task: Task, project: Project?, sensitive: Boolean): List<String>? {
        val input = "Task: ${task.text}" + (project?.takeIf { !it.sensitive }?.let { "\nProject: ${it.title}" } ?: "")
        val group = "task:${task.id}"
        val steps = askAi?.invoke(input, sensitive, group)
            ?: graph.aiDesk.ask(Jobs.splitTask, input, group = group, sensitive = sensitive)?.lines
        return steps?.takeIf { it.size in 2..5 }
    }

    private fun moveDay(to: MoveTo): LocalDate {
        val today = graph.clock.today()
        return when (to) {
            MoveTo.TOMORROW -> today.plusDays(1)
            MoveTo.THIS_WEEKEND -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
            MoveTo.NEXT_WEEK -> today.plusDays(7)
        }
    }

    /** The opened task: its six chips (each one a field to change), and its sub-steps with their own boxes. */
    private suspend fun detailOf(id: String, projects: List<Project>, today: LocalDate): TaskDetail? {
        val t = taskOf(id) ?: return null
        val project = projects.firstOrNull { it.id == t.projectId }
        val steps = graph.db.taskQueries().steps(id).first()
        val chips = listOf(
            DetailChip(TaskField.PROJECT, project?.title ?: "No project"),
            DetailChip(TaskField.DAY, t.doOn?.let { dayWords(it, today) } ?: "No day"),
            DetailChip(TaskField.DEADLINE, t.dueOn?.let { "Due ${dayWords(it, today)}" } ?: "No deadline"),
            DetailChip(TaskField.LENGTH, t.minutes?.let(::minutesWords) ?: "No length"),
            DetailChip(TaskField.ENERGY, t.energy?.let(::energyWords) ?: "No energy"),
            DetailChip(TaskField.REPEAT, repeatWords(t.repeat)),
        )
        val day = t.dueOn ?: t.doOn
        val calendar = calendarEvent(t.text, day, t.dueAt.takeIf { t.dueOn != null }, graph.clock.zone(), sensitive = Sensitivity(graph.db).of(Kind.TASK, t.id))
        return TaskDetail(t.id, t.text, isStep = t.parentId != null, chips = chips, steps = steps.map { StepView(it.id, it.text, it.state == TaskState.DONE) },
            calendar = calendar, from = madeFrom(t), project = project?.let { TaskLink(it.title, Kind.PROJECT, it.id) })
    }

    /** "From your note of 2 June", or the finding or opportunity it was made from, while that is still there. */
    private suspend fun madeFrom(t: Task): TaskLink? {
        val kind = t.fromKind ?: return null
        val id = t.fromId ?: return null
        val (word, made) = when (kind) {
            Kind.NOTE -> "your note" to graph.store.get(Tables.note, id)?.takeIf { it.deletedAt == null }?.createdAt
            Kind.FINDING -> {
                val opportunity = graph.store.get(Tables.opportunity, id) != null
                (if (opportunity) "the opportunity" else "the finding") to graph.store.get(Tables.finding, id)?.takeIf { it.deletedAt == null }?.foundAt
            }
            else -> return null
        }
        return made?.let { TaskLink("From $word of ${graph.clock.dayOf(it).format(FROM_DAY)}", kind, id) }
    }

    private enum class Group { SOON, STARTED, NEXT }
    private class Placed(val group: Group, val row: TaskRow)

    /** Which group an item of the short list is in: Soon (due within 7 days, or planned for today or earlier), then Started, then Next steps. */
    private fun row(item: Item, byId: Map<String, Task>, today: LocalDate): Placed {
        val task = item.taskId?.let { byId[it] }
        val dueIn = task?.dueOn?.let { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }
        val soon = dueIn != null && dueIn <= 7 || task?.doOn?.let { !LocalDate.parse(it).isAfter(today) } == true
        val group = when {
            task == null -> Group.NEXT
            soon -> Group.SOON
            task.state == TaskState.STARTED -> Group.STARTED
            else -> Group.NEXT
        }
        val row = TaskRow(item.key, item.taskId, item.projectId, item.text, item.reason, item.minutes?.let(::minutesWords),
            step = item.taskId == null, red = dueIn != null && dueIn in 0..3)
        return Placed(group, row)
    }
}

private val FROM_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val DAY_WORDS: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** A day as the chips say it: Today, Tomorrow, or "Fri 26 Dec". */
internal fun dayWords(iso: String, today: LocalDate): String {
    val day = LocalDate.parse(iso)
    return when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> day.format(DAY_WORDS)
    }
}

internal fun energyWords(e: Energy): String = when (e) {
    Energy.LOW -> "Low energy"
    Energy.MEDIUM -> "Medium energy"
    Energy.HIGH -> "Lots of energy"
}

internal fun repeatWords(r: Repeat): String = when (r) {
    Repeat.NONE -> "No repeat"
    Repeat.DAILY -> "Every day"
    Repeat.WEEKLY -> "Every week"
    Repeat.MONTHLY -> "Every month"
}

internal fun minutesWords(m: Int): String = if (m == 60) "1 hour" else "$m min"

internal fun Task.toNext(day: (Long) -> LocalDate): NextTask = NextTask(
    id = id, text = text, projectId = projectId, parentId = parentId, position = position, state = state,
    doOn = doOn?.let(LocalDate::parse), dueOn = dueOn?.let(LocalDate::parse), minutes = minutes, energy = energy,
    startedOn = startedAt?.let(day), createdOn = day(createdAt), createdAt = createdAt,
)

internal fun Project.toNext(day: (Long) -> LocalDate): NextProject = NextProject(
    id = id, title = title, state = state, nextStep = nextStep, nextStepOn = nextStepAt?.let(day), nextStepAt = nextStepAt ?: lastWorkAt,
)

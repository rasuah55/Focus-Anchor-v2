package dev.oneapp.app.ui.projects

import dev.oneapp.app.ui.parts.RemindAsk
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.phone.download
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.following.PlanSheet
import dev.oneapp.app.ui.growth.GoalsModel
import dev.oneapp.app.ui.growth.HabitForm
import dev.oneapp.app.ui.growth.HabitsEvent
import dev.oneapp.app.ui.growth.HabitsModel
import dev.oneapp.app.ui.growth.HabitsSheet
import dev.oneapp.app.ui.log.LogEvent
import dev.oneapp.app.ui.log.ProjectDelete
import dev.oneapp.app.ui.log.ProjectDeleteSheet
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.posts.BestIdeasHome
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.tasks.CheckBackSheet
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.today.TimerCard
import dev.oneapp.app.ui.today.TimerView
import dev.oneapp.app.ui.today.TodayEvent
import dev.oneapp.app.ui.today.runningTimers
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.action.linkId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** A goal, habit or study subject of this project, as its line shows it. end = "3 of 5 done" for a goal. */
data class GrowthLine(val id: String, val title: String, val end: String? = null)

/**
 * What the project's page shows besides the project itself: its running timers, what growth holds for it, and what More has open.
 * goal = the one the project is under; goals = the ones it can be put under.
 */
data class MoreState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val timers: List<TimerView> = emptyList(),
    val goal: GrowthLine? = null,
    val goals: List<Pair<String, String>> = emptyList(),
    val habits: List<GrowthLine> = emptyList(),
    val subjects: List<GrowthLine> = emptyList(),
    val delete: ProjectDelete? = null,
    val habitsOpen: Boolean = false,
    val planning: Boolean = false,
    val plans: Int = 0,
    val undo: UndoState? = null,
    /** The ideas for posts "Ideas for posts" under More brought; null = none are up. */
    val ideas: ProjectIdeas? = null,
)

data class ProjectIdeas(val ids: List<String> = emptyList(), val working: Boolean = false)

sealed interface MoreEvent {
    data class Pause(val timerId: String) : MoreEvent
    data class Resume(val timerId: String) : MoreEvent
    data class Stop(val timerId: String) : MoreEvent
    data class NewGoal(val title: String) : MoreEvent
    data class NewHabit(val title: String, val times: Int, val windowDays: Int, val remindAt: String) : MoreEvent
    data class NewSubject(val title: String) : MoreEvent
    data class CheckBack(val day: LocalDate) : MoreEvent
    /** null = under no goal. */
    data class SetGoal(val goalId: String?) : MoreEvent
    data object LookForOpportunities : MoreEvent
    data class PlanClosed(val undo: UndoState?) : MoreEvent
    data class Download(val uri: Uri) : MoreEvent
    data object AskDelete : MoreEvent
    data class SetDeleteNotes(val on: Boolean) : MoreEvent
    data object ConfirmDelete : MoreEvent
    data object CancelDelete : MoreEvent
    data class Habits(val open: Boolean) : MoreEvent
    data object Undo : MoreEvent
    data object Ideas : MoreEvent
    data object CloseIdeas : MoreEvent
}

private const val TICK_MS = 30_000L

/** The other half of a project's page (P1.1): the timer, growth, and More. One Undo takes back everything the last tap did. */
class MoreModel(private val graph: AppGraph, private val id: String) : ViewModel() {
    private val acts = Undoing(viewModelScope) { graph.runner.run(it) }
    private val open = MutableStateFlow(MoreState())

    /** The log entry the line's Undo names, and the others that the same tap made. */
    private var also: Pair<String?, List<String>> = null to emptyList()

    private val stored = merge(
        graph.store.changed.onSubscription { emit(emptySet()) }.map { },
        flow { while (true) { delay(TICK_MS); emit(Unit) } },   // the minutes of a running timer
    ).map { build() }

    val state: StateFlow<MoreState> = combine(stored, open, acts.line) { s, o, u ->
        s.copy(delete = o.delete, habitsOpen = o.habitsOpen, planning = o.planning, plans = o.plans, undo = u ?: o.undo, ideas = o.ideas)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoreState())

    fun on(event: MoreEvent) {
        when (event) {
            is MoreEvent.Pause -> run(Action.PauseTimer(event.timerId))
            is MoreEvent.Resume -> run(Action.ResumeTimer(event.timerId))
            is MoreEvent.Stop -> run(Action.StopTimer(event.timerId))
            is MoreEvent.NewGoal -> newGoal(event.title.trim())
            is MoreEvent.NewHabit -> run(Action.AddHabit(event.title, event.times, event.windowDays, event.remindAt, projectId = id))
            is MoreEvent.NewSubject -> run(Action.AddStudy(event.title.trim(), Kind.PROJECT, id))
            is MoreEvent.CheckBack -> viewModelScope.launch {
                val title = graph.store.get(Tables.project, id)?.title
                acts.run(Action.CheckBack(event.day.toString(), Kind.PROJECT, id, title))
            }
            is MoreEvent.SetGoal -> {
                val goal = event.goalId ?: state.value.goal?.id ?: return
                run(Action.PutUnderGoal(goal, Kind.PROJECT, id, on = event.goalId != null))
            }
            MoreEvent.LookForOpportunities -> open.update { it.copy(planning = true, plans = it.plans + 1) }
            is MoreEvent.PlanClosed -> closed(event.undo)
            is MoreEvent.Download -> viewModelScope.launch { say(UndoState(graph.download(event.uri, id), null)) }
            MoreEvent.AskDelete -> askDelete()
            is MoreEvent.SetDeleteNotes -> open.update { it.copy(delete = it.delete?.copy(deleteNotes = event.on)) }
            MoreEvent.CancelDelete -> open.update { it.copy(delete = null) }
            MoreEvent.ConfirmDelete -> delete()
            is MoreEvent.Habits -> open.update { it.copy(habitsOpen = event.open) }
            MoreEvent.Undo -> undo()
            MoreEvent.Ideas -> askIdeas()
            MoreEvent.CloseIdeas -> open.update { it.copy(ideas = null) }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch { acts.run(action) }
    }

    /** A new goal has this project under it. */
    private fun newGoal(title: String) {
        viewModelScope.launch {
            val made = acts.run(Action.AddGoal(title)) ?: return@launch
            val put = acts.run(Action.PutUnderGoal(made.ids.single(), Kind.PROJECT, id)) ?: return@launch
            also = put.logId to listOfNotNull(made.logId)
        }
    }

    private fun askDelete() {
        viewModelScope.launch {
            val project = graph.store.get(Tables.project, id) ?: return@launch
            val notes = graph.db.projectQueries().notes(id).map { it.id }
            val only = notes.filter { graph.db.logQueries().otherPlaces(it, id) == 0 }
            open.update { it.copy(delete = ProjectDelete(id, project.title, notes.size, only, deleteNotes = false)) }
        }
    }

    private fun delete() {
        val sheet = open.value.delete ?: return
        open.update { it.copy(delete = null) }
        viewModelScope.launch {
            val gone = graph.runner.run(Action.Delete(Kind.PROJECT, id))
            if (sheet.deleteNotes) also = gone.logId to sheet.onlyHere.mapNotNull { graph.runner.run(Action.Delete(Kind.NOTE, it)).logId }
            // Said once everything is gone, so Undo never takes back only a part of it.
            say(UndoState(gone.line, gone.logId))
        }
    }

    /** Ideas for posts about this project: their cards, or the line that says there is nothing to build on. */
    private fun askIdeas() {
        if (open.value.ideas?.working == true) return
        open.update { it.copy(ideas = ProjectIdeas(working = true)) }
        viewModelScope.launch {
            val title = graph.store.get(Tables.project, id)?.title
            val out = title?.let { acts.run(Action.SuggestPosts(it)) }
            open.update { s -> if (s.ideas == null) s else s.copy(ideas = out?.ids?.takeIf { it.isNotEmpty() }?.let { ProjectIdeas(it) }) }
            if (out != null && out.ids.isEmpty()) say(UndoState(out.line, null))
        }
    }

    private fun undo() {
        val logId = (acts.line.value ?: open.value.undo)?.logId ?: return
        val others = if (also.first == logId) also.second else emptyList()
        also = null to emptyList()
        open.update { it.copy(undo = null) }
        viewModelScope.launch {
            acts.run(Action.UndoEntry(logId))
            others.asReversed().forEach { graph.runner.run(Action.UndoEntry(it)) }
        }
    }

    /** The plan sheet is gone; what it did stays on screen with Undo. */
    private fun closed(undo: UndoState?) {
        open.update { it.copy(planning = false) }
        if (undo != null) say(undo)
    }

    /** A line that did not come from an action here, for as long as any other. */
    private fun say(line: UndoState) {
        acts.line.value = null
        open.update { it.copy(undo = line) }
        viewModelScope.launch {
            delay(6_000)
            open.update { if (it.undo == line) it.copy(undo = null) else it }
        }
    }

    private suspend fun build(): MoreState {
        val today = graph.clock.today()
        val tasks = graph.db.taskQueries()
        val growth = graph.db.growthQueries()
        val mine = tasks.timers().first().filter { it.projectId == id }
        val goals = growth.goals().first()
        val under = goals.firstOrNull { g ->
            graph.store.get(Tables.link, linkId(id, g.id, LinkRole.UNDER))?.let { it.state == LinkState.ACTIVE && it.deletedAt == null } == true
        }
        val subjects = graph.db.daoOf(Tables.studySubject).many(RoomRawQuery(
            "SELECT * FROM study_subject WHERE forKind = 'PROJECT' AND forId = ? AND deletedAt IS NULL ORDER BY createdAt, id",
        ) { it.bindText(1, id) })
        return MoreState(
            loading = false,
            today = today,
            timers = runningTimers(graph, mine, tasks.projects().first(), graph.clock.now()),
            goal = under?.let { GrowthLine(it.id, it.title, GoalsModel.goalLine(it.done, it.total)) },
            goals = goals.filter { it.state == GoalState.ACTIVE || it.id == under?.id }.map { it.id to it.title },
            habits = growth.habits(HabitsModel.since(today)).first().filter { it.projectId == id }
                .map { GrowthLine(it.id, it.title, HabitsModel.habitWords(it.now(today), it.windowDays)) },
            subjects = subjects.map { GrowthLine(it.id, it.title) },
        )
    }
}

/** The timers going, to stand where the Next card stood; null when none is. */
fun running(more: MoreState, on: (MoreEvent) -> Unit): (@Composable () -> Unit)? = if (more.timers.isEmpty()) null else {
    {
        more.timers.forEach { timer ->
            TimerCard(timer) {
                when (it) {
                    is TodayEvent.Pause -> on(MoreEvent.Pause(it.timerId))
                    is TodayEvent.Resume -> on(MoreEvent.Resume(it.timerId))
                    is TodayEvent.Stop -> on(MoreEvent.Stop(it.timerId))
                    else -> Unit
                }
            }
        }
    }
}

/** The goal, habits and study of this project; nothing at all when there are none. */
@Composable fun Growth(more: MoreState, go: (Route) -> Unit, on: (MoreEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
        more.goal?.let { g -> Line("Goal: ${g.title}", { go(Route.GoalOf(g.id)) }, end = g.end) }
        more.habits.forEach { h ->
            Column {
                Line("Habit: ${h.title}", { on(MoreEvent.Habits(true)) })
                h.end?.let { Age(it) }
            }
        }
        more.subjects.forEach { s -> Line("Study: ${s.title}", { go(Route.Study(s.id)) }) }
    }
}

/** More and every sheet it opens. save = Android's "where to put it" for Download. */
@Composable fun MoreSheets(
    state: ProjectPage, more: MoreState, sheet: OpenSheet,
    on: (ProjectEvent) -> Unit, onMore: (MoreEvent) -> Unit, open: (OpenSheet) -> Unit, save: () -> Unit,
) {
    val close = { open(OpenSheet.NONE) }
    when (sheet) {
        OpenSheet.MORE -> MoreSheet(state.state, open, on, onMore, save, close)
        OpenSheet.SETTINGS -> state.project?.let { SettingsSheet(it, close, on, more.goals, more.goal?.id) { goal -> onMore(MoreEvent.SetGoal(goal)) } }
        OpenSheet.NEW_GOAL -> FieldSheet("New goal", "Goal", "Add goal", onDismiss = close) { onMore(MoreEvent.NewGoal(it)) }
        OpenSheet.NEW_HABIT -> HabitForm(null, close) { title, times, windowDays, remindAt ->
            onMore(MoreEvent.NewHabit(title, times, windowDays, remindAt))
            close()
        }
        OpenSheet.NEW_SUBJECT -> FieldSheet("New study subject", "Subject", "Add it", onDismiss = close) { onMore(MoreEvent.NewSubject(it)) }
        OpenSheet.CHECK_BACK -> CheckBackSheet(more.today, { onMore(MoreEvent.CheckBack(it)) }, close)
        OpenSheet.REMIND -> RemindAsk(Kind.PROJECT, state.id, state.title, close)
        else -> Unit
    }
    ProjectDeleteSheet(more.delete) {
        when (it) {
            is LogEvent.SetDeleteNotes -> onMore(MoreEvent.SetDeleteNotes(it.on))
            LogEvent.ConfirmDeleteProject -> onMore(MoreEvent.ConfirmDelete)
            LogEvent.CancelDeleteProject -> onMore(MoreEvent.CancelDelete)
            else -> Unit
        }
    }
}

/** More: the things that change a whole project, each one line. */
@Composable private fun MoreSheet(
    state: ProjectState, pick: (OpenSheet) -> Unit, on: (ProjectEvent) -> Unit, onMore: (MoreEvent) -> Unit, save: () -> Unit, close: () -> Unit,
) = Sheet(close) {
    val open = state == ProjectState.ACTIVE || state == ProjectState.ASLEEP
    var adding by rememberSaveable { mutableStateOf(false) }
    fun then(event: MoreEvent) { onMore(event); close() }
    Line("Rename", { pick(OpenSheet.RENAME) })
    Line("Share", { pick(OpenSheet.SHARE) })
    Line("What it's for", { pick(OpenSheet.PURPOSE) })
    Line("Look for opportunities", { then(MoreEvent.LookForOpportunities) })
    Line("Ideas for posts", { then(MoreEvent.Ideas) })
    if (state == ProjectState.ACTIVE) Line("Put to sleep", { on(ProjectEvent.PutToSleep); close() }, leads = false)
    if (open) Line("Finish", { pick(OpenSheet.FINISH) }, leads = false)
    if (open) Line("Drop", { pick(OpenSheet.DROP) }, leads = false)
    Line("Download", { save(); close() }, leads = false)
    Line("Delete", { then(MoreEvent.AskDelete) }, leads = false)
    Line("Add to it", { adding = !adding }, open = adding)
    if (adding) {
        Line("New goal", { pick(OpenSheet.NEW_GOAL) })
        Line("New habit", { pick(OpenSheet.NEW_HABIT) })
        Line("New study subject", { pick(OpenSheet.NEW_SUBJECT) })
        Line("Remind me", { pick(OpenSheet.REMIND) })
        Line("Check back", { pick(OpenSheet.CHECK_BACK) })
    }
    Line("Settings of this project", { pick(OpenSheet.SETTINGS) })
}

/** What opens over a project's page and needs a model of its own: the plan of a search for opportunities, and the habits. */
@Composable fun MoreExtras(graph: AppGraph, id: String, title: String, more: MoreState, go: (Route) -> Unit, on: (MoreEvent) -> Unit) {
    more.ideas?.let { ideas ->
        Sheet({ on(MoreEvent.CloseIdeas) }) {
            if (ideas.working) Text("Looking through what you did.", style = Look.type.body, color = Look.colors.inkMuted)
            else BestIdeasHome(graph, ideas.ids) { on(MoreEvent.CloseIdeas); go(it) }
        }
    }
    if (more.planning) {
        val plan = viewModel<PlanModel>(key = "project-plan:$id:${more.plans}") {
            PlanModel(graph, title) { Action.PlanTopic(it, TopicKind.OPPORTUNITY, forKind = Kind.PROJECT, forId = id) }
        }
        val planState by plan.state.collectAsStateWithLifecycle()
        LaunchedEffect(planState.closed) { if (planState.closed) on(MoreEvent.PlanClosed(planState.undo?.let { UndoState(it.line, it.logId) })) }
        if (!planState.closed) PlanSheet(planState, plan::on)
    }
    if (more.habitsOpen) {
        val habits = viewModel<HabitsModel>(key = "growth:habits") { HabitsModel(graph) }
        val habitState by habits.state.collectAsStateWithLifecycle()
        HabitsSheet(habitState, { event: HabitsEvent -> habits.on(event) }) { on(MoreEvent.Habits(false)) }
    }
}

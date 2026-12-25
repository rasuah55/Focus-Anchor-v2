package dev.oneapp.app.ui.growth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.CalendarEvent
import dev.oneapp.app.ui.parts.calendarEvent
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.GoalState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.text.ageWords
import java.time.LocalDate
import dev.oneapp.core.today
import dev.oneapp.data.query.GoalRow
import dev.oneapp.data.query.UnderRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One goal in the Goals section. line = "3 of 5 done". */
data class GoalItem(val id: String, val title: String, val line: String)

data class GoalsState(val loading: Boolean = true, val goals: List<GoalItem> = emptyList(), val putAway: List<GoalItem> = emptyList(), val undo: UndoState? = null)

sealed interface GoalsEvent {
    data class Open(val id: String) : GoalsEvent
    data class Add(val title: String) : GoalsEvent
    data object Undo : GoalsEvent
}

/** Goals in the Goals section of Projects: the ones still on the list, and the reached or dropped ones folded under "Put away". */
class GoalsModel(private val graph: AppGraph) : ViewModel() {
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }

    val state: StateFlow<GoalsState> = combine(graph.db.growthQueries().goals(), undoing.line) { rows, u ->
        GoalsState(
            loading = false,
            goals = rows.filter { it.state == GoalState.ACTIVE }.map(::item),
            putAway = rows.filter { it.state != GoalState.ACTIVE }.map(::item),
            undo = u,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsState())

    fun on(event: GoalsEvent) {
        when (event) {
            is GoalsEvent.Open -> Unit
            is GoalsEvent.Add -> run(Action.AddGoal(event.title))
            GoalsEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun run(action: Action) { viewModelScope.launch { undoing.run(action) } }

    private fun item(g: GoalRow) = GoalItem(g.id, g.title, goalLine(g.done, g.total))

    companion object {
        /** "3 of 5 done", or "No milestones yet" while there are none. */
        fun goalLine(done: Int, total: Int): String = if (total == 0) "No milestones yet" else "$done of $total done"
    }
}

data class MilestoneItem(val id: String, val title: String, val done: Boolean)
data class UnderItem(val id: String, val kind: Kind, val title: String, val under: String? = null)

/** Everything the goal screen shows. gone = the goal was deleted: the screen goes back. */
data class GoalScreenState(
    val loading: Boolean = true, val gone: Boolean = false, val id: String = "", val title: String = "", val why: String? = null, val targetLine: String? = null,
    val state: GoalState = GoalState.ACTIVE, val progress: String? = null, val milestones: List<MilestoneItem> = emptyList(),
    val projects: List<UnderItem> = emptyList(), val topics: List<UnderItem> = emptyList(), val habits: List<UnderItem> = emptyList(),
    val opportunities: List<UnderItem> = emptyList(), val askReached: Boolean = false, val undo: UndoState? = null,
    val targetOn: String = "", val choices: List<UnderItem> = emptyList(),
    val searches: List<UnderItem> = emptyList(), val finds: List<UnderItem> = emptyList(),   // "Looking for it: …" and what it found
    val planning: Boolean = false, val plans: Int = 0,
    val calendar: CalendarEvent? = null,     // for "Put it in my calendar"; null without a target day
)

sealed interface GoalEvent {
    data class AddMilestone(val title: String) : GoalEvent
    data class Tick(val milestoneId: String, val done: Boolean) : GoalEvent
    data class RenameMilestone(val milestoneId: String, val title: String) : GoalEvent
    data class DeleteMilestone(val milestoneId: String) : GoalEvent
    /** "Take it out": no longer under this goal. */
    data class TakeOut(val kind: Kind, val id: String) : GoalEvent
    data class Change(val title: String, val why: String, val targetOn: String) : GoalEvent
    /** "Keep it" on the question about the last milestone: it stays on the list. */
    data object KeepIt : GoalEvent
    /** "Put it away", and "Mark as reached". */
    data object MarkReached : GoalEvent
    data object LetGo : GoalEvent
    data object LookForOpportunities : GoalEvent
    /** The plan sheet was closed; what it did can be taken back. */
    data class PlanClosed(val undo: UndoState?) : GoalEvent
    data class PutUnder(val kind: Kind, val id: String) : GoalEvent
    data class Open(val kind: Kind, val id: String) : GoalEvent
    data object Delete : GoalEvent
    data object Undo : GoalEvent
}

/** One goal as its screen shows it. Changes are actions; the state comes back from the database. */
class GoalModel(private val graph: AppGraph, private val goalId: String) : ViewModel() {
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }
    /** The question about the last milestone is asked once. */
    private val asked = "asked:goal:$goalId"
    /** How many plan sheets were opened, and whether one is open now. */
    private val plan = MutableStateFlow(0 to false)

    private val screen = combine(
        graph.db.growthQueries().goal(goalId), graph.db.growthQueries().milestones(goalId), graph.db.growthQueries().under(goalId),
        graph.db.growthQueries().forGoal(goalId), graph.status.all(),
    ) { goal, milestones, under, choices, statuses ->
        if (goal == null) GoalScreenState(loading = false, gone = true) else {
            val done = milestones.count { it.doneAt != null }
            val all = milestones.isNotEmpty() && done == milestones.size
            GoalScreenState(
                loading = false, id = goalId, title = goal.title, why = goal.why, state = goal.state, targetOn = goal.targetOn.orEmpty(),
                calendar = calendarEvent(goal.title, goal.targetOn, null, graph.clock.zone()),
                targetLine = goal.targetOn?.let { "By " + Shorten.dayWords(it, graph.clock.today()) },
                progress = if (milestones.isEmpty()) null else "$done of ${milestones.size} done",
                milestones = milestones.map { MilestoneItem(it.id, it.title, it.doneAt != null) },
                projects = under.filter { it.kind == Kind.PROJECT }.map(::unders),
                topics = under.filter { it.kind == Kind.TOPIC }.map(::unders),
                habits = under.filter { it.kind == Kind.HABIT }.map(::unders),
                opportunities = under.filter { it.kind == Kind.FINDING }.map(::unders),
                choices = choices.map(::unders),
                askReached = all && goal.state == GoalState.ACTIVE && statuses.none { it.id == asked },
            )
        }
    }

    private val looking = combine(graph.db.growthQueries().searches(goalId), graph.db.growthQueries().finds(goalId)) { searches, finds ->
        searches.map(::unders) to finds.map(::unders)
    }

    val state: StateFlow<GoalScreenState> = combine(screen, looking, undoing.line, plan) { s, (searches, finds), u, (plans, planning) ->
        s.copy(searches = searches, finds = finds, undo = u, plans = plans, planning = planning)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalScreenState())

    fun on(event: GoalEvent) {
        when (event) {
            is GoalEvent.AddMilestone -> run(Action.AddMilestone(goalId, event.title))
            is GoalEvent.Tick -> run(Action.TickMilestone(event.milestoneId, event.done))
            is GoalEvent.RenameMilestone -> run(Action.EditMilestone(event.milestoneId, event.title))
            is GoalEvent.DeleteMilestone -> run(Action.Delete(Kind.MILESTONE, event.milestoneId))
            is GoalEvent.TakeOut -> run(Action.PutUnderGoal(goalId, event.kind, event.id, on = false))
            is GoalEvent.Change -> run(Action.EditGoal(goalId, title = event.title, why = event.why, targetOn = event.targetOn))
            GoalEvent.KeepIt -> answered()
            GoalEvent.MarkReached -> { answered(); run(Action.EditGoal(goalId, state = GoalState.REACHED)) }
            GoalEvent.LetGo -> run(Action.EditGoal(goalId, state = GoalState.DROPPED))
            GoalEvent.LookForOpportunities -> plan.value = plan.value.first + 1 to true
            is GoalEvent.PlanClosed -> { plan.value = plan.value.first to false; event.undo?.let { undoing.line.value = it } }
            is GoalEvent.PutUnder -> run(Action.PutUnderGoal(goalId, event.kind, event.id))
            is GoalEvent.Open -> Unit
            GoalEvent.Delete -> run(Action.Delete(Kind.GOAL, goalId))
            GoalEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
        }
    }

    private fun answered() { viewModelScope.launch { graph.status.ok(asked) } }

    private fun run(action: Action) { viewModelScope.launch { undoing.run(action) } }

    private fun unders(u: UnderRow) = UnderItem(u.id, u.kind, u.title, under(u))

    /** A project says its next step, a topic when something last came, an opportunity when it closes. */
    private fun under(u: UnderRow): String? {
        val today = graph.clock.today()
        return when (u.kind) {
            Kind.PROJECT -> u.nextStep?.let { "Next: $it" }
            Kind.TOPIC -> u.lastFoundAt?.let { "Something last came " + ageWords(it, graph.clock.now(), graph.clock.zone()) }
            Kind.FINDING -> u.deadline?.takeIf { d -> runCatching { LocalDate.parse(d) >= today }.getOrDefault(false) }?.let { "Closes " + Shorten.dayWords(it, today) }
            else -> null
        }
    }
}

package dev.oneapp.app.ui.growth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.GoalState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.GoalRow
import dev.oneapp.data.query.UnderRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the last change of this section did: its line and the log entry Undo takes back (null = nothing to take back). */
data class GrowthUndo(val line: String, val logId: String?)

/** One goal in the Goals section. line = "3 of 5 done". */
data class GoalItem(val id: String, val title: String, val line: String)

data class GoalsState(val loading: Boolean = true, val goals: List<GoalItem> = emptyList(), val putAway: List<GoalItem> = emptyList(), val undo: GrowthUndo? = null)

sealed interface GoalsEvent {
    data class Open(val id: String) : GoalsEvent
    data class Add(val title: String) : GoalsEvent
    data object Undo : GoalsEvent
}

/** Goals in the Goals section of Projects: the ones still on the list, and the reached or dropped ones folded under "Put away". */
class GoalsModel(private val graph: AppGraph) : ViewModel() {
    private val undo = MutableStateFlow<GrowthUndo?>(null)

    val state: StateFlow<GoalsState> = combine(graph.db.growthQueries().goals(), undo) { rows, u ->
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
            GoalsEvent.Undo -> undoLast()
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            undo.value = try { graph.runner.run(action).let { GrowthUndo(it.line, it.logId) } } catch (e: CantDo) { GrowthUndo(e.message.orEmpty(), null) }
        }
    }

    private fun undoLast() {
        val logId = undo.value?.logId ?: return
        viewModelScope.launch {
            undo.value = try { graph.runner.run(Action.UndoEntry(logId)); null } catch (e: CantDo) { GrowthUndo(e.message.orEmpty(), null) }
        }
    }

    private fun item(g: GoalRow) = GoalItem(g.id, g.title, goalLine(g.done, g.total))

    companion object {
        /** "3 of 5 done", or "No milestones yet" while there are none. */
        fun goalLine(done: Int, total: Int): String = if (total == 0) "No milestones yet" else "$done of $total done"
    }
}

data class MilestoneItem(val id: String, val title: String, val done: Boolean)
data class UnderItem(val id: String, val kind: Kind, val title: String)

/** Everything the goal screen shows. gone = the goal was deleted: the screen goes back. */
data class GoalScreenState(
    val loading: Boolean = true, val gone: Boolean = false, val title: String = "", val why: String? = null, val targetLine: String? = null,
    val state: GoalState = GoalState.ACTIVE, val progress: String? = null, val milestones: List<MilestoneItem> = emptyList(),
    val projects: List<UnderItem> = emptyList(), val topics: List<UnderItem> = emptyList(), val habits: List<UnderItem> = emptyList(),
    val opportunities: List<UnderItem> = emptyList(), val askReached: Boolean = false, val undo: GrowthUndo? = null,
)

sealed interface GoalEvent {
    data class AddMilestone(val title: String) : GoalEvent
    data class Tick(val milestoneId: String, val done: Boolean) : GoalEvent
    data class Change(val title: String, val why: String, val targetOn: String) : GoalEvent
    /** "Keep it" on the question about the last milestone: it stays on the list. */
    data object KeepIt : GoalEvent
    /** "Put it away", and "Mark as reached". */
    data object MarkReached : GoalEvent
    data object LetGo : GoalEvent
    data object LookForOpportunities : GoalEvent
    data object Delete : GoalEvent
    data object Undo : GoalEvent
}

/** One goal as its screen shows it. Changes are actions; the state comes back from the database. */
class GoalModel(private val graph: AppGraph, private val goalId: String) : ViewModel() {
    private val undo = MutableStateFlow<GrowthUndo?>(null)
    private val kept = MutableStateFlow(false)

    val state: StateFlow<GoalScreenState> = combine(
        graph.db.growthQueries().goal(goalId), graph.db.growthQueries().milestones(goalId), graph.db.growthQueries().under(goalId), undo, kept,
    ) { goal, milestones, under, u, keptOn ->
        if (goal == null) GoalScreenState(loading = false, gone = true) else {
            val done = milestones.count { it.doneAt != null }
            val all = milestones.isNotEmpty() && done == milestones.size
            GoalScreenState(
                loading = false, title = goal.title, why = goal.why, state = goal.state,
                targetLine = goal.targetOn?.let { "By " + Shorten.dayWords(it, graph.clock.today()) },
                progress = if (milestones.isEmpty()) null else "$done of ${milestones.size} done",
                milestones = milestones.map { MilestoneItem(it.id, it.title, it.doneAt != null) },
                projects = under.filter { it.kind == Kind.PROJECT }.map(::unders),
                topics = under.filter { it.kind == Kind.TOPIC }.map(::unders),
                habits = under.filter { it.kind == Kind.HABIT }.map(::unders),
                opportunities = under.filter { it.kind == Kind.FINDING }.map(::unders),
                askReached = all && goal.state == GoalState.ACTIVE && !keptOn, undo = u,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalScreenState())

    fun on(event: GoalEvent) {
        when (event) {
            is GoalEvent.AddMilestone -> run(Action.AddMilestone(goalId, event.title))
            is GoalEvent.Tick -> { kept.value = false; run(Action.TickMilestone(event.milestoneId, event.done)) }
            is GoalEvent.Change -> run(Action.EditGoal(goalId, title = event.title, why = event.why, targetOn = event.targetOn))
            GoalEvent.KeepIt -> kept.value = true
            GoalEvent.MarkReached -> run(Action.EditGoal(goalId, state = GoalState.REACHED))
            GoalEvent.LetGo -> run(Action.EditGoal(goalId, state = GoalState.DROPPED))
            GoalEvent.LookForOpportunities -> run(Action.PlanTopic(state.value.title, TopicKind.OPPORTUNITY, forKind = Kind.GOAL, forId = goalId))
            GoalEvent.Delete -> run(Action.Delete(Kind.GOAL, goalId))
            GoalEvent.Undo -> undoLast()
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch {
            undo.value = try { graph.runner.run(action).let { GrowthUndo(it.line, it.logId) } } catch (e: CantDo) { GrowthUndo(e.message.orEmpty(), null) }
        }
    }

    private fun undoLast() {
        val logId = undo.value?.logId ?: return
        viewModelScope.launch {
            undo.value = try { graph.runner.run(Action.UndoEntry(logId)); null } catch (e: CantDo) { GrowthUndo(e.message.orEmpty(), null) }
        }
    }

    private fun unders(u: UnderRow) = UnderItem(u.id, u.kind, u.title)
}

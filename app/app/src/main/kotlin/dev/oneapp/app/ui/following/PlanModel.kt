package dev.oneapp.app.ui.following

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Depth
import dev.oneapp.core.model.Place
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.research.LookLines
import dev.oneapp.core.research.First
import dev.oneapp.core.research.PlanByRules
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The plan sheet, ready to draw. Words are made here. closed = Follow or Not now was taken. */
data class PlanState(
    val title: String = "", val question: PlanQuestion? = null, val lookFor: List<String> = emptyList(), val where: String = "",
    val howOften: Choice = Choice("", emptyList(), -1), val howDeep: Choice = Choice("", emptyList(), -1), val forHowLong: Choice = Choice("", emptyList(), -1),
    val closed: Boolean = false, val undo: PlanUndo? = null, val problem: String? = null, val follow: String = "Follow this",
    val needsKey: Boolean = false,                          // it searches web pages and no paid search has a key
    val say: Boolean = false, val said: String? = null,     // "Say what to change" on a topic that runs, and the line it answers
)
/** One choice to me, with its two buttons; the first is the one filled in. */
data class PlanQuestion(val text: String, val answers: List<String>)
/** now = the line as it reads; options = what I can pick; chosen = the index in use, -1 when none of them is. */
data class Choice(val now: String, val options: List<String>, val chosen: Int)
data class PlanUndo(val line: String, val logId: String?)

enum class PlanField { HOW_OFTEN, HOW_DEEP, FOR_HOW_LONG }

sealed interface PlanEvent {
    data class Choose(val field: PlanField, val index: Int) : PlanEvent
    data class Answer(val index: Int) : PlanEvent
    /** A sentence of "I'll look for" rewritten. An empty one takes it out. */
    data class LookFor(val index: Int, val text: String) : PlanEvent
    data object Follow : PlanEvent
    data object NotNow : PlanEvent
    data object Undo : PlanEvent
    /** "Until a date", with the day. */
    data class Until(val day: LocalDate) : PlanEvent
    /** A sentence of "Say what to change". */
    data class Say(val text: String) : PlanEvent
}

/**
 * The plan sheet's model. The rules' plan shows at once. The saved topic's plan comes back with AI's answer, unless I touched
 * something first: then that answer is late and changes nothing. Follow starts the topic with the plan as I left it.
 * While a question waits nothing is saved, so that answering it leaves no second topic behind.
 */
class PlanModel(
    private val graph: AppGraph, sentence: String, start: Boolean = true,
    /** A topic that is planned already, such as the watch a project is offered: its plan shows, and nothing is made. */
    planned: Topic? = null,
    /** What is saved for the sentence: a goal's page asks for opportunities for that goal. */
    private val ask: (String) -> Action.PlanTopic = { Action.PlanTopic(it) },
) : ViewModel() {
    private val _state = MutableStateFlow(PlanState())
    val state: StateFlow<PlanState> = _state.asStateFlow()

    private var sentence = sentence
    private var plan = TopicPlan()
    private var title = ""
    private var question: PlanQuestion? = null
    private var touched = false
    private var generation = 0
    private var saved: Deferred<String?>? = null
    /** A topic that runs already is changed, not started again. */
    private val running = planned?.state == TopicState.ACTIVE || planned?.state == TopicState.PAUSED
    /** How often the app looks at first, while it decides that itself. */
    private var every = 2.0
    private var said: String? = null

    init {
        if (planned == null) {
            showRules()
            if (start && question == null) planSaved()
        } else {
            saved = CompletableDeferred(planned.id)
            every = planned.everyDays
            answered(planned.title, planned.plan)
        }
    }

    fun on(event: PlanEvent) {
        when (event) {
            is PlanEvent.Choose -> choose(event.field, event.index)
            is PlanEvent.Answer -> answer(event.index)
            PlanEvent.Follow -> follow()
            is PlanEvent.LookFor -> lookFor(event.index, event.text)
            PlanEvent.NotNow -> notNow()
            PlanEvent.Undo -> _state.value.undo?.logId?.let { id -> viewModelScope.launch { graph.runner.run(Action.UndoEntry(id)) } }
            is PlanEvent.Until -> {
                touched = true
                plan = plan.copy(untilDate = event.day.toString(), untilEvent = null)
                show()
            }
            is PlanEvent.Say -> say(event.text.trim())
        }
    }

    /** The plan that came back from the saved topic. Changes nothing when I have touched the plan since it was asked. */
    internal fun answered(title: String, plan: TopicPlan) {
        if (touched) return
        this.title = title
        this.plan = plan
        show()
    }

    private fun showRules() {
        val planned = PlanByRules.plan(sentence, First.topics, country(), graph.clock.today())
        title = planned.title
        every = planned.plan.everyDays ?: 2.0
        plan = planned.plan.copy(everyDays = null)
        question = planned.ask?.let { PlanQuestion(it, planned.answers) }
        show()
    }

    /** Saves the topic from the rules within a second; its AI answer comes in the same call, which waits up to 8 seconds for it. */
    private fun planSaved(): Deferred<String?> {
        val mine = ++generation
        val job = viewModelScope.async {
            try {
                graph.runner.run(ask(sentence)).ids.singleOrNull()
            } catch (e: CantDo) {
                _state.update { it.copy(problem = e.message) }
                null
            }
        }
        saved = job
        viewModelScope.launch {
            val id = withTimeoutOrNull(SAVE_WAIT_MS) { job.await() }
            if (id != null && mine == generation) graph.store.get(Tables.topic, id)?.let { answered(it.title, it.plan) }
        }
        return job
    }

    /** Closes; the topic waits under "Not started yet". */
    private fun notNow() {
        if (saved == null) planSaved()
        _state.update { it.copy(closed = true) }
    }

    private fun lookFor(index: Int, text: String) {
        val next = LookLines.change(plan, title, index, text, country(), graph.clock.today())
        if (next == plan) return
        touched = true
        plan = next
        show()
    }

    /** The same as the sentence typed on the topic's page: what I changed here is saved first, so that both stand. */
    private fun say(text: String) {
        if (text.isEmpty()) return
        val job = saved ?: return
        viewModelScope.launch {
            val id = job.await() ?: return@launch
            said = try {
                if (touched) graph.runner.run(Action.EditTopic(id, plan = plan))
                graph.runner.run(Action.CorrectTopic(id, text)).line
            } catch (e: CantDo) {
                e.message
            }
            touched = false
            graph.store.get(Tables.topic, id)?.let {
                every = it.everyDays
                answered(it.title, it.plan)
            }
        }
    }

    private fun choose(field: PlanField, index: Int) {
        touched = true
        plan = when (field) {
            PlanField.HOW_OFTEN -> if (index in EVERY.indices) plan.copy(everyDays = EVERY[index]) else plan
            PlanField.HOW_DEEP -> if (index in DEPTHS.indices) plan.copy(depth = DEPTHS[index]) else plan
            PlanField.FOR_HOW_LONG -> when (index) {
                0 -> plan.copy(untilDate = null, untilEvent = null)
                1 -> plan.copy(untilDate = graph.clock.today().plusMonths(1).toString(), untilEvent = null)
                else -> plan                                // a date comes with PlanEvent.Until
            }
        }
        show()
    }

    /** One of the two buttons of the question: the sentence takes the answer and the plan is made again. */
    private fun answer(index: Int) {
        sentence = PlanByRules.answered(sentence, index, graph.clock.today())
        showRules()
        question = null
        show()
        planSaved()
    }

    /** Starts the topic with the plan as it is now, once it is saved. */
    private fun follow() {
        val job = saved ?: planSaved()
        // What I approve is what I see: an answer still on its way changes nothing now.
        val mine = plan
        touched = true
        viewModelScope.launch {
            val id = job.await() ?: return@launch
            val out = try {
                graph.runner.run(if (running) Action.EditTopic(id, plan = mine) else Action.StartTopic(id, mine)).let { PlanUndo(it.line, it.logId) }
            } catch (e: CantDo) {
                PlanUndo(e.message.orEmpty(), null)
            }
            _state.update { it.copy(closed = true, undo = out) }
        }
    }

    private fun show() {
        _state.update {
            PlanState(
                title = title, question = question, lookFor = plan.lookFor, where = placeWords(plan),
                howOften = howOften(), howDeep = howDeep(), forHowLong = forHowLong(),
                closed = it.closed, undo = it.undo, problem = it.problem, follow = if (running) "Save changes" else "Follow this",
                needsKey = needsSearchKey(graph, plan), say = running, said = said,
            )
        }
    }

    private fun howOften(): Choice {
        val mine = plan.everyDays
        val now = when (mine) {
            null -> "${everyWords(every)}, and I'll adjust"
            1.0 -> "Daily"
            7.0 -> "Weekly"
            30.0 -> "Monthly"
            else -> everyWords(mine)
        }
        return Choice(now, EVERY_WORDS, EVERY.indexOf(mine))
    }

    private fun everyWords(days: Double): String =
        if (days == 1.0) "Every day" else "Every ${if (days % 1.0 == 0.0) days.toInt() else days} days"

    private fun howDeep(): Choice = Choice(DEPTH_WORDS.getValue(plan.depth), DEPTH_WORDS.values.toList(), DEPTHS.indexOf(plan.depth))

    private fun forHowLong(): Choice {
        val date = plan.untilDate
        val now = when {
            date != null -> "Until ${dayWords(LocalDate.parse(date), graph.clock.today())}"
            plan.untilEvent != null -> "Until ${plan.untilEvent}"
            else -> "Until you stop it"
        }
        val open = date == null && plan.untilEvent == null
        val chosen = when {
            open -> 0
            date == null -> -1
            date == graph.clock.today().plusMonths(1).toString() -> 1
            else -> 2
        }
        return Choice(now, listOf("Until you stop it", "For a month", "Until a date"), chosen)
    }

    private fun country(): String = Locale.getDefault().country

    /** "1 March", with the year only when it isn't this one. */
    private fun dayWords(day: LocalDate, now: LocalDate): String = day.format(if (day.year == now.year) DAY else DAY_YEAR)

    private companion object {
        const val SAVE_WAIT_MS = 8_000L
        val EVERY: List<Double?> = listOf(null, 1.0, 7.0, 30.0)
        val EVERY_WORDS = listOf("Let the app decide", "Daily", "Weekly", "Monthly")
        val DEPTHS: List<Depth> = listOf(Depth.AUTO, Depth.QUICK, Depth.DIG)
        val DEPTH_WORDS: Map<Depth, String> = mapOf(
            Depth.AUTO to "Quick looks, digging when something is unclear", Depth.QUICK to "Quick looks only", Depth.DIG to "Proper digs",
        )
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    }
}

internal const val WEB_NEEDS_KEY = "Web pages need a search key. Until then I look in the news."

/** True when the plan searches web pages and there is no key for any paid search. */
internal fun needsSearchKey(graph: AppGraph, plan: TopicPlan): Boolean =
    plan.queries.any { it.place == Place.WEB } && listOf(KeyName.EXA, KeyName.TAVILY, KeyName.DEEPSEEK, KeyName.BRAVE).none { graph.keys.get(it) != null }

private val PLACE_WORDS: Map<Place, String> = mapOf(
    Place.NEWS to "news", Place.PAPERS to "papers", Place.FORUMS to "discussions", Place.REPOS to "code", Place.APPS to "apps",
    Place.WEB to "the web", Place.VIDEOS to "videos", Place.PODCASTS to "podcasts", Place.JOBS to "jobs", Place.FUNDING to "funding", Place.EVENTS to "events",
)

/** Where a plan searches, as one line: "News, papers". */
internal fun placeWords(plan: TopicPlan): String {
    val names = plan.queries.map { it.place }.distinct().map { PLACE_WORDS.getValue(it) }.ifEmpty { listOf("news") }
    return names.joinToString(", ").replaceFirstChar { it.uppercase() }
}

package dev.oneapp.app.ui.following

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.query.TopicRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The folds of Following. Paused and Ended start folded; the rest start open. */
object FollowSection {
    const val PAUSED = "Paused"
    const val ENDED = "Ended"
    const val NOT_STARTED = "Not started yet"
    const val RADAR = "From your radar"
}

/** Everything the screen shows, ready to draw: words are made here. radarShown is eight at first, then all when asked. */
data class FollowingState(
    val loading: Boolean = true,
    val question: FollowQuestion? = null,
    val following: Boolean = false,
    val areas: List<TopicGroup> = emptyList(),
    val loose: List<TopicItem> = emptyList(),
    val paused: List<TopicItem> = emptyList(),
    val ended: List<TopicItem> = emptyList(),
    val notStarted: List<TopicItem> = emptyList(),
    val radar: List<TopicItem> = emptyList(),
    val radarShown: List<TopicItem> = emptyList(),
    val radarMore: Int = 0,
    val open: Set<String> = setOf(FollowSection.NOT_STARTED, FollowSection.RADAR),
    val problem: String? = null,
)

/** A topic's line: its name and how long ago it was last checked. */
data class TopicItem(val id: String, val title: String, val age: String)

/** An area with its topics, in the order of the list. */
data class TopicGroup(val title: String, val topics: List<TopicItem>)

/** One question that waits, with the words of its two buttons. yes runs the question's action; no lets it go. */
data class FollowQuestion(val askId: String, val title: String, val why: String, val yes: String, val no: String)

sealed interface FollowingEvent {
    /** A tap on one of the question's buttons. */
    data class Answer(val askId: String, val yes: Boolean) : FollowingEvent
    /** A tap on a topic or a chip: the host goes to the topic. */
    data class Open(val id: String) : FollowingEvent
    data class Fold(val section: String) : FollowingEvent
    data object MoreRadar : FollowingEvent
    data object FollowAll : FollowingEvent
}

/**
 * The Following screen's model: one StateFlow out, one on(event) in. Each answer or start is one action, so Undo takes back one at a time.
 * A refused action (CantDo) is shown as the problem line; nothing else changes.
 */
class FollowingModel(private val graph: AppGraph) : ViewModel() {
    private data class Ui(val radarAll: Boolean = false, val open: Set<String> = setOf(FollowSection.NOT_STARTED, FollowSection.RADAR), val problem: String? = null)

    private val ui = MutableStateFlow(Ui())
    private val queries = graph.db.topicQueries()

    val state: StateFlow<FollowingState> = combine(queries.list(), queries.questions(), ui) { rows, asks, u -> build(rows, asks, u) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FollowingState())

    fun on(event: FollowingEvent) {
        when (event) {
            is FollowingEvent.Answer -> run(Action.AnswerAsk(listOf(event.askId), event.yes))
            is FollowingEvent.Open -> Unit
            is FollowingEvent.Fold -> ui.update { it.copy(open = if (event.section in it.open) it.open - event.section else it.open + event.section) }
            FollowingEvent.MoreRadar -> ui.update { it.copy(radarAll = true) }
            FollowingEvent.FollowAll -> followAll()
        }
    }

    /** Starts each suggested topic in turn; the first refusal is the line, the rest still start. */
    private fun followAll() = viewModelScope.launch {
        var problem: String? = null
        for (topic in state.value.radar) {
            try { graph.runner.run(Action.StartTopic(topic.id)) } catch (e: CantDo) { problem = problem ?: e.message }
        }
        ui.update { it.copy(problem = problem) }
    }

    private fun run(action: Action) = viewModelScope.launch {
        try {
            graph.runner.run(action)
            ui.update { it.copy(problem = null) }
        } catch (e: CantDo) {
            ui.update { it.copy(problem = e.message) }
        }
    }

    private fun build(rows: List<TopicRow>, asks: List<Ask>, u: Ui): FollowingState {
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        fun item(t: TopicRow) = TopicItem(t.id, t.title, t.lastCheckedAt?.let { "Checked " + ageWords(it, now, zone) } ?: "Not checked yet")

        val areaRows = rows.filter { it.kind == TopicKind.AREA }
        val areaIds = areaRows.map { it.id }.toSet()
        val live = rows.filter { it.kind != TopicKind.AREA }
        val active = live.filter { it.state == TopicState.ACTIVE }
        // A topic under a binned area is not under one any more: it shows at the top.
        val groups = areaRows.mapNotNull { area -> active.filter { it.parentId == area.id }.takeIf { it.isNotEmpty() }?.let { TopicGroup(area.title, it.map(::item)) } }
        val loose = active.filter { it.parentId == null || it.parentId !in areaIds }.map(::item)
        val planned = live.filter { it.state == TopicState.PLANNED }
        val radar = planned.filter { it.preset?.startsWith(RADAR_PRESET) == true }.map(::item)
        val radarShown = if (u.radarAll) radar else radar.take(RADAR_FIRST)

        return FollowingState(
            loading = false,
            question = asks.firstOrNull()?.let { question(it) },
            following = groups.isNotEmpty() || loose.isNotEmpty(),
            areas = groups,
            loose = loose,
            paused = live.filter { it.state == TopicState.PAUSED }.map(::item),
            ended = live.filter { it.state == TopicState.ENDED || it.state == TopicState.STOPPED }.map(::item),
            notStarted = planned.filter { it.preset?.startsWith(RADAR_PRESET) != true }.map(::item),
            radar = radar,
            radarShown = radarShown,
            radarMore = radar.size - radarShown.size,
            open = u.open,
            problem = u.problem,
        )
    }

    /** A question about starting a topic, or about keeping one going or pausing it; the words of its buttons follow its action. */
    private fun question(ask: Ask): FollowQuestion {
        val pauses = ask.kind == AskKind.KEEP_TOPIC && runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull() is Action.PauseTopic
        val (yes, no) = when {
            ask.kind == AskKind.START_TOPIC -> "Follow this" to "Not now"
            pauses -> "Pause it" to "Keep it"
            else -> "Keep following" to "Let it end"
        }
        return FollowQuestion(ask.id, ask.title, ask.why, yes, no)
    }

    private companion object {
        const val RADAR_PRESET = "import:"
        const val RADAR_FIRST = 8
    }
}

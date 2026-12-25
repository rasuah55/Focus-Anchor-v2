package dev.oneapp.app.ui.following

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Line
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.routeTo
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import dev.oneapp.core.today
import dev.oneapp.data.query.InterestedRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Status
import dev.oneapp.core.research.LookWords
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.research.First
import dev.oneapp.core.research.ReadyPlan
import dev.oneapp.core.text.Words
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.data.query.TopicRow
import dev.oneapp.core.net.KeyName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The folds of Following. Paused and Ended start folded; the rest start open. */
object FollowSection {
    const val ANSWERS = "Answers"
    const val PAUSED = "Paused"
    const val ENDED = "Ended"
    const val NOT_STARTED = "Not started yet"
    const val RADAR = "From your radar"
    const val READY = "Ready to follow"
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
    /** The ready plans not started, shown while nothing is followed. */
    val ready: List<ReadyChip> = emptyList(),
    val readyShown: List<ReadyChip> = emptyList(),
    val readyMore: Int = 0,
    /** The ready plans not started, folded, once something is followed. */
    val readyLeft: List<ReadyChip> = emptyList(),
    val open: Set<String> = setOf(FollowSection.NOT_STARTED, FollowSection.RADAR),
    val undo: UndoState? = null,
    /** The sentence whose plan sheet is open. plans counts the sheets, so each starts fresh. */
    val planFor: String? = null,
    val plans: Int = 0,
    /** Sources, newsletters, opportunities and More show: something is followed or was, or there is a source. */
    val blocks: Boolean = false,
    val interested: List<InterestedItem> = emptyList(),
    /** What I had it look up once. */
    val answers: List<TopicItem> = emptyList(),
    val settings: List<SettingItem> = emptyList(),
    val moreOpen: Boolean = false,
    /** There is no AI key yet. */
    val noKey: Boolean = false,
    /** What **Look now** is doing, or found. */
    val look: String? = null,
)

/** An opportunity I'm interested in. by = "By 12 June", or null when no deadline is known. */
data class InterestedItem(val id: String, val title: String, val by: String?)

/** A topic's line: its name and how long ago it was last checked. */
data class TopicItem(val id: String, val title: String, val age: String)

/** An area with its topics, in the order of the list, and the ready plans of this area that aren't started. */
data class TopicGroup(val title: String, val topics: List<TopicItem>, val also: List<ReadyChip> = emptyList(), val id: String = "")

/** A plan that is filled in already. A tap shows it; one more follows it. */
data class ReadyChip(val title: String, val sentence: String)

/** One question that waits, with the words of its two buttons. yes runs the question's action; no lets it go. */
data class FollowQuestion(val askId: String, val title: String, val why: String, val yes: String, val no: String)

sealed interface FollowingEvent {
    /** "All findings" at the end of the list. */
    data object Findings : FollowingEvent
    /** A tap on one of the question's buttons. */
    data class Answer(val askId: String, val yes: Boolean) : FollowingEvent
    /** A tap on a topic or a chip: the host goes to the topic. */
    data class Open(val id: String) : FollowingEvent
    data class Fold(val section: String) : FollowingEvent
    data object MoreRadar : FollowingEvent
    data object FollowAll : FollowingEvent
    data class Plan(val sentence: String) : FollowingEvent
    data class Planned(val undo: UndoState?) : FollowingEvent
    data object MoreReady : FollowingEvent
    data object FollowAllReady : FollowingEvent
    data object Undo : FollowingEvent
    /** **Follow something new**: the host opens the box. */
    data object New : FollowingEvent
    data object Opportunities : FollowingEvent
    /** A tap on an opportunity: the host shows its card. */
    data class Opportunity(val id: String) : FollowingEvent
    data object More : FollowingEvent
    /** **What a key adds**: the host opens Keys for AI and search. */
    data object Keys : FollowingEvent
    data class Change(val action: Action.ChangeSetting) : FollowingEvent
}

/**
 * The Following screen's model: one StateFlow out, one on(event) in. Each answer or start is one action, so Undo takes back one at a time.
 * A refused action (CantDo) says why on the line where Undo stands.
 */
class FollowingModel(private val graph: AppGraph) : ViewModel() {
    private data class Ui(val radarAll: Boolean = false, val readyAll: Boolean = false,
        val open: Set<String> = setOf(FollowSection.NOT_STARTED, FollowSection.RADAR), val planFor: String? = null, val plans: Int = 0,
        val moreOpen: Boolean = false)
    /** What is below the topics. */
    private data class Below(val interested: List<InterestedRow>, val sources: Boolean, val settings: List<SettingItem>, val status: List<Status>)

    private val ui = MutableStateFlow(Ui())
    private val queries = graph.db.topicQueries()
    private val undoing = Undoing(viewModelScope) { graph.runner.run(it) }

    @Suppress("UNCHECKED_CAST")
    private val settings: Flow<List<SettingItem>> = combine(Settings.all.filter { it.where == Where.FOLLOWING }.map { s ->
        graph.settings.flow(s as Setting<Any>).map { SettingItem(s, it) }
    }) { it.toList() }

    private val below: Flow<Below> = combine(queries.interested(), graph.db.channelQueries().picked(), graph.db.channelQueries().newsletters(), settings, graph.status.all()) { o, p, n, s, status ->
        Below(o, p.isNotEmpty() || n.isNotEmpty(), s, status)
    }

    val state: StateFlow<FollowingState> = combine(queries.list(), queries.questions(), ui, undoing.line, below) { rows, asks, u, undo, b -> build(rows, asks, u, b).copy(undo = undo, noKey = graph.keys.get(KeyName.OPENROUTER).isNullOrBlank()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FollowingState())

    fun on(event: FollowingEvent) {
        when (event) {
            // A yes may have followed a source.
            is FollowingEvent.Answer -> viewModelScope.launch { undoing.run(Action.AnswerAsk(listOf(event.askId), event.yes)); if (event.yes) graph.readNew() }
            is FollowingEvent.Open -> Unit
            is FollowingEvent.Fold -> ui.update { it.copy(open = if (event.section in it.open) it.open - event.section else it.open + event.section) }
            FollowingEvent.MoreRadar -> ui.update { it.copy(radarAll = true) }
            FollowingEvent.MoreReady -> ui.update { it.copy(readyAll = true) }
            FollowingEvent.FollowAll -> followAll()
            FollowingEvent.FollowAllReady -> followAllReady()
            is FollowingEvent.Plan -> ui.update { it.copy(planFor = event.sentence, plans = it.plans + 1) }
            is FollowingEvent.Planned -> { ui.update { it.copy(planFor = null) }; event.undo?.let { undoing.line.value = it } }
            FollowingEvent.Undo -> undoing.line.value?.logId?.let { run(Action.UndoEntry(it)) }
            FollowingEvent.New, FollowingEvent.Keys, FollowingEvent.Findings, FollowingEvent.Opportunities, is FollowingEvent.Opportunity -> Unit // the host moves there
            FollowingEvent.More -> ui.update { it.copy(moreOpen = !it.moreOpen) }
            is FollowingEvent.Change -> run(event.action)
        }
    }

    /** Starts each suggested topic in turn; one that is refused leaves the rest to start. */
    private fun followAll() = viewModelScope.launch {
        for (topic in state.value.radar) undoing.run(Action.StartTopic(topic.id))
    }

    private fun followAllReady() = viewModelScope.launch {
        for (plan in state.value.ready.ifEmpty { state.value.readyLeft }) {
            val id = undoing.run(Action.PlanTopic(plan.sentence))?.ids?.singleOrNull() ?: continue
            undoing.run(Action.StartTopic(id))
        }
    }

    private fun run(action: Action) = viewModelScope.launch { undoing.run(action) }

    private fun build(rows: List<TopicRow>, asks: List<Ask>, u: Ui, b: Below): FollowingState {
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        fun item(t: TopicRow) = TopicItem(t.id, t.title, t.lastCheckedAt?.let { "Checked " + ageWords(it, now, zone) } ?: "Not checked yet")

        val areaRows = rows.filter { it.kind == TopicKind.AREA }
        val areaIds = areaRows.map { it.id }.toSet()
        val live = rows.filter { it.kind != TopicKind.AREA }
        val active = live.filter { it.state == TopicState.ACTIVE }
        // A topic under a binned area is not under one any more: it shows at the top.
        // A ready plan is taken once a topic came from it, or one has its name.
        val taken = rows.mapNotNull { it.preset }.toSet()
        val names = rows.map { Words.plain(it.title) }.toSet()
        val ready = First.topics.filter { it.key !in taken && Words.plain(it.title) !in names }
        fun chip(p: ReadyPlan) = ReadyChip(p.title, p.sentence)
        val groups = areaRows.mapNotNull { area ->
            val own = active.filter { it.parentId == area.id }
            val also = ready.filter { Words.plain(it.area) == Words.plain(area.title) }.map(::chip)
            if (own.isEmpty()) null else TopicGroup(area.title, own.map(::item), also, area.id)
        }
        val loose = active.filter { it.parentId == null || it.parentId !in areaIds }.map(::item)
        val planned = live.filter { it.state == TopicState.PLANNED }
        val radar = planned.filter { it.preset?.startsWith(RADAR_PRESET) == true }.map(::item)
        val radarShown = if (u.radarAll) radar else radar.take(FIRST)

        val following = groups.isNotEmpty() || loose.isNotEmpty()
        val offered = if (following) emptyList() else ready.map(::chip)
        val offeredShown = if (u.readyAll) offered else offered.take(FIRST)

        val (answered, ended) = live.filter { it.state == TopicState.ENDED || it.state == TopicState.STOPPED }
            .partition { it.kind == TopicKind.QUESTION && it.state == TopicState.ENDED }
        val paused = live.filter { it.state == TopicState.PAUSED }
        val today = graph.clock.today()
        val interested = b.interested.map { o -> InterestedItem(o.id, o.title, o.deadline?.let { "By " + Shorten.dayWords(it, today).removePrefix("on ") }) }
        val everFollowed = following || paused.isNotEmpty() || ended.isNotEmpty() || answered.isNotEmpty()

        return FollowingState(
            loading = false,
            question = asks.firstOrNull()?.let { question(it) },
            following = following,
            areas = groups,
            loose = loose,
            paused = paused.map(::item),
            ended = ended.map(::item),
            answers = answered.map(::item),
            blocks = everFollowed || b.sources || interested.isNotEmpty(),
            interested = interested,
            settings = b.settings,
            moreOpen = u.moreOpen,
            notStarted = planned.filter { it.preset?.startsWith(RADAR_PRESET) != true }.map(::item),
            radar = radar,
            radarShown = radarShown,
            radarMore = radar.size - radarShown.size,
            open = u.open,
            ready = offered,
            readyShown = offeredShown,
            readyMore = offered.size - offeredShown.size,
            readyLeft = if (following) ready.map(::chip) else emptyList(),
            planFor = u.planFor,
            plans = u.plans,
            look = b.status.firstOrNull { it.id == LookWords.ID }?.let { LookWords.shown(it.detail, it.at, now) }?.second
                ?.takeIf { it != LookWords.RUNNING || graph.connected() },
        )
    }

    /** A question about starting a topic, or about keeping one going or pausing it; the words of its buttons follow its action. */
    private fun question(ask: Ask): FollowQuestion {
        val action = runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull()
        val (yes, no) = when {
            ask.kind == AskKind.FOLLOW_SOURCE -> "Follow" to "Not now"
            ask.kind == AskKind.START_TOPIC -> "Follow this" to "Not now"
            ask.kind == AskKind.KEEP_TOPIC && action is Action.PauseTopic -> "Pause it" to "Keep it"
            action is Action.CorrectTopic -> "Change it" to "Keep it"
            else -> "Keep following" to "Let it end"
        }
        return FollowQuestion(ask.id, ask.title, ask.why, yes, no)
    }

    private companion object {
        const val RADAR_PRESET = "import:"
        const val FIRST = 8
    }
}

/**
 * Following as the shell places it: the screen with the sources and newsletters in it, and their sheets and the plan sheet over it. The sheets
 * stand outside the list, so that scrolling or the keyboard can't take one away.
 */
@Composable fun Following(graph: AppGraph, go: (Route) -> Unit) {
    val model = viewModel<FollowingModel>(key = "following") { FollowingModel(graph) }
    val state by model.state.collectAsStateWithLifecycle()
    val sources = viewModel<SourcesModel> { SourcesModel(graph) }
    val sourcesState by sources.state.collectAsStateWithLifecycle()
    val letters = viewModel<NewsletterModel> { NewsletterModel(graph) }
    val lettersState by letters.state.collectAsStateWithLifecycle()
    // Nothing until all of it is read: a list drawn short first loses the place when the app opens again.
    val loading = state.loading || !sourcesState.loaded || !lettersState.loaded
    FollowingScreen(
        state.copy(loading = loading),
        sources = { SourcesPart(sources, sourcesState, go) },
        newsletters = { NewsletterBlock(lettersState.block, { if (it is NewsletterEvent.Open) go(Route.SourceOf(it.id)) else letters.on(it) }, Modifier) },
        mailbox = {
            // Once set up, the block itself: the address is needed to sign up, before anything has come in.
            val block = lettersState.block
            if (block.address == null && block.refused == null) Line("Set up the mailbox", { letters.on(NewsletterEvent.Setup) })
            else NewsletterBlock(block, { if (it is NewsletterEvent.Open) go(Route.SourceOf(it.id)) else letters.on(it) }, Modifier)
        },
        on = { event ->
            when (event) {
                is FollowingEvent.Open -> go(Route.TopicOf(event.id))
                // The box takes a line that starts like this for Follow, and the cursor stands behind it.
                FollowingEvent.New -> go(Route.BoxScreen("follow "))
                FollowingEvent.Opportunities -> go(Route.Opportunities)
                FollowingEvent.Keys -> go(Route.LogStatus("Keys for AI and search"))
                FollowingEvent.Findings -> go(Route.Findings(""))
                is FollowingEvent.Opportunity -> go(routeTo(Kind.FINDING, event.id))
                else -> model.on(event)
            }
        },
    )
    SourcesSheets(graph, sources, sourcesState, go)
    lettersState.setup?.let { MailSetupSheet(it, letters::on) }
    state.planFor?.let { sentence ->
        val plan = viewModel<PlanModel>(key = "following-plan:${state.plans}") { PlanModel(graph, sentence) }
        val planState by plan.state.collectAsStateWithLifecycle()
        LaunchedEffect(planState.closed) {
            if (planState.closed) model.on(FollowingEvent.Planned(planState.undo?.let { UndoState(it.line, it.logId) }))
        }
        if (!planState.closed) PlanSheet(planState, plan::on)
    }
}

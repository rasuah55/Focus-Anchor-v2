package dev.oneapp.app.ui.topic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.following.SourcesEvent
import dev.oneapp.app.ui.following.SourcesModel
import dev.oneapp.app.ui.following.SourcesSheets
import dev.oneapp.app.ui.following.noAnswer
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.digest.Shown
import dev.oneapp.app.ui.following.PlanModel
import dev.oneapp.app.ui.following.PlanSheet
import dev.oneapp.app.ui.following.ReadyChip
import dev.oneapp.app.ui.following.placeWords
import dev.oneapp.app.ui.parts.FindingDeck
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Account
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Judge
import dev.oneapp.core.research.LookWords
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.settings.Settings
import dev.oneapp.app.ui.following.needsSearchKey
import dev.oneapp.app.ui.parts.digInr
import kotlin.math.roundToInt
import dev.oneapp.core.text.Words
import dev.oneapp.core.text.ageWords
import dev.oneapp.core.today
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val NEWEST = 3

/** What the plan sheet was opened for. */
sealed interface Planning {
    /** **Change**: the plan of this topic. */
    data class Change(val topic: Topic) : Planning
    /** ownWords: typed for a sensitive topic, so the search isn't tied to it. */
    data class Opportunities(val sentence: String, val ownWords: Boolean = false) : Planning
    /** A chip of "Also in …". */
    data class Ready(val sentence: String) : Planning
}

data class LeftOut(val id: String, val title: String, val why: String)

/** A topic or a source as one line: what a tap opens and what it says. */
data class Named(val id: String, val title: String, val quiet: String? = null)

/** The newest account of a topic. opened = I have read it, so it folds. */
data class Standing(val card: Shown, val day: String, val opened: Boolean)

data class TopicState(
    val loading: Boolean = true, val gone: Boolean = false, val id: String = "", val title: String = "", val kind: TopicKind = TopicKind.INTEREST,
    val state: dev.oneapp.core.model.TopicState = dev.oneapp.core.model.TopicState.ACTIVE,
    val age: String = "", val stateLine: String? = null,
    val quiet: String? = null,                              // "Nothing new happened while it was paused."
    val cards: List<Shown> = emptyList(), val older: Boolean = false,
    val lookFor: List<String> = emptyList(), val left: List<LeftOut> = emptyList(),
    val places: String = "", val sources: List<Named> = emptyList(),
    val own: List<Named> = emptyList(), val also: List<ReadyChip> = emptyList(),    // of an area
    val areas: List<Named> = emptyList(), val sensitive: Boolean = false, val online: Boolean = true,
    val marked: Sensitivity.Why? = null,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    val planning: Planning? = null, val plans: Int = 0, val undo: UndoState? = null,
    val askWords: Boolean = false,                          // a sensitive topic: what to look for is mine to say
    val news: String? = null,                               // "Nothing new since 3 March."
    val looked: Boolean = false,                            // at least once
    val look: String? = null, val looking: Boolean = false, // what **Look now** says, and whether it is still at it
    val decision: String? = null,                           // "Next decision: 27 January"
    val needsKey: Boolean = false,
    val account: Standing? = null,
    val digAsk: String? = null, val digging: String? = null,
)

sealed interface TopicEvent {
    data class Card(val id: String, val event: FindingEvent) : TopicEvent
    data class Remind(val id: String, val day: LocalDate) : TopicEvent
    data object LookNow : TopicEvent
    data object Change : TopicEvent
    data object Opportunities : TopicEvent
    /** My own words for a sensitive topic's opportunities; NoWords closes the question. */
    data class LookFor(val words: String) : TopicEvent
    data object NoWords : TopicEvent
    data object Study : TopicEvent
    data class CheckBack(val day: LocalDate) : TopicEvent
    /** until = null: until I say. */
    data class Pause(val until: LocalDate?) : TopicEvent
    data object Resume : TopicEvent
    data object Stop : TopicEvent
    data class Sensitive(val on: Boolean) : TopicEvent
    /** An empty id takes it out of its area. */
    data class Move(val areaId: String) : TopicEvent
    data class NewArea(val name: String) : TopicEvent
    data class Ready(val sentence: String) : TopicEvent
    data class Planned(val undo: UndoState?) : TopicEvent
    data object Undo : TopicEvent
    /** **Add a source**: the host opens the sheet. */
    data object AddSource : TopicEvent
    /** **Dig into this**, the yes to its price, and the no. */
    data object Dig : TopicEvent
    data object DigNow : TopicEvent
    data object NoDig : TopicEvent
}

/** One topic's page, or an area's: its topics and the ready plans not started. */
class TopicModel(private val graph: AppGraph, private val id: String, run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private data class Ui(val planning: Planning? = null, val plans: Int = 0, val askWords: Boolean = false, val digAsk: String? = null)

    private val undoing = Undoing(viewModelScope, run)
    private val deck = FindingDeck(graph, viewModelScope, undoing)
    private val ui = MutableStateFlow(Ui())
    private val _state = MutableStateFlow(TopicState())
    val state: StateFlow<TopicState> = _state

    init {
        val changes: List<Flow<Any>> = listOf(
            graph.db.invalidationTracker.createFlow("topic", "finding", "finding_source", "item", "link", "source", "log", "note", "opportunity", "project", "status"),
            graph.researchStarter.running(), graph.digging, deck.marks, ui,
        )
        viewModelScope.launch {
            merge(*changes.toTypedArray()).conflate().collect {
                val u = ui.value
                _state.value = build().copy(planning = u.planning, plans = u.plans, undo = undoing.line.value, askWords = u.askWords, digAsk = u.digAsk)
            }
        }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: TopicEvent) {
        when (event) {
            is TopicEvent.Card -> deck.on(event.id, event.event)
            is TopicEvent.Remind -> deck.remind(event.id, event.day)
            TopicEvent.LookNow -> lookNow()
            TopicEvent.Change -> viewModelScope.launch { topic()?.let { plan(Planning.Change(it)) } }
            TopicEvent.Opportunities -> viewModelScope.launch { opportunities() }
            is TopicEvent.LookFor -> plan(Planning.Opportunities(event.words.trim(), ownWords = true))
            TopicEvent.NoWords -> ui.update { it.copy(askWords = false) }
            TopicEvent.Study -> send(Action.AddStudy(_state.value.title, Kind.TOPIC, id))
            is TopicEvent.CheckBack -> send(Action.CheckBack(event.day.toString(), Kind.TOPIC, id, label = _state.value.title))
            is TopicEvent.Pause -> send(Action.PauseTopic(id, until = event.until?.toString()))
            TopicEvent.Resume -> send(Action.ResumeTopic(id))
            TopicEvent.Stop -> send(Action.StopTopic(id))
            is TopicEvent.Sensitive -> send(Action.TagSensitive(Kind.TOPIC, id, event.on))
            is TopicEvent.Move -> send(Action.EditTopic(id, parentId = event.areaId))
            is TopicEvent.NewArea -> newArea(event.name.trim())
            is TopicEvent.Ready -> plan(Planning.Ready(event.sentence))
            is TopicEvent.Planned -> {
                ui.update { it.copy(planning = null) }
                event.undo?.let { undoing.line.value = it }
            }
            TopicEvent.Undo -> undoing.line.value?.logId?.let { send(Action.UndoEntry(it)) }
            TopicEvent.AddSource -> Unit
            TopicEvent.Dig -> askDig()
            TopicEvent.DigNow -> if (graph.connected()) {
                ui.update { it.copy(digAsk = null) }
                send(Action.DigDeeper(Kind.TOPIC, id))
            }
            TopicEvent.NoDig -> ui.update { it.copy(digAsk = null) }
        }
    }

    /** The price is asked first when it is above `money.askAboveInr`. */
    private fun askDig() {
        if (!graph.connected()) return
        viewModelScope.launch {
            val inr = digInr(graph)
            if (inr > graph.settings.get(Settings.askAboveInr)) ui.update { it.copy(digAsk = "Digging deeper will cost about ₹${inr.roundToInt()}.") }
            else undoing.run(Action.DigDeeper(Kind.TOPIC, id))
        }
    }

    private fun send(action: Action) {
        viewModelScope.launch { undoing.run(action) }
    }

    private fun plan(what: Planning) = ui.update { Ui(what, it.plans + 1) }

    /** A look can't be taken back, so its line has no Undo. */
    private fun lookNow() {
        if (!graph.connected()) return
        viewModelScope.launch { if (undoing.run(Action.CheckNow(id)) != null) undoing.line.value = undoing.line.value?.copy(logId = null) }
    }

    /** Nothing of a sensitive topic goes into a search, so there I say what to look for. */
    private suspend fun opportunities() {
        val t = topic() ?: return
        if (Sensitivity(graph.db).of(Kind.TOPIC, id)) ui.update { it.copy(askWords = true) } else plan(Planning.Opportunities(subject(t)))
    }

    /**
     * What opportunities are looked for: the topic's main word. It must differ from the topic's own name, or the new topic
     * would be taken for this one.
     */
    private fun subject(t: Topic): String {
        val word = t.plan.must.firstOrNull()?.takeIf { Words.plain(it) != Words.plain(t.title) }
        return word ?: "${t.title} opportunities"
    }

    /** An area of this name is used; else one is made, and started so that the night doesn't take it for an old plan. */
    private fun newArea(name: String) {
        if (name.isEmpty()) return
        viewModelScope.launch {
            val old = topics().firstOrNull { it.kind == TopicKind.AREA && Words.plain(it.title) == Words.plain(name) }
            val area = old?.id ?: undoing.run(Action.PlanTopic(name, TopicKind.AREA))?.ids?.singleOrNull() ?: return@launch
            if (old == null) {
                undoing.run(Action.StartTopic(area))
                val made = graph.store.get(Tables.topic, area)
                if (made != null && (made.title != name || made.parentId != null)) undoing.run(Action.EditTopic(area, title = name, parentId = ""))
            }
            undoing.run(Action.EditTopic(id, parentId = area))
        }
    }

    private suspend fun topic(): Topic? = graph.store.get(Tables.topic, id)?.takeIf { it.deletedAt == null }

    private suspend fun topics(): List<Topic> = graph.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL ORDER BY title, id"))

    private suspend fun build(): TopicState {
        val t = topic() ?: return TopicState(loading = false, gone = true)
        val now = graph.clock.now()
        val today = graph.clock.today()
        val all = topics()
        val areas = all.filter { it.kind == TopicKind.AREA && it.id != id }.map { Named(it.id, it.title) }
        val base = TopicState(
            loading = false, id = t.id, title = t.title, kind = t.kind, state = t.state, sensitive = t.sensitive, areas = areas, today = today,
            online = graph.connected(), marked = Sensitivity(graph.db).why(Kind.TOPIC, t.id),
        )
        if (t.kind == TopicKind.AREA) return area(t, all, base)
        val account = graph.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND state != 'DISMISSED' AND kind = 'ACCOUNT' ORDER BY foundAt DESC, id LIMIT 1",
        ) { it.bindText(1, id) }).firstOrNull()
        val found = graph.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE topicId = ? AND id != ? AND deletedAt IS NULL AND state != 'DISMISSED' ORDER BY foundAt DESC, id LIMIT ${NEWEST + 1}",
        ) { it.bindText(1, id); it.bindText(2, account?.id.orEmpty()) })
        val newest = graph.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND kind NOT IN ('ACCOUNT', 'SHIFT') ORDER BY foundAt DESC LIMIT 1",
        ) { it.bindText(1, id) }).firstOrNull()?.foundAt
        val quiet = quiet(t)
        val row = graph.status.get(LookWords.ID)
        val look = row?.let { LookWords.shown(it.detail, it.at, now) }?.takeIf { it.first == id || it.first == "" }?.second
        val running = look == LookWords.RUNNING
        return base.copy(
            age = t.lastCheckedAt?.let { "Checked " + ageWords(it, now, graph.clock.zone()) } ?: "Not checked yet",
            stateLine = stateLine(t, today),
            quiet = quiet,
            news = if (quiet == null) Judge.newsLine(newest, t.lastCheckedAt, now, graph.clock.zone()) else null,
            looked = t.lastCheckedAt != null,
            look = look?.takeIf { !running || base.online },
            looking = running && base.online,
            decision = TopicRules.nextDecision(t.plan.knownDates, today),
            needsKey = needsSearchKey(graph, t.plan),
            account = account?.let {
                Standing(Shown(it.id, deck.view(it), it.id in deck.marks.value.open), TopicRules.dayWords(graph.clock.dayOf(it.foundAt), today), it.openedAt != null)
            },
            digging = if (id in graph.digging.value) "Digging into ${t.plan.must.firstOrNull() ?: t.title}. This takes a few minutes; you can leave." else null,
            cards = found.take(NEWEST).map { Shown(it.id, deck.view(it), it.id in deck.marks.value.open) },
            older = found.size > NEWEST,
            lookFor = t.plan.lookFor,
            left = leftOut(),
            places = placeWords(t.plan),
            sources = sources(),
        )
    }

    /** The ready plans of this area that no topic came from and none is named after. */
    private fun area(t: Topic, all: List<Topic>, base: TopicState): TopicState {
        val taken = all.mapNotNull { it.preset }.toSet()
        val names = all.map { Words.plain(it.title) }.toSet()
        val also = First.topics.filter { Words.plain(it.area) == Words.plain(t.title) && it.key !in taken && Words.plain(it.title) !in names }
        val own = all.filter { it.parentId == id && it.state != dev.oneapp.core.model.TopicState.PLANNED }
        return base.copy(own = own.map { Named(it.id, it.title) }, also = also.map { ReadyChip(it.title, it.sentence) })
    }

    private fun stateLine(t: Topic, today: LocalDate): String? = when (t.state) {
        dev.oneapp.core.model.TopicState.PAUSED -> t.stateWhy?.takeIf { it.startsWith("Paused") }
            ?: t.resumeOn?.let { "Paused until " + Shorten.dayWords(it, today) } ?: "Paused"
        dev.oneapp.core.model.TopicState.STOPPED -> "Stopped"
        dev.oneapp.core.model.TopicState.ENDED -> "Ended"
        dev.oneapp.core.model.TopicState.PLANNED -> "Not started yet"
        dev.oneapp.core.model.TopicState.ACTIVE -> t.plan.untilDate?.let { iso ->
            runCatching { LocalDate.parse(iso) }.getOrNull()?.let { "Until " + TopicRules.dayWords(it, today) }
        }
    }

    /**
     * After a pause in which nothing happened no account is written (I6.1): the page says so, from the first look after the resume
     * until something new is found.
     */
    private suspend fun quiet(t: Topic): String? {
        if (t.state != dev.oneapp.core.model.TopicState.ACTIVE) return null
        val resumed = lastLog("resume_topic", graph.clock.now()) ?: return null
        val paused = lastLog("pause_topic", resumed.at) ?: return null
        if ((t.lastCheckedAt ?: 0) < resumed.at) return null
        val found = graph.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND kind NOT IN ('ACCOUNT', 'SHIFT')",
        ) { it.bindText(1, id) })
        if (found.any { it.foundAt > resumed.at }) return null
        val account = Account.of(found, graph.clock.dayOf(paused.at), graph.clock.dayOf(resumed.at), graph.clock) ?: return null
        return account.body.takeIf { account.body.startsWith("Nothing new") }
    }

    private suspend fun lastLog(type: String, before: Long): LogEntry? = graph.db.daoOf(Tables.log).many(RoomRawQuery(
        "SELECT * FROM log WHERE aboutId = ? AND action LIKE '%\"$type\"%' AND undo != 'DONE' AND at <= $before ORDER BY at DESC, rev DESC LIMIT 1",
    ) { it.bindText(1, id) }).firstOrNull()

    /** What was looked at for this topic, by its searches or in its sources, and wasn't a finding; in the order of the reasons. */
    private suspend fun leftOut(): List<LeftOut> = graph.db.item().many(RoomRawQuery(
        "SELECT * FROM item WHERE state = 'DROPPED' AND dropWhy IS NOT NULL AND (topicId = ?1 OR (topicId IS NULL AND sourceId IN " +
            "(SELECT toId FROM link WHERE fromId = ?1 AND role = 'LOOKS_IN' AND state = 'ACTIVE' AND deletedAt IS NULL))) ORDER BY seenAt DESC, id",
    ) { it.bindText(1, id) }).sortedBy { it.dropWhy }.map { LeftOut(it.id, it.title.ifBlank { it.url }, words(it.dropWhy!!)) }

    private fun words(why: DropReason): String = when (why) {
        DropReason.OFF_TOPIC -> "Not about this"
        DropReason.OLD -> "Too old"
        DropReason.REPEAT -> "Already had it"
        DropReason.BLOCKED -> "From a source you blocked"
        DropReason.CLOSED -> "Closed already"
        DropReason.EMPTY -> "Nothing in it"
    }

    private suspend fun sources(): List<Named> = graph.db.daoOf(Tables.source).many(RoomRawQuery(
        "SELECT * FROM source WHERE deletedAt IS NULL AND id IN " +
            "(SELECT toId FROM link WHERE fromId = ? AND role = 'LOOKS_IN' AND state = 'ACTIVE' AND deletedAt IS NULL) ORDER BY title, id",
    ) { it.bindText(1, id) }).map { Named(it.id, it.title, if (it.state == dev.oneapp.core.model.SourceState.BROKEN) noAnswer(it.lastOkAt ?: it.createdAt, graph.clock) else null) }
}

/** A topic's page as the shell places it, with the plan sheet over it. A topic that was deleted goes back. */
@Composable fun Topic(graph: AppGraph, nav: Nav, id: String) {
    val model = viewModel<TopicModel>(key = "topic:$id") { TopicModel(graph, id) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    val sources = viewModel<SourcesModel>(key = "topic-sources:$id") { SourcesModel(graph, id) }
    val sourcesState by sources.state.collectAsStateWithLifecycle()
    TopicScreen(state, { if (it == TopicEvent.AddSource) sources.on(SourcesEvent.Add) else model.on(it) }, nav.go)
    SourcesSheets(graph, sources, sourcesState, nav.go)
    // What the sheet did shows on the topic's own line, with its Undo.
    LaunchedEffect(sourcesState.undo) { sourcesState.undo?.let { model.on(TopicEvent.Planned(UndoState(it.line, it.logId))) } }
    val planning = state.planning ?: return
    val plan = viewModel<PlanModel>(key = "topic-plan:$id:${state.plans}") {
        when (planning) {
            is Planning.Change -> PlanModel(graph, "", planned = planning.topic)
            is Planning.Opportunities -> PlanModel(graph, planning.sentence, ask = {
                if (planning.ownWords) Action.PlanTopic(it, TopicKind.OPPORTUNITY) else Action.PlanTopic(it, TopicKind.OPPORTUNITY, forKind = Kind.TOPIC, forId = id)
            })
            is Planning.Ready -> PlanModel(graph, planning.sentence)
        }
    }
    val planState by plan.state.collectAsStateWithLifecycle()
    LaunchedEffect(planState.closed) {
        if (planState.closed) model.on(TopicEvent.Planned(planState.undo?.let { UndoState(it.line, it.logId) }))
    }
    if (!planState.closed) PlanSheet(planState, plan::on)
}

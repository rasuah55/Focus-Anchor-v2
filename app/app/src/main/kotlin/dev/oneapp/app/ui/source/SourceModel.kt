package dev.oneapp.app.ui.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.RoomRawQuery
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.following.noAnswer
import dev.oneapp.core.feeds.SourceSuggest
import dev.oneapp.core.research.First
import dev.oneapp.core.research.Trust
import dev.oneapp.data.query.FromSource
import dev.oneapp.app.ui.Nav
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** One card the source brought: what it says and how old it is. */
data class BroughtCard(val id: String, val title: String, val age: String)

/** A source's page. Its address and confirm link are left out on purpose: a newsletter's can be secret. */
data class SourceState(
    val loading: Boolean = true, val gone: Boolean = false, val title: String = "",
    val age: String? = null,                                // null = never checked by itself
    val trust: String = "", val why: String? = null,
    val rule: SourceRule = SourceRule.NONE, val canStop: Boolean = false,
    val cards: Int = 0, val confirmed: Int = 0, val latest: List<BroughtCard> = emptyList(),
    val undo: UndoState? = null,
    val quiet: String? = null,                              // "No answer since 3 December."
    /** Null where a source can't be under a topic: a site has no feed. */
    val topics: List<Named>? = null, val addable: List<Named> = emptyList(), val notFor: Boolean = false,
    /** A newsletter's issues, the newest first. */
    val issues: List<BroughtCard> = emptyList(),
    val allOpen: Boolean = false, val all: List<BroughtCard> = emptyList(), val more: Boolean = false,
)

/** A topic as one line. */
data class Named(val id: String, val title: String)

sealed interface SourceEvent {
    data class Judge(val rule: SourceRule) : SourceEvent
    data object Stop : SourceEvent
    data object Undo : SourceEvent
    data class AddTo(val topicId: String) : SourceEvent
    data object NotForTopic : SourceEvent
    /** **All from here**: opens it or folds it. */
    data object AllFromHere : SourceEvent
    data object More : SourceEvent
}

private const val PAGE = 50

/** What one source is, what it brought, and what I decide about it (R4.2). */
/** site = opened from a card, which may name a site no source holds yet. topicId = reached from that topic. */
class SourceModel(
    private val graph: AppGraph, private var id: String, private val site: String? = null, private val topicId: String? = null,
    run: suspend (Action) -> Outcome = { graph.runner.run(it) },
) : ViewModel() {
    /** How many of **All from here** show; 0 = folded. */
    private val shown = MutableStateFlow(0)
    private val undoing = Undoing(viewModelScope, run)
    private val _state = MutableStateFlow(SourceState())
    val state: StateFlow<SourceState> = _state

    init {
        viewModelScope.launch {
            keepSite()
            merge(graph.db.invalidationTracker.createFlow("source", "finding", "finding_source", "link", "topic", "page"), shown).conflate().collect {
                _state.value = build().copy(undo = undoing.line.value)
            }
        }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: SourceEvent) {
        when (event) {
            is SourceEvent.Judge -> send(Action.JudgeSource(id, event.rule))
            SourceEvent.Stop -> send(Action.StopSource(id))
            SourceEvent.Undo -> undoing.line.value?.logId?.let { send(Action.UndoEntry(it)) }
            is SourceEvent.AddTo -> send(Action.SourceInTopic(id, event.topicId, on = true))
            SourceEvent.NotForTopic -> topicId?.let { send(Action.SourceInTopic(id, it, on = false)) }
            SourceEvent.AllFromHere -> shown.value = if (shown.value == 0) PAGE else 0
            SourceEvent.More -> shown.value += PAGE
        }
    }

    private fun send(action: Action) {
        viewModelScope.launch { undoing.run(action) }
    }

    /** A site I only know from a search gets its row the first time I open it, so that I can trust or block it. */
    private suspend fun keepSite() {
        val site = site ?: return
        val old = graph.store.get(Tables.source, id)
        if (old != null && old.deletedAt == null) return
        // One I have for this site already is its page; a house of many has no one source.
        val same = if (SourceSuggest.manyAuthors(site)) null else graph.db.daoOf(Tables.source).many(RoomRawQuery(
            "SELECT * FROM source WHERE deletedAt IS NULL AND kind != 'NEWSLETTER' ORDER BY picked DESC, createdAt, id",
        )).firstOrNull { Trust.bare(it.home ?: it.address) == site }
        if (same != null) {
            id = same.id
            return
        }
        val trust = Trust.of(site, null, First.known)
        graph.store.quiet {
            // By the address too: it is kept once.
            val held = many(Tables.source, "SELECT * FROM source WHERE address = ?", site).firstOrNull() ?: any(Tables.source, id)
            if (held != null) {
                id = held.id
                if (held.deletedAt != null) unbin(Tables.source, held)
                return@quiet
            }
            put(Tables.source, Source(id = id, kind = SourceKind.SITE, title = site, address = site, trust = trust.level, trustWhy = trust.why,
                stateRun = trust.stateRun, paidBy = trust.paidBy, createdAt = now))
        }
    }

    private suspend fun build(): SourceState {
        val s = graph.store.get(Tables.source, id)?.takeIf { it.deletedAt == null } ?: return SourceState(loading = false, gone = true)
        val now = graph.clock.now()
        val zone = graph.clock.zone()
        val queries = graph.db.findingQueries()
        val bySite = s.address.takeIf { s.kind == SourceKind.SITE }
        val tally = queries.tallyOf(id, bySite).first()
        fun card(it: FromSource) = BroughtCard(it.id, it.title, ageWords(it.publishedAt ?: it.foundAt, now, zone))
        val limit = shown.value
        val all = if (limit > 0) queries.allFrom(id, bySite, limit + 1).first() else emptyList()
        val under = s.kind != SourceKind.SITE
        val topics = if (!under) emptyList() else graph.db.daoOf(Tables.topic).many(RoomRawQuery(
            "SELECT * FROM topic WHERE deletedAt IS NULL AND kind != 'AREA' AND id IN " +
                "(SELECT fromId FROM link WHERE toId = ? AND role = 'LOOKS_IN' AND state = 'ACTIVE' AND deletedAt IS NULL) ORDER BY title, id",
        ) { it.bindText(1, id) })
        val addable = if (!under || s.state == dev.oneapp.core.model.SourceState.STOPPED) emptyList() else graph.db.daoOf(Tables.topic).many(RoomRawQuery(
            "SELECT * FROM topic WHERE deletedAt IS NULL AND kind != 'AREA' AND state IN ('ACTIVE', 'PAUSED') ORDER BY title, id",
        )).filter { t -> topics.none { it.id == t.id } }
        // An issue is kept as a page under its newsletter's name, also one that brought nothing.
        val issues = if (s.kind != SourceKind.NEWSLETTER) emptyList() else graph.db.daoOf(Tables.page).many(RoomRawQuery(
            "SELECT * FROM page WHERE deletedAt IS NULL AND url LIKE 'mail:%' AND site = ? ORDER BY publishedAt DESC, fetchedAt DESC, id",
        ) { it.bindText(1, s.title) }).map { BroughtCard(it.id, it.title.orEmpty(), ageWords(it.publishedAt ?: it.fetchedAt ?: now, now, zone)) }
        val trust = trustWord(s)
        val why = if (s.myRule == SourceRule.TRUST) "You trust it" else s.trustWhy
        return SourceState(
            loading = false, title = s.title,
            age = s.lastCheckedAt?.takeIf { s.state != dev.oneapp.core.model.SourceState.BROKEN && s.kind != SourceKind.NEWSLETTER }?.let { "Checked " + ageWords(it, now, zone) },
            quiet = if (s.state == dev.oneapp.core.model.SourceState.BROKEN) noAnswer(s.lastOkAt ?: s.createdAt, graph.clock) else null,
            topics = if (under) topics.map { Named(it.id, it.title) } else null, addable = addable.map { Named(it.id, it.title) },
            notFor = topics.any { it.id == topicId }, issues = issues,
            allOpen = limit > 0, all = all.take(limit).map(::card), more = all.size > limit,
            // A reason that only repeats the word above it says nothing.
            trust = trust, why = why.takeIf { it.isNotBlank() && it != trust },
            // A newsletter is stopped under Newsletters, where the unsubscribing is.
            rule = s.myRule, canStop = s.picked && s.kind != SourceKind.NEWSLETTER && s.state != dev.oneapp.core.model.SourceState.STOPPED,
            cards = tally.cards, confirmed = tally.confirmed,
            latest = queries.latestFrom(id, bySite).first().map(::card),
        )
    }

    /** My rule beats what was learned; a forum is never marked down. */
    private fun trustWord(s: Source): String = when {
        s.myRule == SourceRule.BLOCK -> "Blocked"
        s.kind == SourceKind.FORUM -> "Discussion"
        s.myRule == SourceRule.TRUST || s.trust >= 4 -> "Trusted"
        s.trust == 3 -> "Fairly trusted"
        s.trust == 2 -> "Less trusted"
        else -> "Not judged yet"
    }
}

/** A source's page as the shell places it. A source that was deleted goes back. */
@Composable fun SourcePage(graph: AppGraph, nav: Nav, route: Route.SourceOf) {
    val model = viewModel<SourceModel>(key = "source:${route.id}:${route.topicId}") { SourceModel(graph, route.id, route.site, route.topicId) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) nav.back() }
    SourceScreen(state, model::on, nav.go)
}

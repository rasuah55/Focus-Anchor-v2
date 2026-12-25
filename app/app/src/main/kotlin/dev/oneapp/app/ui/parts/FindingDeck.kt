package dev.oneapp.app.ui.parts

import dev.oneapp.core.projects.KnownHit
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.opps.OppCard
import dev.oneapp.app.ui.opps.OppEvent
import dev.oneapp.app.ui.opps.oppAction
import dev.oneapp.app.ui.opps.oppCard
import dev.oneapp.app.ui.tasks.DayPickerDialog
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.Known
import dev.oneapp.core.research.Dig
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.room.RoomRawQuery

/** What is open and being asked on the cards of one screen. */
data class DeckMarks(val open: Set<String> = emptySet(), val asks: Map<String, String> = emptyMap(), val found: Map<String, List<KnownHit>> = emptyMap(),
    val reading: Set<String> = emptySet())

private const val FOUND_MOST = 5

/** The cards of a screen with findings (the digest, the lists, one card): builds them and does what each tap asks for. */
class FindingDeck(private val graph: AppGraph, private val scope: CoroutineScope, private val undoing: Undoing) {
    val marks = MutableStateFlow(DeckMarks())

    suspend fun view(f: Finding): CardView {
        val view = findingCard(graph, f, graph.connected())
        val now = marks.value
        val running = graph.researchStarter.running().first().contains(f.id)
        val (asleep, awake) = (if (f.id in now.open) projects(f.id) else emptyList()).partition { it.asleep }
        return view.copy(opp = if (f.kind == FindingKind.OPPORTUNITY) oppCard(graph, f.id) else null,
            projects = awake.map { it.id to it.title }, asleep = asleep.map { it.id to it.title }, card = view.card.copy(
            digAsk = now.asks[f.id], found = now.found[f.id].orEmpty().map { it.title }, foundAt = now.found[f.id].orEmpty().map { it.kind to it.id },
            linked = if (f.id in now.open) linked(f.id) else emptyList(), reading = f.id in now.reading,
            digRunning = if (running) "Digging into ${subject(f)}. This takes a few minutes; you can leave." else null,
        ))
    }

    /** What it can be linked to: my projects that it doesn't belong to yet, awake ones first, newest worked on. Linking wakes none. */
    private suspend fun projects(id: String): List<ProjectChoice> = projectChoices(graph.db.project().many(RoomRawQuery(
        "SELECT * FROM project WHERE deletedAt IS NULL AND id NOT IN " +
            "(SELECT toId FROM link WHERE fromId = ? AND state = 'ACTIVE' AND deletedAt IS NULL)") { it.bindText(1, id) }))

    private suspend fun linked(id: String): List<Pair<String, String>> = graph.db.project().many(RoomRawQuery(
        "SELECT * FROM project WHERE deletedAt IS NULL AND id IN " +
            "(SELECT toId FROM link WHERE fromId = ? AND role = 'HELPS' AND state = 'ACTIVE' AND deletedAt IS NULL) ORDER BY title") { it.bindText(1, id) })
        .map { it.id to it.title }

    fun on(id: String, event: FindingEvent) {
        if (event == FindingEvent.Tap) {
            val opening = id !in marks.value.open
            marks.update { it.copy(open = if (opening) it.open + id else it.open - id) }
            if (opening) scope.launch { if (graph.store.get(Tables.finding, id) != null) undoing.run(Action.OpenFinding(id)) }
            return
        }
        scope.launch {
            val f = graph.store.get(Tables.finding, id) ?: return@launch
            when (event) {
                FindingEvent.LinkIt -> suggestion(id)?.let { undoing.run(Action.LinkFinding(id, listOf(it))) }
                is FindingEvent.NotFor -> undoing.run(Action.UnlinkFinding(id, event.projectId))
                FindingEvent.NotThisOne -> suggestion(id)?.let { undoing.run(Action.UnlinkFinding(id, it)) }
                is FindingEvent.Opp -> oppAction(event.event)?.let { action ->
                    undoing.run(action) { graph.runner.run(it, why = (event.event as? OppEvent.Set)?.why) }
                }
                else -> tap(event, f)
            }
        }
    }

    /** **Remind me**, once the day is chosen. */
    fun remind(id: String, day: LocalDate) {
        scope.launch { graph.store.get(Tables.finding, id)?.let { undoing.run(remindAction(it, day)) } }
    }

    private suspend fun tap(event: FindingEvent, f: Finding) {
        val dig = event == FindingEvent.DigDeeper || event == FindingEvent.DigNow
        if (dig && !graph.connected()) return
        when (val tap = cardTap(event, f, digInr(graph), graph.settings.get(Settings.askAboveInr))) {
            is CardTap.Run -> {
                if (dig) look(f, ask = null)
                val done = undoing.run(tap.action)
                if (tap.action is Action.FollowSource && done != null) graph.readNew()
            }
            is CardTap.AskDig -> look(f, tap.line)
            CardTap.DropDigQuestion -> marks.update { it.copy(asks = it.asks - f.id, found = it.found - f.id) }
            is CardTap.Read -> if (graph.connected()) read(tap.findingId)
            CardTap.ChooseDay, null -> Unit     // the card asks the day itself
        }
    }

    private suspend fun read(id: String) {
        marks.update { it.copy(reading = it.reading + id) }
        try {
            graph.longReader.read(id, asked = true)
        } finally {
            marks.update { it.copy(reading = it.reading - id) }
        }
    }

    /** Before a dig: what is already there shows under "Already found", with the question when it costs. */
    private suspend fun look(f: Finding, ask: String?) {
        val findings = graph.db.finding().many(RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL AND id != ?") { it.bindText(1, f.id) })
        val pages = graph.db.page().many(RoomRawQuery("SELECT * FROM page WHERE deletedAt IS NULL"))
        val found = Known.known(f.title, findings, pages, graph.clock.now()).filter { it.title.isNotBlank() }.take(FOUND_MOST)
        marks.update { it.copy(asks = if (ask == null) it.asks - f.id else it.asks + (f.id to ask), found = it.found + (f.id to found)) }
    }

    private suspend fun suggestion(id: String): String? = graph.db.waitingQueries().links().first()
        .filter { it.fromKind == Kind.FINDING && it.fromId == id }.maxByOrNull { it.score ?: 0.0 }?.toId

    private suspend fun subject(f: Finding): String {
        val topic = f.topicId?.let { graph.store.get(Tables.topic, it) }
        return topic?.plan?.must?.firstOrNull() ?: topic?.title ?: f.title
    }
}

/** What a dig would cost now, roughly, in rupees. */
internal suspend fun digInr(graph: AppGraph): Double {
    val s = graph.settings
    val free = s.get(Settings.searchServices).sumOf { graph.searchMeter.freeLeftToday(it) }
    return Dig.roughInr(free, s.get(Settings.digRounds), s.get(Settings.inrPerUsd), s.get(Settings.feePercent), s.get(Settings.taxPercent))
}

/** A [CardView] drawn. What only moves the screen (a page, the original, the whole issue, the day of a reminder) is done here; the rest goes to the deck. */
@Composable fun DeckCard(view: CardView, open: Boolean, on: (FindingEvent) -> Unit, onRemind: (LocalDate) -> Unit, go: (Route) -> Unit, modifier: Modifier = Modifier, closesOnBack: Boolean = true) {
    val uris = LocalUriHandler.current
    view.opp?.let { opp ->
        OppCard(opp, open, { on(FindingEvent.Tap) }, { e ->
            if (e is OppEvent.OpenPage) runCatching { uris.openUri(e.url) } else on(FindingEvent.Opp(e))
        }, modifier, onDontShow = { on(FindingEvent.DontShowAgain) })
        return
    }
    var reminding by remember { mutableStateOf(false) }     // the days of Check back
    var ringing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var original by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    BackHandler(enabled = open && closesOnBack) { on(FindingEvent.Tap) }     // back closes an open card first
    FindingCard(view.card, open, { event ->
        when (event) {
            FindingEvent.OpenPage -> view.card.url?.let { runCatching { uris.openUri(it) } }
            is FindingEvent.OpenSource -> view.urls[event.position]?.let { runCatching { uris.openUri(it) } }
            is FindingEvent.OpenFound -> view.card.foundAt.getOrNull(event.position)?.let { go(Route.OneThing(it.first, it.second)) }
            FindingEvent.WholeIssue -> view.issuePage?.let { go(Route.OneThing(Kind.PAGE, it)) }
            FindingEvent.ShowOriginal -> original = true
            FindingEvent.RemindMe -> ringing = true
            FindingEvent.CheckBack -> reminding = true
            is FindingEvent.SourcePage -> view.pages[event.position]?.let { (id, site) -> go(Route.SourceOf(id, site)) }
            FindingEvent.LinkToProject -> linking = true
            else -> on(event)
        }
    }, modifier)
    if (open) Reminded(Kind.FINDING, view.card.id)
    if (ringing) RemindAsk(Kind.FINDING, view.card.id, view.card.title) { ringing = false }
    if (reminding) Sheet({ reminding = false }) {
        remindDays(view.today).forEach { (words, day) -> PlainButton(words, { reminding = false; if (day == null) picking = true else onRemind(day) }) }
    }
    if (linking) LinkSheet(view.projects, { linking = false }, view.asleep) { on(FindingEvent.LinkTo(it)) }
    if (picking) DayPickerDialog(onPick = onRemind, onDismiss = { picking = false })
    view.original?.takeIf { original }?.let { (title, words) ->
        Sheet({ original = false }) {
            Text(title, style = Look.type.title, color = Look.colors.ink)
            if (words.isNotBlank()) Text(words, style = Look.type.reading, color = Look.colors.ink)
        }
    }
}

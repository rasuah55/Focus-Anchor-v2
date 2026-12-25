package dev.oneapp.app.ui.digest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.CardTag
import dev.oneapp.app.ui.parts.CardView
import dev.oneapp.app.ui.parts.FindingDeck
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.parts.storedValue
import dev.oneapp.app.ui.routeTo
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Shorten
import dev.oneapp.core.digest.dayLine
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.action.Outcome
import dev.oneapp.data.yourDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One line or card of a section. */
sealed interface DigestRow {
    val id: String

    /** onTop = why it is back or outside my usual reading. */
    data class Finding(override val id: String, val view: CardView, val open: Boolean, val onTop: String? = null) : DigestRow
    /** task = an open task, so it can be pulled aside (K2.3). A line of my day, an idea for a post, or a finding that is gone. to = where a tap leads. under = the muted line below. */
    data class Plain(override val id: String, val text: String, val to: Route? = null, val muted: Boolean = false, val task: Boolean = false, val under: String? = null) : DigestRow
    /** "Six more on gold": a tap unfolds it in place, one line per finding, and "All on gold" (all) at its end. */
    data class Group(override val id: String, val text: String, val open: Boolean, val members: List<Plain> = emptyList(), val all: Plain? = null) : DigestRow
    /** "3 more" or "4 more ideas": a tap shows the rest of its section. */
    data class More(override val id: String, val text: String) : DigestRow
}

/** count = null: the section doesn't fold. rows are there only while it is open. */
data class SectionView(val key: String, val name: String, val count: Int?, val open: Boolean, val rows: List<DigestRow>, val seeAll: Route? = null)

data class ChangeRow(val key: String, val name: String, val startsOpen: Boolean)
data class ChangeState(
    val rows: List<ChangeRow> = emptyList(), val readyAt: String = Settings.digestReadyAt.default, val top: Int = Settings.digestTop.default,
    val settings: List<SettingItem> = emptyList(),
)

data class DigestState(
    val loading: Boolean = true,
    val title: String = "",                 // "Tuesday, 5 January"
    val standing: String = "",
    val notice: String? = null,
    val sections: List<SectionView> = emptyList(),
    val end: String = "",                   // "" = no digest of that day
    val change: ChangeState = ChangeState(),
    val undo: UndoState? = null,
)

sealed interface DigestEvent {
    data object Shown : DigestEvent
    data object Left : DigestEvent
    data class Change(val action: Action.ChangeSetting) : DigestEvent
    /** The cards that are on screen now. */
    data class Saw(val ids: Set<String>) : DigestEvent
    data class Fold(val key: String) : DigestEvent
    /** A group line, "3 more" or "4 more ideas". */
    data class Unfold(val id: String) : DigestEvent
    data class Card(val id: String, val event: FindingEvent) : DigestEvent
    data class Remind(val id: String, val day: LocalDate) : DigestEvent
    data class Done(val taskId: String) : DigestEvent
    data class Tomorrow(val taskId: String) : DigestEvent
    data class Move(val key: String, val up: Boolean) : DigestEvent
    data class StartsOpen(val key: String, val on: Boolean) : DigestEvent
    data class ReadyAt(val time: String) : DigestEvent
    data class Top(val count: Int) : DigestEvent
    data object AppOrder : DigestEvent
    data object Undo : DigestEvent
}

private val NOT_SECTIONS = setOf("top", "today", "end")

/** How many lines of "Your day" show before "3 more" (D5.2). */
internal const val DAY_LINES = 5

/** D3.3: the sections I ordered swap places among themselves; the others stay where the app put them. */
internal fun inMyOrder(parts: List<DigestPart>, order: List<String>): List<DigestPart> {
    val byKey = parts.associateBy { it.key }
    val listed = order.filter { it in byKey && it !in NOT_SECTIONS }.distinct()
    val slots = parts.indices.filter { parts[it].key in listed }
    val out = parts.toMutableList()
    slots.zip(listed).forEach { (slot, key) -> out[slot] = byKey.getValue(key) }
    return out
}

/** A part's name without the count the night put behind it. */
private fun DigestPart.nameOnly() = title.substringBeforeLast(" · ")

/** One day's digest, drawn from its saved parts; today's follows my order and what I unfold. */
class DigestModel(private val graph: AppGraph, private val day: String, run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val deck = FindingDeck(graph, viewModelScope, undoing)
    private val folds = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val opened = MutableStateFlow<Set<String>>(emptySet())      // group lines and "more" lines that are unfolded
    private val seen = mutableSetOf<String>()
    private var unfolded = emptySet<String>()      // topics whose section is open
    private var shownAt: Long? = null
    private val _state = MutableStateFlow(DigestState())
    val state: StateFlow<DigestState> = _state

    init {
        val changes: List<Flow<Any>> = listOf(
            graph.db.invalidationTracker.createFlow("digest", "finding", "finding_source", "link", "note", "opportunity", "source", "task", "topic", "project", "timer", "post_idea", "post_place"),
            graph.settings.flow(Settings.postsOpen),
            graph.settings.flow(Settings.sectionOrder), graph.settings.flow(Settings.sectionsOpen),
            graph.settings.flow(Settings.digestReadyAt), graph.settings.flow(Settings.digestTop),
            graph.settings.flow(Settings.catchUpAfterDays), graph.settings.flow(Settings.outsideShare),
            graph.researchStarter.running(), deck.marks, folds, opened,
        )
        viewModelScope.launch { merge(*changes.toTypedArray()).conflate().collect { _state.value = build().copy(undo = undoing.line.value) } }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: DigestEvent) {
        when (event) {
            DigestEvent.Shown -> { shownAt = graph.clock.now(); viewModelScope.launch { graph.digestOpens.opened(day) } }
            DigestEvent.Left -> left()
            is DigestEvent.Change -> run(event.action)
            is DigestEvent.Saw -> seen += event.ids
            is DigestEvent.Fold -> {
                val open = _state.value.sections.firstOrNull { it.key == event.key }?.open ?: return
                folds.value = folds.value + (event.key to !open)
            }
            is DigestEvent.Unfold -> opened.value = if (event.id in opened.value) opened.value - event.id else opened.value + event.id
            is DigestEvent.Card -> deck.on(event.id, event.event)
            is DigestEvent.Remind -> deck.remind(event.id, event.day)
            is DigestEvent.Done -> run(Action.SetTaskState(event.taskId, TaskState.DONE))
            is DigestEvent.Tomorrow -> run(Action.EditTask(event.taskId, doOn = graph.clock.today().plusDays(1).toString()))
            is DigestEvent.Move -> move(event.key, event.up)
            is DigestEvent.StartsOpen -> startsOpen(event.key, event.on)
            is DigestEvent.ReadyAt -> change(Settings.digestReadyAt.key, storedValue(Settings.digestReadyAt, event.time))
            is DigestEvent.Top -> change(Settings.digestTop.key, storedValue(Settings.digestTop, event.count))
            DigestEvent.AppOrder -> change(Settings.sectionOrder.key, storedValue(Settings.sectionOrder, emptyList<String>()))
            DigestEvent.Undo -> undoing.line.value?.logId?.let { id -> viewModelScope.launch { undoing.run(Action.UndoEntry(id)) } }
        }
    }

    private fun run(action: Action) {
        viewModelScope.launch { undoing.run(action) }
    }

    private fun left() {
        val since = shownAt ?: return
        shownAt = null
        val seconds = ((graph.clock.now() - since) / 1000).toInt()
        val saw = seen.toSet()
        val open = unfolded
        seen.clear()
        viewModelScope.launch { graph.digestOpens.left(day, seconds, saw, open) }
    }

    private fun change(key: String, value: String) {
        viewModelScope.launch { undoing.run(Action.ChangeSetting(key, value)) }
    }

    private fun move(key: String, up: Boolean) {
        val keys = _state.value.change.rows.map { it.key }.toMutableList()
        val from = keys.indexOf(key)
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in keys.indices) return
        keys[from] = keys[to].also { keys[to] = keys[from] }
        viewModelScope.launch {
            // Sections that aren't on today's digest keep their place in the list.
            val others = graph.settings.get(Settings.sectionOrder).filter { it !in keys }
            undoing.run(Action.ChangeSetting(Settings.sectionOrder.key, storedValue(Settings.sectionOrder, keys + others)))
        }
    }

    private fun startsOpen(key: String, on: Boolean) {
        viewModelScope.launch {
            val before = graph.settings.get(Settings.sectionsOpen)
            folds.value = folds.value - key
            undoing.run(Action.ChangeSetting(Settings.sectionsOpen.key, storedValue(Settings.sectionsOpen, if (on) (before + key).distinct() else before - key)))
        }
    }

    private suspend fun build(): DigestState {
        val queries = graph.db.findingQueries()
        val digest = queries.digestOn(day).first()
        val date = LocalDate.parse(day)
        val title = date.format(DateTimeFormatter.ofPattern(if (date.year == graph.clock.today().year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy", Locale.ENGLISH))
        if (digest == null) return DigestState(loading = false, title = title)
        val latest = queries.latestDigest().first()?.day == day
        val order = graph.settings.get(Settings.sectionOrder)
        val openByMe = graph.settings.get(Settings.sectionsOpen)
        val kept = if (date == graph.clock.today()) live(digest.parts) else digest.parts
        val parts = if (latest) inMyOrder(kept, order) else kept
        val folding = parts.filter { it.key !in NOT_SECTIONS }
        fun isOpen(p: DigestPart) = p.key in NOT_SECTIONS || folds.value[p.key] ?: if (latest) p.key in openByMe else !p.folded
        val sections = parts.filter { it.key != "end" }.mapNotNull { section(it, isOpen(it), latest, date) }
        unfolded = folding.filter(::isOpen).flatMap { p -> p.entries.flatMap { listOf(it.id) + it.groupIds } }
            .mapNotNull { graph.store.get(Tables.finding, it)?.topicId }.toSet()
        val change = ChangeState(
            folding.map { ChangeRow(it.key, it.nameOnly(), it.key in openByMe) },
            graph.settings.get(Settings.digestReadyAt), graph.settings.get(Settings.digestTop),
            listOf(SettingItem(Settings.catchUpAfterDays, graph.settings.get(Settings.catchUpAfterDays)), SettingItem(Settings.outsideShare, graph.settings.get(Settings.outsideShare))),
        )
        return DigestState(
            loading = false, title = title, standing = digest.standing, notice = digest.notice, sections = sections,
            end = parts.firstOrNull { it.key == "end" }?.title.orEmpty(), change = change,
        )
    }

    /** Today's digest shows my day as it is now, not as the night wrote it (D5.2). */
    private suspend fun live(parts: List<DigestPart>): List<DigestPart> {
        val rest = parts.filter { it.key != "today" }
        val items = graph.store.yourDay()
        if (items.isEmpty()) return rest
        val mine = DigestPart("today", "Your day", items.map { DigestEntry(it.kind, it.id, Form.ONE_LINE, dayLine(it)) }, folded = false)
        val at = rest.indexOfFirst { it.key == "top" } + 1
        return rest.take(at) + mine + rest.drop(at)
    }

    private suspend fun section(p: DigestPart, open: Boolean, latest: Boolean, date: LocalDate): SectionView? {
        // What I dismissed leaves today's digest; older ones keep what they showed.
        val entries = p.entries.filter { e ->
            !latest || when (e.kind) {
                Kind.FINDING -> e.groupIds.isNotEmpty() || graph.store.get(Tables.finding, e.id)?.state != FindingState.DISMISSED
                // An idea I kept, used or turned down leaves today's section.
                Kind.POST_IDEA -> graph.store.get(Tables.postIdea, e.id)?.state == PostIdeaState.NEW
                else -> true
            }
        }
        if (entries.isEmpty()) return null
        val count = if (p.key in NOT_SECTIONS) null else entries.sumOf { 1 + it.groupIds.size }
        val seeAll = when (p.key) {
            in NOT_SECTIONS -> null
            "opportunities" -> Route.Opportunities
            "posts" -> null                             // every idea is listed; they aren't findings
            "picked", "other" -> Route.Findings("", p.key)
            else -> Route.Findings(p.key)
        }
        return SectionView(p.key, p.nameOnly(), count, open, if (open) rows(p.key, entries, latest, date) else emptyList(), seeAll)
    }

    /** "Your day" shows five lines and the ideas for posts the best `posts.open`; the rest is one line that unfolds them. */
    private suspend fun rows(key: String, entries: List<DigestEntry>, latest: Boolean, date: LocalDate): List<DigestRow> {
        val limit = when (key) {
            "today" -> DAY_LINES
            "posts" -> graph.settings.get(Settings.postsOpen)
            else -> entries.size
        }
        val more = "$key-more"
        if (entries.size <= limit || more in opened.value) return entries.map { row(it, latest, date) }
        val rest = entries.size - limit
        val words = if (key == "posts") "$rest more ${if (rest == 1) "idea" else "ideas"}" else "$rest more"
        return entries.take(limit).map { row(it, latest, date) } + DigestRow.More(more, words)
    }

    private suspend fun group(e: DigestEntry, latest: Boolean, date: LocalDate): DigestRow {
        if (e.id !in opened.value) return DigestRow.Group(e.id, e.line, open = false)
        var topicId: String? = null
        val members = (listOf(e.id) + e.groupIds).mapNotNull { id ->
            val f = graph.store.get(Tables.finding, id)
            if (f == null) return@mapNotNull DigestRow.Plain(id, "The full version isn't there any more.", muted = true)
            topicId = topicId ?: f.topicId
            if (latest && f.state == FindingState.DISMISSED) null
            else DigestRow.Plain(id, Shorten.line(f, Form.ONE_LINE, date), routeTo(Kind.FINDING, id))
        }
        val topic = topicId?.let { graph.store.get(Tables.topic, it) }
        val all = topic?.let { DigestRow.Plain("all-${e.id}", "All on ${it.plan.must.firstOrNull() ?: it.title}", Route.Findings(it.id)) }
        return DigestRow.Group(e.id, e.line, open = true, members = members, all = all)
    }

    private suspend fun idea(e: DigestEntry): DigestRow {
        val idea = graph.store.get(Tables.postIdea, e.id)
        // The best place is the first one still there.
        var place: PostPlace? = null
        for (fit in idea?.fits.orEmpty()) { place = graph.store.get(Tables.postPlace, fit.placeId); if (place != null) break }
        val soon = when (idea?.urgency) { Urgency.NOW -> "Now"; Urgency.SOON -> "Soon"; Urgency.ANY_TIME -> "Any time"; null -> null }
        val under = listOfNotNull(place?.name, place?.format, soon).joinToString(" · ")
        return DigestRow.Plain(e.id, e.line, routeTo(e.kind, e.id), under = under.ifEmpty { null })
    }

    private suspend fun row(e: DigestEntry, latest: Boolean, date: LocalDate): DigestRow {
        if (e.groupIds.isNotEmpty() && e.kind == Kind.FINDING) return group(e, latest, date)
        if (e.kind == Kind.POST_IDEA) return idea(e)
        if (e.kind != Kind.FINDING) {
            val task = e.kind == Kind.TASK && graph.store.get(Tables.task, e.id)?.state.let { it == TaskState.OPEN || it == TaskState.STARTED }
            return DigestRow.Plain(e.id, e.line, routeTo(e.kind, e.id), task = task)
        }
        val finding = graph.store.get(Tables.finding, e.id) ?: return DigestRow.Plain(e.id, "${e.line}\nThe full version isn't there any more.")
        val view = deck.view(finding)
        val open = e.id in deck.marks.value.open
        val back = e.why?.startsWith("Back because") == true
        val tags = view.card.tags + listOfNotNull(CardTag("Back again").takeIf { back })
        // Closed, it shows the line the night wrote; open, the full card as it is now.
        val card = when {
            open -> view.card.copy(tags = tags)
            e.form == Form.ONE_LINE -> view.card.copy(title = e.line, what = "", tags = tags)
            else -> view.card.copy(what = e.line, tags = tags)
        }
        return DigestRow.Finding(e.id, view.copy(card = card), open, e.why)
    }
}

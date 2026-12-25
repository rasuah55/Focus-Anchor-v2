package dev.oneapp.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.oneapp.app.AppGraph
import dev.oneapp.core.AppClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Carry
import dev.oneapp.core.digest.DayLabel
import dev.oneapp.core.digest.dayLine
import dev.oneapp.core.model.PostIdeaState
import dev.oneapp.data.yourDay
import dev.oneapp.app.notify.Words
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.UndoState
import dev.oneapp.app.ui.parts.Answers
import dev.oneapp.app.ui.parts.Undoing
import dev.oneapp.app.ui.parts.answersFor
import dev.oneapp.core.asks.Waiting
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Status
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerKind
import dev.oneapp.core.model.TimerState
import dev.oneapp.core.research.LookWords
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.status.NoticeFacts
import dev.oneapp.core.status.notice
import dev.oneapp.app.ui.tasks.pickNextNow
import dev.oneapp.app.ui.digest.CatchUpState
import dev.oneapp.app.ui.digest.catchUpState
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.app.ui.digest.inMyOrder
import dev.oneapp.app.ui.parts.CardView
import dev.oneapp.app.ui.parts.FindingDeck
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import dev.oneapp.core.dayOf
import dev.oneapp.core.today
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/** Still working on it: a work timer that has run this long is asked about, once. */
private const val STILL_AFTER_MS = 4 * 3_600_000L

/** The blocks of Today that can be reordered and hidden, in the order they are offered on the sheet. */
val TODAY_BLOCKS = listOf("next", "digest", "resume", "habits")

/** Kept in today.blocks when habits and study are hidden. An order saved before they were a block has neither, and gets them at the end. */
const val HABITS_HIDDEN = "-habits"

/** The blocks to show, from what today.blocks keeps. */
fun shownBlocks(stored: List<String>): List<String> =
    stored.filter { it in TODAY_BLOCKS } + if ("habits" in stored || HABITS_HIDDEN in stored) emptyList() else listOf("habits")

/** The one line under the first line, with the part of Log and status its tap opens. */
data class NoticeView(val text: String, val part: String)

/** A running countdown or work timer: what I'm doing, and the words under it. */
data class TimerView(val id: String, val label: String, val muted: String, val paused: Boolean)

/**
 * A question that waits for a yes, with its own buttons. taskId = the task a slipping question is about. Several of a kind are one question:
 * ids = all that one tap answers; items = the ones a list opens, each with its own buttons; links = the suggested links, listed by project.
 */
data class QuestionView(
    val id: String, val title: String, val why: String, val answers: Answers, val taskId: String? = null,
    val ids: List<String> = listOf(id), val items: List<QuestionView> = emptyList(), val links: Boolean = false, val yesToAll: Boolean = false,
)

/** "3 study questions": a tap opens the subject of the first. */
data class StudyLine(val title: String, val subjectId: String)

/** One card or one line of an entry in the digest: kind+id point at the thing. */
data class EntryView(val kind: Kind, val id: String, val line: String, val why: String?, val form: Form = Form.FULL)

/** A section of the digest, shown as one line with its count. */
data class PartView(val title: String, val count: Int)

/** The newest digest as Today shows it. stale = yesterday's, still shown. quiet = nothing new in any part. */
data class DigestView(
    val day: String, val stale: Boolean, val quiet: Boolean, val top: List<EntryView>, val parts: List<PartView>, val id: String = day,
    val mine: List<EntryView> = emptyList(),        // "Your day" as it is now
)

/** Pick up again: the project I worked on last, when it isn't the one in Next. */
data class ResumeView(val id: String, val title: String, val leftOff: String?, val nextStep: String?)

/** "Look now" on the first day, once a topic is active. label = "Needs a connection" when offline. */
data class LookNowView(val label: String, val online: Boolean)

/** Everything Today shows, ready to draw. Words are made here, not in the composable. */
data class TodayState(
    val loading: Boolean = true,
    val title: String = "",                     // the first line, from the standing line or the first-day sentence
    val firstDay: Boolean = false,
    val catchUp: Boolean = false,               // after days away: the catch-up replaces blocks 1 to 4
    val notice: NoticeView? = null,
    val timers: List<TimerView> = emptyList(),  // running and paused, the last started first
    val question: QuestionView? = null,
    val blocks: List<String> = TODAY_BLOCKS,    // shown blocks, in order (today.blocks)
    val digest: DigestView? = null,
    val resume: ResumeView? = null,
    val lookNow: LookNowView? = null,
    val look: String? = null,                   // what **Look now** is doing, or found
    val addSomething: Boolean = false,          // first day, nothing followed yet
    val rung: List<RungView> = emptyList(),     // reminders that rang, waiting for Done
    val stillWorking: StillView? = null,        // a work timer over four hours, asked once
    val checkBacks: List<CheckBackView> = emptyList(), // check-backs that are due
    val undo: UndoState? = null,
    val catchUpView: CatchUpState? = null,      // the catch-up's own parts, after days away
    val study: StudyLine? = null,               // study questions to answer today
    val cards: Map<String, CardView> = emptyMap(),      // the digest's top findings as their full cards, by id
    val open: Set<String> = emptySet(),                 // which of those cards are open
    val hasTasks: Boolean = false,                      // a task waits: "All tasks" shows, whatever else is hidden
    val settings: List<SettingItem> = emptyList(),      // on "Blocks on Today": how many digest items show here
)

sealed interface TodayEvent {
    data class Pause(val timerId: String) : TodayEvent
    data class Resume(val timerId: String) : TodayEvent
    data class Stop(val timerId: String) : TodayEvent
    data class Answer(val askId: String, val yes: Boolean) : TodayEvent
    /** One answer for several questions worded as one. */
    data class AnswerAll(val askIds: List<String>, val yes: Boolean) : TodayEvent
    /** The digest or catch-up counts as opened: it showed for 5 seconds, or something of it was tapped. */
    data class Opened(val digestId: String) : TodayEvent
    data object LookNow : TodayEvent
    data class SetBlocks(val blocks: List<String>) : TodayEvent
    /** Done on a rung reminder or a due check-back: the timer ends. */
    data class Finish(val timerId: String) : TodayEvent
    /** "Still on it": the question is answered, the timer keeps running, and it is not asked again. */
    data class Asked(val timerId: String) : TodayEvent
    data object Undo : TodayEvent
    /** A tap on a finding's card, and the day chosen for its reminder. */
    data class Card(val id: String, val event: FindingEvent) : TodayEvent
    data class Remind(val id: String, val day: LocalDate) : TodayEvent
    /** "Stop" on the still-working question: asked, and the timer stops. */
    data class StillStop(val timerId: String) : TodayEvent
    data class Change(val action: Action.ChangeSetting) : TodayEvent
}

/**
 * The example for Today: the state is worked out from what is stored, and on(event) runs one action. The first line and the notice are
 * recomputed whenever the database or a status changes, and every half minute, so a countdown's minutes stay right.
 * run is what an action is sent to; the app sends it through the one door, the runner.
 */
class TodayModel(private val graph: AppGraph, run: suspend (Action) -> Outcome = { graph.runner.run(it) }) : ViewModel() {
    private val undoing = Undoing(viewModelScope, run)
    private val deck = FindingDeck(graph, viewModelScope, undoing)
    private val _state = MutableStateFlow(TodayState())
    val state: StateFlow<TodayState> = _state

    init {
        val db = graph.db
        val changes: List<Flow<Unit>> = listOf(
            db.appQueries().newestDigest().map { },
            db.taskQueries().open().map { },
            db.taskQueries().projects().map { },
            db.waitingQueries().asks().map { },
            db.waitingQueries().links().map { },
            db.projectQueries().suggestions(null).map { },
            db.growthQueries().subjects().map { },
            db.growthQueries().answers(0).map { },
            db.appQueries().statuses().map { },
            graph.settings.flow(Settings.todayBlocks).map { },
            graph.settings.flow(Settings.sectionOrder).map { },
            graph.settings.flow(Settings.todayTop).map { },
            graph.settings.flow(Settings.monthLimitInr).map { },
            graph.settings.flow(Settings.backupFolder).map { },
            graph.settings.flow(Settings.desktopOn).map { },
            db.appQueries().activeTopics().map { },
            db.taskQueries().timers().map { },
            db.invalidationTracker.createFlow("finding", "finding_source", "link", "note", "opportunity", "post_idea").map { },
            deck.marks.map { },
            graph.researchStarter.running().map { },
        )
        viewModelScope.launch {
            merge(*changes.toTypedArray(), halfMinute()).conflate().collect { _state.value = build().copy(undo = undoing.line.value) }
        }
        viewModelScope.launch { undoing.line.collect { _state.value = _state.value.copy(undo = it) } }
    }

    fun on(event: TodayEvent) {
        if (event == TodayEvent.LookNow && !graph.connected()) return
        val action: Action? = when (event) {
            is TodayEvent.Pause -> Action.PauseTimer(event.timerId)
            is TodayEvent.Resume -> Action.ResumeTimer(event.timerId)
            is TodayEvent.Stop -> Action.StopTimer(event.timerId)
            is TodayEvent.Answer -> Action.AnswerAsk(listOf(event.askId), event.yes)
            TodayEvent.LookNow -> Action.CheckNow()
            is TodayEvent.SetBlocks -> Action.ChangeSetting(Settings.todayBlocks.key, Json.encodeToString(event.blocks))
            is TodayEvent.Finish -> Action.StopTimer(event.timerId)
            is TodayEvent.StillStop -> Action.StopTimer(event.timerId)
            is TodayEvent.Asked -> null
            is TodayEvent.AnswerAll -> Action.AnswerAsk(event.askIds, event.yes)
            is TodayEvent.Opened -> null
            TodayEvent.Undo -> undoing.line.value?.logId?.let { Action.UndoEntry(it) }
            is TodayEvent.Card -> { deck.on(event.id, event.event); null }
            is TodayEvent.Remind -> { deck.remind(event.id, event.day); null }
            is TodayEvent.Change -> event.action
        }
        viewModelScope.launch {
            if (event is TodayEvent.Opened) graph.digestOpens.opened(event.digestId)
            val asked = when (event) { is TodayEvent.Asked -> event.timerId; is TodayEvent.StillStop -> event.timerId; else -> null }
            if (asked != null) graph.status.ok("asked:$asked")
            if (action != null) undoing.run(action)
        }
    }

    /** A timer whose thing is binned, gone or done says nothing; it stays, so Undo brings it back (T2.1). */
    private suspend fun gone(t: Timer): Boolean {
        val id = t.targetId ?: return false
        val row = when (t.targetKind) {
            Kind.TASK -> graph.store.get(Tables.task, id)?.takeIf { it.state != TaskState.DONE && it.state != TaskState.DROPPED }
            Kind.PROJECT -> graph.store.get(Tables.project, id)
            Kind.NOTE -> graph.store.get(Tables.note, id)
            Kind.TOPIC -> graph.store.get(Tables.topic, id)
            else -> return false
        }
        return row == null || row.deletedAt != null
    }

    private fun halfMinute(): Flow<Unit> = flow { while (true) { emit(Unit); delay(30_000) } }

    private suspend fun build(): TodayState {
        val clock: AppClock = graph.clock
        val zone = clock.zone()
        val now = clock.now()
        val today = clock.today()
        val todayText = today.toString()
        val appQ = graph.db.appQueries()
        val digest = appQ.newestDigest().first()
        val projects = graph.db.taskQueries().projects().first()
        val asks = graph.db.waitingQueries().asks().first()
        val statuses = graph.status.all().first().associateBy { it.id }
        val blocks = shownBlocks(graph.settings.get(Settings.todayBlocks))
        val topCount = graph.settings.get(Settings.todayTop)
        val catchUpItems = graph.settings.get(Settings.catchUpItems)
        val firstDay = digest == null
        val catchUp = digest?.kind == DigestKind.CATCH_UP
        val activeTopics = appQ.activeTopics().first()

        val line = notice(noticeFacts(zone, now, statuses), now)
        line?.said?.let { said -> if (said != statuses["money:said"]?.detail) graph.status.ok("money:said", said) }

        val counts = appQ.standingCounts(todayText).first()
        val deadlineDays = appQ.deadlineDays(todayText).first().map { ChronoUnit.DAYS.between(today, LocalDate.parse(it)).toInt() }
        // The top things of today's digest that neither of the first two sentences speaks of, as its own screen counts them.
        val fresh = digest?.takeIf { !catchUp && it.day == todayText }
        val worth = fresh?.parts.orEmpty().filter { it.key == "top" }.flatMap { it.entries }.filter { it.kind == Kind.FINDING }.count { e ->
            val f = graph.store.get(Tables.finding, e.id)
            f != null && f.state != FindingState.DISMISSED && !Carry.dueSoon(f.deadline, today)
        }
        val quiet = fresh != null && fresh.parts.all { it.key == "today" || it.entries.isEmpty() }
        val standing = Carry.standing(counts.urgent, deadlineDays, counts.links, counts.otherAsks, today, worth, quiet)
        val title = when {
            catchUp -> "Welcome back. Here's what mattered."
            firstDay -> "Your first digest will be here tomorrow morning."
            else -> standing
        }

        val allTimers = graph.db.taskQueries().timers().first()
        val running = runningTimers(graph, allTimers, projects, now)
        val question = question(asks, projects)
        val study = graph.db.growthQueries().today(now, zone).first().let { q -> q.firstOrNull()?.let { StudyLine(Words.studyTitle(q.size), it.subjectId) } }
        // The project that Next is on: the running timer's, else the pick's.
        val nextProject = running.firstOrNull()?.let { r -> allTimers.firstOrNull { it.id == r.id }?.projectId } ?: pickNextNow(graph)?.projectId
        val resume = appQ.resumeProject(nextProject.orEmpty()).first()?.let { ResumeView(it.id, it.title, it.leftOff, it.nextStep) }
        val order = graph.settings.get(Settings.sectionOrder)
        var digestView = digest?.let { digestView(it.copy(parts = inMyOrder(unanswered(it, today), order)), today, if (it.kind == DigestKind.CATCH_UP) catchUpItems else topCount) }
        if (!catchUp) {
            val mine = graph.store.yourDay()
                // What's next stands in its own block, right above.
                .filter { it.label != DayLabel.NEXT || "next" !in blocks }
                .map { EntryView(it.kind, it.id, dayLine(it), null) }
            digestView = digestView?.copy(mine = mine)
        }
        val findings = digestView?.top.orEmpty().filter { !catchUp && it.kind == Kind.FINDING }
            .mapNotNull { e -> graph.store.get(Tables.finding, e.id)?.takeIf { it.deletedAt == null } }
        // What I dismissed leaves today's digest, here as on its own screen.
        val dismissed = findings.filter { it.state == FindingState.DISMISSED }.map { it.id }.toSet()
        digestView = digestView?.let { d -> d.copy(top = d.top.filterNot { it.id in dismissed }) }
        val cards = findings.filterNot { it.id in dismissed }.associate { it.id to deck.view(it) }
        val shownTimers = allTimers.filterNot { gone(it) }
        val rung = shownTimers.filter { it.state == TimerState.RANG && (it.kind == TimerKind.REMINDER || it.kind == TimerKind.COUNTDOWN) }
            .map {
                val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(it.fireAt ?: now), zone)
                RungView(it.id, "${Words.missed(at, today).removeSuffix(".")}: ${it.label}")
            }
        val stillWorking = allTimers.firstOrNull { t ->
            t.kind == TimerKind.WORK && t.state == TimerState.RUNNING && countedMs(t, now) >= STILL_AFTER_MS && statuses["asked:${t.id}"] == null
        }?.let { t -> StillView(t.id, "Still working on ${projects.firstOrNull { it.id == t.projectId }?.title ?: t.label}?") }
        // A check back is for a day: it shows from the morning of that day, whatever hour it keeps.
        val checkBacks = shownTimers.filter { t ->
            t.kind == TimerKind.CHECK_BACK && (t.state == TimerState.RANG || (t.state == TimerState.WAITING && t.fireAt?.let { !clock.dayOf(it).isAfter(today) } == true))
        }.map { CheckBackView(it.id, "Check back: ${it.label}", it.targetKind, it.targetId) }
        val said = statuses[LookWords.ID]?.let { LookWords.shown(it.detail, it.at, now) }?.takeIf { it.first == "" }?.second
        val look = said?.takeIf { it != LookWords.RUNNING || graph.connected() }
        val lookNow = if (firstDay && activeTopics > 0 && look != LookWords.RUNNING) LookNowView(if (graph.connected()) "Look now" else "Needs a connection", graph.connected()) else null

        return TodayState(
            loading = false,
            title = title,
            firstDay = firstDay,
            catchUp = catchUp,
            notice = line?.let { NoticeView(it.text, it.part) },
            timers = running,
            question = question,
            blocks = blocks,
            digest = digestView,
            cards = cards,
            open = deck.marks.value.open,
            resume = resume,
            lookNow = lookNow,
            look = look,
            addSomething = firstDay && activeTopics == 0,
            rung = rung,
            stillWorking = stillWorking,
            checkBacks = checkBacks,
            catchUpView = digest?.takeIf { catchUp }?.let { catchUpState(graph, it) },
            study = study,
            hasTasks = graph.db.taskQueries().open().first().isNotEmpty(),
            settings = listOf(SettingItem(Settings.todayTop, topCount)),
        )
    }

    /** The one question, the first group that waits. Suggested links are only those that can still be said yes to. */
    private suspend fun question(asks: List<Ask>, projects: List<Project>): QuestionView? {
        val suggested = graph.db.projectQueries().suggestions(null).first().map { it.linkId }.toSet()
        val links = graph.db.waitingQueries().links().first().filter { it.id in suggested }
        val group = Waiting.group(asks, links, 1).shown.firstOrNull() ?: return null
        if (group.project != null) return QuestionView("links", waitingTitle(links.size, "link"), "", Answers("Yes", "No"), links = true)
        val of = group.ids.mapNotNull { id -> asks.firstOrNull { it.id == id } }
        val items = of.map { QuestionView(it.id, it.title, it.why, answersFor(it), it.aboutId.takeIf { _ -> it.aboutKind == Kind.TASK }) }
        val first = items.firstOrNull() ?: return null
        if (items.size == 1) return first
        if (group.kind == AskKind.SLEEP_PROJECT) {
            val names = of.mapNotNull { a -> projects.firstOrNull { it.id == a.aboutId }?.title }.joinToString(", ")
            return first.copy(title = "${items.size} projects have been quiet. Put them to sleep?", why = names, ids = group.ids)
        }
        val word = if (group.kind == AskKind.LINK) "link" else "question"
        // Never "Yes to all" for what may be a delete.
        return first.copy(title = waitingTitle(items.size, word), why = "", ids = group.ids, items = items, yesToAll = group.kind != AskKind.AI_CHECK)
    }

    /** The facts notice() reads, from what is stored now. A status that is failing counts from its last good time, or from when it first failed. */
    private suspend fun noticeFacts(zone: ZoneId, now: Long, statuses: Map<String, Status>): NoticeFacts {
        val net = statuses["net"]
        val ai = statuses["ai"]
        val backup = statuses["backup"]
        val desktop = statuses["desktop"]
        return NoticeFacts(
            zone = zone,
            money = graph.moneyBook.now().level,
            lastMoneySaid = statuses["money:said"]?.detail,
            offlineSince = net?.takeIf { !it.ok }?.let { it.lastOkAt ?: it.at },
            aiOn = graph.settings.get(Settings.aiOn),
            aiFailingSince = ai?.takeIf { !it.ok }?.let { it.lastOkAt ?: it.at },
            // Looked at and left as it is: the line waits 30 days and lets the next one through.
            brokenSources = if (statuses["sources:left"].let { it != null && graph.clock.now() - it.at < 30 * 86_400_000L }) 0 else graph.db.appQueries().brokenSources(),
            lastSearchOkAt = graph.db.appQueries().lastSearchOkAt(),
            backupFolder = graph.settings.get(Settings.backupFolder).isNotBlank(),
            lastBackupAt = backup?.lastOkAt,
            desktopOn = graph.settings.get(Settings.desktopOn),
            lastDesktopAt = desktop?.lastOkAt ?: statuses["desktop:first"]?.lastOkAt,
            desktopLateDays = graph.settings.get(Settings.desktopLateDays),
        )
    }

    /** An idea for a post that I kept, used or turned down leaves today's section. */
    private suspend fun unanswered(d: Digest, today: LocalDate): List<DigestPart> = d.parts.map { p ->
        if (p.key != "posts" || d.day != today.toString()) p
        else p.copy(entries = p.entries.filter { graph.store.get(Tables.postIdea, it.id)?.state == PostIdeaState.NEW })
    }

    /** The digest as Today shows it: the top cards, then one line per other section. The top part is the first `count` entries. */
    private fun digestView(d: Digest, today: LocalDate, count: Int): DigestView {
        val top: List<DigestPart> = d.parts.filter { it.key == "top" }
        val entries = top.flatMap { it.entries }.take(count).map { EntryView(it.kind, it.id, it.line, it.why, it.form) }
        val lines = d.parts.filter { it.key != "top" && it.key != "today" && it.entries.isNotEmpty() }
            .map { PartView(it.title, it.entries.sumOf { e -> 1 + e.groupIds.size }) }
        return DigestView(
            id = d.id,
            day = d.day,
            stale = d.kind == DigestKind.DAILY && d.day != today.toString(),
            quiet = d.parts.all { it.key == "today" || it.entries.isEmpty() },
            top = entries,
            parts = lines,
        )
    }
}

/** "Two links are waiting for a yes": words to nine. */
private fun waitingTitle(n: Int, noun: String): String {
    val words = listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine")
    return "${words.getOrNull(n - 1) ?: n.toString()} ${if (n == 1) "$noun is" else "${noun}s are"} waiting for a yes"
}

/** What a work timer has counted: what it kept at each pause, plus the time since it was last started. */
private fun countedMs(t: Timer, now: Long): Long = (t.leftMs ?: 0L) + if (t.state == TimerState.RUNNING) now - (t.startedAt ?: now) else 0L

/** The running and paused countdowns and work timers, the last started first. */
internal suspend fun runningTimers(graph: AppGraph, all: List<Timer>, projects: List<Project>, now: Long): List<TimerView> =
    all.filter { (it.kind == TimerKind.COUNTDOWN || it.kind == TimerKind.WORK) && (it.state == TimerState.RUNNING || it.state == TimerState.PAUSED) }
        .sortedByDescending { it.startedAt ?: it.createdAt }
        .map { timerViewOf(graph, it, projects, now) }

/**
 * A running timer as Today and Tasks show it. The title is the task's words, else the project's next step, else the project's name, else the
 * timer's own label. WORK counts up (leftMs holds what was counted, plus the time since it started while running); a countdown counts down.
 */
private suspend fun timerViewOf(graph: AppGraph, t: Timer, projects: List<Project>, now: Long): TimerView {
    val task = t.targetId?.takeIf { t.targetKind == Kind.TASK }?.let { graph.db.taskQueries().task(it).first() }
    val project = projects.firstOrNull { it.id == t.projectId }
    val title = task?.text ?: project?.nextStep?.takeIf { it.isNotBlank() } ?: project?.title ?: t.label
    val words = when (t.kind) {
        TimerKind.WORK -> {
            val minutes = countedMs(t, now) / 60_000L
            "$minutes ${if (minutes == 1L) "minute" else "minutes"} so far"
        }
        TimerKind.COUNTDOWN -> {
            val left = if (t.state == TimerState.RUNNING) (t.fireAt ?: now) - now else t.leftMs ?: 0L
            val minutes = ceil(left.coerceAtLeast(0) / 60_000.0).toLong()
            "$minutes ${if (minutes == 1L) "minute" else "minutes"} left"
        }
        else -> null
    }
    val muted = listOfNotNull(project?.title?.takeIf { it != title }, words).joinToString(" · ")
    return TimerView(t.id, title, muted, paused = t.state == TimerState.PAUSED)
}

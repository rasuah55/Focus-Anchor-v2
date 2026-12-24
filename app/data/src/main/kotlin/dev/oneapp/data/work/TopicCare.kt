package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.digest.away
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.research.First
import dev.oneapp.core.research.PauseFacts
import dev.oneapp.core.research.PlanByRules
import dev.oneapp.core.research.ProjectWatch
import dev.oneapp.core.research.Suggest
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.actionOrNull
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.link
import dev.oneapp.data.query.Sensitivity
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val PLANNED_DAYS = 14L
private const val PAUSE_EVERY_DAYS = 7L
private const val SUGGEST_EVERY_DAYS = 14L
private const val SUGGEST_FROM_DAYS = 30L
private const val REFRESH_DAYS = 7L
private const val ALONE_OFF = "off"
private const val ALONE_ASK = "ask"
private val USE = setOf(SignalKind.OPENED, SignalKind.LINKED, SignalKind.SAVED, SignalKind.MADE_TASK, SignalKind.ADDED_LINE)

/**
 * The night's step "topics" (I5.1, I6.1, I6.2): old plans go to the bin, pauses end, topics end or are paused, decision days are looked at,
 * one new topic is suggested now and then and project watches are refreshed. Every part can run twice, and nothing I undid is done again.
 */
class TopicCare(
    private val store: Store,
    private val settings: SettingsBook,
    private val sensitivity: Sensitivity,
    private val act: suspend (Action, By, String) -> Unit,
) {
    private val clock get() = store.clock

    /** [day] = the day the night works for, YYYY-MM-DD. */
    suspend fun run(day: String) {
        val today = LocalDate.parse(day)
        binOldPlans(today)
        resume(day)
        end(today)
        pause(today)
        decisionDays()
        suggest(today)
        refreshWatches()
    }

    private suspend fun binOldPlans(today: LocalDate) {
        for (t in topics()) {
            if (t.state != TopicState.PLANNED || t.preset?.startsWith("import:") == true) continue
            if (days(clock.dayOf(t.stateSince), today) >= PLANNED_DAYS) act(Action.Delete(Kind.TOPIC, t.id), By.APP, "Not started in two weeks")
        }
    }

    /** A pause with a date ends on it. A pause for want of news ends as soon as something is found. */
    private suspend fun resume(day: String) {
        for (t in topics()) {
            if (t.state != TopicState.PAUSED) continue
            val dated = t.resumeOn?.let { it <= day } == true
            val news = t.stateBy == By.APP && t.stateWhy == TopicRules.NO_NEWS && findings(t.id).any { it.deletedAt == null && it.foundAt > t.stateSince }
            if (dated || news) act(Action.ResumeTopic(t.id), By.APP, if (dated) "The pause ran until today" else "Something new turned up")
        }
    }

    /**
     * Ends a topic whose time is over and asks once whether to keep it. The question is put in the same write: when it was asked before
     * (also when I undid the ending), the topic is left as it is.
     */
    private suspend fun end(today: LocalDate) {
        for (t in topics()) {
            if (!TopicRules.ends(t, today, clock)) continue
            val why = if (t.plan.untilDate != null) "Its end date has passed" else "Nothing new for three weeks"
            store.write(By.APP, Action.StopTopic(t.id), why) {
                val cur = get(Tables.topic, t.id)?.takeIf { it.state == t.state } ?: return@write
                val asked = ask(AskKind.KEEP_TOPIC, "${cur.title}: it's over. Keep following it?", why, Action.ResumeTopic(cur.id),
                    about = Kind.TOPIC to cur.id, round = cur.plan.untilDate ?: cur.plan.untilEvent.orEmpty())
                if (!asked) return@write
                did = "${cur.title} is over"; about = Kind.TOPIC to cur.id
                put(Tables.topic, cur.copy(state = TopicState.ENDED, stateBy = By.APP, stateWhy = null, stateSince = now, resumeOn = null, nextCheckAt = null, updatedAt = now))
            }
        }
    }

    /** At most one pause a week, by the app or asked; never while I'm away. */
    private suspend fun pause(today: LocalDate) {
        val mode = settings.get(Settings.alonePause)
        if (mode == ALONE_OFF) return
        val digests = all(Tables.digest)
        val opened = digests.mapNotNull { it.openedAt }
        val firstDay = digests.filter { it.kind == DigestKind.DAILY }.minOfOrNull { LocalDate.parse(it.day) }
        val marks = (opened.map { clock.dayOf(it) } + listOfNotNull(firstDay)).distinct().sorted()
        val after = settings.get(Settings.catchUpAfterDays)
        if (marks.isNotEmpty() && away(marks.last(), today, after)) return
        val pauses = all(Tables.log).filter { it.actionOrNull() is Action.PauseTopic && it.by == By.APP }
        val askedLately = all(Tables.ask).any { "\"pause_topic\"" in it.action && lately(it.createdAt, today, PAUSE_EVERY_DAYS) }
        if (askedLately || pauses.any { lately(it.at, today, PAUSE_EVERY_DAYS) }) return

        val gone = awayDays(marks, today, after)
        val due = topics().filter { it.state == TopicState.ACTIVE && it.kind == TopicKind.INTEREST }.mapNotNull { t ->
            // An undone pause starts the count again.
            val undone = pauses.filter { it.aboutId == t.id }.mapNotNull { it.undoneAt }.maxOrNull() ?: 0
            val (facts, since) = facts(t, undone, opened, gone, today)
            TopicRules.pause(t, facts, clock.now())?.let { Due(t, facts, since, it) }
        }.sortedByDescending { it.facts.quietDays }

        for (d in due) {
            val reason = if (d.words == TopicRules.NO_NEWS) "${d.facts.emptyLooks} looks and ${d.facts.quietDays} days without a finding"
            else "Nothing of it opened in ${d.facts.idleDays} days"
            val action = Action.PauseTopic(d.topic.id, reason = d.words)
            if (mode != ALONE_ASK) {
                act(action, By.APP, reason)
                return
            }
            var asked = false
            store.quiet {
                val said = d.words.removePrefix("Paused: ").replaceFirstChar { it.uppercase() } + "."
                asked = ask(AskKind.KEEP_TOPIC, "Pause ${d.topic.title}?", said, action, about = Kind.TOPIC to d.topic.id, round = d.since.toString())
            }
            if (asked) return
        }
    }

    private class Due(val topic: Topic, val facts: PauseFacts, val since: LocalDate, val words: String)

    /** What the pause rules look at, days away taken out; the day returned is where the count without a finding starts. */
    private suspend fun facts(t: Topic, undone: Long, opened: List<Long>, gone: Set<LocalDate>, today: LocalDate): Pair<PauseFacts, LocalDate> {
        val found = findings(t.id)
        val quietFrom = maxOf(t.stateSince, undone, found.maxOfOrNull { it.foundAt } ?: 0)
        val signals = store.db.daoOf(Tables.signal).many(RoomRawQuery("SELECT * FROM signal WHERE topicId = ? AND deletedAt IS NULL") { it.bindText(1, t.id) })
        val used = signals.filter { it.kind in USE }.map { it.at } + found.mapNotNull { it.openedAt }
        val idleFrom = maxOf(t.stateSince, undone, used.maxOrNull() ?: 0)
        // A look whose searches all failed leaves lastCheckedAt where it was, so it doesn't count as a look that found nothing.
        val looks = runs(t.id).count {
            (it.state == RunState.OK || it.state == RunState.PARTIAL) && it.startedAt > quietFrom && it.startedAt <= (t.lastCheckedAt ?: 0) &&
                clock.dayOf(it.startedAt) !in gone
        }
        fun atHome(from: Long): Int {
            val first = clock.dayOf(from)
            return (days(first, today) - gone.count { it > first && it <= today }).toInt()
        }
        val facts = PauseFacts(
            emptyLooks = looks, quietDays = atHome(quietFrom), idleDays = atHome(idleFrom),
            digestsOpened = opened.count { it > idleFrom }, shown = found.count { (it.lastShownAt ?: 0) > idleFrom },
        )
        return facts to clock.dayOf(quietFrom)
    }

    /** The days between two openings, or since the last one, that were long enough to count as away. */
    private fun awayDays(marks: List<LocalDate>, today: LocalDate, after: Int): Set<LocalDate> {
        val gone = HashSet<LocalDate>()
        marks.zipWithNext().filter { (a, b) -> away(a, b, after) }.forEach { (a, b) ->
            generateSequence(a.plusDays(1)) { it.plusDays(1) }.takeWhile { it < b }.forEach { gone += it }
        }
        return gone
    }

    /** A topic with a known decision day is also looked at the evening before and the morning after. */
    private suspend fun decisionDays() {
        for (t in topics()) {
            val next = t.nextCheckAt ?: continue
            if (t.state != TopicState.ACTIVE) continue
            val due = TopicRules.due(next, t.plan.knownDates, clock)
            if (due != next) store.quiet { get(Tables.topic, t.id)?.let { put(Tables.topic, it.copy(nextCheckAt = due)) } }
        }
    }

    /** One new topic in two weeks at most, from what I wrote and read lately; nothing sensitive is counted. */
    private suspend fun suggest(today: LocalDate) {
        val asks = all(Tables.ask).filter { it.kind == AskKind.START_TOPIC }
        if (asks.any { lately(it.createdAt, today, SUGGEST_EVERY_DAYS) }) return
        val since = clock.now() - SUGGEST_FROM_DAYS * DAY_MS
        val things = mutableListOf<String>()
        for (n in all(Tables.note)) if (n.deletedAt == null && n.createdAt >= since && !sensitivity.of(Kind.NOTE, n.id)) things += n.text
        for (f in all(Tables.finding)) if (f.deletedAt == null && (f.openedAt ?: 0) >= since && !sensitivity.of(Kind.FINDING, f.id)) things += "${f.title}. ${f.what}"
        for (p in all(Tables.project)) if (p.deletedAt == null && p.lastWorkAt >= since && !p.sensitive) things += "${p.title}. ${p.purpose.orEmpty()}"
        // Binned topics count too: what I deleted isn't offered again.
        val topics = all(Tables.topic)
        val found = Suggest.of(things, topics, asks.map { it.title.removePrefix("Follow ").removeSuffix("?") }) ?: return
        val planned = PlanByRules.plan(found.phrase, First.topics, Locale.getDefault().country, today)
        if (topics.any { Words.plain(it.title) == Words.plain(planned.title) }) return
        val id = Ids.from("suggest|${found.phrase}")
        val why = "It comes up in ${found.count} things you read or wrote."
        store.write(By.APP, Action.PlanTopic(found.phrase), why) {
            if (!ask(AskKind.START_TOPIC, "Follow ${found.phrase}?", why, Action.StartTopic(id), about = Kind.TOPIC to id)) return@write
            did = "Suggested following ${found.phrase}"; about = Kind.TOPIC to id
            put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = planned.title, sentence = found.phrase, plan = planned.plan.copy(everyDays = null),
                state = TopicState.PLANNED, stateBy = By.APP, stateSince = now, everyDays = planned.plan.everyDays ?: 2.0, preset = planned.preset,
                createdAt = now, updatedAt = now))
        }
    }

    /** A running watch follows its project once a week, until I change it myself or take such a change back. */
    private suspend fun refreshWatches() {
        if (settings.get(Settings.aloneRhythm) == ALONE_OFF) return
        for (t in topics()) {
            if (t.kind != TopicKind.PROJECT_WATCH || t.state != TopicState.ACTIVE || clock.now() - t.updatedAt < REFRESH_DAYS * DAY_MS) continue
            val project = t.parentId?.let { store.get(Tables.project, it) } ?: continue
            if (project.state != ProjectState.ACTIVE || project.sensitive) continue
            val mine = all(Tables.log).any {
                it.aboutId == t.id && (it.by != By.APP || it.undo == Undo.DONE) && it.actionOrNull().let { a -> a is Action.EditTopic || a is Action.CorrectTopic }
            }
            if (mine) continue
            val fresh = watchPlan(project)
            val plan = t.plan.copy(queries = fresh.queries, may = fresh.may)
            if (fresh.queries.isNotEmpty() && plan != t.plan) act(Action.EditTopic(t.id, plan = plan), By.APP, "From what ${project.title} is about now")
        }
    }

    /** Whether a watch for this project would have anything to search for. */
    suspend fun canWatch(projectId: String): Boolean = store.get(Tables.project, projectId)?.let { watchPlan(it).queries.isNotEmpty() } == true

    /**
     * The watch a project is offered (I1.1): its PLANNED topic, made when there is none. Null for a sensitive project, for one with a watch
     * that runs, is paused or stopped, and while there is nothing to search for.
     */
    suspend fun offerWatch(projectId: String): String? {
        val project = store.get(Tables.project, projectId) ?: return null
        if (sensitivity.of(Kind.PROJECT, projectId)) return null
        val links = all(Tables.link).filter { it.toId == projectId && it.role == LinkRole.FOR && it.fromKind == Kind.TOPIC && it.deletedAt == null }
        val watches = links.mapNotNull { store.get(Tables.topic, it.fromId) }.filter { it.kind == TopicKind.PROJECT_WATCH }
        watches.firstOrNull { it.state == TopicState.PLANNED }?.let { return it.id }
        if (watches.any { it.state != TopicState.ENDED }) return null
        val plan = watchPlan(project)
        if (plan.queries.isEmpty()) return null
        val old = watches.firstOrNull()
        val id = old?.id ?: Ids.new()
        val title = "For ${project.title}"
        store.write(By.APP, Action.PlanTopic(title, TopicKind.PROJECT_WATCH, forKind = Kind.PROJECT, forId = projectId), "Offered for ${project.title}") {
            did = "Planned $title"; about = Kind.TOPIC to id
            val row = old ?: Topic(id = id, kind = TopicKind.PROJECT_WATCH, title = title, sentence = title, stateSince = now, createdAt = now, updatedAt = now)
            put(Tables.topic, row.copy(plan = plan.copy(lookFor = listOf("Things that help ${project.title}."), everyDays = null), parentId = projectId,
                state = TopicState.PLANNED, stateBy = By.APP, stateWhy = null, stateSince = now, everyDays = plan.everyDays ?: REFRESH_DAYS.toDouble(), updatedAt = now))
            link(Kind.TOPIC to id, Kind.PROJECT to projectId, LinkRole.FOR, By.APP)
        }
        return id
    }

    /** From the purpose, the tasks, the problems and what decisions lean on. Nothing sensitive goes into a search. */
    private suspend fun watchPlan(project: Project): TopicPlan {
        val texts = mutableListOf<String>()
        project.purpose?.let { texts += it }
        for (task in all(Tables.task)) if (task.projectId == project.id && task.deletedAt == null && !sensitivity.of(Kind.TASK, task.id)) texts += task.text
        val inside = all(Tables.link).filter { it.toId == project.id && it.role == LinkRole.IN && it.state == LinkState.ACTIVE && it.deletedAt == null }.map { it.fromId }.toSet()
        for (note in all(Tables.note)) {
            if (note.id in inside && note.deletedAt == null && note.updateKind == UpdateKind.PROBLEM && !sensitivity.of(Kind.NOTE, note.id)) texts += note.text
        }
        all(Tables.decision).filter { it.projectId == project.id && it.deletedAt == null }.forEach { texts += it.leansOn }
        val plan = ProjectWatch.plan(project.title, project.names, texts)
        return plan.copy(queries = plan.queries.filter { Outgoing.check(it.text) != null })
    }

    private suspend fun topics(): List<Topic> = all(Tables.topic).filter { it.deletedAt == null }

    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    private suspend fun findings(topicId: String): List<Finding> =
        store.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE topicId = ?") { it.bindText(1, topicId) })

    private suspend fun runs(topicId: String): List<Run> =
        store.db.run().many(RoomRawQuery("SELECT * FROM run WHERE kind = 'ONCE' AND topicId = ?") { it.bindText(1, topicId) })

    private fun days(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

    private fun lately(at: Long, today: LocalDate, days: Long): Boolean = days(clock.dayOf(at), today) < days
}

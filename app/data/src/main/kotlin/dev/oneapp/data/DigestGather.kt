package dev.oneapp.data

import dev.oneapp.core.today
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.digest.CatchUpDue
import dev.oneapp.core.digest.CatchUpInput
import dev.oneapp.core.digest.DayItem
import dev.oneapp.core.digest.DayLabel
import dev.oneapp.core.digest.DigestCandidate
import dev.oneapp.core.digest.DigestInput
import dev.oneapp.core.digest.DigestSettings
import dev.oneapp.core.digest.DigestTopic
import dev.oneapp.core.digest.FindingFacts
import dev.oneapp.core.digest.Published
import dev.oneapp.core.digest.ReturnFacts
import dev.oneapp.core.digest.TopicFacts
import dev.oneapp.core.digest.Touch
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Weigh
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.tasks.NextProject
import dev.oneapp.core.tasks.NextTask
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** How long an opportunity's deadline moves it up (O2.3). */
private const val URGENT_DAYS = 7L
private const val SURGE_DAYS = 14

/** Everything a digest is made from, read inside the transaction that saves it, so nothing changes in between. */
internal class Gathered(
    val today: LocalDate,
    val findings: List<Finding>,                    // not binned, not reported, and not of a closed or declined opportunity
    val topics: Map<String, Topic>,
    val sources: Map<String, List<FindingSource>>,  // by finding, in their order
    val links: List<Link>,                          // HELPS and CHANGES that were not declined
    val projects: Map<String, Project>,
    val decisions: Map<String, Decision>,
    val opportunities: List<Opportunity>,
    val urgent: Set<String>,
    val surge: Map<String, Double>,
    val unopened: Set<String>,                      // the days whose digest I never opened
    val dropped: Set<String>,                       // findings of a topic I stopped or deleted that I neither saved nor linked
    val off: Set<String>,                           // the topics I stopped or deleted
)

internal suspend fun Store.Tx.gather(today: LocalDate, urgent: Set<String>): Gathered {
    val opportunities = rows(Tables.opportunity)
    val gone = opportunities.filter { it.state == OppState.CLOSED || it.state == OppState.NOT_FOR_ME }.map { it.id }.toSet()
    val all = rows(Tables.finding)
    // A topic I stopped or deleted brings nothing new, apart from what I kept of it: saved, linked, or an opportunity I took up.
    val (off, followed) = many(Tables.topic, "SELECT * FROM topic").partition { it.deletedAt != null || it.state == TopicState.STOPPED }
    val offIds = off.map { it.id }.toSet()
    val links = rows(Tables.link).filter { (it.role == LinkRole.HELPS || it.role == LinkRole.CHANGES) && (it.state == LinkState.ACTIVE || it.state == LinkState.SUGGESTED) }
    val kept = links.filter { it.state == LinkState.ACTIVE }.map { it.fromId }.toSet() +
        opportunities.filter { it.state != OppState.NEW && it.id !in gone }.map { it.id }
    val saved = rows(Tables.note).filter { it.origin == NoteOrigin.FINDING }.map { it.id }.toSet()
    val dropped = all.filter { it.topicId in offIds && it.id !in kept && Ids.from("saved|${it.id}") !in saved }.map { it.id }.toSet()
    return Gathered(
        today = today,
        findings = all.filter { it.reportedAt == null && it.id !in gone && it.id !in dropped },
        topics = followed.associateBy { it.id },
        sources = rows(Tables.findingSource).sortedBy { it.position }.groupBy { it.findingId },
        links = links,
        projects = rows(Tables.project).associateBy { it.id },
        decisions = rows(Tables.decision).associateBy { it.id },
        opportunities = opportunities,
        urgent = urgent,
        surge = surge(all, now),
        unopened = rows(Tables.digest).filter { it.openedAt == null }.map { it.day }.toSet(),
        dropped = dropped,
        off = offIds,
    )
}

/** What is kept of a topic I no longer follow is arranged as if it had none, so that no section is named by an id. Never saved like that. */
private fun Gathered.placed(f: Finding): Finding = if (f.topicId in off) f.copy(topicId = null) else f

internal suspend fun <T : KeptRow> Store.Tx.rows(table: Table<T>): List<T> = many(table, "SELECT * FROM ${table.name} WHERE deletedAt IS NULL")

/** Per topic: what was found in the last 24 hours ÷ the daily mean of the 14 days before. Nothing before = as usual. */
private fun surge(findings: List<Finding>, now: Long): Map<String, Double> =
    findings.filter { it.topicId != null && it.foundAt > now - (SURGE_DAYS + 1) * DAY_MS }.groupBy { it.topicId!! }.mapValues { (_, found) ->
        val last = found.count { it.foundAt > now - DAY_MS }
        val before = found.size - last
        if (before == 0) 1.0 else last / (before.toDouble() / SURGE_DAYS)
    }

/** The last day of an opportunity's "moves up", for OpportunityQueries.urgent. */
internal fun urgentUntil(today: LocalDate): String = today.plusDays(URGENT_DAYS).toString()

/** How much each NEW finding matters today, with its links and its topic's surge (05-rules, 6), and as far as AI moved it. Saved only where it changed. */
internal suspend fun Store.Tx.weighAgain(g: Gathered) {
    val links = g.links.groupBy { it.fromId }
    for (f in g.findings.filter { it.state == FindingState.NEW }) {
        val own = links[f.id].orEmpty()
        val importance = (f.aiWeight + Weigh.importance(
            f, g.today,
            changesDecision = own.any { it.role == LinkRole.CHANGES },
            helpsProject = own.any { it.role == LinkRole.HELPS && g.projects[it.toId]?.state == ProjectState.ACTIVE },
            surge = f.topicId?.let { g.surge[it] } ?: 1.0,
        )).coerceIn(0.0, 1.0)
        if (importance != f.importance) put(Tables.finding, f.copy(importance = importance))
    }
}

internal fun Gathered.returnFacts(skipped: List<Finding>, zone: java.time.ZoneId, lookback: Int, soon: Int, most: Int): ReturnFacts {
    val perFinding = skipped.associate { f ->
        val own = links.filter { it.fromId == f.id }.sortedByDescending { it.createdAt }
        val decision = own.firstOrNull { it.role == LinkRole.CHANGES }?.let { l ->
            decisions[l.toId]?.let { d -> projects[d.projectId] }?.let { Touch(it.title, l.createdAt) }
        }
        val project = own.filter { it.role == LinkRole.HELPS }.firstNotNullOfOrNull { l ->
            projects[l.toId]?.takeIf { it.state == ProjectState.ACTIVE }?.let { Touch(it.title, l.createdAt) }
        }
        // Talk about a thing is not another source for it.
        // Nor is a second page of a site that already reported it (positions are in the order they came).
        val published = sources[f.id].orEmpty().filter { it.role != SourceRole.DISCUSSION }.distinctBy { it.site.ifEmpty { it.id } }.mapNotNull { s -> s.publishedAt?.let { Published(s.title, it) } }
        val shownDay = f.lastShownAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() }
        f.id to FindingFacts(decision, project, published, skipped = shownDay !in unopened)
    }
    val perTopic = topics.values.associate { it.id to TopicFacts(it.title, surge[it.id] ?: 1.0) }
    return ReturnFacts(zone, perFinding, perTopic, lookback, soon, most)
}

/**
 * The digest's input. returned = the line of each finding that comes back today. today's = the findings already on today's digest,
 * so that rebuilding it does not make a topic's first findings look old.
 */
internal suspend fun Store.Tx.digestInput(g: Gathered, zone: java.time.ZoneId, settings: DigestSettings, returned: Map<String, String>, todays: Set<String>): DigestInput {
    val taste = rows(Tables.taste).associate { it.id to it.weight }
    val picked = rows(Tables.source).filter { it.picked }.map { it.id }.toSet()
    val shownTopics = g.findings.filter { it.lastShownAt != null && it.id !in todays }.mapNotNull { it.topicId }.toSet()
    val candidates = g.findings.filter { it.state == FindingState.NEW || it.id in g.urgent }.map { g.placed(it) }.map { f ->
        val source = g.sources[f.id]?.firstOrNull { it.role == SourceRole.MAIN }?.sourceId
        val likes = listOf(f.topicId?.let { taste["topic:$it"] } ?: 0.0, source?.let { taste["source:$it"] } ?: 0.0, taste["kind:${f.kind.name}"] ?: 0.0)
        val blend = Weigh.blend(f.relevance, f.importance, Weigh.engagement(likes), Weigh.freshness(f.publishedAt ?: f.foundAt, now))
        DigestCandidate(f, blend, source, source in picked, f.topicId != null && f.topicId !in shownTopics, returned[f.id])
    }
    val asks = rows(Tables.ask).filter { it.state == AskState.WAITING && it.fadesAt > now }
    val linkAsks = asks.count { it.kind == AskKind.LINK }
    // Suggested links wait for a yes too: they are rows of their own, not asks.
    val suggested = g.links.count { it.role == LinkRole.HELPS && it.state == LinkState.SUGGESTED }
    return DigestInput(
        day = g.today, now = now, zone = zone, candidates = candidates,
        topics = g.topics.values.associate { it.id to digestTopic(it, g.topics, taste["topic:${it.id}"] ?: 0.0, zone) },
        urgentOpportunities = g.urgent, dayItems = dayItems(g.today, g.projects, zone), links = linkAsks + suggested, asks = asks.size - linkAsks, settings = settings,
        deadlines = openDeadlines(g),
    )
}

/** The day of every open deadline, each thing once: tasks, findings not dismissed, opportunities still open. */
private suspend fun Store.Tx.openDeadlines(g: Gathered): List<String> {
    val tasks = rows(Tables.task).filter { (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && (it.projectId == null || it.projectId in g.projects) }
    val found = g.findings.filter { it.state == FindingState.NEW || it.state == FindingState.READ }
    val open = g.opportunities.filter { (it.state == OppState.NEW || it.state == OppState.INTERESTED || it.state == OppState.IN_PROGRESS) && it.id !in g.dropped }
    return (tasks.map { it.id to it.dueOn } + found.map { it.id to it.deadline } + open.map { it.id to it.deadline })
        .filter { it.second != null }.distinctBy { it.first }.map { it.second!! }
}

private fun digestTopic(t: Topic, all: Map<String, Topic>, weight: Double, zone: java.time.ZoneId): DigestTopic = DigestTopic(
    id = t.id, title = t.title, areaId = t.parentId?.takeIf { all[it]?.kind == TopicKind.AREA }, mustFirst = t.plan.must.firstOrNull(),
    everyDays = t.plan.everyDays, startedOn = dayIn(t.createdAt, zone),
    knownDates = t.plan.knownDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }, weight = weight,
)

private fun dayIn(at: Long, zone: java.time.ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** "Your day" as it is right now, not as the digest kept it: for the widget on the home screen (K2.2). */
suspend fun Store.yourDay(): List<DayItem> {
    var items = emptyList<DayItem>()
    quiet { items = dayItems(clock.today(), rows(Tables.project).associateBy { it.id }, clock.zone()) }
    return items
}

/** "Your day": the next step, what is due or planned today, today's reminders and check backs, and what is running (D5.2). */
private suspend fun Store.Tx.dayItems(today: LocalDate, projects: Map<String, Project>, zone: java.time.ZoneId): List<DayItem> {
    val tasks = rows(Tables.task).filter { (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && (it.projectId == null || it.projectId in projects) }
    val due = tasks.filter { it.dueOn == today.toString() }
    val planned = tasks.filter { it.doOn == today.toString() && it !in due }
    val named = (due + planned).map { it.id }.toSet()
    val timers = rows(Tables.timer)
    val clockTime = DateTimeFormatter.ofPattern("HH:mm")
    fun setToday(kind: TimerKind) = timers.filter {
        it.kind == kind && (it.state == TimerState.WAITING || it.state == TimerState.RANG) && it.fireAt?.let { at -> dayIn(at, zone) } == today
    }.sortedBy { it.fireAt }
    val next = Next.list(tasks.map { nextTask(it, zone) }, projects.values.map { nextProject(it, zone) }, today, Int.MAX_VALUE)
        .shown.firstOrNull { it.taskId == null || it.taskId !in named }
    return buildList {
        next?.let { item ->
            val text = listOfNotNull(item.text, item.projectId?.let { projects[it]?.title }).joinToString(" · ")
            add(DayItem(if (item.taskId != null) Kind.TASK else Kind.PROJECT, item.taskId ?: item.projectId!!, DayLabel.NEXT, text))
        }
        due.forEach { add(DayItem(Kind.TASK, it.id, DayLabel.DUE_TODAY, it.text)) }
        planned.forEach { add(DayItem(Kind.TASK, it.id, DayLabel.PLANNED_TODAY, it.text)) }
        setToday(TimerKind.REMINDER).forEach {
            add(DayItem(Kind.TIMER, it.id, DayLabel.REMINDER, it.label, at = LocalDateTime.ofInstant(Instant.ofEpochMilli(it.fireAt!!), zone).format(clockTime)))
        }
        setToday(TimerKind.CHECK_BACK).forEach { add(DayItem(Kind.TIMER, it.id, DayLabel.CHECK_BACK, it.label)) }
        timers.filter { it.state == TimerState.RUNNING && (it.kind == TimerKind.COUNTDOWN || it.kind == TimerKind.WORK) }
            .forEach { add(DayItem(Kind.TIMER, it.id, DayLabel.RUNNING, it.label)) }
    }
}

internal fun nextTask(t: Task, zone: java.time.ZoneId): NextTask {
    fun day(iso: String?) = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return NextTask(
        t.id, t.text, t.projectId, t.parentId, t.position, t.state, day(t.doOn), day(t.dueOn), t.minutes, t.energy,
        t.startedAt?.let { dayIn(it, zone) }, dayIn(t.createdAt, zone), t.createdAt,
    )
}

internal fun nextProject(p: Project, zone: java.time.ZoneId): NextProject =
    NextProject(p.id, p.title, p.state, p.nextStep, p.nextStepAt?.let { dayIn(it, zone) }, p.nextStepAt ?: p.createdAt)

/** Since when I have been away: the last digest or catch-up I opened, else the first digest. Null = there is none yet. */
internal suspend fun Store.Tx.awaySince(zone: java.time.ZoneId): Pair<LocalDate, Long>? {
    // Binned ones count too: a catch-up I opened is binned by the next one, and I was still there that day.
    val digests = many(Tables.digest, "SELECT * FROM digest")
    val opened = digests.mapNotNull { it.openedAt }.maxOrNull()
    if (opened != null) return dayIn(opened, zone) to opened
    val first = digests.filter { it.kind == DigestKind.DAILY }.minByOrNull { it.day } ?: return null
    return LocalDate.parse(first.day) to 0L
}

/** What a catch-up is made of: what closes soon, what was found since I left, and what the app did. */
internal suspend fun Store.Tx.catchUpInput(g: Gathered, since: Long, items: Int): CatchUpInput {
    val tasks = rows(Tables.task).filter { (it.state == TaskState.OPEN || it.state == TaskState.STARTED) && it.dueOn != null }
    val tasked = tasks.mapNotNull { it.fromId }.toSet()     // an opportunity with its own task is named once, by the task
    val titles = g.findings.associate { it.id to it.title }
    val due = tasks.map { CatchUpDue(Kind.TASK, it.id, it.text, it.dueOn!!) } +
        g.opportunities.filter { (it.state == OppState.NEW || it.state == OppState.INTERESTED || it.state == OppState.IN_PROGRESS) && it.id !in tasked }
            .mapNotNull { o -> o.deadline?.let { d -> titles[o.id]?.let { CatchUpDue(Kind.FINDING, o.id, it, d) } } }
    val log = many(Tables.log, "SELECT * FROM log WHERE at >= ? AND deletedAt IS NULL", since.toString())
    return CatchUpInput(g.today, now, since, items, due, g.findings.map { g.placed(it) }, g.topics.values.associate { it.id to it.title }, log = log)
}

/** The settings of the digest as the phone has them. */
internal suspend fun SettingsBook.digest(): DigestSettings = DigestSettings(
    get(Settings.digestTop), get(Settings.topicShareMax), get(Settings.outsideShare), get(Settings.sectionOrder), get(Settings.sectionsOpen),
)

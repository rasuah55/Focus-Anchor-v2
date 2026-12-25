package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.sync.OneFile
import dev.oneapp.core.sync.OneInterests
import dev.oneapp.core.sync.OneOpportunity
import dev.oneapp.core.sync.OneProject
import dev.oneapp.core.sync.OneProjects
import dev.oneapp.core.sync.OneSource
import dev.oneapp.core.sync.OneTopic
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.data.Store
import java.time.LocalDate

/**
 * What a file brought. [line] is the log's line, "Brought in 12 projects", and [logId] what Undo takes back; both are null when
 * nothing was new. [already] entries were here before, [bad] says what couldn't be read, [topics] are the new topics, by id.
 */
class Brought(val logId: String?, val line: String?, val already: Int, val bad: List<String>, val topics: List<String>)

/**
 * Brings in one of the two files (B3.4, I5.3). Every row's id comes from the file's own keys, so the same file again adds nothing.
 * A row that is here stays as I have it; one in the bin comes back as it was.
 */
suspend fun bringIn(store: Store, file: OneFile): Brought {
    val from = when (file) {
        is OneProjects -> "projects"
        is OneInterests -> "interests"
        else -> return Brought(null, null, 0, emptyList(), emptyList())
    }
    val into = Bringing(store.clock)
    val size = if (file is OneProjects) file.projects.size else (file as OneInterests).run { topics.size + sources.size + profile.size + opportunities.size }
    // The count in the log's action is what the file holds; the line says what was new.
    val logId = store.write(By.ME, Action.BringIn(from, size)) {
        when (file) {
            is OneProjects -> file.projects.forEach { into.project(this, it) }
            is OneInterests -> into.interests(this, file)
            else -> Unit
        }
        did = into.line()
    }
    val bad = if (file is OneProjects) file.bad else (file as OneInterests).bad
    return Brought(logId, into.line().takeIf { logId != null }, into.already, bad, into.newTopics)
}

/** The fields of a row that are cut as a note is; [whole] keeps each of them entire, for a note in the project. */
private class Cut {
    val whole = mutableListOf<Pair<String, String>>()

    fun fit(what: String, value: String): String {
        if (value.length <= NOTE_LIMIT) return value
        whole += what to value
        return splitForNotes(value).first().substringAfter('\n')
    }

    fun fit(what: String, values: List<String>): List<String> {
        if (values.sumOf { it.length } <= NOTE_LIMIT) return values
        whole += what to values.joinToString("\n")
        var room = NOTE_LIMIT
        return values.takeWhile { room -= it.length; room >= 0 }
    }
}

private class Bringing(private val clock: AppClock) {
    var already = 0
    val newTopics = mutableListOf<String>()
    private var projects = 0
    private var sources = 0
    private var facts = 0
    private var opportunities = 0

    fun line(): String {
        val parts = listOf(projects to "project", newTopics.size to "topic", sources to "source", facts to "profile line", opportunities to "opportunity")
            .filter { it.first > 0 }.map { (n, word) -> if (n == 1) "1 $word" else "$n ${word.replace("opportunity", "opportunitie")}s" }
        return "Brought in " + if (parts.isEmpty()) "what was missing" else inWords(parts)
    }

    /** Adds a row, or takes it out of the bin as it was. False = a live one is here and stays. */
    private suspend fun <T : KeptRow> Store.Tx.add(table: Table<T>, row: T): Boolean {
        val old = any(table, row.id)
        if (old == null) put(table, row) else if (old.deletedAt != null) unbin(table, old) else return false
        return true
    }

    suspend fun project(tx: Store.Tx, p: OneProject) = with(tx) {
        val id = id("project", p.key)
        val twin = many(Tables.project, "SELECT * FROM project WHERE outsideKey = ?", p.key).firstOrNull() ?: any(Tables.project, id)
        val projectId = twin?.id ?: id
        val created = p.createdOn?.let(::start)
        val worked = p.lastWorkedOn?.let(::start) ?: created ?: now
        val cut = Cut()
        val row = Project(id = projectId, title = cut.fit("title", p.title), purpose = p.purpose?.let { cut.fit("purpose", it) },
            names = cut.fit("names", p.names), field = p.field?.let { cut.fit("field", it) }, state = ProjectState.ASLEEP, stateSince = now,
            lastWorkAt = worked, nextStep = p.nextStep?.let { cut.fit("nextStep", it) }, repoUrl = p.repo?.let { cut.fit("repo", it) },
            outsideKey = p.key, createdAt = created ?: now, updatedAt = now)
        if (twin == null) put(Tables.project, row) else if (twin.deletedAt != null) unbin(Tables.project, twin)
        if (twin == null || twin.deletedAt != null) projects++ else already++
        val seen = mutableMapOf<String, Int>()
        for (d in p.decisions) {
            // The same choice on the same day can be two decisions, with other reasons: each is kept.
            val same = "${p.key}|${d.choice}|${d.on}"
            val n = seen.merge(same, 1, Int::plus)!!
            val at = if (n == 1) same else "$same|$n"
            val choice = cut.fit("$at|choice", d.choice)
            val rejected = cut.fit("$at|rejected", d.rejected)
            val reason = d.reason?.let { cut.fit("$at|reason", it) }
            val leansOn = cut.fit("$at|leansOn", d.leansOn)
            add(Tables.decision, Decision(id = id("decision", at), projectId = projectId, choice = choice, rejected = rejected, reason = reason,
                leansOn = leansOn,
                decidedAt = d.on?.let(::start) ?: now))
        }
        cut.whole.forEach { (what, text) -> note(this, id("note", "${p.key}|$what"), text, projectId, worked) }
        p.leftOff?.let { note(this, id("note", p.key), it, projectId, worked) }
    }

    /** A text of a project as a note in it, in as many parts as it takes. */
    private suspend fun note(tx: Store.Tx, noteId: String, text: String, projectId: String, worked: Long) = with(tx) {
        for (part in Note(id = noteId, text = text, origin = NoteOrigin.FILE, filing = Filing.BY_ME, createdAt = worked, updatedAt = worked).inParts()) {
            add(Tables.note, part)
            // Also when the note was here already and its link is in the bin after an undo.
            val link = any(Tables.link, linkId(part.id, projectId, LinkRole.IN))
            if (link == null || link.deletedAt != null) link(Kind.NOTE to part.id, Kind.PROJECT to projectId, LinkRole.IN, By.ME)
        }
    }

    suspend fun interests(tx: Store.Tx, file: OneInterests) {
        val topicIds = mutableMapOf<String, String>()
        file.topics.forEach { t -> topic(tx, t)?.let { topicIds[t.key] = it } }
        file.sources.forEach { source(tx, it, it.topic?.let(topicIds::get)) }
        for (fact in file.profile) {
            val twin = tx.many(Tables.profileFact, "SELECT * FROM profile_fact WHERE key = ? AND deletedAt IS NULL", fact.key).firstOrNull()
            val new = twin == null && tx.add(Tables.profileFact,
                ProfileFact(id = id("profile_fact", fact.key), key = fact.key, label = fact.label, value = fact.value, words = fact.words, updatedAt = tx.now))
            if (new) facts++ else already++
        }
        file.opportunities.forEach { opportunity(tx, it) }
    }

    /** Returns the id the file's sources hang under: the new topic, or the one of the same name that is here. */
    private suspend fun topic(tx: Store.Tx, t: OneTopic): String? = with(tx) {
        val id = id("topic", t.key)
        val title = t.title ?: t.sentence
        val wanted = Words.plain(title)
        val old = any(Tables.topic, id)
        // A live one of this name wins over the binned one, so that a name never comes twice.
        val twin = old?.takeIf { it.deletedAt == null }
            ?: many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND kind != 'AREA'").firstOrNull { Words.plain(it.title) == wanted }
            ?: old
        if (twin != null) {
            if (twin.deletedAt == null) {
                already++
                return@with twin.id
            }
            unbin(Tables.topic, twin)
            twin.parentId?.let { any(Tables.topic, it) }?.takeIf { it.deletedAt != null }?.let { unbin(Tables.topic, it) }
            newTopics += twin.id
            return@with twin.id
        }
        val queries = t.queries.map { PlanQuery(it.text, it.place ?: Place.NEWS, it.language ?: "en") }.take(MAX_QUERIES)
            // A topic with no search would never find anything: its own sentence is the search then.
            .ifEmpty { listOf(PlanQuery(t.sentence.trim().split(SPACES).take(QUERY_WORDS).joinToString(" "))) }
        val plan = TopicPlan(lookFor = t.lookFor, queries = queries, must = t.must, may = t.may, not = t.not,
            languages = queries.map { it.language }.distinct(), everyDays = t.everyDays)
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = t.sentence, plan = plan, parentId = t.area?.let { area(this, it) },
            state = TopicState.PLANNED, stateSince = now, everyDays = t.everyDays ?: EVERY_DAYS, preset = "import:$title", createdAt = now, updatedAt = now))
        newTopics += id
        id
    }

    /** The area of this name, made or taken out of the bin when there is no live one. */
    private suspend fun area(tx: Store.Tx, name: String): String = with(tx) {
        val title = name.trim().replaceFirstChar { it.uppercase() }
        val wanted = Words.plain(title)
        many(Tables.topic, "SELECT * FROM topic WHERE kind = 'AREA' AND deletedAt IS NULL").firstOrNull { Words.plain(it.title) == wanted }?.let { return@with it.id }
        val id = id("topic", "area|$wanted")
        add(Tables.topic, Topic(id = id, kind = TopicKind.AREA, title = title, sentence = title, state = TopicState.ACTIVE, stateSince = now, createdAt = now, updatedAt = now))
        id
    }

    /** One source for one address, however it is written. */
    private suspend fun source(tx: Store.Tx, s: OneSource, topicId: String?) = with(tx) {
        val canonical = Urls.canonical(s.address)
        val twin = many(Tables.source, "SELECT * FROM source").firstOrNull { Urls.canonical(it.address) == canonical }
        // The id of following it by hand, so that doing that later finds this row.
        val sourceId = twin?.id ?: Ids.from("source|" + s.address)
        if (twin == null) {
            put(Tables.source, Source(id = sourceId, kind = s.kind ?: SourceKind.FEED, title = s.title ?: Urls.site(s.address), address = s.address,
                trust = s.trust ?: 1, trustWhy = if (s.trust == null) "Not judged yet" else "From your file", trustBy = By.ME,
                picked = topicId == null, createdAt = now))
        } else if (twin.deletedAt != null) {
            unbin(Tables.source, twin)
        }
        if (twin == null || twin.deletedAt != null) sources++ else already++
        if (topicId != null) {
            val link = any(Tables.link, linkId(topicId, sourceId, LinkRole.LOOKS_IN))
            if (link == null || link.deletedAt != null) link(Kind.TOPIC to topicId, Kind.SOURCE to sourceId, LinkRole.LOOKS_IN, By.ME)
        }
    }

    private suspend fun opportunity(tx: Store.Tx, o: OneOpportunity) = with(tx) {
        val id = id("opportunity", o.key)
        val new = add(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = o.title, what = o.title, url = o.url, foundAt = now,
            deadline = o.deadline?.toString(), state = FindingState.READ))
        add(Tables.opportunity, Opportunity(id = id, oppKind = o.kind, deadline = o.deadline?.toString(), state = o.state ?: OppState.NEW, outsideKey = o.key))
        o.url?.let {
            add(Tables.findingSource, FindingSource(id = id("finding_source", o.key), findingId = id, position = 0, url = it,
                canonicalUrl = Urls.canonical(it), title = o.title, site = Urls.site(it), role = SourceRole.MAIN))
        }
        o.note?.let {
            Note(id = id("note", "opportunity|${o.key}"), text = it, origin = NoteOrigin.FILE, aboutKind = Kind.FINDING, aboutId = id,
                createdAt = now, updatedAt = now).inParts().forEach { part -> add(Tables.note, part) }
        }
        if (new) opportunities++ else already++
    }

    private fun id(table: String, key: String) = Ids.from("one|$table|$key")
    private fun start(day: LocalDate): Long = day.atStartOfDay(clock.zone()).toInstant().toEpochMilli()

    private companion object {
        const val MAX_QUERIES = 5
        const val QUERY_WORDS = 12
        const val EVERY_DAYS = 2.0
        val SPACES = Regex("\\s+")
    }
}

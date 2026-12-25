package dev.oneapp.data.query

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.posts.Material
import dev.oneapp.core.posts.MaterialType
import dev.oneapp.core.text.Words
import dev.oneapp.data.AppDatabase
import java.time.LocalDate

/** One thing that could become material, with the projects and topics it belongs to. */
private class Candidate(val material: Material, val places: Set<String>)

/**
 * What ideas for posts may be made from (A1.1, A1.2). The sensitivity filter is the last step of [gather], so nothing gets round it:
 * everything a post idea, a search or an AI call sees comes out of here.
 */
class PostMaterial(private val db: AppDatabase, private val clock: AppClock) {
    private val sensitivity = Sensitivity(db)

    /**
     * Notes, decisions, finished tasks and findings since [since], projects finished and milestones ticked in the last 14 days
     * (or since [since], when that is longer), and up to 2 old notes with content ideas.
     * With [about], only what belongs to the project or topic of that name, or else what has all its words.
     */
    suspend fun gather(since: Long, about: String?): List<Material> {
        val projects = all(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL").associateBy { it.id }
        val old = oldIdeas(projects)
        val oldIds = old.map { it.material.id }.toSet()
        var found = notes(since, projects).filter { it.material.id !in oldIds } +
            decisions(since, projects) + tasks(since, projects) + findings(since) +
            finished(minOf(since, clock.now() - FINISHED_DAYS * DAY), projects) + old
        if (about != null) found = matching(found, about, projects.values)
        val safe = found.map { it.material }.filter { !isSensitive(it.kind, it.id) }
        val (ideas, rest) = safe.partition { it.type == MaterialType.OLD_IDEA }
        return rest + ideas.sortedByDescending { it.day }.take(MAX_OLD)
    }

    /** [Sensitivity.of], and for a decision also the note it was made from. */
    suspend fun isSensitive(kind: Kind, id: String): Boolean {
        if (sensitivity.of(kind, id)) return true
        if (kind != Kind.DECISION) return false
        val noteId = all(Tables.decision, "SELECT * FROM decision WHERE id = ?", id).firstOrNull()?.noteId
        return noteId != null && sensitivity.of(Kind.NOTE, noteId)
    }

    /** What belongs to a project or topic called [about]; when none is called that, what has all of its words. */
    private suspend fun matching(found: List<Candidate>, about: String, projects: Collection<Project>): List<Candidate> {
        val words = Words.of(about).toSet()
        if (words.isEmpty()) return emptyList()
        fun names(name: String): Boolean {
            val own = Words.of(name).toSet()
            return own.isNotEmpty() && (own.containsAll(words) || words.containsAll(own))
        }
        val topics = all(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL")
        val goals = all(Tables.goal, "SELECT * FROM goal WHERE deletedAt IS NULL")
        val places = (projects.filter { p -> (listOf(p.title) + p.names).any(::names) }.map { it.id } +
            topics.filter { names(it.title) }.map { it.id } + goals.filter { names(it.title) }.map { it.id }).toSet()
        if (places.isNotEmpty()) return found.filter { c -> c.places.any { it in places } }
        return found.filter { Words.of(it.material.text).toSet().containsAll(words) }
    }

    private suspend fun notes(since: Long, projects: Map<String, Project>): List<Candidate> {
        // A decision's note is left to its decision, also when that was replaced or taken back.
        val decided = all(Tables.decision, "SELECT * FROM decision").mapNotNull { it.noteId }.toSet()
        val rows = all(
            Tables.note,
            "SELECT * FROM note WHERE deletedAt IS NULL AND createdAt >= ? AND origin != 'POST_IDEA' AND updateKind IN ('PROGRESS', 'PROBLEM', 'DECISION')",
            since,
        )
        return rows.filter { it.updateKind != UpdateKind.DECISION || it.id !in decided }.map { note ->
            val type = when (note.updateKind) {
                UpdateKind.PROBLEM -> MaterialType.NOTE_PROBLEM
                UpdateKind.DECISION -> MaterialType.DECISION
                else -> MaterialType.NOTE_PROGRESS
            }
            fromNote(note, type, projects)
        }
    }

    private suspend fun oldIdeas(projects: Map<String, Project>): List<Candidate> {
        val now = clock.now()
        val used = all(Tables.link, "SELECT * FROM link WHERE role = 'BASED_ON' AND deletedAt IS NULL AND createdAt >= ?", now - USED_DAYS * DAY)
            .map { it.toId }.toSet()
        return all(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL AND createdAt < ? AND origin != 'POST_IDEA'", now - OLD_DAYS * DAY)
            .filter { it.id !in used && (CONTENT.containsMatchIn(it.text) || it.tags.any(CONTENT::containsMatchIn)) }
            .map { fromNote(it, MaterialType.OLD_IDEA, projects) }
    }

    private suspend fun fromNote(note: Note, type: MaterialType, projects: Map<String, Project>): Candidate {
        val places = all(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL", note.id)
            .map { it.toId }.toSet() + setOfNotNull(note.aboutId)
        val project = places.sorted().firstNotNullOfOrNull { projects[it] }
        val photos = all(Tables.photo, "SELECT * FROM photo WHERE noteId = ? AND deletedAt IS NULL", note.id).isNotEmpty()
        val material = material(Kind.NOTE, note.id, type, note.text, clock.dayOf(note.createdAt), project).copy(photos = photos)
        return Candidate(material, places)
    }

    private suspend fun decisions(since: Long, projects: Map<String, Project>): List<Candidate> =
        all(Tables.decision, "SELECT * FROM decision WHERE deletedAt IS NULL AND state = 'STANDS' AND decidedAt >= ?", since).map { d ->
            val material = material(Kind.DECISION, d.id, MaterialType.DECISION, d.choice, clock.dayOf(d.decidedAt), projects[d.projectId])
                .copy(reason = d.reason, rejected = d.rejected.firstOrNull())
            Candidate(material, setOf(d.projectId))
        }

    private suspend fun tasks(since: Long, projects: Map<String, Project>): List<Candidate> =
        all(Tables.task, "SELECT * FROM task WHERE deletedAt IS NULL AND state = 'DONE' AND doneAt >= ?", since).map { t ->
            val day = clock.dayOf(t.doneAt ?: t.updatedAt)
            Candidate(material(Kind.TASK, t.id, MaterialType.TASK_DONE, t.text, day, projects[t.projectId]), setOfNotNull(t.projectId))
        }

    /** What I brought to an end: a finished project by its name, a ticked milestone by its words. */
    private suspend fun finished(since: Long, projects: Map<String, Project>): List<Candidate> {
        val done = projects.values.filter { it.state == ProjectState.FINISHED && it.stateSince >= since }.map { p ->
            Candidate(material(Kind.PROJECT, p.id, MaterialType.TASK_DONE, p.title, clock.dayOf(p.stateSince), p), setOf(p.id))
        }
        val ticked = all(
            Tables.milestone,
            "SELECT * FROM milestone WHERE deletedAt IS NULL AND doneAt >= ? AND goalId IN (SELECT id FROM goal WHERE deletedAt IS NULL)", since,
        ).map { m ->
            Candidate(material(Kind.MILESTONE, m.id, MaterialType.TASK_DONE, m.title, clock.dayOf(m.doneAt ?: since), null), setOf(m.goalId))
        }
        return done + ticked
    }

    /** Opened, saved or linked since then. Opportunities stay out: what I apply for is not mine to post about. */
    private suspend fun findings(since: Long): List<Candidate> {
        // Every save, also an older one: a finding I saved long ago and opened this week is still one I saved.
        val saved = all(Tables.signal, "SELECT * FROM signal WHERE deletedAt IS NULL AND itemKind = 'FINDING' AND kind IN ('SAVED', 'LINKED')")
            .groupBy { it.itemId }.mapValues { (_, signals) -> signals.maxOf { it.at } }
        val rows = all(
            Tables.finding,
            "SELECT * FROM finding WHERE deletedAt IS NULL AND state != 'DISMISSED' AND reportedAt IS NULL AND kind != 'OPPORTUNITY'",
        ).filter { (it.openedAt ?: 0) >= since || (saved[it.id] ?: 0) >= since }
        if (rows.isEmpty()) return emptyList()
        val topics = all(Tables.topic, "SELECT * FROM topic").associateBy { it.id }
        return rows.map { f ->
            val topic = f.topicId?.let { topics[it] }
            val field = topic?.let { t -> t.parentId?.let { topics[it] }?.title ?: t.title }
            val helps = all(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'HELPS' AND state = 'ACTIVE' AND deletedAt IS NULL", f.id)
                .map { it.toId }
            val at = saved[f.id] ?: f.openedAt ?: 0
            val news = f.kind == FindingKind.NEWS || f.kind == FindingKind.RELEASE
            val material = Material(
                kind = Kind.FINDING, id = f.id, type = MaterialType.FINDING, text = "${f.title}\n${f.what}", day = clock.dayOf(at), field = field,
                sources = f.confirms, deadline = f.deadline?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                publishedAt = f.publishedAt.takeIf { news }, readOnly = f.id !in saved,
            )
            Candidate(material, setOfNotNull(f.topicId) + helps)
        }
    }

    private fun material(kind: Kind, id: String, type: MaterialType, text: String, day: LocalDate, project: Project?) =
        Material(kind, id, type, text, day, field = project?.let { it.field ?: it.title }, projectId = project?.id, project = project?.title)

    private suspend fun <T : KeptRow> all(table: Table<T>, sql: String, vararg args: Any): List<T> =
        db.daoOf(table).many(RoomRawQuery(sql) { statement ->
            args.forEachIndexed { i, a -> if (a is Long) statement.bindLong(i + 1, a) else statement.bindText(i + 1, a.toString()) }
        })

    private companion object {
        const val MAX_OLD = 2
        const val OLD_DAYS = 30
        const val USED_DAYS = 90
        const val FINISHED_DAYS = 14
        const val DAY = 86_400_000L
        val CONTENT = Regex(
            """(?i)(?<![\p{L}\p{N}])(?:post\s+idea|content\s+idea|series|thread\s+about|write\s+about|video\s+about|essay\s+on|blog\s+about)(?![\p{L}\p{N}])""",
        )
    }
}

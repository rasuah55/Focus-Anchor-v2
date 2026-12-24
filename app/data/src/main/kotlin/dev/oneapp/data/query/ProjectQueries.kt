package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Filters
import dev.oneapp.core.digest.Listing
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectChange
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.projects.ChangedThing
import dev.oneapp.core.projects.Closing
import dev.oneapp.core.projects.ReturnFacts
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/** A topic the Projects list can be filtered on. */
data class ProjectTopic(val id: String, val name: String)

/** One row of the Projects list. sectionCount = how many projects are in this row's state, so "Asleep · 40" needs no second query. */
data class ProjectRow(
    val id: String, val title: String, val state: ProjectState, val nextStep: String?, val lastWorkAt: Long,
    val lastDone: String?, val sectionCount: Int,
)

/** The list as the screen shows it: Working on, Asleep, Finished and Dropped. Each has the rows up to the limit and its full count. */
data class ProjectSection(val rows: List<ProjectRow>, val count: Int)
data class ProjectSections(val working: ProjectSection, val asleep: ProjectSection, val finished: ProjectSection, val dropped: ProjectSection)

/** How much each folded part of one project's page holds. */
data class ProjectCounts(
    val decisions: Int, val oldDecisions: Int, val openTasks: Int, val doneTasks: Int, val notes: Int, val findings: Int, val minutes: Int,
)

/** A link from a finding that waits for my yes. why = the line kept on the link; what = the finding's own. */
data class SuggestedLink(val linkId: String, val findingId: String, val projectId: String, val project: String, val title: String,
    val what: String, val why: String?, val score: Double?)

/** The other end of a split (P1.3). off = the other project was split off from this one. */
data class SplitRow(val id: String, val title: String, val off: Boolean)

/** A linked opportunity's title and its deadline as it is stored. */
data class ClosingRow(val title: String, val deadline: String)

/**
 * What the Projects screens read. Binned rows are never returned, and a binned project's children go with it.
 * Each list takes a limit: the list shows 50 a section, then "Show more" raises it by 50.
 */
@Dao interface ProjectQueries {
    @Query("""
        SELECT id, title, state, nextStep, lastWorkAt, lastDone, sectionCount FROM (
            SELECT p.id, p.title, p.state, p.nextStep, p.lastWorkAt,
                (SELECT t.text FROM task t WHERE t.projectId = p.id AND t.state = 'DONE' AND t.deletedAt IS NULL ORDER BY t.doneAt DESC LIMIT 1) AS lastDone,
                (SELECT COUNT(*) FROM project q WHERE q.state = p.state AND q.deletedAt IS NULL) AS sectionCount,
                ROW_NUMBER() OVER (PARTITION BY p.state ORDER BY p.lastWorkAt DESC, p.id) AS pos
            FROM project p WHERE p.deletedAt IS NULL)
        WHERE pos <= :limit
        ORDER BY state, lastWorkAt DESC, id""")
    fun list(limit: Int): Flow<List<ProjectRow>>

    /** The same list narrowed by a filter: built by [projectsQuery], so every value is bound. */
    @RawQuery(observedEntities = [Project::class, Task::class, Link::class])
    fun filteredList(query: RoomRawQuery): Flow<List<ProjectRow>>

    /** The topics joined to a project, either way round: what the Topic chip of the filter offers. */
    @Query("""SELECT DISTINCT t.id, t.title AS name FROM topic t
        JOIN link l ON (l.fromId = t.id OR l.toId = t.id) AND l.state = 'ACTIVE' AND l.deletedAt IS NULL
        JOIN project p ON (p.id = l.fromId OR p.id = l.toId) AND p.deletedAt IS NULL
        WHERE t.deletedAt IS NULL ORDER BY t.title, t.id""")
    fun linkedTopics(): Flow<List<ProjectTopic>>

    /** How many projects there are in all, binned ones left out. The filter row shows from 15 on. */
    @Query("SELECT COUNT(*) FROM project WHERE deletedAt IS NULL")
    fun total(): Flow<Int>

    @Query("SELECT * FROM project WHERE id = :id AND deletedAt IS NULL")
    suspend fun project(id: String): Project?

    @Query("SELECT * FROM project WHERE id = :id AND deletedAt IS NULL")
    fun page(id: String): Flow<Project?>

    @Query("""
        SELECT
            (SELECT COUNT(*) FROM decision WHERE projectId = :id AND deletedAt IS NULL AND state = 'STANDS') AS decisions,
            (SELECT COUNT(*) FROM decision WHERE projectId = :id AND deletedAt IS NULL AND state != 'STANDS') AS oldDecisions,
            (SELECT COUNT(*) FROM task WHERE projectId = :id AND deletedAt IS NULL AND state IN ('OPEN', 'STARTED')) AS openTasks,
            (SELECT COUNT(*) FROM task WHERE projectId = :id AND deletedAt IS NULL AND state = 'DONE') AS doneTasks,
            (SELECT COUNT(*) FROM note n JOIN link l ON l.fromId = n.id WHERE l.toId = :id AND l.role = 'IN' AND l.state = 'ACTIVE'
                AND l.deletedAt IS NULL AND n.deletedAt IS NULL) AS notes,
            (SELECT COUNT(*) FROM finding f JOIN link l ON l.fromId = f.id WHERE l.toId = :id AND l.role = 'HELPS' AND l.state = 'ACTIVE'
                AND l.deletedAt IS NULL AND f.deletedAt IS NULL) AS findings,
            (SELECT COALESCE(SUM(minutes), 0) FROM time_entry WHERE projectId = :id AND deletedAt IS NULL) AS minutes""")
    fun counts(id: String): Flow<ProjectCounts>

    /** Standing ones first, newest first. */
    @Query("SELECT * FROM decision WHERE projectId = :id AND deletedAt IS NULL ORDER BY state != 'STANDS', decidedAt DESC, id LIMIT :limit")
    fun decisionList(id: String, limit: Int): Flow<List<Decision>>

    /** Open ones first, by deadline and then newest; done and dropped ones after them. */
    @Query("""
        SELECT * FROM task WHERE projectId = :id AND deletedAt IS NULL
        ORDER BY state IN ('DONE', 'DROPPED'), dueOn IS NULL, dueOn, createdAt DESC, id LIMIT :limit""")
    fun taskList(id: String, limit: Int): Flow<List<Task>>

    @Query("""
        SELECT n.* FROM note n JOIN link l ON l.fromId = n.id WHERE l.toId = :id AND l.role = 'IN' AND l.state = 'ACTIVE'
            AND l.deletedAt IS NULL AND n.deletedAt IS NULL ORDER BY n.createdAt DESC, n.id LIMIT :limit""")
    fun noteList(id: String, limit: Int): Flow<List<Note>>

    @Query("""
        SELECT f.* FROM finding f JOIN link l ON l.fromId = f.id WHERE l.toId = :id AND l.role = 'HELPS' AND l.state = 'ACTIVE'
            AND l.deletedAt IS NULL AND f.deletedAt IS NULL ORDER BY f.foundAt DESC, f.id LIMIT :limit""")
    fun findingList(id: String, limit: Int): Flow<List<Finding>>

    @Query("SELECT * FROM time_entry WHERE projectId = :id AND deletedAt IS NULL ORDER BY day DESC, createdAt DESC, id LIMIT :limit")
    fun timeList(id: String, limit: Int): Flow<List<TimeEntry>>

    /** The findings that wait for a yes, best first: of one project, or of all with null. Finished and dropped projects show none. */
    @Query("""
        SELECT l.id AS linkId, f.id AS findingId, p.id AS projectId, p.title AS project, f.title AS title, f.what AS what,
            l.why AS why, l.score AS score
        FROM link l JOIN finding f ON f.id = l.fromId JOIN project p ON p.id = l.toId
        WHERE l.role = 'HELPS' AND l.state = 'SUGGESTED' AND l.deletedAt IS NULL AND f.deletedAt IS NULL AND p.deletedAt IS NULL
            AND p.state IN ('ACTIVE', 'ASLEEP') AND (:projectId IS NULL OR p.id = :projectId)
        ORDER BY p.lastWorkAt DESC, p.id, l.score DESC, l.createdAt DESC, l.id""")
    fun suggestions(projectId: String?): Flow<List<SuggestedLink>>

    @Query("SELECT * FROM task WHERE projectId = :id AND deletedAt IS NULL ORDER BY createdAt, id")
    suspend fun tasks(id: String): List<Task>

    @Query("SELECT * FROM decision WHERE projectId = :id AND deletedAt IS NULL ORDER BY decidedAt DESC, id")
    suspend fun decisions(id: String): List<Decision>

    /** Notes IN the project, and my lines about those notes (aboutKind NOTE), such as "Solved: …". */
    @Query("""
        SELECT * FROM note WHERE deletedAt IS NULL AND (
            id IN (SELECT l.fromId FROM link l WHERE l.toId = :id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL)
            OR (aboutKind = 'NOTE' AND aboutId IN (SELECT l.fromId FROM link l WHERE l.toId = :id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL)))
        ORDER BY createdAt DESC, id""")
    suspend fun notes(id: String): List<Note>

    @Query("SELECT * FROM time_entry WHERE projectId = :id AND deletedAt IS NULL ORDER BY day DESC, createdAt DESC")
    suspend fun times(id: String): List<TimeEntry>

    /** Findings linked CHANGES to this project's decisions. The site is the finding's main source. */
    @Query("""
        SELECT f.title AS title,
            COALESCE((SELECT fs.site FROM finding_source fs WHERE fs.findingId = f.id AND fs.deletedAt IS NULL
                ORDER BY CASE fs.role WHEN 'MAIN' THEN 0 ELSE 1 END, fs.position LIMIT 1), '') AS site,
            f.foundAt AS at, d.id AS decisionId
        FROM link l JOIN finding f ON f.id = l.fromId JOIN decision d ON d.id = l.toId
        WHERE l.role = 'CHANGES' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL
            AND d.projectId = :id AND d.deletedAt IS NULL AND f.deletedAt IS NULL""")
    suspend fun changes(id: String): List<ChangedThing>

    /** Opportunities linked to the project (a finding HELPS it) that have a deadline. An opportunity's id is its finding's id. */
    @Query("""
        SELECT f.title AS title, o.deadline AS deadline
        FROM link l JOIN opportunity o ON o.id = l.fromId JOIN finding f ON f.id = o.id
        WHERE l.toId = :id AND l.role = 'HELPS' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL
            AND o.state IN ('NEW', 'INTERESTED', 'IN_PROGRESS') AND o.deadline IS NOT NULL AND o.deletedAt IS NULL AND f.deletedAt IS NULL""")
    suspend fun closes(id: String): List<ClosingRow>

    /** The log lines about one thing, newest first; ones I undid are left out. */
    @Query("SELECT * FROM log WHERE aboutId = :id AND undo != 'DONE' ORDER BY at DESC")
    suspend fun linesAbout(id: String): List<LogEntry>

    /** What changed in the project itself, such as its purpose, newest first. */
    @Query("SELECT * FROM project_change WHERE projectId = :id AND deletedAt IS NULL ORDER BY at DESC, id")
    suspend fun history(id: String): List<ProjectChange>

    @Query("""
        SELECT p.id AS id, p.title AS title, l.toId = :id AS off FROM link l
        JOIN project p ON p.id = CASE WHEN l.toId = :id THEN l.fromId ELSE l.toId END
        WHERE l.role = 'SPLIT_FROM' AND (l.fromId = :id OR l.toId = :id) AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL
        ORDER BY l.createdAt, l.id""")
    suspend fun splits(id: String): List<SplitRow>

    /** The night's question about a side branch of this project, while it waits (P1.3). */
    @Query("SELECT * FROM ask WHERE kind = 'SPLIT_PROJECT' AND aboutId = :id AND state = 'WAITING' AND deletedAt IS NULL ORDER BY createdAt LIMIT 1")
    fun splitAsk(id: String): Flow<List<Ask>>

    /** When the project was last checked from outside: the status "outside:<projectId>", its last good run. */
    @Query("SELECT lastOkAt FROM status WHERE id = :key")
    suspend fun checkedAt(key: String): Long?
}

/** The facts [dev.oneapp.core.projects.summary] is built from, or null when the project is gone or in the bin. */
suspend fun ProjectQueries.returnFacts(projectId: String): ReturnFacts? {
    val project = project(projectId) ?: return null
    return ReturnFacts(
        project = project,
        tasks = tasks(projectId),
        decisions = decisions(projectId),
        notes = notes(projectId),
        changes = changes(projectId),
        checkedAt = checkedAt("outside:$projectId"),
        times = times(projectId),
        closes = closes(projectId).mapNotNull { row -> runCatching { LocalDate.parse(row.deadline) }.getOrNull()?.let { Closing(row.title, it) } },
    )
}

/** Groups the rows of [ProjectQueries.list] into the four sections of the list. */
fun List<ProjectRow>.sections(): ProjectSections {
    fun section(state: ProjectState): ProjectSection {
        val rows = filter { it.state == state }
        return ProjectSection(rows, rows.firstOrNull()?.sectionCount ?: 0)
    }
    return ProjectSections(
        working = section(ProjectState.ACTIVE), asleep = section(ProjectState.ASLEEP),
        finished = section(ProjectState.FINISHED), dropped = section(ProjectState.DROPPED),
    )
}

/**
 * The Projects list narrowed by a filter, as [list] shows it: the rows up to the limit in each section, and each section's count of
 * the projects that match. Every value of the filter is bound, never written into the SQL.
 */
fun projectsQuery(filter: Filter, today: LocalDate, zone: ZoneId, limit: Int): RoomRawQuery {
    val part = Filters.where(filter, Listing.PROJECTS, today, zone)
    val sql = """SELECT id, title, state, nextStep, lastWorkAt, lastDone, sectionCount FROM (
            SELECT p.id, p.title, p.state, p.nextStep, p.lastWorkAt,
                (SELECT t.text FROM task t WHERE t.projectId = p.id AND t.state = 'DONE' AND t.deletedAt IS NULL ORDER BY t.doneAt DESC LIMIT 1) AS lastDone,
                COUNT(*) OVER (PARTITION BY p.state) AS sectionCount,
                ROW_NUMBER() OVER (PARTITION BY p.state ORDER BY p.lastWorkAt DESC, p.id) AS pos
            FROM project p WHERE ${part.sql})
        WHERE pos <= ? ORDER BY state, lastWorkAt DESC, id"""
    return RoomRawQuery(sql) { s ->
        part.args.forEachIndexed { i, a -> s.bindText(i + 1, a) }
        s.bindLong(part.args.size + 1, limit.toLong())
    }
}

/** The narrowed list as a flow; see [projectsQuery]. */
fun ProjectQueries.filtered(filter: Filter, today: LocalDate, zone: ZoneId, limit: Int): Flow<List<ProjectRow>> =
    filteredList(projectsQuery(filter, today, zone, limit))

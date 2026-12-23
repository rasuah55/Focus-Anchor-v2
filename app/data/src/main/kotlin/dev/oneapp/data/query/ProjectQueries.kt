package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.projects.ChangedThing
import dev.oneapp.core.projects.Closing
import dev.oneapp.core.projects.ReturnFacts
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** One row of the Projects list. sectionCount = how many projects are in this row's state, so "Asleep · 40" needs no second query. */
data class ProjectRow(
    val id: String, val title: String, val state: ProjectState, val nextStep: String?, val lastWorkAt: Long,
    val lastDone: String?, val sectionCount: Int,
)

/** The list as the screen shows it: Working on, Asleep, Finished and Dropped. Each has the rows up to the limit and its full count. */
data class ProjectSection(val rows: List<ProjectRow>, val count: Int)
data class ProjectSections(val working: ProjectSection, val asleep: ProjectSection, val finished: ProjectSection, val dropped: ProjectSection)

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

    @Query("SELECT * FROM project WHERE id = :id AND deletedAt IS NULL")
    suspend fun project(id: String): Project?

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
            AND o.deadline IS NOT NULL AND o.deletedAt IS NULL AND f.deletedAt IS NULL""")
    suspend fun closes(id: String): List<ClosingRow>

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

package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.*
import kotlinx.coroutines.flow.Flow

/** What "Pick up again" shows: the project, the first line of its newest note (leftOff) and its next step. */
data class ResumeRow(val id: String, val title: String, val nextStep: String?, val leftOff: String?)

/** Rows not binned, per part. shownParts() in status/Parts.kt takes these numbers. */
data class PartCounts(val goals: Int, val habits: Int, val subjects: Int, val ideas: Int, val opportunities: Int)

/**
 * The numbers standing() takes. urgent = open deadlines today or tomorrow; deadlineDays = open deadlines from today to seven days on (a count);
 * links = asks waiting for a yes that are links; otherAsks = every other ask waiting.
 */
data class StandingCounts(val urgent: Int, val deadlineDays: Int, val links: Int, val otherAsks: Int)

/** Settings, health and runs: read by the books in Books.kt and by Log and status. Today's queries are below them. */
@Dao interface AppQueries {
    @Query("SELECT value FROM setting WHERE id = :key AND deletedAt IS NULL") fun setting(key: String): Flow<String?>
    @Query("SELECT * FROM status WHERE id = :id") suspend fun status(id: String): Status?
    @Query("SELECT * FROM status ORDER BY id") fun statuses(): Flow<List<Status>>
    @Query("SELECT * FROM run WHERE kind = :kind AND day = :day ORDER BY startedAt DESC") suspend fun runs(kind: RunKind, day: String): List<Run>

    /** The newest digest of either kind, DAILY or CATCH_UP. */
    @Query("SELECT * FROM digest WHERE deletedAt IS NULL ORDER BY builtAt DESC, id DESC LIMIT 1")
    fun newestDigest(): Flow<Digest?>

    /** The running or paused countdown or work timer that was started last. */
    @Query("""SELECT * FROM timer WHERE kind IN ('COUNTDOWN', 'WORK') AND state IN ('RUNNING', 'PAUSED') AND deletedAt IS NULL
        ORDER BY startedAt DESC, createdAt DESC LIMIT 1""")
    fun runningTimer(): Flow<Timer?>

    /** The active or asleep project worked on last, leaving out the project named by except ("" = leave none out). */
    @Query("""SELECT p.id, p.title, p.nextStep,
            (SELECT CASE WHEN instr(n.text, char(10)) > 0 THEN substr(n.text, 1, instr(n.text, char(10)) - 1) ELSE n.text END
                FROM link l JOIN note n ON n.id = l.fromId
                WHERE l.toId = p.id AND l.role = 'IN' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND n.deletedAt IS NULL
                ORDER BY n.createdAt DESC LIMIT 1) AS leftOff
        FROM project p
        WHERE p.deletedAt IS NULL AND p.state IN ('ACTIVE', 'ASLEEP') AND p.id != :except
        ORDER BY p.lastWorkAt DESC, p.id LIMIT 1""")
    fun resumeProject(except: String): Flow<ResumeRow?>

    /** How many goals, habits, study subjects, post ideas and opportunities are not binned. */
    @Query("""SELECT
            (SELECT COUNT(*) FROM goal WHERE deletedAt IS NULL) AS goals,
            (SELECT COUNT(*) FROM habit WHERE deletedAt IS NULL) AS habits,
            (SELECT COUNT(*) FROM study_subject WHERE deletedAt IS NULL) AS subjects,
            (SELECT COUNT(*) FROM post_idea WHERE deletedAt IS NULL) AS ideas,
            (SELECT COUNT(*) FROM opportunity WHERE deletedAt IS NULL) AS opportunities""")
    fun partCounts(): Flow<PartCounts>

    /** The numbers for standing(), counted from :today (YYYY-MM-DD, local). Deadlines: tasks, findings and opportunities that are still open. */
    @Query("""WITH due(day) AS (
            SELECT dueOn FROM task WHERE deletedAt IS NULL AND state IN ('OPEN', 'STARTED') AND dueOn IS NOT NULL
            UNION ALL SELECT deadline FROM finding WHERE deletedAt IS NULL AND state IN ('NEW', 'READ') AND deadline IS NOT NULL
            UNION ALL SELECT deadline FROM opportunity WHERE deletedAt IS NULL AND state IN ('NEW', 'INTERESTED', 'IN_PROGRESS') AND deadline IS NOT NULL)
        SELECT
            (SELECT COUNT(*) FROM due WHERE day IN (:today, date(:today, '+1 day'))) AS urgent,
            (SELECT COUNT(*) FROM due WHERE day BETWEEN :today AND date(:today, '+7 day')) AS deadlineDays,
            (SELECT COUNT(*) FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind = 'LINK') AS links,
            (SELECT COUNT(*) FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind != 'LINK') AS otherAsks""")
    fun standingCounts(today: String): Flow<StandingCounts>
}

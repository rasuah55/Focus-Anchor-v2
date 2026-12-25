package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.status.GoingFacts
import dev.oneapp.core.status.openedDays
import dev.oneapp.core.today
import kotlinx.coroutines.flow.Flow

/** What "Pick up again" shows: the project, the first line of its newest note (leftOff) and its next step. */
data class ResumeRow(val id: String, val title: String, val nextStep: String?, val leftOff: String?)

/** Rows not binned, per part. shownParts() in status/Parts.kt takes these numbers. */
data class PartCounts(val goals: Int, val habits: Int, val subjects: Int, val ideas: Int, val opportunities: Int)

/**
 * What standing() takes besides the deadline days: urgent = open deadlines today or tomorrow; links = links waiting for a yes
 * (suggested ones and LINK questions); otherAsks = every other question waiting.
 */
data class StandingCounts(val urgent: Int, val links: Int, val otherAsks: Int)

/**
 * Every open deadline from :today (YYYY-MM-DD, local) on, one row per thing. UNION: an opportunity and its finding share an id
 * and count once.
 */
private const val DUE = """WITH due(id, day) AS (
    SELECT id, dueOn FROM task WHERE deletedAt IS NULL AND state IN ('OPEN', 'STARTED') AND dueOn >= :today
    UNION SELECT id, deadline FROM finding WHERE deletedAt IS NULL AND state IN ('NEW', 'READ') AND reportedAt IS NULL AND deadline >= :today
    UNION SELECT id, deadline FROM opportunity WHERE deletedAt IS NULL AND state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
        AND deadline >= :today)
"""

/** Settings, health and runs: read by the books in Books.kt and by Log and status. Today's queries are below them. */
@Dao interface AppQueries {
    /** The box's "Earlier answers", newest first. */
    @Query("SELECT * FROM chat_turn WHERE deletedAt IS NULL ORDER BY askedAt DESC, id DESC LIMIT :limit") fun answers(limit: Int): Flow<List<ChatTurn>>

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

    /** How many goals, habits, study subjects, post ideas and opportunities (or topics looking for them) are not binned. */
    @Query("""SELECT
            (SELECT COUNT(*) FROM goal WHERE deletedAt IS NULL) AS goals,
            (SELECT COUNT(*) FROM habit WHERE deletedAt IS NULL) AS habits,
            (SELECT COUNT(*) FROM study_subject WHERE deletedAt IS NULL) AS subjects,
            (SELECT COUNT(*) FROM post_idea WHERE deletedAt IS NULL) AS ideas,
            (SELECT COUNT(*) FROM opportunity WHERE deletedAt IS NULL)
                + (SELECT COUNT(*) FROM topic WHERE deletedAt IS NULL AND kind = 'OPPORTUNITY') AS opportunities""")
    fun partCounts(): Flow<PartCounts>

    /** The day of each open deadline in the next seven days, soonest first: "One deadline on Friday". */
    @Query(DUE + "SELECT day FROM due WHERE day <= date(:today, '+7 day') ORDER BY day")
    fun deadlineDays(today: String): Flow<List<String>>

    /** When digests and catch-ups were opened (epoch milliseconds). */
    @Query("SELECT openedAt FROM digest WHERE deletedAt IS NULL AND openedAt IS NOT NULL")
    suspend fun digestsOpened(): List<Long>

    /** Important findings (importance 0.6 up) whose deadline passed before :today and that I never saw. */
    @Query("""SELECT foundAt, deadline FROM finding WHERE deletedAt IS NULL AND state IN ('NEW', 'READ') AND importance >= 0.6
        AND deadline < :today AND shown = 0 AND openedAt IS NULL""")
    suspend fun unseenPassed(today: String): List<Passed>

    /** Each time opening a project woke it, with the first thing I did in it afterwards. */
    @Query("""SELECT w.at AS wokeAt, (SELECT MIN(l.at) FROM log l WHERE l.deletedAt IS NULL AND l.`by` = 'ME' AND l.at >= w.at
            AND ((l.aboutKind = 'PROJECT' AND l.aboutId = w.aboutId)
                OR EXISTS (SELECT 1 FROM log_change c WHERE c.logId = l.id AND c.`table` = 'project' AND c.rowId = w.aboutId))) AS doneAt
        FROM log w WHERE w.deletedAt IS NULL AND w.`by` = 'APP' AND w.why = 'You opened it' AND w.aboutKind = 'PROJECT' AND w.undo != 'DONE'
        ORDER BY w.at""")
    suspend fun wakes(): List<Wake>

    /** Questions and suggested links waiting for my yes. */
    @Query("""SELECT (SELECT COUNT(*) FROM ask WHERE deletedAt IS NULL AND state = 'WAITING')
        + (SELECT COUNT(*) FROM link WHERE deletedAt IS NULL AND state = 'SUGGESTED' AND role = 'HELPS')""")
    suspend fun waitingForYes(): Int

    /** What the app thinks I like, the most liked first. A topic or source that is gone has no line. */
    @Query("""SELECT * FROM taste WHERE deletedAt IS NULL
        AND (id NOT LIKE 'topic:%' OR substr(id, 7) IN (SELECT id FROM topic WHERE deletedAt IS NULL))
        AND (id NOT LIKE 'source:%' OR substr(id, 8) IN (SELECT id FROM source WHERE deletedAt IS NULL))
        ORDER BY weight DESC, label""")
    fun tastes(): Flow<List<Taste>>

    @Query(DUE + """SELECT
            (SELECT COUNT(*) FROM due WHERE day <= date(:today, '+1 day')) AS urgent,
            (SELECT COUNT(*) FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind = 'LINK')
                + (SELECT COUNT(*) FROM link WHERE deletedAt IS NULL AND state = 'SUGGESTED' AND role = 'HELPS') AS links,
            (SELECT COUNT(*) FROM ask WHERE deletedAt IS NULL AND state = 'WAITING' AND kind != 'LINK') AS otherAsks""")
    fun standingCounts(today: String): Flow<StandingCounts>

    /** Topics I follow that are running now: Today offers "Look now" for them when there is no digest yet. */
    @Query("SELECT COUNT(*) FROM topic WHERE deletedAt IS NULL AND state = 'ACTIVE'") fun activeTopics(): Flow<Int>

    /** Sources that have been quiet: "Three sources have been quiet for a week." */
    @Query("SELECT COUNT(*) FROM source WHERE deletedAt IS NULL AND state = 'BROKEN'") suspend fun brokenSources(): Int

    /** The last time any search worked, from the status rows "search:<name>"; null = never. */
    @Query("SELECT MAX(lastOkAt) FROM status WHERE id LIKE 'search:%'") suspend fun lastSearchOkAt(): Long?
}

class Passed(val foundAt: Long, val deadline: String)
class Wake(val wokeAt: Long, val doneAt: Long?)

/** The facts for going(). A deadline that had already passed when the finding was found is not one I missed. */
suspend fun AppQueries.goingFacts(clock: AppClock): GoingFacts = GoingFacts(
    openedDays = openedDays(status("opened")?.detail),
    digestDays = digestsOpened().map { clock.dayOf(it) },
    missedDeadlines = unseenPassed(clock.today().toString()).count { it.deadline >= clock.dayOf(it.foundAt).toString() },
    backMinutes = wakes().mapNotNull { w -> w.doneAt?.let { ((it - w.wokeAt) / 60_000).toInt() } },
    waitingYes = waitingForYes(),
)

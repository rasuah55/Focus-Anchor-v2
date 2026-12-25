package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.growth.HabitNow
import dev.oneapp.core.growth.Habits
import dev.oneapp.core.model.CardState
import dev.oneapp.core.model.GoalState
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.study.StudyTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One goal in the list. total and done count its milestones that aren't binned. */
data class GoalRow(val id: String, val title: String, val state: GoalState, val targetOn: String?, val total: Int, val done: Int)

/** One goal as its screen shows it. */
data class GoalDetail(val id: String, val title: String, val why: String?, val targetOn: String?, val state: GoalState)

data class MilestoneRow(val id: String, val title: String, val position: Int, val doneAt: Long?)

/**
 * A project, topic, habit or finding (an opportunity) on a goal's page. topicKind and lastFoundAt are set for topics only,
 * nextStep for projects, deadline (yyyy-mm-dd) for findings.
 */
data class UnderRow(
    val kind: Kind, val id: String, val title: String, val topicKind: TopicKind?,
    val nextStep: String? = null, val lastFoundAt: Long? = null, val deadline: String? = null,
)

/**
 * One habit with its ticked days and breaks from `since` on, as text: ticks = "2026-12-16,2026-12-17", breaks = "2026-12-18/2026-12-21".
 * goalId and projectId are set when the habit is under one of them. Turn it into a HabitNow with now().
 */
data class HabitRow(
    val id: String, val title: String, val times: Int, val windowDays: Int, val remindAt: String?, val createdOn: String,
    val goalId: String?, val projectId: String?, val ticks: String?, val breaks: String?,
) {
    fun tickedDays(): Set<LocalDate> = ticks.orEmpty().split(',').filter { it.isNotBlank() }.map(LocalDate::parse).toSet()

    fun breakRanges(): List<ClosedRange<LocalDate>> = breaks.orEmpty().split(',').filter { it.isNotBlank() }.map {
        val (from, until) = it.split('/')
        LocalDate.parse(from)..LocalDate.parse(until)
    }

    fun now(today: LocalDate): HabitNow = Habits.of(times, windowDays, tickedDays(), breakRanges(), LocalDate.parse(createdOn), today)
}

/** One study subject in its list. cards = its questions that aren't binned or suspended. */
data class SubjectRow(val id: String, val title: String, val isOn: Boolean, val perDay: Int, val cards: Int, val remindAt: String?)

/**
 * A card that may be asked: its subject is on and what it was made from is still there. For the line under the answer,
 * fromTitle is the finding's or page's title and fromAt the day the note was written.
 */
data class QuestionRow(
    val cardId: String, val subjectId: String, val perDay: Int, val state: CardState, val dueAt: Long,
    val question: String, val answer: String, val choices: List<String>, val explain: String?,
    val fromKind: Kind?, val fromId: String?, val fromTitle: String?, val fromAt: Long?,
)

/** One answer I gave: which subject it was for, and when. */
data class AnswerRow(val subjectId: String, val at: Long)

/**
 * The questions to ask today, in the order they come. Per subject: none before its usual time of study, then the due cards
 * (oldest due first), then the new ones; no more than perDay less the ones answered today. Nothing is counted up.
 */
fun pickToday(cards: List<QuestionRow>, answers: List<AnswerRow>, now: Long, zone: ZoneId): List<QuestionRow> {
    val nowAt = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
    val today = nowAt.toLocalDate()
    val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val answeredToday = answers.filter { it.at >= dayStart }.groupingBy { it.subjectId }.eachCount()
    val answersOf = answers.groupBy { it.subjectId }
    val everyone = answers.map { local(it.at, zone) }
    val order = compareBy<QuestionRow>({ it.state == CardState.NEW }, { it.dueAt }, { it.cardId })
    return cards.filter { it.dueAt <= now }.groupBy { it.subjectId }.flatMap { (subjectId, rows) ->
        val showFrom = StudyTime.from(answersOf[subjectId].orEmpty().map { local(it.at, zone) }, everyone, today)
        if (nowAt.toLocalTime() < showFrom) emptyList()
        else rows.sortedWith(order).take((rows.first().perDay - (answeredToday[subjectId] ?: 0)).coerceAtLeast(0))
    }.sortedWith(order)
}

private fun local(at: Long, zone: ZoneId): LocalDateTime = Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime()

/**
 * What the Goals, habits and study screens watch. Binned rows and links not active do not count.
 * `+l.state` keeps SQLite off the state index, which holds nearly every link.
 */
@Dao interface GrowthQueries {
    @Query("""
        SELECT g.id, g.title, g.state, g.targetOn,
            (SELECT COUNT(*) FROM milestone m WHERE m.goalId = g.id AND m.deletedAt IS NULL) AS total,
            (SELECT COUNT(*) FROM milestone m WHERE m.goalId = g.id AND m.deletedAt IS NULL AND m.doneAt IS NOT NULL) AS done
        FROM goal g WHERE g.deletedAt IS NULL ORDER BY g.state = 'ACTIVE' DESC, g.createdAt, g.id""")
    fun goals(): Flow<List<GoalRow>>

    @Query("SELECT id, title, why, targetOn, state FROM goal WHERE id = :id AND deletedAt IS NULL")
    fun goal(id: String): Flow<GoalDetail?>

    @Query("SELECT id, title, position, doneAt FROM milestone WHERE goalId = :goalId AND deletedAt IS NULL ORDER BY position, id")
    fun milestones(goalId: String): Flow<List<MilestoneRow>>

    @Query("""
        SELECT l.fromKind AS kind, l.fromId AS id, COALESCE(p.title, t.title, h.title, f.title) AS title, t.kind AS topicKind,
            p.nextStep AS nextStep, t.lastFoundAt AS lastFoundAt, COALESCE(o.deadline, f.deadline) AS deadline
        FROM link l
            LEFT JOIN project p ON p.id = l.fromId AND l.fromKind = 'PROJECT' AND p.deletedAt IS NULL
            LEFT JOIN topic t ON t.id = l.fromId AND l.fromKind = 'TOPIC' AND t.deletedAt IS NULL
            LEFT JOIN habit h ON h.id = l.fromId AND l.fromKind = 'HABIT' AND h.deletedAt IS NULL
            LEFT JOIN finding f ON f.id = l.fromId AND l.fromKind = 'FINDING' AND f.deletedAt IS NULL
            LEFT JOIN opportunity o ON o.id = f.id AND o.deletedAt IS NULL
        WHERE l.toKind = 'GOAL' AND l.toId = :goalId AND l.role = 'UNDER' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL
            AND (p.id IS NOT NULL OR t.id IS NOT NULL OR h.id IS NOT NULL OR f.id IS NOT NULL)
        ORDER BY title, l.fromId""")
    fun under(goalId: String): Flow<List<UnderRow>>

    /** What could be put under this goal and isn't yet: projects, topics and habits that haven't ended, and open opportunities. */
    @Query("""
        SELECT x.kind, x.id, x.title, x.topicKind, NULL AS nextStep, NULL AS lastFoundAt, NULL AS deadline FROM (
            SELECT 'PROJECT' AS kind, id, title, NULL AS topicKind FROM project WHERE deletedAt IS NULL AND state IN ('ACTIVE', 'ASLEEP')
            UNION ALL SELECT 'TOPIC', id, title, kind FROM topic WHERE deletedAt IS NULL AND state NOT IN ('STOPPED', 'ENDED')
            UNION ALL SELECT 'HABIT', id, title, NULL FROM habit WHERE deletedAt IS NULL
            UNION ALL SELECT 'FINDING', f.id, f.title, NULL FROM opportunity o JOIN finding f ON f.id = o.id AND f.deletedAt IS NULL AND f.state != 'DISMISSED'
                WHERE o.deletedAt IS NULL AND o.state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
        ) x WHERE NOT EXISTS (SELECT 1 FROM link l WHERE l.fromId = x.id AND l.toId = :goalId AND l.role = 'UNDER' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL)
        ORDER BY x.title, x.id""")
    fun forGoal(goalId: String): Flow<List<UnderRow>>

    /** The searches made for this goal ("Look for opportunities") that haven't ended, oldest first. */
    @Query("""
        SELECT 'TOPIC' AS kind, t.id, t.title, t.kind AS topicKind, NULL AS nextStep, t.lastFoundAt, NULL AS deadline
        FROM link l JOIN topic t ON t.id = l.fromId AND t.deletedAt IS NULL AND t.state NOT IN ('STOPPED', 'ENDED')
        WHERE l.toId = :goalId AND l.role = 'FOR' AND l.fromKind = 'TOPIC' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL
        ORDER BY t.createdAt, t.id""")
    fun searches(goalId: String): Flow<List<UnderRow>>

    /** The open opportunities those searches found that aren't put under the goal already, best fit first. */
    @Query("""
        SELECT 'FINDING' AS kind, f.id, f.title, NULL AS topicKind, NULL AS nextStep, NULL AS lastFoundAt, COALESCE(o.deadline, f.deadline) AS deadline
        FROM opportunity o JOIN finding f ON f.id = o.id AND f.deletedAt IS NULL AND f.state != 'DISMISSED'
        WHERE o.deletedAt IS NULL AND o.state IN ('NEW', 'INTERESTED', 'IN_PROGRESS')
            AND f.topicId IN (SELECT l.fromId FROM link l WHERE l.toId = :goalId AND l.role = 'FOR' AND l.fromKind = 'TOPIC' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL)
            AND NOT EXISTS (SELECT 1 FROM link u WHERE u.fromId = f.id AND u.toId = :goalId AND u.role = 'UNDER' AND +u.state = 'ACTIVE' AND u.deletedAt IS NULL)
        ORDER BY o.fit DESC, o.id""")
    fun finds(goalId: String): Flow<List<UnderRow>>

    /** Every habit that isn't binned. Ticks and breaks from `since` on: pass the day 34 days before today (yyyy-mm-dd), which the sums need. */
    @Query("""
        SELECT h.id, h.title, h.times, h.windowDays, h.remindAt, h.createdOn,
            (SELECT l.toId FROM link l JOIN goal x ON x.id = l.toId AND x.deletedAt IS NULL
                WHERE l.fromId = h.id AND l.toKind = 'GOAL' AND l.role = 'UNDER' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL LIMIT 1) AS goalId,
            (SELECT l.toId FROM link l JOIN project x ON x.id = l.toId AND x.deletedAt IS NULL
                WHERE l.fromId = h.id AND l.toKind = 'PROJECT' AND l.role = 'UNDER' AND +l.state = 'ACTIVE' AND l.deletedAt IS NULL LIMIT 1) AS projectId,
            (SELECT group_concat(d.day, ',') FROM habit_day d WHERE d.habitId = h.id AND d.deletedAt IS NULL AND d.day >= :since) AS ticks,
            (SELECT group_concat(b.fromDay || '/' || b.untilDay, ',') FROM habit_break b WHERE b.habitId = h.id AND b.deletedAt IS NULL AND b.untilDay >= :since) AS breaks
        FROM habit h WHERE h.deletedAt IS NULL ORDER BY h.createdOn, h.id""")
    fun habits(since: String): Flow<List<HabitRow>>

    /** Every study subject that isn't binned, oldest first. cards counts its questions that aren't binned or suspended. */
    @Query("""
        SELECT s.id, s.title, s."on" AS isOn, s.perDay, s.remindAt,
            (SELECT COUNT(*) FROM study_card c WHERE c.subjectId = s.id AND c.deletedAt IS NULL AND c.state != 'SUSPENDED') AS cards
        FROM study_subject s WHERE s.deletedAt IS NULL ORDER BY s.createdAt, s.id""")
    fun subjects(): Flow<List<SubjectRow>>

    /** Cards due by `now` in subjects that are on, minus any whose source was binned. pickToday chooses from these. */
    @Query("""
        SELECT c.id AS cardId, c.subjectId, s.perDay, c.state, c.dueAt, c.question, c.answer, c.choices, c.explain, c.fromKind, c.fromId,
            CASE c.fromKind WHEN 'FINDING' THEN (SELECT f.title FROM finding f WHERE f.id = c.fromId)
                WHEN 'PAGE' THEN (SELECT p.title FROM page p WHERE p.id = c.fromId) END AS fromTitle,
            CASE c.fromKind WHEN 'NOTE' THEN (SELECT n.createdAt FROM note n WHERE n.id = c.fromId) END AS fromAt
        FROM study_card c JOIN study_subject s ON s.id = c.subjectId
        WHERE c.deletedAt IS NULL AND s.deletedAt IS NULL AND s."on" = 1 AND c.state != 'SUSPENDED' AND c.dueAt <= :now
            AND (c.fromId IS NULL
                OR (c.fromKind = 'NOTE' AND EXISTS (SELECT 1 FROM note x WHERE x.id = c.fromId AND x.deletedAt IS NULL))
                OR (c.fromKind = 'FINDING' AND EXISTS (SELECT 1 FROM finding x WHERE x.id = c.fromId AND x.deletedAt IS NULL))
                OR (c.fromKind = 'PAGE' AND EXISTS (SELECT 1 FROM page x WHERE x.id = c.fromId AND x.deletedAt IS NULL)))
        ORDER BY c.dueAt, c.id""")
    fun dueQuestions(now: Long): Flow<List<QuestionRow>>

    /** Answers from `since` on. A card binned after its answer ("Not this one") still counts, so the day asks no more for it. */
    @Query("""
        SELECT c.subjectId, r.at FROM study_review r JOIN study_card c ON c.id = r.cardId
        WHERE r.deletedAt IS NULL AND r.at >= :since ORDER BY r.at""")
    fun answers(since: Long): Flow<List<AnswerRow>>

    /** Today's questions at `now`, chosen and in the order they come. */
    fun today(now: Long, zone: ZoneId): Flow<List<QuestionRow>> =
        combine(dueQuestions(now), answers(now - 28 * DAY_MS)) { cards, answers -> pickToday(cards, answers, now, zone) }
}

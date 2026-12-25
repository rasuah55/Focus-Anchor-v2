package dev.oneapp.core.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * One class per table. Rules for all of them:
 * - id: a random UUID (Ids.new()), or a fixed one made from an outside key when the same thing must not be added twice.
 * - Instants are epoch milliseconds (Long). Days are "YYYY-MM-DD", times of day "HH:mm", both local.
 * - rev: stamped by Store on every write; the desktop copy sends rows with a rev higher than the last one it confirmed.
 * - deletedAt: set = in the bin, hidden everywhere, brought back by undo for 30 days, then removed for good.
 */
interface KeptRow { val id: String; val rev: Long; val deletedAt: Long? }

@Serializable @Entity(tableName = "note", indices = [Index("createdAt"), Index(value = ["outsideKey"], unique = true), Index("aboutId")])
data class Note(
    @PrimaryKey override val id: String,
    val text: String,                               // word for word, light Markdown, never rewritten by the app
    val title: String? = null,                      // from Keep, or the first line when it reads like a title
    val summary: String? = null,                    // sits beside the note, never in its place
    val origin: NoteOrigin = NoteOrigin.TYPED,
    val updateKind: UpdateKind = UpdateKind.NONE,
    val filing: Filing = Filing.WAITING,
    val filingWhy: String? = null,                  // "Mentions Photo book"
    val tags: List<String> = emptyList(),           // came with imported notes; never worked out again
    val sensitive: Boolean = false,
    val aboutKind: Kind? = null, val aboutId: String? = null,   // set when this is my own line on something else
    val outsideKey: String? = null,                 // "keep:<id>", "fa:<uid>", "desk:<sha>"; importing twice adds nothing
    val createdAt: Long, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "photo", indices = [Index("noteId"), Index("sha")])
data class Photo(
    @PrimaryKey override val id: String, val noteId: String,
    val sha: String, val ext: String,               // file: photos/<sha>.<ext>; the same picture is stored once
    val position: Int = 0, val width: Int = 0, val height: Int = 0, val bytes: Long = 0,
    val words: String? = null, val wordsState: JobState = JobState.WAITING,   // text read on the phone
    val createdAt: Long, override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "page", indices = [Index(value = ["canonicalUrl"], unique = true)])
data class Page(
    @PrimaryKey override val id: String, val url: String, val canonicalUrl: String,
    val title: String? = null, val site: String? = null, val author: String? = null, val publishedAt: Long? = null,
    val text: String? = null, val state: PageState = PageState.WAITING, val why: String? = null, val fetchedAt: Long? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "link", indices = [Index(value = ["fromId", "toId", "role"], unique = true), Index("toId"), Index("state")])
data class Link(
    @PrimaryKey override val id: String,
    val fromKind: Kind, val fromId: String, val toKind: Kind, val toId: String, val role: LinkRole,
    val state: LinkState = LinkState.ACTIVE, val why: String? = null, val score: Double? = null, val by: By = By.APP,
    val createdAt: Long, val decidedAt: Long? = null, override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "project", indices = [Index("state"), Index(value = ["outsideKey"], unique = true)])
data class Project(
    @PrimaryKey override val id: String, val title: String,
    val purpose: String? = null,                    // what it is for, in a line; optional
    val names: List<String> = emptyList(),          // other names I use for it; helps filing
    val field: String? = null,                      // subject area, for ideas for posts
    val state: ProjectState = ProjectState.ACTIVE, val stateSince: Long,
    val lastWorkAt: Long,                           // last real work: something added, finished, decided or timed. Opening it does not count
    val nextStep: String? = null, val nextStepAt: Long? = null,   // only what I wrote; a guess is never stored here
    val autoTasks: Boolean = false, val sensitive: Boolean = false, val repoUrl: String? = null, val endReason: String? = null,
    val outsideKey: String? = null, val createdAt: Long, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "project_change", indices = [Index("projectId")])
data class ProjectChange(
    @PrimaryKey override val id: String, val projectId: String, val what: ChangeKind,
    val before: String? = null, val after: String? = null, val reason: String? = null, val at: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "decision", indices = [Index("projectId")])
data class Decision(
    @PrimaryKey override val id: String, val projectId: String, val choice: String,
    val rejected: List<String> = emptyList(), val reason: String? = null,
    val leansOn: List<String> = emptyList(),        // names or links of tools and sources it relies on; watched while the project sleeps
    val noteId: String? = null, val state: DecisionState = DecisionState.STANDS, val replacedById: String? = null,
    val decidedAt: Long, override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "task", indices = [Index("projectId"), Index("state"), Index("parentId")])
data class Task(
    @PrimaryKey override val id: String, val text: String, val projectId: String? = null, val parentId: String? = null, val position: Int = 0,
    val state: TaskState = TaskState.OPEN, val doOn: String? = null, val dueOn: String? = null, val dueAt: String? = null,   // dueOn = a fixed deadline
    val minutes: Int? = null, val energy: Energy? = null, val repeat: Repeat = Repeat.NONE,
    val putOff: Int = 0,                            // times doOn was moved later
    val by: By = By.ME, val fromKind: Kind? = null, val fromId: String? = null,   // the note or opportunity it came from
    val startedAt: Long? = null, val doneAt: Long? = null, val createdAt: Long, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "timer", indices = [Index("state"), Index("fireAt")])
data class Timer(
    @PrimaryKey override val id: String, val kind: TimerKind, val label: String,
    val targetKind: Kind? = null, val targetId: String? = null, val projectId: String? = null,
    val state: TimerState = TimerState.WAITING, val startedAt: Long? = null, val fireAt: Long? = null,
    val lengthMs: Long? = null, val leftMs: Long? = null,   // leftMs only while paused; for WORK it holds the time counted so far
    val by: By = By.ME, val createdAt: Long, override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "time_entry", indices = [Index("projectId"), Index("day")])
data class TimeEntry(
    @PrimaryKey override val id: String, val projectId: String, val taskId: String? = null, val timerId: String? = null,
    val day: String, val minutes: Int, val note: String? = null, val byHand: Boolean = false, val createdAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "goal")
data class Goal(
    @PrimaryKey override val id: String, val title: String, val why: String? = null, val targetOn: String? = null,
    val state: GoalState = GoalState.ACTIVE, val outsideKey: String? = null, val createdAt: Long, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "milestone", indices = [Index("goalId")])
data class Milestone(
    @PrimaryKey override val id: String, val goalId: String, val title: String, val position: Int = 0, val doneAt: Long? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "habit")
data class Habit(
    @PrimaryKey override val id: String, val title: String, val times: Int = 4, val windowDays: Int = 7,
    val remindAt: String? = null, val outsideKey: String? = null, val createdOn: String,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** id = "<habitId>:<day>". A row exists only for a day it was done. */
@Serializable @Entity(tableName = "habit_day", indices = [Index("habitId")])
data class HabitDay(@PrimaryKey override val id: String, val habitId: String, val day: String,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "habit_break", indices = [Index("habitId")])
data class HabitBreak(@PrimaryKey override val id: String, val habitId: String, val fromDay: String, val untilDay: String,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "study_subject")
data class StudySubject(
    @PrimaryKey override val id: String, val title: String, val forKind: Kind? = null, val forId: String? = null,   // project, goal or topic it belongs to
    val on: Boolean = true, val remindAt: String? = null, val perDay: Int = 3, val createdAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** stability, difficulty and dueAt are FSRS state. */
@Serializable @Entity(tableName = "study_card", indices = [Index("subjectId"), Index("dueAt")])
data class StudyCard(
    @PrimaryKey override val id: String, val subjectId: String, val question: String, val answer: String,
    val choices: List<String> = emptyList(), val explain: String? = null,
    val fromKind: Kind? = null, val fromId: String? = null, val quote: String? = null,   // the note or finding it was made from
    val state: CardState = CardState.NEW, val stability: Double = 0.0, val difficulty: Double = 0.0,
    val dueAt: Long, val lastReviewAt: Long? = null, val reps: Int = 0, val lapses: Int = 0, val by: WroteBy = WroteBy.RULES,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** rating: 1 forgot, 2 hard, 3 good, 4 easy. */
@Serializable @Entity(tableName = "study_review", indices = [Index("cardId"), Index("at")])
data class StudyReview(@PrimaryKey override val id: String, val cardId: String, val at: Long, val rating: Int, val ms: Long = 0,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "topic", indices = [Index("state"), Index("nextCheckAt"), Index("parentId")])
data class Topic(
    @PrimaryKey override val id: String, val kind: TopicKind, val title: String,
    val sentence: String,                           // what I typed
    val plan: TopicPlan = TopicPlan(), val parentId: String? = null,
    val state: TopicState = TopicState.PLANNED, val stateWhy: String? = null, val stateBy: By = By.ME, val stateSince: Long,
    val resumeOn: String? = null, val everyDays: Double = 2.0, val sensitive: Boolean = false,
    val lastCheckedAt: Long? = null, val lastFoundAt: Long? = null, val nextCheckAt: Long? = null, val lastDigAt: Long? = null,
    val preset: String? = null, val createdAt: Long, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "source", indices = [Index(value = ["address"], unique = true), Index("state")])
data class Source(
    @PrimaryKey override val id: String, val kind: SourceKind, val title: String,
    val address: String,                            // feed link, list address, mail sender or bare domain; unique
    val home: String? = null, val language: String = "en",
    val trust: Int = 1, val trustWhy: String = "Not judged yet", val trustBy: By = By.APP, val myRule: SourceRule = SourceRule.NONE,
    val stateRun: Boolean = false, val paidBy: String? = null,   // who owns or funds it, when that matters
    val picked: Boolean = false,                    // I chose it, so everything new from it is listed
    val state: SourceState = SourceState.ACTIVE, val everyMinutes: Int = 360, val nextCheckAt: Long? = null,
    val etag: String? = null, val lastModified: String? = null, val lastCheckedAt: Long? = null, val lastOkAt: Long? = null, val lastNewAt: Long? = null,
    val fails: Int = 0, val lastError: String? = null, val preset: String? = null,
    val confirmUrl: String? = null,                 // a newsletter's "confirm" link, kept until I tap it
    val createdAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** Everything a feed or a search returned, before it is judged. Local only: not in backups. DROPPED rows are listed on the topic for 31 days. */
@Serializable @Entity(tableName = "item", indices = [Index("canonicalUrl"), Index("sourceId"), Index("topicId"), Index("seenAt")])
data class Item(
    @PrimaryKey val id: String, val sourceId: String? = null, val topicId: String? = null, val url: String, val canonicalUrl: String,
    val title: String, val summary: String? = null, val author: String? = null, val publishedAt: Long? = null, val seenAt: Long,
    val seconds: Int? = null, val transcriptUrl: String? = null, val language: String = "en", val points: Int? = null, val comments: Int? = null,
    val state: ItemState = ItemState.NEW, val dropWhy: DropReason? = null, val findingId: String? = null)

@Serializable @Entity(tableName = "finding", indices = [Index("topicId"), Index("foundAt"), Index("state"), Index("deadline")])
data class Finding(
    @PrimaryKey override val id: String, val kind: FindingKind, val title: String,
    val what: String,                               // what happened, one or two sentences: the closed card
    val whyMe: String? = null,                      // why it matters to me
    val unclear: String? = null,                    // what is still unclear, or null
    val body: String = "",                          // the full version, Markdown
    val facts: List<Fact> = emptyList(), val keep: KeyFacts = KeyFacts(),
    val topicId: String? = null, val url: String? = null, val publishedAt: Long? = null, val foundAt: Long, val deadline: String? = null,
    val language: String = "en", val seconds: Int? = null, val worthTime: String? = null,   // for videos and episodes
    val trust: Int = 1, val confirms: Int = 1,      // confirms = independent sources, the first one included
    val importance: Double = 0.0, val relevance: Double = 0.0, val by: WroteBy = WroteBy.RULES,
    val state: FindingState = FindingState.NEW, val form: Form = Form.FULL, val shown: Int = 0, val lastShownAt: Long? = null,
    val openedAt: Long? = null, val cameBack: Int = 0, val reportedAt: Long? = null, val outsideKey: String? = null,
    val aiWeight: Double = 0.0,                     // how far AI moved the importance, -0.15 to 0.15; weighing it again keeps this
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "finding_source", indices = [Index("findingId"), Index("canonicalUrl")])
data class FindingSource(
    @PrimaryKey override val id: String, val findingId: String, val position: Int, val sourceId: String? = null,
    val url: String, val canonicalUrl: String, val title: String, val site: String, val publishedAt: Long? = null,
    val role: SourceRole = SourceRole.MAIN, val trust: Int = 1, val trustWhy: String = "", val paywall: Boolean = false, val excerpt: String = "",
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** id = the finding's id. */
@Serializable @Entity(tableName = "opportunity", indices = [Index("state"), Index("deadline")])
data class Opportunity(
    @PrimaryKey override val id: String, val oppKind: OppKind, val organiser: String? = null, val where: String? = null, val remote: Boolean? = null,
    val pay: String? = null, val payInr: String? = null, val cost: String? = null, val costInr: String? = null,   // as shown: "USD 500 a month", "about ₹42,000 a month"
    val deadline: String? = null, val deadlineWords: String? = null, val startsOn: String? = null, val endsOn: String? = null,
    val startsAt: String? = null,                     // "HH:mm" of the start, in my own time
    val conditions: List<Condition> = emptyList(), val needs: List<Need> = emptyList(), val unknown: List<String> = emptyList(),
    val fit: Double = 0.0, val state: OppState = OppState.NEW, val checkedOpenAt: Long? = null, val outsideKey: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "profile_fact")
data class ProfileFact(
    @PrimaryKey override val id: String, val key: String, val label: String, val value: String, val words: List<String> = emptyList(),
    val state: FactState = FactState.ACTIVE, val noteId: String? = null, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** id = the day for DAILY, "back-<day>" for CATCH_UP. */
@Serializable @Entity(tableName = "digest")
data class Digest(
    @PrimaryKey override val id: String, val kind: DigestKind, val day: String, val builtAt: Long, val openedAt: Long? = null,
    val standing: String, val notice: String? = null, val parts: List<DigestPart> = emptyList(),
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "post_idea", indices = [Index("state")])
data class PostIdea(
    @PrimaryKey override val id: String, val point: String, val whyNow: String, val missing: String? = null,
    val fits: List<PostFit> = emptyList(), val urgency: Urgency = Urgency.ANY_TIME, val toWait: String? = null,
    val fields: List<String> = emptyList(), val subject: String, val state: PostIdeaState = PostIdeaState.NEW, val noteId: String? = null,
    val by: WroteBy = WroteBy.RULES, val createdAt: Long, val decidedAt: Long? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "post_place")
data class PostPlace(
    @PrimaryKey override val id: String, val name: String, val format: String, val account: String? = null, val subjects: List<String> = emptyList(),
    val shape: String, val needs: List<String> = emptyList(), val position: Int = 0, val on: Boolean = true,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "signal", indices = [Index("at"), Index("topicId")])
data class Signal(
    @PrimaryKey override val id: String, val at: Long, val kind: SignalKind, val itemKind: Kind, val itemId: String,
    val topicId: String? = null, val sourceId: String? = null, val digestId: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** What the app thinks I care about. id = "topic:<id>", "source:<id>", "kind:<FindingKind>" or "word:<word>". weight runs from -1 to 1. */
@Serializable @Entity(tableName = "taste")
data class Taste(
    @PrimaryKey override val id: String, val label: String, val weight: Double, val evidence: Int, val by: By = By.APP, val updatedAt: Long,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** Something that waits for a yes. action = an Action as JSON, run when I say yes. */
@Serializable @Entity(tableName = "ask", indices = [Index("state")])
data class Ask(
    @PrimaryKey override val id: String, val kind: AskKind, val title: String, val why: String, val action: String,
    val aboutKind: Kind? = null, val aboutId: String? = null, val heldBy: String? = null,   // the sleeping project it waits in
    val state: AskState = AskState.WAITING, val createdAt: Long, val fadesAt: Long, val decidedAt: Long? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "log", indices = [Index("at"), Index("aboutId")])
data class LogEntry(
    @PrimaryKey override val id: String, val at: Long, val by: By, val did: String, val why: String? = null, val action: String,
    val undo: Undo = Undo.CAN, val undoneAt: Long? = null, val aboutKind: Kind? = null, val aboutId: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** One row changed by a log entry, as JSON before and after. before = null: the row was new. */
@Serializable @Entity(tableName = "log_change", indices = [Index("logId"), Index("rowId")])
data class LogChange(@PrimaryKey override val id: String, val logId: String, val position: Int, val table: String, val rowId: String,
    val before: String? = null, val after: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "chat_turn", indices = [Index("askedAt")])
data class ChatTurn(
    @PrimaryKey override val id: String, val askedAt: Long, val question: String, val answer: String,
    val sources: List<AnswerSource> = emptyList(), val logIds: List<String> = emptyList(), val aboutKind: Kind? = null, val aboutId: String? = null,
    val by: WroteBy = WroteBy.RULES, val inr: Double = 0.0, val noteId: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

@Serializable @Entity(tableName = "spend", indices = [Index("month")])
data class Spend(@PrimaryKey override val id: String, val at: Long, val month: String, val service: String, val job: String,
    val units: Int, val usd: Double, val inr: Double, val refId: String? = null,
    override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** id = the setting's key. value = JSON. Keys for services are never stored here. */
@Serializable @Entity(tableName = "setting")
data class SettingRow(@PrimaryKey override val id: String, val value: String, override val rev: Long = 0, override val deletedAt: Long? = null) : KeptRow

/** Local only: what ran, and how it went. */
@Serializable @Entity(tableName = "run", indices = [Index("startedAt"), Index("topicId")])
data class Run(@PrimaryKey val id: String, val kind: RunKind, val topicId: String? = null, val day: String, val startedAt: Long, val finishedAt: Long? = null,
    val state: RunState = RunState.RUNNING, val step: String? = null, val found: Int = 0, val kept: Int = 0, val inr: Double = 0.0, val error: String? = null)

/** Local only: health of one part, such as "backup", "desktop", "ai", "search:exa". */
@Serializable @Entity(tableName = "status")
data class Status(@PrimaryKey val id: String, val ok: Boolean, val at: Long, val lastOkAt: Long? = null, val detail: String? = null, val fails: Int = 0)

/** Local only: numbers that only go up. "rev" = the last rev given out; "desktop.sent" and "desktop.confirmed" = how far the copy is. */
@Entity(tableName = "counter")
data class Counter(@PrimaryKey val id: String, val value: Long)

/** Local only, rebuilt when needed: one line per findable thing. */
@Entity(tableName = "search_entry", indices = [Index(value = ["kind", "refId"], unique = true)])
data class SearchEntry(@PrimaryKey(autoGenerate = true) val rowid: Long = 0, val kind: Kind, val refId: String, val title: String, val body: String, val at: Long)

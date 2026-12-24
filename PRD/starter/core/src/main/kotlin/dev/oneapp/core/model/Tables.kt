package dev.oneapp.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** The one JSON style for rows and actions: in the log, in backups and in the desktop copy. Unknown fields are skipped, so older and newer files open. */
val RowJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * A table whose rows are kept: backed up, copied to the desktop, and taken back through the log.
 * machine = the fields background work may change without a log line (Store.quiet). Null = every field: the table holds the app's own work, not my words.
 */
class Table<T : KeptRow>(val name: String, val serializer: KSerializer<T>, val machine: Set<String>?, val stamp: (T, Long, Long?) -> T) {
    fun toJson(row: T): JsonObject = RowJson.encodeToJsonElement(serializer, row) as JsonObject
    fun fromJson(json: JsonObject): T = RowJson.decodeFromJsonElement(serializer, json)
}

object Tables {
    val note = Table("note", Note.serializer(), setOf("summary")) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val photo = Table("photo", Photo.serializer(), setOf("words", "wordsState", "width", "height", "bytes")) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val page = Table("page", Page.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val link = Table("link", Link.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val project = Table("project", Project.serializer(), setOf("lastWorkAt")) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val projectChange = Table("project_change", ProjectChange.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val decision = Table("decision", Decision.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val task = Table("task", Task.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val timer = Table("timer", Timer.serializer(), setOf("state", "startedAt", "fireAt", "leftMs")) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val timeEntry = Table("time_entry", TimeEntry.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val goal = Table("goal", Goal.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val milestone = Table("milestone", Milestone.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val habit = Table("habit", Habit.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val habitDay = Table("habit_day", HabitDay.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val habitBreak = Table("habit_break", HabitBreak.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val studySubject = Table("study_subject", StudySubject.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val studyCard = Table("study_card", StudyCard.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val studyReview = Table("study_review", StudyReview.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val topic = Table("topic", Topic.serializer(), setOf("lastCheckedAt", "lastFoundAt", "nextCheckAt", "lastDigAt", "everyDays")) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val source = Table("source", Source.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val finding = Table("finding", Finding.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val findingSource = Table("finding_source", FindingSource.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val opportunity = Table("opportunity", Opportunity.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val profileFact = Table("profile_fact", ProfileFact.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val digest = Table("digest", Digest.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val postIdea = Table("post_idea", PostIdea.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val postPlace = Table("post_place", PostPlace.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val signal = Table("signal", Signal.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val taste = Table("taste", Taste.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val ask = Table("ask", Ask.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val log = Table("log", LogEntry.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val logChange = Table("log_change", LogChange.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val chatTurn = Table("chat_turn", ChatTurn.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val spend = Table("spend", Spend.serializer(), null) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }
    val setting = Table("setting", SettingRow.serializer(), emptySet()) { r, rev, gone -> r.copy(rev = rev, deletedAt = gone) }

    val all: List<Table<out KeptRow>> = listOf(note, photo, page, link, project, projectChange, decision, task, timer, timeEntry, goal, milestone, habit, habitDay, habitBreak, studySubject, studyCard, studyReview, topic, source, finding, findingSource, opportunity, profileFact, digest, postIdea, postPlace, signal, taste, ask, log, logChange, chatTurn, spend, setting)
    fun named(name: String): Table<out KeptRow>? = all.firstOrNull { it.name == name }

    fun of(kind: Kind): Table<out KeptRow> = when (kind) {
        Kind.NOTE -> note
        Kind.PHOTO -> photo
        Kind.PAGE -> page
        Kind.PROJECT -> project
        Kind.DECISION -> decision
        Kind.TASK -> task
        Kind.TIMER -> timer
        Kind.TIME_ENTRY -> timeEntry
        Kind.GOAL -> goal
        Kind.MILESTONE -> milestone
        Kind.HABIT -> habit
        Kind.STUDY_SUBJECT -> studySubject
        Kind.STUDY_CARD -> studyCard
        Kind.TOPIC -> topic
        Kind.SOURCE -> source
        Kind.FINDING -> finding
        Kind.DIGEST -> digest
        Kind.POST_IDEA -> postIdea
        Kind.POST_PLACE -> postPlace
        Kind.PROFILE_FACT -> profileFact
        Kind.CHAT_TURN -> chatTurn
        Kind.ASK -> ask
        Kind.SETTING -> setting
        Kind.LOG -> log
    }
}

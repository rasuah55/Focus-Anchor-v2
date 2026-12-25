package dev.oneapp.core.notes

import dev.oneapp.core.Ids
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Base64

/** What a FocusAnchor backup holds besides its notes, as rows. What no row can hold is kept in a note. */
class Rest(
    val habits: List<Habit>, val habitDays: List<HabitDay>, val habitBreaks: List<HabitBreak>,
    val goals: List<Goal>, val milestones: List<Milestone>,
    val topics: List<Topic>, val findings: List<Finding>, val sources: List<FindingSource>,
    val studySubjects: List<StudySubject>, val attachments: List<Attachment>,
    val notes: List<Incoming>, val apart: Apart)

/** Projects, their goal links, tasks and time. These wait for a yes. */
class Apart(val projects: List<Project>, val links: List<Link>, val tasks: List<Task>, val times: List<TimeEntry>, val notes: List<Incoming>)

/** A file of the backup, by its name. bytes is null when its data is not valid base64. */
class Attachment(val name: String, val mime: String?, val bytes: ByteArray?, val createdAt: Long?)

/** Reads the rows of a FocusAnchor backup (backup_version 2). A row whose link points at a missing record gets no link. */
object AnchorRest {
    private val ZONE = ZoneId.of("Asia/Kolkata")
    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    /** A file that is not a version 2 backup, or is broken, gives nothing. */
    fun rest(json: String, now: Long): Rest = rest(runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull(), now)

    /** The same from a file that is parsed already. */
    fun rest(root: JsonObject?, now: Long): Rest {
        if (root == null || (root["backup_version"] as? JsonPrimitive)?.intOrNull != 2) return Reading(JsonObject(emptyMap()), now).all()
        return Reading(root, now).all()
    }

    private class Reading(private val root: JsonObject, private val now: Long) {
        private val projectKeys = keys("projects")
        private val goalKeys = keys("goals")
        private val taskKeys = keys("tasks")
        private val interestKeys = keys("interests")
        private val vaultUids = records("vault_notes").filter { !it.second.bool("deleted") }.mapNotNull { it.second.text("uid") }.toSet()
        private val areaNames: Map<String, String?> = records("domains").associate { (k, o) -> k to o.text("name") }

        private val habits = mutableListOf<Habit>()
        private val habitDays = mutableListOf<HabitDay>()
        private val habitBreaks = mutableListOf<HabitBreak>()
        private val goals = mutableListOf<Goal>()
        private val milestones = mutableListOf<Milestone>()
        private val topics = mutableListOf<Topic>()
        private val findings = mutableListOf<Finding>()
        private val sources = mutableListOf<FindingSource>()
        private val studySubjects = mutableListOf<StudySubject>()
        private val attachments = mutableListOf<Attachment>()
        private val notes = mutableListOf<Incoming>()
        private val projects = mutableListOf<Project>()
        private val links = mutableListOf<Link>()
        private val tasks = mutableListOf<Task>()
        private val times = mutableListOf<TimeEntry>()
        private val apartNotes = mutableListOf<Incoming>()

        fun all(): Rest {
            readHabits(); readGoals(); readInterests(); readDevelopments(); readStudy(); readAreasAndAlerts()
            readMeta(); readProjects(); readTasks(); readActivity(); readAttachments()
            return Rest(habits, habitDays, habitBreaks, goals, milestones, topics, findings, sources, studySubjects, attachments,
                notes, Apart(projects, links, tasks, times, apartNotes))
        }

        private fun readHabits() {
            for ((key, o) in records("habits")) {
                val used = mutableSetOf("id", "title", "target_reps", "window_days")
                val logs = o.strings("logs")
                val ranges = o.array("pause_ranges")
                // The good days and breaks come in; a list with a bad entry is also kept whole in the note.
                if (logs != null && logs.all { DAY.matches(it) }) used += "logs"
                if (ranges != null && ranges.all { (it as? JsonObject)?.range() != null }) used += "pause_ranges"
                val habitId = fa("habits", key)
                val dayList = logs.orEmpty().filter { DAY.matches(it) }.distinct().sorted()
                val breaks = ranges.orEmpty().mapIndexedNotNull { i, r -> (r as? JsonObject)?.range()?.let { it to i } }
                val earliest = (dayList + breaks.map { it.first.first }).minOrNull() ?: day(now)
                habits += Habit(id = habitId, title = o.text("title") ?: "", times = o.int("target_reps") ?: 4,
                    windowDays = o.int("window_days") ?: 7, createdOn = earliest)
                dayList.forEach { habitDays += HabitDay(id = "$habitId:$it", habitId = habitId, day = it) }
                breaks.forEach { (r, i) ->
                    habitBreaks += HabitBreak(id = fa("habit_breaks", "$key|$i"), habitId = habitId, fromDay = r.first, untilDay = r.second)
                }
                keep(notes, "habits", key, o.text("title"), null, leftover(o, used))
            }
        }

        private fun readGoals() {
            for ((key, o) in records("goals")) {
                val used = mutableSetOf("id", "title", "target_date", "milestones")
                if (o.text("status") != "dream") used += "status"
                val gid = fa("goals", key)
                goals += Goal(id = gid, title = o.text("title") ?: "", targetOn = o.text("target_date"), state = when (o.text("status")) {
                    "achieved" -> GoalState.REACHED
                    "archived" -> GoalState.DROPPED
                    else -> GoalState.ACTIVE
                }, createdAt = now, updatedAt = o.date("last_touched_at", used) ?: now)
                // A milestone with no title has nothing to keep. A done one has no time in the file, so it gets the import time.
                o.array("milestones").orEmpty().mapNotNull { (it as? JsonObject)?.let { m -> m.text("title")?.let { t -> m to t } } }
                    .forEachIndexed { i, (m, title) ->
                        milestones += Milestone(id = fa("milestones", m.text("id") ?: "$key#$i"), goalId = gid, title = title, position = i,
                            doneAt = if (m.bool("done")) now else null)
                    }
                keep(notes, "goals", key, o.text("title"), null, leftover(o, used))
            }
        }

        private fun readInterests() {
            for ((key, o) in records("interests")) {
                val used = mutableSetOf("id", "name", "description")
                val created = o.date("created_at", used) ?: now
                topics += Topic(id = fa("interests", key), kind = TopicKind.INTEREST, title = o.text("name") ?: "",
                    sentence = o.text("description") ?: "", state = TopicState.PAUSED, stateWhy = "From FocusAnchor",
                    stateSince = now, createdAt = created, updatedAt = o.date("updated_at", used) ?: created)
                keep(notes, "interests", key, o.text("name"), null, leftover(o, used))
            }
        }

        private fun readDevelopments() {
            for ((key, o) in records("developments")) {
                val used = mutableSetOf("id", "title", "summary")
                val interest = o.text("interest_id")?.takeIf { it in interestKeys }?.let { fa("interests", it) }
                if (interest != null) used += "interest_id"
                val urls = o.strings("source_urls") ?: emptyList()
                if (o.strings("source_urls") != null || !o.has("source_urls")) used += "source_urls"
                val fid = fa("developments", key)
                val title = o.text("title") ?: ""
                val summary = o.text("summary")
                findings += Finding(id = fid, kind = FindingKind.NEWS, title = title, what = summary ?: title, body = summary.orEmpty(),
                    topicId = interest, url = urls.firstOrNull(), publishedAt = o.date("published_at", used),
                    foundAt = o.date("found_at", used) ?: now, state = FindingState.READ, form = Form.RESTED, by = WroteBy.AI)
                urls.forEachIndexed { i, u ->
                    sources += FindingSource(id = fa("developments", "$key|source|$i"), findingId = fid, position = i, url = u,
                        canonicalUrl = Urls.canonical(u), title = u, site = Urls.site(u),
                        role = if (i == 0) SourceRole.MAIN else SourceRole.CONFIRMS)
                }
                keep(notes, "developments", key, o.text("title"), null, leftover(o, used))
            }
        }

        private fun readStudy() {
            val study = root["meta"]?.obj()?.get("focus_anchor_study_state_v1")?.obj() ?: return
            keep(notes, "study", "state", "FocusAnchor study", null, leftover(study, emptySet()))
            for ((key, s) in study["subjects"]?.obj()?.entries.orEmpty().mapNotNull { (k, v) -> v.obj()?.let { k to it } }) {
                val project = s.text("project_id")?.takeIf { it in projectKeys }
                studySubjects += StudySubject(id = fa("study_subjects", key), title = s.text("subject") ?: "",
                    forKind = project?.let { Kind.PROJECT }, forId = project?.let { fa("projects", it) },
                    on = false, createdAt = millis(s.text("approved_at")) ?: now)
            }
        }

        private fun readAreasAndAlerts() {
            for ((key, o) in records("domains")) keep(notes, "domains", key, o.text("name"), null, leftover(o, setOf("id", "name")))
            for (group in listOf("alerts", "events")) {
                for ((key, o) in records(group)) keep(notes, group, key, null, null, leftover(o, setOf("id")))
            }
        }

        /** What the old app kept that has no table here: tag names, research instructions, the thinking document and what I wrote in its chats. */
        private fun readMeta() {
            val meta = root["meta"]?.obj() ?: JsonObject(emptyMap())
            val tags = listOfNotNull(root["tag_registry"], meta["vault_tag_registry"], meta["vault_approved_tags"])
                .flatMap { (it as? JsonArray).orEmpty() }.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.distinct()
            keep(notes, "meta", "tags", "FocusAnchor tags", tags.joinToString("\n") { "- $it" }, null)
            keep(notes, "meta", "instructions", "FocusAnchor research instructions", meta.text("focus_anchor_intel_instructions_v1"), null)
            val thinking = meta["focus_anchor_pkm_thinking_doc_v1"]?.obj()
            keep(notes, "meta", "thinking", "FocusAnchor thinking document", null,
                thinking?.let { leftover(it, setOf("updatedAt", "lastCleanedAt")) })
            for ((i, t) in (root["chat_threads"] as? JsonArray).orEmpty().withIndex()) {
                val o = t as? JsonObject ?: continue
                val mine = o.array("messages").orEmpty().mapNotNull { (it as? JsonObject)?.takeIf { m -> m.text("role") == "user" }?.text("text") }
                keep(notes, "chat_threads", o.text("id") ?: "#$i", "FocusAnchor chat: ${o.text("title") ?: "untitled"}", mine.joinToString("\n\n"), null)
            }
        }

        private fun readProjects() {
            for ((key, o) in records("projects")) {
                val used = mutableSetOf("id", "title")
                val area = o.text("domain_id")?.let { areaNames[it] }
                if (area != null) used += "domain_id"
                val goal = o.text("goal_id")?.takeIf { it in goalKeys }
                if (goal != null) used += "goal_id"
                val pid = fa("projects", key)
                projects += Project(id = pid, title = o.text("title") ?: "", field = area, state = when (o.text("status")) {
                    "done" -> ProjectState.FINISHED
                    "archived" -> ProjectState.DROPPED
                    else -> ProjectState.ASLEEP
                }, stateSince = now, lastWorkAt = o.date("last_activity_at", used) ?: now, createdAt = now, updatedAt = now)
                if (goal != null) links += Link(id = fa("project_goal", key), fromKind = Kind.PROJECT, fromId = pid,
                    toKind = Kind.GOAL, toId = fa("goals", goal), role = LinkRole.UNDER, by = By.ME, createdAt = now)
                keep(apartNotes, "projects", key, o.text("title"), null, leftover(o, used))
            }
        }

        private fun readTasks() {
            for ((key, o) in records("tasks")) {
                val used = mutableSetOf("id", "title", "do_date", "due_date", "is_started", "delay_count",
                    "created_at", "last_touched_at", "completed_at", "notes_md")
                val state = when {
                    o.text("state") == "done" -> TaskState.DONE
                    o.text("state") == "archived" -> TaskState.DROPPED
                    o.bool("is_started") -> TaskState.STARTED
                    else -> TaskState.OPEN
                }
                if (state == TaskState.DONE || state == TaskState.DROPPED) used += "state"
                val energy = when (o.text("energy")) { "low" -> Energy.LOW; "med" -> Energy.MEDIUM; "high" -> Energy.HIGH; else -> null }
                if (energy != null) used += "energy"
                val repeat = when (o.text("recurrence_rule")) {
                    "none" -> Repeat.NONE; "daily" -> Repeat.DAILY; "weekly" -> Repeat.WEEKLY; "monthly" -> Repeat.MONTHLY; else -> null
                }
                if (repeat != null) used += "recurrence_rule"
                val project = o.text("project_id")?.takeIf { it in projectKeys }?.let { fa("projects", it) }
                if (project != null) used += "project_id"
                val parent = o.text("parent_task_id")?.takeIf { it in taskKeys }?.let { fa("tasks", it) }
                if (parent != null) used += "parent_task_id"
                val uid = o.text("note_uid")
                val fromNote = uid?.takeIf { it in vaultUids }?.let { Ids.from(AnchorReader.key(it)) }
                if (fromNote != null) used += "note_uid"
                val minutes = o.int("duration_mins")
                if (minutes != null) used += "duration_mins"
                val created = o.date("created_at", used) ?: now
                tasks += Task(id = fa("tasks", key), text = o.text("title") ?: "", projectId = project, parentId = parent,
                    state = state, doOn = o.text("do_date"), dueOn = o.text("due_date"), minutes = minutes, energy = energy,
                    repeat = repeat ?: Repeat.NONE, putOff = o.int("delay_count") ?: 0, by = By.ME,
                    fromKind = fromNote?.let { Kind.NOTE }, fromId = fromNote, doneAt = o.date("completed_at", used),
                    createdAt = created, updatedAt = o.date("last_touched_at", used) ?: created)
                keep(apartNotes, "tasks", key, o.text("title"), o.text("notes_md"), leftover(o, used))
            }
        }

        /** Focus sessions that name a live project become time; every other entry, and any that cannot, is kept in one note. */
        private fun readActivity() {
            val history = mutableListOf<String>()
            for ((i, e) in (root["activity_log"] as? JsonArray).orEmpty().withIndex()) {
                val o = e as? JsonObject
                val at = o?.let { millis(it.text("at")) }
                val project = o?.text("project_id")?.takeIf { it in projectKeys }
                val minutes = o?.int("minutes")?.takeIf { it >= 0 }
                if (o != null && o.text("kind") == "focus_finished" && at != null && project != null && minutes != null) {
                    times += TimeEntry(id = fa("activity_log", "$i"), projectId = fa("projects", project),
                        taskId = o.text("task_id")?.takeIf { it in taskKeys }?.let { fa("tasks", it) }, day = day(at), minutes = minutes,
                        note = o.text("subject"), createdAt = at)
                } else {
                    history += "- $e"
                }
            }
            keep(apartNotes, "activity_log", "all", "FocusAnchor activity", history.joinToString("\n").ifEmpty { null }, null)
        }

        private fun readAttachments() {
            for ((i, a) in (root["attachments"] as? JsonArray).orEmpty().withIndex()) {
                val o = a as? JsonObject ?: continue
                val bytes = o.text("data")?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                attachments += Attachment(name = o.text("name") ?: "#$i", mime = o.text("mime_type"), bytes = bytes,
                    createdAt = millis(o.text("created_at")))
            }
        }

        private fun keep(into: MutableList<Incoming>, table: String, key: String, title: String?, body: String?, left: String?) {
            val text = listOfNotNull(body?.takeIf { it.isNotBlank() }, left).joinToString("\n\n")
            if (text.isEmpty()) return
            into += Incoming(key = "fa|$table|$key|note", title = title, text = text, createdAt = now, updatedAt = now, tags = emptyList(),
                summary = null, photos = emptyList(), projectId = null, origin = NoteOrigin.FOCUSANCHOR)
        }

        private fun fa(table: String, key: String): String = Ids.from("fa|$table|$key")
        private fun day(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZONE).toLocalDate().toString()

        private fun records(table: String): List<Pair<String, JsonObject>> =
            (root[table] as? JsonArray).orEmpty().mapIndexedNotNull { i, e ->
                (e as? JsonObject)?.takeIf { !it.bool("sample") }?.let { (it.text("id") ?: "#$i") to it }
            }

        private fun keys(table: String): Set<String> = records(table).map { it.first }.toSet()

        /** The fields no row took, as "- name: value" lines; null when there are none. */
        private fun leftover(o: JsonObject, used: Set<String>): String? {
            val lines = o.filter { (k, v) -> k !in used && k != "sample" && !k.startsWith("notion_") && !v.blank() }
                .map { (k, v) -> "- $k: ${(v as? JsonPrimitive)?.takeIf { it.isString }?.content ?: v}" }
            return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }

        private fun JsonElement.blank(): Boolean = when (this) {
            is JsonNull -> true
            is JsonPrimitive -> isString && content.isBlank()
            is JsonArray -> isEmpty()
            is JsonObject -> isEmpty()
            else -> false
        }

        private fun JsonElement.obj(): JsonObject? = this as? JsonObject
        private fun JsonObject.has(k: String): Boolean = this[k] != null
        private fun JsonObject.text(k: String): String? = ((this[k] as? JsonPrimitive)?.takeIf { it.isString })?.content?.trim()?.takeIf { it.isNotEmpty() }
        private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
        private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        private fun JsonObject.array(k: String): JsonArray? = this[k] as? JsonArray

        /** The strings of an array; null when the field is missing or holds anything else. */
        private fun JsonObject.strings(k: String): List<String>? =
            array(k)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content ?: return null }

        /** From and until, both as days; null when the pause is not that. */
        private fun JsonObject.range(): Pair<String, String>? {
            val from = text("from")?.takeIf { DAY.matches(it) } ?: return null
            val until = text("until")?.takeIf { DAY.matches(it) } ?: return null
            return from to until
        }

        /** A date the file wrote as text: an instant, a local time (India) or a day. A date that is read is no longer a leftover. */
        private fun JsonObject.date(k: String, used: MutableSet<String>): Long? = millis(text(k))?.also { used += k }

        private fun millis(s: String?): Long? {
            if (s == null) return null
            return runCatching { Instant.parse(s).toEpochMilli() }
                .recoverCatching { LocalDateTime.parse(s).atZone(ZONE).toInstant().toEpochMilli() }
                .recoverCatching { LocalDate.parse(s).atStartOfDay(ZONE).toInstant().toEpochMilli() }
                .getOrNull()
        }
    }
}

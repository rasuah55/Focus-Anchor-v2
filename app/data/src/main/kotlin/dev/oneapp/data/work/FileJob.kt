package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.Target
import dev.oneapp.core.notes.guess
import dev.oneapp.core.notes.noteKind
import dev.oneapp.core.notes.taskLines
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.TaskFromNote
import dev.oneapp.data.action.UpdateEffects
import dev.oneapp.data.query.Sensitivity

/**
 * Files a note that is WAITING (N1.3, N1.4). Rules first; AI only for a note the rules leave UNSURE or NOWHERE, or one of 120 words or more,
 * and never for an imported or sensitive note, or one going to a sensitive place. Tasks come before the filing, so a job that is killed
 * before it files the note simply does the tasks again, and TaskFromNote adds nothing twice.
 */
class FileJob(
    private val store: Store,
    private val runner: ActionRunner,
    private val ai: AiDesk,
    private val places: Places,
    private val sensitivity: Sensitivity,
    private val taskFromNote: TaskFromNote,
    private val updateEffects: UpdateEffects,
    private val settings: SettingsBook,
) {
    private val clock get() = store.clock

    /** What a note is filed under: its filing and the places, best first. */
    private class Pick(val filing: Filing, val targets: List<Target>) {
        fun ids(kind: Kind): List<String> = targets.filter { it.kind == kind }.map { it.id }
    }

    suspend fun run(noteId: String) {
        val note = store.get(Tables.note, noteId) ?: return
        if (note.filing != Filing.WAITING || takenBack(noteId)) return
        if (!filing()) return leave(note)
        val rows = places.all()
        val now = clock.now()
        val rules = guess(note.text, Urls.inText(note.text), rows.map { it.place }, now)
        val first = aboutPick(note) ?: Pick(rules.filing, rules.targets)

        val askAi = note.origin !in IMPORTED && !sensitivity.of(Kind.NOTE, note.id) && first.targets.none { sensitivity.of(it.kind, it.id) } &&
            (first.filing == Filing.UNSURE || first.filing == Filing.NOWHERE || wordCount(note.text) >= LONG_WORDS)

        var pick = first
        var why = first.targets.firstOrNull()?.why
        var kind = noteKind(note.text)
        var lines = if (note.origin in IMPORTED) emptyList() else taskLines(note.text)
        var decision: FoundDecision? = null
        if (askAi) {
            val shown = shown(rows)
            val read = ai.ask(Jobs.readNote, input(note, shown), GROUP)
            if (read != null) {
                read.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                    store.quiet { get(Tables.note, note.id)?.let { put(Tables.note, it.copy(summary = summary)) } }
                }
                val picked = read.places.distinct().filter { it in 1..shown.size }.map { shown[it - 1] }.take(MAX_TARGETS)
                if (picked.isNotEmpty() && (pick.filing == Filing.UNSURE || pick.filing == Filing.NOWHERE)) {
                    pick = Pick(if (read.sure) Filing.SURE else Filing.UNSURE, picked.map { Target(it.place.kind, it.place.id, 0.0, read.why) })
                    why = read.why
                }
                kind = read.kind
                // The AI hands back a line in its own spelling; the same words are one task.
                lines = (lines + read.tasks.map { it.text }).distinctBy { Words.all(it.replace(TODO, "")) }.take(MAX_TASK_LINES)
                decision = read.decision
            }
        }

        taskFromNote.run(note.id, lines)
        // Filing and what the note sets off are one: cut off between them, the note still waits and both are done again.
        updateEffects.together {
            // Looked at again: I may have filed it myself while the AI was thinking, and that stays.
            if (store.get(Tables.note, note.id)?.filing == Filing.WAITING) {
                runner.run(Action.FileNote(note.id, pick.ids(Kind.PROJECT), pick.ids(Kind.TOPIC), pick.filing, kind), By.APP, why)
            }
            updateEffects.applyUpdate(note.id, decision)
        }
        // A page that was read before the note was filed says as much as one that arrives later.
        lookAtPages(note.id)
    }

    /** A page's words arrived (N1.5): every note that has it and found no place of its own is looked at once more. */
    suspend fun pageArrived(pageId: String) {
        store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE toId = ? AND role = 'HAS_PAGE' AND state = 'ACTIVE' AND deletedAt IS NULL") {
            it.bindText(1, pageId)
        }).forEach { lookAtPages(it.fromId) }
    }

    /** An UNSURE or NOWHERE note that isn't filed by me, and whose filing I didn't undo, with the title and first words of its pages. */
    private suspend fun lookAtPages(noteId: String) {
        val note = store.get(Tables.note, noteId) ?: return
        if (note.filing !in OPEN || !filing() || takenBack(noteId)) return
        val pages = pagesOf(note)
        // Pages saved together are looked at together: one still to be tried for the first time is waited for.
        if (pages.any { it.state == PageState.WAITING && it.fetchedAt == null }) return
        val read = pages.mapNotNull { page -> page.text?.takeIf { it.isNotBlank() }?.let { page.title.orEmpty() to firstWords(it) } }
        if (read.isEmpty()) return

        val rows = places.all()
        val rules = guess(note.text + "\n" + read.joinToString("\n") { "${it.first}\n${it.second}" }, Urls.inText(note.text), rows.map { it.place }, clock.now())
        var pick = Pick(rules.filing, rules.targets)
        var likeOthers = rules.targets.firstOrNull()?.why?.startsWith("Reads like") == true

        val askAi = pick.filing != Filing.SURE && note.origin !in IMPORTED && !sensitivity.of(Kind.NOTE, note.id) &&
            pick.targets.none { sensitivity.of(it.kind, it.id) }
        if (askAi) {
            val shown = shown(rows)
            val outside = read.mapIndexed { i, (title, words) -> AiRequest.outside(i + 1, title, words) }.joinToString("\n")
            // Only the places are taken: words from outside set off no task, decision or summary.
            val answer = ai.ask(Jobs.readNote, input(note, shown) + "\n" + outside, GROUP)
            val picked = answer?.places.orEmpty().distinct().filter { it in 1..shown.size }.map { shown[it - 1] }.take(MAX_TARGETS)
            if (picked.isNotEmpty()) {
                pick = Pick(if (answer!!.sure) Filing.SURE else Filing.UNSURE, picked.map { Target(it.place.kind, it.place.id, 0.0, "") })
                likeOthers = false
            }
        }

        val best = pick.targets.firstOrNull() ?: return
        val title = rows.firstOrNull { it.place.id == best.id }?.place?.title ?: return
        val why = if (likeOthers) "The page reads like other notes in $title" else "The page mentions $title"
        updateEffects.together {
            // Looked at again: I may have filed it myself meanwhile, and that stays.
            val now = store.get(Tables.note, note.id)
            if (now != null && now.filing in OPEN && !(now.filing == pick.filing && filedUnder(now.id) == pick.targets.map { it.id }.toSet())) {
                runner.run(Action.FileNote(note.id, pick.ids(Kind.PROJECT), pick.ids(Kind.TOPIC), pick.filing), By.APP, why)
                updateEffects.applyUpdate(note.id)
            }
        }
    }

    private suspend fun pagesOf(note: Note): List<Page> {
        val pages = store.db.daoOf(Tables.page).many(RoomRawQuery("SELECT p.* FROM page p JOIN link l ON l.toId = p.id WHERE l.fromId = ? " +
            "AND l.role = 'HAS_PAGE' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND p.deletedAt IS NULL ORDER BY p.id") { it.bindText(1, note.id) })
        return Urls.inOrder(pages, note.text) { it.url }
    }

    private suspend fun filedUnder(noteId: String): Set<String> = store.db.daoOf(Tables.link)
        .many(RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL") { it.bindText(1, noteId) })
        .map { it.toId }.toSet()

    private fun firstWords(text: String) = text.trim().split(WHITESPACE).take(PAGE_WORDS).joinToString(" ")

    /** The places the AI is told of: none that is sensitive. */
    private fun shown(rows: List<PlaceRow>) = rows.filter { !it.sensitive }.sortedByDescending { it.place.lastWorkAt }.take(SHOWN_PLACES)

    /** I undid the app's filing of this note: it stays as I left it, not filed again. */
    private suspend fun takenBack(noteId: String): Boolean = store.db.logEntry().many(RoomRawQuery(
        "SELECT * FROM log WHERE aboutId = ? AND \"by\" = 'APP' AND undo = 'DONE' AND action LIKE '{\"type\":\"file_note\"%' LIMIT 1") { it.bindText(1, noteId) }).isNotEmpty()

    /** With "file notes" off nothing is filed: the note stops waiting, and the task lines in it are still picked up. */
    private suspend fun leave(note: Note) {
        taskFromNote.run(note.id, if (note.origin in IMPORTED) emptyList() else taskLines(note.text))
        runner.run(Action.FileNote(note.id, filing = Filing.NOWHERE), By.APP, "Filing by itself is off")
    }

    private suspend fun filing() = settings.get(Settings.aloneFile) != "off"

    /**
     * When a project or topic was made since the last night, UNSURE and NOWHERE notes from the last 90 days look again, by rules only.
     * A note moves only when one of the new places is among what the rules now find for it, so what was filed before isn't shuffled.
     */
    suspend fun lookAgain() {
        if (!filing()) return
        val now = clock.now()
        val new = madeSince(lastNight())
        if (new.isEmpty()) return
        val rows = places.all().map { it.place }
        val open = store.db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note WHERE deletedAt IS NULL AND filing IN ('UNSURE', 'NOWHERE') AND createdAt >= ?") {
            it.bindLong(1, now - NINETY_DAYS)
        })
        for (note in open) {
            val fresh = guess(note.text, Urls.inText(note.text), rows, now)
            if (fresh.targets.none { it.id in new } || takenBack(note.id)) continue
            val pick = Pick(fresh.filing, fresh.targets)
            runner.run(Action.FileNote(note.id, pick.ids(Kind.PROJECT), pick.ids(Kind.TOPIC), pick.filing), By.APP, fresh.targets.first().why)
        }
    }

    /** A note about a project, topic or finding goes SURE to it: for a finding, to its topic and the projects it helps. Null for anything else. */
    private suspend fun aboutPick(note: Note): Pick? {
        val id = note.aboutId ?: return null
        val targets = when (note.aboutKind) {
            Kind.PROJECT -> store.get(Tables.project, id)?.let { listOf(Target(Kind.PROJECT, id, 0.0, "About ${it.title}")) }
            Kind.TOPIC -> store.get(Tables.topic, id)?.let { listOf(Target(Kind.TOPIC, id, 0.0, "About ${it.title}")) }
            Kind.FINDING -> store.get(Tables.finding, id)?.let { finding ->
                val topic = finding.topicId?.let { store.get(Tables.topic, it) }
                val projects = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = 'HELPS' AND state = 'ACTIVE' AND deletedAt IS NULL") {
                    it.bindText(1, id)
                }).map { it.toId }.mapNotNull { store.get(Tables.project, it) }
                val about = "About ${finding.title}"
                (listOfNotNull(topic?.let { Target(Kind.TOPIC, it.id, 0.0, about) }) + projects.map { Target(Kind.PROJECT, it.id, 0.0, about) })
            }
            else -> null
        }
        return targets?.takeIf { it.isNotEmpty() }?.let { Pick(Filing.SURE, it) }
    }

    /** When the night before this one began; 0 when there has been none. */
    private suspend fun lastNight(): Long =
        store.db.run().many(RoomRawQuery("SELECT * FROM run WHERE kind = 'NIGHT' AND finishedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 1")).firstOrNull()?.startedAt ?: 0L

    /** The ids of the projects and topics made since then. */
    private suspend fun madeSince(since: Long): Set<String> {
        val projects = store.db.daoOf(Tables.project).many(RoomRawQuery("SELECT * FROM project WHERE deletedAt IS NULL AND createdAt >= ?") { it.bindLong(1, since) })
        val topics = store.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic WHERE deletedAt IS NULL AND createdAt >= ?") { it.bindLong(1, since) })
        return (projects.map { it.id } + topics.map { it.id }).toSet()
    }

    /** The places are numbered as the AI is told them; the answer's numbers refer to that list. */
    private fun input(note: Note, shown: List<PlaceRow>): String = buildString {
        append("TODAY: ").append(clock.today()).append('\n')
        append("NOTE:\n").append(note.text).append("\n\n")
        append("PLACES:\n")
        shown.forEachIndexed { i, row ->
            append(i + 1).append(". ").append(row.place.title)
            row.purpose?.let { append(": ").append(it) }
            append('\n')
        }
    }

    private fun wordCount(text: String) = text.trim().split(WHITESPACE).count { it.isNotEmpty() }

    private companion object {
        val IMPORTED = setOf(NoteOrigin.KEEP, NoteOrigin.FOCUSANCHOR, NoteOrigin.FILE)
        const val GROUP = "filing"
        const val LONG_WORDS = 120
        const val PAGE_WORDS = 100
        val OPEN = setOf(Filing.UNSURE, Filing.NOWHERE)
        const val SHOWN_PLACES = 40
        const val MAX_TARGETS = 3
        const val MAX_TASK_LINES = 5
        const val NINETY_DAYS = 90 * DAY_MS
        val WHITESPACE = Regex("\\s+")
        val TODO = Regex("^(?:todo|to do)\\s*:\\s*", RegexOption.IGNORE_CASE)
    }
}

package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.log.Diary
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.Apart
import dev.oneapp.core.notes.Incoming
import dev.oneapp.core.notes.NoteTags
import dev.oneapp.core.notes.Rest
import dev.oneapp.core.text.Urls
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.inParts
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId
import dev.oneapp.data.action.partId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** A photo once the phone has kept it, in photos/<sha>.<ext>. */
class SavedPhoto(val sha: String, val ext: String, val width: Int, val height: Int, val bytes: Long)

/** Something that didn't arrive, and why. */
@Serializable
data class Missed(val name: String, val reason: String)

/**
 * What an import brought: [notes] and [photos] of these files that are in the app now. [projects] and [tasks] wait for a yes.
 * [wrong] names the files that are neither a FocusAnchor backup nor a Keep export.
 */
@Serializable
data class Report(
    val notes: Int, val photos: Int, val missed: List<Missed> = emptyList(), val projects: Int = 0, val tasks: Int = 0, val wrong: List<String> = emptyList(),
    /** Notes that were in Keep's bin and are in Deleted now; [keep] = the files held notes of Keep. */
    val thrown: Int = 0, val keep: Boolean = false,
)

/**
 * Brings in FocusAnchor's backup and Google Keep's zips (N4.1). Everything has an id made from where it came from, so running
 * it again, after a kill or with the same files, adds only what is missing. The report is also kept in status "import".
 * [keepPhoto] keeps a photo's bytes on the phone and gives null when they are no photo.
 */
class Importer(private val store: Store, private val status: StatusBook, private val keepPhoto: suspend (ByteArray) -> SavedPhoto?) {

    suspend fun run(anchor: File?, zips: List<File>, withProjects: Boolean): Report = Zips(zips).use { open ->
        val backup = anchor?.let { Anchor.read(it, store.clock.now()) }
        val missed = LinkedHashSet<Missed>()
        val plan = Plan(backup, open)
        // Without a project or a task there is nothing to ask about, so what else would wait for the yes comes now.
        val apartNow = withProjects || backup?.rest?.apart?.let { it.projects.isEmpty() && it.tasks.isEmpty() } == true
        if (backup != null) {
            backup.unread.forEach { missed += Missed(it, DAMAGED) }
            bringRest(backup.rest)
            if (withProjects) bringApart(backup.rest.apart)
            plan.addAnchor(backup.notes + backup.rest.notes + if (apartNow) backup.rest.apart.notes else emptyList())
        }
        val keep = open.notes { missed += Missed(it, DAMAGED) }
        open.damaged.forEach { missed += Missed(it, DAMAGED) }
        plan.addKeep(keep.map { it.second }, { store.any(Tables.note, Ids.from(it)) != null }, fromKeepByFocusAnchor())
        val ids = bringNotes(plan, backup?.previews.orEmpty(), missed) + bringLeftOver(plan.leftOver(), missed)
        val waiting = backup?.rest?.apart?.takeIf { !withProjects }
        val report = Report(
            notes = ids.count { store.get(Tables.note, it) != null },
            photos = ids.sumOf { photosOf(it) },
            missed = missed.toList(),
            projects = waiting?.projects?.count { store.any(Tables.project, it.id) == null } ?: 0,
            tasks = waiting?.tasks?.count { store.any(Tables.task, it.id) == null } ?: 0,
            wrong = listOfNotNull(anchor?.name?.takeIf { backup == null }) + open.wrong,
            thrown = ids.count { id -> store.any(Tables.note, id)?.let { it.deletedAt != null && NoteTags.TRASHED in it.tags } == true },
            keep = keep.isNotEmpty())
        status.ok(STATUS, Json.encodeToString(Report.serializer(), report))
        report
    }

    /** Habits, goals, interests, findings and study subjects come at once. */
    private suspend fun bringRest(rest: Rest) {
        var count = 0
        store.write(By.ME, Action.BringIn(FOCUSANCHOR, rest.habits.size + rest.goals.size + rest.topics.size + rest.findings.size + rest.studySubjects.size)) {
            suspend fun <T : KeptRow> all(table: Table<T>, rows: List<T>) = rows.forEach { if (add(table, it)) count++ }
            all(Tables.habit, rest.habits)
            all(Tables.habitDay, rest.habitDays)
            all(Tables.habitBreak, rest.habitBreaks)
            all(Tables.goal, rest.goals)
            all(Tables.milestone, rest.milestones)
            all(Tables.topic, rest.topics)
            all(Tables.finding, rest.findings)
            all(Tables.findingSource, rest.sources)
            all(Tables.studySubject, rest.studySubjects)
            did = "Brought in ${many(count, "thing")} from $FOCUSANCHOR"
        }
    }

    private suspend fun bringApart(apart: Apart) {
        store.write(By.ME, Action.BringIn(FOCUSANCHOR, apart.projects.size + apart.tasks.size)) {
            val projects = apart.projects.count { add(Tables.project, it) }
            val tasks = apart.tasks.count { add(Tables.task, it) }
            apart.times.forEach { add(Tables.timeEntry, it) }
            // The link's id is the one link() uses, so that the two never make the same link twice.
            apart.links.forEach { add(Tables.link, it.copy(id = linkId(it.fromId, it.toId, it.role))) }
            did = "Brought in ${many(projects, "project")} and ${many(tasks, "task")}"
        }
    }

    /** Adds a row, or takes it out of the bin as it was; a live one stays as I have it. */
    private suspend fun <T : KeptRow> Store.Tx.add(table: Table<T>, row: T): Boolean {
        val old = any(table, row.id)
        if (old == null) put(table, row) else if (old.deletedAt != null) unbin(table, old) else return false
        return true
    }

    private suspend fun bringNotes(plan: Plan, previews: Map<String, Preview>, missed: MutableSet<Missed>): List<String> {
        val ids = mutableListOf<String>()
        for ((from, ofThem) in plan.notes.values.groupBy { it.from }) {
            for (batch in ofThem.chunked(BATCH)) {
                // Photos are on the phone before the rows that name them.
                val ready = batch.mapNotNull { planned -> ready(planned, missed) }
                var count = 0
                var photos = 0
                var more = 0
                store.write(By.ME, Action.BringIn(from, ready.count { store.any(Tables.note, it.id) == null })) {
                    for (r in ready) {
                        val before = changes.size
                        val (isNew, added) = bring(r, previews)
                        if (isNew) count++ else if (changes.size > before) more++
                        photos += added
                    }
                    did = when {
                        count > 0 -> "Brought in ${many(count, "note")}"
                        photos > 0 -> "Brought in ${many(photos, "photo")}"
                        else -> "Added to ${many(more, "note")}"
                    }
                }
                ids += ready.map { it.id }
            }
        }
        return ids
    }

    private class Ready(val note: Incoming, val photos: List<SavedPhoto>, val missing: List<String>) {
        val id = Ids.from(note.key)
    }

    /** null when there is nothing to keep of it. */
    private suspend fun ready(planned: Planned, missed: MutableSet<Missed>): Ready? {
        val note = planned.note
        val photos = mutableListOf<SavedPhoto>()
        var others = planned.others
        val missing = planned.missingNames()
        for (pic in planned.pics) {
            val bytes = pic.read()
            if (bytes == null) {
                missed += Missed(pic.name, DAMAGED)
                continue
            }
            val saved = keepPhoto(bytes)
            if (saved == null) others = true else photos += saved
        }
        val name = note.title ?: note.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(NAME) ?: missing.firstOrNull() ?: note.key
        missing.forEach { missed += Missed(it, NO_PHOTO) }
        if (others) missed += Missed(name, NOT_PHOTO)
        val nothing = note.title == null && note.text.isBlank() && note.summary == null && note.was == null && planned.pics.isEmpty() && missing.isEmpty()
        if (nothing && store.any(Tables.note, Ids.from(note.key)) == null) {
            if (!others) missed += Missed(name, EMPTY)
            return null
        }
        return Ready(note, photos.distinctBy { it.sha }, missing)
    }

    /** Returns whether the note is new, and how many photos it gained. */
    private suspend fun Store.Tx.bring(r: Ready, previews: Map<String, Preview>): Pair<Boolean, Int> {
        val incoming = r.note
        val old = any(Tables.note, r.id)
        // What I deleted, or Keep had thrown away, stays where it is; only what undoing an import took comes back.
        if (old?.deletedAt != null && (NoteTags.TRASHED in old.tags || !undoneImport(old.deletedAt!!))) return false to 0
        // Thrown away in Keep: it arrives in Deleted, its photos with it, filed nowhere and with no page read.
        val thrown = old == null && NoteTags.TRASHED in incoming.tags
        val gone = now.takeIf { thrown }
        val text = listOf(incoming.text, r.missing.joinToString("\n") { "[missing photo: $it]" }, incoming.was.orEmpty())
            .filter { it.isNotBlank() }.joinToString("\n\n")
        var note = old ?: Note(
            id = r.id, text = text, title = incoming.title, summary = incoming.summary, origin = incoming.origin,
            tags = incoming.tags, outsideKey = incoming.key, createdAt = incoming.createdAt, updatedAt = incoming.updatedAt)
        // A note that is here keeps what I pinned or archived since.
        note = note.copy(tags = (note.tags + if (old == null) incoming.tags else NoteTags.labels(incoming.tags)).distinct(), deletedAt = gone)
        // A breadcrumb, or a note of a project, is linked to it once the project is there. A link I took away stays away.
        val project = incoming.projectId?.let { get(Tables.project, Ids.from("fa|projects|$it")) }
        // One that was undone with the note comes back with it.
        val back = old?.deletedAt != null
        // A text too long for one row comes as several notes; one that was undone comes back with all of them.
        val parts = if (old == null) note.inParts() else listOf(note) + laterParts(r.id).map { if (back) it.copy(deletedAt = null) else it }
        for (part in parts) {
            val tie = project?.let { any(Tables.link, linkId(part.id, it.id, LinkRole.IN)) }
            val tied = !thrown && project != null && (tie == null || back && tie.deletedAt != null)
            if (tied) link(Kind.NOTE to part.id, Kind.PROJECT to project!!.id, LinkRole.IN, By.ME)
            put(Tables.note, if (tied) part.copy(filing = Filing.BY_ME) else part)
        }
        var added = 0
        var position = many(Tables.photo, "SELECT * FROM photo WHERE noteId = ?", r.id).size
        for (photo in r.photos) {
            val id = Ids.from("photo|${r.id}|${photo.sha}")
            val there = any(Tables.photo, id)
            if (there != null) {
                if (old?.deletedAt != null) unbin(Tables.photo, there)
                continue
            }
            if (many(Tables.photo, "SELECT * FROM photo WHERE noteId = ? AND sha = ?", r.id, photo.sha).isNotEmpty()) continue
            put(Tables.photo, Photo(id = id, noteId = r.id, sha = photo.sha, ext = photo.ext, position = position++,
                width = photo.width, height = photo.height, bytes = photo.bytes, createdAt = incoming.createdAt, deletedAt = gone))
            added++
        }
        if (!thrown) pages(r.id, incoming.text, previews, link = old == null || back)
        return (old == null) to added
    }

    /** Whether the row binned at this moment went there because an import was undone. */
    private suspend fun undoneImport(at: Long): Boolean = store.db.logEntry()
        .many(RoomRawQuery("SELECT * FROM log WHERE undo = 'DONE' AND undoneAt = ?") { it.bindLong(1, at) }).any { Diary.type(it) == "bring_in" }

    private suspend fun Store.Tx.laterParts(noteId: String): List<Note> {
        val parts = mutableListOf<Note>()
        while (true) parts += any(Tables.note, partId(noteId, parts.size + 2)) ?: return parts
    }

    /** A page row for each link, with what the backup knew of it. It still waits to be read. */
    private suspend fun Store.Tx.pages(noteId: String, text: String, previews: Map<String, Preview>, link: Boolean) {
        for (url in Urls.inText(text).distinctBy(Urls::canonical)) {
            val canonical = Urls.canonical(url)
            val id = Ids.from("page|$canonical")
            val known = previews[canonical]
            val there = any(Tables.page, id)
            if (there?.deletedAt != null && link) unbin(Tables.page, there)
            val page = get(Tables.page, id) ?: if (link) Page(id = id, url = url, canonicalUrl = canonical) else continue
            put(Tables.page, page.copy(title = page.title ?: known?.title, text = page.text ?: known?.text,
                site = page.site ?: known?.site, author = page.author ?: known?.author))
            if (link) link(Kind.NOTE to noteId, Kind.PAGE to id, LinkRole.HAS_PAGE, By.ME)
        }
    }

    /** A photo that no note names gets a note of its own, so that it isn't lost. */
    private suspend fun bringLeftOver(pics: List<Pic>, missed: MutableSet<Missed>): List<String> {
        val ids = mutableListOf<String>()
        for (batch in pics.chunked(BATCH)) {
            val saved = batch.mapNotNull { pic ->
                val bytes = pic.read()
                val photo = bytes?.let { keepPhoto(it) }
                if (photo == null) missed += Missed(pic.name, if (bytes == null) DAMAGED else NOT_PHOTO)
                photo?.let { pic.name to it }
            }.distinctBy { it.second.sha }
            var count = 0
            store.write(By.ME, Action.BringIn(KEEP, saved.size)) {
                for ((name, photo) in saved) {
                    val key = "photo:${photo.sha}"
                    val noteId = Ids.from(key)
                    val old = any(Tables.note, noteId)
                    if (old == null && many(Tables.photo, "SELECT * FROM photo WHERE sha = ?", photo.sha).isNotEmpty()) continue
                    ids += noteId
                    if (old != null) {
                        if (old.deletedAt?.let { undoneImport(it) } == true) {
                            unbin(Tables.note, old)
                            any(Tables.photo, Ids.from("photo|$noteId|${photo.sha}"))?.let { unbin(Tables.photo, it) }
                        }
                        continue
                    }
                    put(Tables.note, Note(id = noteId, text = "", title = name, origin = NoteOrigin.FILE, outsideKey = key, createdAt = now, updatedAt = now))
                    put(Tables.photo, Photo(id = Ids.from("photo|$noteId|${photo.sha}"), noteId = noteId, sha = photo.sha, ext = photo.ext,
                        width = photo.width, height = photo.height, bytes = photo.bytes, createdAt = now))
                    count++
                }
                did = "Brought in ${many(count, "note")}"
            }
        }
        return ids
    }

    private suspend fun fromKeepByFocusAnchor(): List<Incoming> = store.db.daoOf(Tables.note)
        .many(RoomRawQuery("SELECT * FROM note WHERE outsideKey LIKE 'fa:%' AND origin = 'KEEP'"))
        .map { Incoming(it.outsideKey!!, it.title, it.text.replaceFirst(PART_LINE, ""), it.createdAt, it.updatedAt, it.tags, it.summary, emptyList(), null, it.origin) }

    private suspend fun photosOf(noteId: String): Int = store.db.daoOf(Tables.photo)
        .many(RoomRawQuery("SELECT * FROM photo WHERE noteId = ? AND deletedAt IS NULL") { it.bindText(1, noteId) }).size

    private fun many(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    companion object {
        /** Where the report of the last import is kept. */
        const val STATUS = "import"
        private const val BATCH = 200
        private const val NAME = 60
        private val PART_LINE = Regex("^\\d+ of \\d+\n")
        private const val KEEP = "Keep"
        private const val FOCUSANCHOR = "FocusAnchor"
    }
}

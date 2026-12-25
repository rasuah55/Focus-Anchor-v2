package dev.oneapp.data.action

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Urls
import dev.oneapp.data.Store

/** Adding, editing and filing notes (N1). The pattern for every other area's handler: read, decide, write once, say what was done. */
class NoteActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.AddNote -> add(action, ctx)
        is Action.EditNote -> edit(action, ctx)
        is Action.AddPhotos -> addPhotos(action, ctx)
        is Action.FileNote -> file(action, ctx)
        is Action.MarkNotes -> markNotes(action, ctx)
        is Action.FileNotes -> fileNotes(action, ctx)
        is Action.DeleteNotes -> deleteNotes(action, ctx)
        else -> null
    }

    private suspend fun add(a: Action.AddNote, ctx: Ctx): Outcome {
        if (a.text.isBlank() && a.url == null && a.photoShas.isEmpty()) throw CantDo("There's nothing to save yet.")
        val id = a.id ?: Ids.new()
        var shown = listOf(id)
        // The log's row holds the action: a text beyond one row would leave a line that can't be read back. The notes hold every word.
        val logged = if (a.text.length <= LOGGED_LIMIT) a else a.copy(text = splitForNotes(a.text)[0].substringAfter('\n'))
        val log = ctx.store.write(ctx.by, logged, ctx.why) {
            // A known id, or an outside key already in, means this was saved before: nothing changes, nothing is written.
            val twin = a.id?.let { any(Tables.note, it) } ?: a.outsideKey?.let { many(Tables.note, "SELECT * FROM note WHERE outsideKey = ?", it).firstOrNull() }
            if (twin != null) { shown = listOf(twin.id); return@write }
            did = "Saved a note"; about = Kind.NOTE to id
            val findingId = a.aboutId?.takeIf { a.aboutKind == Kind.FINDING }
            val findingTopic = findingId?.let { get(Tables.finding, it)?.topicId }
            val topicId = a.topicId ?: findingTopic
            val placed = a.projectId != null || topicId != null
            val parts = Note(id = id, text = a.text, origin = a.origin, sensitive = a.sensitive, filing = if (placed) Filing.BY_ME else Filing.WAITING,
                aboutKind = a.aboutKind, aboutId = a.aboutId, outsideKey = a.outsideKey, createdAt = now, updatedAt = now).inParts()
            parts.forEach { part ->
                put(Tables.note, part)
                a.projectId?.let { link(Kind.NOTE to part.id, Kind.PROJECT to it, LinkRole.IN, ctx.by) }
                topicId?.let { link(Kind.NOTE to part.id, Kind.TOPIC to it, LinkRole.IN, ctx.by) }
            }
            shown = parts.map { it.id }
            a.photoShas.forEachIndexed { i, sha -> put(Tables.photo, photo(id, sha, i, now)) }
            savePages(id, listOfNotNull(a.url) + Urls.inText(a.text), PAGES_MOST, ctx.by)
            a.projectId?.let { workedOn(it) }
            findingId?.let { signal(SignalKind.ADDED_LINE, Kind.FINDING to it, topicId = findingTopic) }
        }
        return Outcome("Saved", log, shown)
    }

    private suspend fun edit(a: Action.EditNote, ctx: Ctx): Outcome {
        if (a.text.length > NOTE_LIMIT) throw CantDo("That's more than one note holds.")
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val note = get(Tables.note, a.noteId) ?: throw CantDo("That note is gone.")
            did = "Edited a note"; about = Kind.NOTE to note.id
            if (note.text != a.text) {
                put(Tables.note, note.copy(text = a.text, updatedAt = now))
                followAddresses(note.id, note.text, a.text, ctx.by)
            }
        }
        return Outcome("Saved", log, listOf(a.noteId))
    }

    /** An address new in the text gets its page; one that is gone from it loses its link. */
    private suspend fun Store.Tx.followAddresses(noteId: String, old: String, new: String, by: By) {
        val before = Urls.inText(old).map(Urls::canonical).toSet()
        val after = Urls.inText(new)
        val kept = after.map(Urls::canonical).toSet()
        (before - kept).forEach { unlink(noteId, pageId(it), LinkRole.HAS_PAGE) }
        val there = many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'HAS_PAGE' AND deletedAt IS NULL", noteId).size
        savePages(noteId, after.filter { Urls.canonical(it) !in before }, PAGES_MOST - there, by)
    }

    /** A page row, waiting to be read, and the note's link to it, for each address: [room] of them at most. */
    private suspend fun Store.Tx.savePages(noteId: String, urls: List<String>, room: Int, by: By) {
        for (url in urls.distinctBy(Urls::canonical).take(room.coerceAtLeast(0))) {
            val canonical = Urls.canonical(url)
            val id = pageId(canonical)
            val page = any(Tables.page, id)
            if (page == null) put(Tables.page, Page(id = id, url = url, canonicalUrl = canonical))
            else if (page.deletedAt != null) unbin(Tables.page, page)
            link(Kind.NOTE to noteId, Kind.PAGE to id, LinkRole.HAS_PAGE, by)
        }
    }

    private fun pageId(canonical: String) = Ids.from("page|$canonical")

    private suspend fun addPhotos(a: Action.AddPhotos, ctx: Ctx): Outcome {
        if (a.shas.isEmpty()) throw CantDo("There's nothing to save yet.")
        val line = if (a.shas.size == 1) "Added a photo" else "Added ${a.shas.size} photos"
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val note = get(Tables.note, a.noteId) ?: throw CantDo("That note is gone.")
            did = line; about = Kind.NOTE to note.id
            var position = many(Tables.photo, "SELECT * FROM photo WHERE noteId = ?", note.id).maxOfOrNull { it.position + 1 } ?: 0
            a.shas.forEach { put(Tables.photo, photo(note.id, it, position++, now)) }
        }
        return Outcome(line, log, listOf(a.noteId))
    }

    private fun photo(noteId: String, name: String, position: Int, now: Long) =
        Photo(id = Ids.new(), noteId = noteId, sha = name.substringBefore('.'), ext = name.substringAfter('.', "jpg"), position = position, createdAt = now)

    private suspend fun file(a: Action.FileNote, ctx: Ctx): Outcome {
        val names = a.projectIds.mapNotNull { ctx.store.get(Tables.project, it)?.title } + a.topicIds.mapNotNull { ctx.store.get(Tables.topic, it)?.title }
        val line = if (names.isEmpty()) "Not filed anywhere" else "Filed under " + inWords(names)
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            val note = get(Tables.note, a.noteId) ?: throw CantDo("That note is gone.")
            // Filed by me meanwhile: the app's own pick doesn't go over mine.
            if (ctx.by == By.APP && note.filing == Filing.BY_ME) return@write
            did = line; about = Kind.NOTE to note.id
            put(Tables.note, note.copy(filing = a.filing, filingWhy = ctx.why, updateKind = a.updateKind ?: note.updateKind))
            val wanted = a.projectIds + a.topicIds
            many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND deletedAt IS NULL", note.id).filter { it.toId !in wanted }.forEach { bin(Tables.link, it) }
            a.projectIds.forEach { link(Kind.NOTE to note.id, Kind.PROJECT to it, LinkRole.IN, ctx.by, why = ctx.why); if (justAdded(note)) workedOn(it) }
            a.topicIds.forEach { link(Kind.NOTE to note.id, Kind.TOPIC to it, LinkRole.IN, ctx.by, why = ctx.why) }
        }
        return Outcome(line, log, listOf(a.noteId))
    }
}

/** Old notes that come in through an import are filed too, but they don't wake a project. */
internal fun Store.Tx.justAdded(note: Note) = note.origin in setOf(NoteOrigin.TYPED, NoteOrigin.SHARED, NoteOrigin.DESKTOP) && now - note.createdAt < 2 * DAY_MS

/** Something was really done in this project: it counts as the last work, and a sleeping project wakes up. */
suspend fun Store.Tx.workedOn(projectId: String) {
    val p = get(Tables.project, projectId) ?: return
    put(Tables.project, if (p.state == ProjectState.ASLEEP) p.copy(lastWorkAt = now, state = ProjectState.ACTIVE, stateSince = now) else p.copy(lastWorkAt = now))
}

/** "a", "a and b", "a, b and c". */
fun inWords(names: List<String>): String = if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " and " + names.last()

/** The most saved pages a note has. */
private const val PAGES_MOST = 5

/** A note holds at most this many characters, the "1 of 3" line included. */
const val NOTE_LIMIT = 200_000

/** The longest text the log keeps whole with "Saved a note": Android can't read back a row beyond about 2 MB. */
private const val LOGGED_LIMIT = 300_000

/** The id of part [k] (2 and up) of the long note [id]. */
fun partId(id: String, k: Int): String = Ids.from("$id|$k")

/** A note as the rows it is kept in: itself, or a few for a text too long for one row. Every way a note comes in goes through this. */
fun Note.inParts(): List<Note> = splitForNotes(text).mapIndexed { i, piece ->
    if (i == 0) copy(text = piece) else copy(id = partId(id, i + 1), text = piece, summary = null, outsideKey = null)
}

/**
 * Cuts a text into notes of at most [NOTE_LIMIT] characters. Each part past one starts with "k of n" and a newline.
 * Without those lines the parts join back to the original text.
 */
fun splitForNotes(text: String): List<String> {
    if (text.length <= NOTE_LIMIT) return listOf(text)
    var n = (text.length + NOTE_LIMIT - 1) / NOTE_LIMIT
    while (true) {
        val pieces = cutParts(text, NOTE_LIMIT - "$n of $n\n".length)
        if (pieces.size == n) return pieces.mapIndexed { i, piece -> "${i + 1} of $n\n$piece" }
        n = pieces.size
    }
}

private fun cutParts(text: String, room: Int): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    while (text.length - start > room) {
        val end = cutAt(text, start, start + room)
        parts += text.substring(start, end)
        start = end
    }
    parts += text.substring(start)
    return parts
}

/** Where a part that starts at [from] ends, holding at most up to [limit]: after the last blank line, else after the last newline, else at the limit. Never inside a surrogate pair. */
private fun cutAt(text: String, from: Int, limit: Int): Int {
    val afterBlankLine = maxOf(text.lastIndexOf("\n\n", limit - 2).let { if (it < 0) -1 else it + 2 }, text.lastIndexOf("\n\r\n", limit - 3).let { if (it < 0) -1 else it + 3 })
    if (afterBlankLine > from) return afterBlankLine
    val afterLine = text.lastIndexOf('\n', limit - 1)
    if (afterLine >= from) return afterLine + 1
    return if (text[limit - 1].isHighSurrogate()) limit - 1 else limit
}

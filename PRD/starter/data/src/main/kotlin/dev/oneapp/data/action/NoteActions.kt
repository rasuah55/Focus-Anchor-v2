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
        is Action.FileNote -> file(action, ctx)
        else -> null
    }

    private suspend fun add(a: Action.AddNote, ctx: Ctx): Outcome {
        if (a.text.isBlank() && a.url == null && a.photoShas.isEmpty()) throw CantDo("There's nothing to save yet.")
        val id = a.id ?: Ids.new()
        val placed = a.projectId != null || a.topicId != null
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Saved a note"; about = Kind.NOTE to id
            put(Tables.note, Note(id = id, text = a.text, origin = a.origin, sensitive = a.sensitive, filing = if (placed) Filing.BY_ME else Filing.WAITING,
                aboutKind = a.aboutKind, aboutId = a.aboutId, outsideKey = a.outsideKey, createdAt = now, updatedAt = now))
            a.photoShas.forEachIndexed { i, sha -> put(Tables.photo, Photo(id = Ids.new(), noteId = id, sha = sha.substringBefore('.'), ext = sha.substringAfter('.', "jpg"), position = i, createdAt = now)) }
            for (url in (listOfNotNull(a.url) + Urls.inText(a.text)).distinctBy(Urls::canonical).take(5)) {
                val pageId = Ids.from("page|" + Urls.canonical(url))
                if (any(Tables.page, pageId) == null) put(Tables.page, Page(id = pageId, url = url, canonicalUrl = Urls.canonical(url)))
                link(Kind.NOTE to id, Kind.PAGE to pageId, LinkRole.HAS_PAGE, ctx.by)
            }
            a.projectId?.let { link(Kind.NOTE to id, Kind.PROJECT to it, LinkRole.IN, ctx.by); workedOn(it) }
            a.topicId?.let { link(Kind.NOTE to id, Kind.TOPIC to it, LinkRole.IN, ctx.by) }
        }
        return Outcome("Saved", log, listOf(id))
    }

    private suspend fun edit(a: Action.EditNote, ctx: Ctx): Outcome {
        val note = ctx.store.get(Tables.note, a.noteId) ?: throw CantDo("That note is gone.")
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = "Edited a note"; about = Kind.NOTE to note.id
            if (note.text != a.text) put(Tables.note, note.copy(text = a.text, updatedAt = now))
        }
        return Outcome("Saved", log, listOf(note.id))
    }

    private suspend fun file(a: Action.FileNote, ctx: Ctx): Outcome {
        val note = ctx.store.get(Tables.note, a.noteId) ?: throw CantDo("That note is gone.")
        val names = a.projectIds.mapNotNull { ctx.store.get(Tables.project, it)?.title } + a.topicIds.mapNotNull { ctx.store.get(Tables.topic, it)?.title }
        val line = if (names.isEmpty()) "Not filed anywhere" else "Filed under " + inWords(names)
        val log = ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = Kind.NOTE to note.id
            put(Tables.note, note.copy(filing = a.filing, filingWhy = ctx.why, updateKind = a.updateKind ?: note.updateKind))
            val wanted = a.projectIds + a.topicIds
            many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND deletedAt IS NULL", note.id).filter { it.toId !in wanted }.forEach { bin(Tables.link, it) }
            a.projectIds.forEach { link(Kind.NOTE to note.id, Kind.PROJECT to it, LinkRole.IN, ctx.by, why = ctx.why); if (justAdded(note)) workedOn(it) }
            a.topicIds.forEach { link(Kind.NOTE to note.id, Kind.TOPIC to it, LinkRole.IN, ctx.by, why = ctx.why) }
        }
        return Outcome(line, log, listOf(note.id))
    }

    /** Old notes that come in through an import are filed too, but they don't wake a project. */
    private fun Store.Tx.justAdded(note: Note) = note.origin in setOf(NoteOrigin.TYPED, NoteOrigin.SHARED, NoteOrigin.DESKTOP) && now - note.createdAt < 2 * DAY_MS
}

/** Something was really done in this project: it counts as the last work, and a sleeping project wakes up. */
suspend fun Store.Tx.workedOn(projectId: String) {
    val p = get(Tables.project, projectId) ?: return
    put(Tables.project, if (p.state == ProjectState.ASLEEP) p.copy(lastWorkAt = now, state = ProjectState.ACTIVE, stateSince = now) else p.copy(lastWorkAt = now))
}

/** "a", "a and b", "a, b and c". */
fun inWords(names: List<String>): String = if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " and " + names.last()

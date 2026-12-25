package dev.oneapp.data.action

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.NoteTags
import dev.oneapp.data.Store

/** How many notes are written at a time. */
private const val PORTION = 200

internal suspend fun markNotes(a: Action.MarkNotes, ctx: Ctx): Outcome = inPortions(ctx, a, a.noteIds, { markedLine(a, it) }) { note ->
    var tags = note.tags
    fun flag(tag: String, on: Boolean?) {
        if (on != null) tags = if (!on) tags - tag else if (tag in tags) tags else tags + tag
    }
    flag(NoteTags.PINNED, a.pinned)
    flag(NoteTags.ARCHIVED, a.archived)
    put(Tables.note, note.copy(tags = tags, sensitive = a.sensitive ?: note.sensitive))
}

internal suspend fun fileNotes(a: Action.FileNotes, ctx: Ctx): Outcome {
    val names = a.projectIds.mapNotNull { ctx.store.get(Tables.project, it)?.title } + a.topicIds.mapNotNull { ctx.store.get(Tables.topic, it)?.title }
    val line: (Int) -> String = { n ->
        when {
            names.isNotEmpty() -> "Filed ${notes(n)} under ${inWords(names)}"
            n == 1 -> "Not filed anywhere"
            else -> "$n notes not filed anywhere"
        }
    }
    val wanted = a.projectIds + a.topicIds
    return inPortions(ctx, a, a.noteIds, line) { note ->
        put(Tables.note, note.copy(filing = Filing.BY_ME, filingWhy = ctx.why))
        many(Tables.link, "SELECT * FROM link WHERE fromId = ? AND role = 'IN' AND deletedAt IS NULL", note.id).filter { it.toId !in wanted }.forEach { bin(Tables.link, it) }
        a.projectIds.forEach { link(Kind.NOTE to note.id, Kind.PROJECT to it, LinkRole.IN, ctx.by, why = ctx.why); if (justAdded(note)) workedOn(it) }
        a.topicIds.forEach { link(Kind.NOTE to note.id, Kind.TOPIC to it, LinkRole.IN, ctx.by, why = ctx.why) }
    }
}

internal suspend fun deleteNotes(a: Action.DeleteNotes, ctx: Ctx): Outcome =
    inPortions(ctx, a, a.noteIds, { if (it == 1) "Deleted a note" else "Deleted $it notes" }) { bin(Tables.note, it) }

/**
 * Changes the notes a portion at a time, each portion whole or not at all, all under one line of the log and one Undo.
 * The line counts the notes that really changed.
 */
private suspend fun inPortions(ctx: Ctx, action: Action, ids: List<String>, line: (Int) -> String, change: suspend Store.Tx.(Note) -> Unit): Outcome {
    val all = ids.distinct()
    var logId: String? = null
    var found = 0
    var changed = 0
    for (portion in all.chunked(PORTION)) {
        // Taken back meanwhile, from the log: the rest stays as it is.
        if (logId != null && ctx.store.any(Tables.log, logId)?.undo != Undo.CAN) break
        var here = 0
        val written = ctx.store.write(ctx.by, action, ctx.why, into = logId) {
            for (id in portion) {
                val note = get(Tables.note, id) ?: continue
                found++
                val before = changes.size
                change(note)
                if (changes.size > before) here++
            }
            did = line(changed + here)
            if (all.size == 1) about = Kind.NOTE to all.single()
        }
        changed += here
        logId = written ?: logId
    }
    if (found == 0) throw CantDo(if (all.size == 1) "That note is gone." else "Those notes are gone.")
    return Outcome(line(if (logId == null) found else changed), logId, all)
}

private fun notes(n: Int) = if (n == 1) "1 note" else "$n notes"

private fun markedLine(a: Action.MarkNotes, n: Int): String {
    val one = n == 1
    return when {
        a.sensitive == true -> if (one) "Marked as sensitive" else "Marked $n notes as sensitive"
        a.sensitive == false -> if (one) "No longer sensitive" else "$n notes are no longer sensitive"
        a.archived == true -> if (one) "Archived" else "Archived $n notes"
        a.archived == false -> if (one) "Taken out of the archive" else "Took $n notes out of the archive"
        a.pinned == false -> if (one) "Unpinned" else "Unpinned $n notes"
        else -> if (one) "Pinned" else "Pinned $n notes"
    }
}

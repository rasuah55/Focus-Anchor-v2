package dev.oneapp.data.action

import kotlinx.serialization.json.jsonObject
import androidx.room.RoomRawQuery
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.Store

/** What works the same for every kind of thing: delete, bring back, undo, the sensitive tag, settings. */
class CommonActions : ActionHandler {
    override suspend fun run(action: Action, ctx: Ctx): Outcome? = when (action) {
        is Action.Delete -> if (action.kind == Kind.PHOTO) removePhoto(ctx, action, action.id) else move(ctx, action, action.kind, action.id, toBin = true)
        is Action.BringBack -> move(ctx, action, action.kind, action.id, toBin = false)
        is Action.UndoEntry -> undo(action, ctx)
        is Action.TagSensitive -> tag(action, ctx)
        is Action.ChangeSetting -> setting(action, ctx)
        else -> null
    }

    private suspend fun undo(a: Action.UndoEntry, ctx: Ctx): Outcome {
        val open = ctx.store.any(Tables.log, a.logId)?.undo == Undo.CAN
        if (open) notCountingTwice(a.logId, ctx)
        val result = ctx.store.undo(a.logId)
        // Counted also when everything had changed since: I still took it back. A second tap on the same line isn't counted.
        if (open) afterUndo(a.logId, ctx)
        return Outcome(if (result.restored == 0) "That can't be undone any more" else if (result.full) "Undone" else "Undone, except what changed since")
    }

    /** Taking back a Stop sets a work timer counting again: not beside another one of its project, or the same time counts twice. */
    private suspend fun notCountingTwice(logId: String, ctx: Ctx) {
        val changes = ctx.store.db.logChange().many(RoomRawQuery("SELECT * FROM log_change WHERE logId = ? AND \"table\" = 'timer'") { it.bindText(1, logId) })
        for (change in changes) {
            val before = change.before?.let { Tables.timer.fromJson(RowJson.parseToJsonElement(it).jsonObject) } ?: continue
            if (before.kind != TimerKind.WORK || before.state !in COUNTING) continue
            val now = ctx.store.any(Tables.timer, change.rowId) ?: continue
            if (now.deletedAt == null && now.state in COUNTING) continue
            var other = false
            ctx.store.quiet {
                other = many(Tables.timer, "SELECT * FROM timer WHERE kind = 'WORK' AND state IN ('RUNNING', 'PAUSED') AND projectId = ? AND id != ? AND deletedAt IS NULL",
                    before.projectId.orEmpty(), before.id).isNotEmpty()
            }
            if (other) throw CantDo("Already counting.")
        }
    }

    /** A photo goes to the bin; when it was all the note had, the note goes with it, and one Undo brings back both. */
    private suspend fun removePhoto(ctx: Ctx, action: Action, id: String): Outcome {
        val line = "Removed a photo"
        return Outcome(line, ctx.store.write(ctx.by, action, ctx.why) {
            val photo = any(Tables.photo, id) ?: throw CantDo("That's already gone for good.")
            if (photo.deletedAt != null) return@write
            // About the note: with it gone too, "Recently deleted" lists the note.
            did = line; about = Kind.NOTE to photo.noteId
            bin(Tables.photo, photo)
            val note = get(Tables.note, photo.noteId) ?: return@write
            if (note.text.isBlank() && many(Tables.photo, "SELECT * FROM photo WHERE noteId = ? AND deletedAt IS NULL", note.id).isEmpty()) bin(Tables.note, note)
        })
    }

    private suspend fun move(ctx: Ctx, action: Action, kind: Kind, id: String, toBin: Boolean): Outcome {
        val name = NAMES[kind] ?: throw CantDo("That can't be deleted.")
        // A reminder or check back that I take away is called by what it is.
        val timer = if (toBin && kind == Kind.TIMER) ctx.store.get(Tables.timer, id)?.kind else null
        val line = when {
            timer == TimerKind.REMINDER -> "Took away the reminder"
            timer == TimerKind.CHECK_BACK -> "Took away the check back"
            toBin -> "Deleted $name"
            else -> "Brought back $name"
        }
        return Outcome(line, ctx.store.write(ctx.by, action, ctx.why) { did = line; about = kind to id; moveRow(Tables.of(kind), id, toBin) })
    }

    private suspend fun <T : KeptRow> Store.Tx.moveRow(table: Table<T>, id: String, toBin: Boolean) {
        val row = any(table, id) ?: throw CantDo("That's already gone for good.")
        if (toBin) { if (row.deletedAt == null) bin(table, row) } else {
            unbin(table, row)
            row.deletedAt?.let {
                unbinWith(id, it)
                if (table == Tables.project) unbinNotes(id, it)
            }
        }
    }

    /** What went to the bin in the same moment as the row (an undo takes a note's photos and links with it) comes back with it. */
    private suspend fun Store.Tx.unbinWith(id: String, at: Long) {
        many(Tables.photo, "SELECT * FROM photo WHERE noteId = ? AND deletedAt = ?", id, at.toString()).forEach { unbin(Tables.photo, it) }
        many(Tables.link, "SELECT * FROM link WHERE (fromId = ? OR toId = ?) AND deletedAt = ?", id, id, at.toString()).forEach { unbin(Tables.link, it) }
    }

    /** "Delete the notes too" bins them one by one right after their project; those come back with it. */
    private suspend fun Store.Tx.unbinNotes(projectId: String, at: Long) {
        val sql = "SELECT n.* FROM note n JOIN link l ON l.fromId = n.id WHERE l.toId = ? AND l.role = 'IN' AND l.deletedAt IS NULL " +
            "AND n.deletedAt BETWEEN ? AND ?"
        many(Tables.note, sql, projectId, at.toString(), (at + WITH_PROJECT_MS).toString()).forEach { note ->
            unbin(Tables.note, note)
            note.deletedAt?.let { unbinWith(note.id, it) }
        }
    }

    private suspend fun tag(a: Action.TagSensitive, ctx: Ctx): Outcome {
        val line = if (a.on) "Marked as sensitive" else "No longer sensitive"
        return Outcome(line, ctx.store.write(ctx.by, a, ctx.why) {
            did = line; about = a.kind to a.id
            when (a.kind) {
                Kind.NOTE -> get(Tables.note, a.id)?.let { put(Tables.note, it.copy(sensitive = a.on)) }
                Kind.PROJECT -> get(Tables.project, a.id)?.let { put(Tables.project, it.copy(sensitive = a.on)) }
                Kind.TOPIC -> get(Tables.topic, a.id)?.let { put(Tables.topic, it.copy(sensitive = a.on)) }
                else -> null
            } ?: throw CantDo("Only a note, a project or a topic can be marked as sensitive.")
        })
    }

    private suspend fun setting(a: Action.ChangeSetting, ctx: Ctx): Outcome {
        val s = Settings.all.firstOrNull { it.key == a.key } ?: throw CantDo("There is no such setting.")
        Settings.refusal(s, a.value)?.let { throw CantDo(it) }
        return Outcome("Changed: ${s.label}", ctx.store.write(ctx.by, a, ctx.why) {
            did = "Changed: ${s.label}"; about = Kind.SETTING to a.key
            put(Tables.setting, (any(Tables.setting, a.key) ?: SettingRow(a.key, "")).copy(value = a.value, deletedAt = null))
        })
    }

    private companion object {
        val COUNTING = setOf(TimerState.RUNNING, TimerState.PAUSED)
        const val WITH_PROJECT_MS = 60_000L
        val NAMES = mapOf(Kind.NOTE to "a note", Kind.PHOTO to "a photo", Kind.PROJECT to "a project", Kind.TOPIC to "a topic", Kind.TASK to "a task", Kind.DECISION to "a decision", Kind.GOAL to "a goal",
            Kind.MILESTONE to "a milestone", Kind.HABIT to "a habit", Kind.STUDY_SUBJECT to "a study subject", Kind.STUDY_CARD to "a question", Kind.TIMER to "a timer",
            Kind.TIME_ENTRY to "some time", Kind.POST_PLACE to "a place for posts", Kind.PROFILE_FACT to "a line of my profile", Kind.CHAT_TURN to "an answer")
    }
}

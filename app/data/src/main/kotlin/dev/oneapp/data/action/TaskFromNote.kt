package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.core.tasks.AutoTask
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.QuickLine
import dev.oneapp.core.today
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Makes tasks from the lines of a note that read as something to do (T1.2). One line, one task.
 * AutoTask decides per line: add it now, ask me first, or leave it. A task made from a note is never made again, binned or not.
 */
class TaskFromNote(private val runner: ActionRunner, private val store: Store, private val settings: SettingsBook) {
    suspend fun run(noteId: String, lines: List<String>) {
        val note = store.get(Tables.note, noteId) ?: return
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(store.clock.now()), store.clock.zone())
        val today = store.clock.today()
        val projects = store.db.daoOf(Tables.project).many(RoomRawQuery("SELECT * FROM project WHERE deletedAt IS NULL"))
        val names = projects.map { ProjectName(it.id, it.title, it.names) }
        val alone = settings.get(Settings.aloneTasks)
        for (line in lines) {
            val q = QuickLine.parse(line, now, names)
            val dueOn = q.dueOn?.let(LocalDate::parse)
            val autoTasks = projects.firstOrNull { it.id == q.projectId }?.autoTasks == true
            val add = Action.AddTask(q.text, projectId = q.projectId, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes,
                repeat = q.repeat, fromKind = Kind.NOTE, fromId = noteId)
            val why = if (dueOn != null) "Your note has a date: ${dueOn.format(DAY_WORDS)}." else "Your note reads like something to do."
            when (AutoTask.decide(dueOn, today, autoTasks, alone, note.origin)) {
                AutoTask.Result.ADD -> runner.run(add, By.APP, why)
                AutoTask.Result.OFFER -> offer(note.id, add, q.text, q.projectId, why)
                AutoTask.Result.NOTHING -> Unit
            }
        }
    }

    /** One question for the line. Nothing is asked about a task that was made from this note already. */
    private suspend fun offer(noteId: String, add: Action.AddTask, text: String, projectId: String?, why: String) {
        store.write(By.APP, add, why) {
            did = "Asked whether to add a task: $text"
            if (many(Tables.task, "SELECT * FROM task WHERE fromId = ?", noteId).any { Words.plain(it.text) == Words.plain(text) }) return@write
            ask(AskKind.ADD_TASK, "Add “$text” as a task?", why, add, about = Kind.NOTE to noteId, projectId = projectId)
        }
    }

    private companion object {
        val DAY_WORDS: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}

package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.core.tasks.AutoTask
import dev.oneapp.core.tasks.ProjectName
import dev.oneapp.core.tasks.Quick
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
        // A line typed into a project is that project's task, unless the line names another.
        val filed = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL " +
            "AND fromId = ?") { it.bindText(1, noteId) }).map { it.toId }.filter { id -> projects.any { it.id == id } }.singleOrNull()
        for (line in lines) {
            val q = read(line, now, names)
            val projectId = q.projectId ?: filed
            val dueOn = q.dueOn?.let(LocalDate::parse)
            // A day that has passed makes nothing, whether it was a deadline or the day to do it.
            val date = dueOn ?: q.doOn?.let(LocalDate::parse)?.takeIf { it.isBefore(today) }
            val autoTasks = projects.firstOrNull { it.id == projectId }?.autoTasks == true
            val add = Action.AddTask(q.text, projectId = projectId, doOn = q.doOn, dueOn = q.dueOn, dueAt = q.dueAt, minutes = q.minutes,
                repeat = q.repeat, fromKind = Kind.NOTE, fromId = noteId)
            val why = if (dueOn != null) "Your note has a date: ${dueOn.format(DAY_WORDS)}." else "Your note reads like something to do."
            when (AutoTask.decide(date, today, autoTasks, alone, note.origin)) {
                AutoTask.Result.ADD -> runner.run(add, By.APP, why)
                AutoTask.Result.OFFER -> offer(note.id, add, q.text, projectId, why)
                AutoTask.Result.NOTHING -> Unit
            }
        }
    }

    /** The line without its "todo:". Another colon stays in the task's words: in a note it starts no sub-steps. */
    private fun read(line: String, now: LocalDateTime, names: List<ProjectName>): Quick {
        val q = QuickLine.parse(line.replace(TODO, "").replace(": ", "$COLON "), now, names)
        return q.copy(text = q.text.replace(COLON, ':'))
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
        val TODO = Regex("^(?:todo|to do)\\s*:\\s*", RegexOption.IGNORE_CASE)
        const val COLON = '\uFF1A'

        val DAY_WORDS: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
    }
}

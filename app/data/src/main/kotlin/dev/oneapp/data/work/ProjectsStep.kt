package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.Sleep
import dev.oneapp.core.projects.branch
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Words
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.actionOrNull
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.inWords

/** The night's step "projects": quiet projects fall asleep (P1.2), ignored suggestions fade (X1.2), a side branch is offered a project of its own (P1.3). */
class ProjectsStep(private val store: Store, private val settings: SettingsBook) {
    private val now get() = store.clock.now()

    suspend fun run() {
        sleep()
        holdAndRelease()
        fade()
        split()
    }

    private suspend fun sleep() {
        val mode = settings.get(Settings.aloneSleep)
        if (mode == "off") return
        val days = settings.get(Settings.projectSleepDays)
        val leftAlone = takenBack("set_project_state", Tables.project.name, now - days * DAY_MS)
        if (mode == "ask") return offerSleep(days, leftAlone)
        // Looked at inside the write, so a project I touch meanwhile is not put to sleep.
        var found: Project? = null
        store.quiet { found = quietOnes(days, leftAlone).firstOrNull() }
        val first = found ?: return
        store.write(By.APP, Action.SetProjectState(first.id, ProjectState.ASLEEP), "Nothing for $days days") {
            val quiet = quietOnes(days, leftAlone)
            if (quiet.isEmpty()) return@write
            did = "${inWords(quiet.map { it.title })} fell asleep"
            about = Kind.PROJECT to quiet.first().id
            quiet.forEach { put(Tables.project, it.copy(state = ProjectState.ASLEEP, stateSince = now, updatedAt = now)) }
        }
    }

    private suspend fun Store.Tx.quietOnes(days: Int, leftAlone: Set<String>): List<Project> =
        many(Tables.project, "SELECT * FROM project WHERE state = 'ACTIVE' AND deletedAt IS NULL ORDER BY title").filter { p ->
            p.id !in leftAlone && Sleep.quiet(p, many(Tables.task, "SELECT * FROM task WHERE projectId = ? AND deletedAt IS NULL", p.id),
                many(Tables.timer, "SELECT * FROM timer WHERE projectId = ? AND deletedAt IS NULL", p.id), days, now, store.clock.zone())
        }

    /** "Ask first": one question for each quiet spell of a project; the list of questions shows several together. */
    private suspend fun offerSleep(days: Int, leftAlone: Set<String>) {
        store.quiet {
            quietOnes(days, leftAlone).forEach {
                ask(AskKind.SLEEP_PROJECT, "${it.title} has been quiet. Put it to sleep?", "Nothing for $days days",
                    Action.SetProjectState(it.id, ProjectState.ASLEEP), about = Kind.PROJECT to it.id, projectId = it.id,
                    round = "${maxOf(it.lastWorkAt, it.stateSince)}")
            }
        }
    }

    /** Questions about a sleeping project wait in it; when it is awake again they come back with their full time. */
    private suspend fun holdAndRelease() {
        val fadeDays = settings.get(Settings.askFadeDays)
        store.quiet {
            val asks = many(Tables.ask, "SELECT * FROM ask WHERE state IN ('WAITING', 'HELD') AND deletedAt IS NULL")
            for (ask in asks) {
                if (ask.state == AskState.HELD) {
                    val project = ask.heldBy?.let { get(Tables.project, it) }
                    if (project?.state == ProjectState.ACTIVE) put(Tables.ask, ask.copy(state = AskState.WAITING, heldBy = null, fadesAt = now + fadeDays * DAY_MS))
                } else if (ask.kind != AskKind.SLEEP_PROJECT) {
                    val id = projectOf(ask) ?: continue
                    if (get(Tables.project, id)?.state == ProjectState.ASLEEP) put(Tables.ask, ask.copy(state = AskState.HELD, heldBy = id))
                }
            }
        }
    }

    private fun projectOf(ask: Ask): String? = if (ask.aboutKind == Kind.PROJECT) ask.aboutId
    else (runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull() as? Action.AddTask)?.projectId

    /** A suggestion I left alone goes; one in a sleeping project waits, and a woken one gets its full time again. */
    private suspend fun fade() {
        val before = now - settings.get(Settings.askFadeDays) * DAY_MS
        val leftAlone = takenBack("unlink_finding", Tables.link.name, 0)
        val old = mutableListOf<Link>()
        store.quiet {
            val suggested = many(Tables.link, "SELECT * FROM link WHERE role = 'HELPS' AND toKind = 'PROJECT' AND state = 'SUGGESTED' AND deletedAt IS NULL")
            for (link in suggested) {
                val project = get(Tables.project, link.toId) ?: continue
                if (project.state == ProjectState.ASLEEP || link.id in leftAlone) continue
                if (maxOf(link.createdAt, project.stateSince) <= before) old += link
            }
        }
        val first = old.firstOrNull() ?: return
        store.write(By.APP, Action.UnlinkFinding(first.fromId, first.toId)) {
            did = "Let ${old.size} ${if (old.size == 1) "suggestion" else "suggestions"} fade"
            about = Kind.FINDING to first.fromId
            for (link in old) {
                val fresh = get(Tables.link, link.id)?.takeIf { it.state == LinkState.SUGGESTED } ?: continue
                put(Tables.link, fresh.copy(state = LinkState.FADED, decidedAt = now))
            }
        }
    }

    /** At most one question about a split waits for a project, and a phrase is asked about once. */
    private suspend fun split() {
        val splitNotes = settings.get(Settings.splitNotes)
        store.quiet {
            val titles = many(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL").map { it.title.lowercase() }.toSet()
            for (project in many(Tables.project, "SELECT * FROM project WHERE state = 'ACTIVE' AND deletedAt IS NULL")) {
                val notes = many(Tables.note, "SELECT n.* FROM note n JOIN link l ON l.fromId = n.id WHERE l.toId = ? AND l.role = 'IN' " +
                    "AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND n.deletedAt IS NULL", project.id)
                val found = branch(project, notes, splitNotes, now) ?: continue
                if (found.words.lowercase() in titles) continue
                val asked = many(Tables.ask, "SELECT * FROM ask WHERE kind = 'SPLIT_PROJECT' AND aboutId = ?", project.id)
                if (asked.any { it.state == AskState.WAITING || phraseOf(it) == found.phrase }) continue
                val tasks = many(Tables.task, "SELECT * FROM task WHERE projectId = ? AND state IN ('OPEN', 'STARTED') AND deletedAt IS NULL", project.id)
                    .filter { " ${found.phrase} " in " ${Words.of(it.text).joinToString(" ")} " }
                ask(AskKind.SPLIT_PROJECT, "Make \"${found.words}\" its own project?", "${found.noteIds.size} notes here are about it.",
                    Action.SplitProject(project.id, found.words, found.noteIds, tasks.map { it.id }),
                    about = Kind.PROJECT to project.id, projectId = project.id, round = found.phrase)
            }
        }
    }

    private fun phraseOf(ask: Ask): String? =
        (runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull() as? Action.SplitProject)?.let { Words.of(it.title).joinToString(" ") }

    /** The rows of [table] that the app changed by this kind of action and I took back after [since]: the night leaves them alone. */
    private suspend fun takenBack(type: String, table: String, since: Long): Set<String> = store.db.logEntry()
        .many(RoomRawQuery("SELECT * FROM log WHERE \"by\" = 'APP' AND undo = 'DONE' AND undoneAt >= ? AND action LIKE ?") {
            it.bindLong(1, since); it.bindText(2, "{\"type\":\"$type\"%")
        })
        .filter { it.actionOrNull() != null }
        .flatMap { entry -> store.db.logChange().many(RoomRawQuery("SELECT * FROM log_change WHERE logId = ?") { it.bindText(1, entry.id) }) }
        .filter { it.table == table }.map { it.rowId }.toSet()
}

package dev.oneapp.data.action

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.Store

/**
 * Sleeping, waking, finishing, dropping and reopening a project (P1.4), and splitting a side branch off into its own project (P1.3).
 * Each one is a single write, so Undo puts back the state, the watch and the timers together.
 */
internal suspend fun ProjectActions.setProjectState(a: Action.SetProjectState, ctx: Ctx): Outcome {
    val project = ctx.store.get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
    val line = stateLine(a.state, project.state, project.title)
    val reason = blankToNull(a.reason)
    val ends = a.state == ProjectState.FINISHED || a.state == ProjectState.DROPPED
    val reopens = a.state == ProjectState.ACTIVE && (project.state == ProjectState.FINISHED || project.state == ProjectState.DROPPED)
    val log = ctx.store.write(ctx.by, a, ctx.why) {
        did = line; about = Kind.PROJECT to project.id
        // The same state again is no news: nothing to log or undo. Only a project that is being worked on can fall asleep,
        // so an old question about sleep, answered late, never reopens a finished one.
        if (project.state == a.state || (a.state == ProjectState.ASLEEP && project.state != ProjectState.ACTIVE)) return@write
        if (ends) {
            stopTimers(project.id, ctx.store.clock)
            reason?.let { text -> addReasonNote(project.id, text, ctx.by) }
            put(Tables.projectChange, ProjectChange(id = Ids.new(), projectId = project.id, what = ChangeKind.ENDED, reason = reason, at = now))
        }
        if (reopens) put(Tables.projectChange, ProjectChange(id = Ids.new(), projectId = project.id, what = ChangeKind.REOPENED, at = now))
        // Stopping timers counts their time as work, which rewrites the project: read it again before writing its state.
        val fresh = get(Tables.project, project.id) ?: throw CantDo("That project is gone.")
        if (ends) endWatches(project.id) else if (reopens) reopenWatches(project.id, ctx.by)
        put(Tables.project, fresh.copy(state = a.state, stateSince = now, endReason = if (ends) reason else if (reopens) null else fresh.endReason, updatedAt = now))
    }
    return Outcome(line, log, listOf(project.id))
}

private fun stateLine(to: ProjectState, from: ProjectState, title: String): String = when (to) {
    ProjectState.ASLEEP -> "Put $title to sleep"
    ProjectState.ACTIVE -> if (from == ProjectState.ASLEEP) "Woke $title" else "Opened $title again"
    ProjectState.FINISHED -> "Finished $title"
    ProjectState.DROPPED -> "Dropped $title"
}

/** Ends the timers that are still counting. Their time is kept as entries; nothing else of the project is touched. */
private suspend fun Store.Tx.stopTimers(projectId: String, clock: AppClock) {
    many(Tables.timer, "SELECT * FROM timer WHERE projectId = ? AND state IN ('RUNNING', 'PAUSED') AND kind IN ('COUNTDOWN', 'WORK') AND deletedAt IS NULL", projectId)
        .forEach { endTimer(it, clock, TimerState.DONE) }
}

/** What came out of it, kept as one note of mine in the project. */
private suspend fun Store.Tx.addReasonNote(projectId: String, text: String, by: By) {
    val noteId = Ids.new()
    put(Tables.note, Note(id = noteId, text = text, origin = NoteOrigin.TYPED, filing = Filing.BY_ME, createdAt = now, updatedAt = now))
    link(Kind.NOTE to noteId, Kind.PROJECT to projectId, LinkRole.IN, by)
}

/**
 * The watch of a project that ended is ended with it, by the app, so it can come back when the project does. One I had paused is ended
 * in my name and so stays off; one that was only planned never ran and is left as it is, so that reopening can't start it without my yes.
 */
private suspend fun Store.Tx.endWatches(projectId: String) {
    for (watch in watchesOf(projectId)) {
        if (watch.state == TopicState.ACTIVE || watch.state == TopicState.PAUSED) {
            val mine = watch.state == TopicState.PAUSED && watch.stateBy == By.ME
            put(Tables.topic, watch.copy(state = TopicState.ENDED, stateBy = if (mine) By.ME else By.APP, stateWhy = null, stateSince = now, nextCheckAt = null, updatedAt = now))
        }
    }
}

/** Only a watch the app ended comes back; one I ended stays ended. */
private suspend fun Store.Tx.reopenWatches(projectId: String, by: By) {
    for (watch in watchesOf(projectId)) {
        if (watch.state == TopicState.ENDED && watch.stateBy == By.APP) {
            put(Tables.topic, watch.copy(state = TopicState.ACTIVE, stateBy = by, stateWhy = null, stateSince = now, nextCheckAt = now,
                plan = watch.plan.copy(untilDate = null, untilEvent = null), updatedAt = now))
        }
    }
}

/** The project watches that come with a project: topics linked to it with FOR. */
private suspend fun Store.Tx.watchesOf(projectId: String): List<Topic> =
    many(Tables.link, "SELECT * FROM link WHERE toId = ? AND role = 'FOR' AND deletedAt IS NULL", projectId)
        .filter { it.fromKind == Kind.TOPIC }.mapNotNull { get(Tables.topic, it.fromId) }.filter { it.kind == TopicKind.PROJECT_WATCH }

/**
 * Splits the ticked notes and tasks of [Action.SplitProject.projectId] into a new project: one write.
 * Only notes filed in the project by an active link move; tasks that are in it move. A waiting split question for these notes is answered yes.
 */
internal suspend fun ProjectActions.splitProject(a: Action.SplitProject, ctx: Ctx): Outcome {
    val old = ctx.store.get(Tables.project, a.projectId) ?: throw CantDo("That project is gone.")
    val name = cleanName(a.title)
    val id = Ids.new()
    val line = "Made $name from ${old.title}"
    val log = ctx.store.write(ctx.by, a, ctx.why) {
        checkNameFree(name, exceptId = null)
        did = line; about = Kind.PROJECT to id
        // What is split off a sensitive project stays sensitive: its notes must not become free to leave the phone.
        put(Tables.project, Project(id = id, title = name, state = ProjectState.ACTIVE, stateSince = now, lastWorkAt = now, sensitive = old.sensitive,
            createdAt = now, updatedAt = now))
        link(Kind.PROJECT to id, Kind.PROJECT to old.id, LinkRole.SPLIT_FROM, ctx.by)
        for (noteId in a.noteIds.distinct()) {
            if (!isLinked(noteId, old.id, LinkRole.IN)) continue
            unlink(noteId, old.id, LinkRole.IN)
            link(Kind.NOTE to noteId, Kind.PROJECT to id, LinkRole.IN, ctx.by)
        }
        for (taskId in a.taskIds.distinct()) {
            val task = get(Tables.task, taskId)?.takeIf { it.projectId == old.id } ?: continue
            put(Tables.task, task.copy(projectId = id, updatedAt = now))
            // A timer that hasn't ended goes with its task, so its time is booked where the task is now. Time already counted stays.
            many(Tables.timer, "SELECT * FROM timer WHERE targetKind = 'TASK' AND targetId = ? AND state IN ('WAITING', 'RUNNING', 'PAUSED') AND deletedAt IS NULL", taskId)
                .forEach { put(Tables.timer, it.copy(projectId = id)) }
        }
        put(Tables.projectChange, ProjectChange(id = Ids.new(), projectId = old.id, what = ChangeKind.SPLIT, after = name, at = now))
        // The night asks about a split with these notes; once it is done by the sheet, that question is answered.
        for (ask in many(Tables.ask, "SELECT * FROM ask WHERE kind = 'SPLIT_PROJECT' AND state = 'WAITING' AND deletedAt IS NULL")) {
            val asked = runCatching { RowJson.decodeFromString(Action.serializer(), ask.action) }.getOrNull() as? Action.SplitProject ?: continue
            if (asked.projectId == old.id && asked.noteIds.any { it in a.noteIds }) put(Tables.ask, ask.copy(state = AskState.YES, decidedAt = now))
        }
    }
    return Outcome(line, log, listOf(id))
}

package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.MadeUp
import dev.oneapp.core.model.KeptRow
import dev.oneapp.core.search.searchEntryOf

/**
 * Puts made rows and their search entries straight into the database through the DAOs. This is the one way round Store, for tests
 * and the debug build's FillReceiver only: nothing is logged, undone or sent to the desktop copy.
 */
object Fill {
    /** True when no project, task, note, topic, finding or digest is stored at all. A debug fill goes in only then. */
    suspend fun isEmpty(db: AppDatabase): Boolean =
        db.project().many(RoomRawQuery("SELECT * FROM project LIMIT 1") {}).isEmpty() &&
            db.note().many(RoomRawQuery("SELECT * FROM note LIMIT 1") {}).isEmpty() &&
            db.task().many(RoomRawQuery("SELECT * FROM task LIMIT 1") {}).isEmpty() &&
            db.topic().many(RoomRawQuery("SELECT * FROM topic LIMIT 1") {}).isEmpty() &&
            db.finding().many(RoomRawQuery("SELECT * FROM finding LIMIT 1") {}).isEmpty() &&
            db.digest().many(RoomRawQuery("SELECT * FROM digest LIMIT 1") {}).isEmpty()

    /** Puts every row of [made], and a search entry for each row that can be found. */
    suspend fun into(db: AppDatabase, made: MadeUp.Made) {
        made.projects.forEach { db.project().add(it); search(db, it) }
        made.notes.forEach { db.note().add(it); search(db, it) }
        made.photos.forEach { db.photo().add(it) }
        made.tasks.forEach { db.task().add(it); search(db, it) }
        made.decisions.forEach { db.decision().add(it); search(db, it) }
        made.topics.forEach { db.topic().add(it); search(db, it) }
        made.sources.forEach { db.source().add(it); search(db, it) }
        made.findings.forEach { db.finding().add(it); search(db, it) }
        made.findingSources.forEach { db.findingSource().add(it) }
        made.digests.forEach { db.digest().add(it) }
        made.logs.forEach { db.logEntry().add(it) }
        made.opportunities.forEach { db.opportunity().add(it) }
        made.postIdeas.forEach { db.postIdea().add(it); search(db, it) }
        made.goals.forEach { db.goal().add(it); search(db, it) }
        made.milestones.forEach { db.milestone().add(it) }
        made.habits.forEach { db.habit().add(it) }
        made.habitDays.forEach { db.habitDay().add(it) }
        made.timeEntries.forEach { db.timeEntry().add(it) }
        made.links.forEach { db.link().add(it) }
    }

    private suspend fun search(db: AppDatabase, row: KeptRow) {
        searchEntryOf(row)?.let { db.search().put(it) }
    }
}

package dev.oneapp.data.query

import androidx.room.Dao
import androidx.room.Query
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TimeEntry
import dev.oneapp.core.model.Timer
import kotlinx.coroutines.flow.Flow

/** What the task screens and Today watch. Binned rows, and the tasks of a binned project, are never returned. */
@Dao interface TaskQueries {
    /** Every open or started task: what the short list is made from. */
    @Query("""
        SELECT * FROM task WHERE deletedAt IS NULL AND state IN ('OPEN', 'STARTED')
            AND (projectId IS NULL OR projectId IN (SELECT id FROM project WHERE deletedAt IS NULL))
        ORDER BY createdAt, id""")
    fun open(): Flow<List<Task>>

    @Query("SELECT * FROM project WHERE deletedAt IS NULL")
    fun projects(): Flow<List<Project>>

    @Query("SELECT * FROM task WHERE id = :id AND deletedAt IS NULL")
    fun task(id: String): Flow<Task?>

    /** The sub-steps of a task, in their order, done ones too. */
    @Query("SELECT * FROM task WHERE parentId = :parentId AND deletedAt IS NULL ORDER BY position, createdAt, id")
    fun steps(parentId: String): Flow<List<Task>>

    /** Timers that still have something to show: waiting, running, paused, or rung and not yet "Done". */
    @Query("SELECT * FROM timer WHERE deletedAt IS NULL AND state IN ('WAITING', 'RUNNING', 'PAUSED', 'RANG') ORDER BY fireAt, createdAt, id")
    fun timers(): Flow<List<Timer>>

    /** The same, about one thing. */
    @Query("SELECT * FROM timer WHERE targetKind = :kind AND targetId = :id AND deletedAt IS NULL AND state IN ('WAITING', 'RANG')")
    suspend fun timersOf(kind: Kind, id: String): List<Timer>

    /** A project's time, newest first: all of it, since its "Time" part adds it up. */
    @Query("SELECT * FROM time_entry WHERE projectId = :projectId AND deletedAt IS NULL ORDER BY day DESC, createdAt DESC, id")
    fun times(projectId: String): Flow<List<TimeEntry>>
}

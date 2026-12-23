package dev.oneapp.core.projects

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerKind
import dev.oneapp.core.model.TimerState
import org.junit.Test
import java.time.ZoneId
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepTest {
    private val zone = ZoneId.of("UTC")
    private val now = java.time.Instant.parse("2026-12-23T10:00:00Z").toEpochMilli()
    private val days = 30

    private fun project(lastWorkAt: Long = now - 31 * DAY_MS, stateSince: Long = lastWorkAt, state: ProjectState = ProjectState.ACTIVE) =
        Project(id = "p1", title = "Photo book", stateSince = stateSince, lastWorkAt = lastWorkAt, state = state, createdAt = 0, updatedAt = 0)

    private fun task(dueOn: String?, state: TaskState = TaskState.OPEN, projectId: String? = "p1") =
        Task(id = "t", text = "Print cover", projectId = projectId, dueOn = dueOn, state = state, createdAt = 0, updatedAt = 0)

    private fun timer(state: TimerState, projectId: String? = "p1") =
        Timer(id = "tm", kind = TimerKind.WORK, label = "Work", projectId = projectId, state = state, createdAt = 0)

    @Test fun thirtyOneQuietDaysFallsAsleep() {
        assertTrue(Sleep.quiet(project(), emptyList(), emptyList(), days, now, zone))
    }

    @Test fun aTaskDueInThreeDaysKeepsItAwake() {
        assertFalse(Sleep.quiet(project(), listOf(task("2026-12-26")), emptyList(), days, now, zone))
    }

    @Test fun aTimerRunningOrPausedKeepsItAwake() {
        assertFalse(Sleep.quiet(project(), emptyList(), listOf(timer(TimerState.RUNNING)), days, now, zone))
        assertFalse(Sleep.quiet(project(), emptyList(), listOf(timer(TimerState.PAUSED)), days, now, zone))
    }

    @Test fun openingItAgainStartsTheCountOver() {
        assertFalse(Sleep.quiet(project(stateSince = now), emptyList(), emptyList(), days, now, zone))
    }

    @Test fun asleepOrFinishedProjectsAreNotQuiet() {
        assertFalse(Sleep.quiet(project(state = ProjectState.ASLEEP), emptyList(), emptyList(), days, now, zone))
        assertFalse(Sleep.quiet(project(state = ProjectState.FINISHED), emptyList(), emptyList(), days, now, zone))
    }

    @Test fun tasksOfOtherProjectsOrDoneOnesDoNotKeepItAwake() {
        assertTrue(Sleep.quiet(project(), listOf(task("2026-12-26", projectId = "other")), emptyList(), days, now, zone))
        assertTrue(Sleep.quiet(project(), listOf(task("2026-12-26", state = TaskState.DONE)), emptyList(), days, now, zone))
        assertTrue(Sleep.quiet(project(), listOf(task("2026-12-31")), emptyList(), days, now, zone))
    }
}

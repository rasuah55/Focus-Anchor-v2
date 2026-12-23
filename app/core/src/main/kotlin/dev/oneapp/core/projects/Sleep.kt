package dev.oneapp.core.projects

import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Whether a quiet project may fall asleep. Only answers; the night step writes the change. */
object Sleep {
    private const val LOOK_AHEAD_DAYS = 7L

    /**
     * True when the project is active, has had no work for [days] days, has no open task dated from today to a week ahead,
     * and no timer running or paused. The count starts at the later of its last work and its last state change, so a project
     * that was just woken does not fall asleep the next night.
     */
    fun quiet(project: Project, openTasks: List<Task>, timers: List<Timer>, days: Int, now: Long, zone: ZoneId): Boolean {
        if (project.state != ProjectState.ACTIVE || project.deletedAt != null) return false
        val today = dayOf(now, zone)
        val since = dayOf(maxOf(project.lastWorkAt, project.stateSince), zone)
        if (ChronoUnit.DAYS.between(since, today) < days) return false
        val taskSoon = openTasks.any { t ->
            t.projectId == project.id && t.deletedAt == null && (t.state == TaskState.OPEN || t.state == TaskState.STARTED) &&
                (inWindow(t.dueOn, today) || inWindow(t.doOn, today))
        }
        val timerBusy = timers.any { it.projectId == project.id && it.deletedAt == null && (it.state == TimerState.RUNNING || it.state == TimerState.PAUSED) }
        return !taskSoon && !timerBusy
    }

    private fun inWindow(date: String?, today: LocalDate): Boolean {
        val day = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return !day.isBefore(today) && !day.isAfter(today.plusDays(LOOK_AHEAD_DAYS))
    }

    private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
}

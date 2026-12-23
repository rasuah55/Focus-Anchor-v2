package dev.oneapp.app.ui.tasks

import dev.oneapp.app.AppGraph
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Energy
import dev.oneapp.core.tasks.Item
import dev.oneapp.core.tasks.Next
import dev.oneapp.core.today
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** The chips under the Next card. Two are about the time a thing takes, two about the energy it needs. */
enum class ChipKind(val label: String) { FIFTEEN("15 minutes"), HOUR("An hour"), LOW("Low energy"), HIGH("Lots of energy") }

/** A chip is kept for three hours; swaps are kept for the day. */
const val CHIPS_HOURS = 3L

/** Swaps a day: five swaps give five new cards. The sixth stored key closes the card: "That's all that fits." */
const val SWAPS_A_DAY = 5

/** The stored keys that close the Next card for the day: six. */
const val CLOSED_AT = SWAPS_A_DAY + 1

/** The minutes a chip of time asks for, or null when no time chip is on. */
internal fun minutesOf(chips: Set<ChipKind>): Int? = when {
    ChipKind.FIFTEEN in chips -> 15
    ChipKind.HOUR in chips -> 60
    else -> null
}

internal fun energyOf(chips: Set<ChipKind>): Energy? = when {
    ChipKind.LOW in chips -> Energy.LOW
    ChipKind.HIGH in chips -> Energy.HIGH
    else -> null
}

/** The chips still on: stored as "time|CHIP,CHIP" in status next:chips, and read only for three hours. */
internal suspend fun readNextChips(graph: AppGraph, now: Long): Set<ChipKind> {
    val row = graph.status.get("next:chips")?.detail ?: return emptySet()
    if (!nextChipsOn(graph, now)) return emptySet()
    return row.substringAfter('|').split(',').filter { it.isNotBlank() }.mapNotNull { runCatching { ChipKind.valueOf(it) }.getOrNull() }.toSet()
}

internal suspend fun nextChipsOn(graph: AppGraph, now: Long): Boolean {
    val row = graph.status.get("next:chips")?.detail ?: return false
    val at = row.substringBefore('|').toLongOrNull() ?: return false
    return now - at < CHIPS_HOURS * 3_600_000L
}

/** The keys swapped away today, stored as "day|key,key" in status next:skipped. A new day starts with none. */
internal suspend fun readNextSkipped(graph: AppGraph, today: LocalDate): Set<String> {
    val row = graph.status.get("next:skipped")?.detail ?: return emptySet()
    if (row.substringBefore('|') != today.toString()) return emptySet()
    return row.substringAfter('|').split(',').filter { it.isNotBlank() }.toSet()
}

/** What Next would show right now, with the chips and the swaps as they are stored. Today and the Next card both read it. */
internal suspend fun pickNextNow(graph: AppGraph): Item? {
    val now = graph.clock.now()
    val today = graph.clock.today()
    val tasks = graph.db.taskQueries().open().first()
    val projects = graph.db.taskQueries().projects().first()
    val list = Next.list(tasks.map { it.toNext(graph.clock::dayOf) }, projects.map { it.toNext(graph.clock::dayOf) }, today, graph.settings.get(dev.oneapp.core.settings.Settings.taskListShort))
    val chips = readNextChips(graph, now)
    return Next.pick(list.shown + list.more, minutesOf(chips), energyOf(chips), readNextSkipped(graph, today))
}

/**
 * Start, for a task or a written step. A task gets a countdown of its own minutes (else the usual length) and is started; a step counts its
 * time on its project. Start on the Next card and Start on a row both use this, so they do the same thing.
 */
internal suspend fun startActions(graph: AppGraph, taskId: String?, projectId: String?, text: String, minutes: Int?): List<Action> =
    if (taskId != null) {
        listOf(
            Action.StartCountdown(minutes ?: graph.settings.get(Settings.countdownMinutes), label = text, targetKind = Kind.TASK, targetId = taskId),
            Action.SetTaskState(taskId, TaskState.STARTED),
        )
    } else listOfNotNull(projectId?.let { Action.StartWork(it) })

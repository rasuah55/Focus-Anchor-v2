package dev.oneapp.app.notify

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.ui.Route
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What a notification's button does. */
enum class Press { DONE, TOMORROW, HABIT_DONE, UNDO, STOP, PAUSE, RESUME, FIVE_MORE }

/** One button: [id] = the task, habit, timer or (for Undo) log entry, [tag] = the notification it is on, [day] = the habit's day. */
data class Tap(val press: Press, val id: String, val tag: String, val day: String = "")

/** One PendingIntent per thing and button: they differ in their data, or Android would hand out the same one twice. */
fun noticeButton(context: Context, tap: Tap): PendingIntent {
    val data = Uri.Builder().scheme("oneapp").authority("notice")
        .appendPath(tap.press.name).appendPath(tap.id).appendPath(tap.tag).appendPath(tap.day).build()
    val intent = Intent(context, NoticeReceiver::class.java).setData(data)
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

private fun tapOf(intent: Intent): Tap? {
    val parts = intent.data?.pathSegments ?: return null
    val press = Press.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return null
    if (parts.size < 3) return null
    return Tap(press, parts[1], parts[2], parts.getOrElse(3) { "" })
}

class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as OneApp
        if (app.updateFailed) return
        val pending: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val work = scope.launch {
            try {
                tapped(app.graph, intent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Notices", "A button failed: ${e.javaClass.simpleName}")
            }
        }
        // A tap that waits for a restore goes on by itself: Android gives a receiver only a few seconds.
        scope.launch {
            withTimeoutOrNull(RECEIVER_MS) { work.join() }
            pending?.finish()
        }
    }
}

private const val RECEIVER_MS = 8_000L
private val ANSWERED = setOf(Press.DONE, Press.TOMORROW, Press.HABIT_DONE, Press.UNDO)

// One tap after the other, so a second one finds what the first one did.
private val oneAtATime = Mutex()

/** Does what the same tap in the app does, by me, and says so in the notification. */
suspend fun tapped(graph: AppGraph, intent: Intent): Unit = oneAtATime.withLock {
    val tap = tapOf(intent) ?: return@withLock
    if (graph.store.shut.value) {
        // A ringing timer is silenced at once; the rest says that it waits.
        if (tap.press == Press.STOP) graph.notifier.silence(tap.id)
        else if (tap.press in ANSWERED) graph.notifier.answer(tap.tag, Words.WAITS, Route.Today)
    }
    graph.store.saving { act(graph, tap) }
}

private suspend fun act(graph: AppGraph, tap: Tap) {
    try {
        when (tap.press) {
            Press.DONE, Press.TOMORROW -> onTask(graph, tap)
            Press.HABIT_DONE -> onHabit(graph, tap)
            Press.UNDO -> graph.notifier.answer(tap.tag, graph.runner.run(Action.UndoEntry(tap.id)).line, Route.Today)
            Press.STOP, Press.PAUSE, Press.RESUME, Press.FIVE_MORE -> onTimer(graph, tap)
        }
    } catch (e: CantDo) {
        graph.notifier.answer(tap.tag, e.message.orEmpty(), Route.Today)
    }
}

private suspend fun onTask(graph: AppGraph, tap: Tap) {
    val task = graph.store.get(Tables.task, tap.id)
        ?.takeIf { it.state != TaskState.DROPPED && it.projectId?.let { id -> graph.store.get(Tables.project, id) == null } != true }
        ?: return graph.notifier.answer(tap.tag, Words.GONE, Route.Today)
    // A task I finished since isn't moved.
    val tomorrow = tap.press == Press.TOMORROW && task.state != TaskState.DONE
    val action = if (tomorrow) Action.EditTask(task.id, doOn = graph.clock.today().plusDays(1).toString())
    else Action.SetTaskState(task.id, TaskState.DONE)
    val word = if (tomorrow) Words.TOMORROW else Words.DONE
    val outcome = graph.runner.run(action)
    say(graph, tap, outcome, word, task.text, graph.sensitivity.of(Kind.TASK, task.id), Route.OneThing(Kind.TASK, task.id))
}

private suspend fun onHabit(graph: AppGraph, tap: Tap) {
    val habit = graph.store.get(Tables.habit, tap.id) ?: return graph.notifier.answer(tap.tag, Words.GONE, Route.Today)
    val outcome = graph.runner.run(Action.TickHabit(habit.id, tap.day, true))
    say(graph, tap, outcome, Words.DONE, habit.title, graph.sensitivity.of(Kind.HABIT, habit.id), Route.Today)
}

// The running notification follows the timer, and a ringing one goes. Words only where a project's time was counted.
private suspend fun onTimer(graph: AppGraph, tap: Tap) {
    when (tap.press) {
        Press.PAUSE -> graph.runner.run(Action.PauseTimer(tap.id))
        Press.RESUME -> graph.runner.run(Action.ResumeTimer(tap.id))
        Press.FIVE_MORE -> fiveMore(graph, tap.id)
        // Also when the timer is gone: Stop never leaves its notification behind.
        else -> try {
            val out = graph.runner.run(Action.StopTimer(tap.id))
            out.project?.let { stopped(graph, tap.id, out, it) }
        } finally {
            graph.notifier.silence(tap.id)
        }
    }
    graph.runningNotes.show()
}

// A tag of its own: the running notification's goes with the timer.
private suspend fun stopped(graph: AppGraph, timerId: String, outcome: Outcome, projectId: String) {
    val tag = "stopped:$timerId"
    val title = if (graph.sensitivity.of(Kind.PROJECT, projectId)) Words.STOPPED else outcome.line
    graph.notifier.stopped(tag, title, projectId, outcome.logId?.let { noticeButton(graph.context, Tap(Press.UNDO, it, tag)) })
}

/** A countdown gets a new one; a reminder is moved. A second tap finds the old one done and adds nothing. */
private suspend fun fiveMore(graph: AppGraph, timerId: String) {
    val timer = graph.store.get(Tables.timer, timerId) ?: return
    if (timer.state == TimerState.DONE) return
    val more = if (timer.kind == TimerKind.COUNTDOWN) Action.StartCountdown(MORE_MINUTES, timer.label, timer.targetKind, timer.targetId)
    else Action.SetReminder(graph.clock.now() + MORE_MINUTES * 60_000L, timer.label, timer.targetKind, timer.targetId)
    graph.runner.run(more)
    graph.runner.run(Action.StopTimer(timerId))
    graph.notifier.silence(timerId)
}

private const val MORE_MINUTES = 5

private fun say(graph: AppGraph, tap: Tap, outcome: Outcome, word: String, title: String, sensitive: Boolean, route: Route) {
    val logId = outcome.logId
    // Nothing changed and the answer with its Undo stands there already: a second tap leaves it.
    if (logId == null && offersUndo(graph.context, tap.tag)) return
    val line = if (sensitive) word else "$word: $title"
    graph.notifier.answer(tap.tag, line, route, logId?.let { noticeButton(graph.context, Tap(Press.UNDO, it, tap.tag)) })
}

private fun offersUndo(context: Context, tag: String): Boolean =
    context.getSystemService(NotificationManager::class.java).activeNotifications
        .any { n -> n.tag == tag && n.notification.actions?.any { it.title == Words.UNDO } == true }

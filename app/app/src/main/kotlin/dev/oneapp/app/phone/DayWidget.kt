package dev.oneapp.app.phone

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dev.oneapp.app.AppGraph
import dev.oneapp.app.OneApp
import dev.oneapp.app.R
import dev.oneapp.app.ShareActivity
import dev.oneapp.app.notify.Press
import dev.oneapp.app.notify.Tap
import dev.oneapp.app.notify.noticeButton
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.core.model.*
import dev.oneapp.core.today
import dev.oneapp.data.yourDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** "My day" on the home screen (K2.2). Does nothing while an update has failed. */
class DayWidget : AppWidgetProvider() {
    /** Sent when one is placed, and after the phone started or the app was updated. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as OneApp
        if (app.updateFailed) return
        app.graph.dayWidget.follow()
        val pending: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                drawSafely(app.graph)
            } finally {
                pending?.finish()
            }
        }
    }

    /** The last one was taken off the home screen. */
    override fun onDisabled(context: Context) {
        val app = context.applicationContext as OneApp
        if (!app.updateFailed) app.graph.dayWidget.stop()
    }
}

/** Draws the widget again when what it shows changes, while one is placed. [pause] holds the next drawing back for a second. */
class DayWidgetFollow(private val graph: AppGraph, private val pause: suspend () -> Unit = { delay(1_000) }) {
    private var job: Job? = null
    val following: Boolean get() = job?.isActive == true

    fun follow() {
        if (following || placed(graph.context).isEmpty()) return
        // Undispatched: it listens from this line on, so the tick that started the app is heard.
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch(start = CoroutineStart.UNDISPATCHED) {
            graph.store.changed.filter { tables -> tables.any { it in SHOWN_FROM } }.conflate().collect {
                drawSafely(graph)
                pause()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

// Tasks and digests, and what can make one of their lines sensitive or take it away.
private val SHOWN_FROM = listOf(Tables.task, Tables.project, Tables.digest, Tables.finding, Tables.topic, Tables.note, Tables.link).map { it.name }.toSet()

private fun placed(context: Context): IntArray =
    AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, DayWidget::class.java)) ?: IntArray(0)

private suspend fun drawSafely(graph: AppGraph) {
    try {
        drawDayWidget(graph)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("DayWidget", "Not drawn: ${e.javaClass.simpleName}")
    }
}

/** With no widget placed, nothing is read. */
suspend fun drawDayWidget(graph: AppGraph) {
    val ids = placed(graph.context)
    if (ids.isEmpty()) return
    val shown = dayShown(graph)
    val sizes = mapOf(SizeF(110f, 40f) to dayViews(graph.context, shown, small = true), SizeF(180f, 180f) to dayViews(graph.context, shown, small = false))
    AppWidgetManager.getInstance(graph.context).updateAppWidget(ids, RemoteViews(sizes))
}

/** At most three tasks of "Your day" and today's first headline. Nothing sensitive is in it. */
data class DayShown(val tasks: List<Task>, val headline: Finding?)

internal suspend fun dayShown(graph: AppGraph): DayShown {
    val tasks = graph.store.yourDay().filter { it.kind == Kind.TASK && !graph.sensitivity.of(Kind.TASK, it.id) }
        .take(3).mapNotNull { graph.store.get(Tables.task, it.id) }
    val digest = graph.db.findingQueries().digestOn(graph.clock.today().toString()).first()
    val headline = digest?.parts.orEmpty().flatMap { it.entries }.filter { it.kind == Kind.FINDING && it.groupIds.isEmpty() }
        .firstNotNullOfOrNull { entry ->
            graph.store.get(Tables.finding, entry.id)?.takeIf { it.state != FindingState.DISMISSED && !graph.sensitivity.of(Kind.FINDING, it.id) }
        }
    return DayShown(tasks, headline)
}

private val ROWS = listOf(
    Triple(R.id.row1, R.id.tick1, R.id.task1), Triple(R.id.row2, R.id.tick2, R.id.task2), Triple(R.id.row3, R.id.tick3, R.id.task3),
)

/** One of the two sizes. [small] = the bar alone. */
internal fun dayViews(context: Context, shown: DayShown, small: Boolean): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.day_widget)
    val add = Intent(context, ShareActivity::class.java).setAction(ShareActivity.NEW_NOTE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    views.setOnClickPendingIntent(R.id.add, PendingIntent.getActivity(context, 0, add, PendingIntent.FLAG_IMMUTABLE))
    if (small) return views
    ROWS.forEachIndexed { i, (row, tick, line) ->
        val task = shown.tasks.getOrNull(i)
        views.setViewVisibility(row, if (task == null) View.GONE else View.VISIBLE)
        if (task == null) return@forEachIndexed
        views.setTextViewText(line, task.text)
        views.setOnClickPendingIntent(line, open(context, Route.OneThing(Kind.TASK, task.id)))
        // A drawing over the old one keeps the box as it was left: the task in this row now is not ticked.
        views.setCompoundButtonChecked(tick, false)
        views.setContentDescription(tick, "Done: ${task.text}")
        views.setOnClickPendingIntent(tick, noticeButton(context, Tap(Press.DONE, task.id, "widget:${task.id}")))
    }
    views.setViewVisibility(R.id.none, if (shown.tasks.isEmpty()) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.headline, if (shown.headline == null) View.GONE else View.VISIBLE)
    shown.headline?.let {
        views.setTextViewText(R.id.headline, it.title)
        views.setOnClickPendingIntent(R.id.headline, open(context, Route.OneThing(Kind.FINDING, it.id)))
    }
    return views
}

private fun open(context: Context, route: Route): PendingIntent =
    PendingIntent.getActivity(context, 0, openIntent(context, route), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

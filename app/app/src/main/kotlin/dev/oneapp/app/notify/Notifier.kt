package dev.oneapp.app.notify

import android.app.Notification
import androidx.core.app.NotificationCompat
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import dev.oneapp.app.R
import dev.oneapp.app.notify.Words.Lead
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.openIntent
import dev.oneapp.app.work.RingActivity
import dev.oneapp.app.work.RingService
import dev.oneapp.app.work.RingState
import dev.oneapp.core.AppClock
import dev.oneapp.core.digest.Quiet
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** A task or an opportunity with a date I can be reminded of. [setOn] = the day the date was set; [madeIntoTask] = a task is announcing it. */
data class Due(val kind: DueKind, val id: String, val title: String, val day: LocalDate, val sensitive: Boolean = false,
    val setOn: LocalDate? = null, val madeIntoTask: Boolean = false)

enum class DueKind { TASK, OPPORTUNITY }

/**
 * Every notification the app shows, and nothing else does. Each kind checks its own switch first.
 * Deadlines, the digest and big news wait during quiet hours; timers, reminders, habits and study come through.
 */
class Notifier(private val context: Context, private val settings: SettingsBook, private val status: StatusBook, private val clock: AppClock) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        Channel.entries.forEach { c -> manager.createNotificationChannel(NotificationChannel(c.id, c.label, c.importance)) }
    }

    /** Posts what is due today: a week before (or late, if the phone was off) and the day before, once each. Returns the number posted. */
    suspend fun deadlines(items: List<Due>): Int {
        if (!settings.get(Settings.notifyDeadlines) || inQuiet()) return 0
        val today = clock.today()
        val picks = items.filterNot { it.kind == DueKind.OPPORTUNITY && it.madeIntoTask }
            .mapNotNull { d -> lead(d, today)?.let { d to it } }
            .filter { (d, lead) -> status.get(mark(d, lead)) == null }
        if (picks.isEmpty()) return 0
        if (picks.size == 1) {
            val (d, lead) = picks.single()
            val title = if (d.sensitive) Words.SENSITIVE_TITLE else Words.dueTitle(d.kind == DueKind.OPPORTUNITY, lead)
            val text = if (d.sensitive) null else "${d.title} · ${Words.date(d.day)}"
            val tag = "due:${d.kind}:${d.id}"
            val buttons = if (d.kind == DueKind.TASK) taskButtons(d.id, tag) else emptyList()
            post(Channel.DEADLINES, tag, title, text, Route.OneThing(kindOf(d), d.id), buttons = buttons)
        } else {
            val names = picks.map { (d, _) -> if (d.sensitive) Words.SENSITIVE_IN_LIST else d.title }
            val route = if (picks.all { it.first.kind == DueKind.OPPORTUNITY }) Route.Opportunities else Route.Tasks
            post(Channel.DEADLINES, "dates", Words.many(picks.size), Words.names(names), route)
        }
        picks.forEach { (d, lead) -> status.ok(mark(d, lead), today.toString()) }
        return 1
    }

    /** Today's digest is ready, with its standing line. False when it was not shown: switched off, or the quiet hours. */
    suspend fun digest(day: LocalDate, standing: String): Boolean {
        if (!settings.get(Settings.notifyDigest) || inQuiet()) return false
        post(Channel.DIGEST, "digest:$day", Words.DIGEST_TITLE, standing, Route.DigestOf(day.toString()))
        return true
    }

    /** One big-news finding: its topic, then its line. False when it was not shown: switched off, or the quiet hours. */
    suspend fun bigNews(findingId: String, topic: String, line: String, sensitive: Boolean): Boolean {
        if (!settings.get(Settings.notifyBigNews) || inQuiet()) return false
        if (sensitive) post(Channel.BIG_NEWS, "news:$findingId", Words.SENSITIVE_BIG_NEWS, null, Route.OneThing(Kind.FINDING, findingId))
        else post(Channel.BIG_NEWS, "news:$findingId", topic, line, Route.OneThing(Kind.FINDING, findingId))
        return true
    }

    /** A countdown or reminder that rings: its label, then "Time's up" or "Reminder". Returns what was posted; null when switched off. */
    suspend fun ringing(timerId: String, label: String, countdown: Boolean, sensitive: Boolean): Notification? {
        if (!settings.get(Settings.notifyTimers)) return null
        val title = if (sensitive) Words.SENSITIVE_TITLE else label
        val text = if (sensitive) null else if (countdown) Words.TIMES_UP else Words.REMINDER
        val tag = "ring:$timerId"
        val screen = PendingIntent.getActivity(context, tag.hashCode(), RingActivity.intent(context, RingState(timerId, title, text)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val buttons = listOf(
            Words.STOP to noticeButton(context, Tap(Press.STOP, timerId, tag)),
            Words.FIVE_MORE to noticeButton(context, Tap(Press.FIVE_MORE, timerId, tag)),
        )
        val note = build(Channel.TIMERS, tag, title, text, Route.OneThing(Kind.TIMER, timerId), buttons = buttons)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(screen, true)
            .setAutoCancel(false)
            // The service shows it a second time; that one is quiet.
            .setOnlyAlertOnce(true)
            .build()
        // By id alone, as a service shows it.
        manager.notify(RingService.noteId(timerId), note)
        return note
    }

    /** Takes a ringing timer's notification away. While it still rings, its service does that. */
    fun silence(timerId: String) = manager.cancel(RingService.noteId(timerId))

    /** The start of a running timer's notification (RunningNotes). */
    fun timerNote(): NotificationCompat.Builder = NotificationCompat.Builder(context, Channel.TIMERS.id)
        .setSmallIcon(R.drawable.ic_notify)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setOnlyAlertOnce(true)

    /** A timer that was for an hour ago or more, up to a day: said without sound. [at] = when it was for, [taskId] = the task it was about. */
    suspend fun missed(timerId: String, label: String, at: Long, sensitive: Boolean, taskId: String? = null) {
        if (!settings.get(Settings.notifyTimers)) return
        val route = Route.OneThing(Kind.TIMER, timerId)
        val tag = "ring:$timerId"
        val buttons = taskId?.let { taskButtons(it, tag) }.orEmpty()
        if (sensitive) return post(Channel.TIMERS, tag, Words.SENSITIVE_TITLE, null, route, silent = true, buttons = buttons)
        val forWhen = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), clock.zone())
        post(Channel.TIMERS, tag, label, Words.missed(forWhen, clock.today()), route, silent = true, buttons = buttons)
    }

    /** A habit's reminder: no sound, it opens Today. */
    suspend fun habit(habitId: String, title: String, sensitive: Boolean) {
        if (!settings.get(Settings.notifyTimers)) return
        val tag = "habit:$habitId"
        // The tick is for the day of the reminder, also when I tap after midnight.
        val done = listOf(Words.DONE to noticeButton(context, Tap(Press.HABIT_DONE, habitId, tag, clock.today().toString())))
        if (sensitive) post(Channel.TIMERS, tag, Words.SENSITIVE_TITLE, null, Route.Today, silent = true, buttons = done)
        else post(Channel.TIMERS, tag, title, Words.HABIT_TEXT, Route.Today, silent = true, buttons = done)
    }

    /** A study subject's reminder: "3 study questions", then the subject. No sound. */
    suspend fun study(subjectId: String, subject: String, count: Int, sensitive: Boolean) {
        if (!settings.get(Settings.notifyTimers)) return
        if (sensitive) post(Channel.TIMERS, "study:$subjectId", Words.SENSITIVE_TITLE, null, Route.Study(subjectId), silent = true)
        else post(Channel.TIMERS, "study:$subjectId", Words.studyTitle(count), subject, Route.Study(subjectId), silent = true)
    }

    /** What a notification says once one of its buttons was tapped: under the same tag, without sound, gone after 10 seconds. */
    fun answer(tag: String, title: String, route: Route, undo: PendingIntent? = null) {
        val channel = if (tag.startsWith("due:")) Channel.DEADLINES else Channel.TIMERS
        post(channel, tag, title, null, route, silent = true, buttons = listOfNotNull(undo?.let { Words.UNDO to it }), goneAfter = ANSWER_MS)
    }

    /** A project's timer stopped from its notice: what was counted, **Add a line** and Undo. */
    fun stopped(tag: String, title: String, projectId: String, undo: PendingIntent?) {
        val route = Route.ProjectOf(projectId)
        val line = PendingIntent.getActivity(context, "line:$tag".hashCode(), openIntent(context, route.copy(line = true)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        post(Channel.TIMERS, tag, title, null, route, silent = true,
            buttons = listOfNotNull(Words.ADD_LINE to line, undo?.let { Words.UNDO to it }), goneAfter = ANSWER_MS)
    }

    private fun taskButtons(taskId: String, tag: String) = listOf(
        Words.DONE to noticeButton(context, Tap(Press.DONE, taskId, tag)),
        Words.TOMORROW to noticeButton(context, Tap(Press.TOMORROW, taskId, tag)),
    )

    /** The lead a date is due for today, if one is still to be posted: a week before (not if it was set under a week ahead), or the day before. */
    private fun lead(d: Due, today: LocalDate): Lead? {
        val left = ChronoUnit.DAYS.between(today, d.day)
        val setShort = d.setOn != null && ChronoUnit.DAYS.between(d.setOn, d.day) < 7
        return when {
            left == 1L -> Lead.TOMORROW
            left in 2..7 && !setShort -> Lead.WEEK
            else -> null
        }
    }

    // The day is part of the mark: a moved date is announced again.
    private fun mark(d: Due, lead: Lead): String = "notice:due:${d.kind}:${d.id}:${d.day}:$lead"

    private fun kindOf(d: Due): Kind = if (d.kind == DueKind.TASK) Kind.TASK else Kind.FINDING

    private suspend fun inQuiet(): Boolean {
        val from = LocalTime.parse(settings.get(Settings.quietFrom))
        val until = LocalTime.parse(settings.get(Settings.quietUntil))
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(clock.now()), clock.zone())
        return Quiet.until(now, from, until) != null
    }

    private fun post(channel: Channel, tag: String, title: String, text: String?, route: Route, silent: Boolean = false,
        buttons: List<Pair<String, PendingIntent>> = emptyList(), goneAfter: Long? = null) {
        val note = build(channel, tag, title, text, route, silent, buttons)
        goneAfter?.let { note.setTimeoutAfter(it) }
        manager.notify(tag, 0, note.build())
    }

    private fun build(channel: Channel, tag: String, title: String, text: String?, route: Route, silent: Boolean = false,
        buttons: List<Pair<String, PendingIntent>> = emptyList()): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(context, tag.hashCode(), openIntent(context, route),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(silent)
            .apply { buttons.forEach { (label, tap) -> addAction(0, label, tap) } }
    }

    private companion object {
        const val ANSWER_MS = 10_000L
    }

    private enum class Channel(val id: String, val label: String, val importance: Int) {
        DEADLINES("deadlines", "Deadlines", NotificationManager.IMPORTANCE_DEFAULT),
        DIGEST("digest", "Digest", NotificationManager.IMPORTANCE_DEFAULT),
        BIG_NEWS("bignews", "Big news", NotificationManager.IMPORTANCE_DEFAULT),
        TIMERS("timers", "Timers and reminders", NotificationManager.IMPORTANCE_HIGH),
        WORK("work", "Work in the background", NotificationManager.IMPORTANCE_LOW),
    }
}

package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.digest.Likes
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.actionOrNull
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.computedWeight
import dev.oneapp.data.action.nextStep
import dev.oneapp.data.action.signalsOf
import dev.oneapp.data.action.tasteLabel
import dev.oneapp.data.action.writeTaste
import java.time.LocalDate
import kotlin.math.abs

private const val MARK = "likes"
private const val WORTH_SAYING = 0.2
private const val HELD_DAYS = 30
private const val MIN_SIGNALS = 5

/**
 * The night's step "likes" (L2.1): every weight I haven't set myself moves toward what my taps say, by 0.1 a night at most.
 * With "ask first" it only asks, once per topic and month; with "off" it does nothing.
 */
class LikesStep(private val store: Store, private val settings: SettingsBook, private val status: StatusBook) {
    private val now get() = store.clock.now()

    suspend fun run(day: String) {
        val mode = settings.get(Settings.aloneLearn)
        if (mode == "off") return
        // All of it or none of it, together with the mark: a night cut off in the middle moves no weight twice.
        store.db.withTransaction {
            if (status.get(MARK)?.detail?.let { it >= day } == true) return@withTransaction
            for (id in tasteIds()) if (mode == "ask") offer(id, day) else move(id)
            status.ok(MARK, day)
        }
    }

    /** One weight as it is tonight. opened of shown = the findings behind it in the last 7 days. */
    private class Case(val label: String, val old: Double, val target: Double, val asked: Boolean, val past: Double, val opened: Int, val shown: Int)

    private suspend fun tasteIds(): Set<String> {
        val ids = LinkedHashSet<String>()
        store.quiet {
            many(Tables.taste, "SELECT * FROM taste WHERE deletedAt IS NULL").forEach { ids += it.id }
            for (s in many(Tables.signal, "SELECT * FROM signal WHERE deletedAt IS NULL ORDER BY at")) {
                s.topicId?.let { ids += "topic:$it" }
                s.sourceId?.let { ids += "source:$it" }
                if (s.itemKind == Kind.FINDING) get(Tables.finding, s.itemId)?.let { ids += "kind:${it.kind.name}" }
            }
        }
        return ids
    }

    /** null = not for the app to change: I set it myself, or its topic or source is gone. */
    private suspend fun look(id: String): Case? {
        var case: Case? = null
        store.quiet {
            val row = get(Tables.taste, id)
            if (row?.by == By.ME) return@quiet
            val label = tasteLabel(id) ?: return@quiet
            val signals = signalsOf(id)
            val weekAgo = now - 7 * DAY_MS
            val enoughThen = many(Tables.signal, "SELECT * FROM signal WHERE deletedAt IS NULL AND at <= ? LIMIT $MIN_SIGNALS", "$weekAgo").size >= MIN_SIGNALS
            val past = if (enoughThen) Likes.of(signals.filter { it.at <= weekAgo }, weekAgo) else 0.0
            val asked = signals.any { (it.kind == SignalKind.MORE || it.kind == SignalKind.LESS) && it.at > (row?.updatedAt ?: 0) }
            val week = behind(id).filter { (it.lastShownAt ?: 0) > weekAgo || (it.openedAt ?: 0) > weekAgo }
            case = Case(label, row?.weight ?: 0.0, computedWeight(id), asked, past, week.count { (it.openedAt ?: 0) > weekAgo }, week.size)
        }
        return case
    }

    private suspend fun Store.Tx.behind(id: String): List<Finding> = when {
        id.startsWith("topic:") -> many(Tables.finding, "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL", id.removePrefix("topic:"))
        id.startsWith("source:") -> many(Tables.finding,
            "SELECT * FROM finding WHERE deletedAt IS NULL AND id IN (SELECT findingId FROM finding_source WHERE sourceId = ? AND role = 'MAIN')",
            id.removePrefix("source:"))
        else -> many(Tables.finding, "SELECT * FROM finding WHERE kind = ? AND deletedAt IS NULL", id.removePrefix("kind:"))
    }

    private suspend fun move(id: String) {
        val case = look(id) ?: return
        val undone = undoneMove(id)
        if (undone != null) return putBack(id, case, undone)
        val weight = Likes.nightly(case.old, case.target, case.asked)
        if (abs(weight - case.old) < 1e-9) return
        // "Showing more: you opened 0 of 5" explains nothing, so that move is made without a line.
        if (abs(weight - case.past) >= WORTH_SAYING && case.shown > 0 && !(weight > case.past && case.opened == 0) && !saidThisWeek(id)) {
            store.write(By.APP, Action.SetTaste(id, weight)) {
                did = "Showing ${if (weight > case.past) "more" else "less"} about ${case.label}: you opened ${case.opened} of ${case.shown}"
                writeTaste(id, case.label, weight, By.APP)
            }
        } else store.quiet { writeTaste(id, case.label, weight, By.APP) }
    }

    /** "Ask first": one question for a topic and a month, when my taps point well away from where its weight stands. */
    private suspend fun offer(id: String, day: String) {
        if (!id.startsWith("topic:")) return
        val case = look(id) ?: return
        if (abs(case.target - case.old) < WORTH_SAYING || case.shown == 0 || undoneMove(id) != null) return
        val up = case.target > case.old
        if (up && case.opened == 0) return
        val step = nextStep(case.old, up)
        if (step == case.old) return
        val topicId = id.removePrefix("topic:")
        val month = day.take(7)
        val monthStart = LocalDate.parse("$month-01").atStartOfDay(store.clock.zone()).toInstant().toEpochMilli()
        store.quiet {
            if (many(Tables.ask, "SELECT * FROM ask WHERE kind = 'TASTE' AND aboutId = ? AND createdAt >= ?", topicId, "$monthStart").isNotEmpty()) return@quiet
            ask(AskKind.TASTE, "Show ${if (up) "more" else "less"} about ${case.label}?", "You opened ${case.opened} of ${case.shown}.",
                Action.SetTaste(id, step), about = Kind.TOPIC to topicId, round = month)
        }
    }

    /** The app's own lines about this weight, newest first. */
    private suspend fun linesAbout(id: String): List<LogEntry> {
        var lines = emptyList<LogEntry>()
        store.quiet {
            lines = many(Tables.log, "SELECT * FROM log WHERE action LIKE '%set_taste%' AND at > ? ORDER BY at DESC", "${now - 2 * HELD_DAYS * DAY_MS}")
                .filter { it.by == By.APP && (it.actionOrNull() as? Action.SetTaste)?.tasteId == id }
        }
        return lines
    }

    private suspend fun saidThisWeek(id: String): Boolean = linesAbout(id).any { it.at > now - 7 * DAY_MS }

    /** A move of the app's that I took back less than 30 days ago. */
    private suspend fun undoneMove(id: String): LogEntry? = linesAbout(id).firstOrNull { it.undo == Undo.DONE && (it.undoneAt ?: 0) > now - HELD_DAYS * DAY_MS }

    /** Undo can't reach a weight that moved on after its line, so the step puts it back where it was before that line, and holds it there. */
    private suspend fun putBack(id: String, case: Case, undone: LogEntry) {
        val before = store.db.logChange().many(RoomRawQuery("SELECT * FROM log_change WHERE logId = ?") { it.bindText(1, undone.id) })
            .firstOrNull { it.table == Tables.taste.name }?.before ?: return
        val weight = Tables.taste.fromJson(RowJson.parseToJsonElement(before) as kotlinx.serialization.json.JsonObject).weight
        if (abs(weight - case.old) > 1e-9) store.quiet { writeTaste(id, case.label, weight, By.APP) }
    }
}

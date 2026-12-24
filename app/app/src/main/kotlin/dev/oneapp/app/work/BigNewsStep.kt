package dev.oneapp.app.work

import androidx.room.RoomRawQuery
import dev.oneapp.app.notify.Notifier
import dev.oneapp.core.AppClock
import dev.oneapp.core.digest.BigCandidate
import dev.oneapp.core.digest.BigNews
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.flow.first

/** Every two hours: what counts as big news among the last day's findings, each told once (T3.2). */
class BigNewsStep(
    private val store: Store, private val status: StatusBook, private val settings: SettingsBook, private val sensitivity: Sensitivity,
    private val notifier: Notifier, private val clock: AppClock,
) {
    suspend fun run() {
        val today = clock.today().toString()
        val told = status.all().first().filter { it.id.startsWith(MARK) }
        val announced = told.map { it.id }.toSet()
        val findings = store.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE state = 'NEW' AND openedAt IS NULL AND reportedAt IS NULL AND deletedAt IS NULL AND foundAt >= ${clock.now() - DAY_MS}",
        ))
        val decisive = decisive()
        val candidates = findings.map { candidate(it, it.id in decisive, MARK + it.id in announced) }
        val picked = BigNews.pick(candidates, told.count { it.detail == today }, settings.get(Settings.bigNewsPerDay))
        for (id in picked) {
            val finding = findings.first { it.id == id }
            val topic = finding.topicId?.let { store.get(Tables.topic, it) }?.title ?: NO_TOPIC
            // Not shown (switched off, or the quiet hours) is not marked: it goes out later.
            if (notifier.bigNews(id, topic, finding.title, sensitivity.of(Kind.FINDING, id))) status.ok(MARK + id, today)
        }
    }

    private suspend fun candidate(finding: Finding, touchesDecision: Boolean, announced: Boolean): BigCandidate {
        val now = clock.now()
        val items = finding.topicId?.let { topicId ->
            store.db.item().many(RoomRawQuery("SELECT * FROM item WHERE topicId = ? AND state != 'DROPPED'") { it.bindText(1, topicId) })
        }.orEmpty()
        val history = items.minOfOrNull { it.seenAt }?.let { ((now - it) / DAY_MS).toInt() } ?: 0
        // The usual day is the mean of the 14 days before the last 24 hours, or of as many as there are.
        val before = items.count { it.seenAt >= now - (USUAL_DAYS + 1) * DAY_MS && it.seenAt < now - DAY_MS }
        val usual = before.toDouble() / (history - 1).coerceIn(1, USUAL_DAYS)
        val new = items.count { it.seenAt >= now - DAY_MS }
        return BigCandidate(finding.id, finding.confirms, new, usual, history, touchesDecision, finding.trust, announced)
    }

    /** The findings that touch a decision which stands, in a project that is active. */
    private suspend fun decisive(): Set<String> = store.db.daoOf(Tables.link).many(RoomRawQuery(
        "SELECT l.* FROM link l JOIN decision d ON d.id = l.toId JOIN project p ON p.id = d.projectId " +
            "WHERE l.role = 'CHANGES' AND l.state = 'ACTIVE' AND l.deletedAt IS NULL AND d.state = 'STANDS' AND d.deletedAt IS NULL " +
            "AND p.state = 'ACTIVE' AND p.deletedAt IS NULL",
    )).map { it.fromId }.toSet()

    private companion object {
        const val MARK = "big:"
        const val NO_TOPIC = "Big news"
        const val DAY_MS = 24 * 3_600_000L
        const val USUAL_DAYS = 14
    }
}

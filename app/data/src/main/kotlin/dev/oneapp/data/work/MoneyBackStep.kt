package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Level
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import java.time.LocalDate
import java.time.YearMonth

/** What the night may rewrite by AI once money is back: the cards of the last 14 days, important or with a deadline ahead, 20 at most (C2.2). */
const val MONEY_BACK_CARDS = 20
private const val MONEY_BACK_DAYS = 14
private const val IMPORTANT = 0.6

/**
 * The findings the AI should rewrite once money is back: written by the rules, not dismissed or reported, found in the last 14 days,
 * and either important or with a deadline ahead. Deadlines come first, soonest first; then the most important.
 */
fun toRedo(findings: List<Finding>, today: LocalDate, now: Long): List<String> {
    val since = now - MONEY_BACK_DAYS * DAY_MS
    val todayText = today.toString()
    return findings
        .filter { it.by == WroteBy.RULES && it.state != FindingState.DISMISSED && it.reportedAt == null && it.foundAt >= since }
        .filter { it.importance >= IMPORTANT || it.deadline?.let { due -> due >= todayText } == true }
        .sortedWith(compareBy<Finding> { it.deadline == null }.thenBy { it.deadline }.thenByDescending { it.importance }.thenBy { it.id })
        .take(MONEY_BACK_CARDS)
        .map { it.id }
}

/**
 * The night's step "moneyback" (C2.2). Below NORMAL it keeps money:said and remembers the low month; at the first night back at NORMAL
 * or CAREFUL it has the cards written again and writes one line. Nothing is written twice: the memory is emptied with that line.
 * rewrite gets the ids to write again and says how many it wrote; when none is written the memory stays, for the next night.
 */
class MoneyBackStep(
    private val store: Store,
    private val settings: SettingsBook,
    private val status: StatusBook,
    private val money: MoneyBook,
    private val rewrite: suspend (List<String>) -> Int,
) {
    suspend fun run(day: String) {
        if (!settings.get(Settings.aiOn)) return
        val today = LocalDate.parse(day)
        val now = store.clock.now()
        val level = money.now().level
        val month = YearMonth.from(today).toString()
        val said = status.get(SAID)
        val memory = status.get(MEMORY)
        // Today's line may have said it was low on a day no night saw it: that counts too, unless it was caught up since.
        val saidLow = said?.detail?.split(':')?.getOrNull(1) in setOf(Level.TIGHT.name, Level.NONE.name) &&
            (said?.lastOkAt ?: 0) > (memory?.lastOkAt ?: 0)
        // The day in money:said is the one day Today shows the line: it stays for its month and level.
        if (level != Level.NORMAL && said?.detail?.startsWith("$month:${level.name}:") != true) status.ok(SAID, "$month:${level.name}:$today")
        if (level == Level.TIGHT || level == Level.NONE) {
            if (memory?.detail == null) status.ok(MEMORY, month)
            return
        }
        if (memory?.detail == null && !saidLow) return
        val ids = toRedo(recent(now), today, now)
        if (ids.isEmpty()) {
            status.ok(MEMORY, null)
            return
        }
        val written = rewrite(ids)
        if (written == 0) return
        // The line and the emptied memory together, so a night cut off here says it once.
        store.db.withTransaction {
            store.write(By.APP, Action.BuildDigest(day)) {
                did = "Wrote up $written ${if (written == 1) "finding" else "findings"} now there's money again"
                undo = Undo.NEVER
            }
            status.ok(MEMORY, null)
        }
    }

    private suspend fun recent(now: Long): List<Finding> = store.db.daoOf(Tables.finding).many(
        RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL AND foundAt >= ?") { it.bindLong(1, now - MONEY_BACK_DAYS * DAY_MS) })

    private companion object {
        const val SAID = "money:said"
        const val MEMORY = "moneyback"
    }
}

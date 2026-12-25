package dev.oneapp.core.status

import dev.oneapp.core.money.Level
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Today's one line. part = the status it opens in Log and status; said = what to keep as status money:said, or null. */
class Notice(val text: String, val part: String, val said: String?)

/** What notice() reads. Times are epoch milliseconds; null = not that, or not any more. */
data class NoticeFacts(
    val zone: ZoneId,
    val money: Level,
    val lastMoneySaid: String?,                 // status money:said, such as "2026-12:NONE:2026-12-22"
    val offlineSince: Long?,                    // when the phone lost its connection; null = online
    val aiOn: Boolean,
    val aiFailingSince: Long?,                  // when AI stopped answering; null = answering
    val brokenSources: Int,
    val lastSearchOkAt: Long?,                  // last search that worked; null = never
    val backupFolder: Boolean,
    val lastBackupAt: Long?,                    // null = no backup yet
    val desktopOn: Boolean,
    val lastDesktopAt: Long?,                   // null = no copy made yet
    val desktopLateDays: Int,
)

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** What was said about money: "2026-12:NONE:2026-12-22" = month, level, day. */
private class Said(val month: String, val level: Level, val day: String) {
    companion object {
        fun of(text: String?): Said? {
            val parts = text?.split(':') ?: return null
            if (parts.size != 3) return null
            val level = runCatching { Level.valueOf(parts[1]) }.getOrNull() ?: return null
            return Said(parts[0], level, parts[2])
        }
    }
}

/** What is off while money is short (C2), or null while nothing is. */
fun offWords(level: Level): String? = when (level) {
    Level.NORMAL -> null
    Level.CAREFUL -> "Digs are off until the 1st."
    Level.TIGHT, Level.NONE -> "Digs, paid searches and long reading are off until the 1st."
}

private val numberWords = listOf("", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten")

/**
 * The one line for Today: the first rule that holds, in the order of the sheet. A money line shows on one day only for its month and level.
 * Each line is for something I can act on; nothing here is a fault count.
 */
fun notice(f: NoticeFacts, now: Long): Notice? {
    val today: LocalDate = Instant.ofEpochMilli(now).atZone(f.zone).toLocalDate()
    val month = YearMonth.from(today).toString()
    val said = Said.of(f.lastMoneySaid)

    // Already said on an earlier day of this month: quiet. Said today: it stays for the day.
    val saidBefore = said != null && said.month == month && said.level == f.money && said.day != today.toString()
    if (f.money != Level.NORMAL && !saidBefore) {
        val text = if (f.money == Level.NONE) "This month's money is used up. The digest keeps coming, in plainer words."
        else "Money is running low this month. ${offWords(f.money)}"
        return Notice(text, "money", "$month:${f.money.name}:$today")
    }
    val lastMonth = YearMonth.from(today).minusMonths(1).toString()
    val back = said != null && ((said.month == lastMonth && said.level != Level.NORMAL) || (said.level == Level.NORMAL && said.day == today.toString()))
    if (f.money == Level.NORMAL && today.dayOfMonth == 1 && back) {
        return Notice("There's money again.", "money", "$month:NORMAL:$today")
    }

    val offline = f.offlineSince
    if (offline != null && now - offline >= 12 * HOUR) {
        return Notice("No internet. New results will come once you're connected.", "net", null)
    }

    val aiFailing = f.aiFailingSince
    if (f.aiOn && aiFailing != null && now - aiFailing >= DAY) {
        return Notice("AI isn't answering. Plain rules are doing its work.", "ai", null)
    }

    if (f.brokenSources > 0) {
        val n = f.brokenSources
        val text = when {
            n == 1 -> "One source has been quiet for a week. Have a look."
            n <= 10 -> "${numberWords[n]} sources have been quiet for a week. Have a look."
            else -> "$n sources have been quiet for a week. Have a look."
        }
        return Notice(text, "sources", null)
    }
    val searchOk = f.lastSearchOkAt
    if (searchOk != null && now - searchOk >= 7 * DAY) {
        return Notice("Searching hasn't worked for a week. Have a look.", "search", null)
    }

    val backup = f.lastBackupAt
    if (f.backupFolder && backup != null && now - backup >= 48 * HOUR) {
        val day = Instant.ofEpochMilli(backup).atZone(f.zone).toLocalDate()
        return Notice("No backup since ${dayName(day, today)}.", "backup", null)
    }

    val desktop = f.lastDesktopAt
    if (f.desktopOn && desktop != null) {
        val days = (now - desktop) / DAY
        if (days >= f.desktopLateDays) {
            return Notice("No copy on your desktop for $days ${if (days == 1L) "day" else "days"}.", "desktop", null)
        }
    }
    return null
}

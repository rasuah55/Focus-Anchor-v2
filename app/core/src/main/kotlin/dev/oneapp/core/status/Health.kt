package dev.oneapp.core.status

import dev.oneapp.core.money.Level
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** One line of "Everything is running": id = the part, good = it is running, group = what a tap opens. */
data class HealthLine(val id: String, val good: Boolean, val text: String, val group: String)

/**
 * What health() reads. Times are epoch milliseconds; null = never worked. "Failing" = the last try failed.
 * backupOkAt is null while no backup has run yet, which counts as good when a folder is picked.
 */
data class HealthFacts(
    val searchOkAt: Long?, val searchFailing: Boolean,
    val digestAt: Long?,
    val backupFolder: Boolean, val backupOkAt: Long?,
    val desktopOn: Boolean, val desktopOkAt: Long?, val desktopLateDays: Int,
    val aiOn: Boolean, val aiOkAt: Long?, val aiFailing: Boolean,
    val moneyInr: Int, val limitInr: Int, val level: Level,
    val mailOn: Boolean, val mailOkAt: Long?,
    val phoneBackground: Boolean,
    val aiKey: Boolean = true,
)

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** One line per part, in the order of the sheet. Parts that are not set up, or have never run, are left out; backup never is. */
fun health(f: HealthFacts, now: Long, zone: ZoneId): List<HealthLine> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    fun sinceWords(at: Long): String = dayName(day(at), today)
    fun whenWords(at: Long): String = when (day(at)) {
        today -> "this morning"
        today.minusDays(1) -> "yesterday"
        else -> (if (today.toEpochDay() - day(at).toEpochDay() < 7) "on " else "") + sinceWords(at)
    }
    val lines = mutableListOf<HealthLine>()

    // A part that has never run has no line: there is nothing to say about it yet.
    f.searchOkAt?.let { ok ->
        lines += if (f.searchFailing && now - ok >= DAY) HealthLine("search", false, "No search has worked since ${sinceWords(ok)}.", "Keys for AI and search")
        else HealthLine("search", true, "Searched ${whenWords(ok)}.", "Keys for AI and search")
    }

    f.digestAt?.let { at ->
        lines += if (now - at >= 36 * HOUR) HealthLine("digest", false, "No new digest since ${sinceWords(at)}.", "Phone")
        else HealthLine("digest", true, "Digest ready ${whenWords(at)}.", "Phone")
    }

    // Late without a folder; with one, a first backup still to come is fine.
    val backup = f.backupOkAt
    val backupGood = f.backupFolder && (backup == null || now - backup < 48 * HOUR)
    val backupText = when {
        backup == null -> "No backup yet."
        backupGood -> "Backed up ${whenWords(backup)}."
        else -> "No backup since ${sinceWords(backup)}."
    }
    lines += HealthLine("backup", backupGood, backupText, "Backup and desktop")

    val desk = f.desktopOkAt
    if (f.desktopOn && desk != null) {
        val from = if (day(desk) == today.minusDays(1)) "yesterday" else whenWords(desk).removePrefix("on ")
        lines += if ((now - desk) / DAY >= f.desktopLateDays) HealthLine("desktop", false, "No desktop copy since ${sinceWords(desk)}.", "Backup and desktop")
        else HealthLine("desktop", true, "Desktop copy from $from.", "Backup and desktop")
    }

    if (f.aiOn && !f.aiKey) {
        // Not a fault: the app works without a key.
        lines += HealthLine("ai", true, "No AI key yet. Plain rules are doing its work.", "Keys for AI and search")
    } else if (f.aiOn && (f.aiOkAt != null || f.aiFailing)) {
        val late = f.aiFailing && (f.aiOkAt == null || now - f.aiOkAt >= DAY)
        lines += if (late) HealthLine("ai", false, "AI isn't answering.", "AI and money")
        else HealthLine("ai", true, "AI is answering.", "AI and money")
    }

    lines += if (f.level == Level.NONE) HealthLine("money", false, "This month's money is used up.", "AI and money")
    else HealthLine("money", true, "₹${inr(f.moneyInr)} of ₹${inr(f.limitInr)} this month.", "AI and money")

    val mail = f.mailOkAt
    if (f.mailOn && mail != null) {
        lines += if (now - mail >= 48 * HOUR) HealthLine("mail", false, "No newsletters checked since ${sinceWords(mail)}.", "Keys for AI and search")
        else HealthLine("mail", true, "Newsletters checked ${whenWords(mail)}.", "Keys for AI and search")
    }

    lines += if (f.phoneBackground) HealthLine("phone", true, "The phone lets me work in the background.", "Phone")
    else HealthLine("phone", false, "The phone may stop me at night.", "Phone")

    return lines
}

private fun String.capital() = lowercase().replaceFirstChar { it.uppercase() }

/** A past day as it is said: "today", "yesterday", "Monday", and from a week ago "14 December", where a weekday would mislead. */
internal fun dayName(d: LocalDate, today: LocalDate): String = when (val ago = today.toEpochDay() - d.toEpochDay()) {
    0L -> "today"
    1L -> "yesterday"
    else -> if (ago < 7) d.dayOfWeek.name.capital() else "${d.dayOfMonth} ${d.month.name.capital()}"
}

private fun inr(n: Int): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(n)

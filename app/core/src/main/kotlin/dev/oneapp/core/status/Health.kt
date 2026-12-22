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
)

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** One line per part, in the order of the sheet. Parts that are not set up, or have never run, are left out. */
fun health(f: HealthFacts, now: Long, zone: ZoneId): List<HealthLine> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    fun whenWords(at: Long): String = when (today.toEpochDay() - day(at).toEpochDay()) {
        0L -> "this morning"
        1L -> "from yesterday"
        else -> "from ${weekdayName(day(at))}"
    }
    fun sinceWords(at: Long): String = when (today.toEpochDay() - day(at).toEpochDay()) {
        0L -> "today"
        1L -> "yesterday"
        else -> weekdayName(day(at))
    }
    val lines = mutableListOf<HealthLine>()

    if (f.searchOkAt != null || f.searchFailing) {
        val ok = f.searchOkAt
        val late = f.searchFailing && (ok == null || now - ok >= DAY)
        lines += when {
            late && ok == null -> HealthLine("search", false, "No search has worked yet.", "Services and keys")
            late -> HealthLine("search", false, "No search has worked since ${sinceWords(ok!!)}.", "Services and keys")
            else -> HealthLine("search", true, "Searched ${whenWords(ok!!)}.", "Services and keys")
        }
    }

    if (f.digestAt != null) {
        val late = now - f.digestAt >= 36 * HOUR
        lines += if (late) HealthLine("digest", false, "No new digest since ${sinceWords(f.digestAt)}.", "Phone")
        else HealthLine("digest", true, "Digest ready ${whenWords(f.digestAt)}.", "Phone")
    }

    if (f.backupFolder || f.backupOkAt != null) {
        val ok = f.backupOkAt
        lines += when {
            !f.backupFolder -> HealthLine("backup", false, "No backup yet.", "Backup and desktop")
            ok == null -> HealthLine("backup", true, "No backup yet.", "Backup and desktop")
            now - ok >= 48 * HOUR -> HealthLine("backup", false, "No backup since ${sinceWords(ok)}.", "Backup and desktop")
            else -> HealthLine("backup", true, "Backed up ${whenWords(ok)}.", "Backup and desktop")
        }
    }

    if (f.desktopOn && f.desktopOkAt != null) {
        val ok = f.desktopOkAt
        lines += if ((now - ok) / DAY >= f.desktopLateDays) HealthLine("desktop", false, "No desktop copy since ${sinceWords(ok)}.", "Backup and desktop")
        else HealthLine("desktop", true, "Desktop copy ${whenWords(ok)}.", "Backup and desktop")
    }

    if (f.aiOn) {
        val late = f.aiFailing && (f.aiOkAt == null || now - f.aiOkAt >= DAY)
        lines += if (late) HealthLine("ai", false, "AI isn't answering.", "AI and money")
        else HealthLine("ai", true, "AI is answering.", "AI and money")
    }

    lines += if (f.level == Level.NONE) HealthLine("money", false, "This month's money is used up.", "AI and money")
    else HealthLine("money", true, "₹${inr(f.moneyInr)} of ₹${inr(f.limitInr)} this month.", "AI and money")

    if (f.mailOn) {
        val ok = f.mailOkAt
        lines += when {
            ok == null || now - ok >= 48 * HOUR -> HealthLine("mail", false, if (ok == null) "No newsletters checked yet." else "No newsletters checked since ${sinceWords(ok)}.", "Services and keys")
            else -> HealthLine("mail", true, "Newsletters checked ${whenWords(ok)}.", "Services and keys")
        }
    }

    lines += if (f.phoneBackground) HealthLine("phone", true, "The phone lets me work in the background.", "Phone")
    else HealthLine("phone", false, "The phone may stop me at night.", "Phone")

    return lines
}

/** Monday, Tuesday, ... as the sheet writes days. */
internal fun weekdayName(d: LocalDate): String = d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }

private fun inr(n: Int): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(n)

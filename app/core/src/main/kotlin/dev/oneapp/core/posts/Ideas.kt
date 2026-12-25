package dev.oneapp.core.posts

import dev.oneapp.core.model.Kind
import dev.oneapp.core.notes.saysDone
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** What a source of an idea is. FINDING's text: its first line is the title, the rest its summary. */
enum class MaterialType { NOTE_PROGRESS, NOTE_PROBLEM, DECISION, TASK_DONE, FINDING, OLD_IDEA }

/**
 * One thing an idea can be made from. field = the project's field, else its title; project = the project's title.
 * DECISION: text is the choice, rejected the first rejected choice. sources = how many independent sources back a finding.
 * TASK_DONE is anything I finished: a task, a project or a milestone. readOnly = a finding I opened but never saved or linked.
 */
data class Material(
    val kind: Kind, val id: String, val type: MaterialType, val text: String, val day: LocalDate,
    val field: String? = null, val projectId: String? = null, val project: String? = null, val reason: String? = null,
    val rejected: String? = null, val problem: String? = null, val sources: Int = 1, val photos: Boolean = false,
    val deadline: LocalDate? = null, val publishedAt: Long? = null, val readOnly: Boolean = false,
)

private const val MAX_WORDS = 30
private const val MISSING_ONE = "Only one source so far: check the number."
private val FIXED = Regex("""(?i)(?<![\p{L}\p{N}])(?:fixed|solved|figured\s+out|works\s+now|finally\s+works)(?![\p{L}\p{N}])""")
private val FINISHED = Regex("""(?i)(?<![\p{L}\p{N}])(?:finished|shipped|published|built|launched|released)(?![\p{L}\p{N}])""")
private val NUMBER = Regex("""(?i)(?<![\p{L}\p{N}])\d+(?:,\d+)*(?:\.\d+)?(?:\s?(?:%|per\s?cent)|\s+times(?![\p{L}\p{N}])|\s+(?:lakhs?|crores?|million|billion)(?![\p{L}\p{N}]))""")
private val NUMBERED = Regex("""^\s*\d+[.)]\s""")
private val FIRST_THEN = Regex("""(?is)(?<![\p{L}])first(?![\p{L}]).*(?<![\p{L}])then(?![\p{L}])""")
private val MISTAKE = Regex("""(?i)(?<![\p{L}])mistake(?![\p{L}])""")
private val OPINION = Regex("""(?i)(?<![\p{L}])(?:I\s+think|better|worse|should|because)(?![\p{L}])""")
private val SPACES = Regex("\\s+")
private val RAW_WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")
private val ENDINGS = setOf('?', '!', '\u2026')

/** A piece of a sentence that came from my text, so it is the part that gets cut when the point is too long. */
private class Ins(val text: String)

/**
 * The ideas the rules make from the material, in table order: decision, solved, finished, number, old, join, plain.
 * Within a type, newest first. Each source goes into one idea, except that join may use any two.
 */
fun byRules(material: List<Material>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Draft> {
    val items = material.sortedByDescending { it.day }
    val used = BooleanArray(items.size)
    val out = mutableListOf<Draft>()

    for (i in items.indices) {
        val m = items[i]
        if (used[i] || m.type != MaterialType.DECISION || m.reason.isNullOrBlank()) continue
        used[i] = true
        val rejected = m.rejected?.takeIf { it.isNotBlank() }
        val parts = buildList<Any> {
            add("You decided "); add(Ins(m.text))
            if (rejected != null) { add(" instead of "); add(Ins(rejected)) }
            add(" because "); add(Ins(m.reason.orEmpty())); add(". Someone choosing between them would like to know.")
        }
        out += make("decision", listOf(m), parts, null, today, zone)
    }

    for (p in items.indices) {
        val problem = items[p]
        if (used[p] || problem.type != MaterialType.NOTE_PROBLEM) continue
        val f = items.indices.filter { f ->
            !used[f] && items[f].type == MaterialType.NOTE_PROGRESS && problem.projectId != null && items[f].projectId == problem.projectId &&
                !items[f].day.isBefore(problem.day) && saysDone(items[f].text, FIXED)
        }.minByOrNull { items[it].day } ?: continue
        used[p] = true
        used[f] = true
        val parts = listOf<Any>("You got past this: ", Ins(problem.text), ". How you did it could save someone an evening.")
        out += make("solved", listOf(problem, items[f]), parts, null, today, zone)
    }

    for (i in items.indices) {
        val m = items[i]
        val done = m.type == MaterialType.TASK_DONE || (m.type == MaterialType.NOTE_PROGRESS && saysDone(m.text, FINISHED))
        if (used[i] || !done) continue
        used[i] = true
        val parts = listOf<Any>("You finished ", Ins(m.text), ". What it took, and what you'd do differently.")
        out += make("finished", listOf(m), parts, null, today, zone)
    }

    for (i in items.indices) {
        val m = items[i]
        val number = NUMBER.find(m.text)?.value
        if (used[i] || m.type != MaterialType.FINDING || number == null) continue
        used[i] = true
        val parts = listOf<Any>(Ins(number), ": ", Ins(firstLine(m.text)), ". Why it's surprising, and what it changes.")
        out += make("number", listOf(m), parts, if (m.sources == 1) MISSING_ONE else null, today, zone)
    }

    for (i in items.indices) {
        val m = items[i]
        if (used[i] || m.type != MaterialType.OLD_IDEA) continue
        used[i] = true
        val parts = listOf<Any>("You wrote this in ${monthYear(m.day)}: \u201C", Ins(firstLine(m.text)), "\u201D. Is it time?")
        out += make("old", listOf(m), parts, null, today, zone)
    }

    val joined = HashSet<Int>()
    for (a in items.indices) for (b in a + 1 until items.size) {
        if (a in joined || b in joined) continue
        val x = items[a]
        val y = items[b]
        val fx = x.field ?: continue
        val fy = y.field ?: continue
        if (fx == fy) continue
        val other = Words.of(y.text).toSet()
        val word = RAW_WORD.findAll(x.text).map { it.value }.firstOrNull { t ->
            t.codePointCount(0, t.length) >= 4 && !t.all { it.isDigit() } && Words.of(t).let { w -> w.size == 1 && w[0] in other }
        } ?: continue
        val parts = listOf<Any>("\u201C$word\u201D came up in both ", Ins(fx), " and ", Ins(fy), ". What each taught you about it.")
        out += make("join", listOf(x, y), parts, null, today, zone)
        joined += a
        joined += b
    }

    val plain = mutableListOf<Int>()
    val seen = HashSet<String>()
    for (i in items.indices) {
        when (items[i].type) {
            MaterialType.FINDING -> if (!used[i]) plain += i
            // Only a project's newest progress: once that is used, an older one isn't where the project stands.
            MaterialType.NOTE_PROGRESS -> items[i].projectId?.let { if (seen.add(it) && !used[i]) plain += i }
            else -> Unit
        }
    }
    for (i in plain) {
        val m = items[i]
        val parts = if (m.type == MaterialType.FINDING) {
            listOf<Any>(if (m.readOnly) "You read " else "You saved ", Ins(firstLine(m.text)), ". What you make of it.")
        } else {
            val name = m.project ?: m.field ?: continue
            listOf<Any>("Where ", Ins(name), " stands: ", Ins(m.text), ".")
        }
        out += make("plain", listOf(m), parts, null, today, zone)
    }
    return out
}

/** Which traits an idea has, for the places it could go (A2.1). Only the draft's own sources count. */
fun traits(draft: Draft, material: List<Material>): Set<String> {
    val src = material.filter { (it.kind to it.id) in draft.basedOn }
    val texts = src.map { it.text }
    val reasons = src.mapNotNull { it.reason }
    val traits = mutableSetOf<String>()
    if (Facts.numbers(draft.point).isNotEmpty() || texts.any { Facts.numbers(it).isNotEmpty() }) traits += "number"
    val numbered = texts.any { t -> t.lines().count { NUMBERED.containsMatchIn(it) } >= 2 }
    if (numbered || texts.any { FIRST_THEN.containsMatchIn(it) } || src.any { it.type == MaterialType.DECISION && !it.rejected.isNullOrBlank() }) traits += "steps"
    if (draft.type == "solved" || draft.type == "finished" || texts.any { MISTAKE.containsMatchIn(it) }) traits += "story"
    if (src.any { it.photos }) traits += "picture"
    if (draft.type == "decision" || draft.type == "old" || (texts + reasons).any { OPINION.containsMatchIn(it) }) traits += "opinion"
    return traits
}

private fun make(type: String, sources: List<Material>, parts: List<Any>, missing: String?, today: LocalDate, zone: ZoneId) = Draft(
    type = type, point = point(parts), whyNow = whyNow(sources, today, zone), missing = missing,
    basedOn = sources.map { it.kind to it.id }, fields = sources.mapNotNull { it.field }.distinct(),
    subject = subject(sources.map { it.text }),
)

/** The fixed words and the inserted text joined; while over 30 words, the longest inserted text is cut and ends with "…". */
private fun point(parts: List<Any>): String {
    val pieces = parts.map { if (it is Ins) Ins(clean(it.text)) else it }.toMutableList()
    while (tokens(render(pieces)).size > MAX_WORDS) {
        val i = pieces.indices.filter { pieces[it] is Ins }.maxByOrNull { tokens((pieces[it] as Ins).text).size } ?: break
        val kept = tokens((pieces[i] as Ins).text.removeSuffix("\u2026"))
        if (kept.size <= 1) break
        pieces[i] = Ins(kept.dropLast(1).joinToString(" ") + "\u2026")
    }
    return render(pieces)
}

private fun render(pieces: List<Any>): String {
    val sb = StringBuilder()
    for ((i, p) in pieces.withIndex()) {
        var text = if (p is Ins) p.text else p as String
        val before = pieces.getOrNull(i - 1)
        if (before is Ins && before.text.isNotEmpty() && before.text.last() in ENDINGS && text.startsWith(".")) text = text.drop(1)
        sb.append(text)
    }
    return sb.toString()
}

/** Inserted text as one line, with no spaces at the ends and no full stop to double the one the sentence adds. */
private fun clean(text: String): String = text.replace(SPACES, " ").trim().trimEnd('.')

private fun tokens(text: String): List<String> = text.split(SPACES).filter { it.isNotEmpty() }

private fun firstLine(text: String): String = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: ""

private fun monthYear(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

/** A weekday when the date is less than 7 days from today, else "29 December", with the year when it isn't this year. */
private fun dayText(day: LocalDate, today: LocalDate): String {
    if (abs(ChronoUnit.DAYS.between(today, day)) < 7) return day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
}

private fun whyNow(sources: List<Material>, today: LocalDate, zone: ZoneId): String {
    if (sources.any { it.type == MaterialType.OLD_IDEA }) return "From an old note."
    val finding = sources.filter { it.type == MaterialType.FINDING }.maxByOrNull { it.day }
    if (finding != null) {
        finding.deadline?.takeIf { !it.isBefore(today) }?.let { return "Closes on ${dayText(it, today)}." }
        finding.publishedAt?.let { at ->
            val published = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
            if (ChronoUnit.DAYS.between(published, today) in 0..6) return "In the news this week."
        }
        return "You ${if (finding.readOnly) "read" else "saved"} this on ${dayText(finding.day, today)}."
    }
    return "You did this on ${dayText(sources.maxOf { it.day }, today)}."
}

/** The two longest words of the sources' texts, in the order they are found by length. */
private fun subject(texts: List<String>): String =
    Words.of(texts.joinToString(" ")).distinct().sortedByDescending { it.length }.take(2).joinToString(" ")

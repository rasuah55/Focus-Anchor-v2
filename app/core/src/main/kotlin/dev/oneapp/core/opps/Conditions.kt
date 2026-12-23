package dev.oneapp.core.opps

import dev.oneapp.core.model.Condition
import dev.oneapp.core.model.Verdict
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Reads the conditions of an opportunity from its visible text and judges each one against my profile, by rules only (research/sources-opportunities.md, section 4).
 * A condition my profile can't judge is UNKNOWN, never a guess. Age, residency, degree and student status can't be changed, so a SHORT one of those says so.
 */
object Conditions {
    /** A missing year of work counts as this many days to get it; a fee counts as this many days to pay or find the money. */
    private const val YEAR_DAYS = 365L
    private const val FEE_DAYS = 30L
    private const val TIME_LEFT = "There's time to fix it."
    private const val CANT_CHANGE = "Can't be changed in time."
    private const val NO_PROFILE = "Your profile doesn't say."
    private const val LATER = "Depends on when you finish."

    private val AGE_BETWEEN = Regex("""\baged?\s+(?:between\s+)?(\d{2})\s*(?:and|to|-|–)\s*(\d{2})\b(?:\s+years?)?""", RegexOption.IGNORE_CASE)
    private val AGE_MIN = Regex("""\b(?:at\s+least|minimum(?:\s+age)?(?:\s+of)?|over)\s+(\d{2})\s+years\s+(?:old|of\s+age)""", RegexOption.IGNORE_CASE)
    private val AGE_MAX = Regex("""\b(?:under|below|not\s+(?:more|older)\s+than|maximum\s+age(?:\s+of)?)\s+(\d{2})\s+years""", RegexOption.IGNORE_CASE)
    private val RESIDENCY = Regex("""\b(US|USA|U\.S\.|UK|U\.K\.|United States|United Kingdom)[\s\-]+(?:only|based\s+only)\b""", RegexOption.IGNORE_CASE)
    private val DEGREE = Regex("""\b(Bachelor(?:'|’)?s?|Master(?:'|’)?s|Ph\.?\s?D|Diploma)\s+(?:or\s+Ph\.?D\s+)?(?:degree|required|holders?)\b""", RegexOption.IGNORE_CASE)
    private val EXPERIENCE = Regex("""\b(?:(?:minimum|at\s+least)\s+(?:of\s+)?)?(\d{1,2})\s*(?:\+|(?:-|–|to)\s*\d{1,2})?\s*(?:years?|yrs?)(?:\s+of)?(?:\s+[\w\-]+){0,3}?\s+experience\b""", RegexOption.IGNORE_CASE)
    private val NO_FEE = Regex("""\bno\s+(?:application|entry|submission|reading|registration)\s+fees?\b""", RegexOption.IGNORE_CASE)
    private val FEE = Regex("""\b(?:application|entry|submission|reading|registration)\s+fee\s*(?:of|is|:)?\s*(₹|INR|Rs\.?|\$|US\$|€|£)\s?(\d[\d,]*)""", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("""\d[\d,]*""")

    /** The conditions in [text], in the order they appear. Each one is judged against [profile] as of [today]; [deadline] is the last day. */
    fun check(text: String, profile: Map<String, String>, today: LocalDate, deadline: LocalDate?): List<Condition> {
        val days = deadline?.let { ChronoUnit.DAYS.between(today, it) } ?: -1L
        val found = mutableListOf<Pair<Int, Condition>>()
        fun add(match: MatchResult, condition: Condition) { found += match.range.first to condition }
        AGE_BETWEEN.findAll(text).forEach { m -> add(m, age(m.value, m.groupValues[1].toInt(), m.groupValues[2].toInt(), profile)) }
        AGE_MIN.findAll(text).forEach { m -> add(m, age(m.value, m.groupValues[1].toInt(), null, profile)) }
        AGE_MAX.findAll(text).forEach { m -> add(m, age(m.value, 0, m.groupValues[1].toInt() - 1, profile)) }
        RESIDENCY.findAll(text).forEach { m -> add(m, residency(m.value, region(m.groupValues[1]), profile)) }
        DEGREE.findAll(text).forEach { m -> add(m, degree(m.value, m.groupValues[1], profile)) }
        EXPERIENCE.findAll(text).forEach { m -> add(m, experience(m.value, m.groupValues[1].toInt(), profile, days)) }
        // "No fee" wins over a fee amount in the same text.
        if (NO_FEE.containsMatchIn(text)) NO_FEE.findAll(text).forEach { m -> add(m, Condition(m.value, Verdict.MET, "No fee.")) }
        else FEE.findAll(text).forEach { m -> add(m, fee(m.value, m.groupValues[1], m.groupValues[2], profile, days)) }
        return found.sortedBy { it.first }.map { it.second }
    }

    /** True when a condition is SHORT and can't be changed in time: the whole opportunity is then out of reach. */
    fun cantBeDone(conditions: List<Condition>): Boolean = conditions.any { it.verdict == Verdict.SHORT && it.why?.endsWith(CANT_CHANGE) == true }

    private fun age(text: String, lo: Int, hi: Int?, profile: Map<String, String>): Condition {
        val band = profile["ageBand"]?.trim().orEmpty()
        if (band.isEmpty()) return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val (bLo, bHi) = bandRange(band) ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val top = hi ?: Int.MAX_VALUE
        return when {
            bLo >= lo && bHi <= top -> Condition(text, Verdict.MET, "You're ${band.lowercase()}.")
            bHi < lo || bLo > top -> Condition(text, Verdict.SHORT, "You're ${band.lowercase()}. $CANT_CHANGE")
            else -> Condition(text, Verdict.UNKNOWN, "Depends on your exact age.")
        }
    }

    /** "25 to 29", "Under 18", "50 or more": the lowest and highest age in the band. */
    private fun bandRange(band: String): Pair<Int, Int>? {
        Regex("""(\d+)\s+to\s+(\d+)""").find(band)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
        Regex("""Under\s+(\d+)""", RegexOption.IGNORE_CASE).find(band)?.let { return 0 to it.groupValues[1].toInt() - 1 }
        Regex("""(\d+)\s+or\s+more""").find(band)?.let { return it.groupValues[1].toInt() to Int.MAX_VALUE }
        return null
    }

    private fun residency(text: String, need: String, profile: Map<String, String>): Condition {
        val mine = profile["country"]?.trim().orEmpty()
        if (mine.isEmpty()) return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        return if (region(mine) == need) Condition(text, Verdict.MET, "You're in the $need.")
        else Condition(text, Verdict.SHORT, "It's for the $need only. $CANT_CHANGE")
    }

    /** "US", "USA", "United States" are one region; likewise UK. Anything else is kept as written. */
    private fun region(name: String): String = when (name.replace(".", "").trim().lowercase()) {
        "us", "usa", "united states" -> "US"
        "uk", "united kingdom" -> "UK"
        else -> name.trim()
    }

    private fun degree(text: String, word: String, profile: Map<String, String>): Condition {
        val need = levelOf(word) ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val have = profile["education"]?.trim().orEmpty()
        if (have.isEmpty()) return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val studying = have.startsWith("Studying:", ignoreCase = true)
        val level = levelOf(have.substringAfter(":").trim()) ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        return when {
            studying && level >= need -> Condition(text, Verdict.UNKNOWN, LATER)
            studying || level < need -> Condition(text, Verdict.SHORT, "It wants a ${ProfileKeys.educationLevels[need]}. $CANT_CHANGE")
            else -> Condition(text, Verdict.MET, "You have a ${ProfileKeys.educationLevels[level]}.")
        }
    }

    /** Index in [ProfileKeys.educationLevels], or null. */
    private fun levelOf(word: String): Int? {
        val w = word.lowercase().replace("’", "'").replace(".", "").replace(" ", "")
        return when {
            w.startsWith("phd") -> 4
            w.startsWith("master") -> 3
            w.startsWith("bachelor") -> 2
            w.startsWith("diploma") -> 1
            w.startsWith("school") -> 0
            else -> null
        }
    }

    private fun experience(text: String, lo: Int, profile: Map<String, String>, days: Long): Condition {
        val have = profile["years"]?.let { Regex("""\d+""").find(it)?.value?.toInt() } ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        if (have >= lo) return Condition(text, Verdict.MET, "You have $have ${plural("year", have)}.")
        val missing = lo - have
        val time = if (days >= missing * YEAR_DAYS) TIME_LEFT else CANT_CHANGE
        return Condition(text, Verdict.SHORT, "It wants $lo ${plural("year", lo)}, you have $have. $time")
    }

    private fun fee(text: String, currency: String, amount: String, profile: Map<String, String>, days: Long): Condition {
        if (currency != "₹" && currency.uppercase() != "INR" && !currency.startsWith("Rs", ignoreCase = true)) {
            return Condition(text, Verdict.UNKNOWN, "Depends on the currency.")
        }
        val money = profile["money"]?.let { NUMBER.find(it)?.value?.replace(",", "")?.toDoubleOrNull() } ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val fee = amount.replace(",", "").toDouble()
        if (fee <= money) return Condition(text, Verdict.MET, "Within what you can put in.")
        val time = if (days >= FEE_DAYS) TIME_LEFT else CANT_CHANGE
        return Condition(text, Verdict.SHORT, "Above what you can put in. $time")
    }

    private fun plural(word: String, n: Int) = if (n == 1) word else word + "s"
}

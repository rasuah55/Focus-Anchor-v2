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
    private val COUNTRIES = setOf("US", "UK", "India", "Canada", "Australia", "Germany", "France", "Singapore", "Japan", "China", "Brazil", "Nigeria", "Kenya")

    private val AGE_BETWEEN = Regex("""\baged?\s+(?:between\s+)?(\d{2})\s*(?:and|to|-|–)\s*(\d{2})\b(?!\s*(?:\+|and\s+(?:above|over)))(?:\s+years?)?""", RegexOption.IGNORE_CASE)
    private val AGE_MIN = Regex("""\b(?:at\s+least|minimum(?:\s+age)?(?:\s+of)?|over)\s+(\d{2})\s+years\s+(?:old|of\s+age)|\b(\d{2})\+\s*years\s+of\s+age|\baged\s+(\d{2})\s+and\s+(?:above|over)""", RegexOption.IGNORE_CASE)
    private val AGE_MAX = Regex("""\b(?:under|below|not\s+(?:more|older)\s+than|maximum\s+age(?:\s+of)?)\s+(\d{2})\s+years\b(?!(?:\s+of)?(?:\s+[\w\-]+){0,3}?\s+experience)""", RegexOption.IGNORE_CASE)
    private val BORN = Regex("""\bborn\s+on\s+or\s+after\s+(?:\d{1,2}(?:st|nd|rd|th)?\s+\w+,?\s+\d{4}|\w+\s+\d{1,2},?\s+\d{4})""", RegexOption.IGNORE_CASE)
    /** The country codes only in capitals: "contact us only by email" is not about the US. */
    private val ONLY = Regex("""\b(US|USA|U\.S\.|UK|U\.K\.|EU|(?i:United States|United Kingdom))[\s\-]+(?i:only|based\s+only)\b""")
    private const val PLACE = """(?:(?i:the)\s+)?([A-Z][\w.\-]*(?:\s+[A-Z][\w\-]*)*)"""
    private val OF_ONLY = Regex("""\b(?i:(residents?|citizens?|nationals?)\s+of)\s+$PLACE\s+(?i:only)\b""")
    private val ONLY_OF = Regex("""\b(?i:only\s+(?:for\s+|to\s+)?(residents?|citizens?|nationals?)\s+of)\s+$PLACE""")
    private val BASED = Regex("""\b(?i:must\s+be\s+(?:based|located|residing|resident)\s+in)\s+$PLACE""")
    private val INDIANS = Regex("""\b(only\s+(?:for\s+)?|open\s+(?:only\s+)?to\s+(?:all\s+)?)?Indian\s+(citizens?|nationals?|residents?)(\s+only)?""", RegexOption.IGNORE_CASE)
    private const val LEVEL = """(?:Bachelor(?:'|’)?s?|Master(?:'|’)?s|Ph\.?\s?D|Diploma|B\.?A\.?|B\.?Tech|M\.?Tech|MBA)"""
    private val DEGREE = Regex("""\b$LEVEL(?:\s*(?:or|/)\s*$LEVEL)*\s+(?:degree|required|holders?)\b(?!\s*(?:is\s+)?(?:preferred|a\s+plus|not\s+required|optional|desirable|program|programme|course|scholarship))""", RegexOption.IGNORE_CASE)
    private val EXPERIENCE = Regex("""(?<!\b(?:under|below|up to|less than)\s)\b(?:(?:minimum|at\s+least)\s+(?:of\s+)?)?(\d{1,2})\s*(?:\+|(?:-|–|to)\s*\d{1,2})?\s*(?:years?|yrs?)(?:\s+of)?(?:\s+[\w\-]+){0,3}?\s+experience\b""", RegexOption.IGNORE_CASE)
    private val NUMBER = Regex("""\d[\d,]*""")

    /** The conditions in [text], in the order they appear. Each one is judged against [profile] as of [today]; [deadline] is the last day. */
    fun check(text: String, profile: Map<String, String>, today: LocalDate, deadline: LocalDate?): List<Condition> {
        // With no deadline there is time enough for anything.
        val days = deadline?.let { ChronoUnit.DAYS.between(today, it) } ?: Long.MAX_VALUE
        val found = mutableListOf<Pair<IntRange, Condition>>()
        // Words already read by an earlier pattern are not read a second time: "residents of the US only" is one condition, not also "US only".
        fun add(range: IntRange, judge: () -> Condition) {
            if (found.none { (at, _) -> range.first <= at.last && at.first <= range.last }) found += range to judge()
        }
        fun all(regex: Regex, judge: (MatchResult) -> Condition) = regex.findAll(text).forEach { m -> add(m.range) { judge(m) } }
        all(AGE_BETWEEN) { age(it.value, it.groupValues[1].toInt(), it.groupValues[2].toInt(), profile) }
        all(AGE_MIN) { m -> age(m.value, m.groupValues.drop(1).first { it.isNotEmpty() }.toInt(), null, profile) }
        all(AGE_MAX) { age(it.value, 0, it.groupValues[1].toInt() - 1, profile) }
        all(BORN) { Condition(it.value, Verdict.UNKNOWN, if (profile["ageBand"].isNullOrBlank()) NO_PROFILE else "Depends on your exact age.") }
        all(OF_ONLY) { residency(it.value, region(it.groupValues[2]), profile, lineFor(it.groupValues[1])) }
        all(ONLY_OF) { residency(it.value, region(it.groupValues[2]), profile, lineFor(it.groupValues[1])) }
        all(BASED) { residency(it.value, region(it.groupValues[1]), profile, "country") }
        all(ONLY) { residency(it.value, region(it.groupValues[1]), profile, "country") }
        all(INDIANS) { indians(it.value, lineFor(it.groupValues[2]), it.groupValues[1].startsWith("only", true) || it.groupValues[3].isNotEmpty(), profile) }
        all(DEGREE) { degree(it.value, profile) }
        all(EXPERIENCE) { experience(it.value, it.groupValues[1].toInt(), profile, days) }
        // What a fee is, and that there is none, are Rupees' rules. "No fee" wins over a fee amount in the same text.
        if (Rupees.free(text)) all(Rupees.NO_FEE) { Condition(it.value, Verdict.MET, "No fee.") }
        else Rupees.fees(text).forEach { (range, sum) -> add(range) { fee(text.substring(range), sum, profile, days) } }
        // The same words twice on a page are one thing to check.
        return found.sortedBy { it.first.first }.map { it.second }.distinctBy { if (it.why == "No fee.") it.why else it.text.lowercase() }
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

    private fun lineFor(who: String): String = if (who.startsWith("resident", ignoreCase = true)) "country" else "citizenship"

    /** Only an exclusion I can be sure of is SHORT. A place that isn't a country I know (a city, a region) stays unknown. */
    private fun residency(text: String, need: String, profile: Map<String, String>, line: String): Condition {
        val mine = profile[line]?.trim().orEmpty()
        if (mine.isEmpty()) return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        val have = region(mine)
        val here = profile["city"]?.trim().orEmpty()
        return when {
            have.equals(need, ignoreCase = true) -> Condition(text, Verdict.MET, "You're in the $need.".replace("the India", "India"))
            here.equals(need, ignoreCase = true) -> Condition(text, Verdict.MET, "You're in $here.")
            need in COUNTRIES || (need == "EU" && have == "India") ->
                Condition(text, Verdict.SHORT, "It's for ${if (need == "US" || need == "UK" || need == "EU") "the $need" else need} only. $CANT_CHANGE")
            else -> Condition(text, Verdict.UNKNOWN, "Depends on where you are.")
        }
    }

    private fun indians(text: String, line: String, only: Boolean, profile: Map<String, String>): Condition {
        val mine = profile[line]?.trim().orEmpty()
        return when {
            mine.isEmpty() -> Condition(text, Verdict.UNKNOWN, NO_PROFILE)
            region(mine) == "India" -> Condition(text, Verdict.MET, "You're Indian.")
            only -> Condition(text, Verdict.SHORT, "It's for Indians only. $CANT_CHANGE")
            else -> Condition(text, Verdict.UNKNOWN, "Depends on where you are.")
        }
    }

    /** "US", "USA", "United States" are one region; likewise UK and India. Anything else is kept as written. */
    private fun region(name: String): String = when (name.replace(".", "").trim().lowercase()) {
        "us", "usa", "united states" -> "US"
        "uk", "united kingdom" -> "UK"
        "india", "indian" -> "India"
        else -> name.trim().trimEnd('.')
    }

    /** "Bachelor's or Master's" is met by the lowest of them. */
    private fun degree(text: String, profile: Map<String, String>): Condition {
        val need = Regex(LEVEL, RegexOption.IGNORE_CASE).findAll(text).mapNotNull { levelOf(it.value) }.minOrNull()
            ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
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
    private fun levelOf(words: String): Int? {
        val w = words.lowercase().replace("’", "'").replace(".", "")
        val first = w.substringBefore(' ')
        return when {
            w.replace(" ", "").startsWith("phd") -> 4
            w.startsWith("master") || first == "mtech" || first == "mba" -> 3
            w.startsWith("bachelor") || first == "ba" || first == "btech" -> 2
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

    /** The money I could put in, as my profile line writes it ("₹2,000"); null when it names no number. */
    internal fun money(profile: Map<String, String>): Double? = profile["money"]?.let { NUMBER.find(it)?.value?.replace(",", "")?.toDoubleOrNull() }

    private fun fee(text: String, sum: Amount, profile: Map<String, String>, days: Long): Condition {
        if (sum.currency != "INR") return Condition(text, Verdict.UNKNOWN, "Depends on the currency.")
        val money = money(profile) ?: return Condition(text, Verdict.UNKNOWN, NO_PROFILE)
        if (sum.low <= money) return Condition(text, Verdict.MET, "Within what you can put in.")
        val time = if (days >= FEE_DAYS) TIME_LEFT else CANT_CHANGE
        return Condition(text, Verdict.SHORT, "Above what you can put in. $time")
    }

    private fun plural(word: String, n: Int) = if (n == 1) word else word + "s"
}

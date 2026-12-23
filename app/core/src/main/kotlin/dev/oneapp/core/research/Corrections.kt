package dev.oneapp.core.research

import dev.oneapp.core.model.*
import dev.oneapp.core.text.Words
import java.time.LocalDateTime

/** A correction read from one sentence: the changed plan, and the line I see under it. */
data class Corrected(val plan: TopicPlan, val line: String)

/** Reads a short correction ("less about mining", "weekly") into a changed plan, by fixed rows and no AI. null = no row fits. */
object Corrections {
    private const val MAX_DAYS = 30
    private val SPACES = Regex("""\s+""")
    private val DOMAIN = Regex("""[a-z0-9-]+(?:\.[a-z0-9-]+)+""")
    private val LANGUAGES = mapOf("japanese" to "ja", "hindi" to "hi", "french" to "fr", "german" to "de", "spanish" to "es", "chinese" to "zh")
    private val LANGUAGE_SPLIT = Regex(""",\s*|\s+and\s+""")
    private val LANGUAGE_PART = Regex("""^(?:in |also )?(\w+)$""")
    private val ONLY_FROM = Regex("""^only from (.+)$""")
    private val NOT_FROM = Regex("""^not from (.+)$""")
    private val LESS = Regex("""^(?:less about|not about|without|not|no) (.+)$""")
    private val MORE = Regex("""^(?:more(?: about)?|also) (.+)$""")
    private val ONLY = Regex("""^only (.+)$""")
    private val EVERY = Regex("""^every (\d+) days?$""")
    private val RHYTHM_WORDS = mapOf("daily" to 1, "weekly" to 7, "monthly" to 30)
    private val UNTIL = Regex("""^until (.+)$""")

    /** The plan changed by one sentence of mine, or null when no row fits. [title] is the topic's title, used in the new queries. */
    fun read(sentence: String, plan: TopicPlan, title: String, now: LocalDateTime): Corrected? {
        val s = Words.plain(sentence).trim().trimEnd('.', '!', '?').replace(SPACES, " ")
        ONLY_FROM.matchEntire(s)?.let { m ->
            val site = domain(m.groupValues[1]) ?: return null
            return Corrected(plan.copy(sitesOnly = (plan.sitesOnly + site).distinct()), "I'll only read $site.")
        }
        NOT_FROM.matchEntire(s)?.let { m ->
            val site = domain(m.groupValues[1]) ?: return null
            return Corrected(plan.copy(sitesNot = (plan.sitesNot + site).distinct()), "I'll leave out $site.")
        }
        languages(s)?.let { codes -> return Corrected(plan.copy(languages = (plan.languages + codes.map { it.second }).distinct(), queries = plan.queries +
            codes.map { PlanQuery(title, Place.NEWS, it.second) }), "I'll read ${codes.joinToString(" and ") { it.first.replaceFirstChar { c -> c.uppercase() } }} too.") }
        LESS.matchEntire(s)?.let { m ->
            val word = m.groupValues[1]
            return Corrected(plan.copy(not = (plan.not + word).distinct(), must = plan.must.filter { Words.plain(it) != word },
                may = plan.may.filter { Words.plain(it) != word }), "I'll skip “$word” from now on.")
        }
        MORE.matchEntire(s)?.let { m ->
            val word = m.groupValues[1]
            return Corrected(plan.copy(may = (plan.may + word).distinct(), queries = plan.queries + PlanQuery("$title $word")), "I'll look for more on “$word”.")
        }
        ONLY.matchEntire(s)?.let { m ->
            val word = m.groupValues[1]
            // "Only" narrows the searches themselves, in the same places and languages.
            val queries = plan.queries.map { it.copy(text = "$title $word") }.distinct().ifEmpty { listOf(PlanQuery("$title $word")) }
            return Corrected(plan.copy(must = listOf(word), queries = queries), "I'll only look for “$word”.")
        }
        EVERY.matchEntire(s)?.let { m -> return every(m.groupValues[1].toIntOrNull(), plan) }
        RHYTHM_WORDS[s]?.let { return every(it, plan) }
        UNTIL.matchEntire(s)?.let { m -> return until(m.groupValues[1], plan, now) }
        return null
    }

    private fun every(days: Int?, plan: TopicPlan): Corrected? {
        if (days == null || days !in 1..MAX_DAYS) return null
        val words = if (days == 1) "every day" else "every $days days"
        return Corrected(plan.copy(everyDays = days.toDouble()), "I'll look $words.")
    }

    private fun until(rest: String, plan: TopicPlan, now: LocalDateTime): Corrected {
        val today = now.toLocalDate()
        val day = PlanByRules.untilDay(rest, today) ?: return Corrected(plan.copy(untilEvent = rest, untilDate = null), "I'll follow this until $rest.")
        val month = day.month.name.lowercase().replaceFirstChar { it.uppercase() }
        // The year is said only when the day alone would be read as another one.
        val words = "${day.dayOfMonth} $month" + if (day.isBefore(today.plusYears(1))) "" else " ${day.year}"
        return Corrected(plan.copy(untilDate = day.toString(), untilEvent = null), "I'll follow this until $words.")
    }

    /** Every part of the sentence is a known language, optionally after "in" or "also": "in Japanese, also Hindi". */
    private fun languages(s: String): List<Pair<String, String>>? {
        val parts = s.split(LANGUAGE_SPLIT).map { part -> LANGUAGE_PART.matchEntire(part.trim())?.groupValues?.get(1) ?: return null }
        return parts.map { name -> (LANGUAGES[name] ?: return null).let { name to it } }
    }

    private fun domain(text: String): String? = DOMAIN.matchEntire(text.trim())?.value
}

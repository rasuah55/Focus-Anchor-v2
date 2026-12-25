package dev.oneapp.core.research

import dev.oneapp.core.model.*
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.text.DateReader
import dev.oneapp.core.text.Words
import java.time.LocalDate

/** A sentence turned into a topic before any AI is asked. preset = key of the ready plan it matched. ask = one question to me, answers = its two buttons. */
data class Planned(val title: String, val kind: TopicKind, val plan: TopicPlan, val preset: String?, val ask: String?, val answers: List<String>)

/** Plans a topic from one sentence with plain rules: under a second, no network, no AI. */
object PlanByRules {
    private const val TITLE_LETTERS = 40
    private const val MATCH = 0.35
    private const val MAX_QUERIES = 5
    private const val FIRST_WORDS = 6
    private const val EVERY_DAYS = 2.0
    private val LEAD_INS = listOf("I want to follow", "keep up with", "news about", "find me", "anything on", "track")
    private val MOVING = setOf("move", "moves", "moving", "go", "goes", "going", "happens", "happening", "changing", "growing", "new", "latest")
    private val NUMBERS = mapOf("a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "twelve" to 12)
    private val MONTHS = (1..12).associate { java.time.Month.of(it).name.lowercase() to java.time.Month.of(it) }
    private val UNTIL = Regex("""\s+(?:until|till)\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val FOR_SPAN = Regex("""\s+for\s+(\w+)\s+(day|days|week|weeks|month|months)$""", RegexOption.IGNORE_CASE)
    private val QUESTION = Regex("""^(who|what|when|where|why|how|is|are|does|can)\b""", RegexOption.IGNORE_CASE)
    private val TOKEN = Regex("""[\p{L}\p{M}\p{N}]+""")
    private val LATIN_LETTER = Regex("[a-z]")
    private val ADDRESS = Regex("""\S+@\S+|(?i:https?://|www\.)\S+""")
    private val WORK = setOf("job", "gig", "freelance", "internship", "client")
    private val FUNDING = setOf("fellowship", "grant", "scholarship", "course", "funding", "residency")
    private val EVENT = setOf("event", "meetup", "conference", "workshop", "hackathon", "festival", "community")
    private val GAP = listOf("build for", "gap", "complain", "annoying", "no good app").map { Regex("""\b${Regex.escape(it)}""") }
    private val LANGUAGE_WORDS = mapOf("japan" to "ja", "japanese" to "ja", "india" to "hi", "hindi" to "hi", "china" to "zh", "chinese" to "zh",
        "korea" to "ko", "korean" to "ko", "germany" to "de", "german" to "de", "france" to "fr", "french" to "fr", "spain" to "es", "spanish" to "es")

    /** Two known meanings of one word: the question, and the two buttons. addon = the words the answer adds to the sentence. */
    private class Ask(val question: String, val options: List<Pair<String, String>>)
    private val TWO_WAYS = mapOf(
        "gold" to Ask("Gold prices, or gold mining companies?", listOf("Gold prices" to "price", "Mining companies" to "mining companies")),
        "apple" to Ask("The company, or the fruit?", listOf("The company" to "company", "The fruit" to "fruit")),
        "amazon" to Ask("The company, or the rainforest?", listOf("The company" to "company", "The rainforest" to "rainforest")),
        "python" to Ask("The language, or the snake?", listOf("The language" to "language", "The snake" to "snake")),
        "java" to Ask("The language, or the island?", listOf("The language" to "language", "The island" to "island")),
        "jaguar" to Ask("The car, or the animal?", listOf("The car" to "car", "The animal" to "animal")),
        "mercury" to Ask("The planet, or the metal?", listOf("The planet" to "planet", "The metal" to "metal")),
    )

    private class Subject(val text: String, val untilDate: String?, val untilEvent: String?)

    /** The plan for a sentence. A ready plan that fits is taken whole; a word with two meanings gets its question and the first answer. */
    fun plan(sentence: String, ready: List<ReadyPlan>, country: String, today: LocalDate): Planned {
        val subject = subjectOf(sentence, today)
        val (kind, opp) = kindOf(sentence)
        val ask = TWO_WAYS[Words.plain(subject.text).trim()]
        if (ask != null) {
            val withFirst = Subject(subject.text + " " + ask.options.first().second, subject.untilDate, subject.untilEvent)
            return Planned(titleOf(withFirst.text, sentence), kind, rulesPlan(withFirst, kind, opp, country), null, ask.question, ask.options.map { it.first })
        }
        // A ready plan asked for in its own words is that plan, however few words its title shares with them.
        val fit = ready.firstOrNull { it.sentence == sentence } ?: if (otherMeaning(subject.text)) null else readyFit(subject.text, ready)
        if (fit != null) {
            val plan = fit.plan.copy(untilDate = subject.untilDate, untilEvent = subject.untilEvent, opp = opp)
            return Planned(fit.title, kind, plan, fit.key, null, emptyList())
        }
        return Planned(titleOf(subject.text, sentence), kind, rulesPlan(subject, kind, opp, country), null, null, emptyList())
    }

    /** The second meaning of a word, such as "gold mining companies": the ready plans are about the first one. */
    private fun otherMeaning(subject: String): Boolean {
        val plain = Words.plain(subject).trim()
        return TWO_WAYS.any { (word, ask) -> ask.options.drop(1).any { plain == "$word ${it.second}" } }
    }

    /** The sentence with the answer I chose to the question of [plan] added, to be planned again. choice = index of the button. */
    fun answered(sentence: String, choice: Int, today: LocalDate): String {
        val subject = subjectOf(sentence, today).text
        val ask = TWO_WAYS[Words.plain(subject).trim()] ?: return sentence
        return sentence.trim().trimEnd('?', '.', '!').replaceFirst(subject, subject + " " + ask.options[choice].second)
    }

    private fun subjectOf(sentence: String, today: LocalDate): Subject {
        var s = sentence.trim().trimEnd('?', '!', '.', ' ')
        var untilDate: String? = null
        var untilEvent: String? = null
        val span = FOR_SPAN.find(s)
        val until = if (span == null) UNTIL.find(s) else null
        if (span != null) {
            val n = NUMBERS[span.groupValues[1].lowercase()] ?: span.groupValues[1].toIntOrNull()
            val unit = span.groupValues[2].lowercase().removeSuffix("s")
            if (n != null) untilDate = when (unit) {
                "day" -> today.plusDays(n.toLong())
                "week" -> today.plusWeeks(n.toLong())
                else -> today.plusMonths(n.toLong())
            }.toString()
            s = s.substring(0, span.range.first)
        } else if (until != null) {
            val target = until.groupValues[1].trim().trimEnd('.')
            untilDate = untilDay(target, today)?.toString()
            if (untilDate == null) untilEvent = target
            s = s.substring(0, until.range.first)
        }
        var changed = true
        while (changed) {
            changed = false
            for (lead in LEAD_INS) if (s.startsWith(lead, ignoreCase = true) && (s.length == lead.length || s[lead.length] == ' ')) {
                s = s.substring(lead.length).trimStart(); changed = true
            }
        }
        return Subject(s.trim(), untilDate, untilEvent)
    }

    /** The day "until …" names: a month is its first day, the next time it comes; otherwise a date in the words. null = an event, not a day. */
    internal fun untilDay(target: String, today: LocalDate): LocalDate? {
        val month = MONTHS[target.lowercase()] ?: return DateReader.find(target, today.atStartOfDay()).firstOrNull()?.day
        val first = LocalDate.of(today.year, month, 1)
        return if (first.isAfter(today)) first else first.plusYears(1)
    }

    internal fun kindOf(text: String): Pair<TopicKind, OppKind?> {
        val t = text.trim()
        if (t.endsWith("?") || QUESTION.containsMatchIn(t)) return TopicKind.QUESTION to null
        val words = Words.all(text).toSet()
        val plain = Words.plain(text)
        return when {
            words.any { it in WORK } -> TopicKind.OPPORTUNITY to OppKind.WORK
            words.any { it in FUNDING } -> TopicKind.OPPORTUNITY to OppKind.FUNDING
            words.any { it in EVENT } -> TopicKind.OPPORTUNITY to OppKind.EVENT
            GAP.any { it.containsMatchIn(plain) } -> TopicKind.OPPORTUNITY to OppKind.GAP
            else -> TopicKind.INTEREST to null
        }
    }

    private fun titleOf(subject: String, sentence: String): String =
        subject.ifBlank { sentence.trim() }.replaceFirstChar { it.uppercase() }.take(TITLE_LETTERS).trim()

    /** The longest run of neighbouring words that are no stop or movement word is the must; the other runs are the may. */
    internal fun termsOf(subject: String): Pair<String?, List<String>> {
        val runs = mutableListOf<List<String>>()
        var run = mutableListOf<String>()
        for (token in TOKEN.findAll(Words.plain(subject)).map { it.value }) {
            // "s" and "t" are what is left of "what's" and "don't"
            if (Words.stem(token) in Words.STOP || token in MOVING || token == "s" || token == "t") {
                if (run.isNotEmpty()) { runs += run; run = mutableListOf() }
            } else run += token
        }
        if (run.isNotEmpty()) runs += run
        // "podcasts about gold": where to look is not what about, unless nothing else was said.
        val about = runs.filterNot { words -> words.all { Words.stem(it) in MEDIA } }.ifEmpty { runs }
        val longest = about.indices.maxByOrNull { about[it].size } ?: return null to emptyList()
        return about[longest].joinToString(" ") to about.filterIndexed { i, _ -> i != longest }.map { it.joinToString(" ") }
    }

    private fun rulesPlan(subject: Subject, kind: TopicKind, opp: OppKind?, country: String): TopicPlan {
        // Cut into words, an address or a link would pass the check on what may be searched: taken out first.
        val text = subject.text.replace(ADDRESS, " ").trim()
        val plain = Words.plain(text)
        // Hindi, Japanese and the like have no word the rules know: one news query of the first words, no must.
        val (must, may) = if (LATIN_LETTER.containsMatchIn(plain)) termsOf(text) else null to emptyList()
        val places = placesOf(plain, kind)
        val languages = listOf("en") + LANGUAGE_WORDS.filterKeys { key -> TOKEN.findAll(plain).any { it.value == key } }.values.distinct()
        val lookFor = listOf(
            if (must == null) "News and reports about $text." else "News and reports about $must" + (if (may.isEmpty()) "" else ", above all ${may.joinToString(", ")}") + ".",
        ) + places.mapNotNull { EXTRA_LINES[it] }
        val queries = if (must == null) {
            listOf(PlanQuery(plain.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(FIRST_WORDS).joinToString(" "), Place.NEWS))
        } else buildList {
            add(PlanQuery(must, Place.NEWS))
            may.firstOrNull()?.let { add(PlanQuery("$must $it", Place.NEWS)) }
            if (kind == TopicKind.OPPORTUNITY) {
                add(PlanQuery("$text $country", Place.WEB))
                add(PlanQuery("$text remote", Place.WEB))
            }
            for (place in places.filter { it != Place.NEWS }) add(PlanQuery(must, place))
            for (code in languages.drop(1)) add(PlanQuery(must, Place.NEWS, code))
        }
        return TopicPlan(
            lookFor = lookFor,
            queries = queries.filter { Outgoing.check(it.text) != null }.take(MAX_QUERIES),
            must = listOfNotNull(must), may = may, languages = languages, everyDays = EVERY_DAYS, depth = Depth.AUTO,
            untilDate = subject.untilDate, untilEvent = subject.untilEvent, opp = opp,
        )
    }

    /** Where the search is sent: always news; more places when the words say so. */
    private fun placesOf(plain: String, kind: TopicKind): List<Place> {
        val tokens = TOKEN.findAll(plain).map { Words.stem(it.value) }.toSet()
        fun has(vararg words: String) = words.any { if (it.contains(' ')) plain.contains(it) else it in tokens }
        return buildList {
            add(Place.NEWS)
            if (has("paper", "study", "research")) add(Place.PAPERS)
            if (has("repo", "github", "library", "open source", "tool")) add(Place.REPOS)
            if (has("app")) add(Place.APPS)
            if (has("video", "channel")) add(Place.VIDEOS)
            if (has("podcast", "episode")) add(Place.PODCASTS)
            if (has("opinion", "discussion", "people think")) add(Place.FORUMS)
            if (kind == TopicKind.OPPORTUNITY) add(Place.WEB)
        }
    }

    private val MEDIA = setOf("video", "channel", "podcast", "episode")

    private val EXTRA_LINES = mapOf(
        Place.PAPERS to "Papers and studies.", Place.REPOS to "Code and projects on GitHub.", Place.APPS to "Apps and releases.",
        Place.VIDEOS to "Videos.", Place.PODCASTS to "Podcast episodes.",
        Place.FORUMS to "Discussions on forums.", Place.WEB to "Pages on the web.",
    )

    private fun readyFit(subject: String, ready: List<ReadyPlan>): ReadyPlan? {
        val mine = counts(Words.of(subject))
        return ready.map { it to cosine(mine, counts(Words.of(it.title + " " + it.lookFor.joinToString(" ")))) }
            .filter { it.second >= MATCH }.maxByOrNull { it.second }?.first
    }

    private fun counts(words: List<String>): Map<String, Double> = words.groupingBy { it }.eachCount().mapValues { it.value.toDouble() }

    private fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        val la = kotlin.math.sqrt(a.values.sumOf { it * it })
        val lb = kotlin.math.sqrt(b.values.sumOf { it * it })
        if (la == 0.0 || lb == 0.0) return 0.0
        return a.entries.sumOf { (word, n) -> n * (b[word] ?: 0.0) } / (la * lb)
    }
}

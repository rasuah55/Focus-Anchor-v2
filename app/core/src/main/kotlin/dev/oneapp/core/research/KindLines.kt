package dev.oneapp.core.research

import dev.oneapp.core.model.Place
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.text.Words
import kotlin.math.abs

/** The lines a card of each kind says, and the rules that keep money topics from giving advice (I1.1, I2.1, I3.1, I4.1). */
object KindLines {
    private val ADVICE = listOf(
        "you should buy", "you should sell", "investors should", "buy now", "sell now", "time to buy", "time to sell", "worth buying",
        "buy the dip", "book profits", "strong buy", "buy rating", "sell rating", "we recommend",
    ).map { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE) }
    private val MONEY_WORDS = setOf("gold", "stock", "share", "fund", "market", "bank", "banking", "debt", "invest", "investing", "investment",
        "investor", "equity", "bond", "rupee", "rate")
    private val PHONE_NEWS = setOf("launch", "launched", "unveil", "unveiled", "price")
    private val NOT_PHONE_NEWS = setOf("deal", "leak", "leaked", "rumour", "rumor", "rumoured", "discount")
    private val AMOUNT = Regex("""(?:₹|\bRs\.?)\s?(\d{1,3}(?:,\d{2,3})+|\d+)(?:\.\d+)?""")
    private val PRICE_WORDS = Regex("""(?i)\b(?:price|priced|starts|starting|launched)\b""")

    const val NO_PRICE = "No price in India yet."
    private val TECH_WORDS = setOf("software", "app", "ai", "llm", "model", "release", "version", "library", "tool", "repo", "github", "code",
        "compiler", "framework", "sdk", "api", "android", "linux", "browser", "database", "phone", "smartphone")

    /** A topic about phones: its name says so. */
    fun aboutPhones(title: String): Boolean = Words.all(title).any { it == "phone" || it == "smartphone" }

    /** About software, AI models or a project's tools. A money topic never is, unless it is one of the ready tech plans. */
    fun isTech(t: Topic): Boolean {
        if (t.kind == TopicKind.PROJECT_WATCH) return true
        if (First.topics.any { it.key == t.preset && it.area == "Tech and AI" }) return true
        if (isMoney(t.plan, t.title)) return false
        return t.plan.queries.any { it.place == Place.REPOS || it.place == Place.APPS } ||
            (listOf(t.title) + t.plan.lookFor + t.plan.must).any { s -> Words.all(s).any { it in TECH_WORDS } }
    }

    /** The last sentence of an app's card, from the store it was found in. What the store doesn't tell is said to be not known. */
    fun appAt(url: String?): String = when (url.orEmpty().substringAfter("://").removePrefix("www.").substringBefore('/')) {
        "apt.izzysoft.de", "f-droid.org" -> app("Free", android = true, ios = false)
        "play.google.com" -> app(null, android = true, ios = false)
        "apps.apple.com" -> app(null, android = false, ios = true)
        else -> app(null, android = false, ios = false)
    }

    /** The last sentence of an app's card: "Free · Android", "₹499 · iPhone only, listed for the idea". */
    fun app(price: String?, android: Boolean, ios: Boolean): String {
        val where = when {
            android && ios -> "Android and iPhone"
            ios -> "iPhone only, listed for the idea"
            android -> "Android"
            else -> "Platform not given"
        }
        return "${price ?: "Price not given"} · $where"
    }

    /** True when the title or the plan speaks of money: gold, stock, share, fund, market, bank, debt, invest, equity, bond, rupee or rate. */
    fun isMoney(plan: TopicPlan, title: String): Boolean =
        (listOf(title) + plan.lookFor + plan.queries.map { it.text }).any { text ->
            Words.all(text).any { it in MONEY_WORDS }
        }

    /** The text without the sentences that tell me what to buy or sell, in any capitals. Empty when nothing is left. */
    fun noAdvice(text: String): String = Words.sentences(text).filter { s -> ADVICE.none { it.containsMatchIn(s) } }.joinToString(" ")

    /** A money title that gives advice becomes "A view from <site> on <topic>". Any other title stays as it is. */
    fun title(title: String, site: String, topic: String): String = if (ADVICE.none { it.containsMatchIn(title) }) title else "A view from $site on $topic"

    /** The first line of a release card, for a release that is not a big one: what it could change in a project. */
    fun release(helps: String?): String = helps?.let { "Could change something in $it." } ?: "Nothing in your projects seems to change."

    /** A paper's two lines: how many sources report it working, then its use for my projects. */
    fun technique(confirms: Int, helps: String?): String {
        val proof = when (confirms) {
            // one source is the paper itself
            0, 1 -> "Tried only by its authors so far."
            else -> "$confirms sources report it working."
        }
        val use = helps?.let { "Could help $it." } ?: "No use for your projects that I can see."
        return "$proof $use"
    }

    /** "About ₹79,999 in India." for the first rupee amount of 5,000 or more near a price word; else "No price in India yet.". */
    fun phonePrice(text: String): String {
        val priceAt = PRICE_WORDS.findAll(text).map { it.range.first }.toList()
        val found = AMOUNT.findAll(text).firstOrNull { m ->
            val value = m.groupValues[1].replace(",", "").toLongOrNull()
            value != null && value >= 5_000 && priceAt.any { abs(it - m.range.first) <= 200 }
        }
        return found?.let { "About ${it.value} in India." } ?: NO_PRICE
    }

    /** A phone launch, not a deal, leak, rumour or discount. */
    fun isPhone(title: String): Boolean {
        val words = Words.all(title).toSet()
        return words.any { it in PHONE_NEWS } && words.none { it in NOT_PHONE_NEWS }
    }
}

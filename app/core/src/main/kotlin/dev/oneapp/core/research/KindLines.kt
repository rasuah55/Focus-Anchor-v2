package dev.oneapp.core.research

import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.text.Words
import kotlin.math.abs

/** The lines a card of each kind says, and the rules that keep money topics from giving advice (I1.1, I2.1, I3.1, I4.1). */
object KindLines {
    private val ADVICE = listOf(
        "you should buy", "you should sell", "investors should", "buy now", "sell now", "time to buy", "time to sell", "worth buying",
        "buy the dip", "book profits", "strong buy", "buy rating", "sell rating", "we recommend",
    ).map { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE) }
    private val MONEY_WORDS = listOf("gold", "stock", "share", "fund", "market", "bank", "debt", "invest", "equity", "bond", "rupee", "rate")
    private val PHONE_NEWS = setOf("launch", "unveil", "unveiled", "price")
    private val NOT_PHONE_NEWS = setOf("deal", "leak", "rumour", "rumor", "discount")
    private val AMOUNT = Regex("""(?:₹|\bRs\.?)\s?(\d{1,3}(?:,\d{2,3})+|\d+)(?:\.\d+)?""")
    private val PRICE_WORDS = Regex("""(?i)\b(?:price|priced|starts|starting|launched)\b""")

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
            Words.all(text).any { word -> MONEY_WORDS.any { word.startsWith(it) } }
        }

    /** The text without the sentences that tell me what to buy or sell, in any capitals. Empty when nothing is left. */
    fun noAdvice(text: String): String = Words.sentences(text).filter { s -> ADVICE.none { it.containsMatchIn(s) } }.joinToString(" ")

    /** A money title that gives advice becomes "A view from <site> on <what is left>". Any other title stays as it is. */
    fun title(title: String, site: String): String {
        val kept = noAdvice(title)
        if (kept == title.trim()) return title
        return if (kept.isEmpty()) "A view from $site" else "A view from $site on $kept"
    }

    /** The first line of a release card, for a release that is not a big one: what it could change in a project. */
    fun release(helps: String?): String = helps?.let { "Could change something in $it." } ?: "Nothing in your projects seems to change."

    /** A paper's two lines: how many sources report it working, then its use for my projects. */
    fun technique(confirms: Int, helps: String?): String {
        val proof = when (confirms) {
            0 -> "Tried only by its authors so far."
            1 -> "1 source reports it working."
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
        return found?.let { "About ${it.value} in India." } ?: "No price in India yet."
    }

    /** A phone launch, not a deal, leak, rumour or discount. */
    fun isPhone(title: String): Boolean {
        val words = Words.all(title).toSet()
        return words.any { it in PHONE_NEWS } && words.none { it in NOT_PHONE_NEWS }
    }
}

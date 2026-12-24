package dev.oneapp.core.opps

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.floor

/** A sum of money as a page wrote it. per = "month", "year", … or null for a one-off sum. */
data class Amount(val low: Double, val high: Double?, val currency: String, val per: String?)

/** Finds money in a page's words and shows it in rupees, with the original beside it. Rules only. */
object Rupees {
    private const val SIGN = """₹|INR|Rs\.?|US\$|USD|\$|€|EUR|£|GBP"""
    private const val SCALE = """lakhs?|lacs?|LPA\b|L\b|crores?|cr\b|million|billion|mn\b|bn\b|m\b|k\b"""
    private val MONEY = Regex(
        """(?<![A-Za-z])(?<cur>$SIGN)\s?(?<lo>\d[\d,]*(?:\.\d+)?)\s?(?<mul>$SCALE)?(?:/-)?""" +
            """(?:\s?(?:-|–|—|to)\s?(?<curhi>$SIGN)?\s?(?<hi>\d[\d,]*(?:\.\d+)?)\s?(?<mulhi>$SCALE)?(?:/-)?)?""" +
            """(?:\s*(?:/\s*|per\s+|an?\s+|every\s+|for\s+a\s+period\s+of\s+(?:one\s+)?)(?<per>hour|hr|day|week|month|mo|annum|year|yr|word|article|piece|project)""" +
            """(?![a-z])|\s*(?<adv>hourly|daily|weekly|monthly|yearly|annually|p\.\s?m\.|pm|p\.\s?a\.|pa)(?![a-z]))?""",
        RegexOption.IGNORE_CASE,
    )
    private val FEE = Regex(
        """(?i)\b(?:application|entry|submission|reading|registration)\s+fee\s*(?:of|is|:)?\s*(?<amt>(?:₹|INR|Rs\.?|US\$|\$|€|""" +
            """£)\s?\d[\d,]*(?:\.\d+)?|\d[\d,]*(?:\.\d+)?\s*(?:US\s+Dollars?|USD|INR|EUR))""",
    )
    internal val NO_FEE = Regex(
        """(?i)\b(?:no\s+(?:application|entry|submission|reading|registration)\s+fees?|(?:application|entry|submission|reading|registration)\s+fees?""" +
            """\s*:?\s*(?:is\s+)?(?:no\s+fee|nil|free|none|(?:₹|INR|Rs\.?|US\$|\$|€|£)?\s?0(?![\d.,])(?:\s*(?:US\s+Dollars?|USD|INR|EUR))?)|""" +
            """free\s+to\s+(?:apply|enter|submit))\b""",
    )
    /** Words before a sum that make it something I pay, not something I get. */
    private val COST_BEFORE = Regex(
        """(?i)(?:\b(?:application|entry|submission|reading|registration|participation|processing|exam|tuition|course|ticket)\s+fees?\b""" +
            """[^₹$€£\d.]{0,25}|\b(?:costs?|price[ds]?|tickets?)\s*(?:of|is|:)?\s*)$""",
    )
    private val UP_TO = Regex("""(?i)\bup\s?to\s*(?::\s*)?$""")
    private val NUMBER = Regex("""\d[\d,]*(?:\.\d+)?""")
    private val MONEY_WORD = Regex("""(?i)\b(?:stipend|salar|pay|fee|prize|grant|award|rate)""")
    private const val NEAR_LETTERS = 80
    private const val BEFORE_LETTERS = 45

    /**
     * Every sum of money in [text], in order. A number with no money sign, or with no period or money word near it, is not money.
     * A fee of 0 is no fee. "up to X" has low = 0 and high = X.
     */
    fun find(text: String): List<Amount> = (fees(text) + sums(text)).sortedBy { it.first.first }.map { it.second }

    /** The first sum that is paid to me, never a fee or a price. */
    fun pay(text: String): Amount? = sums(text).firstOrNull { !COST_BEFORE.containsMatchIn(before(text, it.first)) }?.second

    /** The fee to apply, or null when there is none or the page doesn't say. */
    fun fee(text: String): Amount? = fees(text).firstOrNull()?.second

    /** The page says that applying costs nothing. It wins over a fee named elsewhere. */
    fun free(text: String): Boolean = NO_FEE.containsMatchIn(text)

    /** Each fee to apply with the words that name it; none when applying costs nothing. */
    internal fun fees(text: String): List<Pair<IntRange, Amount>> =
        if (free(text)) emptyList() else FEE.findAll(text).toList().mapNotNull { m -> feeOf(m.groups["amt"]!!.value)?.let { m.range to it } }

    private fun sums(text: String): List<Pair<IntRange, Amount>> {
        val fees = FEE.findAll(text).map { it.range }.toList()
        return MONEY.findAll(text)
            .filter { m -> fees.none { m.range.first in it } }
            .filter { m -> m.groups["per"] != null || m.groups["adv"] != null || moneyWordNear(text, m.range) }
            .map { m -> m.range to fromMatch(m, UP_TO.containsMatchIn(before(text, m.range))) }
            .toList()
    }

    private fun before(text: String, range: IntRange): String = text.substring(maxOf(0, range.first - BEFORE_LETTERS), range.first)

    /** The sum as shown: rupees exact when already in rupees; otherwise about rupees, rounded, with the original in brackets. No rate: the original alone. */
    fun show(a: Amount, inrPer: (String) -> Double?): String {
        val per = a.per?.let { " " + perWords(it) }.orEmpty()
        val most = a.high?.takeIf { a.low == 0.0 }
        val upTo = if (most != null) "up to " else ""
        val low = most ?: a.low
        val high = if (most != null) null else a.high
        if (a.currency == "INR") return upTo + rupeeText(low, high) + per
        val original = a.currency + " " + plain(low) + high?.let { " to " + plain(it) }.orEmpty()
        val rate = inrPer(a.currency) ?: return upTo + original + per
        return upTo + "about " + rupeeText(roundRupees(low * rate), high?.let { roundRupees(it * rate) }) + per + " ($original)"
    }

    private fun fromMatch(m: MatchResult, upTo: Boolean): Amount {
        val currency = code(m.groups["cur"]!!.value)
        val rawLow = number(m.groups["lo"]!!.value)
        val rawHigh = m.groups["hi"]?.let { number(it.value) }
        val highName = m.groups["mulhi"]?.value
        // "5-10 lakh" shares its unit; "50,000 to 1 lakh" does not.
        val lowName = m.groups["mul"]?.value ?: highName?.takeIf { rawHigh != null && rawLow <= rawHigh }
        val low = rawLow * unit(lowName)
        val otherCurrency = m.groups["curhi"]?.value?.let { code(it) != currency } == true
        // A smaller "high" is no range ("to 3 winners"), and another currency is the same sum said twice.
        val high = rawHigh?.let { it * unit(highName ?: lowName?.takeIf { _ -> rawLow <= it }) }?.takeIf { !otherCurrency && it >= low }
        val written = m.groups["per"]?.value ?: m.groups["adv"]?.value
        val per = written?.let(::period) ?: "year".takeIf { lowName.equals("LPA", true) || highName.equals("LPA", true) }
        return if (high == null && upTo) Amount(0.0, low, currency, per) else Amount(low, high, currency, per)
    }

    private fun period(s: String): String = when (val p = s.lowercase().replace(".", "").replace(" ", "")) {
        "hr", "hourly" -> "hour"
        "daily" -> "day"
        "weekly" -> "week"
        "mo", "monthly", "pm" -> "month"
        "annum", "yr", "yearly", "annually", "pa" -> "year"
        else -> p
    }

    private fun feeOf(text: String): Amount? {
        val digits = NUMBER.find(text)!!.value
        val value = number(digits)
        if (value == 0.0) return null
        return Amount(value, null, code(text.replace(digits, "")), null)
    }

    private fun moneyWordNear(text: String, range: IntRange): Boolean =
        MONEY_WORD.containsMatchIn(text.substring(maxOf(0, range.first - NEAR_LETTERS), minOf(text.length, range.last + 1 + NEAR_LETTERS)))

    private fun number(s: String): Double = s.replace(",", "").toDouble()

    private fun unit(s: String?): Double {
        val u = s?.lowercase() ?: return 1.0
        return when {
            u.startsWith("l") -> 100_000.0
            u.startsWith("cr") -> 10_000_000.0
            u.startsWith("b") -> 1_000_000_000.0
            u.startsWith("m") -> 1_000_000.0
            else -> 1_000.0
        }
    }

    private fun code(raw: String): String = when (raw.trim().replace(Regex("\\s+"), " ").uppercase().trimEnd('.')) {
        "₹", "INR", "RS" -> "INR"
        "\$", "US\$", "USD", "US DOLLAR", "US DOLLARS" -> "USD"
        "€", "EUR" -> "EUR"
        "£", "GBP" -> "GBP"
        else -> raw.trim()
    }

    private fun perWords(per: String): String = when (per) {
        "hour" -> "an hour"
        "article" -> "an article"
        else -> "a $per"
    }

    /** Round half up: under 100 to 1, under 1,000 to 10, under 10,000 to 100, above to 1,000. */
    private fun roundRupees(x: Double): Double {
        val step = when {
            x < 100 -> 1.0
            x < 1_000 -> 10.0
            x < 10_000 -> 100.0
            else -> 1_000.0
        }
        return floor(x / step + 0.5) * step
    }

    private fun rupeeText(low: Double, high: Double?): String = "₹" + exact(low) + high?.let { " to ₹" + exact(it) }.orEmpty()

    /** Rupees keep their figure: Indian grouping, and paise only when there are some. */
    private fun exact(x: Double): String {
        val parts = BigDecimal.valueOf(x).setScale(2, RoundingMode.HALF_UP).toPlainString().split('.')
        val paise = parts.getOrNull(1)?.takeIf { it != "00" }
        return indian(parts[0].toLong()) + (paise?.let { ".$it" }.orEmpty())
    }

    private fun indian(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        return s.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
    }

    /** The original currency keeps western grouping, as the page wrote it. */
    private fun plain(x: Double): String = if (x == floor(x)) String.format(Locale.US, "%,d", x.toLong()) else String.format(Locale.US, "%,.2f", x)
}

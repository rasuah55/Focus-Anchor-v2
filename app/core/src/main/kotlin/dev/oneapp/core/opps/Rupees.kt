package dev.oneapp.core.opps

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.floor

/** A sum of money as a page wrote it. per = "month", "year", … or null for a one-off sum. */
data class Amount(val low: Double, val high: Double?, val currency: String, val per: String?)

/** Finds money in a page's words and shows it in rupees, with the original beside it. Rules only. */
object Rupees {
    private val MONEY = Regex(
        """(?<![A-Za-z])(?<cur>₹|INR|Rs\.?|US\$|USD|\$|€|EUR|£|GBP)\s?(?<lo>\d[\d,]*(?:\.\d+)?)\s?(?<mul>lakhs?|lacs?|L\b|crores?|cr\b|k\b)?(?:/-)?""" +
            """(?:\s?(?:-|–|to)\s?(?:₹|INR|Rs\.?|\$|€|£)?\s?(?<hi>\d[\d,]*(?:\.\d+)?)\s?(?<mulhi>lakhs?|lacs?|L\b|crores?|cr\b|k\b)?)?""" +
            """(?:\s*(?:/|per\s+|a\s+|for\s+a\s+period\s+of\s+(?:one\s+)?)(?<per>hour|hr|day|week|month|annum|year|yr|word|article|piece|project))?""",
        RegexOption.IGNORE_CASE,
    )
    private val FEE = Regex(
        """(?i)\b(?:application|entry|submission|reading|registration)\s+fee\s*(?:of|is|:)?\s*(?<amt>(?:₹|INR|Rs\.?|US\$|\$|€|""" +
            """£)\s?\d[\d,]*(?:\.\d+)?|\d[\d,]*(?:\.\d+)?\s*(?:US\s+Dollars?|USD|INR|EUR))""",
    )
    private val NUMBER = Regex("""\d[\d,]*(?:\.\d+)?""")
    private val MONEY_WORD = Regex("""(?i)\b(?:stipend|salar|pay|fee|prize|grant|award|rate)""")
    private const val NEAR_LETTERS = 80

    /** Every sum of money in [text], in order. A number with no money sign, or with no period or money word near it, is not money. A fee of 0 is no fee. */
    fun find(text: String): List<Amount> {
        val fees = FEE.findAll(text).toList()
        val feeSums = fees.mapNotNull { m -> feeOf(m.groups["amt"]!!.value)?.let { m.range to it } }
        val sums = MONEY.findAll(text)
            .filter { m -> fees.none { f -> m.range.first in f.range } }
            .filter { m -> m.groups["per"] != null || moneyWordNear(text, m.range) }
            .map { m -> m.range to fromMatch(m) }
        return (feeSums + sums).sortedBy { it.first.first }.map { it.second }
    }

    /** The sum as shown: rupees exact when already in rupees; otherwise about rupees, rounded, with the original in brackets. No rate: the original alone. */
    fun show(a: Amount, inrPer: (String) -> Double?): String {
        val per = a.per?.let { " " + perWords(it) }.orEmpty()
        if (a.currency == "INR") return rupeeText(a.low, a.high) + per
        val original = a.currency + " " + plain(a.low) + a.high?.let { " to " + plain(it) }.orEmpty()
        val rate = inrPer(a.currency) ?: return original + per
        return "about " + rupeeText(roundRupees(a.low * rate), a.high?.let { roundRupees(it * rate) }) + per + " ($original)"
    }

    private fun fromMatch(m: MatchResult): Amount {
        val lowUnit = unit(m.groups["mul"]?.value) ?: unit(m.groups["mulhi"]?.value)
        val highUnit = unit(m.groups["mulhi"]?.value) ?: lowUnit
        return Amount(
            low = number(m.groups["lo"]!!.value) * (lowUnit ?: 1.0),
            high = m.groups["hi"]?.let { number(it.value) * (highUnit ?: 1.0) },
            currency = code(m.groups["cur"]!!.value),
            per = m.groups["per"]?.value?.lowercase()?.let { if (it == "hr") "hour" else if (it == "annum" || it == "yr") "year" else it },
        )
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

    private fun unit(s: String?): Double? = when {
        s == null -> null
        s.startsWith("lak", true) || s.startsWith("lac", true) || s.equals("l", true) -> 100_000.0
        s.startsWith("cr", true) -> 10_000_000.0
        s.startsWith("k", true) -> 1_000.0
        else -> null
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

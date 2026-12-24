package dev.oneapp.core.text

import java.text.Normalizer

/** One way of cutting text into words, for filing, matching, merging and shortening. */
object Words {
    private val TOKEN = Regex("""[\p{L}\p{M}]*\p{N}+(?:[.,]\p{N}+)+|[\p{L}\p{M}\p{N}]+[+#]{0,2}""")
    private val CJK = Regex("""[\p{IsHan}\p{IsHiragana}\p{IsKatakana}ー]+""")
    private val LATIN = Regex("[a-z]+")
    private val SENTENCE_END = Regex("""(?<=[.!?।。！？])["'”’)]*\s+(?=["'“‘(]?[\p{Lu}\p{N}\p{Lo}])|\n+|(?<=[。！？])""")
    private val SHORT_FORMS = setOf("mr.", "mrs.", "ms.", "dr.", "prof.", "st.", "vs.", "no.", "inc.", "ltd.", "co.", "corp.", "fig.", "approx.", "e.g.", "i.e.", "etc.", "u.s.", "u.k.", "rs.", "jan.", "feb.", "mar.", "apr.", "jun.", "jul.", "aug.", "sep.", "sept.", "oct.", "nov.", "dec.")

    private val ACRONYMS = Regex("""\b(\p{Lu}{2,})s\b""")

    val STOP: Set<String> = ("a an the and or but if then than so of in on at to for from by with without into onto over under about after before between during as is are was were be been being am do does did done " +
        "has have had having will would can could should may might must shall not no nor it its this that these those there here he she they them his her their our your my me we you i who whom which what when where why how " +
        "all any both each few more most other some such only own same too very just also up down out off again once new says said say via amid per vs using use used get gets got make makes made one two").split(" ").toSet()

    /** Lower case, no accents on Latin letters. Signs of other scripts stay, since they change the word. */
    fun plain(text: String): String = Normalizer.normalize(
        Normalizer.normalize(text, Normalizer.Form.NFKD).filterNot { it in '\u0300'..'\u036f' }, Normalizer.Form.NFC).lowercase()

    /** Every word in order, cut to its stem, stop words included. "1,200" becomes "1200"; Chinese and Japanese give pairs of characters. */
    fun all(text: String): List<String> = TOKEN.findAll(plain(ACRONYMS.replace(text, "$1"))).flatMap { m ->
        val w = m.value
        when {
            w[0].isDigit() && w.contains(',') -> listOf(w.replace(",", ""))
            CJK.matches(w) && w.length > 2 -> w.windowed(2)
            else -> listOf(stem(w))
        }
    }.toList()

    /** The words that carry meaning. */
    fun of(text: String): List<String> = all(text).filter { it !in STOP && (it.length > 1 || it[0].isDigit() || !LATIN.matches(it)) }

    /** Harman's plural rule and little more: "policies" and "policy", "launches" and "launch", "niches" and "niche" are the same word. "ETFs" lost its s before. */
    fun stem(w: String): String = when {
        w.length < 4 || !LATIN.matches(w) -> w
        w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes") -> w.dropLast(2)
        w.endsWith("che") -> w.dropLast(1)
        w.endsWith("ies") && !w.endsWith("eies") && !w.endsWith("aies") -> w.dropLast(3) + "y"
        w.endsWith("es") && !w.endsWith("aes") && !w.endsWith("ees") && !w.endsWith("oes") -> w.dropLast(1)
        w.endsWith("s") && !w.endsWith("us") && !w.endsWith("ss") && !w.endsWith("is") -> w.dropLast(1)
        else -> w
    }

    /** True when every word of the phrase is there. A one-word phrase must be a whole word: "AI" is not in "rain". */
    fun has(words: Set<String>, phrase: String): Boolean = all(phrase).filter { it !in STOP }.let { it.isNotEmpty() && words.containsAll(it) }

    fun sentences(text: String): List<String> {
        val out = mutableListOf<String>()
        for (part in text.split(SENTENCE_END).map { it.trim() }.filter { it.isNotEmpty() }) {
            val last = out.lastOrNull()
            if (last != null && last.substringAfterLast(' ').lowercase() in SHORT_FORMS) out[out.lastIndex] = "$last $part" else out += part
        }
        return out
    }
}

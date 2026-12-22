package dev.oneapp.core.net

import dev.oneapp.core.text.Urls

/** What may leave the phone as a search. A query with a name-like address, a link or a phone number in it never does. */
object Outgoing {
    private const val MAX_WORDS = 12
    private val JAPANESE = Regex("""[\u3040-\u30FF\u3400-\u4DBF\u4E00-\u9FFF\uFF66-\uFF9F]+""")
    private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")
    private val PHONE = Regex("""\d(?:[ \-+()]*\d){9,}""")
    private val SPACES = Regex("""\s+""")

    /** The query trimmed, or null when it must not leave the phone (too long, an address, a link, a number, or nothing at all). */
    fun check(query: String): String? {
        val text = query.trim()
        if (text.isEmpty()) return null
        if (words(text) > MAX_WORDS) return null
        if (EMAIL.containsMatchIn(text)) return null
        if (Urls.inText(text).isNotEmpty()) return null
        if (PHONE.containsMatchIn(text)) return null
        return text
    }

    /** A run of Japanese letters counts one word per four letters; everything else counts by spaces. */
    private fun words(text: String): Int {
        val japanese = JAPANESE.findAll(text).sumOf { (it.value.length + 3) / 4 }
        return japanese + SPACES.split(JAPANESE.replace(text, " ").trim()).count { it.isNotEmpty() }
    }
}

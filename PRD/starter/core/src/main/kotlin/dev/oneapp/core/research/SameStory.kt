package dev.oneapp.core.research

import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Words
import kotlin.math.abs

/** What is needed to tell whether two items report the same thing. at = when it was published, or found. */
data class Story(val title: String, val url: String, val site: String, val at: Long)

object SameStory {
    private val CREDIT = Regex("""\s+[-–—|]\s+[^-–—|]{2,40}$""")

    /** Links must already be canonical (Urls.canonical). A missed pair only gives two cards; a wrong one hides news, so when in doubt this says no. */
    fun same(a: Story, b: Story): Boolean {
        if (a.url == b.url) return true
        val gap = abs(a.at - b.at) / HOUR_MS
        if (gap > 72) return false
        val ta = headline(a.title); val tb = headline(b.title)
        if (clash(ta, tb)) return false
        val wa = Words.of(ta).toSet(); val wb = Words.of(tb).toSet()
        if (wa.size < 3 || wb.size < 3) return wa == wb && wa.size >= 2 && gap <= 24
        val shared = (wa intersect wb).size
        val alike = shared.toDouble() / (wa union wb).size
        return alike >= 0.5 || (a.site != b.site && gap <= 48 && alike >= 0.33 && shared >= 4)
    }

    /** The title without the publisher's name at its end. */
    fun headline(title: String): String = title.replace(CREDIT, "").ifBlank { title }

    /** Different amounts, shares or versions mean different news, however alike the words are. */
    private fun clash(a: String, b: String): Boolean {
        val parts = listOf<(String) -> Set<String>>(
            { t -> Facts.VERSION.findAll(t).map { it.value.lowercase().removePrefix("v") }.toSet() },
            { t -> Facts.numbers(t).map { n -> Words.plain(n).replace(Regex("[\\s,]"), "") }.toSet() })
        return parts.any { of -> val x = of(a); val y = of(b); x.isNotEmpty() && y.isNotEmpty() && (x intersect y).isEmpty() }
    }
}

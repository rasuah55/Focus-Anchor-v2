package dev.oneapp.core.mail

import org.jsoup.Jsoup

/** Finds the link of a "please confirm your subscription" mail. The app never opens it; only my tap on Open does (I8.3). */
object Confirm {
    private val SUBJECT_PHRASES = listOf(
        "confirm your subscription", "confirm subscription", "please confirm", "confirm your email", "verify your email",
        "verify your subscription", "activate your subscription", "complete your subscription", "one more step",
        "confirm you want", "confirm your sign up",
    )
    private val CONFIRM_WORDS = Regex("""(?i)confirm|verify|activate|yes, subscribe""")

    /** The first https link whose text says confirm, verify, activate or "yes, subscribe", in a mail whose subject asks for it. Null when there is none. */
    fun link(subject: String, html: String): String? {
        // "Sign-up" and "sign up" are the same request. The body alone is not enough: any issue may say "verify".
        val asked = subject.replace('-', ' ')
        if (SUBJECT_PHRASES.none { asked.contains(it, ignoreCase = true) }) return null
        val doc = Jsoup.parse(html)
        return doc.select("a[href]").firstOrNull { a ->
            a.attr("href").trim().startsWith("https://", ignoreCase = true) && CONFIRM_WORDS.containsMatchIn(a.text())
        }?.attr("href")?.trim()
    }
}

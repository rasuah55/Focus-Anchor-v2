package dev.oneapp.core.mail

/** How a newsletter can be stopped: a one-click POST, a page to open in the browser, or nothing the app can use (I8.3). */
sealed interface Way {
    data class OneClick(val url: String) : Way
    data class Browser(val url: String) : Way
    data object None : Way
}

object Unsubscribe {
    private val ANGLE = Regex("""<([^>]+)>""")
    private const val ONE_CLICK = "List-Unsubscribe=One-Click"

    /**
     * listUnsubscribe = the List-Unsubscribe header; post = List-Unsubscribe-Post; authResults = Authentication-Results.
     * A POST is made only when the header asks for one-click and the mail's DKIM passed (RFC 8058). A mailto: link is never used.
     */
    fun way(listUnsubscribe: String?, post: String?, authResults: String?): Way {
        val url = httpsLink(listUnsubscribe) ?: return Way.None
        val oneClick = post?.trim().equals(ONE_CLICK, ignoreCase = true)
        val signed = authResults?.contains("dkim=pass", ignoreCase = true) == true
        return if (oneClick && signed) Way.OneClick(url) else Way.Browser(url)
    }

    /** The first https address of the header; the addresses are in angle brackets, or separated by commas. */
    private fun httpsLink(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val candidates = ANGLE.findAll(header).map { it.groupValues[1].filterNot { c -> c.isWhitespace() } }.toList().ifEmpty { header.split(',').map { it.trim() } }
        return candidates.firstOrNull { it.startsWith("https://", ignoreCase = true) }
    }
}

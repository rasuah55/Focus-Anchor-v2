package dev.oneapp.core.text

import java.net.URI
import java.net.URLDecoder

object Urls {
    private val LINK = Regex("""https?://[^\s<>"'\\]+""")
    private val TRACKING = Regex("""(?i)^(utm_.*|fbclid|gclid|dclid|msclkid|igsh(id)?|mc_[ce]id|_hs(enc|mi)|ref(_src|_url)?|cmp(id)?|si|feature|guccounter|guce_.*|spm|share_id|ocid|smid|smtyp)$""")
    private val FEEDBURNER = Regex("""^https://(?:feeds2?\.)?feedburner\.com/([^?]+)""")
    private val VIDEO_PATH = Regex("""^/(?:shorts|embed|live|v)/([\w-]{11})""")

    /** Every link in a text, in order, without the full stop or bracket that follows it. */
    fun inText(text: String): List<String> = LINK.findAll(text).map { m ->
        var link = m.value.trimEnd('.', ',', ';', ':', '!', '?', '…', '’', '”', '*', '_')
        while (link.endsWith(')') && link.count { it == ')' } > link.count { it == '(' }) link = link.dropLast(1)
        while (link.endsWith(']') && link.count { it == ']' } > link.count { it == '[' }) link = link.dropLast(1)
        link
    }.distinct().toList()

    /** One spelling per page, so the same page is never kept twice. Returns the text unchanged when it isn't a web address. */
    fun canonical(url: String): String {
        val u = runCatching { URI(url.trim()) }.getOrNull() ?: return url
        var host = u.host?.lowercase() ?: return url
        host = host.removePrefix("www.").removePrefix("m.").replace(".m.wikipedia.org", ".wikipedia.org")
        var path = (u.rawPath ?: "").ifEmpty { "/" }
        val query = (u.rawQuery ?: "").split('&').filter { it.isNotEmpty() && !TRACKING.matches(it.substringBefore('=')) }.sorted()
        videoId(host, path, query)?.let { return "https://youtube.com/watch?v=$it" }
        path = path.removeSuffix("/amp").removeSuffix("/amp/").removeSuffix("/index.html").trimEnd('/')
        return "https://$host$path" + if (query.isEmpty()) "" else "?" + query.joinToString("&")
    }

    /** The line when it is nothing but one address, without the spaces around it; else null. */
    fun only(line: String): String? = line.trim().takeIf { inText(it).singleOrNull() == it }

    /** [items] in the order their addresses stand in [text]; one whose address isn't in it comes last, as it was. */
    fun <T> inOrder(items: List<T>, text: String, url: (T) -> String): List<T> {
        val order = inText(text).map(::canonical)
        return items.sortedBy { order.indexOf(canonical(url(it))).let { at -> if (at < 0) order.size else at } }
    }

    /** One spelling per feed, so the same feed is never followed twice. Feedburner has several hosts, and its names ignore case. */
    fun feed(address: String): String {
        val page = canonical(address)
        val name = FEEDBURNER.find(page)?.groupValues?.get(1) ?: return page
        return "https://feeds.feedburner.com/" + name.lowercase()
    }

    /** The bare site: "news.google.com", "nature.com". */
    fun site(url: String): String = runCatching { URI(url).host }.getOrNull()?.lowercase()?.removePrefix("www.") ?: url

    private fun videoId(host: String, path: String, query: List<String>): String? = when (host) {
        "youtu.be" -> path.trim('/').take(11).takeIf { it.length == 11 }
        "youtube.com", "music.youtube.com", "youtube-nocookie.com" -> VIDEO_PATH.find(path)?.groupValues?.get(1)
            ?: query.firstOrNull { path == "/watch" && it.startsWith("v=") }?.let { URLDecoder.decode(it.drop(2), "UTF-8") }
        else -> null
    }
}

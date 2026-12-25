package dev.oneapp.core.feeds

import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.SourceState
import dev.oneapp.core.text.Urls
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** The file or list can't be taken at all: too big, too long, or made to do harm. The message is shown as it is. */
class CantRead(message: String) : Exception(message)

/**
 * One thing to follow, as a list named it. address = a web address, or the words of a name. feed = the address is the feed itself, so it can be
 * followed without asking anything first. line = what was written, to name it if it can't be followed.
 */
data class Listed(val address: String, val line: String, val title: String? = null, val kind: SourceKind? = null, val home: String? = null, val feed: Boolean = false, val name: Boolean = false)

/** What a list holds, each feed once, and the lines that couldn't be read. */
class FollowList(val entries: List<Listed>, val bad: List<String>)

/** Reads the lists I bring in (channels 1): lines I paste, an OPML file, or the subscriptions of a Google Takeout. All of them are untrusted. */
object FollowLists {
    const val MAX_BYTES = 5 * 1024 * 1024
    const val MOST = 500
    const val UNREADABLE = "That file can't be read."
    const val TOO_MANY = "I can take 500 at a time at most."

    private val BARE = Regex("""(?i)^([a-z0-9-]+\.)+[a-z]{2,}(/\S*)?$""")
    private val SCHEME = Regex("""(?i)^[a-z][a-z0-9+.-]*:(//|[^\s])""")
    private val CHANNEL = Regex("""^UC[\w-]{22}$""")

    /** A pasted list: one address or name a line. */
    fun lines(text: String): FollowList {
        if (text.length > MAX_BYTES) throw CantRead(TOO_MANY)
        val entries = ArrayList<Listed>()
        val bad = ArrayList<String>()
        for (line in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            val link = Urls.inText(line).firstOrNull()
            when {
                link != null -> entries += Listed(link, line)
                BARE.matches(line) -> entries += Listed("https://$line", line)
                SCHEME.containsMatchIn(line) -> bad += line
                else -> entries += Listed(line, line, name = true)
            }
        }
        return made(entries, bad, TOO_MANY)
    }

    /** A chosen file: OPML, subscriptions.csv, or the Takeout zip that holds it. */
    fun file(input: InputStream): FollowList {
        val from = BufferedInputStream(input)
        from.mark(2)
        val zip = from.read() == 'P'.code && from.read() == 'K'.code
        from.reset()
        val text = if (zip) fromZip(from) else decode(limited(from))
        return if (text.trimStart().startsWith("<")) opml(text) else csv(text)
    }

    private fun fromZip(from: InputStream): String {
        val zip = ZipInputStream(from)
        while (true) {
            val entry = zip.nextEntry ?: throw CantRead(UNREADABLE)
            if (!entry.isDirectory && entry.name.substringAfterLast('/').equals("subscriptions.csv", ignoreCase = true)) return decode(limited(zip))
        }
    }

    private fun limited(from: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = from.read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) throw CantRead(UNREADABLE)
        }
    }

    private fun decode(bytes: ByteArray): String {
        val utf16 = bytes.size > 1 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) || (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))
        return String(bytes, if (utf16) Charsets.UTF_16 else Charsets.UTF_8).removePrefix("\uFEFF")
    }

    private fun opml(text: String): FollowList {
        // A feed list declares nothing of its own: a file that does is made to do harm.
        if (text.contains("<!DOCTYPE", ignoreCase = true) || text.contains("<!ENTITY", ignoreCase = true)) throw CantRead(UNREADABLE)
        val root = Jsoup.parse(text, "", Parser.xmlParser()).children().firstOrNull()?.takeIf { it.tagName().equals("opml", ignoreCase = true) }
            ?: throw CantRead(UNREADABLE)
        val entries = ArrayList<Listed>()
        val bad = ArrayList<String>()
        for (outline in root.allElements.filter { it.tagName().equals("outline", ignoreCase = true) }) {
            val title = outline.attr("title").ifBlank { outline.attr("text") }.trim()
            val address = outline.attr("xmlUrl").trim()
            val feed = address.isNotEmpty() || outline.attr("type").equals("rss", ignoreCase = true) || outline.hasAttr("htmlUrl")
            if (!feed) continue // a folder
            if (web(address)) entries += Listed(address, title.ifEmpty { address }, title.ifEmpty { null }, kindOf(outline, address), outline.attr("htmlUrl").takeIf(::web), feed = true)
            else bad += listOf(title, address).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "A line without a name" }
        }
        return made(entries, bad, UNREADABLE)
    }

    private fun kindOf(outline: Element, address: String): SourceKind {
        val said = SourceKind.entries.firstOrNull { it.name == outline.attr("focusKind") && it in FOLLOWED }
        return said ?: if (Urls.site(address) == "youtube.com") SourceKind.YOUTUBE else SourceKind.FEED
    }

    private fun web(address: String): Boolean =
        (address.startsWith("https://", ignoreCase = true) || address.startsWith("http://", ignoreCase = true)) && address.none { it.isWhitespace() }

    /** Takeout's subscriptions.csv: the channel's id, its address, its title. The first line names the columns, in my language. */
    private fun csv(text: String): FollowList {
        val rows = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val entries = ArrayList<Listed>()
        val bad = ArrayList<String>()
        for ((n, row) in rows.withIndex()) {
            val cells = cells(row)
            val id = cells.firstOrNull().orEmpty()
            if (CHANNEL.matches(id)) {
                val title = cells.getOrNull(2)?.trim()?.ifEmpty { null }
                entries += Listed("https://www.youtube.com/feeds/videos.xml?channel_id=$id", title ?: row, title, SourceKind.YOUTUBE,
                    "https://www.youtube.com/channel/$id", feed = true)
            } else if (n > 0) {
                bad += row
            }
        }
        if (entries.isEmpty()) throw CantRead(UNREADABLE)
        return made(entries, bad, UNREADABLE)
    }

    private fun cells(row: String): List<String> {
        val out = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < row.length) {
            val c = row[i]
            if (quoted && c == '"' && row.getOrNull(i + 1) == '"') { cell.append('"'); i++ }
            else if (c == '"') quoted = !quoted
            else if (c == ',' && !quoted) { out += cell.toString(); cell.clear() }
            else cell.append(c)
            i++
        }
        out += cell.toString()
        return out
    }

    private fun made(entries: List<Listed>, bad: List<String>, tooMany: String): FollowList {
        if (entries.size + bad.size > MOST) throw CantRead(tooMany)
        return FollowList(entries.distinctBy { if (it.name) it.address.lowercase() else Urls.feed(it.address) }, bad)
    }

    private val FOLLOWED = setOf(SourceKind.FEED, SourceKind.YOUTUBE, SourceKind.PODCAST, SourceKind.FORUM)

    /** `following.opml`: the sources I picked, as any feed reader takes them; null when there is none. A newsletter's sender stays out. */
    fun opml(sources: List<Source>): String? {
        val mine = sources.filter { it.deletedAt == null && it.picked && it.state != SourceState.STOPPED && it.kind in FOLLOWED && web(it.address) }
            .sortedWith(compareBy({ it.title.lowercase() }, { it.address }))
        if (mine.isEmpty()) return null
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n<head><title>Following</title></head>\n<body>\n")
            for (s in mine) {
                append("<outline type=\"rss\" text=\"").append(xml(s.title)).append("\" title=\"").append(xml(s.title))
                    .append("\" xmlUrl=\"").append(xml(s.address)).append('"')
                s.home?.takeIf(::web)?.let { append(" htmlUrl=\"").append(xml(it)).append('"') }
                append(" focusKind=\"").append(s.kind.name).append("\"/>\n")
            }
            append("</body>\n</opml>\n")
        }
    }

    private fun xml(text: String): String = text.filter { it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

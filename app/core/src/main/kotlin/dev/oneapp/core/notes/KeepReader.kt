package dev.oneapp.core.notes

import dev.oneapp.core.model.NoteOrigin
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** What Keep knows of a note besides its words. It is kept in tags that start with "keep/", which are never shown as labels. */
object NoteTags {
    const val TRASHED = "keep/trashed"
    const val ARCHIVED = "keep/archived"
    const val PINNED = "keep/pinned"

    fun labels(tags: List<String>): List<String> = tags.filterNot { it.startsWith("keep/") }
}

/** Reads one note of a Google Keep export. Anything else, or anything broken, gives null. */
object KeepReader {
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "heic")
    private val COPY_SUFFIX = Regex("""( \(\d+\)|-\d+)$""")

    private class Link(val url: String, val title: String?, val description: String?)

    /** [name] is the file's name in the export. It is no title: untitled notes are named after their time. */
    fun read(json: String, @Suppress("UNUSED_PARAMETER") name: String): Incoming? {
        val obj = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return null
        return fromKeep(obj)
    }

    /** Finds the file of the zip a photo is named after: the same name, the same name with another picture extension, a copy "(1)" of it, and so on. */
    fun match(ref: String, files: List<String>): String? {
        val refBase = base(ref)
        val refStem = stem(refBase)
        val steps: List<List<String>> = listOf(
            files.filter { it == ref },
            files.filter { base(it).equals(refBase, ignoreCase = true) },
            files.filter { isImage(it) && stem(base(it)).equals(refStem, ignoreCase = true) },
            files.filter { isImage(it) && prefixOf(stem(base(it)), refStem) })
        val copies = files.filter { f ->
            val s = COPY_SUFFIX.replace(stem(base(f)), "")
            (isImage(f) && s.equals(refStem, ignoreCase = true)) || "$s.${ext(f)}".equals(refBase, ignoreCase = true)
        }
        for (hits in steps + listOf(copies)) if (hits.size == 1) return hits[0]
        return null
    }

    /** HTML to Markdown: paragraphs and lines break, bold, italic, headings, list items and links are kept. */
    private fun htmlToMarkdown(html: String): String {
        val out = StringBuilder()
        walk(Jsoup.parseBodyFragment(html).body(), out)
        return out.toString().replace(Regex("[ \t]+\n"), "\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun walk(node: Node, out: StringBuilder) {
        if (node is TextNode) { out.append(node.text()); return }
        if (node !is Element) return
        fun children() = node.childNodes().forEach { walk(it, out) }
        when (val tag = node.normalName()) {
            "br" -> out.append('\n')
            "b", "strong" -> { out.append("**"); children(); out.append("**") }
            "i", "em" -> { out.append("*"); children(); out.append("*") }
            "a" -> {
                val href = node.attr("href")
                if (href.isBlank()) children() else { out.append('['); children(); out.append("]($href)") }
            }
            "h1", "h2", "h3", "h4", "h5", "h6" -> { out.append("\n\n").append("#".repeat(tag[1] - '0')).append(' '); children(); out.append("\n\n") }
            "li" -> { out.append("\n- "); children(); out.append('\n') }
            "p", "div", "ul", "ol" -> { out.append('\n'); children(); out.append('\n') }
            else -> children()
        }
    }

    private fun fromKeep(o: JsonObject): Incoming? {
        val created = o.long("createdTimestampUsec")?.takeIf { it > 0 } ?: return null
        val edited = o.long("userEditedTimestampUsec")?.takeIf { it > 0 } ?: created
        val html = o.str("textContentHtml")
        val body = (if (!html.isNullOrBlank()) htmlToMarkdown(html) else o.str("textContent").orEmpty()).trim()
        val checklist = o.array("listContent").mapNotNull { el ->
            val item = el as? JsonObject ?: return@mapNotNull null
            val text = item.str("text")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            "- [${if (item.bool("isChecked")) "x" else " "}] $text"
        }.joinToString("\n")
        val main = listOf(body, checklist).filter { it.isNotEmpty() }.joinToString("\n\n")
        val links = o.array("annotations").mapNotNull { el ->
            val a = el as? JsonObject ?: return@mapNotNull null
            val url = a.str("url")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Link(url, a.str("title")?.takeIf { it.isNotBlank() }, a.str("description")?.takeIf { it.isNotBlank() })
        }
        val missing = links.distinctBy { it.url }.filter { !main.contains(it.url) }
        val text = listOf(main, linksBlock(missing)).filter { it.isNotEmpty() }.joinToString("\n\n")
        val labels = o.array("labels").mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val title = o.str("title")?.trim()?.takeIf { it.isNotEmpty() }
        return Incoming(
            key = "keep:$created", title = title, text = text,
            createdAt = created / 1000, updatedAt = edited / 1000,
            tags = (labels + flagTags(trashed = o.bool("isTrashed"), archived = o.bool("isArchived"), pinned = o.bool("isPinned"))).distinct(),
            summary = null,
            photos = o.array("attachments").mapNotNull { (it as? JsonObject)?.str("filePath")?.takeIf { p -> p.isNotBlank() } },
            projectId = null,
            origin = NoteOrigin.KEEP)
    }

    internal fun flagTags(trashed: Boolean, archived: Boolean, pinned: Boolean = false): List<String> =
        listOfNotNull(NoteTags.TRASHED.takeIf { trashed }, NoteTags.ARCHIVED.takeIf { archived }, NoteTags.PINNED.takeIf { pinned })

    private fun linksBlock(links: List<Link>): String {
        if (links.isEmpty()) return ""
        return "## Links\n" + links.joinToString("\n") { l ->
            "- [${l.title ?: l.url}](${l.url})" + (l.description?.let { " — $it" } ?: "")
        }
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonObject.array(k: String): List<JsonElement> = (this[k] as? JsonArray) ?: emptyList()

    private fun base(p: String): String = p.substringAfterLast('/').substringAfterLast('\\')
    private fun stem(b: String): String = b.substringBeforeLast('.', b)
    private fun ext(p: String): String = base(p).substringAfterLast('.', "")
    private fun isImage(p: String): Boolean = ext(p).lowercase() in IMAGE_EXT
    private fun prefixOf(a: String, b: String): Boolean {
        val x = a.lowercase(); val y = b.lowercase()
        return minOf(x.length, y.length) >= 8 && (x.startsWith(y) || y.startsWith(x))
    }
}

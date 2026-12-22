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
import java.time.LocalDateTime
import java.time.ZoneId

/** Reads one note of a Google Keep export, or one note record of a FocusAnchor backup. Anything else, or anything broken, gives null. */
object KeepReader {
    private val IST = ZoneId.of("Asia/Kolkata")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "heic")
    private val EMBED = Regex("""!\[\[_attachments/keep/([^\]]+)]]""")
    private val COPY_SUFFIX = Regex("""( \(\d+\)|-\d+)$""")

    private class Link(val url: String, val title: String?, val description: String?)
    private class Front(val scalars: Map<String, String>, val lists: Map<String, List<String>>)

    /** [name] is the file's name in the export; it stands in for the title of a Keep note that has none. */
    fun read(json: String, name: String): Incoming? {
        val obj = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return null
        return when {
            "createdTimestampUsec" in obj -> fromKeep(obj, name)
            "uid" in obj && "text" in obj && "origin" in obj -> fromFocusAnchor(obj)
            else -> null
        }
    }

    /** Finds the file of the zip a photo is named after: the same name, the same name with another picture extension, a copy "(1)" of it, and so on. */
    fun match(ref: String, files: List<String>): String? {
        val refBase = base(ref)
        val refStem = stem(refBase)
        val steps: List<List<String>> = listOf(
            files.filter { it == ref },
            files.filter { base(it).equals(refBase, ignoreCase = true) },
            files.filter { isImage(it) && stem(base(it)).equals(refStem, ignoreCase = true) },
            files.filter { prefixOf(stem(base(it)), refStem) })
        val copies = files.filter { f ->
            val s = COPY_SUFFIX.replace(stem(base(f)), "")
            (isImage(f) && s.equals(refStem, ignoreCase = true)) || "$s.${ext(f)}".equals(refBase, ignoreCase = true)
        }
        for (hits in steps + listOf(copies)) if (hits.size == 1) return hits[0]
        return null
    }

    /**
     * Matches each photo the note names. A photo that is not in the zip is written into the text as
     * "[missing photo: name]" and leaves the photos; the others are named by their file in the zip.
     */
    fun place(note: Incoming, files: List<String>): Incoming {
        val found = mutableListOf<String>()
        val gaps = mutableListOf<String>()
        for (ref in note.photos) {
            val file = match(ref, files)
            if (file == null) gaps += "[missing photo: $ref]" else found += file
        }
        val text = (listOf(note.text) + gaps).filter { it.isNotBlank() }.joinToString("\n")
        return note.copy(text = text, photos = found.distinct())
    }

    /** HTML to Markdown: paragraphs and lines break, bold, italic, headings, list items and links are kept. */
    fun htmlToMarkdown(html: String): String {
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

    private fun fromKeep(o: JsonObject, name: String): Incoming? {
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
        val missing = links.filter { !main.contains(it.url) }
        val text = listOf(main, linksBlock(missing)).filter { it.isNotEmpty() }.joinToString("\n\n")
        val labels = o.array("labels").mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }
        val title = o.str("title")?.trim()?.takeIf { it.isNotEmpty() } ?: name.substringAfterLast('/').removeSuffix(".json").takeIf { it.isNotBlank() }
        return Incoming(
            key = "keep:$created", title = title, text = text,
            createdAt = created / 1000, updatedAt = edited / 1000,
            tags = (labels + flagTags(trashed = o.bool("isTrashed"), archived = o.bool("isArchived"))).distinct(),
            summary = null,
            photos = o.array("attachments").mapNotNull { (it as? JsonObject)?.str("filePath")?.takeIf { p -> p.isNotBlank() } },
            projectId = null,
            origin = NoteOrigin.KEEP)
    }

    /** A FocusAnchor note record: its text is the whole Markdown file, frontmatter first. The frontmatter is read from the text, not from the copy in "fm". */
    private fun fromFocusAnchor(o: JsonObject): Incoming? {
        if (o.bool("sample") || o.bool("deleted")) return null
        val uid = o.str("uid")?.takeIf { it.isNotBlank() } ?: return null
        val (front, body) = split(o.str("text") ?: return null) ?: return null
        val created = front.scalars["created"]?.let(::istMillis) ?: front.scalars["updated"]?.let(::istMillis) ?: return null
        val updated = front.scalars["updated"]?.let(::istMillis) ?: created
        val usec = uid.removePrefix("keep-").takeIf { uid.startsWith("keep-") && it.isNotEmpty() && it.all(Char::isDigit) }
        val tags = (front.lists["tags"].orEmpty().filter { it != "source/google-keep" } + front.lists["keep_labels"].orEmpty() +
            flagTags(trashed = front.scalars["keep_trashed"] == "true", archived = front.scalars["keep_archived"] == "true")).distinct()
        return Incoming(
            key = if (usec != null) "keep:$usec" else "fa:$uid",
            title = front.scalars["title"]?.takeIf { it.isNotBlank() },
            text = body,
            createdAt = created, updatedAt = updated,
            tags = tags,
            summary = front.scalars["summary"]?.takeIf { it.isNotBlank() },
            photos = EMBED.findAll(body).map { it.groupValues[1] }.toList(),
            projectId = front.scalars["project_id"]?.takeIf { it.isNotBlank() },
            origin = if (o.str("origin") == "keep") NoteOrigin.KEEP else NoteOrigin.FOCUSANCHOR)
    }

    private fun split(text: String): Pair<Front, String>? {
        val lines = text.split("\n")
        if (lines.firstOrNull() != "---") return null
        val close = (1 until lines.size).firstOrNull { lines[it] == "---" } ?: return null
        val body = lines.subList(close + 1, lines.size).joinToString("\n").trimEnd('\n')
        return parseFront(lines.subList(1, close)) to body
    }

    /** The small YAML that FocusAnchor writes: "key: value" lines and "  - item" lists under a key. */
    private fun parseFront(lines: List<String>): Front {
        val scalars = mutableMapOf<String, String>()
        val lists = mutableMapOf<String, MutableList<String>>()
        var current: String? = null
        for (line in lines) {
            val key = current
            if (line.startsWith("  - ") || line.startsWith("- ")) {
                if (key != null) lists.getOrPut(key) { mutableListOf() }.add(unquote(line.substringAfter("- ").trim()))
            } else if (line.isNotBlank() && !line.startsWith(" ") && line.contains(':')) {
                val k = line.substringBefore(':').trim()
                val value = line.substringAfter(':').trim()
                current = k
                if (value.isNotEmpty()) scalars[k] = unquote(value)
            }
        }
        return Front(scalars, lists)
    }

    private fun unquote(v: String): String = when {
        v.length >= 2 && v.startsWith("\"") && v.endsWith("\"") -> v.substring(1, v.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        v.length >= 2 && v.startsWith("'") && v.endsWith("'") -> v.substring(1, v.length - 1)
        else -> v
    }

    /** "2023-11-15T03:43:19" in India time, as milliseconds; null when it is not a date. */
    private fun istMillis(s: String): Long? =
        runCatching { LocalDateTime.parse(unquote(s)).atZone(IST).toInstant().toEpochMilli() }.getOrNull()

    private fun flagTags(trashed: Boolean, archived: Boolean): List<String> =
        listOfNotNull("keep/trashed".takeIf { trashed }, "keep/archived".takeIf { archived })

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

package dev.oneapp.core.notes

import dev.oneapp.core.model.NoteOrigin
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Reads a FocusAnchor backup (backup_version 2): its vault notes, then the old notes and breadcrumbs that no vault note was copied from. */
object AnchorReader {
    private val IST = ZoneId.of("Asia/Kolkata")
    private val EMBED_LINE = Regex("""!\[\[(?:[^\]]*/)?([^\]/]+)]]""")

    private class Parsed(val note: Incoming, val legacyId: String?)
    private class Front(val scalars: Map<String, String>, val lists: Map<String, List<String>>)

    /** The notes of a backup. A file that is not a version 2 backup, or is broken, gives an empty list. */
    fun notes(json: String): List<Incoming> {
        val root = runCatching { Json.parseToJsonElement(json).jsonObject }.getOrNull() ?: return emptyList()
        if ((root["backup_version"] as? JsonPrimitive)?.intOrNull != 2) return emptyList()
        val vault = root.array("vault_notes").mapNotNull { (it as? JsonObject)?.let(::vaultNote) }
        val copied = vault.mapNotNull { it.legacyId }.toSet()
        val old = root.array("notes").mapNotNull { (it as? JsonObject)?.let(::oldNote) }.filter { it.first !in copied }.map { it.second }
        return vault.map { it.note } + old
    }

    private fun vaultNote(o: JsonObject): Parsed? {
        if (o.bool("sample") || o.bool("deleted")) return null
        val uid = o.str("uid")?.takeIf { it.isNotBlank() } ?: return null
        val (front, raw) = split(o.str("text") ?: return null)
        if (front.scalars["sample"] == "true") return null
        val usec = usec(uid)
        // A note without a date still comes in: losing it would be worse than a wrong date.
        val created = front.scalars["created"]?.let(::istMillis) ?: usec?.toLongOrNull()?.div(1000)
            ?: front.scalars["updated"]?.let(::istMillis) ?: o.str("updated_at")?.let(::utcMillis) ?: 0L
        val updated = front.scalars["updated"]?.let(::istMillis) ?: created
        val (text, photos) = body(raw)
        val tags = (front.lists["tags"].orEmpty().filter { it != "source/google-keep" } + front.lists["keep_labels"].orEmpty() +
            KeepReader.flagTags(trashed = front.scalars["keep_trashed"] == "true", archived = front.scalars["keep_archived"] == "true")).distinct()
        val note = Incoming(
            key = key(uid),
            title = front.scalars["title"]?.takeIf { it.isNotBlank() },
            text = text,
            createdAt = created, updatedAt = updated,
            tags = tags,
            summary = front.scalars["summary"]?.takeIf { it.isNotBlank() },
            photos = photos,
            projectId = front.scalars["project_id"]?.takeIf { it.isNotBlank() },
            origin = if (o.str("origin") == "keep") NoteOrigin.KEEP else NoteOrigin.FOCUSANCHOR)
        return Parsed(note, front.scalars["legacy_note_id"])
    }

    /** The key of a vault note: a Keep note's uid carries the time Keep made it, which the zip has too. */
    internal fun key(uid: String): String = usec(uid)?.let { "keep:$it" } ?: "fa:$uid"

    private fun usec(uid: String): String? = uid.removePrefix("keep-").takeIf { uid.startsWith("keep-") && it.isNotEmpty() && it.all(Char::isDigit) }

    /** An old note or a breadcrumb of a project. Its id is the key, since it has no uid. */
    private fun oldNote(o: JsonObject): Pair<String, Incoming>? {
        if (o.bool("sample")) return null
        val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return null
        val created = o.str("created_at")?.let(::utcMillis) ?: o.str("updated_at")?.let(::utcMillis) ?: 0L
        val note = Incoming(
            key = "fa:$id", title = o.str("title")?.takeIf { it.isNotBlank() }, text = o.str("body_md").orEmpty(),
            createdAt = created, updatedAt = o.str("updated_at")?.let(::utcMillis) ?: created,
            tags = emptyList(), summary = null, photos = emptyList(),
            projectId = o.str("project_id")?.takeIf { it.isNotBlank() }, origin = NoteOrigin.FOCUSANCHOR)
        return id to note
    }

    /** The Markdown without its photo lines, which are named instead; "\#" is "#". */
    private fun body(raw: String): Pair<String, List<String>> {
        val photos = mutableListOf<String>()
        val kept = raw.split("\n").filter { line ->
            val m = EMBED_LINE.matchEntire(line.trim())
            if (m != null) photos += m.groupValues[1]
            m == null
        }
        val text = kept.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim('\n').replace("\\#", "#")
        return text to photos
    }

    /** The frontmatter and the body; a text without frontmatter is all body. */
    private fun split(text: String): Pair<Front, String> {
        val lines = text.split("\n")
        val close = if (lines.first() == "---") (1 until lines.size).firstOrNull { lines[it] == "---" } else null
        if (close == null) return Front(emptyMap(), emptyMap()) to text
        return parseFront(lines.subList(1, close)) to lines.subList(close + 1, lines.size).joinToString("\n")
    }

    /** The small YAML that FocusAnchor writes: "key: value" lines and "  - item" lists under a key. */
    private fun parseFront(lines: List<String>): Front {
        val scalars = mutableMapOf<String, String>()
        val lists = mutableMapOf<String, MutableList<String>>()
        var current: String? = null
        for (line in lines) {
            if (line.startsWith("  - ") || line.startsWith("- ")) {
                current?.let { lists.getOrPut(it) { mutableListOf() }.add(unquote(line.substringAfter("- ").trim())) }
            } else if (line.isNotBlank() && !line.startsWith(" ") && line.contains(':')) {
                val key = line.substringBefore(':').trim()
                val value = line.substringAfter(':').trim()
                current = key
                if (value.isNotEmpty()) scalars[key] = unquote(value)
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
    private fun istMillis(s: String): Long? = runCatching { LocalDateTime.parse(unquote(s)).atZone(IST).toInstant().toEpochMilli() }.getOrNull()

    /** "2023-11-16T04:30:00.000Z" as milliseconds; null when it is not a date. */
    private fun utcMillis(s: String): Long? = runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull == true
    private fun JsonObject.array(k: String): List<JsonElement> = (this[k] as? JsonArray) ?: emptyList()
}

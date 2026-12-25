package dev.oneapp.data.work

import java.io.BufferedInputStream
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.ExperimentalSerializationApi
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.notes.AnchorReader
import dev.oneapp.core.notes.AnchorRest
import dev.oneapp.core.notes.Incoming
import dev.oneapp.core.notes.KeepReader
import dev.oneapp.core.notes.Rest
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.abs

internal const val NO_PHOTO = "Its photo isn't in the zip."
internal const val EMPTY = "It's empty."
internal const val NOT_PHOTO = "Only photos are kept, not other files."
internal const val DAMAGED = "The file is damaged."

private val IMAGES = setOf("jpg", "jpeg", "png", "gif", "webp", "heic")

internal fun base(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')
internal fun isImage(path: String): Boolean = base(path).substringAfterLast('.', "").lowercase() in IMAGES
private fun stem(name: String): String = base(name).substringBeforeLast('.').lowercase()

/** A photo's bytes, wherever they are. read() gives null when they are damaged. */
internal class Pic(val name: String, val read: () -> ByteArray?)

/** What the files say about one note, put together: [pics] were found, [missing] weren't, [others] are files that are no photos. */
internal class Planned(var note: Incoming, val from: String) {
    val pics = LinkedHashSet<Pic>()
    val missing = LinkedHashMap<String, String>()   // stem to name
    var others = false

    fun missingNames(): List<String> = missing.filterKeys { s -> pics.none { stem(it.name) == s } }.values.toList()
}

/** The Takeout zips, all parts together. */
internal class Zips(files: List<File>) : Closeable {
    val damaged = mutableListOf<String>()
    val wrong = mutableListOf<String>()
    private val open = files.mapNotNull { file ->
        try {
            ZipFile(file)
        } catch (e: IOException) {
            damaged += file.name
            null
        }
    }
    private val all: List<Pair<ZipFile, ZipEntry>> = open.flatMap { zip -> zip.entries().asSequence().filter { !it.isDirectory }.map { zip to it }.toList() }
    private val inKeep = all.filter { isKeep(it.second.name) }
    /** Without a folder named Keep, any .json that reads as a note counts. */
    private val strict = inKeep.any { it.second.name.endsWith(".json", ignoreCase = true) }

    /** Every file that could be a photo or another attachment, by its path; the same path in two parts is one file. */
    val files: Map<String, Pic> = (if (strict) inKeep else all)
        .filterNot { it.second.name.substringAfterLast('.').lowercase() in setOf("json", "html", "txt") }
        .distinctBy { it.second.name }
        .associate { (zip, entry) -> entry.name to Pic(base(entry.name)) { bytes(zip, entry) } }

    /** The notes, with the name of each one's file; [unread] get the names of those that can't be read. */
    fun notes(unread: (String) -> Unit): List<Pair<String, Incoming>> {
        val withNotes = mutableSetOf<ZipFile>()
        val notes = (if (strict) inKeep else all).filter { it.second.name.endsWith(".json", ignoreCase = true) }
            .sortedBy { it.second.name }
            .mapNotNull { (zip, entry) ->
                val note = bytes(zip, entry)?.let { KeepReader.read(it.decodeToString().removePrefix("\uFEFF"), entry.name) }
                if (note != null) withNotes += zip else if (strict) unread(base(entry.name))
                note?.let { base(entry.name) to it }
            }
        // A part of a split export may hold only photos; a zip is wrong when it has neither, or when no part has a note.
        val useful = if (notes.isEmpty() && !strict) emptyList() else open.filter { zip -> zip in withNotes || inKeep.any { it.first === zip } }
        wrong += open.filter { it !in useful }.map { File(it.name).name }
        return notes
    }

    private fun isKeep(path: String) = path.split('/').dropLast(1).any { it.equals("Keep", ignoreCase = true) }

    private fun bytes(zip: ZipFile, entry: ZipEntry): ByteArray? = try {
        zip.getInputStream(entry).use { it.readBytes() }
    } catch (e: IOException) {
        null
    }

    override fun close() = open.forEach { it.close() }
}

/** What a link_previews entry of the backup knows of a page: a dead link keeps it. */
internal class Preview(val title: String?, val text: String?, val site: String?, val author: String?)

/** The largest FocusAnchor backup that is opened: what is read of it is held whole, and the phone gives an app only so much. */
fun anchorLimit(): kotlin.Long = Runtime.getRuntime().maxMemory() / 4

/** A FocusAnchor backup, read. */
internal class Anchor(val notes: List<Incoming>, val rest: Rest, val previews: Map<String, Preview>, val unread: List<String>) {
    /** The backup's own files, by their names (photos the app's notes hold). */
    val files: List<Pic> = rest.attachments.map { a -> Pic(base(a.name)) { a.bytes } }

    companion object {
        /** null when the file is no version 2 backup. */
        fun read(file: File, now: Long): Anchor? {
            val root = runCatching { file.inputStream().buffered().use(::parse) }.getOrNull() as? JsonObject ?: return null
            if ((root["backup_version"] as? JsonPrimitive)?.intOrNull != 2) return null
            return Anchor(AnchorReader.notes(root), AnchorRest.rest(root, now), previews(root), unread(root))
        }

        /** Read as a stream: the text of the whole file is never held beside what is made of it. */
        @OptIn(ExperimentalSerializationApi::class)
        private fun parse(input: BufferedInputStream): JsonElement {
            input.mark(3)
            val mark = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
            if (!input.readNBytes(3).contentEquals(mark)) input.reset()
            return Json.decodeFromStream(JsonElement.serializer(), input)
        }

        /** Vault notes the reader can't take, so that none goes missing without a word. */
        private fun unread(root: JsonObject): List<String> = root.objects("vault_notes")
            .filter { !it.flag("deleted") && !it.flag("sample") && (it.string("uid") == null || (it["text"] as? JsonPrimitive)?.isString != true) }
            .map { it.string("path")?.let(::base) ?: it.string("uid") ?: "A note" } +
            // An old note is told apart by its id; one without can't be brought in.
            root.objects("notes").filter { !it.flag("sample") && it.string("id") == null }.map { it.string("title") ?: "A note" }

        private fun previews(root: JsonObject): Map<String, Preview> = buildMap {
            for (o in root.objects("link_previews")) {
                val words = listOfNotNull(o.string("description"), o.string("excerpt")).distinct().joinToString("\n\n")
                val preview = Preview(o.string("title"), words.ifEmpty { null }, o.string("site"), o.string("author"))
                listOfNotNull(o.string("url"), o.string("final_url")).forEach { put(Urls.canonical(it), preview) }
            }
        }

        private fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true
    }
}

/** The notes of all the files, one per key: the FocusAnchor backup's first, then what the Keep export adds. */
internal class Plan(private val anchor: Anchor?, private val zips: Zips) {
    val notes = LinkedHashMap<String, Planned>()
    private val used = mutableSetOf<Pic>()
    private val claimed = mutableSetOf<String>()
    private val fromZip = mutableMapOf<String, Incoming>()
    private val fromBackup = mutableMapOf<String, Incoming>()
    private var hasKeep = false

    fun addAnchor(incoming: List<Incoming>) {
        for (note in incoming) {
            val key = ownKey(note, fromBackup)
            val planned = notes.getOrPut(key) { Planned(note.copy(key = key), "FocusAnchor") }
            for (name in note.photos) {
                val pic = anchor?.files?.firstOrNull { it.name.equals(base(name), ignoreCase = true) } ?: inZips(name)
                if (pic != null) take(planned, pic) else planned.missing.putIfAbsent(stem(name), base(name))
            }
        }
    }

    /**
     * [known] says whether a note of this key is in the app already; [stored] are the app's notes that came from Keep
     * through FocusAnchor without Keep's own time in their key.
     */
    suspend fun addKeep(incoming: List<Incoming>, known: suspend (String) -> Boolean, stored: List<Incoming>) {
        val others = (notes.values.map { it.note } + stored).filter { it.key.startsWith("fa:") && it.origin == NoteOrigin.KEEP }.distinctBy { it.key }
        val paths = zips.files.keys.toList()
        hasKeep = incoming.isNotEmpty()
        for (note in incoming) {
            val own = ownKey(note, fromZip)
            val key = if (own in notes || known(own)) own else match(note, others) ?: own
            val planned = notes[key]?.also { merge(it, note) } ?: Planned(note.copy(key = key), "Keep").also { notes[key] = it }
            for (ref in note.photos) {
                val path = KeepReader.match(ref, paths)
                val pic = path?.let { zips.files.getValue(it) }
                when {
                    pic != null && isImage(pic.name) -> take(planned, pic)
                    !isImage(ref) -> { planned.others = true; pic?.let { used += it } }
                    else -> planned.missing.putIfAbsent(stem(ref), base(ref))
                }
            }
        }
    }

    private fun inZips(name: String): Pic? = KeepReader.match(name, zips.files.keys.toList())?.let(zips.files::get)?.takeIf { isImage(it.name) }

    /** Photos that no note names. */
    fun leftOver(): List<Pic> = (anchor?.files.orEmpty() + if (hasKeep) zips.files.values.toList() else emptyList()).filterNot { it in used }

    private fun take(planned: Planned, pic: Pic) {
        planned.pics += pic
        used += pic
    }

    /** Two different notes of one file with the same key, such as two made in the same microsecond, stay two notes. */
    private fun ownKey(note: Incoming, seen: MutableMap<String, Incoming>): String {
        var key = note.key
        var n = 2
        while (seen[key]?.let { it.title != note.title || it.text != note.text } == true) key = "${note.key}#${n++}"
        seen[key] = note
        return key
    }

    private fun merge(planned: Planned, keep: Incoming) {
        val old = planned.note
        planned.note = old.copy(
            title = old.title ?: keep.title,
            text = old.text.ifBlank { keep.text },
            createdAt = if (old.createdAt == 0L) keep.createdAt else old.createdAt,
            updatedAt = if (old.updatedAt == 0L) keep.updatedAt else old.updatedAt,
            tags = (old.tags + keep.tags).distinct())
    }

    /** The research file's 4c: the same time, and then the title, the text or the labels, when only one note fits. */
    private fun match(keep: Incoming, others: List<Incoming>): String? {
        val near = others.filter { it.key !in claimed && abs(it.createdAt - keep.createdAt) <= NEAR_MS }
        val rules: List<(Incoming) -> Boolean> = listOf(
            { o -> !keep.title.isNullOrBlank() && line(o.title) == line(keep.title) },
            { o -> sameBody(o.text, keep.text) },
            { o -> keep.tags.isNotEmpty() && o.tags.map(String::lowercase).toSet() == keep.tags.map(String::lowercase).toSet() })
        val hit = rules.firstNotNullOfOrNull { rule -> near.filter(rule).singleOrNull() } ?: return null
        claimed += hit.key
        return hit.key
    }

    private fun line(title: String?) = title.orEmpty().trim().replace(SPACES, " ").lowercase()

    private fun sameBody(a: String, b: String): Boolean {
        val x = body(a)
        val y = body(b)
        return x.isNotEmpty() && (x == y || x.length >= START && y.length >= START && x.take(START) == y.take(START))
    }

    private fun body(text: String) = text.replace(WAS_LINE, "").replace(MARKS, "").replace(SPACES, "").lowercase()

    private companion object {
        const val NEAR_MS = 2000L
        const val START = 200
        val SPACES = Regex("\\s+")
        val MARKS = Regex("- \\[[ xX]]|[#*]")
        val WAS_LINE = Regex("\n\nWas: [^\n]*$")
    }
}

package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.security.MessageDigest

private const val STILL_MS = 10_000L
private const val MAX_BYTES = 19_000_000L
private const val SENT = "Sent"
private val PICTURES = setOf("jpg", "jpeg", "png", "gif", "webp", "heic")

/**
 * A file of the folder that is ready: its sha, its text, its photo as "<sha>.<ext>" and bytes (null for text), and the file.
 * The sha is of what the note will hold (the text with its first line, or the picture), so that two files which differ only
 * in their names, such as two empty ones, don't become one note.
 */
class New(val sha: String, val text: String, val photo: Pair<String, ByteArray>?, val file: File)

/**
 * The folder "Put new notes here": what is ready to become a note, what is listed as "I can't use these",
 * and the move of a file to "Sent" once the phone has its note.
 */
class Inbox(private val dir: File, private val clock: AppClock) {
    private val seen = HashMap<String, Seen>()
    private val offered = HashMap<String, MutableList<File>>()

    /**
     * The notes that are ready now, each once. A file is taken once its size and time stood still for 10 s by the app clock,
     * so the first look at a file never takes it.
     */
    fun ready(): List<New> {
        val notes = scan().mapNotNull { it.note }
        offered.clear()
        notes.forEach { offered.getOrPut(it.sha) { mutableListOf() } += it.file }
        return notes.distinctBy { it.sha }
    }

    /** The names of the files that can't be used. */
    fun unusable(): List<String> = scan().filter { it.unusable }.map { it.file.name }

    /**
     * The phone has the note of this sha: its files move to "Sent", under a name that is not taken. A file that was changed
     * since it was offered stays, as what it holds now was never sent. A file that can't be moved now stays too and is
     * offered again at a later look.
     */
    fun sent(sha: String) {
        val files = offered.remove(sha) ?: return
        val folder = File(dir, SENT)
        for (file in files) {
            try {
                if (shaNow(file) != sha) continue
                folder.mkdirs()
                Files.move(file.toPath(), freeName(folder, file.name).toPath())
            } catch (e: IOException) {
                // Open in another program, or "Sent" can't be written: nothing is lost, the file is still where it was.
            }
        }
    }

    private fun shaNow(file: File): String? {
        val kind = kindOf(file.name)
        if (kind == null || !file.isFile || file.length() > MAX_BYTES) return null
        return noteOf(file, kind, file.readBytes())?.sha
    }

    private fun scan(): List<Look> {
        val files = dir.listFiles { f -> f.isFile && !hidden(f) }.orEmpty().sortedBy { it.name }
        seen.keys.retainAll(files.map { it.path }.toSet())
        return files.map(::look)
    }

    private fun look(file: File): Look {
        val kind = kindOf(file.name)
        if (kind == null || file.length() > MAX_BYTES) return Look(file, unusable = true, note = null)
        if (!stillFor(file)) return Look(file, unusable = false, note = null)
        val bytes = try {
            file.readBytes()
        } catch (e: IOException) {
            return Look(file, unusable = false, note = null)
        }
        val note = noteOf(file, kind, bytes)
        return Look(file, unusable = note == null, note = note)
    }

    private fun stillFor(file: File): Boolean {
        val now = clock.now()
        val size = file.length()
        val modified = file.lastModified()
        val before = seen[file.path]
        if (before == null || before.size != size || before.modified != modified) {
            seen[file.path] = Seen(size, modified, now)
            return false
        }
        return now - before.since >= STILL_MS
    }

    private fun noteOf(file: File, kind: Kind, bytes: ByteArray): New? = when (kind) {
        // An empty picture is a download or a copy that failed, not a photo.
        is Kind.Picture -> if (bytes.isEmpty()) null else sha256(bytes).let { New(it, "", "$it.${kind.ext}" to bytes, file) }
        Kind.Text -> decode(bytes)?.let { body ->
            val text = textOf(stem(file.name), body)
            New(sha256(text.toByteArray(Charsets.UTF_8)), text, null, file)
        }
    }

    private fun kindOf(name: String): Kind? {
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return null
        val ext = name.substring(dot + 1).lowercase()
        return when {
            ext == "txt" || ext == "md" -> Kind.Text
            ext in PICTURES -> Kind.Picture(ext)
            else -> null
        }
    }

    /** The name as first line, unless the text already starts with it. */
    private fun textOf(stem: String, body: String): String = when {
        body.isEmpty() -> stem
        body.startsWith(stem) -> body
        else -> "$stem\n\n$body"
    }

    /** UTF-8 (a BOM is dropped) or UTF-16 with a BOM. Anything else is null: the file can't be used. */
    private fun decode(bytes: ByteArray): String? = when {
        bytes.beginsWith(0xFF, 0xFE) -> strict(Charsets.UTF_16LE, bytes, 2)
        bytes.beginsWith(0xFE, 0xFF) -> strict(Charsets.UTF_16BE, bytes, 2)
        bytes.any { it == 0.toByte() } -> null
        bytes.beginsWith(0xEF, 0xBB, 0xBF) -> strict(Charsets.UTF_8, bytes, 3)
        else -> strict(Charsets.UTF_8, bytes, 0)
    }

    private fun strict(charset: Charset, bytes: ByteArray, from: Int): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, from, bytes.size - from))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    private fun freeName(folder: File, name: String): File {
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var target = File(folder, name)
        var n = 2
        while (target.exists()) {
            target = File(folder, "$stem ($n)$ext")
            n++
        }
        return target
    }

    private fun hidden(file: File): Boolean = file.name.startsWith(".") || file.name.startsWith("~\$") || file.isHidden

    private fun stem(name: String): String = name.substring(0, name.lastIndexOf('.'))

    private fun ByteArray.beginsWith(vararg head: Int): Boolean = size >= head.size && head.indices.all { this[it] == head[it].toByte() }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private sealed interface Kind {
        data object Text : Kind
        class Picture(val ext: String) : Kind
    }

    private class Seen(val size: Long, val modified: Long, val since: Long)

    private class Look(val file: File, val unusable: Boolean, val note: New?)
}

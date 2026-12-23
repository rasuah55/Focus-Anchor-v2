package dev.oneapp.core.sync

import dev.oneapp.core.model.RowJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import java.util.zip.ZipInputStream

/** The header of one part of a batch: which phone sent it, which send it is, and what is in it. */
@Serializable
data class BatchHead(val phone: Long, val seq: Long, val part: Int = 1, val parts: Int = 1, val from: Long, val upTo: Long, val at: Long, val notes: Int, val schema: Int)

/** The desktop's answer: it has everything of the phone's batch up to upTo. */
@Serializable
data class Ack(val phone: Long, val seq: Long, val upTo: Long, val at: Long)

/** A note the desktop took from its folder. photo = the file name under photos/. */
@Serializable
data class DeskNote(val sha: String, val text: String, val photo: String? = null)

/** What the desktop sends back in one d- file. */
@Serializable
data class DeskMail(val hello: Boolean = false, val ack: Ack? = null, val note: DeskNote? = null)

/** key.json: the salt and cost of the passphrase, and check, the Envelope of "oneapp". */
@Serializable
data class KeyFile(val v: Int, val salt: String, val iterations: Int, val check: String)

private const val KEY_ITERATIONS = 600_000
private const val KEY_CHECK = "oneapp"
private val UTF8 = Charsets.UTF_8

/** A new passphrase: a random salt, and the check that lets keyOf tell a right passphrase from a wrong one. */
fun makeKey(pass: String): KeyFile {
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
    val key = Envelope.deriveKey(nfc(pass), salt, KEY_ITERATIONS)
    val check = Envelope.seal(key, KEY_CHECK.toByteArray(UTF8))
    return KeyFile(v = 1, salt = Base64.getEncoder().encodeToString(salt), iterations = KEY_ITERATIONS, check = Base64.getEncoder().encodeToString(check))
}

/** The key of a passphrase, or null when the passphrase is wrong or the file is damaged. */
fun keyOf(file: KeyFile, pass: String): ByteArray? = try {
    if (file.v != 1) {
        null
    } else {
        val decoder = Base64.getDecoder()
        val key = Envelope.deriveKey(nfc(pass), decoder.decode(file.salt), file.iterations)
        if (Envelope.open(key, decoder.decode(file.check)).contentEquals(KEY_CHECK.toByteArray(UTF8))) key else null
    }
} catch (e: GeneralSecurityException) {
    null
} catch (e: IOException) {
    null
} catch (e: IllegalArgumentException) {
    null
}

private fun nfc(pass: String): String = Normalizer.normalize(pass, Normalizer.Form.NFC)

/**
 * Plain zips of one batch, in order. A table may be split between parts, a line or a photo is never cut,
 * and a zip is at most max bytes unless one line or photo alone is bigger.
 */
fun parts(head: BatchHead, rows: Map<String, List<String>>, photos: List<Pair<String, ByteArray>>, max: Int = 20_000_000): List<ByteArray> {
    val pieces: List<Piece> = rows.flatMap { (table, lines) -> lines.map { Line(table, it) } } + photos.map { Photo(it.first, it.second) }
    val groups = fit(pieces, head, max).ifEmpty { listOf(emptyList()) }
    return groups.mapIndexed { i, group -> zipOf(head.copy(part = i + 1, parts = groups.size), group) }
}

/** The zip of a desktop mail: desk.json and the photos it names. */
fun deskZip(mail: DeskMail, photos: List<Pair<String, ByteArray>>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOut(out).use { zip ->
        zip.file("desk.json") { it.write(RowJson.encodeToString(DeskMail.serializer(), mail).toByteArray(UTF8)) }
        photos.forEach { (name, bytes) -> zip.file("photos/$name") { it.write(bytes) } }
    }
    return out.toByteArray()
}

/** The header of a part. IOException when batch.json is missing or unreadable. */
fun batchHead(copy: CopyIn): BatchHead = decode(copy, "batch.json", BatchHead.serializer())

/** The desktop's mail. IOException when desk.json is missing or unreadable. */
fun deskMail(copy: CopyIn): DeskMail = decode(copy, "desk.json", DeskMail.serializer())

private fun <T> decode(copy: CopyIn, path: String, serializer: KSerializer<T>): T {
    val text = copy.open(path)?.use { it.readBytes().toString(UTF8) } ?: throw IOException("$path is missing")
    return try {
        RowJson.decodeFromString(serializer, text)
    } catch (e: SerializationException) {
        throw IOException("$path is damaged", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("$path is damaged", e)
    }
}

/** A zip held in memory. A zip that is cut off or broken throws IOException; a path outside the zip is ignored. */
class MailIn(zip: ByteArray) : CopyIn {
    private val files: Map<String, ByteArray> = read(zip)

    override fun paths(): List<String> = files.keys.toList()

    override fun open(path: String): InputStream? = files[path]?.let(::ByteArrayInputStream)

    private companion object {
        fun read(zip: ByteArray): Map<String, ByteArray> {
            val listed = directoryCount(zip)
            val files = LinkedHashMap<String, ByteArray>()
            var read = 0
            ZipInputStream(ByteArrayInputStream(zip)).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    read++
                    val bytes = input.readBytes()
                    if (!entry.isDirectory && CopyPath.safe(entry.name)) files.putIfAbsent(entry.name, bytes)
                }
            }
            if (read != listed) throw IOException("The zip holds $read files, its directory lists $listed")
            return files
        }

        /** The count in the end-of-directory record of the zip. A zip cut off anywhere has no such record in place. */
        fun directoryCount(zip: ByteArray): Int {
            for (i in zip.size - 22 downTo maxOf(0, zip.size - 22 - 65_535)) {
                if (u32(zip, i) == END_SIGNATURE) {
                    val comment = u16(zip, i + 20)
                    if (i + 22 + comment == zip.size) return u16(zip, i + 10)
                }
            }
            throw IOException("The zip is cut off or broken")
        }

        const val END_SIGNATURE = 0x06054b50
        fun u16(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8)
        fun u32(b: ByteArray, at: Int): Int = u16(b, at) or (u16(b, at + 2) shl 16)
    }
}

private sealed interface Piece {
    /** About the zip bytes of this piece; the real zip is checked after. */
    val estimate: Long
}

private class Line(val table: String, val text: String) : Piece {
    override val estimate: Long = (text.toByteArray(UTF8).size + 1).let { it + it / 1000 + 256L }
}

private class Photo(val name: String, val bytes: ByteArray) : Piece {
    override val estimate: Long = bytes.size.toLong().let { it + it / 1000 + 256L + name.length }
}

/** Groups pieces in order, each group under max by estimate, and each real zip under max unless it is one piece alone. */
private fun fit(pieces: List<Piece>, head: BatchHead, max: Int): List<List<Piece>> {
    val groups = mutableListOf<List<Piece>>()
    var current = mutableListOf<Piece>()
    var cost = 0L
    for (piece in pieces) {
        if (current.isNotEmpty() && cost + piece.estimate > max) {
            groups += current
            current = mutableListOf()
            cost = 0L
        }
        current += piece
        cost += piece.estimate
    }
    if (current.isNotEmpty()) groups += current
    // the count digits in batch.json are unknown until all parts exist; the largest ones are the safe bound
    val bound = head.copy(part = Int.MAX_VALUE, parts = Int.MAX_VALUE)
    return groups.flatMap { checked(it, bound, max) }
}

private fun checked(group: List<Piece>, bound: BatchHead, max: Int): List<List<Piece>> =
    if (group.size < 2 || zipOf(bound, group).size <= max) {
        listOf(group)
    } else {
        val half = group.size / 2
        checked(group.take(half), bound, max) + checked(group.drop(half), bound, max)
    }

private fun zipOf(head: BatchHead, group: List<Piece>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOut(out).use { zip ->
        zip.file("batch.json") { it.write(RowJson.encodeToString(BatchHead.serializer(), head).toByteArray(UTF8)) }
        group.filterIsInstance<Line>().groupBy { it.table }.forEach { (table, lines) ->
            zip.file("data/$table.jsonl") { s -> lines.forEach { s.write((it.text + "\n").toByteArray(UTF8)) } }
        }
        group.filterIsInstance<Photo>().forEach { photo -> zip.file("photos/${photo.name}") { it.write(photo.bytes) } }
    }
    return out.toByteArray()
}

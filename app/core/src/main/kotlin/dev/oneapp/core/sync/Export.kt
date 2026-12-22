package dev.oneapp.core.sync

import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Tables
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/** manifest.json of a copy. files: every data and photo file of the copy, with its sha256. */
@Serializable
data class Manifest(
    val format: Int,
    val app: String,
    val schema: Int,
    val madeAt: Long,
    val counts: Map<String, Int>,
    val files: Map<String, String>,
)

/** The answer of Export.check. missingPhotos: photos the rows point to that are neither in the copy nor on the phone. */
sealed interface Checked
data class Good(val manifest: Manifest, val missingPhotos: List<String>) : Checked
data class Bad(val why: String) : Checked

/** The one format of every copy: see 03-data.md, "One format for every copy". */
object Export {
    const val FORMAT = 1

    /** The rows of one kept table, exactly as written. Only "\n" ends a line; everything else in a line comes back byte for byte. */
    fun rows(copy: CopyIn, table: String): Sequence<String> = sequence {
        // A copy from an older app has no file for a table that came later. (A file that went missing is caught by check.)
        val input = copy.open("data/$table.jsonl") ?: return@sequence
        input.buffered().use { bytes ->
            val line = ByteArrayOutputStream()
            while (true) {
                val b = bytes.read()
                if (b < 0) break
                if (b == '\n'.code) {
                    yield(String(line.toByteArray(), Charsets.UTF_8))
                    line.reset()
                } else {
                    line.write(b)
                }
            }
            if (line.size() > 0) yield(String(line.toByteArray(), Charsets.UTF_8))
        }
    }

    /**
     * Refuses a copy that is missing, changed or cut off in any listed file, that has a path outside itself,
     * or that was made by a newer schema. photosElsewhere: photo names ("<sha>.<ext>") already on the phone.
     */
    fun check(copy: CopyIn, photosElsewhere: Set<String> = emptySet(), schema: Int): Checked {
        val manifest = try {
            val raw = copy.open("manifest.json") ?: return Bad("manifest.json is missing")
            raw.use { RowJson.decodeFromString(Manifest.serializer(), String(it.readBytes(), Charsets.UTF_8)) }
        } catch (e: Exception) {
            return Bad("manifest.json can't be read")
        }
        if (manifest.format != FORMAT) return Bad("This copy is in a format this app doesn't know.")
        if (manifest.schema > schema) return Bad("This copy was made by a newer version of the app. Update the app first.")
        // Every table that was counted has its file, and no table's file is there unhashed.
        val tables = manifest.counts.keys.map { "data/$it.jsonl" } + copy.paths().filter { it.startsWith("data/") }
        tables.firstOrNull { it !in manifest.files }?.let { return Bad("$it is missing from manifest.json") }
        for ((path, sha) in manifest.files) {
            if (!CopyPath.safe(path)) return Bad("A file of the copy is outside the copy: $path")
            val actual = try {
                (copy.open(path) ?: return Bad("$path is missing")).use { sha256(it) }
            } catch (e: IOException) {
                return Bad("$path has changed or was cut off")
            }
            if (actual != sha) return Bad("$path has changed or was cut off")
        }
        val photos = try {
            rows(copy, "photo").map { Tables.photo.fromJson(RowJson.parseToJsonElement(it).jsonObject) }.toList()
        } catch (e: Exception) {
            return Bad("data/photo.jsonl can't be read")
        }
        val missing = photos.map { Readable.photoName(it) }.distinct()
            .filter { "photos/$it" !in manifest.files && it !in photosElsewhere }
            .sorted()
        return Good(manifest, missing)
    }

    private fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        return hex(digest.digest())
    }

    internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}

/**
 * Writes a copy. Rows and photos are hashed as they are written; manifest.json comes last.
 * The same file name, also in another upper/lower case, is refused.
 */
class CopyWriter(private val out: CopyOut, private val app: String, private val schema: Int, private val madeAt: Long) {
    private val counts = LinkedHashMap<String, Int>()
    private val files = LinkedHashMap<String, String>()
    private val names = HashSet<String>()
    private var finished = false

    /** One kept table, one line per row, each line written exactly as given and followed by "\n". */
    fun data(table: String, lines: Sequence<String>) {
        require(Tables.named(table) != null) { "$table is not a kept table" }
        val path = "data/$table.jsonl"
        var count = 0
        val hash = write(path) { os ->
            for (line in lines) {
                require(!line.contains('\n')) { "A row of $table holds a line break" }
                os.write(line.toByteArray(Charsets.UTF_8))
                os.write('\n'.code)
                count++
            }
        }
        files[path] = hash
        counts[table] = count
    }

    /**
     * One photo, under its name "<sha>.<ext>"; a photo already in the copy is not written twice. Bytes that no longer hash to the name are
     * copied as they are: one damaged picture mustn't stop everything else from being saved.
     */
    fun photo(name: String, input: InputStream) {
        val path = "photos/$name"
        input.use { source ->
            if (path.lowercase() in names) return
            files[path] = write(path) { source.copyTo(it) }
        }
    }

    /** A text file that is never read back, such as a note as Markdown. */
    fun text(path: String, content: String) {
        write(path) { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    fun finish(): Manifest {
        check(!finished) { "The copy is already finished" }
        finished = true
        val manifest = Manifest(Export.FORMAT, app, schema, madeAt, counts.toMap(), files.toMap())
        write("manifest.json") { it.write(RowJson.encodeToString(Manifest.serializer(), manifest).toByteArray(Charsets.UTF_8)) }
        return manifest
    }

    private fun write(path: String, body: (OutputStream) -> Unit): String {
        require(CopyPath.safe(path)) { "$path is not a path inside the copy" }
        check(names.add(path.lowercase())) { "Two files of the copy would be named $path" }
        val digest = MessageDigest.getInstance("SHA-256")
        out.file(path) { os ->
            val hashed = DigestOutputStream(os, digest)
            body(hashed)
            hashed.flush()
        }
        return Export.hex(digest.digest())
    }
}

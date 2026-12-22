package dev.oneapp.core.sync

import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Writes the files of a copy under the paths they have inside it, such as "data/note.jsonl". */
interface CopyOut {
    fun file(path: String, write: (OutputStream) -> Unit)
}

/** Reads the files of a copy. open gives null when the copy has no such file. */
interface CopyIn {
    fun paths(): List<String>
    fun open(path: String): InputStream?
}

/** A path inside a copy: relative, "/" between folders, and never leaving the copy with "..". */
object CopyPath {
    fun safe(path: String): Boolean =
        path.isNotEmpty() &&
            !path.startsWith("/") &&
            path.none { it == '\\' || it == ':' || it == '\u0000' } &&
            path.split("/").none { it.isEmpty() || it == "." || it == ".." }
}

/** Keeps the stream of the zip open while one entry is written. */
private class NoClose(inner: OutputStream) : FilterOutputStream(inner) {
    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
    override fun close() = flush()
}

class ZipOut(stream: OutputStream) : CopyOut, Closeable {
    private val zip = ZipOutputStream(stream)

    override fun file(path: String, write: (OutputStream) -> Unit) {
        require(CopyPath.safe(path)) { "$path is not a path inside the copy" }
        zip.putNextEntry(ZipEntry(path))
        write(NoClose(zip))
        zip.closeEntry()
    }

    override fun close() = zip.close()
}

class ZipIn(file: File) : CopyIn, Closeable {
    private val zip = ZipFile(file)

    override fun paths(): List<String> =
        java.util.Collections.list(zip.entries()).filter { !it.isDirectory && CopyPath.safe(it.name) }.map { it.name }

    override fun open(path: String): InputStream? {
        if (!CopyPath.safe(path)) return null
        val entry = zip.getEntry(path) ?: return null
        return zip.getInputStream(entry)
    }

    override fun close() = zip.close()
}

class FolderOut(private val dir: File) : CopyOut {
    override fun file(path: String, write: (OutputStream) -> Unit) {
        val target = inside(dir, path)
        target.parentFile.mkdirs()
        FileOutputStream(target).use(write)
    }
}

class FolderIn(private val dir: File) : CopyIn {
    override fun paths(): List<String> =
        dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).invariantSeparatorsPath }.filter(CopyPath::safe).toList()

    override fun open(path: String): InputStream? {
        if (!CopyPath.safe(path)) return null
        val file = File(dir, path)
        if (!file.isFile || !file.toPath().normalize().startsWith(dir.toPath().normalize())) return null
        return FileInputStream(file)
    }
}

/** The file for a path inside the folder; a path that would leave the folder is refused. */
private fun inside(dir: File, path: String): File {
    require(CopyPath.safe(path)) { "$path is not a path inside the copy" }
    val file = File(dir, path)
    require(file.toPath().normalize().startsWith(dir.toPath().normalize())) { "$path leaves the copy" }
    return file
}

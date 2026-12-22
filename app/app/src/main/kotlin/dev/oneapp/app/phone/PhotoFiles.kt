package dev.oneapp.app.phone

import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** A photo as the phone keeps it, in photos/<sha>.<ext>. width and height are 0 where the header doesn't give them. */
data class Kept(val sha: String, val ext: String, val width: Int, val height: Int, val bytes: Long)

/** The phone's photo folder. Photos are kept byte for byte under the SHA-256 of their bytes, so the same picture is one file. */
class PhotoFiles(private val dir: File) {
    /** Copies the photo to a temporary file while hashing it, then renames it to its name. Anything that isn't a known kind is refused and leaves nothing behind. */
    suspend fun keep(input: InputStream): Kept = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val part = File.createTempFile("keep-", ".part", dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var bytes = 0L
            input.use { source ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                        bytes += n
                    }
                }
            }
            val found = part.inputStream().use { PhotoHeader.read(it.readNBytes(HEADER_BYTES)) }
                ?: throw CantDo("Couldn't read that photo. The rest is saved.")
            val sha = hex(digest.digest())
            val target = File(dir, "$sha.${found.ext}")
            if (!target.exists()) Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            Kept(sha, found.ext, found.width, found.height, bytes)
        } finally {
            part.delete()
        }
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private companion object {
        const val BUFFER = 64 * 1024
        const val HEADER_BYTES = 1 shl 20
    }
}

/** The kinds of photo Keep takes, found by their first bytes, with the size the header gives (0 when it doesn't). */
internal object PhotoHeader {
    class Found(val ext: String, val width: Int, val height: Int)

    private val HEIC_BRANDS = listOf("heic", "heix", "hevc", "hevx", "mif1", "msf1")

    fun read(head: ByteArray): Found? = when {
        head.at(0, 0xFF, 0xD8, 0xFF) -> jpeg(head)
        head.at(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> Found("png", be32(head, 16), be32(head, 20))
        head.at(0, "GIF87a") || head.at(0, "GIF89a") -> Found("gif", le16(head, 6), le16(head, 8))
        head.at(0, "RIFF") && head.at(8, "WEBP") -> webp(head)
        head.at(4, "ftyp") && HEIC_BRANDS.any { head.at(8, it) } -> Found("heic", 0, 0)
        else -> null
    }

    /** Walks the segments up to the first frame header, which holds the height and then the width. */
    private fun jpeg(h: ByteArray): Found {
        var i = 2
        while (i + 4 <= h.size && u8(h, i) == 0xFF) {
            val marker = u8(h, i + 1)
            when {
                marker == 0xFF -> i += 1
                marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC -> return Found("jpg", be16(h, i + 7), be16(h, i + 5))
                marker == 0xD9 || marker == 0xDA -> break
                marker == 0x00 || marker == 0x01 || marker in 0xD0..0xD8 -> i += 2
                else -> i += 2 + be16(h, i + 2)
            }
        }
        return Found("jpg", 0, 0)
    }

    private fun webp(h: ByteArray): Found {
        if (h.size < 30) return Found("webp", 0, 0)
        return when {
            h.at(12, "VP8 ") -> Found("webp", le16(h, 26) and 0x3FFF, le16(h, 28) and 0x3FFF)
            h.at(12, "VP8L") -> le32(h, 21).let { bits -> Found("webp", (bits and 0x3FFF) + 1, ((bits ushr 14) and 0x3FFF) + 1) }
            h.at(12, "VP8X") -> Found("webp", le24(h, 24) + 1, le24(h, 27) + 1)
            else -> Found("webp", 0, 0)
        }
    }

    private fun ByteArray.at(offset: Int, vararg bytes: Int): Boolean =
        bytes.indices.all { offset + it < size && this[offset + it] == bytes[it].toByte() }

    private fun ByteArray.at(offset: Int, text: String): Boolean = at(offset, *text.map { it.code }.toIntArray())

    private fun u8(h: ByteArray, i: Int): Int = if (i in h.indices) h[i].toInt() and 0xFF else 0
    private fun be16(h: ByteArray, i: Int): Int = (u8(h, i) shl 8) or u8(h, i + 1)
    private fun be32(h: ByteArray, i: Int): Int = (be16(h, i) shl 16) or be16(h, i + 2)
    private fun le16(h: ByteArray, i: Int): Int = u8(h, i) or (u8(h, i + 1) shl 8)
    private fun le24(h: ByteArray, i: Int): Int = le16(h, i) or (u8(h, i + 2) shl 16)
    private fun le32(h: ByteArray, i: Int): Int = le16(h, i) or (le16(h, i + 2) shl 16)
}

package dev.oneapp.app.phone

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val dir: File get() = File(folder.root, "photos")

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
    private fun cat(vararg parts: ByteArray): ByteArray = parts.fold(ByteArray(0)) { a, b -> a + b }
    private fun be32(n: Int) = bytes(n shr 24, n shr 16, n shr 8, n)
    private fun le16(n: Int) = bytes(n, n shr 8)
    private fun le24(n: Int) = bytes(n, n shr 8, n shr 16)
    private fun ascii(text: String) = text.toByteArray(Charsets.ISO_8859_1)

    private fun png(width: Int, height: Int) = cat(
        bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), be32(13), ascii("IHDR"), be32(width), be32(height), bytes(8, 6, 0, 0, 0), be32(0),
    )
    private fun gif(width: Int, height: Int) = cat(ascii("GIF89a"), le16(width), le16(height), bytes(0, 0, 0))
    private fun jpeg(width: Int, height: Int) = cat(bytes(0xFF, 0xD8, 0xFF, 0xC0, 0x00, 0x11, 0x08), be16(height), be16(width), bytes(3, 1, 0x22, 0, 2, 0x11, 1, 3, 0x11, 1))
    private fun be16(n: Int) = bytes(n shr 8, n)
    private fun webpExtended(width: Int, height: Int) = cat(ascii("RIFF"), be32(0), ascii("WEBP"), ascii("VP8X"), bytes(10, 0, 0, 0, 0, 0, 0, 0), le24(width - 1), le24(height - 1))
    private fun heic() = cat(be32(24), ascii("ftypheic"), be32(0), ascii("heicmif1"), ByteArray(8))

    private fun blocking(block: suspend () -> Unit) {
        runBlocking { block() }
    }

    private fun sha(data: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    // Passes when: equal bytes give one file.
    @Test fun equalBytesGiveOneFile() = blocking {
        val files = PhotoFiles(dir)
        val first = files.keep(png(640, 480).inputStream())
        val second = files.keep(png(640, 480).inputStream())
        assertEquals(first, second)
        assertEquals(listOf("${sha(png(640, 480))}.png"), dir.list().orEmpty().toList())
        assertEquals(sha(png(640, 480)), first.sha)
    }

    @Test fun differentBytesGiveTwoFiles() = blocking {
        val files = PhotoFiles(dir)
        files.keep(png(640, 480).inputStream())
        files.keep(png(641, 480).inputStream())
        assertEquals(2, dir.list().orEmpty().size)
    }

    @Test fun eachKindIsFoundByItsFirstBytesWithItsSize() = blocking {
        val files = PhotoFiles(dir)
        assertEquals(Kept(sha(png(640, 480)), "png", 640, 480, png(640, 480).size.toLong()), files.keep(png(640, 480).inputStream()))
        files.keep(jpeg(800, 600).inputStream()).also { assertEquals("jpg", it.ext); assertEquals(800 to 600, it.width to it.height) }
        files.keep(gif(320, 200).inputStream()).also { assertEquals("gif", it.ext); assertEquals(320 to 200, it.width to it.height) }
        files.keep(webpExtended(1024, 768).inputStream()).also { assertEquals("webp", it.ext); assertEquals(1024 to 768, it.width to it.height) }
        files.keep(heic().inputStream()).also { assertEquals("heic", it.ext); assertEquals(0 to 0, it.width to it.height) }
    }

    @Test fun anythingElseIsRefusedAndLeavesNothingBehind() = blocking {
        val files = PhotoFiles(dir)
        val error = assertFailsWith<CantDo> { files.keep("Not a photo at all".byteInputStream()) }
        assertEquals("Couldn't read that photo. The rest is saved.", error.message)
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    // Passes when: no datatransport in the merged manifest.
    @Test fun noDataTransportInTheMergedManifest() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS)
        val services = info.services?.map { it.name } ?: emptyList()
        val receivers = info.receivers?.map { it.name } ?: emptyList()
        val names = services + receivers
        assertEquals(emptyList(), names.filter { it.contains("datatransport") })
    }
}

package dev.oneapp.core

import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream

/** One of the invented files in `made/` (the one-app formats, FocusAnchor's backup), as it is on disk. */
fun MadeUp.file(name: String): ByteArray =
    requireNotNull(MadeUp::class.java.getResourceAsStream("/made/$name")) { "No made file $name" }.use { it.readBytes() }

/**
 * A Keep export zip: three notes in `Takeout/Keep/` and one picture. The first note names its photo `photo-1.jpeg`
 * while the picture in the zip is `photo-1.jpg`, as some Takeouts are.
 */
fun MadeUp.keepZip(): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        zipPut(zip, "Takeout/Keep/Paper samples.json", KEEP_PAPER)
        zipPut(zip, "Takeout/Keep/Old printer quote.json", KEEP_QUOTE)
        zipPut(zip, "Takeout/Keep/Balcony shopping.json", KEEP_SHOPPING)
        zipPut(zip, "Takeout/Keep/photo-1.jpg", TINY_PICTURE)
    }
    return out.toByteArray()
}

private fun zipPut(zip: ZipOutputStream, name: String, bytes: ByteArray) {
    zip.putNextEntry(java.util.zip.ZipEntry(name))
    zip.write(bytes)
    zip.closeEntry()
}

private fun zipPut(zip: ZipOutputStream, name: String, text: String) = zipPut(zip, name, text.toByteArray(Charsets.UTF_8))

private val KEEP_PAPER = """
{
  "title": "Paper samples",
  "textContent": "Matte at 170 g looks best.",
  "labels": [{"name": "Print"}],
  "attachments": [{"filePath": "photo-1.jpeg", "mimetype": "image/jpeg"}],
  "color": "DEFAULT",
  "isPinned": false,
  "userEditedTimestampUsec": 1794285060000000,
  "createdTimestampUsec": 1794285000000000
}
""".trimIndent()

private val KEEP_QUOTE = """
{
  "title": "Old printer quote",
  "textContent": "₹1,400 for 40 pages",
  "color": "DEFAULT",
  "isArchived": true,
  "userEditedTimestampUsec": 1794371460000000,
  "createdTimestampUsec": 1794371400000000
}
""".trimIndent()

private val KEEP_SHOPPING = """
{
  "title": "Balcony shopping",
  "listContent": [
    {"text": "clay pots", "isChecked": true},
    {"text": "soil", "isChecked": false}
  ],
  "color": "DEFAULT",
  "userEditedTimestampUsec": 1794457860000000,
  "createdTimestampUsec": 1794457800000000
}
""".trimIndent()

/** A 1x1 JPEG, invented. */
private val TINY_PICTURE: ByteArray = java.util.Base64.getDecoder().decode(
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDABALDA4MChAODQ4SERATGCgaGBYWGDEjJR0oOjM9PDkzODdASFxOQERXRTc4UG1RV19i" +
    "Z2hnPk1xeXBkeFxlZ2P/2wBDARESEhgVGC8aGi9jQjhCY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2Nj" +
    "Y2NjY2NjY2P/wAARCAABAAEDASIAAhEBAxEB/8QAFQABAQAAAAAAAAAAAAAAAAAAAAT/xAAUEAEAAAAAAAAAAAAAAAAAAAAA/8QA" +
    "FAEBAAAAAAAAAAAAAAAAAAAAA//EABQRAQAAAAAAAAAAAAAAAAAAAAD/2gAMAwEAAhEDEQA/AIwAmf/Z")

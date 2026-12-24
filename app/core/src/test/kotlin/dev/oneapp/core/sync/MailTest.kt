package dev.oneapp.core.sync

import dev.oneapp.core.model.RowJson
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MailTest {
    private val head = BatchHead(phone = 42L, seq = 7L, from = 1L, upTo = 9L, at = 1_700_000_000_000L, notes = 3, schema = 5)

    private fun lines(table: String, count: Int, size: Int): List<String> =
        (1..count).map { i -> """{"table":"$table","n":$i,"pad":"${"x".repeat(size)}"}""" }

    private fun readAll(parts: List<ByteArray>): List<MailIn> = parts.map { MailIn(it) }

    /** The lines of one table, in the order they come back over all parts. */
    private fun linesOf(parts: List<MailIn>, table: String): List<String> =
        parts.flatMap { part ->
            part.open("data/$table.jsonl")?.readBytes()?.toString(Charsets.UTF_8)?.split("\n")?.dropLast(1) ?: emptyList()
        }

    private fun photosOf(parts: List<MailIn>): Map<String, ByteArray> =
        parts.flatMap { part ->
            part.paths().filter { it.startsWith("photos/") }.map { it.removePrefix("photos/") to part.open(it)!!.readBytes() }
        }.toMap()

    @Test fun partsReadBackEqual() {
        val rows = mapOf("note" to lines("note", 3, 10), "task" to lines("task", 2, 5))
        val photo = "a.jpg" to ByteArray(300) { (it * 7).toByte() }
        val parts = readAll(parts(head, rows, listOf(photo)))
        assertEquals(1, parts.size)
        assertEquals(rows["note"], linesOf(parts, "note"))
        assertEquals(rows["task"], linesOf(parts, "task"))
        assertContentEquals(photo.second, photosOf(parts)["a.jpg"])
        assertEquals(1, batchHead(parts[0]).part)
        assertEquals(1, batchHead(parts[0]).parts)
    }

    @Test fun everyLineEndsWithNewlineAndKeepsItsWords() {
        val rows = mapOf("note" to listOf("""{"text":"नमस्ते, 10 a.m. – ok"}""", """{"text":"second"}"""))
        val part = MailIn(parts(head, rows, emptyList())[0])
        assertEquals("""{"text":"नमस्ते, 10 a.m. – ok"}""" + "\n" + """{"text":"second"}""" + "\n", part.open("data/note.jsonl")!!.readBytes().toString(Charsets.UTF_8))
    }

    @Test fun tableIsSplitBetweenPartsWithoutCuttingLines() {
        val rows = mapOf("note" to lines("note", 40, 1_000))
        val zips = parts(head, rows, emptyList(), max = 12_000)
        assertTrue(zips.size > 1, "expected several parts")
        val back = readAll(zips)
        assertEquals(rows["note"], linesOf(back, "note"))
        back.forEachIndexed { i, part ->
            val h = batchHead(part)
            assertEquals(i + 1, h.part)
            assertEquals(zips.size, h.parts)
            assertEquals(head.phone, h.phone)
            assertEquals(head.seq, h.seq)
            assertEquals(head.notes, h.notes)
            assertEquals(head.schema, h.schema)
        }
        zips.forEach { assertTrue(it.size <= 12_000, "zip of ${it.size} bytes is over max") }
    }

    @Test fun everyPartIsAtMostMaxUnlessOneLineAloneIsBigger() {
        val big = """{"text":"${"y".repeat(5_000)}"}"""
        val rows = mapOf("note" to listOf("""{"small":1}""", big, """{"small":2}"""))
        val zips = parts(head, rows, emptyList(), max = 3_000)
        // the big line is over max on its own, so it sits alone; the small ones are never cut and never merged into it
        assertEquals(listOf("""{"small":1}""", big, """{"small":2}"""), linesOf(readAll(zips), "note"))
        val bigOnly = zips.map { linesOf(listOf(MailIn(it)), "note") }.filter { big in it }
        assertEquals(listOf(listOf(big)), bigOnly)
        zips.forEach { assertTrue(it.size <= 3_000 || linesOf(listOf(MailIn(it)), "note") == listOf(big)) }
    }

    @Test fun photoIsNeverCut() {
        val photo = "big.jpg" to ByteArray(20_000) { (it * 31 % 251).toByte() }
        val rows = mapOf("note" to lines("note", 5, 100))
        val zips = parts(head, rows, listOf(photo), max = 8_000)
        assertTrue(zips.size > 1)
        assertContentEquals(photo.second, photosOf(readAll(zips))["big.jpg"])
        assertEquals(rows["note"], linesOf(readAll(zips), "note"))
    }

    @Test fun emptyBatchIsOnePartWithBatchJson() {
        val zips = parts(head, emptyMap(), emptyList())
        assertEquals(1, zips.size)
        val part = MailIn(zips[0])
        assertEquals(1, batchHead(part).parts)
        assertEquals(emptyList(), part.paths().filter { it.startsWith("data/") || it.startsWith("photos/") })
    }

    @Test fun deskZipRoundTrip() {
        val mail = DeskMail(
            hello = true,
            ack = Ack(phone = 42L, seq = 7L, upTo = 9L, at = 1_700_000_000_000L),
            note = DeskNote(sha = "abc", text = "buy basil", photo = "abc.jpg"),
        )
        val zip = deskZip(mail, listOf("abc.jpg" to byteArrayOf(1, 2, 3)))
        val part = MailIn(zip)
        assertEquals(mail, deskMail(part))
        assertContentEquals(byteArrayOf(1, 2, 3), part.open("photos/abc.jpg")!!.readBytes())
    }

    @Test fun deskMailDefaultsAreKept() {
        val part = MailIn(deskZip(DeskMail(), emptyList()))
        assertEquals(DeskMail(), deskMail(part))
    }

    @Test fun cutOffZipIsRefused() {
        val zip = parts(head, mapOf("note" to lines("note", 3, 50)), listOf("p.jpg" to ByteArray(500) { 9 }))[0]
        for (cut in listOf(zip.size - 1, zip.size / 2, 10, 0)) {
            assertFailsWith<IOException> { MailIn(zip.copyOf(cut)) }
        }
        assertFailsWith<IOException> { MailIn(deskZip(DeskMail(hello = true), emptyList()).copyOf(20)) }
    }

    @Test fun unsafePathsAreIgnored() {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            z.putNextEntry(ZipEntry("../evil.txt")); z.write(byteArrayOf(1)); z.closeEntry()
            z.putNextEntry(ZipEntry("/abs.txt")); z.write(byteArrayOf(2)); z.closeEntry()
            z.putNextEntry(ZipEntry("ok.txt")); z.write(byteArrayOf(3)); z.closeEntry()
        }
        val part = MailIn(bytes.toByteArray())
        assertEquals(listOf("ok.txt"), part.paths())
        assertNull(part.open("../evil.txt"))
    }

    @Test fun missingBatchOrDeskFileThrows() {
        val empty = MailIn(ByteArrayOutputStream().also { ZipOutputStream(it).use { z -> z.putNextEntry(ZipEntry("other.txt")); z.write(1); z.closeEntry() } }.toByteArray())
        assertFailsWith<IOException> { batchHead(empty) }
        assertFailsWith<IOException> { deskMail(empty) }
    }

    @Test fun sealedPartWithOneChangedByteDoesNotOpen() {
        val key = Envelope.deriveKey("pass", ByteArray(16) { 3 }, 1_000)
        val plain = parts(head, mapOf("note" to lines("note", 2, 20)), emptyList())[0]
        val sealed = Envelope.seal(key, plain)
        assertContentEquals(plain, Envelope.open(key, sealed))
        val changed = sealed.copyOf()
        changed[changed.size / 2] = (changed[changed.size / 2] + 1).toByte()
        assertFailsWith<Exception> { Envelope.open(key, changed) }
    }

    @Test fun makeKeyWritesTheFileFormat() {
        val file = makeKey("पासवर्ड")
        assertEquals(1, file.v)
        assertEquals(600_000, file.iterations)
        assertEquals(16, java.util.Base64.getDecoder().decode(file.salt).size)
        assertNotNull(keyOf(file, "पासवर्ड"))
    }

    @Test fun wrongPassphraseGivesNull() {
        val file = makeKey("right one")
        assertNull(keyOf(file, "wrong one"))
        assertNull(keyOf(file, ""))
    }

    @Test fun damagedKeyFileGivesNull() {
        val file = makeKey("right one")
        assertNull(keyOf(file.copy(check = "not base64!!"), "right one"))
        assertNull(keyOf(file.copy(check = file.check.dropLast(8)), "right one"))
        assertNull(keyOf(file.copy(salt = "x"), "right one"))
    }

    @Test fun nfcAndNfdPassphrasesGiveOneKey() {
        // U+0929 (ऩ) is one code point in NFC and two (U+0928 U+093C) in NFD
        val nfc = java.text.Normalizer.normalize("पासवर्ड \u0929", java.text.Normalizer.Form.NFC)
        val nfd = java.text.Normalizer.normalize(nfc, java.text.Normalizer.Form.NFD)
        assertFalse(nfc == nfd)
        val file = makeKey(nfd)
        val fromNfc = keyOf(file, nfc)
        val fromNfd = keyOf(file, nfd)
        assertNotNull(fromNfc)
        assertNotNull(fromNfd)
        assertContentEquals(fromNfc, fromNfd)
    }

    @Test fun keyFileIsSerialisedWithRowJson() {
        val file = makeKey("p")
        val back = RowJson.decodeFromString(KeyFile.serializer(), RowJson.encodeToString(KeyFile.serializer(), file))
        assertEquals(file, back)
    }
}

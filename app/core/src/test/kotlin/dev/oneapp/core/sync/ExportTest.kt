package dev.oneapp.core.sync

import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LinkRole
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Photo
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.Tables
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ExportTest {
    @get:Rule val tmp = TemporaryFolder()

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 9): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    // Lines with Hindi, emoji, U+2028, a real carriage return, an escaped newline, an unknown field and an empty line.
    private val rows = listOf(
        "{\"id\":\"n1\",\"text\":\"नमस्ते 🌿 a\u2028b\",\"futureField\":{\"keep\":[1,2]}}",
        "{\"id\":\"n2\",\"text\":\"first\\nsecond\"}",
        "{\"id\":\"n3\",\"text\":\"cr\rend\"}",
        "",
    )
    private val photoBytes = ByteArray(1024) { it.toByte() }
    private val photoSha = sha(photoBytes)
    private val photoName = "$photoSha.jpg"

    private fun writeCopy(out: CopyOut): Manifest {
        val writer = CopyWriter(out, "0.1.0", 1, 1_700_000_000_000L)
        writer.data("note", rows.asSequence())
        writer.data("photo", sequenceOf(Tables.photo.toJson(Photo(id = "p1", noteId = "n1", sha = photoSha, ext = "jpg", createdAt = 1)).toString()))
        writer.data("setting", emptySequence())
        writer.photo(photoName, photoBytes.inputStream())
        writer.text("notes/2027/2027-01-04 Balcony planters.md", "# Balcony planters\n")
        return writer.finish()
    }

    private fun assertWhole(copy: CopyIn) {
        val checked = Export.check(copy, schema = 1)
        assertTrue(checked is Good, "expected Good but was $checked")
        val good = checked as Good
        assertEquals(4, good.manifest.counts["note"])
        assertEquals(0, good.manifest.counts["setting"])
        assertEquals(emptyList(), good.missingPhotos)
        assertEquals(rows, Export.rows(copy, "note").toList())
        assertEquals(photoBytes.toList(), copy.open("photos/$photoName")!!.use { it.readBytes() }.toList())
    }

    private fun assertBad(checked: Checked, why: String? = null) {
        assertTrue(checked is Bad, "expected Bad but was $checked")
        val reason = (checked as Bad).why
        if (why != null) assertTrue(reason.contains(why), "wrong reason: $reason")
    }

    // N3.1, check 1 and 2: names, photos as relative links, and the zip and folder round trips.
    @Test fun zipRoundTripIsByteForByte() {
        val file = tmp.newFile("copy.zip")
        ZipOut(FileOutputStream(file)).use { writeCopy(it) }
        ZipIn(file).use { assertWhole(it) }
    }

    @Test fun folderRoundTripIsByteForByte() {
        val dir = tmp.newFolder("copy")
        writeCopy(FolderOut(dir))
        assertWhole(FolderIn(dir))
    }

    @Test fun changedByteRefusesTheCopy() {
        val dir = tmp.newFolder("copy")
        writeCopy(FolderOut(dir))
        val file = File(dir, "data/note.jsonl")
        val bytes = file.readBytes()
        bytes[5] = (bytes[5] + 1).toByte()
        file.writeBytes(bytes)
        assertBad(Export.check(FolderIn(dir), schema = 1), "changed")
    }

    @Test fun cutOffPhotoRefusesTheCopy() {
        val dir = tmp.newFolder("copy")
        writeCopy(FolderOut(dir))
        File(dir, "photos/$photoName").writeBytes(photoBytes.copyOf(500))
        assertBad(Export.check(FolderIn(dir), schema = 1), "cut off")
    }

    @Test fun missingFileRefusesTheCopy() {
        val dir = tmp.newFolder("copy")
        writeCopy(FolderOut(dir))
        File(dir, "data/note.jsonl").delete()
        assertBad(Export.check(FolderIn(dir), schema = 1), "missing")
    }

    @Test fun changedRowInsideAZipRefusesTheCopy() {
        val dir = tmp.newFolder("src")
        writeCopy(FolderOut(dir))
        val zip = tmp.newFile("bad.zip")
        val src = FolderIn(dir)
        ZipOut(FileOutputStream(zip)).use { out ->
            for (path in src.paths()) {
                out.file(path) { os ->
                    val bytes = src.open(path)!!.use { it.readBytes() }
                    if (path == "data/note.jsonl") bytes[0] = 'X'.code.toByte()
                    os.write(bytes)
                }
            }
        }
        ZipIn(zip).use { assertBad(Export.check(it, schema = 1), "changed") }
    }

    @Test fun copyFromNewerSchemaIsRefused() {
        val dir = tmp.newFolder("newer")
        CopyWriter(FolderOut(dir), "0.1.0", 2, 1L).finish()
        assertBad(Export.check(FolderIn(dir), schema = 1), "newer version")
    }

    @Test fun pathsOutsideTheCopyAreRefusedBothWays() {
        val dir = tmp.newFolder("copy")
        assertFailsWith<IllegalArgumentException> { CopyWriter(FolderOut(dir), "0.1.0", 1, 1L).text("../evil.md", "x") }
        assertFailsWith<IllegalArgumentException> { FolderOut(dir).file("../evil") { } }
        assertFailsWith<IllegalArgumentException> { FolderOut(dir).file("/abs/evil") { } }
        assertFailsWith<IllegalArgumentException> { ZipOut(FileOutputStream(tmp.newFile("x.zip"))).use { it.file("a\\b") { } } }
        assertNull(FolderIn(dir).open("../evil"))

        // A zip made by another program, with an entry and a manifest that point outside the copy.
        val raw = tmp.newFile("raw.zip")
        ZipOutputStream(FileOutputStream(raw)).use { z ->
            z.putNextEntry(ZipEntry("../evil"))
            z.write("x".toByteArray())
            z.closeEntry()
            z.putNextEntry(ZipEntry("manifest.json"))
            z.write("""{"format":1,"app":"x","schema":1,"madeAt":1,"counts":{},"files":{"../evil":"${sha("x".toByteArray())}"}}""".toByteArray())
            z.closeEntry()
        }
        ZipIn(raw).use { copy ->
            assertNull(copy.open("../evil"))
            assertFalse(copy.paths().any { it.contains("..") })
            assertBad(Export.check(copy, schema = 1), "outside the copy")
        }
    }

    @Test fun twoFilesCannotShareAName() {
        val writer = CopyWriter(FolderOut(tmp.newFolder("names")), "0.1.0", 1, 1L)
        writer.text("notes/a.md", "1")
        assertFailsWith<IllegalStateException> { writer.text("notes/a.md", "2") }
        assertFailsWith<IllegalStateException> { writer.text("NOTES/A.MD", "3") }
    }

    @Test fun aRowWithALineBreakIsRefused() {
        val writer = CopyWriter(FolderOut(tmp.newFolder("breaks")), "0.1.0", 1, 1L)
        assertFailsWith<IllegalArgumentException> { writer.data("note", sequenceOf("a\nb")) }
    }

    @Test fun aDamagedPhotoIsStillCopiedAsItIs() {
        val dir = tmp.newFolder("damaged")
        val writer = CopyWriter(FolderOut(dir), "0.1.0", 1, 1L)
        val name = "${sha("other".toByteArray())}.jpg"
        writer.photo(name, "x".byteInputStream())
        writer.finish()
        assertEquals("x", File(dir, "photos/$name").readText())
        assertTrue(Export.check(FolderIn(dir), schema = 1) is Good)
    }

    @Test fun aTableFileTheManifestDoesntKnowRefusesTheCopy() {
        val dir = tmp.newFolder("extra")
        writeCopy(FolderOut(dir))
        File(dir, "data/task.jsonl").writeText("{}\n")
        assertBad(Export.check(FolderIn(dir), schema = 1), "missing from manifest")
    }

    @Test fun aTableTheCopyNeverHadReadsAsEmpty() {
        val dir = tmp.newFolder("older")
        writeCopy(FolderOut(dir))
        assertEquals(emptyList(), Export.rows(FolderIn(dir), "habit").toList())
    }

    @Test fun namesNeverBreakTheWritingOfTheCopy() {
        assertEquals("notes/2027/2027-01-04 a b.md", Readable.notePath(note("n1", "a\u0000b"), zone, emptySet()))
        assertEquals("notes/2027/2027-01-04 second line.md", Readable.notePath(note("n2", null, text = "\n\nsecond line"), zone, emptySet()))
        val p = Project(id = "p1", title = "Con", stateSince = 1, lastWorkAt = 1, createdAt = 1, updatedAt = 1)
        assertTrue("projects/_Con/_Con.md" in Readable.projectFiles(p, book(projects = listOf(p)), zone).keys)
    }

    @Test fun aProjectLinksToItsNotes() {
        val p = Project(id = "p1", title = "Photo book", stateSince = 1, lastWorkAt = 1, createdAt = 1, updatedAt = 1)
        val n = note("n1", "Balcony planters")
        val link = Link(id = "l", fromKind = Kind.NOTE, fromId = "n1", toKind = Kind.PROJECT, toId = "p1", role = LinkRole.IN, createdAt = 1)
        val files = Readable.files(book(notes = listOf(n), projects = listOf(p), links = listOf(link)), zone)
        assertTrue("[Balcony planters](<../../notes/2027/2027-01-04 Balcony planters.md>)" in files.getValue("projects/Photo book/Photo book.md"))
    }

    // N3.1, check 1: the note's name and its photo link.
    @Test fun noteNamesFollowTheRules() {
        val balcony = note("n1", "Balcony planters")
        assertEquals("notes/2027/2027-01-04 Balcony planters.md", Readable.notePath(balcony, zone, emptySet()))
        // N3.1, check 2: a second one with the name gets " 2".
        val taken = setOf("notes/2027/2027-01-04 Balcony planters.md")
        assertEquals("notes/2027/2027-01-04 Balcony planters 2.md", Readable.notePath(balcony, zone, taken))
        assertEquals("notes/2027/2027-01-04 BALCONY planters 2.md", Readable.notePath(note("n2", "BALCONY planters"), zone, taken))
        assertEquals(
            "notes/2027/2027-01-04 Balcony planters 3.md",
            Readable.notePath(balcony, zone, taken + "notes/2027/2027-01-04 balcony planters 2.md"),
        )
        assertEquals("notes/2027/2027-01-04 abc.md", Readable.notePath(note("n3", "a/b:c?"), zone, emptySet()))
        assertEquals("notes/2027/2027-01-04.md", Readable.notePath(note("n4", "../.. |"), zone, emptySet()))
    }

    @Test fun noteFileHoldsItsTextAndPhotoLinks() {
        val n = note("n1", "Balcony planters", text = "Buy **soil**.\n- [ ] pots")
        val photo = Photo(id = "p1", noteId = "n1", sha = "ab12", ext = "jpg", createdAt = 1)
        val text = Readable.noteFile(n, book(notes = listOf(n), photos = listOf(photo)), zone)
        assertTrue(text.contains("date: 2027-01-04\n"))
        assertTrue(text.contains("Buy **soil**.\n- [ ] pots"))
        assertTrue(text.contains("![](../../photos/ab12.jpg)"))
    }

    // N3.1, check 3: a project gives three files.
    @Test fun projectGivesProjectDecisionsAndFindingsFiles() {
        val p = Project(id = "p1", title = "Photo book", stateSince = 1, lastWorkAt = 1, createdAt = 1, updatedAt = 1)
        val files = Readable.projectFiles(p, book(projects = listOf(p)), zone)
        assertEquals(
            setOf("projects/Photo book/Photo book.md", "projects/Photo book/decisions.md", "projects/Photo book/findings.md"),
            files.keys,
        )
    }

    @Test fun binnedRowsAreLeftOutAndNamesStayDistinctInAnyCase() {
        val a = note("a", "Same title")
        val b = note("b", "SAME TITLE")
        val gone = note("c", "Gone").copy(deletedAt = 5L)
        val p1 = Project(id = "p1", title = "Photo book", stateSince = 1, lastWorkAt = 1, createdAt = 1, updatedAt = 1)
        val p2 = p1.copy(id = "p2", title = "photo BOOK", createdAt = 2)
        val files = Readable.files(book(notes = listOf(a, b, gone), projects = listOf(p1, p2)), zone)
        assertEquals(8, files.size)
        assertEquals(files.size, files.keys.map { it.lowercase() }.toSet().size)
        assertFalse(files.keys.any { it.contains("Gone") })
    }

    private fun note(id: String, title: String?, text: String = "text", day: Int = 4): Note =
        Note(id = id, text = text, title = title, createdAt = at(2027, 1, day), updatedAt = 1)

    private fun book(
        notes: List<Note> = emptyList(),
        photos: List<Photo> = emptyList(),
        projects: List<Project> = emptyList(),
        links: List<Link> = emptyList(),
    ) = Book(
        notes = notes, photos = photos, links = links, projects = projects, topics = emptyList(),
        decisions = emptyList(), findings = emptyList(), findingSources = emptyList(), tasks = emptyList(),
    )
}

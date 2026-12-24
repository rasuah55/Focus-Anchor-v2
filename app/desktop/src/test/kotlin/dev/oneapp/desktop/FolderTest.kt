package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Photo
import dev.oneapp.core.model.Tables
import dev.oneapp.core.sync.BatchHead
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.Good
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.core.sync.batchHead
import dev.oneapp.core.sync.parts
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FolderTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = FolderClock(ZonedDateTime.of(2026, 1, 4, 8, 12, 0, 0, ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli())
    private val base = clock.at
    private val dir: File by lazy { tmp.root.resolve("Folder").apply { mkdirs() } }

    private class FolderClock(var at: Long) : AppClock {
        override fun now(): Long = at
        override fun zone(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private fun note(id: String, title: String?, createdAt: Long = base, rev: Long = 1, deletedAt: Long? = null): Note =
        Note(id = id, text = "body of $id", title = title, createdAt = createdAt, updatedAt = createdAt, rev = rev, deletedAt = deletedAt)

    private fun lines(vararg notes: Note): List<String> = notes.map { Tables.note.toJson(it).toString() }

    /** One batch as the phone sends it: its parts as copies, and the header of each part as the desktop reads it. */
    private fun send(
        phone: Long, seq: Long, from: Long, upTo: Long, rows: Map<String, List<String>>,
        photos: List<Pair<String, ByteArray>> = emptyList(), notes: Int = 0,
    ): Pair<List<BatchHead>, List<CopyIn>> {
        val head = BatchHead(phone = phone, seq = seq, from = from, upTo = upTo, at = clock.now(), notes = notes, schema = COPY_SCHEMA)
        val copies: List<CopyIn> = parts(head, rows, photos).map { MailIn(it) }
        return copies.map { batchHead(it) } to copies
    }

    /** The sha of every file of the folder, by its path: two folders that hold the same files give the same map. */
    private fun snapshot(folder: File): Map<String, String> = folder.walkTopDown()
        .filter { it.isFile }
        .associate { it.relativeTo(folder).invariantSeparatorsPath to shaOf(it) }

    @Test fun twentyRowsInTwoBatchesZippedAndRestoredEqualThePhone() {
        val first = (1..10).map { note("n$it", "Title $it", createdAt = base + it * 3_600_000L) }
        val second = (11..20).map { note("n$it", "Title $it", createdAt = base + it * 3_600_000L) }
        val folder = Folder(dir, clock)
        val (h1, c1) = send(1, 1, 0, 10, mapOf("note" to lines(*first.toTypedArray())), notes = 10)
        assertIs<Applied.Done>(folder.apply(h1, c1))
        val (h2, c2) = send(1, 2, 10, 20, mapOf("note" to lines(*second.toTypedArray())), notes = 10)
        assertIs<Applied.Done>(folder.apply(h2, c2))

        val zip = File(tmp.root, "phone.zip")
        folder.zip(zip)
        val restored = ZipIn(zip).use { copy ->
            assertIs<Good>(Export.check(copy, schema = COPY_SCHEMA))
            Export.rows(copy, "note").toList()
        }
        assertEquals(lines(*(first + second).toTypedArray()), restored)
        assertTrue(folder.has("n20"))
    }

    @Test fun titleChangeLeavesOneMarkdownFile() {
        val folder = Folder(dir, clock)
        val (h1, c1) = send(1, 1, 0, 10, mapOf("note" to lines(note("n1", "Plan"))), notes = 1)
        assertIs<Applied.Done>(folder.apply(h1, c1))
        val (h2, c2) = send(1, 2, 10, 20, mapOf("note" to lines(note("n1", "Budget", rev = 2))), notes = 1)
        assertIs<Applied.Done>(folder.apply(h2, c2))

        assertEquals(listOf("2026-01-04 Budget.md"), File(dir, "notes/2026").list()!!.toList())
        assertTrue(File(dir, "notes/2026/2026-01-04 Budget.md").readText().contains("body of n1"))
    }

    @Test fun sameBatchTwiceOrKilledHalfwayGivesTheSameFolder() {
        val photo = byteArrayOf(1, 2, 3, 4, 5)
        val rows = mapOf(
            "note" to lines(note("a", "One"), note("b", "Two"), note("c", "Three")),
            "photo" to listOf(Tables.photo.toJson(Photo(id = "p", noteId = "a", sha = sha(photo), ext = "jpg", createdAt = base)).toString()),
        )
        val (heads, copies) = send(1, 1, 0, 3, rows, listOf("${sha(photo)}.jpg" to photo), notes = 3)

        val clean = File(tmp.root, "clean").apply { mkdirs() }
        assertIs<Applied.Done>(Folder(clean, clock).apply(heads, copies))

        val killed = File(tmp.root, "killed").apply { mkdirs() }
        assertFails { Folder(killed, clock) { if (it == 4) throw IOException("cut off") }.apply(heads, copies) }
        assertIs<Applied.Done>(Folder(killed, clock).apply(heads, copies))
        assertEquals(snapshot(clean), snapshot(killed))

        assertIs<Applied.Done>(Folder(killed, clock).apply(heads, copies))
        assertEquals(snapshot(clean), snapshot(killed))
        assertTrue(File(killed, "photos/${sha(photo)}.jpg").isFile)
    }

    @Test fun anotherPhonesThreeNotesAgainstEightHundredTwelveChangeNothingUntilUseTheNewPhone() {
        val folder = Folder(dir, clock)
        val held = (1..812).map { note("n$it", "Note $it", createdAt = base + it * 60_000L) }
        val (h1, c1) = send(1, 1, 0, 812, mapOf("note" to lines(*held.toTypedArray())), notes = 812)
        assertIs<Applied.Done>(folder.apply(h1, c1))
        val before = snapshot(dir)

        val (h2, c2) = send(2, 1, 0, 3, mapOf("note" to lines(note("x1", "X1"), note("x2", "X2"), note("x3", "X3"))), notes = 3)
        assertEquals(Applied.Ask(3, 812), folder.apply(h2, c2))
        assertEquals(before, snapshot(dir))

        assertIs<Applied.Done>(folder.apply(h2, c2, confirmed = true))
        assertTrue(folder.has("x1"))
        assertFalse(folder.has("n1"))
        assertTrue(File(dir, "old").walkTopDown().any { it.name == "note.jsonl" })
    }

    @Test fun theUsersFilesAreNeverTouchedAndNamesAreSafeOnWindows() {
        File(dir, "notes/2026").mkdirs()
        File(dir, "notes/2026/2026-01-04 Budget.md").writeText("mine")
        File(dir, "data").mkdirs()
        File(dir, "data/mine.txt").writeText("mine too")
        File(dir, "notes/mine.md").writeText("mine three")
        val rows = listOf(
            note("a", "Budget", createdAt = base),
            note("b", "a/b:c*?", createdAt = base + 1),
            note("c", "Idea", createdAt = base + 2),
            note("d", "IDEA", createdAt = base + 3),
            note("e", "...", createdAt = base + 4),
            note("f", "CON", createdAt = base + 5),
        )
        val (h, c) = send(1, 1, 0, 6, mapOf("note" to lines(*rows.toTypedArray())), notes = 6)
        assertIs<Applied.Done>(Folder(dir, clock).apply(h, c))

        assertEquals("mine", File(dir, "notes/2026/2026-01-04 Budget.md").readText())
        assertEquals("mine too", File(dir, "data/mine.txt").readText())
        assertEquals("mine three", File(dir, "notes/mine.md").readText())
        val names = File(dir, "notes/2026").list()!!.toSet()
        assertTrue("2026-01-04 Budget 2.md" in names)
        assertTrue("2026-01-04 abc.md" in names)
        assertTrue("2026-01-04 Idea.md" in names)
        assertTrue("2026-01-04 IDEA 2.md" in names)
        assertTrue("2026-01-04.md" in names)
        assertTrue("2026-01-04 CON.md" in names)
        assertEquals(names.size, names.map { it.lowercase() }.toSet().size)
    }

    /** Every file as it is, but not the program's own notes on itself. */
    private fun visible(folder: File) = snapshot(folder).filterKeys { !it.startsWith(".one/") }

    @Test fun aKillBeforeAnyStepIsFinishedByTheNextApply() {
        val photo = byteArrayOf(7, 7, 7)
        val oldRows = mapOf(
            "note" to lines(note("a", "Plan")),
            "photo" to listOf(Tables.photo.toJson(Photo(id = "p", noteId = "a", sha = sha(photo), ext = "jpg", createdAt = base)).toString()),
        )
        val (h1, c1) = send(1, 1, 0, 1, oldRows, listOf("${sha(photo)}.jpg" to photo), notes = 1)
        // A new phone with a file of mine in the way: things are set aside, deleted and moved in.
        val (h2, c2) = send(2, 1, 0, 2, mapOf("note" to lines(note("b", "Other"), note("c", "More"))), notes = 2)

        fun prepared(name: String): File = File(tmp.root, name).apply {
            mkdirs()
            assertIs<Applied.Done>(Folder(this, clock).apply(h1, c1))
            File(this, "data/link.jsonl").writeText("mine")
        }
        val clean = prepared("clean")
        var steps = 0
        assertIs<Applied.Done>(Folder(clean, clock) { steps = it + 1 }.apply(h2, c2))
        val day = clock.dayOf(clock.now())
        assertEquals(sha(photo), shaOf(File(clean, "old/$day/photos/${sha(photo)}.jpg")))
        assertTrue(File(clean, "old/$day/manifest.json").isFile)

        for (cut in 0 until steps) {
            val killed = prepared("killed$cut")
            assertFails { Folder(killed, clock) { if (it == cut) throw IOException("cut off") }.apply(h2, c2) }
            assertIs<Applied.Done>(Folder(killed, clock).apply(h2, c2), "cut before step $cut")
            assertEquals(visible(clean), visible(killed), "cut before step $cut")
        }
    }

    @Test fun aTitleThatOnlyChangesItsCaseKeepsTheFile() {
        val folder = Folder(dir, clock)
        val (h1, c1) = send(1, 1, 0, 1, mapOf("note" to lines(note("n1", "plan"))), notes = 1)
        folder.apply(h1, c1)
        val (h2, c2) = send(1, 2, 1, 2, mapOf("note" to lines(note("n1", "Plan", rev = 2))), notes = 1)
        folder.apply(h2, c2)
        assertEquals(1, File(dir, "notes/2026").list()!!.size)
    }

    @Test fun aManifestOfMineIsNotWrittenOverAndNothingItListsIsDeleted() {
        File(dir, "photos").mkdirs()
        File(dir, "photos/holiday.jpg").writeText("mine")
        val mine = "{\"format\":1,\"app\":\"x\",\"schema\":1,\"madeAt\":0,\"counts\":{},\"files\":{\"photos/holiday.jpg\":\"0\"}}"
        File(dir, "manifest.json").writeText(mine)
        val (h, c) = send(1, 1, 0, 1, mapOf("note" to lines(note("a", "One"))), notes = 1)
        assertIs<Applied.Done>(Folder(dir, clock).apply(h, c))
        assertEquals("mine", File(dir, "photos/holiday.jpg").readText())
        assertEquals(mine, File(dir, "old/${clock.dayOf(clock.now())}/manifest.json").readText())
    }

    @Test fun theAckCarriesTheTimeOfTheCopy() {
        val (h, c) = send(1, 1, 0, 1, mapOf("note" to lines(note("a", "One"))), notes = 1)
        val made = clock.at
        clock.at += 3 * DAY_MS
        assertEquals(made, (Folder(dir, clock).apply(h, c) as Applied.Done).ack.at)
    }

    @Test fun binnedNotesAreReadableInDeletedUntilThirtyDaysPass() {
        clock.at = base + 2 * DAY_MS
        val rows = listOf(
            note("a", "Gone", deletedAt = base + DAY_MS),
            note("b", "Old", deletedAt = base - 31 * DAY_MS),
        )
        val folder = Folder(dir, clock)
        val (h, c) = send(1, 1, 0, 2, mapOf("note" to lines(*rows.toTypedArray())), notes = 2)
        assertIs<Applied.Done>(folder.apply(h, c))

        assertEquals(listOf("2026-01-04 Gone.md"), File(dir, "notes/Deleted").list()!!.toList())
        assertEquals(1, File(dir, "data/note.jsonl").readLines().size)
        assertTrue(folder.has("a"))     // binned on the phone, but it has arrived there
        assertFalse(folder.has("b"))
    }
}

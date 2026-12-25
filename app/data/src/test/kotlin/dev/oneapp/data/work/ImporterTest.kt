package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.Ids
import dev.oneapp.core.MadeUp
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.sync.Book
import dev.oneapp.core.sync.Readable
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.query.SearchBook
import dev.oneapp.core.file
import dev.oneapp.core.keepZip
import dev.oneapp.core.model.*
import dev.oneapp.data.StatusBook
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val JPEG = byteArrayOf(-1, -40, -1, -32, 0, 4, 0, 0)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImporterTest {
    @get:Rule val temp = TemporaryFolder()
    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)

    /** How many photos may still be kept before the app is "killed". */
    private var alive = Int.MAX_VALUE
    private val importer = Importer(store, status) { bytes ->
        if (alive-- <= 0) throw IllegalStateException("killed")
        if (bytes.size < 3 || bytes[0] != JPEG[0] || bytes[1] != JPEG[1]) null else {
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            SavedPhoto(sha, "jpg", 1, 1, bytes.size.toLong())
        }
    }

    @After fun close() = store.db.close()

    private fun zip(vararg entries: Pair<String, Any>): File = temp.newFile("takeout-${temp.root.list()!!.size}.zip").also { file ->
        ZipOutputStream(file.outputStream()).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(if (content is ByteArray) content else content.toString().toByteArray())
                out.closeEntry()
            }
        }
    }

    private fun keep(usec: Long, title: String = "", text: String = "", extra: String = "") =
        """{"createdTimestampUsec": $usec, "userEditedTimestampUsec": $usec, "title": "$title", "textContent": "$text"$extra}"""

    private fun photoRef(name: String, mime: String = "image/jpeg") = ""","attachments": [{"filePath": "$name", "mimetype": "$mime"}]"""

    private fun anchor(body: String): File = temp.newFile("anchor-${temp.root.list()!!.size}.json").apply { writeText("""{"backup_version": 2, $body}""") }

    private fun vault(uid: String, front: String, body: String, path: String = "", origin: String = "app") =
        """{"uid": "$uid", "origin": "$origin", "path": "$path", "text": "---\n${front.replace("\"", "\\\"").replace("\n", "\\n")}\n---\n${body.replace("\n", "\\n")}\n"}"""

    private fun made(): Pair<File, File> = temp.newFile("focusanchor.json").apply { writeBytes(MadeUp.file("focusanchor.json")) } to
        temp.newFile("keep.zip").apply { writeBytes(MadeUp.keepZip()) }

    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt IS NULL"))
    private suspend fun note(title: String) = all(Tables.note).single { it.title == title }
    private suspend fun photosOf(note: Note) = all(Tables.photo).filter { it.noteId == note.id }
    private suspend fun logs() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log ORDER BY rev"))
    private suspend fun counts(): Map<String, Int> = Tables.run { listOf<Table<*>>(note, photo, page, link, project, task, timeEntry, goal, milestone, habit,
        habitDay, habitBreak, topic, finding, findingSource, studySubject) }.associate { it.name to all(it).size }

    // N4.1, 1
    @Test fun bothFilesGiveEachKeepNoteOnceWithItsTagsAndPhoto() = runTest {
        val (backup, takeout) = made()
        val report = importer.run(backup, listOf(takeout), withProjects = false)

        for (title in listOf("Paper samples", "Old printer quote", "Balcony shopping")) assertEquals(1, all(Tables.note).count { it.title == title }, title)
        val paper = note("Paper samples")
        assertEquals("Matte at 170 g looks best.", paper.text.substringBefore("\n\nWas:"))
        assertEquals("keep:1794285000000000", paper.outsideKey)
        assertEquals(Ids.from("keep:1794285000000000"), paper.id)
        assertTrue("area/home" in paper.tags && "Print" in paper.tags, paper.tags.toString())
        assertEquals("jpg", photosOf(paper).single().ext)
        assertEquals(Filing.WAITING, paper.filing)
        assertEquals("- [x] clay pots\n- [ ] soil", note("Balcony shopping").text)
        assertEquals(listOf("keep/archived"), note("Old printer quote").tags)
        assertEquals(1, report.photos)
        assertEquals(all(Tables.note).size, report.notes)
        assertEquals(emptyList(), report.missed)
        assertEquals(1, report.projects)
        assertEquals(2, report.tasks)
        assertTrue(all(Tables.project).isEmpty() && all(Tables.task).isEmpty() && all(Tables.ask).isEmpty())
        assertEquals("Water the herbs", all(Tables.habit).single().title)
        assertEquals(2, all(Tables.habitDay).size)
        assertEquals(TopicState.PAUSED, all(Tables.topic).single().state)
        assertEquals(report, Json.decodeFromString(Report.serializer(), status.get("import")!!.detail!!))
    }

    // N4.1, 2
    @Test fun theSameFilesAgainAddNothing() = runTest {
        val (backup, takeout) = made()
        val first = importer.run(backup, listOf(takeout), withProjects = true)
        val before = counts()
        val lines = logs().size
        val second = importer.run(backup, listOf(takeout), withProjects = true)
        assertEquals(before, counts())
        assertEquals(lines, logs().size)
        assertEquals(first, second)
    }

    // N4.1, 3
    @Test fun aKilledImportRunAgainEndsWithTheSameCounts() = runTest {
        val entries = (1..450).map { n ->
            "Takeout/Keep/n${"$n".padStart(3, '0')}.json" to keep(1_700_000_000_000_000 + n, "Note $n", "text $n", if (n % 100 == 0) photoRef("p$n.jpg") else "")
        } + (100..400 step 100).map { "Takeout/Keep/p$it.jpg" to JPEG + byteArrayOf((it / 100).toByte()) }
        val takeout = zip(*entries.toTypedArray())
        alive = 2   // dies while the second batch keeps its photos
        assertFailsWith<IllegalStateException> { importer.run(null, listOf(takeout), false) }
        assertEquals(200, all(Tables.note).size)
        assertEquals(2, all(Tables.photo).size)
        alive = Int.MAX_VALUE
        val report = importer.run(null, listOf(takeout), false)
        assertEquals(450, all(Tables.note).size)
        assertEquals(4, all(Tables.photo).size)
        assertEquals(450, report.notes)
        assertEquals(4, report.photos)
        assertEquals(listOf("Brought in 200 notes", "Brought in 200 notes", "Brought in 50 notes"), logs().map { it.did })
    }

    // N4.1, 4
    @Test fun aTrashedNoteArrivesTaggedAsSuch() = runTest {
        importer.run(null, listOf(zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "Old", "x", ""","isTrashed": true"""))), false)
        // RO-N3: it arrives in Deleted, not among the notes.
        assertTrue(all(Tables.note).isEmpty())
        assertEquals(listOf("keep/trashed"), store.any(Tables.note, Ids.from("keep:1700000000000000"))!!.tags)
    }

    @Test fun whatDidNotArriveIsListedWithItsReason() = runTest {
        val report = importer.run(null, listOf(zip(
            "Takeout/Keep/gone.json" to keep(1_700_000_000_000_000, "Shelf", "wood", photoRef("shelf.jpg")),
            "Takeout/Keep/empty.json" to keep(1_700_000_001_000_000),
            "Takeout/Keep/voice.json" to keep(1_700_000_002_000_000, "Voice", "", photoRef("voice.3gp", "audio/3gpp")),
            "Takeout/Keep/voice.3gp" to "sound",
            "Takeout/Keep/broken.json" to "{ not json",
            "Takeout/Keep/bad.json" to keep(1_700_000_003_000_000, "Bad", "y", photoRef("bad.jpg")),
            "Takeout/Keep/bad.jpg" to "not a picture")), false)
        assertEquals(setOf(
            Missed("shelf.jpg", "Its photo isn't in the zip."), Missed("keep:1700000001000000", "It's empty."),
            Missed("Voice", "Only photos are kept, not other files."), Missed("Bad", "Only photos are kept, not other files."),
            Missed("broken.json", "The file is damaged.")), report.missed.toSet())
        assertEquals("wood\n\n[missing photo: shelf.jpg]", note("Shelf").text)
        assertEquals(listOf("Bad", "Shelf", "Voice"), all(Tables.note).map { it.title!! }.sorted())
    }

    @Test fun aWrongFileIsNamedAndNothingIsSaved() = runTest {
        val notAnchor = temp.newFile("notes.json").apply { writeText("""{"backup_version": 1}""") }
        val notKeep = zip("readable/a.md" to "hello")
        val report = importer.run(notAnchor, listOf(notKeep), false)
        assertEquals(listOf("notes.json", notKeep.name), report.wrong)
        assertEquals(0, report.notes)
        assertTrue(all(Tables.note).isEmpty())
    }

    @Test fun aDamagedZipIsListedAndTheRestComesIn() = runTest {
        val broken = temp.newFile("broken.zip").apply { writeText("not a zip") }
        val report = importer.run(null, listOf(broken, zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x"))), false)
        assertEquals(listOf(Missed("broken.zip", "The file is damaged.")), report.missed)
        assertEquals(1, report.notes)
        assertEquals(emptyList(), report.wrong)
    }

    @Test fun partsOfOneExportFindEachOthersPhotos() = runTest {
        val report = importer.run(null, listOf(
            zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x", photoRef("a.jpeg"))),
            zip("Takeout/Keep/a.jpg" to JPEG)), false)
        assertEquals(1, report.photos)
        assertEquals(emptyList(), report.wrong)
        assertEquals(1, all(Tables.note).size)
    }

    @Test fun aPhotoNoNoteNamesGetsANoteOfItsOwnOnce() = runTest {
        val takeout = zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x"), "Takeout/Keep/stray.jpg" to JPEG)
        importer.run(null, listOf(takeout), false)
        importer.run(null, listOf(takeout), false)
        assertEquals(2, all(Tables.note).size)
        assertEquals(1, photosOf(note("stray.jpg")).size)
        assertEquals(1, all(Tables.photo).size)
    }

    @Test fun aPhotoNoNoteNamesComesAlsoWhenTheBackupHasAllTheNotes() = runTest {
        val backup = anchor(""""vault_notes": [${vault("keep-1700000000000000", "title: \"A\"", "x", origin = "keep")}]""")
        importer.run(backup, listOf(zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x"), "Takeout/Keep/stray.jpg" to JPEG)), false)
        assertEquals(1, photosOf(note("stray.jpg")).size)
    }

    @Test fun whatUndoTookComesBackWholeWithTheSameFiles() = runTest {
        val backup = anchor(""""projects": [{"id": "p1", "title": "Photo book"}],
            "notes": [{"id": "n1", "title": "Crumb", "body_md": "See https://example.org/a", "project_id": "p1"}]""")
        val takeout = zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x"), "Takeout/Keep/stray.jpg" to JPEG)
        importer.run(backup, listOf(takeout), true)
        val before = counts()
        for (entry in logs().reversed()) store.undo(entry.id)
        assertTrue(all(Tables.note).isEmpty() && all(Tables.photo).isEmpty() && all(Tables.link).isEmpty())
        importer.run(backup, listOf(takeout), true)
        assertEquals(before, counts())
    }

    @Test fun whatWaitsForAYesComesAtOnceWhenThereIsNothingToAsk() = runTest {
        val backup = anchor(""""activity_log": [{"kind": "opened", "at": "2026-11-02T10:00:00.000Z"}]""")
        val report = importer.run(backup, emptyList(), false)
        assertEquals(1, report.notes)
        assertEquals("FocusAnchor activity", all(Tables.note).single().title)
    }

    @Test fun nothingOfTheBackupGoesMissingWithoutAWord() = runTest {
        val backup = anchor(""""vault_notes": [${vault("app-1", "title: \"One\"", "x")}, ${vault("app-1", "title: \"Two\"", "y")}],
            "notes": [{"title": "No id", "body_md": "z"}]""")
        val report = importer.run(backup, emptyList(), false)
        importer.run(backup, emptyList(), false)
        assertEquals(listOf("One", "Two"), all(Tables.note).map { it.title!! }.sorted())
        assertEquals(listOf(Missed("No id", "The file is damaged.")), report.missed)
    }

    @Test fun aKnownNoteGainsOnlyMissingPhotosAndTags() = runTest {
        val backup = anchor(""""vault_notes": [${vault("keep-1700000000000000", "title: \"Mine\"\nkeep_labels:\n  - \"Home\"", "My edited words", origin = "keep")}]""")
        importer.run(backup, emptyList(), false)
        val takeout = zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "Theirs", "Old words",
            photoRef("a.jpg") + ""","labels": [{"name": "Trip"}]"""), "Takeout/Keep/a.jpg" to JPEG)
        importer.run(null, listOf(takeout), false)
        val note = all(Tables.note).single()
        assertEquals("Mine", note.title)
        assertEquals("My edited words", note.text)
        assertEquals(listOf("Home", "Trip"), note.tags)
        assertEquals(1, photosOf(note).size)
        assertEquals("Brought in 1 photo", logs().last().did)
    }

    @Test fun aZipNoteJoinsAnOldAppNoteByTimeAndTitleOnly() = runTest {
        // 2023-11-15T03:43:19 India time is 1699999999 seconds.
        val backup = anchor(""""vault_notes": [${vault("keep-file-abc", "title: \"Soup\"\ncreated: 2023-11-15T03:43:19", "Lentils", origin = "keep")}]""")
        importer.run(backup, listOf(zip(
            "Takeout/Keep/soup.json" to keep(1_699_999_999_500_000, "soup ", "Lentils and lemons"),
            "Takeout/Keep/other.json" to keep(1_699_999_999_700_000, "Salad", "Leaves"))), false)
        assertEquals(listOf("Salad", "Soup"), all(Tables.note).map { it.title!! }.sorted())
        assertEquals("fa:keep-file-abc", note("Soup").outsideKey)
        // And again, the backup not picked this time.
        importer.run(null, listOf(zip("Takeout/Keep/soup.json" to keep(1_699_999_999_500_000, "Soup", "Lentils"))), false)
        assertEquals(2, all(Tables.note).size)
    }

    @Test fun twoNotesOfTheSameMicrosecondStayTwo() = runTest {
        val takeout = zip("Takeout/Keep/a.json" to keep(1_700_000_000_000_000, "A", "x"), "Takeout/Keep/b.json" to keep(1_700_000_000_000_000, "B", "y"))
        importer.run(null, listOf(takeout), false)
        importer.run(null, listOf(takeout), false)
        assertEquals(listOf("A", "B"), all(Tables.note).map { it.title!! }.sorted())
    }

    @Test fun projectsWaitForAYesAndThenBreadcrumbsAreLinked() = runTest {
        val backup = anchor(""""projects": [{"id": "p1", "title": "Photo book", "status": "doing"}], "tasks": [{"id": "t1", "title": "Sort", "project_id": "p1"}],
            "notes": [{"id": "n1", "title": "Breadcrumb · Photo book", "body_md": "14:05 — stopped at page 3", "note_type": "breadcrumb", "project_id": "p1", "created_at": "2026-11-02T10:00:00.000Z"}]""")
        val first = importer.run(backup, emptyList(), false)
        assertEquals(1, first.projects)
        assertEquals(1, first.tasks)
        assertTrue(all(Tables.project).isEmpty() && all(Tables.link).isEmpty())
        val second = importer.run(backup, emptyList(), true)
        assertEquals(0, second.projects)
        val project = all(Tables.project).single()
        assertEquals(ProjectState.ASLEEP, project.state)
        assertEquals("Sort", all(Tables.task).single().text)
        val crumb = note("Breadcrumb · Photo book")
        assertEquals(Filing.BY_ME, crumb.filing)
        assertEquals(project.id, all(Tables.link).single { it.fromId == crumb.id && it.role == LinkRole.IN }.toId)
    }

    @Test fun aLinksPageKeepsWhatTheBackupKnewOfIt() = runTest {
        val backup = anchor(""""vault_notes": [${vault("app-1", "title: \"Read\"", "See https://example.org/a?utm_source=x and https://example.org/b")}],
            "link_previews": [{"url": "https://example.org/a", "title": "Page A", "description": "About A", "excerpt": "It starts here.", "site": "Example"}]""")
        importer.run(backup, emptyList(), false)
        val pages = all(Tables.page).sortedBy { it.url }
        assertEquals(listOf("Page A", null), pages.map { it.title })
        assertEquals("About A\n\nIt starts here.", pages[0].text)
        assertNull(pages[1].text)
        assertEquals(PageState.WAITING, pages[0].state)
        assertEquals(2, all(Tables.link).count { it.role == LinkRole.HAS_PAGE })
    }

    @Test fun appPhotosComeFromTheBackupAndItsOtherFilesAreListed() = runTest {
        val data = java.util.Base64.getEncoder().encodeToString(JPEG)
        val backup = anchor(""""vault_notes": [${vault("app-1", "title: \"Pot\"", "Look\n\n![[_attachments/app/pot.jpg]]")}],
            "attachments": [{"name": "pot.jpg", "data": "$data"}, {"name": "list.pdf", "data": "JVBERg=="}]""")
        val report = importer.run(backup, emptyList(), false)
        assertEquals(1, photosOf(note("Pot")).size)
        assertEquals("Look", note("Pot").text)
        assertEquals(listOf(Missed("list.pdf", "Only photos are kept, not other files.")), report.missed)
    }

    @Test fun anUndoneBatchGoesToTheBinAndComesBackWithTheFiles() = runTest {
        val (backup, takeout) = made()
        importer.run(null, listOf(takeout), false)
        val before = counts()
        store.undo(logs().single().id)
        assertTrue(all(Tables.note).isEmpty() && all(Tables.photo).isEmpty())
        importer.run(null, listOf(takeout), false)
        assertEquals(before, counts())
    }

    private fun five() = zip(
        "Takeout/Keep/live.json" to keep(1_700_000_005_000_000, "Live", "x", ""","labels": [{"name": "Recipes"}, {"name": "Garden"}]"""),
        "Takeout/Keep/old.json" to keep(1_700_000_004_000_000, "Old", "x", ""","isArchived": true"""),
        "Takeout/Keep/pin.json" to keep(1_700_000_003_000_000, "Pin", "x", ""","isPinned": true"""),
        "Takeout/Keep/bin1.json" to keep(1_700_000_002_000_000, "Bin one", "see https://example.org/a", photoRef("b.jpg") + ""","isTrashed": true"""),
        "Takeout/Keep/b.jpg" to JPEG,
        "Takeout/Keep/bin2.json" to keep(1_700_000_001_000_000, "Bin two", "quokka", ""","isTrashed": true"""))

    // RO-N3, 1 and 2
    @Test fun thrownAwayNotesArriveInDeletedAndNothingOfMineComesBack() = runTest {
        val takeout = five()
        val report = importer.run(null, listOf(takeout), false)
        assertEquals(listOf("Live", "Old", "Pin"), all(Tables.note).map { it.title!! }.sorted())
        assertEquals(3, report.notes)
        assertEquals(2, report.thrown)
        assertEquals(true, report.keep)
        assertEquals(0, report.photos)
        assertTrue(all(Tables.photo).isEmpty() && all(Tables.page).isEmpty())
        assertTrue(SearchBook(store.db, clock).find("quokka").isEmpty())
        // Brought back, a thrown-away note has its photo again.
        val runner = ActionRunner(store, listOf(CommonActions()))
        val bin = Ids.from("keep:1700000002000000")
        runner.run(Action.BringBack(Kind.NOTE, bin))
        assertEquals(1, photosOf(note("Bin one")).size)
        clock.forward(minutes = 1)
        runner.run(Action.Delete(Kind.NOTE, bin))
        runner.run(Action.Delete(Kind.NOTE, note("Live").id))
        val before = counts()
        val lines = logs().size
        val again = importer.run(null, listOf(takeout), false)
        assertEquals(before, counts())
        assertEquals(lines, logs().size)
        assertEquals(listOf("Old", "Pin"), all(Tables.note).map { it.title!! }.sorted())
        assertEquals(2, again.thrown)
    }

    @Test fun whatIPinnedOrArchivedMyselfStaysAfterTheSameFileAgain() = runTest {
        val takeout = five()
        importer.run(null, listOf(takeout), false)
        val runner = ActionRunner(store, listOf(NoteActions()))
        runner.run(Action.MarkNotes(listOf(note("Pin").id), pinned = false))
        runner.run(Action.MarkNotes(listOf(note("Old").id), archived = false))
        importer.run(null, listOf(takeout), false)
        assertEquals(emptyList(), note("Pin").tags)
        assertEquals(emptyList(), note("Old").tags)
    }

    // RO-N3, 3: the downloaded text
    @Test fun noKeepMarkShowsInTheDownloadedText() = runTest {
        importer.run(null, listOf(five()), false)
        val notes = all(Tables.note)
        val book = Book(notes, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val texts = notes.map { Readable.noteFile(it, book, clock.zone()) }
        assertTrue(texts.any { "tags: Recipes, Garden" in it })
        assertTrue(texts.none { "keep/" in it })
    }
}

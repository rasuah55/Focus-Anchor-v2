package dev.oneapp.app.phone

import android.Manifest
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.testGraph
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.Good
import dev.oneapp.core.sync.ZipIn
import dev.oneapp.core.today
import dev.oneapp.data.work.StepContext
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The phone's storage behind the document tree, on a folder on disk. Like the real one it adds an ending when the type doesn't fit the name. */
class DiskDocuments : DocumentsProvider() {
    companion object { lateinit var dir: File }

    private fun file(id: String) = if (id == "root") dir else File(dir, id.removePrefix("root/"))
    private fun id(file: File) = if (file == dir) "root" else "root/" + file.relativeTo(dir).invariantSeparatorsPath

    private fun rows(projection: Array<out String>?, files: List<File>): Cursor {
        val columns = projection ?: arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        val cursor = MatrixCursor(columns)
        for (file in files) cursor.addRow(columns.map {
            when (it) {
                Document.COLUMN_DOCUMENT_ID -> id(file)
                Document.COLUMN_DISPLAY_NAME -> file.name
                Document.COLUMN_MIME_TYPE -> if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream"
                else -> null
            }
        }.toTypedArray())
        return cursor
    }

    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf("root_id"))
    override fun queryDocument(documentId: String, projection: Array<out String>?) = rows(projection, listOf(file(documentId)))
    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?) =
        rows(projection, file(parentDocumentId).listFiles().orEmpty().sortedBy { it.name })
    override fun isChildDocument(parentDocumentId: String, documentId: String) = true
    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val dir = file(parentDocumentId)
        var name = displayName
        if (mimeType != Document.MIME_TYPE_DIR) {
            val natural = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "")) ?: "application/octet-stream"
            if (natural != mimeType) name += "." + (MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin")
        }
        val target = File(dir, name)
        if (mimeType == Document.MIME_TYPE_DIR) target.mkdir() else check(target.createNewFile()) { "$name is there already" }
        return id(target)
    }

    override fun deleteDocument(documentId: String) { check(file(documentId).delete()) { "not deleted" } }
    override fun renameDocument(documentId: String, displayName: String): String {
        val target = File(file(documentId).parentFile, displayName)
        check(!target.exists() && file(documentId).renameTo(target)) { "not renamed" }
        return id(target)
    }
}

private const val AUTHORITY = "test.documents"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupFolderTest {
    @get:Rule val temp = TemporaryFolder()

    private val clock = TestClock("2027-01-04T08:12")
    private lateinit var graph: AppGraph
    private lateinit var disk: File
    private val tree: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root")
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun open() {
        disk = temp.newFolder("picked")
        DiskDocuments.dir = disk
        val info = ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS
            writePermission = Manifest.permission.MANAGE_DOCUMENTS
        }
        Robolectric.buildContentProvider(DiskDocuments::class.java).create(info)
        graph = testGraph(clock)
    }

    @After fun close() = graph.db.close()

    private fun names() = disk.walk().filter { it.isFile }.map { it.relativeTo(disk).invariantSeparatorsPath }.toList().sorted()

    private suspend fun write(block: suspend dev.oneapp.data.Store.Tx.() -> Unit) = graph.store.write(By.ME, Action.BackUp) { did = "Set up a test"; block() }

    private suspend fun note(id: String, text: String) = write { put(Tables.note, Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now())) }

    private fun phonePhoto(bytes: ByteArray): String {
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        File(context.filesDir, "photos").apply { mkdirs() }.resolve("$sha.jpg").writeBytes(bytes)
        return sha
    }

    private suspend fun photo(id: String, noteId: String, bytes: ByteArray): String {
        val sha = phonePhoto(bytes)
        write { put(Tables.photo, Photo(id = id, noteId = noteId, sha = sha, ext = "jpg", createdAt = clock.now())) }
        return "photos/$sha.jpg"
    }

    private suspend fun pick() = graph.runner.run(Action.ChangeSetting(Settings.backupFolder.key, Settings.backupFolder.write(tree.toString())))

    private suspend fun nightStep() = graph.noteNight.single { it.name == "backup" }.run(StepContext("2027-01-04", clock.now() + 600_000, true, clock))

    @Test fun aRunWritesTheBackupToTheFolderAndStampsItsStatus() = runBlocking {
        pick()
        note("n1", "Balcony planters")
        val picture = photo("p1", "n1", byteArrayOf(1, 2, 3))

        nightStep()

        assertEquals(listOf("backup-2027-01-04.zip", picture, "readable/notes/2027/2027-01-04 Balcony planters.md"), names())
        ZipIn(File(disk, "backup-2027-01-04.zip")).use {
            assertTrue(Export.check(it, setOf(picture.removePrefix("photos/")), 1) is Good)
        }
        assertEquals(clock.now(), graph.status.get("backup")?.lastOkAt)
    }

    @Test fun aSecondRunReplacesTodaysZipAndATitleThatOnlyChangedItsCaseKeepsOneFile() = runBlocking {
        pick()
        note("n1", "balcony")
        graph.runner.run(Action.BackUp)
        note("n1", "Balcony")

        graph.runner.run(Action.BackUp)

        assertEquals(listOf("backup-2027-01-04.zip", "readable/notes/2027/2027-01-04 Balcony.md"), names())
        assertEquals(true, graph.status.get("backup")?.ok)
    }

    @Test fun withoutAFolderTheNightDoesNothing() = runBlocking {
        nightStep()
        assertNull(graph.status.get("backup"))
    }

    @Test fun aFolderThatIsGoneIsSaidInStatus() = runBlocking {
        pick()
        disk.deleteRecursively()
        assertTrue(runCatching { nightStep() }.isFailure)
        assertEquals(false, graph.status.get("backup")?.ok)
    }

    private suspend fun project() {
        write {
            put(Tables.project, Project(id = "pr", title = "Photo book", stateSince = clock.now(), lastWorkAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
            put(Tables.link, Link(id = "l1", fromKind = Kind.NOTE, fromId = "in", toKind = Kind.PROJECT, toId = "pr", role = LinkRole.IN, createdAt = clock.now()))
        }
        note("in", "Paper for the book")
        note("out", "Balcony planters")
    }

    private fun newFile(name: String): Uri = DocumentsContract.createDocument(
        context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, "root"), "application/zip", name,
    )!!

    @Test fun aProjectsDownloadWritesOnlyItsFiles() = runBlocking {
        project()
        val mine = photo("p1", "in", byteArrayOf(1))
        photo("p2", "out", byteArrayOf(2))
        val name = downloadName("Photo book", clock.today())
        assertEquals("Photo book 2027-01-04.zip", name)

        assertEquals("Saved the file.", graph.download(newFile(name), "pr"))

        ZipIn(File(disk, name)).use { zip ->
            assertEquals(
                listOf("notes/2027/2027-01-04 Paper for the book.md", mine, "projects/Photo book/Photo book.md",
                    "projects/Photo book/decisions.md", "projects/Photo book/findings.md").sorted(),
                zip.paths().sorted(),
            )
            val text = zip.open("projects/Photo book/Photo book.md")!!.readBytes().decodeToString()
            assertTrue("<../../notes/2027/2027-01-04 Paper for the book.md>" in text)
        }
    }

    @Test fun downloadEverythingIsAWholeCopyWithoutBinnedThingsInTheFiles() = runBlocking {
        project()
        val picture = photo("p1", "out", byteArrayOf(2))
        write { put(Tables.note, Note(id = "bin", text = "Thrown away", createdAt = clock.now(), updatedAt = clock.now(), deletedAt = clock.now())) }
        val name = downloadName(null, clock.today())
        assertEquals("Everything 2027-01-04.zip", name)

        assertEquals("Saved the file.", graph.download(newFile(name), null))

        ZipIn(File(disk, name)).use { zip ->
            val checked = Export.check(zip, schema = 1)
            assertTrue(checked is Good, "$checked")
            assertEquals(emptyList(), checked.missingPhotos)
            assertEquals(3, checked.manifest.counts["note"])
            assertTrue(picture in zip.paths())
            assertTrue("notes/2027/2027-01-04 Balcony planters.md" in zip.paths())
            assertTrue(zip.paths().none { "Thrown away" in it })
            assertTrue("projects/Photo book/findings.md" in zip.paths())
        }
    }

    @Test fun aFileThatCanNotBeWrittenWholeIsDeleted() = runBlocking {
        note("n1", "One")
        val uri = newFile("Everything 2027-01-04.zip")
        shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) {
            object : OutputStream() { override fun write(b: Int) = throw IOException("No space left") }
        }
        assertEquals("Couldn't save the file. Nothing on your phone changed.", graph.download(uri, null))
        assertEquals(emptyList(), names())
    }
}

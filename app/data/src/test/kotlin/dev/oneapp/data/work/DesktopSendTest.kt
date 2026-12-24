package dev.oneapp.data.work

import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Ack
import dev.oneapp.core.sync.DeskMail
import dev.oneapp.core.sync.DeskNote
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.batchHead
import dev.oneapp.core.sync.deskZip
import dev.oneapp.core.sync.keyOf
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val PASS = "correct horse battery"

/** GitHub as far as the mailbox goes: one private repository with its release and the files in it. */
class FakeGitHub(private val clock: TestClock) : Interceptor {
    class Asset(val id: Long, val name: String, val bytes: ByteArray, val createdAt: Long)

    val assets = mutableListOf<Asset>()
    var uploads = 0
    /** The number of the upload that fails with 500, counted from 1. */
    var failUpload = 0
    var requests = 0
    private var next = 0L

    fun names() = assets.map { it.name }.sorted()
    fun named(name: String) = assets.single { it.name == name }
    fun add(name: String, bytes: ByteArray, createdAt: Long = clock.now()) {
        assets.removeAll { it.name == name }
        assets += Asset(++next, name, bytes, createdAt)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        requests++
        val path = request.url.encodedPath
        var code = 200
        var body = ByteArray(0)
        when {
            request.url.host == "uploads.github.com" -> {
                uploads++
                if (uploads == failUpload) {
                    code = 500
                } else {
                    val name = request.url.queryParameter("name")!!
                    add(name, Buffer().also { request.body!!.writeTo(it) }.readByteArray())
                    code = 201
                    body = "{}".toByteArray()
                }
            }
            path.endsWith("/repos/me/box") -> body = """{"private": true}""".toByteArray()
            path.endsWith("/releases/tags/mailbox") -> body = """{"id": 7, "upload_url": "https://uploads.github.com/repos/me/box/releases/7/assets{?name,label}"}""".toByteArray()
            path.endsWith("/releases/7/assets") -> body = assets.joinToString(",", "[", "]") {
                """{"id": ${it.id}, "name": "${it.name}", "size": ${it.bytes.size}, "created_at": "${Instant.ofEpochMilli(it.createdAt)}", "state": "uploaded"}"""
            }.toByteArray()
            "/releases/assets/" in path -> {
                val id = path.substringAfterLast('/').toLong()
                val asset = assets.firstOrNull { it.id == id }
                if (asset == null) code = 404
                else if (request.method == "DELETE") { assets.remove(asset); code = 204 }
                else body = asset.bytes
            }
            else -> code = 404
        }
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .body(body.toResponseBody("application/octet-stream".toMediaType())).build()
    }
}

private object NoRest : RestBook {
    override suspend fun until(host: String): Long? = null
    override suspend fun rest(host: String, until: Long) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DesktopSendTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val hub = FakeGitHub(clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(hub).build(), Pacer(NoRest, clock) {})
    private var wifi = true
    private var pass = PASS
    private val keys = object : Keys {
        override fun get(name: KeyName): String? = when (name) {
            KeyName.GITHUB -> "test-token"
            KeyName.DESKTOP_PASSPHRASE -> pass
            else -> null
        }
    }
    private val files by lazy { folder.newFolder("files") }
    private val sync by lazy { DesktopSync(store.db, store, SettingsBook(store), keys, { repo, token -> GitHubBox(http, repo, token) }, clock, files) { wifi } }

    @After fun close() = store.db.close()

    private suspend fun setting(key: String, value: String) {
        store.write(By.ME, Action.ChangeSetting(key, value)) { did = "Changed a setting"; put(Tables.setting, SettingRow(key, value)) }
    }

    private suspend fun setUp() {
        setting(Settings.desktopOn.key, Settings.desktopOn.write(true))
        setting(Settings.desktopRepo.key, Settings.desktopRepo.write("me/box"))
    }

    private suspend fun note(id: String, text: String) {
        store.write(By.ME, Action.EditNote(id, text)) { did = "Saved a note"; put(Tables.note, Note(id = id, text = text, createdAt = clock.now(), updatedAt = clock.now())) }
    }

    private suspend fun photo(noteId: String, sha: String, bytes: ByteArray) {
        File(files, "photos").mkdirs()
        File(files, "photos/$sha.jpg").writeBytes(bytes)
        store.write(By.ME, Action.EditNote(noteId, "")) { did = "Added a photo"; put(Tables.photo, Photo(id = "ph-$sha", noteId = noteId, sha = sha, ext = "jpg", createdAt = clock.now())) }
    }

    private fun key(): ByteArray = keyOf(RowJson.decodeFromString(KeyFile.serializer(), String(hub.named("key.json").bytes)), PASS)!!

    private fun open(name: String) = MailIn(Envelope.open(key(), hub.named(name).bytes))

    private fun mail(mail: DeskMail, name: String = "d-1.bin") = hub.add(name, Envelope.seal(key(), deskZip(mail, emptyList())))

    private fun batches() = hub.names().filter { it.startsWith("p-") }

    private suspend fun counter(id: String) = store.db.counter().value(id) ?: 0

    private suspend fun ack(name: String, at: Long = clock.now()) {
        val head = batchHead(open(name))
        mail(DeskMail(ack = Ack(head.phone, head.seq, head.upTo, at)), "d-ack-${head.seq}.bin")
    }

    @Test fun threeNotesAndAPhotoGoUpEncrypted() = runBlocking {
        setUp()
        note("a", "buy basil seeds"); note("b", "call the plumber"); note("c", "idea about maps")
        photo("a", "cafe", byteArrayOf(1, 2, 3, 4, 5))
        assertEquals("Sent. Your desktop takes it from here.", sync.run())
        assertEquals(listOf("p-00000001-1.bin"), batches())
        val raw = String(hub.named("p-00000001-1.bin").bytes, Charsets.ISO_8859_1)
        listOf("basil", "plumber", "idea about maps").forEach { assertFalse(it in raw, "readable: $it") }
        val copy = open("p-00000001-1.bin")
        val rows = Export.rows(copy, "note").map { RowJson.decodeFromString(Note.serializer(), it).text }.toList()
        assertEquals(setOf("buy basil seeds", "call the plumber", "idea about maps"), rows.toSet())
        assertEquals(listOf<Byte>(1, 2, 3, 4, 5), copy.open("photos/cafe.jpg")!!.readBytes().toList())
        val head = batchHead(copy)
        assertEquals(3, head.notes)
        assertEquals(0L, head.from)
        assertEquals(counter("desktop.sent"), head.upTo)
        assertTrue(File(files, "outbox").listFiles()!!.none { it.name.endsWith(".bin") })
    }

    @Test fun anAcknowledgedBatchIsDeletedAndConfirmed() = runBlocking {
        setUp(); note("a", "one")
        sync.run()
        val upTo = batchHead(open("p-00000001-1.bin")).upTo
        clock.set("2027-01-05T07:30")
        ack("p-00000001-1.bin", at = LocalDateTime.parse("2027-01-02T09:00").atZone(clock.zone()).toInstant().toEpochMilli())
        assertEquals("Nothing new to send.", sync.run())
        assertEquals(listOf("key.json"), hub.names())
        assertEquals(upTo, counter("desktop.confirmed"))
        // N2.7: the time of the copy, not of reading the answer.
        assertEquals(LocalDateTime.parse("2027-01-02T09:00").atZone(clock.zone()).toInstant().toEpochMilli(), StatusBook(store.db, clock).get("desktop")!!.lastOkAt)
    }

    @Test fun nothingNewUploadsNothingAndAPhotoGoesOnce() = runBlocking {
        setUp(); note("a", "one"); photo("a", "cafe", byteArrayOf(1))
        sync.run()
        val after = hub.uploads
        assertEquals("Nothing new to send.", sync.run())
        assertEquals(after, hub.uploads)
        note("b", "two")
        sync.run()
        assertEquals(null, open("p-00000002-1.bin").open("photos/cafe.jpg"))
    }

    @Test fun aComputerThatIsOffForAMonthGetsEverythingAgain() = runBlocking {
        setUp(); note("a", "one"); note("b", "two"); photo("a", "cafe", byteArrayOf(9))
        sync.run()
        clock.forward(days = 31)
        note("c", "three")
        assertEquals("Your desktop hasn't taken the last copy yet.", sync.run())
        assertEquals(emptyList(), batches())
        val after = hub.uploads
        repeat(3) { assertEquals("Your desktop hasn't taken the last copy yet.", sync.run()) }
        assertEquals(after, hub.uploads)

        mail(DeskMail(hello = true))
        assertEquals("Sent. Your desktop takes it from here.", sync.run())
        val copy = open(batches().single())
        assertEquals(0L, batchHead(copy).from)
        assertEquals(setOf("a", "b", "c"), Export.rows(copy, "note").map { RowJson.decodeFromString(Note.serializer(), it).id }.toSet())
        assertTrue(copy.open("photos/cafe.jpg") != null)
        assertFalse("d-1.bin" in hub.names())
    }

    @Test fun aNoteFromTheDesktopStaysUntilItIsSaved() = runBlocking {
        setUp(); note("a", "one")
        sync.run()
        mail(DeskMail(note = DeskNote("sha1", "from the desk")), "d-note.bin")
        clock.forward(days = 40)
        sync.run()
        assertTrue("d-note.bin" in hub.names())
    }

    @Test fun aSendThatBrokeOffGoesUpAgain() = runBlocking {
        setUp(); note("a", "one")
        hub.failUpload = 2                              // 1 is key.json
        assertEquals("GitHub answered with an error (500).", sync.run())
        assertEquals(0L, counter("desktop.sent"))
        assertEquals("GitHub answered with an error (500).", StatusBook(store.db, clock).get("deskSend")!!.detail)
        assertEquals("Sent. Your desktop takes it from here.", sync.run())
        assertEquals(listOf("p-00000002-1.bin"), batches())
        assertEquals(0L, batchHead(open("p-00000002-1.bin")).from)
        assertTrue(StatusBook(store.db, clock).get("deskSend")!!.ok)
    }

    @Test fun halfABatchIsDroppedButAnotherPhonesFilesStay() = runBlocking {
        setUp(); note("a", "one")
        sync.run()
        // This phone's send 2 broke off after one part; send 50 is another phone's.
        store.db.counter().set("deskSeq", 2)
        hub.add("p-00000002-1.bin", byteArrayOf(1))
        hub.add("p-00000050-1.bin", byteArrayOf(1))
        note("b", "two")
        sync.run()
        assertEquals(listOf("p-00000001-1.bin", "p-00000003-1.bin", "p-00000050-1.bin"), batches())
    }

    @Test fun filesThatVanishedAreSentAgainWithTheirPhotos() = runBlocking {
        setUp(); note("a", "one"); photo("a", "cafe", byteArrayOf(1))
        sync.run()
        hub.assets.removeAll { it.name.startsWith("p-") }
        sync.run()
        val copy = open("p-00000002-1.bin")
        assertEquals(0L, batchHead(copy).from)
        assertTrue(copy.open("photos/cafe.jpg") != null)
    }

    @Test fun tenWaitingFilesStopTheSending() = runBlocking {
        setUp()
        repeat(10) { note("n$it", "note $it"); assertEquals("Sent. Your desktop takes it from here.", sync.run()) }
        note("late", "late")
        assertEquals("Your desktop hasn't taken the last copy yet.", sync.run())
        assertEquals(10, batches().size)
    }

    @Test fun sendingWaitsForWifiReceivingDoesNot() = runBlocking {
        setUp(); note("a", "one")
        sync.run()
        ack("p-00000001-1.bin")
        note("b", "two")
        wifi = false
        assertEquals("Waiting for Wi-Fi.", sync.run())
        assertEquals(listOf("key.json"), hub.names())
        setting(Settings.wifiOnly.key, Settings.wifiOnly.write(false))
        assertEquals("Sent. Your desktop takes it from here.", sync.run())
    }

    @Test fun aWrongPassphraseSaysSoAndSendsNothing() = runBlocking {
        setUp(); note("a", "one")
        sync.run()
        note("b", "two")
        pass = "something else"
        val before = hub.uploads
        assertEquals("The passphrase doesn't match the one your desktop uses.", sync.run())
        assertEquals(before, hub.uploads)
    }

    @Test fun nothingLeavesThePhoneWhileTheCopyIsOff() = runBlocking {
        setting(Settings.desktopRepo.key, Settings.desktopRepo.write("me/box")); note("a", "one")
        assertEquals("", sync.run())
        assertEquals(0, hub.requests)
    }
}

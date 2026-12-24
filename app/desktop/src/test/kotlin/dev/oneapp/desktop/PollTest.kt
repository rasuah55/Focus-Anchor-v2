package dev.oneapp.desktop

import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Tables
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.sync.BatchHead
import dev.oneapp.core.sync.DeskMail
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.deskMail
import dev.oneapp.core.sync.keyOf
import dev.oneapp.core.sync.makeKey
import dev.oneapp.core.sync.parts
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.UnknownHostException
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PASS = "correct horse battery"

/** GitHub as far as the mailbox goes: one private repository with its release and the files in it. */
private class Hub : Interceptor {
    class Asset(val id: Long, val name: String, val bytes: ByteArray)

    val assets = mutableListOf<Asset>()
    var offline = false
    var deletes = 0
    var downloads = 0
    private var next = 0L

    fun add(name: String, bytes: ByteArray) {
        assets.removeAll { it.name == name }
        assets += Asset(++next, name, bytes)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        if (offline) throw UnknownHostException("No internet in this test")
        val request = chain.request()
        val path = request.url.encodedPath
        var code = 200
        var body = ByteArray(0)
        if (request.method == "DELETE") deletes++
        when {
            request.url.host == "uploads.github.com" -> {
                add(request.url.queryParameter("name")!!, Buffer().also { request.body!!.writeTo(it) }.readByteArray())
                code = 201
                body = "{}".toByteArray()
            }
            path.endsWith("/repos/me/box") -> body = """{"private": true}""".toByteArray()
            path.endsWith("/releases/tags/mailbox") -> body = """{"id": 7, "upload_url": "https://uploads.github.com/repos/me/box/releases/7/assets{?name,label}"}""".toByteArray()
            path.endsWith("/releases/7/assets") -> body = assets.joinToString(",", "[", "]") {
                """{"id": ${it.id}, "name": "${it.name}", "size": ${it.bytes.size}, "created_at": "2027-01-01T00:00:00Z", "state": "uploaded"}"""
            }.toByteArray()
            "/releases/assets/" in path -> {
                downloads++
                body = assets.first { it.id == path.substringAfterLast('/').toLong() }.bytes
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

class PollTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = TestClock()
    private val hub = Hub()
    private val key by lazy {
        val file = makeKey(PASS)
        hub.add("key.json", RowJson.encodeToString(KeyFile.serializer(), file).toByteArray())
        keyOf(file, PASS)!!
    }
    private val dir by lazy { tmp.newFolder("Folder") }
    private val input by lazy { tmp.newFolder("Put new notes here") }
    private val folder by lazy { Folder(dir, clock) }
    private val poll by lazy {
        val http = Http(OkHttpClient.Builder().addInterceptor(hub).build(), Pacer(NoRest, clock) {})
        Poll(GitHubBox(http, "me/box", "test-token"), PASS, folder, Inbox(input, clock), clock)
    }

    private fun send(seq: Long, from: Long, upTo: Long, ids: List<String>, phone: Long = 1) {
        val lines = ids.map { Tables.note.toJson(Note(id = it, text = "body of $it", createdAt = clock.now(), updatedAt = clock.now(), rev = upTo)).toString() }
        val head = BatchHead(phone = phone, seq = seq, from = from, upTo = upTo, at = clock.now(), notes = ids.size, schema = COPY_SCHEMA)
        parts(head, mapOf("note" to lines), emptyList()).forEachIndexed { i, zip -> hub.add("p-%08d-%d.bin".format(seq, i + 1), Envelope.seal(key, zip)) }
    }

    private fun mails(): List<DeskMail> = hub.assets.filter { it.name.startsWith("d-") }.map { deskMail(MailIn(Envelope.open(key, it.bytes))) }
    private fun notesUp() = mails().mapNotNull { it.note }
    private fun acks() = mails().mapNotNull { it.ack }

    private fun round() = runBlocking { poll.once() }

    @Test fun aPhoneBatchAndAnInboxFileMakeTheRound() {
        key
        File(input, "Seeds.txt").writeText("buy basil")
        send(1, 0, 5, listOf("a", "b"))
        assertNull(round().fault)
        assertTrue(folder.has("a"))
        assertEquals(listOf(5L), acks().map { it.upTo })
        assertEquals(1, mails().count { it.hello })
        assertEquals(emptyList(), notesUp())                    // a file is taken only once it stood still

        clock.forward(minutes = 5)
        round()
        val note = notesUp().single()
        assertEquals("Seeds\n\nbuy basil", note.text)

        send(2, 5, 9, listOf(Ids.from("desk|${note.sha}")))
        clock.forward(minutes = 5)
        round()
        assertTrue(File(input, "Sent/Seeds.txt").isFile)
        assertEquals(0, hub.deletes)
    }

    @Test fun nothingGoesUpTwiceAndAHeldSendIsNotFetchedAgain() {
        key
        File(input, "Seeds.txt").writeText("buy basil")
        send(1, 0, 5, listOf("a"))
        round()
        clock.forward(minutes = 5)
        round()
        val files = hub.assets.map { it.id }
        clock.forward(minutes = 5)
        val before = hub.downloads
        round()
        assertEquals(files, hub.assets.map { it.id })
        assertEquals(before + 1, hub.downloads)                 // only key.json

        clock.forward(days = 1)
        hub.assets.removeAll { it.name.startsWith("d-") && deskMail(MailIn(Envelope.open(key, it.bytes))).hello }
        round()
        assertEquals(1, mails().count { it.hello })
    }

    @Test fun aSendWithAPartMissingWaitsAndALaterOneStillGoesIn() {
        key
        send(1, 0, 3, listOf("a"))
        round()
        val head = BatchHead(phone = 1, seq = 2, part = 1, parts = 2, from = 3, upTo = 6, at = clock.now(), notes = 1, schema = COPY_SCHEMA)
        hub.add("p-00000002-1.bin", Envelope.seal(key, parts(head.copy(parts = 1), emptyMap(), emptyList()).single()))
        hub.add("p-00000002-1.bin", Envelope.seal(key, byteArrayOf(1, 2, 3)))       // half a file
        send(3, 3, 7, listOf("c"))
        assertNull(round().fault)
        assertTrue(folder.has("c"))
        assertTrue(acks().any { it.seq == 3L })
    }

    @Test fun aSmallerNewPhoneAsksAndIsFollowedOnlyOnMyWord() {
        key
        send(1, 0, 3, listOf("a", "b", "c", "d"))
        round()
        send(2, 0, 2, listOf("x"), phone = 2)
        assertEquals(Applied.Ask(1, 4), round().ask)
        assertTrue(folder.has("a"))
        assertTrue(acks().none { it.phone == 2L })
        runBlocking { poll.once(useNewPhone = true) }
        assertTrue(folder.has("x"))
        assertTrue(acks().any { it.phone == 2L })
    }

    @Test fun looksEveryFiveMinutesAndEveryThirtyAfterAQuietDay() {
        key
        assertEquals(5 * 60_000L, poll.next())
        clock.forward(hours = 23, minutes = 59)
        assertEquals(5 * 60_000L, poll.next())
        clock.forward(minutes = 1)
        assertEquals(30 * 60_000L, poll.next())
        send(1, 0, 3, listOf("a"))
        round()
        assertEquals(5 * 60_000L, poll.next())
    }

    @Test fun withoutInternetItSaysSoAndWithAnotherPassphraseTouchesNothing() {
        key
        poll
        hub.offline = true
        assertEquals("No connection.", round().fault)
        hub.offline = false
        hub.assets.clear()
        hub.add("key.json", RowJson.encodeToString(KeyFile.serializer(), makeKey("another one")).toByteArray())
        val fault = round().fault
        assertNotNull(fault)
        assertEquals("The passphrase doesn't match the one your desktop uses.", fault)
        assertEquals(listOf("key.json"), hub.assets.map { it.name })
    }
}

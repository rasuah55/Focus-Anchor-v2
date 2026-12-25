package dev.oneapp.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.mail.Mail
import dev.oneapp.core.mail.MailBox
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.report.ReportFacts
import dev.oneapp.core.report.report
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.FolderIn
import dev.oneapp.core.sync.FolderOut
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.keyOf
import dev.oneapp.data.work.BackupJob
import dev.oneapp.data.work.DesktopSync
import dev.oneapp.data.work.FakeGitHub
import dev.oneapp.data.work.Folder
import dev.oneapp.data.work.MailStep
import dev.oneapp.data.work.StepContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.mail.AuthenticationFailedException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What every made-up key starts with. No byte the app keeps may hold it. */
private const val SECRET = "SECRET-9f3k"

/** A word of a note, to show that a place which is searched is searched in earnest. */
private const val PLAIN = "plain-marker-7q"

private fun keyText(name: KeyName) = "$SECRET-${name.name}"

/**
 * C3.4, 2: with every key set, everything that sends or writes runs, against services that say the keys back to it, and then
 * every file, the backup zip, the readable copy, the desktop batch, the log, Android's log and the report are read for them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NoKeysInFilesTest {
    @get:Rule val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val clock = TestClock("2027-01-04T07:30")
    private val store = Store(Room.databaseBuilder(context, AppDatabase::class.java, "keys-test.db").build(), clock)
    private val status = StatusBook(store.db, clock)
    private val settings = SettingsBook(store)
    private val read = mutableSetOf<KeyName>()
    private val keys = object : Keys { override fun get(name: KeyName) = keyText(name).also { read += name } }
    private val net = FakeNet()
    private val hub = FakeGitHub(clock)
    private val sent = mutableListOf<Request>()
    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val request = chain.request()
        sent += request
        val mailbox = request.url.host == "uploads.github.com" || request.url.encodedPath.startsWith("/repos/me/box")
        if (mailbox) hub.intercept(chain) else net.intercept(chain)
    }).build()
    private val http = Http(client, Pacer(RestStore(status), clock) {})
    private val money = MoneyBook(store, settings, Rates(http))

    @After fun close() = store.db.close()

    /** A refusal that says every key back, as services do with the one they were given. */
    private val echo = "Incorrect API key provided: " + KeyName.entries.joinToString(" ", transform = ::keyText)

    private fun refuse(code: Int) {
        for (part in listOf("openrouter.ai", "api.exa.ai", "api.tavily.com", "api.search.brave.com", "api.deepseek.com", "api.github.com")) net.on(part, echo, code = code)
    }

    private suspend fun ai() {
        net.on("endpoints/zdr", buildJsonObject {
            putJsonArray("data") {
                repeat(40) { i ->
                    addJsonObject {
                        put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p$i"); put("tag", "p$i/fp8"); put("status", 0)
                        put("context_length", 64_000); putJsonArray("supported_parameters") { add("structured_outputs") }
                        putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
                    }
                }
            }
        }.toString())
        val desk = AiDesk(http, keys, money, settings, store, File(context.filesDir, "ai"), { true })
        for (code in listOf(500, 401)) {
            net.on("chat/completions", echo, code = code)
            for (job in Jobs.all) desk.ask(job, "LINE\n$PLAIN", group = job.id)
        }
        desk.dayLine("2027-01-04")
    }

    private suspend fun searches() {
        val desk = SearchDesk(http, keys, SearchMeterStore(store, settings, money, status, keys), SearchMemoryStore(status), clock)
        for (code in listOf(401, 500)) {
            refuse(code)
            desk.newRun()
            for (place in Place.entries) desk.look(PlanQuery("kiln prices $code ${place.name}", place), 0L)
        }
        for (name in KeyName.entries) assertTrue(SECRET !in KeyTest(http, keys).testKey(name), "what Test it says about ${name.name}")
    }

    private suspend fun mail() {
        var fault: Exception? = AuthenticationFailedException("LOGIN failed: ${keyText(KeyName.MAIL_PASSWORD)}")
        var typed = "1"
        val letter = ("From: The Browser <a@browser.com>\r\nSubject: Monday\r\nMessage-ID: <1@x>\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "\r\n<h2>Gold rises</h2><p>A short note about Monday.</p>").toByteArray()
        val box = object : MailBox {
            override fun folders() = listOf("INBOX")
            override fun validity(folder: String) = 1L
            override fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long) = listOf(Mail(1, letter)).filter { it.uid > uid }
        }
        val desk = AiDesk(http, keys, money, settings, store, File(context.filesDir, "ai"), { true })
        val step = MailStep(store, status, keys, desk, { typed }) { address, password ->
            assertEquals(keyText(KeyName.MAIL_ADDRESS) to keyText(KeyName.MAIL_PASSWORD), address to password)
            fault?.let { throw it }
            box
        }
        // As the night does it: what a step throws goes into the run's record.
        suspend fun night(day: String) = RunBook(store.db, clock, status).run(RunKind.NIGHT, day = day) {
            step("mail", minutes = 5) { step.run(StepContext(day, clock.now() + 3_600_000, true, clock)) }
        }
        night("2027-01-01")
        typed = "2"
        fault = IOException("Command failed: LOGIN ${keyText(KeyName.MAIL_ADDRESS)} ${keyText(KeyName.MAIL_PASSWORD)}")
        assertTrue(night("2027-01-02").error != null, "the second night failed")
        fault = null
        night("2027-01-03")
    }

    private suspend fun setting(key: String, value: String) =
        store.write(By.ME, Action.ChangeSetting(key, value)) { did = "Changed a setting"; put(Tables.setting, SettingRow(key, value)) }

    private suspend fun desktop() {
        setting(Settings.desktopOn.key, Settings.desktopOn.write(true))
        setting(Settings.desktopRepo.key, Settings.desktopRepo.write("me/box"))
        val sync = DesktopSync(store.db, store, settings, keys, { repo, token -> GitHubBox(http, repo, token) }, clock, context.filesDir) { true }
        hub.failUpload = 1
        sync.run()
        sync.run()
        assertTrue(hub.names().any { it.startsWith("p-") }, "a batch went up: ${hub.names()}")
    }

    private fun backup(): File {
        val dir = temp.newFolder("picked")
        val folder = object : Folder {
            override fun file(path: String, write: (java.io.OutputStream) -> Unit) = FolderOut(dir).file(path, write)
            override fun paths() = FolderIn(dir).paths()
            override fun open(path: String) = FolderIn(dir).open(path)
            override fun rename(from: String, to: String) { check(File(dir, from).renameTo(File(dir, to))) }
            override fun delete(path: String) { File(dir, path).delete() }
        }
        runBlocking { BackupJob(store.db, store, { folder }, { null }, "0.1.0", File(context.filesDir, "backup-index.json")).run() }
        return dir
    }

    /** The bytes of a file, and of everything inside it when it is a zip. */
    private fun contents(name: String, bytes: ByteArray): List<Pair<String, String>> {
        val inside = if (bytes.size < 2 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) emptyList() else {
            val zip = ZipInputStream(ByteArrayInputStream(bytes))
            generateSequence { zip.nextEntry }.flatMap { contents("$name!${it.name}", zip.readBytes()) }.toList()
        }
        return inside + (name to String(bytes, Charsets.ISO_8859_1))
    }

    private fun filesUnder(dir: File) = dir.walk().filter { it.isFile }.flatMap { contents(it.path, it.readBytes()) }.toList()

    @Test fun noKeyIsInAnyFileCopyLogOrReport() = runBlocking {
        store.write(By.ME, Action.AddNote("A note with $PLAIN")) {
            did = "Added a note"
            put(Tables.note, Note(id = "n", text = "A note with $PLAIN", createdAt = clock.now(), updatedAt = clock.now()))
        }
        ai()
        searches()
        mail()
        desktop()
        fault(status, IOException(echo))
        CrashFile(File(context.filesDir, "crash.txt")).write(IllegalStateException(echo))
        val picked = backup()

        assertEquals(KeyName.entries.toSet(), read, "a key that nothing here sends: run its sender in this test")

        val statuses = status.all().first()
        val said = report(ReportFacts(clock.now(), "0.1.0", 1, 1, "a phone", "15", null, statuses), clock.zone())
        val key = keyOf(RowJson.decodeFromString(KeyFile.serializer(), String(hub.named("key.json").bytes)), keyText(KeyName.DESKTOP_PASSPHRASE))!!
        val batches = hub.names().filter { it.startsWith("p-") }.flatMap { contents("batch $it", Envelope.open(key, hub.named(it).bytes)) }
        // The database, its journal, the AI's files, the outbox: everything the app has put on the phone.
        val phone = filesUnder(context.filesDir.parentFile!!) + filesUnder(context.noBackupFilesDir) + filesUnder(context.getDatabasePath("keys-test.db").parentFile!!)
        val copies = filesUnder(picked)
        val uploaded = hub.names().flatMap { contents("mailbox $it", hub.named(it).bytes) }
        val logged = ShadowLog.getLogs().map { "logcat ${it.tag}" to "${it.msg} ${it.throwable?.message.orEmpty()}" }

        // The places are searched in earnest: the note's word is found in each that should hold it.
        assertTrue(phone.any { PLAIN in it.second }, "the database wasn't read")
        assertTrue(copies.any { ".zip!" in it.first && PLAIN in it.second }, "the zip wasn't read")
        assertTrue(copies.any { "readable" in it.first && PLAIN in it.second }, "the readable copy wasn't read")
        assertTrue(batches.any { PLAIN in it.second }, "the batch wasn't read")

        val found = (phone + copies + batches + uploaded + logged + ("report" to said)).filter { SECRET in it.second }.map { it.first }
        assertTrue(found.isEmpty(), "a key is in: $found")
    }

    /** "What leaves this phone": a key goes to its own service and to no other, in the address, a header or the body. */
    @Test fun aKeyGoesOnlyToItsOwnService() = runBlocking {
        ai()
        searches()
        desktop()
        val hosts = mapOf(
            KeyName.OPENROUTER to setOf("openrouter.ai"), KeyName.EXA to setOf("api.exa.ai"), KeyName.TAVILY to setOf("api.tavily.com"),
            KeyName.BRAVE to setOf("api.search.brave.com"), KeyName.DEEPSEEK to setOf("api.deepseek.com"), KeyName.GITHUB to setOf("api.github.com", "uploads.github.com"),
            KeyName.GITHUB_READ to setOf("api.github.com"), KeyName.MAIL_ADDRESS to emptySet(), KeyName.MAIL_PASSWORD to emptySet(),
            KeyName.DESKTOP_PASSPHRASE to emptySet(),
        )
        assertEquals(KeyName.entries.toSet(), hosts.keys, "a new key: say which service may have it")
        val seen = mutableSetOf<KeyName>()
        for (request in sent) {
            val body = Buffer().also { request.body?.writeTo(it) }.readByteString().string(Charsets.ISO_8859_1)
            // Headers printed as a whole hide the ones that carry a key.
            val all = "${request.url} ${request.headers.joinToString { it.second }} $body"
            // GITHUB is the start of GITHUB_READ, so a name counts only when nothing follows it.
            for (name in KeyName.entries) if (Regex("${keyText(name)}(?![A-Z_])").containsMatchIn(all)) {
                assertTrue(request.url.host in hosts.getValue(name), "${name.name} was sent to ${request.url.host}")
                seen += name
            }
        }
        assertEquals(hosts.filterValues { it.isNotEmpty() }.keys, seen, "every key that goes out was seen going")
    }
}

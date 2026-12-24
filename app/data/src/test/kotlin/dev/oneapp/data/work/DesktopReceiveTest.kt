package dev.oneapp.data.work

import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.DeskMail
import dev.oneapp.core.sync.DeskNote
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.Export
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.deskZip
import dev.oneapp.core.sync.keyOf
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CantDo
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.DesktopActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val PASS = "correct horse battery"

private object Never : RestBook {
    override suspend fun until(host: String): Long? = null
    override suspend fun rest(host: String, until: Long) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DesktopReceiveTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val hub = FakeGitHub(clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(hub).build(), Pacer(Never, clock) {})
    private val keys = object : Keys {
        override fun get(name: KeyName): String? = when (name) {
            KeyName.GITHUB -> "test-token"
            KeyName.DESKTOP_PASSPHRASE -> PASS
            else -> null
        }
    }
    private val runner: ActionRunner = ActionRunner(store, listOf(CommonActions(), NoteActions(), DesktopActions { sync }))
    private var badPhoto = false
    private val inbox = DeskInbox(runner) { if (badPhoto) throw CantDo("Couldn't read that photo. The rest is saved.") else "cafe.png" }
    private val sync: DesktopSync by lazy {
        DesktopSync(store.db, store, SettingsBook(store), keys, { repo, token -> GitHubBox(http, repo, token, clock = clock) }, clock,
            folder.newFolder("files"), inbox) { true }
    }

    @After fun close() = store.db.close()

    private suspend fun setUp() {
        listOf(Settings.desktopOn.key to Settings.desktopOn.write(true), Settings.desktopRepo.key to Settings.desktopRepo.write("me/box")).forEach { (key, value) ->
            runner.run(Action.ChangeSetting(key, value))
        }
        sync.run()                                      // makes key.json
    }

    private fun key(): ByteArray = keyOf(RowJson.decodeFromString(KeyFile.serializer(), String(hub.named("key.json").bytes)), PASS)!!

    private fun mail(note: DeskNote, name: String = "d-1.bin", photos: List<Pair<String, ByteArray>> = emptyList(), createdAt: Long = clock.now()) =
        hub.add(name, Envelope.seal(key(), deskZip(DeskMail(note = note), photos)), createdAt)

    private suspend fun notes() = store.db.daoOf(Tables.note).many(androidx.room.RoomRawQuery("SELECT * FROM note"))

    private fun waiting() = hub.names().filter { it.startsWith("d-") }

    private val seeds = DeskNote("abc", "Seeds\n\nbuy basil")

    @Test fun aFileOfTheDesktopBecomesANote() = runBlocking {
        setUp()
        mail(seeds)
        sync.run()
        val note = notes().single()
        assertEquals("Seeds\n\nbuy basil", note.text)
        assertEquals(NoteOrigin.DESKTOP, note.origin)
        assertEquals(Ids.from("desk|abc"), note.id)
        assertEquals("desk:abc", note.outsideKey)
        assertEquals(emptyList(), waiting())
        // The desktop looks for the id in the phone's notes to know that the file has arrived.
        val sent = hub.names().filter { it.startsWith("p-") }.flatMap { name ->
            Export.rows(MailIn(Envelope.open(key(), hub.named(name).bytes)), "note").map { RowJson.decodeFromString(Note.serializer(), it).id }.toList()
        }
        assertTrue(note.id in sent)
    }

    @Test fun theLogSaysItAndUndoBinsTheNote() = runBlocking<Unit> {
        setUp()
        mail(seeds)
        sync.run()
        val line = store.db.daoOf(Tables.log).many(androidx.room.RoomRawQuery("SELECT * FROM log WHERE did = 'Saved a note'")).single()
        assertEquals("From your desktop", line.why)
        runner.run(Action.UndoEntry(line.id))
        assertNotNull(notes().single().deletedAt)
    }

    @Test fun theSameFileTwiceGivesOneNote() = runBlocking {
        setUp()
        mail(seeds)
        sync.run()
        mail(seeds, "d-2.bin")
        sync.run()
        assertEquals(1, notes().size)
        assertEquals(emptyList(), waiting())
    }

    @Test fun aNoteUnreadForFortyDaysIsStillSaved() = runBlocking {
        setUp()
        runner.run(Action.AddNote("mine"))
        sync.run()                                      // a p- file that nobody takes
        mail(seeds)
        clock.forward(days = 40)
        sync.run()
        assertEquals(setOf("mine", "Seeds\n\nbuy basil"), notes().map { it.text }.toSet())
        assertEquals(emptyList(), waiting())
    }

    @Test fun aPictureBecomesANoteWithThePhoto() = runBlocking {
        setUp()
        mail(DeskNote("pic", "leaf", "leaf.png"), photos = listOf("leaf.png" to byteArrayOf(1, 2)))
        sync.run()
        val photo = store.db.daoOf(Tables.photo).many(androidx.room.RoomRawQuery("SELECT * FROM photo")).single()
        assertEquals(Ids.from("desk|pic"), photo.noteId)
        assertEquals("cafe" to "png", photo.sha to photo.ext)
    }

    @Test fun aPictureThatCantBeReadStaysAndTheRestGoesOn() = runBlocking {
        setUp()
        badPhoto = true
        mail(DeskNote("pic", "leaf", "leaf.png"), "d-1.bin", listOf("leaf.png" to byteArrayOf(1)))
        mail(seeds, "d-2.bin")
        runner.run(Action.AddNote("mine"))
        assertEquals("Sent. Your desktop takes it from here.", sync.run())
        assertEquals(listOf("d-1.bin"), waiting())
        assertEquals(setOf("mine", "Seeds\n\nbuy basil"), notes().map { it.text }.toSet())
    }

    @Test fun sendNowAnswersWithItsSentenceAndIsNotLogged() = runBlocking {
        setUp()
        runner.run(Action.AddNote("mine"))
        val logged = store.db.daoOf(Tables.log).many(androidx.room.RoomRawQuery("SELECT * FROM log")).size
        val outcome = runner.run(Action.SendToDesktop)
        assertEquals("Sent. Your desktop takes it from here.", outcome.line)
        assertEquals(null, outcome.logId)
        assertEquals(logged, store.db.daoOf(Tables.log).many(androidx.room.RoomRawQuery("SELECT * FROM log")).size)
        assertEquals("Nothing new to send.", runner.run(Action.SendToDesktop).line)
    }
}

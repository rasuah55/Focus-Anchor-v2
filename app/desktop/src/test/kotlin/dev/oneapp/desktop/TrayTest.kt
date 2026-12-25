package dev.oneapp.desktop

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.sync.BatchHead
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.batchHead
import dev.oneapp.core.sync.parts
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The tray's words, the program's looks against a pretended mailbox, and the lock. */
class TrayTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = TestClock("2027-01-04T09:00")
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) = Unit
    }, clock) { })

    private val always = listOf("Open the folder", "Check now", "Settings", "Make a file for a new phone")
    private fun words(state: TrayState) = menu(state, clock).map { it.words }
    private fun at(local: String): Long = TestClock(local).now()

    @Test fun beforeTheFirstCopy() {
        assertEquals(listOf("No copy yet") + always + "Quit", words(TrayState()))
        assertEquals(listOf(null, Choice.OPEN, Choice.CHECK, Choice.SETTINGS, Choice.NEW_PHONE_FILE, Choice.QUIT), menu(TrayState(), clock).map { it.choice })
    }

    @Test fun theLastCopyInItsDay() {
        assertEquals("Last copy: today at 08:12", words(TrayState(lastCopy = at("2027-01-04T08:12"))).first())
        assertEquals("Last copy: yesterday at 23:59", words(TrayState(lastCopy = at("2027-01-03T23:59"))).first())
        assertEquals("Last copy: 2 January at 08:12", words(TrayState(lastCopy = at("2027-01-02T08:12"))).first())
        assertEquals("Last copy: 30 December 2026 at 08:12", words(TrayState(lastCopy = at("2026-12-30T08:12"))).first())
    }

    @Test fun aFaultFilesAndAPhoneThatAsks() {
        val state = TrayState(fault = "No connection.", unusable = listOf("a.pdf", "b.doc"), ask = Applied.Ask(3, 812))
        assertEquals(
            listOf("No copy yet", "No connection.", "A different phone is sending, with 3 notes. Your folder has 812.", "Use the new phone") +
                always + "I can't use 2 files" + "Quit",
            words(state),
        )
        assertEquals("I can't use 1 file", words(TrayState(unusable = listOf("a.pdf"))).dropLast(1).last())
    }

    @Test fun theFileForANewPhone() {
        val madeAt = at("2027-01-04T08:12")
        assertEquals("This has everything up to 4 January, 08:12. What you added on the old phone after that isn't in it. The file isn't encrypted.",
            newPhoneWords(madeAt, clock))
        assertEquals("For a new phone 2027-01-04.zip", zipName(madeAt, clock))
        val chosen = File(tmp.root, "For a new phone 2027-01-04.zip")
        assertEquals(chosen, freeZip(chosen))
        chosen.writeText("old")
        assertEquals("For a new phone 2027-01-04 (2).zip", freeZip(chosen).name)
        assertEquals("phone.zip", freeZip(File(tmp.root, "phone")).name)
    }

    @Test fun onlyOneCopyRuns() {
        val file = File(tmp.root, "One/lock")
        val first = assertNotNull(onlyCopy(file))
        assertNull(onlyCopy(file))
        first.release()
        assertNotNull(onlyCopy(file)).release()
    }

    private val dir by lazy { tmp.newFolder("desk") }
    private var stamp = 1L
    private var setUp = true
    private var broken = false
    private var connects = 0
    private var asks = 0
    private val paused = mutableListOf<Long>()
    private val shown = mutableListOf<TrayState>()

    private fun work(): Work? {
        connects++
        if (broken) throw IOException("unreadable")
        if (!setUp) return null
        val input = File(dir, "Put new notes here").apply { mkdirs() }
        val folder = Folder(dir, clock)
        val inbox = Inbox(input, clock)
        return Work(dir, folder, inbox, Poll(GitHubBox(http, "me/box", "token", clock = clock), "correct horse battery", folder, inbox, clock))
    }

    /** The wait of a look passes on the test's clock. */
    private fun program() = Program(clock, { stamp }, ::work, { paused += it; clock.forward(minutes = 1) }, { asks++ }, { shown += it })

    private fun mailbox() {
        net.on("api.github.com/repos/me/box", """{"private": true}""")
        net.on("/releases/tags/mailbox", """{"id": 7, "upload_url": "https://uploads.github.com/repos/me/box/releases/7/assets{?name,label}"}""")
        net.on("/releases/7/assets", "[]")
        net.on("uploads.github.com", "{}", code = 201)
    }

    /** One look opens the repository once. */
    private fun looks() = net.asked.count { it.url.encodedPath == "/repos/me/box" }

    @Test fun looksAtStartThenEveryFiveMinutesAlsoWhenTheClockJumps() = runBlocking<Unit> {
        mailbox()
        val program = program()
        program.tick()
        assertEquals(1, looks())
        clock.forward(minutes = 4)
        program.tick()
        assertEquals(1, looks())
        clock.forward(minutes = 1)
        program.tick()
        assertEquals(2, looks())
        clock.forward(days = -2)
        program.tick()
        assertEquals(3, looks())
        clock.forward(days = 5)
        program.tick()
        assertEquals(4, looks())
        assertEquals(1, connects)
        assertEquals(0, asks)
    }

    @Test fun savedSettingsAreReadAgainAndTheFirstStartAsksForThemOnce() = runBlocking<Unit> {
        mailbox()
        setUp = false
        val program = program()
        program.tick()
        program.tick()
        assertEquals(1, asks)
        assertEquals(1, connects)
        assertEquals(0, looks())
        setUp = true
        stamp = 2
        program.tick()
        assertEquals(1, looks())
        assertEquals(1, asks)
    }

    @Test fun settingsThatCannotBeReadAreTriedAgainAfterFiveMinutes() = runBlocking<Unit> {
        mailbox()
        broken = true
        val program = program()
        program.tick()
        program.tick()
        assertEquals(1, connects)
        assertEquals(1, asks)
        broken = false
        clock.forward(minutes = 5)
        program.tick()
        assertEquals(1, looks())
    }

    @Test fun checkNowLooksTwiceTenSecondsApartAndTakesAWaitingFile() = runBlocking<Unit> {
        mailbox()
        val program = program()
        File(dir, "Put new notes here").mkdirs()
        File(dir, "Put new notes here/idea.txt").writeText("A thought")
        File(dir, "Put new notes here/plan.pdf").writeText("x")
        program.checkNow()
        assertEquals(listOf(10_000L), paused)
        assertEquals(2, looks())
        assertEquals(listOf("plan.pdf"), shown.last().unusable)
        val sent = net.asked.mapNotNull { it.url.queryParameter("name") }.filter { it.startsWith("d-") && !it.startsWith("d-00000000") }
        assertEquals(1, sent.size)
    }

    @Test fun noConnectionIsSaid() = runBlocking<Unit> {
        mailbox()
        net.offline = true
        val program = program()
        program.tick()
        assertEquals("No connection.", shown.last().fault)
    }

    @Test fun theZipHoldsTheCopyAndWaitsForOne() = runBlocking<Unit> {
        mailbox()
        val program = program()
        program.tick()
        val to = File(tmp.root, "phone.zip")
        assertEquals("No copy has arrived yet.", program.zip(to))
        assertNull(copyTime(dir))
        val bytes = parts(BatchHead(1, 1, 1, 1, 0, 5, at("2027-01-04T08:12"), 0, 1), emptyMap(), emptyList()).single()
        val copy = MailIn(bytes)
        Folder(dir, clock).apply(listOf(batchHead(copy)), listOf(copy))
        assertEquals(at("2027-01-04T08:12"), copyTime(dir))
        assertNull(program.zip(to))
        ZipFile(to).use { assertNotNull(it.getEntry("manifest.json")) }
    }
}

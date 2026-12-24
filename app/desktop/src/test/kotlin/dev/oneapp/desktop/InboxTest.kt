package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InboxTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = StillClock()
    private val dir: File by lazy { tmp.root.resolve("Put new notes here").apply { mkdirs() } }
    private val inbox: Inbox by lazy { Inbox(dir, clock) }

    private fun file(name: String, bytes: ByteArray): File = File(dir, name).also { it.writeBytes(bytes) }
    private fun text(name: String, body: String): File = file(name, body.toByteArray(Charsets.UTF_8))
    private fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Looks once, moves the clock 10 s on, and looks again: what stood still is taken. */
    private fun settled(): List<New> {
        inbox.ready()
        clock.at += 10_000
        return inbox.ready()
    }

    /** Looks once, moves the clock 10 s on, and looks again: the names of what can't be used, once it stood still. */
    private fun unusableSettled(): List<String> {
        inbox.unusable()
        clock.at += 10_000
        return inbox.unusable()
    }

    // N2.4 · text files

    @Test fun seedsTxtBecomesNoteWithNameAsFirstLine() {
        val f = text("Seeds.txt", "buy basil")
        val notes = settled()
        assertEquals(1, notes.size)
        assertEquals("Seeds\n\nbuy basil", notes[0].text)
        assertEquals(sha("Seeds\n\nbuy basil".toByteArray()), notes[0].sha)
        assertEquals(null, notes[0].photo)
        assertEquals(f.canonicalPath, notes[0].file.canonicalPath)
    }

    @Test fun fileIsNotTakenBeforeTenSecondsStillAndIsTakenAtTen() {
        text("Seeds.txt", "buy basil")
        assertTrue(inbox.ready().isEmpty())
        clock.at += 9_999
        assertTrue(inbox.ready().isEmpty())
        clock.at += 1
        assertEquals(1, inbox.ready().size)
    }

    @Test fun growingFileIsNotTakenUntilItStandsStill() {
        val f = text("Seeds.txt", "buy")
        inbox.ready()
        clock.at += 6_000
        f.appendText(" basil")
        inbox.ready()                  // size changed: the count starts again here
        clock.at += 6_000              // 12 s since first seen, 6 s since the change
        assertTrue(inbox.ready().isEmpty())
        clock.at += 4_000              // 10 s since the change
        assertEquals("Seeds\n\nbuy basil", inbox.ready().single().text)
    }

    @Test fun changedModifiedTimeStartsTheCountAgain() {
        val f = text("Seeds.txt", "buy basil")
        inbox.ready()
        clock.at += 9_000
        f.setLastModified(f.lastModified() + 5_000)
        clock.at += 2_000              // 11 s since first seen, 2 s since the change
        assertTrue(inbox.ready().isEmpty())
        clock.at += 10_000
        assertEquals(1, inbox.ready().size)
    }

    // N2.4 · 2: the same file twice gives one note (the phone makes the id from the sha)

    @Test fun sameFileAgainAfterItWasSentHasTheSameSha() {
        text("Seeds.txt", "buy basil")
        val first = settled().single().sha
        inbox.sent(first)
        text("Seeds.txt", "buy basil")
        assertEquals(first, settled().single().sha)
    }

    @Test fun samePictureUnderTwoNamesIsOfferedOnceAndBothMove() {
        file("a.png", byteArrayOf(4, 5))
        file("b.png", byteArrayOf(4, 5))
        inbox.sent(settled().single().sha)
        assertEquals(listOf("a.png", "b.png"), File(dir, "Sent").list()!!.sorted())
    }

    @Test fun filesThatDifferOnlyInTheirNamesAreTwoNotes() {
        text("Call mum.txt", "")
        text("Buy milk.txt", "")
        text("Monday.txt", "water plants")
        text("Tuesday.txt", "water plants")
        val notes = settled()
        assertEquals(4, notes.map { it.sha }.distinct().size)
    }

    @Test fun markdownGetsNameAsFirstLine() {
        text("Ideas.md", "# Plan")
        assertEquals("Ideas\n\n# Plan", settled().single().text)
    }

    @Test fun textThatStartsWithTheNameKeepsItsWords() {
        text("Seeds.txt", "Seeds: buy basil")
        assertEquals("Seeds: buy basil", settled().single().text)
    }

    @Test fun extensionIsCaseInsensitiveAndDottedNameKeepsItsDots() {
        text("Meeting.notes.TXT", "a")
        assertEquals("Meeting.notes\n\na", settled().single().text)
    }

    @Test fun emptyTextGivesJustTheName() {
        text("Empty.txt", "")
        assertEquals("Empty", settled().single().text)
    }

    @Test fun lineEndingsAreKeptWordForWord() {
        text("Seeds.txt", "a\r\nb")
        assertEquals("Seeds\n\na\r\nb", settled().single().text)
    }

    @Test fun utf8BomIsDropped() {
        file("Seeds.txt", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "buy basil".toByteArray(Charsets.UTF_8))
        assertEquals("Seeds\n\nbuy basil", settled().single().text)
    }

    @Test fun utf16WithBomIsDecodedInBothByteOrders() {
        file("Seeds.txt", byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "buy basil".toByteArray(Charsets.UTF_16LE))
        file("Ideas.txt", byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "idea".toByteArray(Charsets.UTF_16BE))
        val texts = settled().map { it.text }.toSet()
        assertEquals(setOf("Seeds\n\nbuy basil", "Ideas\n\nidea"), texts)
    }

    @Test fun utf16WithoutBomIsUnusable() {
        text("Seeds.txt", "")
        file("Ideas.txt", "buy basil".toByteArray(Charsets.UTF_16LE))
        assertEquals(listOf("Ideas.txt"), unusableSettled())
        assertEquals(listOf("Seeds"), settled().map { it.text })
    }

    @Test fun badUtf8IsUnusable() {
        file("Broken.txt", byteArrayOf(0x61, 0xC3.toByte(), 0x28))
        assertEquals(listOf("Broken.txt"), unusableSettled())
        assertTrue(settled().isEmpty())
    }

    @Test fun oddLengthUtf16WithBomIsUnusable() {
        file("Broken.txt", byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x61))
        assertEquals(listOf("Broken.txt"), unusableSettled())
        assertTrue(settled().isEmpty())
    }

    // N2.4 · pictures

    @Test fun picturesGiveNoteWithPhotoNamedBySha() {
        val names = listOf("Pic.JPG", "a.png", "b.gif", "c.webp", "d.heic")
        val bytes = names.mapIndexed { i, _ -> byteArrayOf(i.toByte(), 9, 9) }
        names.forEachIndexed { i, name -> file(name, bytes[i]) }
        val notes = settled()
        assertEquals(5, notes.size)
        notes.forEach { note ->
            assertEquals("", note.text)
            val photo = note.photo!!
            assertEquals("${note.sha}.${photo.first.substringAfterLast('.')}", photo.first)
            assertTrue(photo.second.contentEquals(note.file.readBytes()))
        }
        assertEquals(setOf("jpg", "png", "gif", "webp", "heic"), notes.map { it.photo!!.first.substringAfterLast('.') }.toSet())
    }

    @Test fun jpegIsTheSameAsJpg() {
        file("Pic.jpeg", byteArrayOf(1, 2, 3))
        assertEquals("Pic.jpeg", settled().single().file.name)
        assertTrue(inbox.unusable().isEmpty())
    }

    @Test fun emptyPictureIsNoPhoto() {
        file("Pic.png", byteArrayOf())
        assertTrue(settled().isEmpty())
        assertEquals(listOf("Pic.png"), unusableSettled())
    }

    @Test fun pictureOfExactlyTheLimitIsTakenAndOneByteMoreIsUnusable() {
        RandomAccessFile(File(dir, "Big.png"), "rw").use { it.setLength(19_000_000L) }
        RandomAccessFile(File(dir, "Huge.png"), "rw").use { it.setLength(19_000_001L) }
        assertEquals(listOf("Huge.png"), inbox.unusable())
        assertEquals(listOf("Big.png"), settled().map { it.file.name })
    }

    // N2.4 · what is not taken

    @Test fun pdfStaysInTheFolderAndIsListed() {
        val pdf = file("Plan.pdf", byteArrayOf(1, 2, 3))
        text("Seeds.txt", "buy basil")
        assertEquals(listOf("Plan.pdf"), inbox.unusable())
        assertEquals(1, settled().size)
        assertTrue(pdf.exists())
        assertEquals(listOf("Plan.pdf"), inbox.unusable())
    }

    @Test fun hiddenLockAndFolderEntriesAreSkippedNotListed() {
        text(".hidden.txt", "a")
        file("~\$Seeds.docx", byteArrayOf(1))
        File(dir, "Folder.txt").mkdirs()
        assertTrue(inbox.unusable().isEmpty())
        assertTrue(settled().isEmpty())
    }

    @Test fun missingFolderGivesNothing() {
        val none = Inbox(File(tmp.root, "none"), clock)
        assertTrue(none.ready().isEmpty())
        assertTrue(none.unusable().isEmpty())
    }

    // N2.4 · after the phone has it

    @Test fun sentMovesTheFileToSentAndItIsNoLongerReady() {
        val f = text("Seeds.txt", "buy basil")
        val note = settled().single()
        inbox.sent(note.sha)
        assertFalse(f.exists())
        assertEquals("buy basil", File(dir, "Sent/Seeds.txt").readText())
        assertTrue(inbox.ready().isEmpty())
    }

    @Test fun sentMovesPhotoToo() {
        val photo = file("Pic.png", byteArrayOf(4, 5))
        val note = settled().single()
        inbox.sent(note.sha)
        assertFalse(photo.exists())
        assertTrue(File(dir, "Sent/Pic.png").exists())
    }

    @Test fun takenNameGetsTwoThenThreeNeverOverwrites() {
        File(dir, "Sent").mkdirs()
        File(dir, "Sent/Seeds.txt").writeText("old")
        text("Seeds.txt", "buy basil")
        inbox.sent(settled().single().sha)
        assertEquals("old", File(dir, "Sent/Seeds.txt").readText())
        assertEquals("buy basil", File(dir, "Sent/Seeds (2).txt").readText())

        File(dir, "Sent/Seeds (2).txt").writeText("older")
        text("Seeds.txt", "again")
        inbox.sent(settled().single().sha)
        assertEquals("older", File(dir, "Sent/Seeds (2).txt").readText())
        assertEquals("again", File(dir, "Sent/Seeds (3).txt").readText())
    }

    @Test fun sentTwiceOrUnknownShaDoesNothingMore() {
        text("Seeds.txt", "buy basil")
        val sha = settled().single().sha
        inbox.sent("unknown")
        inbox.sent(sha)
        inbox.sent(sha)
        assertEquals(1, File(dir, "Sent").listFiles()!!.size)
    }

    @Test fun fileChangedSinceItWasOfferedStaysAndIsANewNote() {
        val f = text("Seeds.txt", "buy basil")
        val sha = settled().single().sha
        f.writeText("buy mint")
        inbox.sent(sha)
        assertEquals("buy mint", f.readText())
        assertFalse(File(dir, "Sent/Seeds.txt").exists())
        assertEquals("Seeds\n\nbuy mint", settled().single().text)
    }

    @Test fun fileThatCannotBeMovedStaysAndIsOfferedAgain() {
        val f = text("Seeds.txt", "buy basil")
        val inTheWay = File(dir, "Sent").apply { writeText("a file where the folder should be") }
        inbox.sent(settled().single().sha)
        assertTrue(f.exists())
        inTheWay.delete()
        inbox.sent(inbox.ready().single { it.file.name == "Seeds.txt" }.sha)
        assertFalse(f.exists())
        assertTrue(File(dir, "Sent/Seeds.txt").exists())
    }

    // N2.4 · the program stopped in between: a new one finds the file again

    @Test fun afterARestartTheFileIsOfferedWithTheSameShaAndCanBeMoved() {
        val f = text("Seeds.txt", "buy basil")
        val before = settled().single().sha
        val again = Inbox(dir, clock)
        assertTrue(again.ready().isEmpty())
        clock.at += 10_000
        assertEquals(before, again.ready().single().sha)
        again.sent(before)
        assertFalse(f.exists())
    }

    @Test fun fileGoneBeforeSentIsNotAnError() {
        val f = text("Seeds.txt", "buy basil")
        val sha = settled().single().sha
        f.delete()
        inbox.sent(sha)
        assertFalse(File(dir, "Sent/Seeds.txt").exists())
    }

    @Test fun fileThatReturnsAfterVanishingStartsItsCountAgain() {
        val f = text("Seeds.txt", "buy basil")
        inbox.ready()
        clock.at += 9_000
        inbox.ready()
        f.delete()
        inbox.ready()
        clock.at += 1_000
        text("Seeds.txt", "buy basil")
        assertTrue(inbox.ready().isEmpty())
        clock.at += 9_000
        assertTrue(inbox.ready().isEmpty())
        clock.at += 1_000
        assertEquals(1, inbox.ready().size)
    }
}

/** A clock that stands still until the test moves it. */
private class StillClock : AppClock {
    var at = 0L
    override fun now(): Long = at
    override fun zone(): ZoneId = ZoneId.of("Asia/Kolkata")
}

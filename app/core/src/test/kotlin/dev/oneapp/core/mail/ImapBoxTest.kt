package dev.oneapp.core.mail

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImapBoxTest {
    @Test fun zohoInAddressUsesZohoInHost() = assertEquals("imap.zoho.in", ImapBox.hostFor("x@zoho.in"))

    @Test fun otherFreeMailboxesHaveTheirOwnHost() {
        assertEquals("imap.gmail.com", ImapBox.hostFor("news@gmail.com"))
        assertEquals("imap.mail.yahoo.com", ImapBox.hostFor("news@yahoo.com"))
        assertEquals("imap.zoho.com", ImapBox.hostFor("News@Zoho.com"))
        assertNull(ImapBox.hostFor("someone@example.org"), "a domain the app doesn't know has no host")
        assertNull(ImapBox.hostFor("no-at-sign"))
    }

    @Test fun connectionIsTlsOnPortNineNineThreeAndNeverPeeksAway() {
        val p = ImapBox.properties("imap.zoho.in")
        assertEquals("imap.zoho.in", p.getProperty("mail.imaps.host"))
        assertEquals("993", p.getProperty("mail.imaps.port"))
        assertEquals("true", p.getProperty("mail.imaps.ssl.enable"))
        assertEquals("true", p.getProperty("mail.imaps.peek"), "fetching must use BODY.PEEK so nothing is marked read")
    }

    @Test fun readsInboxAndTheJunkFolderOnly() {
        val gmail = listOf(
            ImapBox.Companion.Listed("INBOX", emptySet()),
            ImapBox.Companion.Listed("[Gmail]/Sent Mail", setOf("\\Sent")),
            ImapBox.Companion.Listed("[Gmail]/Spam", setOf("\\Junk")),
            ImapBox.Companion.Listed("Newsletters", emptySet()),
        )
        assertEquals(listOf("INBOX", "[Gmail]/Spam"), ImapBox.chooseFolders(gmail))
    }

    @Test fun aFolderNamedSpamIsTakenWhenNothingIsMarkedJunk() {
        val zoho = listOf(ImapBox.Companion.Listed("INBOX", emptySet()), ImapBox.Companion.Listed("Spam", emptySet()), ImapBox.Companion.Listed("Archive", emptySet()))
        assertEquals(listOf("INBOX", "Spam"), ImapBox.chooseFolders(zoho))
    }

    @Test fun onlyOneSpamFolderIsRead() {
        val yahoo = listOf(
            ImapBox.Companion.Listed("Bulk Mail", setOf("\\Junk")),
            ImapBox.Companion.Listed("INBOX", emptySet()),
            ImapBox.Companion.Listed("Spam", emptySet()),
        )
        assertEquals(listOf("INBOX", "Bulk Mail"), ImapBox.chooseFolders(yahoo), "the folder marked \\Junk wins over one named Spam")
        assertEquals(listOf("INBOX"), ImapBox.chooseFolders(listOf(ImapBox.Companion.Listed("INBOX", emptySet()))), "no spam folder: only the inbox")
    }

    @Test fun aMailOverTheLimitIsSkippedAndNeverCut() {
        val bytes = ByteArray(1000) { 'a'.code.toByte() }
        assertNull(ImapBox.capped(size = 1001, maxBytes = 1000) { ByteArrayInputStream(bytes) }, "the server's size says it is over")
        assertNull(ImapBox.capped(size = -1, maxBytes = 1000) { ByteArrayInputStream(ByteArray(1001)) }, "an unknown size is counted while reading")
        assertEquals(bytes.toList(), ImapBox.capped(size = 1000, maxBytes = 1000) { ByteArrayInputStream(bytes) }!!.toList(), "exactly the limit fits whole")
    }

    @Test fun aStreamThatFailsIsAnErrorNotAShortMail() {
        val failing = object : java.io.InputStream() {
            override fun read(): Int = throw IOException("connection reset")
        }
        var caught = false
        try {
            ImapBox.capped(size = -1, maxBytes = 1000) { failing }
        } catch (e: IOException) {
            caught = true
        }
        assertTrue(caught)
    }

    /** The app reads a mailbox; it never sends, flags, moves or deletes. Checked in the source of the package. */
    @Test fun nothingInTheMailPackageSendsOrChangesTheMailbox() {
        val dir = File("src/main/kotlin/dev/oneapp/core/mail")
        val forbidden = listOf("transport", "smtp", "READ_WRITE", "setFlag", "expunge", "moveMessages", "copyMessages", "Flags.Flag", ".delete(")
        val files = dir.listFiles { f -> f.extension == "kt" }!!.toList()
        assertTrue(files.any { it.name == "ImapBox.kt" })
        for (f in files) {
            val text = f.readText()
            for (word in forbidden) assertFalse(text.contains(word, ignoreCase = true), "${f.name} must not contain \"$word\"")
        }
    }
}
